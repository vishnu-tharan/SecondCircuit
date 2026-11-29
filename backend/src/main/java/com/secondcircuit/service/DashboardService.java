package com.secondcircuit.service;

import com.secondcircuit.dto.DashboardDtos;
import com.secondcircuit.dto.RequestDtos;
import com.secondcircuit.model.CollectionRequest;
import com.secondcircuit.model.CollectionRequest.Action;
import com.secondcircuit.model.CollectionRequest.OutcomeType;
import com.secondcircuit.model.CollectionRequest.Status;
import com.secondcircuit.model.RecyclingCenter;
import com.secondcircuit.model.User;
import com.secondcircuit.repository.RecyclingCenterRepository;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import org.bson.Document;
import org.bson.types.Decimal128;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.aggregation.AggregationOperation;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import static org.springframework.data.mongodb.core.aggregation.Aggregation.group;
import static org.springframework.data.mongodb.core.aggregation.Aggregation.limit;
import static org.springframework.data.mongodb.core.aggregation.Aggregation.match;
import static org.springframework.data.mongodb.core.aggregation.Aggregation.newAggregation;
import static org.springframework.data.mongodb.core.aggregation.Aggregation.project;
import static org.springframework.data.mongodb.core.aggregation.Aggregation.sort;
import static org.springframework.data.mongodb.core.aggregation.Aggregation.unwind;
import static org.springframework.data.mongodb.core.query.Criteria.where;

@Service
public class DashboardService {

    private static final List<Status> ACTIVE_STATUSES = List.of(Status.PENDING, Status.ACCEPTED, Status.SCHEDULED,
            Status.RECEIVED, Status.PROCESSING);

    private final UserService users;
    private final RecyclingCenterRepository centers;
    private final MongoTemplate mongo;

    public DashboardService(UserService users, RecyclingCenterRepository centers, MongoTemplate mongo) {
        this.users = users;
        this.centers = centers;
        this.mongo = mongo;
    }

    public DashboardDtos.Dashboard dashboard(String userId, boolean personal) {
        var profile = users.profile(userId);
        User.Role role = personal ? User.Role.USER : profile.role();
        Criteria scope = null;
        String centerName = null;
        if (role == User.Role.USER) {
            scope = where("userId").is(userId);
        } else if (role == User.Role.CENTER_STAFF) {
            RecyclingCenter center = centers.findByOwnerId(userId).filter(RecyclingCenter::allowsOperatorAccess)
                    .orElseThrow(() -> new ApiException(HttpStatus.FORBIDDEN, "Center access is required."));
            scope = where("centerId").is(center.getId());
            centerName = center.getName();
        }
        var counts = requestCounts(scope);
        return new DashboardDtos.Dashboard(role, centerName, counts, impact(scope, counts.completed()),
                role == User.Role.ADMIN ? adminCounts() : null, recentActivity(scope),
                role == User.Role.USER ? activeRequests(userId) : List.of());
    }

    public DashboardDtos.PublicImpact publicImpact() {
        long completed = mongo.count(Query.query(where("status").is(Status.COMPLETED)), CollectionRequest.class);
        return new DashboardDtos.PublicImpact(approvedActiveCenters(), impact(null, completed));
    }

    private DashboardDtos.RequestCounts requestCounts(Criteria scope) {
        var counts = new EnumMap<Status, Long>(Status.class);
        for (Document row : aggregate(scope, group("status").count().as("count"))) {
            counts.put(Status.valueOf(row.getString("_id")), number(row, "count"));
        }
        long total = counts.values().stream().mapToLong(Long::longValue).sum();
        long pending = counts.getOrDefault(Status.PENDING, 0L);
        long accepted = counts.getOrDefault(Status.ACCEPTED, 0L);
        long scheduled = counts.getOrDefault(Status.SCHEDULED, 0L);
        long received = counts.getOrDefault(Status.RECEIVED, 0L);
        long processing = counts.getOrDefault(Status.PROCESSING, 0L);
        long active = ACTIVE_STATUSES.stream().mapToLong(status -> counts.getOrDefault(status, 0L)).sum();
        return new DashboardDtos.RequestCounts(total, active,
                pending, accepted, scheduled, received, processing, counts.getOrDefault(Status.COMPLETED, 0L));
    }

    private DashboardDtos.Impact impact(Criteria scope, long completed) {
        Document receipts = aggregate(scope,
                match(where("status").in(Status.RECEIVED.name(), Status.PROCESSING.name(), Status.COMPLETED.name())),
                unwind("devices"), group().sum("devices.receivedQuantity").as("quantity")
                        .sum("devices.measuredWeightKg").as("weight")).stream().findFirst().orElseGet(Document::new);

        // Receipts are counted separately so a device with several outcomes contributes its measured weight only once.
        var outcomes = new EnumMap<OutcomeType, Document>(OutcomeType.class);
        for (Document row : aggregate(scope, match(where("status").is(Status.COMPLETED.name())),
                unwind("devices"), unwind("devices.processingOutcomes"),
                group("devices.processingOutcomes.outcomeType").sum("devices.processingOutcomes.quantity").as("quantity")
                        .sum("devices.processingOutcomes.weightKg").as("weight"))) {
            outcomes.put(OutcomeType.valueOf(row.getString("_id")), row);
        }
        Document recycled = outcomes.get(OutcomeType.RECYCLED);
        return new DashboardDtos.Impact(completed, number(receipts, "quantity"),
                number(outcomes.get(OutcomeType.REUSED), "quantity"), number(outcomes.get(OutcomeType.REPAIRED), "quantity"),
                number(recycled, "quantity"), number(outcomes.get(OutcomeType.TRANSFERRED_FOR_TREATMENT), "quantity"),
                weight(receipts), weight(recycled));
    }

    private DashboardDtos.AdminCounts adminCounts() {
        long totalUsers = mongo.count(new Query(), User.class);
        long activeUsers = mongo.count(Query.query(where("active").is(true)), User.class);
        var pending = new Criteria().orOperator(where("verificationStatus").is("PENDING"),
                where("verificationStatus").is("APPROVED").and("active").is(false));
        return new DashboardDtos.AdminCounts(totalUsers, activeUsers, mongo.count(Query.query(pending), RecyclingCenter.class),
                approvedActiveCenters(), mongo.count(Query.query(where("verificationStatus").is("SUSPENDED")), RecyclingCenter.class));
    }

    private long approvedActiveCenters() {
        return mongo.count(Query.query(where("verificationStatus").is("APPROVED").and("active").is(true)), RecyclingCenter.class);
    }

    private List<DashboardDtos.RecentActivity> recentActivity(Criteria scope) {
        return aggregate(scope, unwind("activityHistory"), sort(Sort.Direction.DESC, "activityHistory.timestamp", "_id"),
                limit(5), project("requestNumber", "centerName", "status").and("activityHistory.action").as("action")
                        .and("activityHistory.timestamp").as("timestamp")).stream()
                .map(row -> new DashboardDtos.RecentActivity(row.get("_id").toString(), row.getString("requestNumber"),
                        row.getString("centerName"), Status.valueOf(row.getString("status")),
                        Action.valueOf(row.getString("action")), row.getDate("timestamp").toInstant()))
                .toList();
    }

    private List<RequestDtos.Summary> activeRequests(String userId) {
        var query = Query.query(where("userId").is(userId).and("status").in(ACTIVE_STATUSES))
                .with(Sort.by(Sort.Direction.DESC, "updatedAt", "id")).limit(5);
        return mongo.find(query, CollectionRequest.class).stream().map(RequestDtos.Summary::from).toList();
    }

    private List<Document> aggregate(Criteria scope, AggregationOperation... stages) {
        var operations = new ArrayList<AggregationOperation>();
        if (scope != null) operations.add(match(scope));
        Collections.addAll(operations, stages);
        return mongo.aggregate(newAggregation(CollectionRequest.class, operations.toArray(AggregationOperation[]::new)),
                Document.class).getMappedResults();
    }

    private static long number(Document row, String field) {
        return row != null && row.get(field) instanceof Number value ? value.longValue() : 0;
    }

    private static BigDecimal weight(Document row) {
        Object value = row == null ? null : row.get("weight");
        if (value instanceof Decimal128 decimal) return decimal.bigDecimalValue();
        if (value instanceof Number number) return new BigDecimal(number.toString());
        return BigDecimal.ZERO;
    }
}
