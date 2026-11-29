package com.secondcircuit.controller;

import com.secondcircuit.dto.DashboardDtos;
import com.secondcircuit.service.DashboardService;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class DashboardController {

    private final DashboardService dashboards;

    public DashboardController(DashboardService dashboards) {
        this.dashboards = dashboards;
    }

    @GetMapping("/api/dashboard")
    public DashboardDtos.Dashboard dashboard(Authentication account, @RequestParam(defaultValue = "false") boolean personal) {
        return dashboards.dashboard(account.getName(), personal);
    }

    @GetMapping("/api/impact")
    public DashboardDtos.PublicImpact impact() {
        return dashboards.publicImpact();
    }
}
