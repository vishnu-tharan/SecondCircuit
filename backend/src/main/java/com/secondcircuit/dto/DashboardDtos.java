package com.secondcircuit.dto;

import com.secondcircuit.model.CollectionRequest.Action;
import com.secondcircuit.model.CollectionRequest.Status;
import com.secondcircuit.model.User.Role;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public final class DashboardDtos {

    private DashboardDtos() {
    }

    public record RequestCounts(long total, long active, long pending, long accepted, long scheduled,
            long received, long processing, long completed) {
    }

    public record Impact(long completedRequests, long devicesReceived, long devicesReused, long devicesRepaired,
            long devicesRecycled, long devicesTransferred, BigDecimal receivedWeightKg, BigDecimal confirmedRecycledWeightKg) {
    }

    public record AdminCounts(long totalUsers, long activeUsers, long pendingApplications,
            long approvedActiveCenters, long suspendedCenters) {
    }

    public record RecentActivity(String requestId, String requestNumber, String centerName, Status status,
            Action action, Instant timestamp) {
    }

    public record Dashboard(Role role, String centerName, RequestCounts counts, Impact impact, AdminCounts admin,
            List<RecentActivity> recentActivity, List<RequestDtos.Summary> activeRequests) {
    }

    public record PublicImpact(long approvedActiveCenters, Impact impact) {
    }
}
