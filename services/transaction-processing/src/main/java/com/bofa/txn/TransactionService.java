package com.bofa.txn;

import com.bofa.txn.model.Transaction;

import java.util.List;

/**
 * Orchestrates transaction processing: validate, log, persist.
 * This is the primary entry point for the transaction processing pipeline.
 */
public class TransactionService {

    private final TransactionValidator validator;
    private final AuditLogger auditLogger;
    private final TransactionPersistence persistence;
    private final NotificationService notificationService;

    public TransactionService(TransactionValidator validator,
                               AuditLogger auditLogger,
                               TransactionPersistence persistence,
                               NotificationService notificationService) {
        this.validator = validator;
        this.auditLogger = auditLogger;
        this.persistence = persistence;
        this.notificationService = notificationService;
    }

    /**
     * Processes a transaction through the full pipeline.
     *
     * @return ProcessingResult with status and any validation errors
     */
    public ProcessingResult processTransaction(Transaction transaction) {
        // Step 1: Audit the creation
        auditLogger.logTransactionEvent(
                AuditLogger.AuditEventType.TRANSACTION_CREATED, transaction, null);

        // Step 2: Validate
        List<String> validationErrors = validator.validate(transaction);

        if (!validationErrors.isEmpty()) {
            auditLogger.logTransactionEvent(
                    AuditLogger.AuditEventType.VALIDATION_ERROR, transaction,
                    String.join("; ", validationErrors));

            // Check if any errors are blocking vs. warning
            boolean hasBlockingError = validationErrors.stream()
                    .noneMatch(e -> e.startsWith("WARN:"));

            if (hasBlockingError) {
                transaction.setStatus(Transaction.TransactionStatus.DECLINED);
                auditLogger.logTransactionEvent(
                        AuditLogger.AuditEventType.TRANSACTION_DECLINED, transaction,
                        "Declined due to validation errors");
                return new ProcessingResult(false, validationErrors, transaction);
            }
        }

        // Step 3: Persist
        try {
            persistence.save(transaction);
        } catch (Exception e) {
            auditLogger.logTransactionEvent(
                    AuditLogger.AuditEventType.VALIDATION_ERROR, transaction,
                    "Persistence failure: " + e.getMessage());
            transaction.setStatus(Transaction.TransactionStatus.DECLINED);
            return new ProcessingResult(false,
                    List.of("Internal error: unable to process transaction"), transaction);
        }

        // Step 4: Status-specific handling
        if (transaction.getStatus() == Transaction.TransactionStatus.FLAGGED) {
            auditLogger.logTransactionEvent(
                    AuditLogger.AuditEventType.TRANSACTION_FLAGGED, transaction,
                    "Transaction flagged for manual review");
            notificationService.notifyComplianceTeam(transaction);
        } else {
            transaction.setStatus(Transaction.TransactionStatus.APPROVED);
            auditLogger.logTransactionEvent(
                    AuditLogger.AuditEventType.TRANSACTION_APPROVED, transaction, null);
            notificationService.notifyCustomer(transaction);
        }

        return new ProcessingResult(true, validationErrors, transaction);
    }

    // --- Inner classes and interfaces ---

    public static class ProcessingResult {
        private final boolean success;
        private final List<String> errors;
        private final Transaction transaction;

        public ProcessingResult(boolean success, List<String> errors, Transaction transaction) {
            this.success = success;
            this.errors = errors;
            this.transaction = transaction;
        }

        public boolean isSuccess() { return success; }
        public List<String> getErrors() { return errors; }
        public Transaction getTransaction() { return transaction; }
    }

    public interface TransactionPersistence {
        void save(Transaction transaction);
    }

    public interface NotificationService {
        void notifyCustomer(Transaction transaction);
        void notifyComplianceTeam(Transaction transaction);
    }
}
