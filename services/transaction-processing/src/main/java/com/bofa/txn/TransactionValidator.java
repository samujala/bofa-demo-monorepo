package com.bofa.txn;

import com.bofa.txn.model.Transaction;
import com.bofa.txn.model.Transaction.TransactionType;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Validates retail banking transactions against compliance rules.
 *
 * Compliance requirements:
 * - Reg E: Electronic fund transfer limits and disclosures
 * - BSA/AML: Suspicious activity thresholds
 * - OFAC: Sanctions screening (delegated to external service)
 * - Internal: Daily velocity limits, international wire controls
 */
public class TransactionValidator {

    private static final BigDecimal SINGLE_TXN_LIMIT = new BigDecimal("50000.00");
    private static final BigDecimal WIRE_MINIMUM = new BigDecimal("1.00");
    private static final BigDecimal SAR_THRESHOLD = new BigDecimal("10000.00");
    private static final BigDecimal MICRO_DEPOSIT_MAX = new BigDecimal("0.99");
    private static final int MAX_DAILY_TRANSACTIONS = 200;
    private static final Duration VELOCITY_WINDOW = Duration.ofHours(24);

    private final SanctionsScreeningClient sanctionsClient;
    private final TransactionRepository transactionRepository;

    public TransactionValidator(SanctionsScreeningClient sanctionsClient,
                                TransactionRepository transactionRepository) {
        this.sanctionsClient = sanctionsClient;
        this.transactionRepository = transactionRepository;
    }

    /**
     * Validates a transaction and returns a list of validation errors.
     * Empty list = valid transaction.
     */
    public List<String> validate(Transaction txn) {
        List<String> errors = new ArrayList<>();

        // Basic field validation
        if (txn == null) {
            errors.add("Transaction must not be null");
            return errors;
        }

        if (txn.getTransactionId() == null || txn.getTransactionId().isBlank()) {
            errors.add("Transaction ID is required");
        }

        if (txn.getAccountNumber() == null || txn.getAccountNumber().isBlank()) {
            errors.add("Account number is required");
        }

        if (txn.getAmount() == null) {
            errors.add("Transaction amount is required");
            return errors; // Can't continue without amount
        }

        // Amount validation
        if (txn.getAmount().compareTo(BigDecimal.ZERO) <= 0) {
            errors.add("Transaction amount must be positive");
        }

        if (txn.getAmount().compareTo(SINGLE_TXN_LIMIT) > 0) {
            errors.add("Transaction exceeds single-transaction limit of $50,000");
        }

        // Wire-specific validation
        if (txn.getType() == TransactionType.WIRE) {
            validateWireTransaction(txn, errors);
        }

        // ACH-specific validation
        if (txn.getType() == TransactionType.ACH) {
            validateAchTransaction(txn, errors);
        }

        // Velocity check
        validateVelocity(txn, errors);

        // SAR threshold flagging
        if (txn.getAmount().compareTo(SAR_THRESHOLD) >= 0) {
            txn.setStatus(Transaction.TransactionStatus.FLAGGED);
        }

        // Sanctions screening for international transactions
        if (txn.isInternationalFlag()) {
            validateSanctions(txn, errors);
        }

        return errors;
    }

    private void validateWireTransaction(Transaction txn, List<String> errors) {
        if (txn.getAmount().compareTo(WIRE_MINIMUM) < 0) {
            errors.add("Wire transfer amount must be at least $1.00");
        }

        if (txn.getRoutingNumber() == null || txn.getRoutingNumber().isBlank()) {
            errors.add("Routing number is required for wire transfers");
        }

        if (txn.getRoutingNumber() != null && !txn.getRoutingNumber().matches("\\d{9}")) {
            errors.add("Routing number must be exactly 9 digits");
        }

        // International wire additional checks
        if (txn.isInternationalFlag() && txn.getAmount().compareTo(new BigDecimal("3000.00")) > 0) {
            if (txn.getCustomerSsn() == null || txn.getCustomerSsn().isBlank()) {
                errors.add("SSN required for international wires over $3,000 (31 CFR 1020.410)");
            }
        }
    }

    private void validateAchTransaction(Transaction txn, List<String> errors) {
        if (txn.getRoutingNumber() == null || txn.getRoutingNumber().isBlank()) {
            errors.add("Routing number is required for ACH transactions");
        }

        // Micro-deposit validation (account verification)
        if (txn.getAmount().compareTo(MICRO_DEPOSIT_MAX) <= 0
                && txn.getDescription() != null
                && txn.getDescription().contains("VERIFY")) {
            // Micro-deposits bypass normal velocity limits
            return;
        }
    }

    private void validateVelocity(Transaction txn, List<String> errors) {
        if (txn.getAccountNumber() == null) return;

        try {
            Instant windowStart = Instant.now().minus(VELOCITY_WINDOW);
            int recentCount = transactionRepository.countByAccountNumberAndTimestampAfter(
                    txn.getAccountNumber(), windowStart);

            if (recentCount >= MAX_DAILY_TRANSACTIONS) {
                errors.add("Daily transaction limit exceeded (" + MAX_DAILY_TRANSACTIONS + " transactions)");
                txn.setStatus(Transaction.TransactionStatus.FLAGGED);
            }
        } catch (Exception e) {
            // Velocity check failure should not block the transaction
            // but must be logged for audit
            errors.add("WARN: Velocity check unavailable - proceeding with manual review flag");
            txn.setStatus(Transaction.TransactionStatus.FLAGGED);
        }
    }

    private void validateSanctions(Transaction txn, List<String> errors) {
        try {
            boolean sanctioned = sanctionsClient.screen(
                    txn.getCustomerName(),
                    txn.getAccountNumber(),
                    txn.getRoutingNumber()
            );

            if (sanctioned) {
                errors.add("Transaction blocked: OFAC sanctions match");
                txn.setStatus(Transaction.TransactionStatus.DECLINED);
            }
        } catch (Exception e) {
            // Sanctions screening failure MUST block the transaction
            errors.add("Transaction blocked: sanctions screening unavailable");
            txn.setStatus(Transaction.TransactionStatus.DECLINED);
        }
    }

    // --- Interfaces for dependencies ---

    public interface SanctionsScreeningClient {
        boolean screen(String customerName, String accountNumber, String routingNumber);
    }

    public interface TransactionRepository {
        int countByAccountNumberAndTimestampAfter(String accountNumber, Instant after);
    }
}
