package com.chrononote.module.idempotency.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.chrononote.common.api.ErrorCode;
import com.chrononote.common.exception.BusinessException;
import com.chrononote.module.idempotency.entity.AppIdempotencyKey;
import com.chrononote.module.idempotency.mapper.AppIdempotencyKeyMapper;
import org.springframework.stereotype.Service;

import java.util.Optional;

@Service
public class IdempotencyService {

    private final AppIdempotencyKeyMapper mapper;

    public IdempotencyService(AppIdempotencyKeyMapper mapper) {
        this.mapper = mapper;
    }

    public String normalizeKey(String rawKey) {
        if (rawKey == null || rawKey.isBlank()) {
            return null;
        }
        String trimmed = rawKey.trim();
        if (trimmed.length() > 128) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "Idempotency-Key长度不能超过128字符");
        }
        return trimmed;
    }

    public Optional<AppIdempotencyKey> findExisting(Long userId, String key, String expectedPath) {
        if (key == null) {
            return Optional.empty();
        }
        AppIdempotencyKey row = mapper.selectOne(new LambdaQueryWrapper<AppIdempotencyKey>()
                .eq(AppIdempotencyKey::getUserId, userId)
                .eq(AppIdempotencyKey::getIdempotencyKey, key));
        if (row != null && expectedPath != null && !expectedPath.equals(row.getRequestPath())) {
            throw new BusinessException(ErrorCode.CONFLICT, "Idempotency-Key已用于其他请求，请更换新键");
        }
        return Optional.ofNullable(row);
    }

    public void save(Long userId, String key, String path, int status, String responseBody) {
        if (key == null) {
            return;
        }
        AppIdempotencyKey row = new AppIdempotencyKey();
        row.setUserId(userId);
        row.setIdempotencyKey(key);
        row.setRequestPath(path);
        row.setResponseStatus(status);
        row.setResponseBody(responseBody);
        mapper.insert(row);
    }
}
