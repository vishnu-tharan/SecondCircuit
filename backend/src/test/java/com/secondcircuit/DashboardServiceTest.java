package com.secondcircuit;

import com.secondcircuit.config.SecurityConfig;
import com.secondcircuit.controller.DashboardController;
import com.secondcircuit.dto.UserDtos;
import com.secondcircuit.model.CollectionRequest;
import com.secondcircuit.model.DeviceCategory;
import com.secondcircuit.model.RecyclingCenter;
import com.secondcircuit.model.User;
import com.secondcircuit.repository.RecyclingCenterRepository;
import com.secondcircuit.service.DashboardService;
import com.secondcircuit.service.UserService;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.bson.Document;
import org.bson.types.Decimal128;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.aggregation.Aggregation;
import org.springframework.data.mongodb.core.aggregation.AggregationResults;
import org.springframework.data.mongodb.core.aggregation.TypeBasedAggregationOperationContext;
import org.springframework.data.mongodb.core.aggregation.TypedAggregation;
import org.springframework.data.mongodb.core.convert.MappingMongoConverter;
import org.springframework.data.mongodb.core.convert.MongoCustomConversions;
import org.springframework.data.mongodb.core.convert.NoOpDbRefResolver;
import org.springframework.data.mongodb.core.convert.QueryMapper;
import org.springframework.data.mongodb.core.mapping.MongoMappingContext;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(DashboardController.class)
@Import({SecurityConfig.class, DashboardService.class})
class DashboardServiceTest {

    @Autowired
    private MockMvc mvc;
    @MockitoBean
    private UserService users;
    @MockitoBean
    private RecyclingCenterRepository centers;
    @MockitoBean
    private MongoTemplate mongo;

    @BeforeEach
    void emptyDatabase() {
        when(mongo.aggregate(any(TypedAggregation.class), eq(Document.class)))
                .thenReturn(new AggregationResults<>(List.of(), new Document()));
    }

    @Test
    void privateDashboardRequiresLoginAndPublicImpactReturnsZerosForAnEmptyDatabase() throws Exception {
        mvc.perform(get("/api/dashboard")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/impact")).andExpect(status().isOk())
                .andExpect(jsonPath("$.approvedActiveCenters").value(0))
                .andExpect(jsonPath("$.impact.completedRequests").value(0))
                .andExpect(jsonPath("$.impact.confirmedRecycledWeightKg").value(0));
    }

    @Test
    void userScopeAppliesToAllQueriesAndPendingAndTerminalStatusesAreCountedCorrectly() throws Exception {
        fixtureTotals();
        mvc.perform(get("/api/dashboard").with(account("vishnu-id", User.Role.USER)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.role").value("USER"))
                .andExpect(jsonPath("$.counts.total").value(9)).andExpect(jsonPath("$.counts.active").value(4))
                .andExpect(jsonPath("$.counts.completed").value(3)).andExpect(jsonPath("$.admin").doesNotExist())
                .andExpect(jsonPath("$.recentActivity[0].requestNumber").value("SC-2026-123456"))
                .andExpect(jsonPath("$.recentActivity[0].collectionAddress").doesNotExist());

        verifyScope("userId", "vishnu-id");
        var active = ArgumentCaptor.forClass(Query.class);
        verify(mongo).find(active.capture(), eq(CollectionRequest.class));
        assertThat(active.getValue().getQueryObject()).containsEntry("userId", "vishnu-id");
    }

    @Test
    void staffStatsAreScopedToTheOwnedCenterAndPersonalStatsRetainOwnerScope() throws Exception {
        var center = new RecyclingCenter("operator-id", "Vavuniya Green Technology Center", "Tharan", "center@example.com",
                "024 123 4567", "Vavuniya", "Vavuniya", "Station Road", "Weekdays", "Device reuse and recycling.",
                Set.of(DeviceCategory.MOBILE_PHONES), Set.of(RecyclingCenter.Service.RECYCLING), false, true, "");
        ReflectionTestUtils.setField(center, "id", "center-1");
        center.recordDecision(RecyclingCenter.VerificationStatus.APPROVED, "admin-id", null);
        center.activate();
        var staff = account("operator-id", User.Role.CENTER_STAFF);
        when(centers.findByOwnerId("operator-id")).thenReturn(Optional.of(center));

        mvc.perform(get("/api/dashboard").with(staff)).andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("CENTER_STAFF"))
                .andExpect(jsonPath("$.centerName").value("Vavuniya Green Technology Center"));
        verifyScope("centerId", "center-1");

        mvc.perform(get("/api/dashboard").param("personal", "true").with(staff))
                .andExpect(status().isOk()).andExpect(jsonPath("$.role").value("USER"))
                .andExpect(jsonPath("$.centerName").doesNotExist());
        var pipelines = ArgumentCaptor.forClass(TypedAggregation.class);
        verify(mongo, times(8)).aggregate(pipelines.capture(), eq(Document.class));
        assertThat(pipelines.getAllValues().subList(4, 8)).allSatisfy(pipeline -> assertThat(firstMatch(pipeline))
                .containsEntry("userId", "operator-id"));
    }

    @Test
    void separatesReceivedWeightAndOutcomesAndCountsOnlyCompletedRecycling() throws Exception {
        fixtureTotals();
        when(mongo.count(any(Query.class), eq(CollectionRequest.class))).thenReturn(3L);
        when(mongo.count(any(Query.class), eq(RecyclingCenter.class))).thenReturn(2L);
        mvc.perform(get("/api/impact")).andExpect(status().isOk())
                .andExpect(jsonPath("$.approvedActiveCenters").value(2))
                .andExpect(jsonPath("$.impact.devicesReceived").value(7))
                .andExpect(jsonPath("$.impact.receivedWeightKg").value(9.125))
                .andExpect(jsonPath("$.impact.devicesReused").value(1))
                .andExpect(jsonPath("$.impact.devicesRepaired").value(1))
                .andExpect(jsonPath("$.impact.devicesRecycled").value(2))
                .andExpect(jsonPath("$.impact.devicesTransferred").value(1))
                .andExpect(jsonPath("$.impact.confirmedRecycledWeightKg").value(2.125));

        var pipelines = ArgumentCaptor.forClass(TypedAggregation.class);
        verify(mongo, times(2)).aggregate(pipelines.capture(), eq(Document.class));
        assertThat(firstMatch(pipelines.getAllValues().getFirst()).get("status", Document.class).getList("$in", String.class))
                .containsExactly("RECEIVED", "PROCESSING", "COMPLETED");
        var context = mongoAggregationContext();
        var receipts = pipelines.getAllValues().getFirst().toPipeline(context);
        assertThat(receipts.stream().filter(stage -> stage.containsKey("$unwind"))).hasSize(1);
        assertThat(receipts.getLast().get("$group", Document.class).get("weight", Document.class))
                .containsEntry("$sum", "$devices.measuredWeightKg");
        assertThat(firstMatch(pipelines.getAllValues().getLast())).containsEntry("status", "COMPLETED");
        var outcomes = pipelines.getAllValues().getLast().toPipeline(context).getLast().get("$group", Document.class);
        assertThat(outcomes).containsEntry("_id", "$devices.processingOutcomes.outcomeType");
        assertThat(outcomes.get("weight", Document.class)).containsEntry("$sum", "$devices.processingOutcomes.weightKg");
    }

    @Test
    void exposesPlatformAccountAndCenterCountsOnlyOnTheAdminDashboard() throws Exception {
        when(mongo.count(any(Query.class), eq(User.class))).thenReturn(8L, 7L);
        when(mongo.count(any(Query.class), eq(RecyclingCenter.class))).thenReturn(3L, 2L, 1L);
        mvc.perform(get("/api/dashboard").with(account("admin-id", User.Role.ADMIN)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.admin.totalUsers").value(8))
                .andExpect(jsonPath("$.admin.activeUsers").value(7)).andExpect(jsonPath("$.admin.pendingApplications").value(3))
                .andExpect(jsonPath("$.admin.approvedActiveCenters").value(2)).andExpect(jsonPath("$.admin.suspendedCenters").value(1));
    }

    private void fixtureTotals() {
        when(mongo.aggregate(any(TypedAggregation.class), eq(Document.class))).thenAnswer(invocation -> {
            TypedAggregation<?> aggregation = invocation.getArgument(0);
            Document last = aggregation.toPipeline(Aggregation.DEFAULT_CONTEXT).getLast();
            Document group = last.get("$group", Document.class);
            List<Document> rows;
            if (group == null) {
                rows = List.of(new Document("_id", "request-1").append("requestNumber", "SC-2026-123456")
                        .append("centerName", "Vavuniya Green Technology Center").append("status", "COMPLETED")
                        .append("action", "COMPLETED").append("timestamp", Date.from(Instant.EPOCH)));
            } else if (group.containsKey("count")) {
                rows = List.of(new Document("_id", "PENDING").append("count", 2), new Document("_id", "RECEIVED").append("count", 1),
                        new Document("_id", "PROCESSING").append("count", 1), new Document("_id", "COMPLETED").append("count", 3),
                        new Document("_id", "REJECTED").append("count", 1), new Document("_id", "CANCELLED").append("count", 1));
            } else if (group.get("_id") == null) {
                rows = List.of(total(null, 7, "9.125"));
            } else {
                rows = List.of(total("REUSED", 1, "1.5"), total("REPAIRED", 1, "1"), total("RECYCLED", 2, "2.125"),
                        total("TRANSFERRED_FOR_TREATMENT", 1, "3"));
            }
            return new AggregationResults<>(rows, new Document());
        });
    }

    private void verifyScope(String field, String id) {
        var pipelines = ArgumentCaptor.forClass(TypedAggregation.class);
        verify(mongo, times(4)).aggregate(pipelines.capture(), eq(Document.class));
        assertThat(pipelines.getAllValues()).allSatisfy(pipeline -> assertThat(firstMatch(pipeline)).containsEntry(field, id));
    }

    private static Document firstMatch(TypedAggregation<?> pipeline) {
        return pipeline.toPipeline(Aggregation.DEFAULT_CONTEXT).getFirst().get("$match", Document.class);
    }

    private static TypeBasedAggregationOperationContext mongoAggregationContext() throws Exception {
        var context = new MongoMappingContext();
        var conversions = MongoCustomConversions.create(configuration -> { });
        context.setSimpleTypeHolder(conversions.getSimpleTypeHolder());
        context.afterPropertiesSet();
        var converter = new MappingMongoConverter(NoOpDbRefResolver.INSTANCE, context);
        converter.setCustomConversions(conversions);
        converter.afterPropertiesSet();
        return new TypeBasedAggregationOperationContext(CollectionRequest.class, context, new QueryMapper(converter));
    }

    private static Document total(String type, int quantity, String weight) {
        return new Document("_id", type).append("quantity", quantity).append("weight", new Decimal128(new BigDecimal(weight)));
    }

    private RequestPostProcessor account(String id, User.Role role) {
        var account = new User(id, "Vishnu", "vishnu@example.com", "test-hash", "077 123 4567", "Vavuniya", "Vavuniya", role);
        when(users.findActiveAccount(id)).thenReturn(Optional.of(account));
        when(users.effectiveRole(account)).thenReturn(role);
        when(users.profile(id)).thenReturn(UserDtos.Profile.from(account));
        return user(id).roles(role.name());
    }
}
