package com.bofa.txn;

import com.bofa.txn.model.Transaction;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuditLoggerTest {

    @Mock
    private AuditLogger.AuditEventSink eventSink;

    private PiiMaskingService piiMaskingService;
    private AuditLogger auditLogger;

    @BeforeEach
    void setUp() {
        piiMaskingService = new PiiMaskingService();
        auditLogger = new AuditLogger(eventSink, piiMaskingService);
    }

    // ---------------------------------------------------------------
    // Null input validation
    // ---------------------------------------------------------------

    @Test
    void shouldThrowException_whenTransactionIsNull() {
        assertThrows(IllegalArgumentException.class, () ->
                auditLogger.logTransactionEvent(
                        AuditLogger.AuditEventType.TRANSACTION_CREATED, null, "details"));
    }

    @Test
    void shouldThrowException_whenEventTypeIsNull() {
        assertThrows(IllegalArgumentException.class, () ->
                auditLogger.logTransactionEvent(null, sampleTransaction(), "details"));
    }

    // ---------------------------------------------------------------
    // Successful audit event emission
    // ---------------------------------------------------------------

    @Test
    void shouldEmitAuditRecord_whenValidInput() {
        Transaction txn = sampleTransaction();

        auditLogger.logTransactionEvent(
                AuditLogger.AuditEventType.TRANSACTION_CREATED, txn, "Created");

        verify(eventSink).emit(any(Map.class));
    }

    @Test
    void shouldEmitAuditRecord_whenDetailsAreNull() {
        Transaction txn = sampleTransaction();

        auditLogger.logTransactionEvent(
                AuditLogger.AuditEventType.TRANSACTION_APPROVED, txn, null);

        verify(eventSink).emit(any(Map.class));
    }

    // ---------------------------------------------------------------
    // Audit record structure verification
    // ---------------------------------------------------------------

    @SuppressWarnings("unchecked")
    @Test
    void shouldIncludeRequiredFields_inAuditRecord() {
        Transaction txn = sampleTransaction();
        ArgumentCaptor<Map<String, Object>> captor = ArgumentCaptor.forClass(Map.class);

        auditLogger.logTransactionEvent(
                AuditLogger.AuditEventType.TRANSACTION_APPROVED, txn, "Approved");

        verify(eventSink).emit(captor.capture());
        Map<String, Object> record = captor.getValue();

        assertNotNull(record.get("timestamp"));
        assertEquals("TRANSACTION_APPROVED", record.get("eventType"));
        assertNotNull(record.get("transactionId"));
        assertNotNull(record.get("accountNumber"));
        assertNotNull(record.get("amount"));
        assertEquals("transaction-processing-service", record.get("source"));
    }

    @SuppressWarnings("unchecked")
    @Test
    void shouldIncludeCorrectEventType_forEachAuditEvent() {
        Transaction txn = sampleTransaction();
        ArgumentCaptor<Map<String, Object>> captor = ArgumentCaptor.forClass(Map.class);

        auditLogger.logTransactionEvent(
                AuditLogger.AuditEventType.TRANSACTION_DECLINED, txn, "Declined");

        verify(eventSink).emit(captor.capture());
        assertEquals("TRANSACTION_DECLINED", captor.getValue().get("eventType"));
    }

    @SuppressWarnings("unchecked")
    @Test
    void shouldIncludeSanitizedDetails_inAuditRecord() {
        Transaction txn = sampleTransaction();
        ArgumentCaptor<Map<String, Object>> captor = ArgumentCaptor.forClass(Map.class);

        auditLogger.logTransactionEvent(
                AuditLogger.AuditEventType.TRANSACTION_FLAGGED, txn, "Flagged for review");

        verify(eventSink).emit(captor.capture());
        assertEquals("Flagged for review", captor.getValue().get("details"));
    }

    // ---------------------------------------------------------------
    // PII masking in audit records — CRITICAL COMPLIANCE
    // ---------------------------------------------------------------

    @SuppressWarnings("unchecked")
    @Test
    void shouldMaskAccountNumber_inAuditRecord() {
        Transaction txn = sampleTransaction();
        txn.setAccountNumber("9876543210");
        ArgumentCaptor<Map<String, Object>> captor = ArgumentCaptor.forClass(Map.class);

        auditLogger.logTransactionEvent(
                AuditLogger.AuditEventType.TRANSACTION_CREATED, txn, null);

        verify(eventSink).emit(captor.capture());
        String maskedAccount = (String) captor.getValue().get("accountNumber");

        assertFalse(maskedAccount.contains("987654"));
        assertTrue(maskedAccount.contains("3210"));
    }

    @SuppressWarnings("unchecked")
    @Test
    void shouldMaskCustomerName_inAuditRecord() {
        Transaction txn = sampleTransaction();
        txn.setCustomerName("Jane Doe");
        ArgumentCaptor<Map<String, Object>> captor = ArgumentCaptor.forClass(Map.class);

        auditLogger.logTransactionEvent(
                AuditLogger.AuditEventType.TRANSACTION_CREATED, txn, null);

        verify(eventSink).emit(captor.capture());
        String maskedName = (String) captor.getValue().get("customerName");

        assertFalse(maskedName.contains("Jane"));
        assertFalse(maskedName.contains("Doe"));
    }

    @SuppressWarnings("unchecked")
    @Test
    void shouldSanitizePiiInDetails_inAuditRecord() {
        Transaction txn = sampleTransaction();
        String detailsWithPii = "Customer SSN 123-45-6789 flagged";
        ArgumentCaptor<Map<String, Object>> captor = ArgumentCaptor.forClass(Map.class);

        auditLogger.logTransactionEvent(
                AuditLogger.AuditEventType.TRANSACTION_FLAGGED, txn, detailsWithPii);

        verify(eventSink).emit(captor.capture());
        String sanitized = (String) captor.getValue().get("details");

        assertFalse(sanitized.contains("123-45-6789"));
    }

    // ---------------------------------------------------------------
    // Audit write failure — MUST throw, never swallow
    // ---------------------------------------------------------------

    @Test
    void shouldThrowAuditWriteException_whenSinkFails() {
        Transaction txn = sampleTransaction();
        doThrow(new RuntimeException("Connection refused"))
                .when(eventSink).emit(any(Map.class));

        AuditLogger.AuditWriteException ex = assertThrows(
                AuditLogger.AuditWriteException.class,
                () -> auditLogger.logTransactionEvent(
                        AuditLogger.AuditEventType.TRANSACTION_APPROVED, txn, null));

        assertTrue(ex.getMessage().contains("Failed to write audit record"));
        assertNotNull(ex.getCause());
    }

    @Test
    void shouldNotSwallowException_whenSinkThrows() {
        Transaction txn = sampleTransaction();
        doThrow(new RuntimeException("Timeout"))
                .when(eventSink).emit(any(Map.class));

        assertThrows(AuditLogger.AuditWriteException.class, () ->
                auditLogger.logTransactionEvent(
                        AuditLogger.AuditEventType.TRANSACTION_CREATED, txn, "test"));
    }

    // ---------------------------------------------------------------
    // Batch audit events
    // ---------------------------------------------------------------

    @Test
    void shouldThrowException_whenBatchTransactionListIsNull() {
        assertThrows(IllegalArgumentException.class, () ->
                auditLogger.logBatchEvents(
                        AuditLogger.AuditEventType.TRANSACTION_APPROVED, null, "batch"));
    }

    @Test
    void shouldThrowException_whenBatchTransactionListIsEmpty() {
        assertThrows(IllegalArgumentException.class, () ->
                auditLogger.logBatchEvents(
                        AuditLogger.AuditEventType.TRANSACTION_APPROVED, List.of(), "batch"));
    }

    @SuppressWarnings("unchecked")
    @Test
    void shouldEmitBatchRecords_whenValidBatch() {
        Transaction txn1 = sampleTransaction();
        txn1.setTransactionId("TXN-B1");
        Transaction txn2 = sampleTransaction();
        txn2.setTransactionId("TXN-B2");

        auditLogger.logBatchEvents(
                AuditLogger.AuditEventType.TRANSACTION_APPROVED,
                List.of(txn1, txn2), "Batch approved");

        verify(eventSink).emitBatch(argThat(list -> list.size() == 2));
    }

    @Test
    void shouldThrowAuditWriteException_whenBatchSinkFails() {
        Transaction txn = sampleTransaction();
        doThrow(new RuntimeException("Batch write failed"))
                .when(eventSink).emitBatch(any());

        assertThrows(AuditLogger.AuditWriteException.class, () ->
                auditLogger.logBatchEvents(
                        AuditLogger.AuditEventType.TRANSACTION_APPROVED,
                        List.of(txn), "batch test"));
    }

    @SuppressWarnings("unchecked")
    @Test
    void shouldMaskPii_inBatchAuditRecords() {
        Transaction txn = sampleTransaction();
        txn.setAccountNumber("5555666677778888");
        ArgumentCaptor<List<Map<String, Object>>> captor = ArgumentCaptor.forClass(List.class);

        auditLogger.logBatchEvents(
                AuditLogger.AuditEventType.TRANSACTION_APPROVED,
                List.of(txn), null);

        verify(eventSink).emitBatch(captor.capture());
        String maskedAccount = (String) captor.getValue().get(0).get("accountNumber");

        assertFalse(maskedAccount.contains("555566667777"));
        assertTrue(maskedAccount.contains("8888"));
    }

    // ---------------------------------------------------------------
    // State change audit coverage
    // ---------------------------------------------------------------

    @Test
    void shouldEmitAuditForCreatedState() {
        auditLogger.logTransactionEvent(
                AuditLogger.AuditEventType.TRANSACTION_CREATED, sampleTransaction(), null);
        verify(eventSink).emit(any(Map.class));
    }

    @Test
    void shouldEmitAuditForFlaggedState() {
        auditLogger.logTransactionEvent(
                AuditLogger.AuditEventType.TRANSACTION_FLAGGED, sampleTransaction(), "SAR threshold");
        verify(eventSink).emit(any(Map.class));
    }

    @Test
    void shouldEmitAuditForReversedState() {
        auditLogger.logTransactionEvent(
                AuditLogger.AuditEventType.TRANSACTION_REVERSED, sampleTransaction(), "Customer dispute");
        verify(eventSink).emit(any(Map.class));
    }

    @Test
    void shouldEmitAuditForValidationError() {
        auditLogger.logTransactionEvent(
                AuditLogger.AuditEventType.VALIDATION_ERROR, sampleTransaction(), "Amount exceeded");
        verify(eventSink).emit(any(Map.class));
    }

    @Test
    void shouldEmitAuditForSanctionsCheckFailed() {
        auditLogger.logTransactionEvent(
                AuditLogger.AuditEventType.SANCTIONS_CHECK_FAILED, sampleTransaction(), "OFAC match");
        verify(eventSink).emit(any(Map.class));
    }

    @Test
    void shouldEmitAuditForVelocityLimitExceeded() {
        auditLogger.logTransactionEvent(
                AuditLogger.AuditEventType.VELOCITY_LIMIT_EXCEEDED, sampleTransaction(), "200+ daily");
        verify(eventSink).emit(any(Map.class));
    }

    // ---------------------------------------------------------------
    // Helper
    // ---------------------------------------------------------------

    private Transaction sampleTransaction() {
        Transaction txn = new Transaction();
        txn.setTransactionId("TXN-AUDIT-001");
        txn.setAccountNumber("1234567890");
        txn.setRoutingNumber("021000021");
        txn.setAmount(new BigDecimal("1500.00"));
        txn.setCurrency("USD");
        txn.setType(Transaction.TransactionType.WIRE);
        txn.setCustomerName("John Doe");
        txn.setCustomerSsn("123-45-6789");
        txn.setCustomerEmail("john@example.com");
        txn.setOriginatingIp("10.0.0.1");
        return txn;
    }
}
