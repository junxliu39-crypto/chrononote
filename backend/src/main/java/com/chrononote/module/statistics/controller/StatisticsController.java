package com.chrononote.module.statistics.controller;

import com.chrononote.common.api.ApiResponse;
import com.chrononote.module.statistics.service.StatisticsService;
import com.chrononote.module.statistics.vo.CategoryStatsVO;
import com.chrononote.module.statistics.vo.OverviewStatsVO;
import com.chrononote.module.statistics.vo.TrendStatsVO;
import com.chrononote.security.CurrentUser;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/statistics")
public class StatisticsController {

    private final StatisticsService statisticsService;

    public StatisticsController(StatisticsService statisticsService) {
        this.statisticsService = statisticsService;
    }

    @GetMapping("/overview")
    public ApiResponse<OverviewStatsVO> overview(
            @AuthenticationPrincipal CurrentUser currentUser,
            @RequestParam Long bookId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate) {
        return ApiResponse.ok(statisticsService.overview(currentUser.userId(), bookId, startDate, endDate));
    }

    @GetMapping("/category")
    public ApiResponse<CategoryStatsVO> category(
            @AuthenticationPrincipal CurrentUser currentUser,
            @RequestParam Long bookId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(defaultValue = "EXPENSE") String type) {
        return ApiResponse.ok(statisticsService.categoryBreakdown(currentUser.userId(), bookId, startDate, endDate, type));
    }

    @GetMapping("/trend")
    public ApiResponse<TrendStatsVO> trend(
            @AuthenticationPrincipal CurrentUser currentUser,
            @RequestParam Long bookId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(defaultValue = "DAY") String granularity) {
        return ApiResponse.ok(statisticsService.trend(currentUser.userId(), bookId, startDate, endDate, granularity));
    }
}
