package com.chrononote.module.transaction.vo;

import java.util.List;

public record TransactionDetailVO(
        TransactionVO transaction,
        List<OperationLogVO> operationLogs
) {}
