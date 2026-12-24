package com.chrononote.module.export.service;

import com.alibaba.excel.EasyExcel;
import com.chrononote.common.util.MoneyUtils;
import com.chrononote.module.export.dto.TransactionExcelRow;
import com.chrononote.module.transaction.dto.TransactionQueryRequest;
import com.chrononote.module.transaction.service.TransactionApplicationService;
import com.chrononote.module.transaction.vo.TransactionVO;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.format.DateTimeFormatter;
import java.util.List;

@Service
public class ExportService {

    private static final DateTimeFormatter DT_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final String CSV_HEADER = "交易编号,交易日期,类型,金额,币种,分类,账户,转入账户,商户,备注,状态\n";

    private final TransactionApplicationService transactionService;

    public ExportService(TransactionApplicationService transactionService) {
        this.transactionService = transactionService;
    }

    public byte[] exportCsv(Long userId, TransactionQueryRequest query) {
        List<TransactionVO> list = transactionService.listForExport(userId, query);
        StringBuilder sb = new StringBuilder();
        sb.append('\uFEFF'); // UTF-8 BOM for Excel compatibility
        sb.append(CSV_HEADER);
        for (TransactionVO tx : list) {
            sb.append(csvCell(tx.transactionNo())).append(',')
                    .append(csvCell(formatDate(tx))).append(',')
                    .append(csvCell(tx.transactionType())).append(',')
                    .append(csvCell(MoneyUtils.format(tx.amount()))).append(',')
                    .append(csvCell(tx.currencyCode())).append(',')
                    .append(csvCell(tx.categoryName())).append(',')
                    .append(csvCell(tx.fromAccountName() != null ? tx.fromAccountName() : tx.accountName())).append(',')
                    .append(csvCell(tx.toAccountName())).append(',')
                    .append(csvCell(tx.merchant())).append(',')
                    .append(csvCell(tx.remark())).append(',')
                    .append(csvCell(tx.status())).append('\n');
        }
        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }

    public byte[] exportXlsx(Long userId, TransactionQueryRequest query) {
        List<TransactionVO> list = transactionService.listForExport(userId, query);
        List<TransactionExcelRow> rows = list.stream().map(this::toExcelRow).toList();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        EasyExcel.write(out, TransactionExcelRow.class)
                .sheet("拾光记账账单")
                .doWrite(rows);
        return out.toByteArray();
    }

    private TransactionExcelRow toExcelRow(TransactionVO tx) {
        TransactionExcelRow row = new TransactionExcelRow();
        row.setTransactionNo(tx.transactionNo());
        row.setTransactionDate(formatDate(tx));
        row.setTransactionType(tx.transactionType());
        row.setAmount(MoneyUtils.format(tx.amount()));
        row.setCurrencyCode(tx.currencyCode());
        row.setCategoryName(tx.categoryName() != null ? tx.categoryName() : "");
        row.setAccountName(tx.fromAccountName() != null ? tx.fromAccountName() : safe(tx.accountName()));
        row.setToAccountName(safe(tx.toAccountName()));
        row.setMerchant(safe(tx.merchant()));
        row.setRemark(safe(tx.remark()));
        row.setStatus(tx.status());
        return row;
    }

    private String formatDate(TransactionVO tx) {
        return tx.transactionDate() == null ? "" : DT_FMT.format(tx.transactionDate());
    }

    private String safe(String v) {
        return v == null ? "" : v;
    }

    private String csvCell(String raw) {
        if (raw == null) {
            return "";
        }
        String value = raw;
        String stripped = value.stripLeading();
        if (!stripped.isEmpty()) {
            char first = stripped.charAt(0);
            if (first == '=' || first == '+' || first == '-' || first == '@' || first == '\t' || first == '\r') {
                value = "'" + value;
            }
        }
        if (value.contains(",") || value.contains("\"") || value.contains("\n") || value.contains("\r")) {
            return "\"" + value.replace("\"", "\"\"") + "\"";
        }
        return value;
    }
}
