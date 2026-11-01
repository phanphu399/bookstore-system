package com.bookstore.admin;

import com.bookstore.admin.dto.DashboardResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Dashboard quản trị (docs/07 §3) — yêu cầu {@code dashboard:view}. */
@RestController
@RequestMapping("/api/admin")
@Tag(name = "Admin", description = "Dashboard quản trị (ADMIN, dashboard:view)")
public class DashboardController {

    private final DashboardService dashboardService;

    public DashboardController(DashboardService dashboardService) {
        this.dashboardService = dashboardService;
    }

    @Operation(summary = "Thống kê tổng quan")
    @GetMapping("/dashboard")
    public DashboardResponse dashboard() {
        return dashboardService.get();
    }
}