package com.chrononote.module.export.controller;

import com.chrononote.common.api.ErrorCode;
import com.chrononote.common.exception.BusinessException;
import com.chrononote.module.export.service.ExportService;
import com.chrononote.module.transaction.dto.TransactionQueryRequest;
import com.chrononote.security.CurrentUser;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;

@RestController
@RequestMapping("/api/export")
public class ExportController {

    private final ExportService exportService;

    public ExportController(ExportService exportService) {
        this.exportService = exportService;
    }

    @GetMapping("/transactions")
    public ResponseEntity<byte[]> exportTransactions(
            @AuthenticationPrincipal CurrentUser currentUser,
            @RequestParam Long bookId,
            @RequestParam(defaultValue = "csv") String format,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(required = false) String type,
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) Long accountId,
            @RequestParam(required = false) BigDecimal minAmount,
            @RequestParam(required = false) BigDecimal maxAmount,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "false") boolean includeReversed) {
        TransactionQueryRequest q = new TransactionQueryRequest(
                bookId, startDate, endDate, type, categoryId, accountId,
                minAmount, maxAmount, keyword, includeReversed, 1, 10000);
        String fmt = format.trim().toLowerCase();
        if ("csv".equals(fmt)) {
            byte[] bytes = exportService.exportCsv(currentUser.userId(), q);
            String filename = URLEncoder.encode("拾光记账账单.csv", StandardCharsets.UTF_8);
            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename*=UTF-8''" + filename)
                    .contentType(MediaType.parseMediaType("text/csv;charset=UTF-8"))
                    .body(bytes);
        } else if ("xlsx".equals(fmt)) {
            byte[] bytes = exportService.exportXlsx(currentUser.userId(), q);
            String filename = URLEncoder.encode("拾光记账账单.xlsx", StandardCharsets.UTF_8);
            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename*=UTF-8''" + filename)
                    .contentType(MediaType.parseMediaType(
                            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                    .body(bytes);
        }
        throw new BusinessException(ErrorCode.BAD_REQUEST, "仅支持 csv 或 xlsx 导出格式");
    }
}
