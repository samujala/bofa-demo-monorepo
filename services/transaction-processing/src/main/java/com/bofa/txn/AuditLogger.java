package com.bofa.txn;

import com.bofa.txn.model.Transaction;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.LinkedHashMap;

/**
 * Emits structured audit events for transaction lifecycle changes.
 *
 * Compliance: SOX Section 404, OCC Heightened Standards (12 CFR 30),
 * internal audit trail requirements.
 *
 * All transaction state changes MUST produce an audit record.
 * Audit writes MUST NOT silently fail — failures must be escalated.
 * PII in audit records MUST be masked via PiiMaskingService.
 */
public class AuditLogger {

    public enum AuditEventType {
        TRANSACTION_CREATED,
        TRANSACTION_VALIDATED,
        TRANSACTION_APPROVED,
        TRANSACTION_DECLINED,
        TRANSACTION_FLAGGED,
        TRANSACTION_REVERSED,
        VALIDATION_ERROR,
        SANCTIONS_CHECK_FAILED,
        VELOCITY_LIMIT_EXCEEDED
    }

    private final AuditEventSink eventSink;
    private final PiiMaskingService piiMaskingService;
    private static final DateTimeFormatter ISO_FORMATTER =
            DateTimeFormatter.ISO_INSTANT.withZone(ZoneOffset.UTC);

    public AuditLogger(AuditEventSink eventSink, PiiMaskingService piiMaskingService) {
        this.eventSink = eventSink;
        this.piiMaskingService = piiMaskingService;
    }

    /**
     * Logs a transaction audit event. PII is automatically masked.
     *
     * @throws AuditWriteException if the audit record cannot be persisted.
     *         Callers MUST handle this — silent audit failures violate SOX.
     */
    public void logTransactionEvent(AuditEventType eventType, Transaction transaction,
                                     String details) {
        if (transaction == null) {
            throw new IllegalArgumentException("Transaction must not be null for audit logging");
        }

        if (eventType == null) {
            throw new IllegalArgumentException("Audit event type must not be null");
        }

        // Mask PII before logging
        Transaction masked = piiMaskingService.maskForLogging(transaction);
        String sanitizedDetails = piiMaskingService.sanitizeText(details);

        Map<String, Object> auditRecord = buildAuditRecord(eventType, masked, sanitizedDetails);

        try {
            eventSink.emit(auditRecord);
        } catch (Exception e) {
            // Audit write failures are CRITICAL — must not be swallowed
            throw new AuditWriteException(
                    "Failed to write audit record for transaction " + masked.getTransactionId()
                            + " event " + eventType,
                    e
            );
        }
    }

    /**
     * Logs a batch of related audit events atomically.
     * Either all events are written or none are.
     */
    public void logBatchEvents(AuditEventType eventType, java.util.List<Transaction> transactions,
                                String batchDetails) {
        if (transactions == null || transactions.isEmpty()) {
            throw new IllegalArgumentException("Transaction list must not be null or empty");
        }

        java.util.List<Map<String, Object>> records = new java.util.ArrayList<>();
        for (Transaction txn : transactions) {
            Transaction masked = piiMaskingService.maskForLogging(txn);
            records.add(buildAuditRecord(eventType, masked,
                    piiMaskingService.sanitizeText(batchDetails)));
        }

        try {
            eventSink.emitBatch(records);
        } catch (Exception e) {
            throw new AuditWriteException(
                    "Failed to write batch audit records for " + transactions.size() + " transactions",
                    e
            );
        }
    }

    private Map<String, Object> buildAuditRecord(AuditEventType eventType,
                                                   Transaction masked, String details) {
        Map<String, Object> record = new LinkedHashMap<>();
        record.put("timestamp", ISO_FORMATTER.format(Instant.now()));
        record.put("eventType", eventType.name());
        record.put("transactionId", masked.getTransactionId());
        record.put("accountNumber", masked.getAccountNumber());
        record.put("amount", masked.getAmount() != null ? masked.getAmount().toPlainString() : null);
        record.put("currency", masked.getCurrency());
        record.put("transactionType", masked.getType() != null ? masked.getType().name() : null);
        record.put("status", masked.getStatus() != null ? masked.getStatus().name() : null);
        record.put("customerName", masked.getCustomerName());
        record.put("details", details);
        record.put("source", "transaction-processing-service");
        return record;
    }

    // --- Interfaces ---

    public interface AuditEventSink {
        void emit(Map<String, Object> auditRecord);
        void emitBatch(java.util.List<Map<String, Object>> auditRecords);
    }

    // --- Exception ---

    public static class AuditWriteException extends RuntimeException {
        public AuditWriteException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
