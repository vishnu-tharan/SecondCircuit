package com.secondcircuit.controller;

import com.secondcircuit.dto.RequestDtos;
import com.secondcircuit.service.CollectionRequestService;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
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
    public RequestDtos.RequestPage list(Authentication account, @RequestParam(defaultValue = "0") int page) {
        return requests.list(account.getName(), page);
    }

    @GetMapping("/{id}")
    public RequestDtos.Details details(Authentication account, @PathVariable String id) {
        return requests.details(account.getName(), id);
    }

    @PatchMapping("/{id}/cancel")
    public RequestDtos.Details cancel(Authentication account, @PathVariable String id,
            @Valid @RequestBody RequestDtos.Cancellation input) {
        return requests.cancel(account.getName(), id, input);
    }
}
