package com.chrononote.module.transaction.vo;

import java.time.LocalDateTime;

public record OperationLogVO(
        Long id,
        String action,
        String beforeSnapshot,
        String afterSnapshot,
        String reason,
        LocalDateTime createdAt
) {}
