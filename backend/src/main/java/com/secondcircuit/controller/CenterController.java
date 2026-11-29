package com.secondcircuit.controller;

import com.secondcircuit.dto.CenterDtos;
import com.secondcircuit.model.DeviceCategory;
import com.secondcircuit.service.CenterService;
import jakarta.validation.Valid;
import java.util.Arrays;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class CenterController {

    private final CenterService centers;

    public CenterController(CenterService centers) {
        this.centers = centers;
    }

    @GetMapping("/api/categories")
    public List<CenterDtos.CategoryOption> categories() {
        return Arrays.stream(DeviceCategory.values())
                .map(CenterDtos.CategoryOption::from)
                .toList();
    }

    @GetMapping("/api/centers")
    public CenterDtos.DirectoryPage directory(@Valid @ModelAttribute CenterDtos.DirectoryFilters filters) {
        return centers.listPublicCenters(filters);
    }

    @GetMapping("/api/centers/{id}")
    public CenterDtos.PublicCenter details(@PathVariable String id) {
        return centers.publicCenter(id);
    }

    @PostMapping("/api/centers/apply")
    public ResponseEntity<CenterDtos.ApplicationStatus> apply(Authentication authentication,
            @Valid @RequestBody CenterDtos.ApplicationRequest input) {
        return ResponseEntity.status(HttpStatus.CREATED).body(centers.apply(authentication.getName(), input));
    }

    @GetMapping("/api/centers/my-center")
    public CenterDtos.OwnedCenter myCenter(Authentication authentication) {
        return centers.findOwnApplication(authentication.getName());
    }

    @PutMapping("/api/centers/my-center")
    public CenterDtos.OwnedCenter updateContact(Authentication authentication,
            @Valid @RequestBody CenterDtos.ContactUpdate input) {
        return centers.updateContact(authentication.getName(), input);
    }
}
