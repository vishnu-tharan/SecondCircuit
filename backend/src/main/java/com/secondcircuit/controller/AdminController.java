package com.secondcircuit.controller;

import com.secondcircuit.dto.CenterDtos;
import com.secondcircuit.dto.UserDtos;
import com.secondcircuit.service.ApiException;
import com.secondcircuit.service.CenterService;
import com.secondcircuit.service.UserService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin")
public class AdminController {

    private static final int PAGE_SIZE = 20;
    private final UserService users;
    private final CenterService centers;

    public AdminController(UserService users, CenterService centers) {
        this.users = users;
        this.centers = centers;
    }

    @GetMapping("/users")
    public Results<UserDtos.AccountSummary> listUsers(@RequestParam(defaultValue = "") String search,
            @RequestParam(defaultValue = "0") int page) {
        if (search.length() > 254) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Use up to 254 characters to search.");
        }
        return Results.from(users.listAccounts(search, pageRequest(page, Sort.by("name", "id"))));
    }

    @PatchMapping("/users/{id}/status")
    public UserDtos.AccountSummary changeAccountStatus(@PathVariable String id, Authentication reviewer,
            @Valid @RequestBody UserDtos.AccountStatus input) {
        return users.changeAccountStatus(id, reviewer.getName(), input.active());
    }

    @GetMapping("/centers")
    public Results<CenterDtos.Review> listCenters(@RequestParam(defaultValue = "0") int page) {
        return Results.from(centers.listApplications(pageRequest(page, Sort.by(Sort.Direction.DESC, "createdAt", "id"))));
    }

    @PatchMapping("/centers/{id}/approve")
    public CenterDtos.Review approve(@PathVariable String id, Authentication reviewer) {
        return centers.approve(id, reviewer.getName());
    }

    @PatchMapping("/centers/{id}/reject")
    public CenterDtos.Review reject(@PathVariable String id, Authentication reviewer,
            @Valid @RequestBody CenterDtos.Rejection input) {
        return centers.reject(id, reviewer.getName(), input.reason());
    }

    @PatchMapping("/centers/{id}/suspend")
    public CenterDtos.Review suspend(@PathVariable String id, Authentication reviewer) {
        return centers.suspend(id, reviewer.getName());
    }

    @PatchMapping("/centers/{id}/reactivate")
    public CenterDtos.Review reactivate(@PathVariable String id, Authentication reviewer) {
        return centers.reactivate(id, reviewer.getName());
    }

    private static PageRequest pageRequest(int page, Sort sort) {
        if (page < 0 || page > Integer.MAX_VALUE / PAGE_SIZE) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Choose a valid page.");
        }
        return PageRequest.of(page, PAGE_SIZE, sort);
    }

    public record Results<T>(List<T> items, int page, int totalPages) {
        static <T> Results<T> from(Page<T> page) {
            return new Results<>(page.getContent(), page.getNumber(), page.getTotalPages());
        }
    }
}
