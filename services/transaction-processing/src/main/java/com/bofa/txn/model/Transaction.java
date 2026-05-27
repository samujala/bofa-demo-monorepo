package com.bofa.txn.model;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Core transaction model for retail banking operations.
 * Subject to OCC Regulation E compliance requirements.
 */
public class Transaction {

    public enum TransactionType {
        DEBIT, CREDIT, TRANSFER, WIRE, ACH, BILL_PAY
    }

    public enum TransactionStatus {
        PENDING, APPROVED, DECLINED, FLAGGED, REVERSED
    }

    private String transactionId;
    private String accountNumber;
    private String routingNumber;
    private BigDecimal amount;
    private String currency;
    private TransactionType type;
    private TransactionStatus status;
    private String description;
    private String merchantName;
    private String customerSsn;
    private String customerName;
    private String customerEmail;
    private Instant timestamp;
    private String originatingIp;
    private String deviceFingerprint;
    private boolean internationalFlag;

    public Transaction() {
        this.timestamp = Instant.now();
        this.currency = "USD";
        this.status = TransactionStatus.PENDING;
    }

    // --- Getters and Setters ---

    public String getTransactionId() { return transactionId; }
    public void setTransactionId(String transactionId) { this.transactionId = transactionId; }

    public String getAccountNumber() { return accountNumber; }
    public void setAccountNumber(String accountNumber) { this.accountNumber = accountNumber; }

    public String getRoutingNumber() { return routingNumber; }
    public void setRoutingNumber(String routingNumber) { this.routingNumber = routingNumber; }

    public BigDecimal getAmount() { return amount; }
    public void setAmount(BigDecimal amount) { this.amount = amount; }

    public String getCurrency() { return currency; }
    public void setCurrency(String currency) { this.currency = currency; }

    public TransactionType getType() { return type; }
    public void setType(TransactionType type) { this.type = type; }

    public TransactionStatus getStatus() { return status; }
    public void setStatus(TransactionStatus status) { this.status = status; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public String getMerchantName() { return merchantName; }
    public void setMerchantName(String merchantName) { this.merchantName = merchantName; }

    public String getCustomerSsn() { return customerSsn; }
    public void setCustomerSsn(String customerSsn) { this.customerSsn = customerSsn; }

    public String getCustomerName() { return customerName; }
    public void setCustomerName(String customerName) { this.customerName = customerName; }

    public String getCustomerEmail() { return customerEmail; }
    public void setCustomerEmail(String customerEmail) { this.customerEmail = customerEmail; }

    public Instant getTimestamp() { return timestamp; }
    public void setTimestamp(Instant timestamp) { this.timestamp = timestamp; }

    public String getOriginatingIp() { return originatingIp; }
    public void setOriginatingIp(String originatingIp) { this.originatingIp = originatingIp; }

    public String getDeviceFingerprint() { return deviceFingerprint; }
    public void setDeviceFingerprint(String deviceFingerprint) { this.deviceFingerprint = deviceFingerprint; }

    public boolean isInternationalFlag() { return internationalFlag; }
    public void setInternationalFlag(boolean internationalFlag) { this.internationalFlag = internationalFlag; }
}
