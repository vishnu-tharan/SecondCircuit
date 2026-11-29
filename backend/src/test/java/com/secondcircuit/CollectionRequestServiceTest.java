package com.secondcircuit;

import com.secondcircuit.config.SecurityConfig;
import com.secondcircuit.controller.CollectionRequestController;
import com.secondcircuit.dto.UserDtos;
import com.secondcircuit.model.CollectionRequest;
import com.secondcircuit.model.DeviceCategory;
import com.secondcircuit.model.RecyclingCenter;
import com.secondcircuit.model.User;
import com.secondcircuit.repository.CollectionRequestRepository;
import com.secondcircuit.repository.RecyclingCenterRepository;
import com.secondcircuit.service.CollectionRequestService;
import com.secondcircuit.service.UserService;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.bson.Document;
import org.bson.types.Decimal128;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.convert.MappingMongoConverter;
import org.springframework.data.mongodb.core.convert.MongoCustomConversions;
import org.springframework.data.mongodb.core.convert.NoOpDbRefResolver;
import org.springframework.data.mongodb.core.index.IndexOperations;
import org.springframework.data.mongodb.core.mapping.MongoMappingContext;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(CollectionRequestController.class)
@Import({SecurityConfig.class, CollectionRequestService.class})
class CollectionRequestServiceTest {

    private static final String OWNER = "owner-1";
    private static final String OPERATOR = "operator";
    private static final String ID = "request-1";
    private static final String KEY = "32510a02-ec53-4d0f-b723-755be197e650";
    private static final LocalDate TOMORROW = LocalDate.now(ZoneId.of("Asia/Colombo")).plusDays(1);
    private static final String RECEIPT = """
            {"devices":[{"deviceId":"laptop-1","quantity":3,"weightKg":5.125,"discrepancyNotes":"Only three laptops delivered"},
                        {"deviceId":"phone-1","quantity":1,"weightKg":0.4}]}
            """;
    private static final String PICKUP = """
            {"centerId":"center-1","collectionMethod":"PICKUP","preferredDate":"%s",
             "collectionAddress":"Station Road, Vavuniya","contactPhone":"077 123 4567","notes":"Call on arrival",
             "devices":[{"name":"Dell Latitude","category":"LAPTOPS_AND_TABLETS","brand":"Dell","condition":"WORKING",
             "quantity":1,"estimatedWeightKg":2.5},
             {"name":"Old mobile phone","category":"MOBILE_PHONES","condition":"NOT_WORKING","quantity":2}]}
            """.formatted(TOMORROW);

    @Autowired
    private MockMvc mvc;
    @MockitoBean
    private CollectionRequestRepository requests;
    @MockitoBean
    private RecyclingCenterRepository centers;
    @MockitoBean
    private UserService users;
    @MockitoBean
    private MongoTemplate mongo;

    @BeforeEach
    void fixtures() {
        when(mongo.indexOps(CollectionRequest.class)).thenReturn(mock(IndexOperations.class));
        when(centers.findById("center-1")).thenReturn(Optional.of(approvedCenter(true, true)));
        when(requests.insert(any(CollectionRequest.class))).thenAnswer(invocation -> {
            CollectionRequest request = invocation.getArgument(0);
            ReflectionTestUtils.setField(request, "id", ID);
            return request;
        });
    }

    @Test
    void createsPendingPickupWithMultipleDevicesAndActivity() throws Exception {
        mvc.perform(submit(PICKUP).with(account(OWNER)).with(csrf()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.summary.requestNumber").value(org.hamcrest.Matchers.matchesPattern("SC-\\d{4}-\\d{6}")))
                .andExpect(jsonPath("$.summary.status").value("PENDING"))
                .andExpect(jsonPath("$.summary.collectionMethod").value("PICKUP"))
                .andExpect(jsonPath("$.devices.length()").value(2))
                .andExpect(jsonPath("$.devices[0].estimatedWeightKg").value(2.5))
                .andExpect(jsonPath("$.collectionAddress").value("Station Road, Vavuniya"))
                .andExpect(jsonPath("$.activityHistory[0].action").value("SUBMITTED"))
                .andExpect(jsonPath("$.activityHistory[0].performedByName").value("Vishnu"))
                .andExpect(jsonPath("$.submissionFingerprint").doesNotExist());
    }

    @Test
    void dropOffDropsPickupOnlyInformation() throws Exception {
        mvc.perform(submit(PICKUP.replace("PICKUP", "DROP_OFF")).with(account(OWNER)).with(csrf()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.summary.collectionMethod").value("DROP_OFF"))
                .andExpect(jsonPath("$.collectionAddress").doesNotExist())
                .andExpect(jsonPath("$.contactPhone").doesNotExist())
                .andExpect(jsonPath("$.notes").doesNotExist());
    }

    @Test
    void rejectsInvalidQuantityWeightAndUnacceptedCategory() throws Exception {
        var owner = account(OWNER);
        mvc.perform(submit(PICKUP.replace("\"quantity\":1", "\"quantity\":-1")).with(owner).with(csrf()))
                .andExpect(status().isBadRequest());
        mvc.perform(submit(PICKUP.replace("2.5", "-0.5")).with(owner).with(csrf()))
                .andExpect(status().isBadRequest());
        mvc.perform(submit(PICKUP.replace("2.5", "2.5001")).with(owner).with(csrf()))
                .andExpect(status().isBadRequest());
        mvc.perform(submit(PICKUP.replace("MOBILE_PHONES", "PRINTERS_AND_SCANNERS")).with(owner).with(csrf()))
                .andExpect(status().isBadRequest());
        verify(requests, never()).insert(any(CollectionRequest.class));
    }

    @Test
    void requiresSupportedHandoverAndPickupDetailsAndValidDate() throws Exception {
        var owner = account(OWNER);
        mvc.perform(submit(PICKUP.replace("Station Road, Vavuniya", "")).with(owner).with(csrf()))
                .andExpect(status().isBadRequest());
        mvc.perform(submit(PICKUP.replace(TOMORROW.toString(), TOMORROW.minusDays(2).toString())).with(owner).with(csrf()))
                .andExpect(status().isBadRequest());
        when(centers.findById("center-1")).thenReturn(Optional.of(approvedCenter(false, true)));
        mvc.perform(submit(PICKUP).with(owner).with(csrf())).andExpect(status().isBadRequest());
        verify(requests, never()).insert(any(CollectionRequest.class));
    }

    @Test
    void refusesRequestsToSuspendedCenters() throws Exception {
        var center = approvedCenter(true, true);
        center.recordDecision(RecyclingCenter.VerificationStatus.SUSPENDED, "admin", null);
        when(centers.findById("center-1")).thenReturn(Optional.of(center));
        mvc.perform(submit(PICKUP).with(account(OWNER)).with(csrf())).andExpect(status().isConflict());
        verify(requests, never()).insert(any(CollectionRequest.class));
    }

    @Test
    void replayReturnsExistingRequestAndRejectsDifferentDataForTheSameKey() throws Exception {
        var saved = new AtomicReference<CollectionRequest>();
        when(requests.findByUserIdAndSubmissionKey(OWNER, KEY)).thenAnswer(invocation -> Optional.ofNullable(saved.get()));
        when(requests.insert(any(CollectionRequest.class))).thenAnswer(invocation -> {
            CollectionRequest request = invocation.getArgument(0);
            ReflectionTestUtils.setField(request, "id", ID);
            saved.set(request);
            return request;
        });

        var owner = account(OWNER);
        mvc.perform(submit(PICKUP).with(owner).with(csrf())).andExpect(status().isCreated());
        mvc.perform(submit(PICKUP.replace("2.5", "2.500")).with(owner).with(csrf()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.summary.id").value(ID));
        mvc.perform(submit(PICKUP.replace("Call on arrival", "Changed instructions")).with(owner).with(csrf()))
                .andExpect(status().isConflict());
        verify(requests).insert(any(CollectionRequest.class));
    }

    @Test
    void retriesAReferenceCollision() throws Exception {
        when(requests.insert(any(CollectionRequest.class))).thenThrow(new DuplicateKeyException("Reference collision"))
                .thenAnswer(invocation -> invocation.getArgument(0));

        mvc.perform(submit(PICKUP).with(account(OWNER)).with(csrf())).andExpect(status().isCreated());
        verify(requests, times(2)).insert(any(CollectionRequest.class));
    }

    @Test
    void listsOnlyOwnerRequestsAndProtectsPrivateDetails() throws Exception {
        var request = savedRequest();
        when(mongo.find(any(Query.class), eq(CollectionRequest.class))).thenReturn(List.of(request));
        when(requests.findByIdAndUserId(ID, OWNER)).thenReturn(Optional.of(request));
        mvc.perform(get("/api/requests")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/requests").with(account(OWNER))).andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].id").value(ID)).andExpect(jsonPath("$.items[0].collectionAddress").doesNotExist());
        var query = ArgumentCaptor.forClass(Query.class);
        verify(mongo).find(query.capture(), eq(CollectionRequest.class));
        assertThat(query.getValue().getQueryObject()).containsEntry("userId", OWNER);
        mvc.perform(get("/api/requests/" + ID).with(account("different-account"))).andExpect(status().isNotFound());
        mvc.perform(cancellation().with(account("different-account")).with(csrf())).andExpect(status().isNotFound());
        mvc.perform(get("/api/requests/" + ID).with(account(OWNER))).andExpect(status().isOk());
        verify(requests, never()).save(any(CollectionRequest.class));
    }

    @Test
    void recordsCancellationOnlyOnceAndRejectsSchedulingConflict() throws Exception {
        var request = savedRequest();
        when(requests.findByIdAndUserId(ID, OWNER)).thenReturn(Optional.of(request));
        when(requests.save(request)).thenReturn(request);
        var owner = account(OWNER);

        mvc.perform(cancellation().with(owner)).andExpect(status().isForbidden());
        mvc.perform(cancellation().with(owner).with(csrf())).andExpect(status().isOk())
                .andExpect(jsonPath("$.summary.status").value("CANCELLED"))
                .andExpect(jsonPath("$.canCancel").value(false))
                .andExpect(jsonPath("$.activityHistory[1].action").value("CANCELLED"))
                .andExpect(jsonPath("$.activityHistory[1].previousStatus").value("PENDING"));
        mvc.perform(cancellation().with(owner).with(csrf())).andExpect(status().isOk())
                .andExpect(jsonPath("$.activityHistory.length()").value(2));
        ReflectionTestUtils.setField(request, "status", CollectionRequest.Status.SCHEDULED);
        mvc.perform(cancellation().with(owner).with(csrf())).andExpect(status().isConflict());
        verify(requests).save(request);
    }

    @Test
    void mapsEmbeddedDevicesAndHistoryWithDecimalWeight() throws Exception {
        var converter = mongoConverter();
        var device = new CollectionRequest.Device("laptop-1", "Dell Latitude", DeviceCategory.LAPTOPS_AND_TABLETS,
                "Dell", null, CollectionRequest.Condition.WORKING, 1, new BigDecimal("2.125"), null, null);
        var request = new CollectionRequest("SC-2026-123456", OWNER, "Vishnu", approvedCenter(true, true), KEY,
                "fingerprint", List.of(device), RecyclingCenter.CollectionMethod.DROP_OFF, null, null, TOMORROW.toString(), null);
        request.accept(OPERATOR, "Tharan");
        request.schedule(OPERATOR, "Tharan", TOMORROW.toString(), "Bring the charger");
        request.cancel(OPERATOR, "Tharan", "Cancelled after calling the owner");

        var stored = new Document();
        converter.write(request, stored);
        assertThat(stored.getList("devices", Document.class).getFirst().get("estimatedWeightKg"))
                .isEqualTo(new Decimal128(new BigDecimal("2.125")));
        stored.getList("devices", Document.class).getFirst().remove("processingOutcomes");
        var restored = converter.read(CollectionRequest.class, stored);
        assertThat(restored.getPreferredDate()).isEqualTo(TOMORROW.toString());
        assertThat(restored.getScheduledDate()).isEqualTo(TOMORROW.toString());
        assertThat(restored.getCollectionInstructions()).isEqualTo("Bring the charger");
        assertThat(restored.getDevices()).containsExactly(device);
        assertThat(restored.getActivityHistory()).extracting(CollectionRequest.Activity::action)
                .containsExactly(CollectionRequest.Action.SUBMITTED, CollectionRequest.Action.ACCEPTED,
                        CollectionRequest.Action.SCHEDULED, CollectionRequest.Action.CANCELLED);
    }

    @Test
    void centerAcceptsAndSchedulesAndOwnerSeesTheConfirmedDateAndHistory() throws Exception {
        var request = savedRequest();
        assign(request, approvedCenter(true, true));
        var staff = account(OPERATOR, User.Role.CENTER_STAFF);
        when(requests.findByIdAndUserId(ID, OWNER)).thenReturn(Optional.of(request));

        mvc.perform(get("/api/requests/" + ID).with(staff)).andExpect(status().isOk())
                .andExpect(jsonPath("$.staffActions[0]").value("ACCEPT"))
                .andExpect(jsonPath("$.assignedToCenter").value(true));
        mvc.perform(action("accept").with(staff).with(csrf())).andExpect(status().isOk())
                .andExpect(jsonPath("$.summary.status").value("ACCEPTED"))
                .andExpect(jsonPath("$.staffActions[0]").value("SCHEDULE"));
        mvc.perform(action("schedule").with(staff).with(csrf()).content(scheduleBody(TOMORROW)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.summary.status").value("SCHEDULED"));
        mvc.perform(get("/api/requests/" + ID).with(account(OWNER))).andExpect(status().isOk())
                .andExpect(jsonPath("$.summary.scheduledDate").value(TOMORROW.toString()))
                .andExpect(jsonPath("$.collectionInstructions").value("Call before arriving"))
                .andExpect(jsonPath("$.activityHistory[1].action").value("ACCEPTED"))
                .andExpect(jsonPath("$.activityHistory[2].action").value("SCHEDULED"))
                .andExpect(jsonPath("$.activityHistory[2].performedBy").value(OPERATOR))
                .andExpect(jsonPath("$.centerPhone").value("024 123 4567"))
                .andExpect(jsonPath("$.staffActions").isEmpty());
        verify(requests, times(2)).save(request);
    }

    @Test
    void rejectsPendingRequestWithAReasonAndPreventsFurtherTransitions() throws Exception {
        var request = savedRequest();
        assign(request, approvedCenter(true, true));
        var staff = account(OPERATOR, User.Role.CENTER_STAFF);

        mvc.perform(action("reject").with(staff).with(csrf()).content("{\"reason\":\" \"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(action("reject").with(staff).with(csrf()).content("{\"reason\":\"Collection unavailable\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.summary.status").value("REJECTED"))
                .andExpect(jsonPath("$.rejectionReason").value("Collection unavailable"))
                .andExpect(jsonPath("$.activityHistory[1].newStatus").value("REJECTED"));
        mvc.perform(action("accept").with(staff).with(csrf())).andExpect(status().isConflict());
        verify(requests).save(request);
    }

    @Test
    void validatesScheduleStateDayAndCollectionMethod() throws Exception {
        var request = savedRequest();
        assign(request, approvedCenter(true, true));
        var staff = account(OPERATOR, User.Role.CENTER_STAFF);

        mvc.perform(action("schedule").with(staff).with(csrf()).content(scheduleBody(TOMORROW)))
                .andExpect(status().isConflict());
        request.accept(OPERATOR, "Tharan");
        mvc.perform(action("schedule").with(staff).with(csrf()).content(scheduleBody(TOMORROW.minusDays(2))))
                .andExpect(status().isBadRequest());
        when(centers.findByOwnerId(OPERATOR)).thenReturn(Optional.of(approvedCenter(false, true)));
        mvc.perform(action("schedule").with(staff).with(csrf()).content(scheduleBody(TOMORROW)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value("This center does not offer pickup."));
        verify(requests, never()).save(any(CollectionRequest.class));
    }

    @Test
    void listsAssignedRequestsAndPreventsCenterAndUserOverreach() throws Exception {
        var request = savedRequest();
        assign(request, approvedCenter(true, true));
        when(mongo.find(any(Query.class), eq(CollectionRequest.class))).thenReturn(List.of(request));
        var staff = account(OPERATOR, User.Role.CENTER_STAFF);
        var owner = account(OWNER);

        mvc.perform(get("/api/requests").param("assigned", "true").param("status", "PENDING").with(staff))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items[0].id").value(ID))
                .andExpect(jsonPath("$.items[0].collectionAddress").doesNotExist());
        var query = ArgumentCaptor.forClass(Query.class);
        verify(mongo).find(query.capture(), eq(CollectionRequest.class));
        assertThat(query.getValue().getQueryObject()).containsEntry("centerId", "center-1")
                .containsEntry("status", CollectionRequest.Status.PENDING);
        mvc.perform(get("/api/requests").param("assigned", "true").with(owner)).andExpect(status().isForbidden());
        mvc.perform(action("accept").with(owner).with(csrf())).andExpect(status().isForbidden());

        var anotherCenter = approvedCenter(true, true);
        ReflectionTestUtils.setField(anotherCenter, "id", "center-2");
        when(centers.findByOwnerId("other-operator")).thenReturn(Optional.of(anotherCenter));
        var otherStaff = account("other-operator", User.Role.CENTER_STAFF);
        mvc.perform(get("/api/requests/" + ID).with(otherStaff)).andExpect(status().isNotFound());
        mvc.perform(action("accept").with(otherStaff).with(csrf())).andExpect(status().isNotFound());
        verify(requests, never()).save(any(CollectionRequest.class));
    }

    @Test
    void combinesLiteralSearchWithStatusAndInclusiveColomboDatesBeforePagination() throws Exception {
        when(mongo.count(any(Query.class), eq(CollectionRequest.class))).thenReturn(21L);
        when(mongo.find(any(Query.class), eq(CollectionRequest.class))).thenReturn(List.of(savedRequest()));
        mvc.perform(get("/api/requests").with(account(OWNER)).param("search", "SC.*")
                .param("status", "COMPLETED").param("from", "2026-11-29").param("to", "2026-11-29").param("page", "1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.page").value(1)).andExpect(jsonPath("$.totalPages").value(2));

        var count = ArgumentCaptor.forClass(Query.class);
        var page = ArgumentCaptor.forClass(Query.class);
        verify(mongo).count(count.capture(), eq(CollectionRequest.class));
        verify(mongo).find(page.capture(), eq(CollectionRequest.class));
        Document filters = count.getValue().getQueryObject();
        assertThat(filters).containsEntry("userId", OWNER).containsEntry("status", CollectionRequest.Status.COMPLETED);
        assertThat(filters.get("createdAt", Document.class))
                .containsEntry("$gte", Instant.parse("2026-11-28T18:30:00Z"))
                .containsEntry("$lt", Instant.parse("2026-11-29T18:30:00Z"));
        var term = (java.util.regex.Pattern) filters.getList("$or", Document.class).getFirst().get("requestNumber");
        assertThat(term.matcher("sc.*").find()).isTrue();
        assertThat(term.matcher("SC-2026").find()).isFalse();
        assertThat(page.getValue().getQueryObject()).isEqualTo(filters);
        assertThat(page.getValue().getSkip()).isEqualTo(12);
    }

    @Test
    void rejectsInvalidSearchDatesAndLetsAdminsReviewRequestsWithoutChangingThem() throws Exception {
        var admin = account("reviewer", User.Role.ADMIN);
        when(requests.findById(ID)).thenReturn(Optional.of(savedRequest()));
        mvc.perform(get("/api/requests").with(admin).param("from", "2026-11-30").param("to", "2026-11-29"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("The end date must be on or after the start date."));
        mvc.perform(get("/api/requests").with(admin).param("search", "x".repeat(101))).andExpect(status().isBadRequest());
        mvc.perform(get("/api/requests").with(admin)).andExpect(status().isOk());
        var scope = ArgumentCaptor.forClass(Query.class);
        verify(mongo).find(scope.capture(), eq(CollectionRequest.class));
        assertThat(scope.getValue().getQueryObject()).isEmpty();
        mvc.perform(get("/api/requests/" + ID).with(admin)).andExpect(status().isOk())
                .andExpect(jsonPath("$.canCancel").value(false))
                .andExpect(jsonPath("$.staffActions").isEmpty())
                .andExpect(jsonPath("$.collectionAddress").doesNotExist())
                .andExpect(jsonPath("$.contactPhone").doesNotExist());
        mvc.perform(action("accept").with(admin).with(csrf())).andExpect(status().isForbidden());
    }

    @Test
    void suspendedCenterCanCoordinateCancellationButCannotAcceptOrSchedule() throws Exception {
        var center = approvedCenter(true, true);
        center.recordDecision(RecyclingCenter.VerificationStatus.SUSPENDED, "admin", null);
        var request = savedRequest();
        assign(request, center);
        when(requests.findByIdAndUserId(ID, OWNER)).thenReturn(Optional.of(request));
        var staff = account(OPERATOR, User.Role.CENTER_STAFF);

        mvc.perform(action("accept").with(staff).with(csrf())).andExpect(status().isConflict());
        request.accept(OPERATOR, "Tharan");
        mvc.perform(action("schedule").with(staff).with(csrf()).content(scheduleBody(TOMORROW)))
                .andExpect(status().isConflict());
        request.schedule(OPERATOR, "Tharan", TOMORROW.toString(), null);
        mvc.perform(cancellation().with(account(OWNER)).with(csrf())).andExpect(status().isConflict());
        mvc.perform(action("cancel").with(staff).with(csrf()).content("{}"))
                .andExpect(status().isBadRequest());
        mvc.perform(cancellation().with(staff).with(csrf())).andExpect(status().isOk())
                .andExpect(jsonPath("$.summary.status").value("CANCELLED"))
                .andExpect(jsonPath("$.activityHistory[3].performedBy").value(OPERATOR));
        verify(requests).save(request);
    }

    @Test
    void suspendedCenterCanCancelAcceptedRequestWithReason() throws Exception {
        var center = approvedCenter(true, true);
        center.recordDecision(RecyclingCenter.VerificationStatus.SUSPENDED, "admin", null);
        var request = savedRequest();
        request.accept(OPERATOR, "Tharan");
        assign(request, center);
        var staff = account(OPERATOR, User.Role.CENTER_STAFF);

        mvc.perform(get("/api/requests/" + ID).with(staff))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.staffActions[0]").value("CANCEL"));
        mvc.perform(action("cancel").with(staff).with(csrf()).content("{}"))
                .andExpect(status().isBadRequest());
        mvc.perform(cancellation().with(staff).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.summary.status").value("CANCELLED"));
        verify(requests).save(request);
    }

    @Test
    void reportsConcurrentStateChangesWithoutRetryingTheStaleWrite() throws Exception {
        var request = savedRequest();
        assign(request, approvedCenter(true, true));
        when(requests.save(request)).thenThrow(new OptimisticLockingFailureException("Concurrent cancellation"));
        mvc.perform(action("accept").with(account(OPERATOR, User.Role.CENTER_STAFF)).with(csrf()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("This record changed. Refresh and try again."));
        verify(requests).save(request);
    }

    @Test
    void recordsActualReceiptBeforeStaffCanStartProcessing() throws Exception {
        var request = scheduledDevices();
        assign(request, approvedCenter(true, true));
        var staff = account(OPERATOR, User.Role.CENTER_STAFF);

        mvc.perform(action("processing").with(staff).with(csrf())).andExpect(status().isConflict());
        mvc.perform(action("receive").with(account(OWNER)).with(csrf()).content(RECEIPT)).andExpect(status().isForbidden());
        mvc.perform(action("receive").with(staff).with(csrf()).content(RECEIPT))
                .andExpect(status().isOk()).andExpect(jsonPath("$.summary.status").value("RECEIVED"))
                .andExpect(jsonPath("$.devices[0].requestedQuantity").value(4))
                .andExpect(jsonPath("$.devices[0].receivedQuantity").value(3))
                .andExpect(jsonPath("$.devices[0].estimatedWeightKg").value(6))
                .andExpect(jsonPath("$.devices[0].measuredWeightKg").value(5.125))
                .andExpect(jsonPath("$.devices[0].discrepancyNotes").value("Only three laptops delivered"))
                .andExpect(jsonPath("$.receivedAt").isString())
                .andExpect(jsonPath("$.staffActions[0]").value("START_PROCESSING"));
        mvc.perform(action("processing").with(staff).with(csrf())).andExpect(status().isOk())
                .andExpect(jsonPath("$.summary.status").value("PROCESSING"))
                .andExpect(jsonPath("$.staffActions[0]").value("RECORD_OUTCOMES"));
        verify(requests, times(2)).save(request);
    }

    @Test
    void rejectsInvalidReceiptAndRequiresDiscrepancyNotes() throws Exception {
        var request = scheduledDevices();
        assign(request, approvedCenter(true, true));
        var staff = account(OPERATOR, User.Role.CENTER_STAFF);

        mvc.perform(action("receive").with(staff).with(csrf()).content(RECEIPT.replace("5.125", "-5.125")))
                .andExpect(status().isBadRequest());
        mvc.perform(action("receive").with(staff).with(csrf()).content(RECEIPT.replace("Only three laptops delivered", " ")))
                .andExpect(status().isBadRequest());
        mvc.perform(action("receive").with(staff).with(csrf()).content(RECEIPT.replace("phone-1", "laptop-1")))
                .andExpect(status().isBadRequest());
        String zeroWithWeight = RECEIPT.replace("\"quantity\":1,\"weightKg\":0.4",
                "\"quantity\":0,\"weightKg\":0.4,\"discrepancyNotes\":\"Not delivered\"");
        mvc.perform(action("receive").with(staff).with(csrf()).content(zeroWithWeight))
                .andExpect(status().isBadRequest());
        String positiveWithZeroWeight = RECEIPT.replace("\"weightKg\":0.4", "\"weightKg\":0");
        mvc.perform(action("receive").with(staff).with(csrf()).content(positiveWithZeroWeight))
                .andExpect(status().isBadRequest());
        verify(requests, never()).save(any(CollectionRequest.class));
    }

    @Test
    void returnsConsistentJsonErrorsForMissingHeadersAndBadParameters() throws Exception {
        var owner = account(OWNER);
        mvc.perform(post("/api/requests").contentType(MediaType.APPLICATION_JSON).content(PICKUP)
                        .with(owner).with(csrf()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").exists());
        mvc.perform(get("/api/requests").param("status", "UNKNOWN").with(owner))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").exists());
    }

    @Test
    void redactsCollectionInstructionsFromAdminActivityHistory() throws Exception {
        var request = savedRequest();
        request.accept(OPERATOR, "Tharan");
        request.schedule(OPERATOR, "Tharan", TOMORROW.toString(), "Private gate code 1234");
        when(requests.findById(ID)).thenReturn(Optional.of(request));

        mvc.perform(get("/api/requests/" + ID).with(account("reviewer", User.Role.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.collectionInstructions").doesNotExist())
                .andExpect(jsonPath("$.activityHistory[2].action").value("SCHEDULED"))
                .andExpect(jsonPath("$.activityHistory[2].notes").doesNotExist());
    }

    @Test
    void rejectsOutcomeTotalsAboveReceiptAndDatesOutsideTheProcessingPeriod() throws Exception {
        var request = processingDevices();
        assign(request, approvedCenter(true, true));
        var staff = account(OPERATOR, User.Role.CENTER_STAFF);
        LocalDate today = TOMORROW.minusDays(1);

        mvc.perform(outcomes(outcomeBody(0, outcome("REUSED", 4, "1", today), "")).with(staff).with(csrf()))
                .andExpect(status().isBadRequest());
        String excessiveWeight = outcome("REUSED", 1, "3", today) + "," + outcome("RECYCLED", 1, "3", today);
        mvc.perform(outcomes(outcomeBody(0, excessiveWeight, "")).with(staff).with(csrf())).andExpect(status().isBadRequest());
        mvc.perform(outcomes(outcomeBody(0, outcome("REUSED", 1, "1", TOMORROW), "")).with(staff).with(csrf()))
                .andExpect(status().isBadRequest());
        mvc.perform(outcomes(outcomeBody(0, outcome("REUSED", 1, "1", today.minusDays(1)), "")).with(staff).with(csrf()))
                .andExpect(status().isBadRequest());
        mvc.perform(outcomes(outcomeBody(0, "", "")).with(account(OWNER)).with(csrf())).andExpect(status().isForbidden());
        verify(requests, never()).save(any(CollectionRequest.class));
    }

    @Test
    void allowsPartialOutcomesButRejectsIncompleteCompletionAndStaleEdits() throws Exception {
        var request = processingDevices();
        ReflectionTestUtils.setField(request, "version", 2L);
        assign(request, approvedCenter(true, true));
        var staff = account(OPERATOR, User.Role.CENTER_STAFF);
        String reused = outcome("REUSED", 1, "1.5", TOMORROW.minusDays(1));

        mvc.perform(outcomes(outcomeBody(1, reused, "")).with(staff).with(csrf())).andExpect(status().isConflict());
        mvc.perform(outcomes(outcomeBody(2, reused, "")).with(staff).with(csrf())).andExpect(status().isOk())
                .andExpect(jsonPath("$.staffActions.length()").value(1));
        mvc.perform(action("complete").with(staff).with(csrf())).andExpect(status().isConflict());
        verify(requests).save(request);
    }

    @Test
    void savesSplitOutcomesOnceAndKeepsCompletedRecordsReadOnly() throws Exception {
        var request = processingDevices();
        assign(request, approvedCenter(true, true));
        when(requests.findByIdAndUserId(ID, OWNER)).thenReturn(Optional.of(request));
        var staff = account(OPERATOR, User.Role.CENTER_STAFF);
        LocalDate today = TOMORROW.minusDays(1);
        String laptops = String.join(",", outcome("REUSED", 1, "2", today), outcome("REPAIRED", 1, "1.5", today),
                outcome("RECYCLED", 1, "1.6", today));
        String body = outcomeBody(0, laptops, outcome("TRANSFERRED_FOR_TREATMENT", 1, "0.4", today));

        mvc.perform(outcomes(body).with(staff).with(csrf())).andExpect(status().isOk())
                .andExpect(jsonPath("$.devices[0].processingOutcomes.length()").value(3))
                .andExpect(jsonPath("$.devices[1].processingOutcomes[0].outcomeType").value("TRANSFERRED_FOR_TREATMENT"))
                .andExpect(jsonPath("$.staffActions[1]").value("COMPLETE"));
        mvc.perform(outcomes(body).with(staff).with(csrf())).andExpect(status().isOk())
                .andExpect(jsonPath("$.activityHistory.length()").value(6));
        mvc.perform(action("complete").with(staff).with(csrf())).andExpect(status().isOk())
                .andExpect(jsonPath("$.summary.status").value("COMPLETED"))
                .andExpect(jsonPath("$.completedAt").isString()).andExpect(jsonPath("$.staffActions").isEmpty());
        mvc.perform(get("/api/requests/" + ID).with(account(OWNER))).andExpect(status().isOk())
                .andExpect(jsonPath("$.devices[0].processingOutcomes[2].outcomeType").value("RECYCLED"))
                .andExpect(jsonPath("$.activityHistory[6].action").value("COMPLETED"));
        mvc.perform(action("complete").with(staff).with(csrf())).andExpect(status().isConflict());
        mvc.perform(outcomes(body).with(staff).with(csrf())).andExpect(status().isConflict());
        verify(requests, times(2)).save(request);

        var converter = mongoConverter();
        var stored = new Document();
        converter.write(request, stored);
        var device = stored.getList("devices", Document.class).getFirst();
        assertThat(device.get("measuredWeightKg")).isEqualTo(new Decimal128(new BigDecimal("5.125")));
        assertThat(device.getList("processingOutcomes", Document.class).getLast().get("weightKg"))
                .isEqualTo(new Decimal128(new BigDecimal("1.6")));
        var restored = converter.read(CollectionRequest.class, stored);
        assertThat(restored.allReceivedDevicesHaveOutcomes()).isTrue();
        assertThat(restored.getCompletedAt()).isNotNull();
    }

    private MockHttpServletRequestBuilder outcomes(String body) {
        return put("/api/requests/" + ID + "/outcomes").contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private static String outcomeBody(long version, String laptopOutcomes, String phoneOutcomes) {
        return """
                {"version":%d,"devices":[{"deviceId":"laptop-1","outcomes":[%s]},
                                          {"deviceId":"phone-1","outcomes":[%s]}]}
                """.formatted(version, laptopOutcomes, phoneOutcomes);
    }

    private static String outcome(String type, int quantity, String weight, LocalDate date) {
        return """
                {"outcomeType":"%s","quantity":%d,"weightKg":%s,"processedAt":"%s"}
                """.formatted(type, quantity, weight, date);
    }

    private static CollectionRequest scheduledDevices() {
        var laptop = new CollectionRequest.Device("laptop-1", "Dell Latitude", DeviceCategory.LAPTOPS_AND_TABLETS,
                "Dell", null, CollectionRequest.Condition.WORKING, 4, new BigDecimal("6"), null, null);
        var phone = new CollectionRequest.Device("phone-1", "Old phone", DeviceCategory.MOBILE_PHONES,
                null, null, CollectionRequest.Condition.NOT_WORKING, 1, null, null, null);
        var request = new CollectionRequest("SC-2026-123456", OWNER, "Vishnu", approvedCenter(true, true), KEY,
                "fingerprint", List.of(laptop, phone), RecyclingCenter.CollectionMethod.DROP_OFF, null, null, TOMORROW.toString(), null);
        ReflectionTestUtils.setField(request, "id", ID);
        ReflectionTestUtils.setField(request, "version", 0L);
        request.accept(OPERATOR, "Tharan");
        request.schedule(OPERATOR, "Tharan", TOMORROW.toString(), null);
        return request;
    }

    private static CollectionRequest processingDevices() {
        var request = scheduledDevices();
        var devices = request.getDevices();
        request.receive(List.of(devices.getFirst().withReceipt(3, new BigDecimal("5.125"), "Only three delivered"),
                devices.getLast().withReceipt(1, new BigDecimal("0.4"), null)), OPERATOR, "Tharan");
        request.startProcessing(OPERATOR, "Tharan");
        return request;
    }

    private static MappingMongoConverter mongoConverter() throws Exception {
        var context = new MongoMappingContext();
        var conversions = MongoCustomConversions.create(configuration -> { });
        context.setSimpleTypeHolder(conversions.getSimpleTypeHolder());
        context.afterPropertiesSet();
        var converter = new MappingMongoConverter(NoOpDbRefResolver.INSTANCE, context);
        converter.setCustomConversions(conversions);
        converter.afterPropertiesSet();
        return converter;
    }

    private MockHttpServletRequestBuilder submit(String body) {
        return post("/api/requests").header("Idempotency-Key", KEY).contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private MockHttpServletRequestBuilder cancellation() {
        return action("cancel").content("{\"reason\":\"I can reuse it\"}");
    }

    private MockHttpServletRequestBuilder action(String action) {
        return patch("/api/requests/" + ID + "/" + action).contentType(MediaType.APPLICATION_JSON);
    }

    private static String scheduleBody(LocalDate date) {
        return "{\"scheduledDate\":\"" + date + "\",\"instructions\":\"Call before arriving\"}";
    }

    private void assign(CollectionRequest request, RecyclingCenter center) {
        when(centers.findByOwnerId(OPERATOR)).thenReturn(Optional.of(center));
        when(requests.findByIdAndCenterId(ID, center.getId())).thenReturn(Optional.of(request));
        when(requests.save(request)).thenReturn(request);
    }

    private RequestPostProcessor account(String id) {
        return account(id, User.Role.USER);
    }

    private RequestPostProcessor account(String id, User.Role role) {
        User account = new User(id, "Vishnu", "vishnu@example.com", "test-hash",
                "077 123 4567", "Vavuniya", "Vavuniya", role);
        when(users.findActiveAccount(id)).thenReturn(Optional.of(account));
        when(users.effectiveRole(account)).thenReturn(role);
        when(users.profile(id)).thenReturn(UserDtos.Profile.from(account));
        return user(id).roles(role.name());
    }

    private static RecyclingCenter approvedCenter(boolean pickup, boolean dropOff) {
        var center = new RecyclingCenter("operator", "Vavuniya Green Technology Center", "Tharan",
                "center@example.com", "024 123 4567", "Vavuniya", "Vavuniya", "Station Road", "Weekdays",
                "Collects used electronics.", Set.of(DeviceCategory.MOBILE_PHONES, DeviceCategory.LAPTOPS_AND_TABLETS),
                Set.of(RecyclingCenter.Service.RECYCLING), pickup, dropOff, "");
        ReflectionTestUtils.setField(center, "id", "center-1");
        center.recordDecision(RecyclingCenter.VerificationStatus.APPROVED, "admin", null);
        center.activate();
        return center;
    }

    private static CollectionRequest savedRequest() {
        var request = new CollectionRequest("SC-2026-123456", OWNER, "Vishnu", approvedCenter(true, true),
                UUID.randomUUID().toString(), "fingerprint", List.of(), RecyclingCenter.CollectionMethod.PICKUP,
                "Station Road", "077 123 4567", TOMORROW.toString(), null);
        ReflectionTestUtils.setField(request, "id", ID);
        return request;
    }
}
