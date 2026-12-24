package com.chrononote.module.export.dto;

import com.alibaba.excel.annotation.ExcelProperty;

public class TransactionExcelRow {

    @ExcelProperty("交易编号")
    private String transactionNo;

    @ExcelProperty("交易日期")
    private String transactionDate;

    @ExcelProperty("类型")
    private String transactionType;

    @ExcelProperty("金额")
    private String amount;

    @ExcelProperty("币种")
    private String currencyCode;

    @ExcelProperty("分类")
    private String categoryName;

    @ExcelProperty("账户")
    private String accountName;

    @ExcelProperty("转入账户")
    private String toAccountName;

    @ExcelProperty("商户")
    private String merchant;

    @ExcelProperty("备注")
    private String remark;

    @ExcelProperty("状态")
    private String status;

    public String getTransactionNo() { return transactionNo; }
    public void setTransactionNo(String transactionNo) { this.transactionNo = transactionNo; }
    public String getTransactionDate() { return transactionDate; }
    public void setTransactionDate(String transactionDate) { this.transactionDate = transactionDate; }
    public String getTransactionType() { return transactionType; }
    public void setTransactionType(String transactionType) { this.transactionType = transactionType; }
    public String getAmount() { return amount; }
    public void setAmount(String amount) { this.amount = amount; }
    public String getCurrencyCode() { return currencyCode; }
    public void setCurrencyCode(String currencyCode) { this.currencyCode = currencyCode; }
    public String getCategoryName() { return categoryName; }
    public void setCategoryName(String categoryName) { this.categoryName = categoryName; }
    public String getAccountName() { return accountName; }
    public void setAccountName(String accountName) { this.accountName = accountName; }
    public String getToAccountName() { return toAccountName; }
    public void setToAccountName(String toAccountName) { this.toAccountName = toAccountName; }
    public String getMerchant() { return merchant; }
    public void setMerchant(String merchant) { this.merchant = merchant; }
    public String getRemark() { return remark; }
    public void setRemark(String remark) { this.remark = remark; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
}
