package com.chrononote.module.audit.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.chrononote.module.audit.entity.AppOperationLog;
import com.chrononote.module.audit.mapper.AppOperationLogMapper;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class OperationLogService {

    private final AppOperationLogMapper operationLogMapper;
    private final ObjectMapper objectMapper;

    public OperationLogService(AppOperationLogMapper operationLogMapper, ObjectMapper objectMapper) {
        this.operationLogMapper = operationLogMapper;
        this.objectMapper = objectMapper;
    }

    public void record(Long bookId, Long userId, String targetType, Long targetId,
                       String action, Object beforeObj, Object afterObj, String reason) {
        AppOperationLog log = new AppOperationLog();
        log.setBookId(bookId);
        log.setUserId(userId);
        log.setTargetType(targetType);
        log.setTargetId(targetId);
        log.setAction(action);
        log.setBeforeSnapshot(toJson(beforeObj));
        log.setAfterSnapshot(toJson(afterObj));
        log.setReason(reason);
        operationLogMapper.insert(log);
    }

    public List<AppOperationLog> listByTarget(String targetType, Long targetId) {
        return operationLogMapper.selectList(new LambdaQueryWrapper<AppOperationLog>()
                .eq(AppOperationLog::getTargetType, targetType)
                .eq(AppOperationLog::getTargetId, targetId)
                .orderByDesc(AppOperationLog::getCreatedAt)
                .orderByDesc(AppOperationLog::getId));
    }

    private String toJson(Object obj) {
        if (obj == null) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (JsonProcessingException ex) {
            return String.valueOf(obj);
        }
    }
}
