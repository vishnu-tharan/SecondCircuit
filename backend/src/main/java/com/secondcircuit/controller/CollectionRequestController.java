package com.secondcircuit.controller;

import com.secondcircuit.dto.RequestDtos;
import com.secondcircuit.model.CollectionRequest.Status;
import com.secondcircuit.service.ApiException;
import com.secondcircuit.service.CollectionRequestService;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/requests")
public class CollectionRequestController {

    private final CollectionRequestService requests;

    public CollectionRequestController(CollectionRequestService requests) {
        this.requests = requests;
    }

    @PostMapping
    public ResponseEntity<RequestDtos.Details> create(Authentication account,
            @RequestHeader("Idempotency-Key") UUID submissionKey, @Valid @RequestBody RequestDtos.Create input) {
        var result = requests.create(account.getName(), submissionKey, input);
        return ResponseEntity.status(result.created() ? HttpStatus.CREATED : HttpStatus.OK).body(result.request());
    }

    @GetMapping
    public RequestDtos.RequestPage list(Authentication account, @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "false") boolean assigned, @RequestParam(required = false) Status status,
            @RequestParam(defaultValue = "") String search,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        var filters = new RequestDtos.Filters(search, status, from, to);
        if (assigned) {
            if (!isCenterStaff(account)) throw new ApiException(HttpStatus.FORBIDDEN, "Center staff access is required.");
            return requests.listAssigned(account.getName(), page, filters);
        }
        if (hasRole(account, "ROLE_ADMIN")) return requests.listForReview(page, filters);
        return requests.list(account.getName(), page, filters);
    }

    @GetMapping("/{id}")
    public RequestDtos.Details details(Authentication account, @PathVariable String id) {
        if (hasRole(account, "ROLE_ADMIN")) return requests.reviewDetails(id);
        return requests.details(account.getName(), id, isCenterStaff(account));
    }

    @PatchMapping("/{id}/accept")
    public RequestDtos.Details accept(Authentication account, @PathVariable String id) {
        return requests.accept(account.getName(), id);
    }

    @PatchMapping("/{id}/reject")
    public RequestDtos.Details reject(Authentication account, @PathVariable String id,
            @Valid @RequestBody RequestDtos.Rejection input) {
        return requests.reject(account.getName(), id, input);
    }

    @PatchMapping("/{id}/schedule")
    public RequestDtos.Details schedule(Authentication account, @PathVariable String id,
            @Valid @RequestBody RequestDtos.Schedule input) {
        return requests.schedule(account.getName(), id, input);
    }

    @PatchMapping("/{id}/cancel")
    public RequestDtos.Details cancel(Authentication account, @PathVariable String id,
            @Valid @RequestBody RequestDtos.Cancellation input) {
        return requests.cancel(account.getName(), id, input, isCenterStaff(account));
    }

    @PatchMapping("/{id}/receive")
    public RequestDtos.Details receive(Authentication account, @PathVariable String id,
            @Valid @RequestBody RequestDtos.Receipt input) {
        return requests.receive(account.getName(), id, input);
    }

    @PatchMapping("/{id}/processing")
    public RequestDtos.Details startProcessing(Authentication account, @PathVariable String id) {
        return requests.startProcessing(account.getName(), id);
    }

    @PutMapping("/{id}/outcomes")
    public RequestDtos.Details saveOutcomes(Authentication account, @PathVariable String id,
            @Valid @RequestBody RequestDtos.OutcomesUpdate input) {
        return requests.saveOutcomes(account.getName(), id, input);
    }

    @PatchMapping("/{id}/complete")
    public RequestDtos.Details complete(Authentication account, @PathVariable String id) {
        return requests.complete(account.getName(), id);
    }

    private static boolean isCenterStaff(Authentication account) {
        return hasRole(account, "ROLE_CENTER_STAFF");
    }

    private static boolean hasRole(Authentication account, String role) {
        return account.getAuthorities().stream().anyMatch(authority -> role.equals(authority.getAuthority()));
    }
}
