package com.secondcircuit;

import com.mongodb.ConnectionString;
import com.secondcircuit.dto.RequestDtos;
import com.secondcircuit.dto.UserDtos;
import com.secondcircuit.model.CollectionRequest;
import com.secondcircuit.model.DeviceCategory;
import com.secondcircuit.model.RecyclingCenter;
import com.secondcircuit.repository.CollectionRequestRepository;
import com.secondcircuit.repository.RecyclingCenterRepository;
import com.secondcircuit.repository.UserRepository;
import com.secondcircuit.service.CollectionRequestService;
import com.secondcircuit.service.DashboardService;
import com.secondcircuit.service.UserService;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@TestPropertySource("classpath:/application-test.properties")
@EnabledIfEnvironmentVariable(named = "MONGODB_TEST_URI", matches = ".+")
class MongoWorkflowIntegrationTest {

    @DynamicPropertySource
    static void mongoConfiguration(DynamicPropertyRegistry registry) {
        String uri = System.getenv("MONGODB_TEST_URI");
        if (!"secondcircuit_test".equals(new ConnectionString(uri).getDatabase())) {
            throw new IllegalArgumentException("MONGODB_TEST_URI must select the secondcircuit_test database.");
        }
        registry.add("spring.mongodb.uri", () -> uri);
    }

    @Autowired
    private CollectionRequestService service;
    @Autowired
    private UserService users;
    @Autowired
    private CollectionRequestRepository requests;
    @Autowired
    private RecyclingCenterRepository centers;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private DashboardService dashboards;

    @Test
    void concurrentRetriesCreateOneRequestAndCompletionPersistsWithActivity() throws Exception {
        UUID submissionKey = UUID.randomUUID();
        var user = users.register(new UserDtos.Registration("Tharan", "tharan+" + submissionKey + "@example.com",
                "077 123 4567", "Vavuniya", "Vavuniya", "MongoTestPassword21", "MongoTestPassword21"));
        var operator = users.register(new UserDtos.Registration("Thaksi", "thaksi+" + submissionKey + "@example.com",
                "077 123 4568", "Vavuniya", "Vavuniya", "MongoTestPassword21", "MongoTestPassword21"));
        var center = new RecyclingCenter(operator.id(), "Vavuniya Green Technology Center", "Thaksi",
                "center@example.com", "024 123 4567", "Vavuniya", "Vavuniya", "Station Road", "Weekdays",
                "Collects used electronics.", Set.of(DeviceCategory.LAPTOPS_AND_TABLETS),
                Set.of(RecyclingCenter.Service.RECYCLING), false, true, "");
        center.recordDecision(RecyclingCenter.VerificationStatus.APPROVED, "test-admin", null);
        center.activate();
        String centerId = centers.insert(center).getId();
        var device = new RequestDtos.DeviceInput("Dell Latitude", DeviceCategory.LAPTOPS_AND_TABLETS, "Dell", null,
                CollectionRequest.Condition.WORKING, 1, new BigDecimal("2.125"), null, null);
        var input = new RequestDtos.Create(centerId, List.of(device), RecyclingCenter.CollectionMethod.DROP_OFF,
                LocalDate.now(ZoneId.of("Asia/Colombo")).plusDays(1), null, null, null);

        try (var workers = Executors.newFixedThreadPool(2)) {
            users.grantCenterStaff(operator.id());
            var start = new CountDownLatch(1);
            var first = workers.submit(() -> { start.await(); return service.create(user.id(), submissionKey, input); });
            var second = workers.submit(() -> { start.await(); return service.create(user.id(), submissionKey, input); });
            start.countDown();
            var one = first.get(30, TimeUnit.SECONDS);
            var two = second.get(30, TimeUnit.SECONDS);
            String id = one.request().summary().id();
            assertThat(id).isNotBlank().isEqualTo(two.request().summary().id());
            assertThat(List.of(one.created(), two.created())).containsExactlyInAnyOrder(true, false);
            LocalDate submittedOn = one.request().summary().createdAt().atZone(ZoneId.of("Asia/Colombo")).toLocalDate();
            var filter = new RequestDtos.Filters(one.request().summary().requestNumber().toLowerCase(java.util.Locale.ROOT),
                    CollectionRequest.Status.PENDING, submittedOn, submittedOn);
            assertThat(service.list(user.id(), 0, filter).items()).extracting(RequestDtos.Summary::id).containsExactly(id);

            CollectionRequest stale = requests.findById(id).orElseThrow();
            assertThat(stale.getDevices().getFirst().estimatedWeightKg()).isEqualByComparingTo("2.125");
            service.accept(operator.id(), id);
            service.schedule(operator.id(), id, new RequestDtos.Schedule(input.preferredDate(), "Call before arriving"));
            var scheduled = service.details(user.id(), id, false);
            assertThat(scheduled.summary().status()).isEqualTo(CollectionRequest.Status.SCHEDULED);
            assertThat(scheduled.summary().scheduledDate()).isEqualTo(input.preferredDate().toString());
            assertThat(scheduled.collectionInstructions()).isEqualTo("Call before arriving");

            stale.cancel(user.id(), user.name(), "Stale edit");
            assertThatThrownBy(() -> requests.save(stale)).isInstanceOf(OptimisticLockingFailureException.class);

            String deviceId = scheduled.devices().getFirst().deviceId();
            service.receive(operator.id(), id, new RequestDtos.Receipt(List.of(
                    new RequestDtos.ReceivedDevice(deviceId, 1, new BigDecimal("2.05"), null))));
            var processing = service.startProcessing(operator.id(), id);
            var actualDate = LocalDate.now(ZoneId.of("Asia/Colombo"));
            service.saveOutcomes(operator.id(), id, new RequestDtos.OutcomesUpdate(processing.version(), List.of(
                    new RequestDtos.DeviceOutcomes(deviceId, List.of(new RequestDtos.OutcomeInput(
                            CollectionRequest.OutcomeType.RECYCLED, 1, new BigDecimal("2.05"), null, actualDate))))));
            service.complete(operator.id(), id);
            var latest = service.details(user.id(), id, false);
            assertThat(latest.summary().status()).isEqualTo(CollectionRequest.Status.COMPLETED);
            assertThat(latest.completedAt()).isNotNull();
            assertThat(latest.devices().getFirst().measuredWeightKg()).isEqualByComparingTo("2.05");
            assertThat(latest.devices().getFirst().processingOutcomes().getFirst().outcomeType())
                    .isEqualTo(CollectionRequest.OutcomeType.RECYCLED);
            var personal = dashboards.dashboard(user.id(), false);
            var centerTotals = dashboards.dashboard(operator.id(), false);
            assertThat(personal.impact()).isEqualTo(centerTotals.impact());
            assertThat(personal.impact().devicesReceived()).isEqualTo(1);
            assertThat(personal.impact().confirmedRecycledWeightKg()).isEqualByComparingTo("2.05");
            assertThat(latest.activityHistory()).extracting(CollectionRequest.Activity::action)
                    .containsExactly(CollectionRequest.Action.SUBMITTED, CollectionRequest.Action.ACCEPTED,
                            CollectionRequest.Action.SCHEDULED, CollectionRequest.Action.RECEIVED,
                            CollectionRequest.Action.PROCESSING_STARTED, CollectionRequest.Action.OUTCOMES_RECORDED,
                            CollectionRequest.Action.COMPLETED);
        } finally {
            requests.findByUserIdAndSubmissionKey(user.id(), submissionKey.toString())
                    .ifPresent(request -> requests.deleteById(request.getId()));
            centers.deleteById(centerId);
            userRepository.deleteById(operator.id());
            userRepository.deleteById(user.id());
        }
    }
}
