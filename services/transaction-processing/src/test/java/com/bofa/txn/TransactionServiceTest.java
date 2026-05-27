package com.bofa.txn;

import com.bofa.txn.model.Transaction;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * Existing test coverage — happy path only.
 *
 * NOTE: This is intentionally minimal. It represents the ~30% coverage
 * baseline before Devin generates additional tests.
 *
 * UNTESTED:
 * - TransactionValidator edge cases (wire validation, ACH, velocity, sanctions)
 * - PiiMaskingService (entirely untested)
 * - AuditLogger (entirely untested)
 * - Error handling paths in TransactionService
 */
class TransactionServiceTest {

    private TransactionValidator validator;
    private AuditLogger auditLogger;
    private TransactionService.TransactionPersistence persistence;
    private TransactionService.NotificationService notifications;
    private TransactionService service;

    @BeforeEach
    void setUp() {
        TransactionValidator.SanctionsScreeningClient sanctionsClient =
                mock(TransactionValidator.SanctionsScreeningClient.class);
        TransactionValidator.TransactionRepository txnRepo =
                mock(TransactionValidator.TransactionRepository.class);
        validator = new TransactionValidator(sanctionsClient, txnRepo);

        PiiMaskingService piiService = new PiiMaskingService();
        AuditLogger.AuditEventSink eventSink = mock(AuditLogger.AuditEventSink.class);
        auditLogger = new AuditLogger(eventSink, piiService);

        persistence = mock(TransactionService.TransactionPersistence.class);
        notifications = mock(TransactionService.NotificationService.class);

        service = new TransactionService(validator, auditLogger, persistence, notifications);
    }

    @Test
    void shouldApproveValidDebitTransaction() {
        Transaction txn = createValidTransaction();
        txn.setType(Transaction.TransactionType.DEBIT);
        txn.setAmount(new BigDecimal("250.00"));

        TransactionService.ProcessingResult result = service.processTransaction(txn);

        assertTrue(result.isSuccess());
        assertEquals(Transaction.TransactionStatus.APPROVED, result.getTransaction().getStatus());
        verify(persistence).save(txn);
    }

    @Test
    void shouldApproveValidCreditTransaction() {
        Transaction txn = createValidTransaction();
        txn.setType(Transaction.TransactionType.CREDIT);
        txn.setAmount(new BigDecimal("1500.00"));

        TransactionService.ProcessingResult result = service.processTransaction(txn);

        assertTrue(result.isSuccess());
        assertEquals(Transaction.TransactionStatus.APPROVED, result.getTransaction().getStatus());
    }

    // --- Helper ---

    private Transaction createValidTransaction() {
        Transaction txn = new Transaction();
        txn.setTransactionId("TXN-001");
        txn.setAccountNumber("1234567890");
        txn.setRoutingNumber("021000021");
        txn.setAmount(new BigDecimal("100.00"));
        txn.setCurrency("USD");
        txn.setType(Transaction.TransactionType.DEBIT);
        txn.setCustomerName("John Doe");
        txn.setCustomerEmail("john.doe@example.com");
        txn.setCustomerSsn("123-45-6789");
        txn.setOriginatingIp("192.168.1.100");
        return txn;
    }
}
