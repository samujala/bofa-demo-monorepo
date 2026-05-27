package com.bofa.txn;

import com.bofa.txn.model.Transaction;
import com.bofa.txn.model.Transaction.TransactionStatus;
import com.bofa.txn.model.Transaction.TransactionType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TransactionValidatorTest {

    @Mock
    private TransactionValidator.SanctionsScreeningClient sanctionsClient;

    @Mock
    private TransactionValidator.TransactionRepository transactionRepository;

    private TransactionValidator validator;

    @BeforeEach
    void setUp() {
        validator = new TransactionValidator(sanctionsClient, transactionRepository);
    }

    // ---------------------------------------------------------------
    // Null / missing input validation
    // ---------------------------------------------------------------

    @Test
    void shouldReturnError_whenTransactionIsNull() {
        List<String> errors = validator.validate(null);

        assertEquals(1, errors.size());
        assertEquals("Transaction must not be null", errors.get(0));
    }

    @Test
    void shouldReturnError_whenTransactionIdIsNull() {
        Transaction txn = validTransaction();
        txn.setTransactionId(null);

        List<String> errors = validator.validate(txn);

        assertTrue(errors.stream().anyMatch(e -> e.contains("Transaction ID is required")));
    }

    @Test
    void shouldReturnError_whenTransactionIdIsBlank() {
        Transaction txn = validTransaction();
        txn.setTransactionId("   ");

        List<String> errors = validator.validate(txn);

        assertTrue(errors.stream().anyMatch(e -> e.contains("Transaction ID is required")));
    }

    @Test
    void shouldReturnError_whenAccountNumberIsNull() {
        Transaction txn = validTransaction();
        txn.setAccountNumber(null);

        List<String> errors = validator.validate(txn);

        assertTrue(errors.stream().anyMatch(e -> e.contains("Account number is required")));
    }

    @Test
    void shouldReturnError_whenAccountNumberIsBlank() {
        Transaction txn = validTransaction();
        txn.setAccountNumber("  ");

        List<String> errors = validator.validate(txn);

        assertTrue(errors.stream().anyMatch(e -> e.contains("Account number is required")));
    }

    @Test
    void shouldReturnError_whenAmountIsNull() {
        Transaction txn = validTransaction();
        txn.setAmount(null);

        List<String> errors = validator.validate(txn);

        assertTrue(errors.stream().anyMatch(e -> e.contains("Transaction amount is required")));
    }

    // ---------------------------------------------------------------
    // Amount boundary validation
    // ---------------------------------------------------------------

    @Test
    void shouldReturnError_whenAmountIsZero() {
        Transaction txn = validTransaction();
        txn.setAmount(BigDecimal.ZERO);

        List<String> errors = validator.validate(txn);

        assertTrue(errors.stream().anyMatch(e -> e.contains("amount must be positive")));
    }

    @Test
    void shouldReturnError_whenAmountIsNegative() {
        Transaction txn = validTransaction();
        txn.setAmount(new BigDecimal("-100.00"));

        List<String> errors = validator.validate(txn);

        assertTrue(errors.stream().anyMatch(e -> e.contains("amount must be positive")));
    }

    @Test
    void shouldReturnError_whenAmountExceedsSingleTransactionLimit() {
        Transaction txn = validTransaction();
        txn.setAmount(new BigDecimal("50000.01"));

        List<String> errors = validator.validate(txn);

        assertTrue(errors.stream().anyMatch(e -> e.contains("exceeds single-transaction limit")));
    }

    @Test
    void shouldNotReturnError_whenAmountIsExactlyAtLimit() {
        Transaction txn = validTransaction();
        txn.setAmount(new BigDecimal("50000.00"));

        List<String> errors = validator.validate(txn);

        assertFalse(errors.stream().anyMatch(e -> e.contains("exceeds single-transaction limit")));
    }

    @Test
    void shouldNotReturnError_whenAmountIsOneCent() {
        Transaction txn = validTransaction();
        txn.setAmount(new BigDecimal("0.01"));

        List<String> errors = validator.validate(txn);

        assertFalse(errors.stream().anyMatch(e -> e.contains("amount must be positive")));
    }

    // ---------------------------------------------------------------
    // SAR threshold flagging
    // ---------------------------------------------------------------

    @Test
    void shouldFlagTransaction_whenAmountMeetsSarThreshold() {
        Transaction txn = validTransaction();
        txn.setAmount(new BigDecimal("10000.00"));

        validator.validate(txn);

        assertEquals(TransactionStatus.FLAGGED, txn.getStatus());
    }

    @Test
    void shouldFlagTransaction_whenAmountExceedsSarThreshold() {
        Transaction txn = validTransaction();
        txn.setAmount(new BigDecimal("15000.00"));

        validator.validate(txn);

        assertEquals(TransactionStatus.FLAGGED, txn.getStatus());
    }

    @Test
    void shouldNotFlagTransaction_whenAmountBelowSarThreshold() {
        Transaction txn = validTransaction();
        txn.setAmount(new BigDecimal("9999.99"));

        validator.validate(txn);

        assertNotEquals(TransactionStatus.FLAGGED, txn.getStatus());
    }

    // ---------------------------------------------------------------
    // Wire transfer validation
    // ---------------------------------------------------------------

    @Test
    void shouldReturnError_whenWireAmountBelowMinimum() {
        Transaction txn = validTransaction();
        txn.setType(TransactionType.WIRE);
        txn.setAmount(new BigDecimal("0.50"));

        List<String> errors = validator.validate(txn);

        assertTrue(errors.stream().anyMatch(e -> e.contains("Wire transfer amount must be at least $1.00")));
    }

    @Test
    void shouldNotReturnError_whenWireAmountIsExactlyMinimum() {
        Transaction txn = validTransaction();
        txn.setType(TransactionType.WIRE);
        txn.setAmount(new BigDecimal("1.00"));

        List<String> errors = validator.validate(txn);

        assertFalse(errors.stream().anyMatch(e -> e.contains("Wire transfer amount must be at least")));
    }

    @Test
    void shouldReturnError_whenWireRoutingNumberMissing() {
        Transaction txn = validTransaction();
        txn.setType(TransactionType.WIRE);
        txn.setRoutingNumber(null);

        List<String> errors = validator.validate(txn);

        assertTrue(errors.stream().anyMatch(e -> e.contains("Routing number is required for wire transfers")));
    }

    @Test
    void shouldReturnError_whenWireRoutingNumberInvalidFormat() {
        Transaction txn = validTransaction();
        txn.setType(TransactionType.WIRE);
        txn.setRoutingNumber("12345");

        List<String> errors = validator.validate(txn);

        assertTrue(errors.stream().anyMatch(e -> e.contains("Routing number must be exactly 9 digits")));
    }

    @Test
    void shouldNotReturnError_whenWireRoutingNumberIsValid() {
        Transaction txn = validTransaction();
        txn.setType(TransactionType.WIRE);
        txn.setAmount(new BigDecimal("500.00"));
        txn.setRoutingNumber("021000021");

        List<String> errors = validator.validate(txn);

        assertFalse(errors.stream().anyMatch(e -> e.contains("Routing number")));
    }

    @Test
    void shouldReturnError_whenInternationalWireOver3000WithoutSsn() {
        Transaction txn = validTransaction();
        txn.setType(TransactionType.WIRE);
        txn.setInternationalFlag(true);
        txn.setAmount(new BigDecimal("3001.00"));
        txn.setCustomerSsn(null);
        when(sanctionsClient.screen(any(), any(), any())).thenReturn(false);

        List<String> errors = validator.validate(txn);

        assertTrue(errors.stream().anyMatch(e -> e.contains("SSN required for international wires")));
    }

    @Test
    void shouldNotReturnError_whenInternationalWireOver3000WithSsn() {
        Transaction txn = validTransaction();
        txn.setType(TransactionType.WIRE);
        txn.setInternationalFlag(true);
        txn.setAmount(new BigDecimal("3001.00"));
        txn.setCustomerSsn("123-45-6789");
        when(sanctionsClient.screen(any(), any(), any())).thenReturn(false);

        List<String> errors = validator.validate(txn);

        assertFalse(errors.stream().anyMatch(e -> e.contains("SSN required")));
    }

    @Test
    void shouldNotRequireSsn_whenInternationalWireExactly3000() {
        Transaction txn = validTransaction();
        txn.setType(TransactionType.WIRE);
        txn.setInternationalFlag(true);
        txn.setAmount(new BigDecimal("3000.00"));
        txn.setCustomerSsn(null);
        when(sanctionsClient.screen(any(), any(), any())).thenReturn(false);

        List<String> errors = validator.validate(txn);

        assertFalse(errors.stream().anyMatch(e -> e.contains("SSN required")));
    }

    // ---------------------------------------------------------------
    // ACH validation
    // ---------------------------------------------------------------

    @Test
    void shouldReturnError_whenAchRoutingNumberMissing() {
        Transaction txn = validTransaction();
        txn.setType(TransactionType.ACH);
        txn.setRoutingNumber(null);

        List<String> errors = validator.validate(txn);

        assertTrue(errors.stream().anyMatch(e -> e.contains("Routing number is required for ACH")));
    }

    @Test
    void shouldNotAddAchSpecificErrors_whenMicroDeposit() {
        Transaction txn = validTransaction();
        txn.setType(TransactionType.ACH);
        txn.setAmount(new BigDecimal("0.50"));
        txn.setDescription("VERIFY-MICRO");

        List<String> errors = validator.validate(txn);

        assertFalse(errors.stream().anyMatch(e -> e.contains("Routing number is required for ACH")));
    }

    @Test
    void shouldReturnError_whenAchNonMicroDepositMissingRouting() {
        Transaction txn = validTransaction();
        txn.setType(TransactionType.ACH);
        txn.setAmount(new BigDecimal("500.00"));
        txn.setRoutingNumber(null);

        List<String> errors = validator.validate(txn);

        assertTrue(errors.stream().anyMatch(e -> e.contains("Routing number is required for ACH")));
    }

    // ---------------------------------------------------------------
    // Velocity checks
    // ---------------------------------------------------------------

    @Test
    void shouldReturnError_whenDailyTransactionLimitExceeded() {
        Transaction txn = validTransaction();

        when(transactionRepository.countByAccountNumberAndTimestampAfter(any(), any()))
                .thenReturn(200);

        List<String> errors = validator.validate(txn);

        assertTrue(errors.stream().anyMatch(e -> e.contains("Daily transaction limit exceeded")));
        assertEquals(TransactionStatus.FLAGGED, txn.getStatus());
    }

    @Test
    void shouldNotReturnError_whenBelowDailyTransactionLimit() {
        Transaction txn = validTransaction();

        when(transactionRepository.countByAccountNumberAndTimestampAfter(any(), any()))
                .thenReturn(199);

        List<String> errors = validator.validate(txn);

        assertFalse(errors.stream().anyMatch(e -> e.contains("Daily transaction limit")));
    }

    @Test
    void shouldFlagAndWarn_whenVelocityCheckUnavailable() {
        Transaction txn = validTransaction();

        when(transactionRepository.countByAccountNumberAndTimestampAfter(any(), any()))
                .thenThrow(new RuntimeException("DB connection failed"));

        List<String> errors = validator.validate(txn);

        assertTrue(errors.stream().anyMatch(e -> e.contains("Velocity check unavailable")));
        assertEquals(TransactionStatus.FLAGGED, txn.getStatus());
    }

    // ---------------------------------------------------------------
    // Sanctions screening
    // ---------------------------------------------------------------

    @Test
    void shouldBlockTransaction_whenSanctionsMatch() {
        Transaction txn = validTransaction();
        txn.setInternationalFlag(true);

        when(sanctionsClient.screen(any(), any(), any())).thenReturn(true);

        List<String> errors = validator.validate(txn);

        assertTrue(errors.stream().anyMatch(e -> e.contains("OFAC sanctions match")));
        assertEquals(TransactionStatus.DECLINED, txn.getStatus());
    }

    @Test
    void shouldBlockTransaction_whenSanctionsScreeningUnavailable() {
        Transaction txn = validTransaction();
        txn.setInternationalFlag(true);

        when(sanctionsClient.screen(any(), any(), any()))
                .thenThrow(new RuntimeException("Service unavailable"));

        List<String> errors = validator.validate(txn);

        assertTrue(errors.stream().anyMatch(e -> e.contains("sanctions screening unavailable")));
        assertEquals(TransactionStatus.DECLINED, txn.getStatus());
    }

    @Test
    void shouldNotScreenSanctions_whenTransactionIsDomestic() {
        Transaction txn = validTransaction();
        txn.setInternationalFlag(false);

        validator.validate(txn);

        verify(sanctionsClient, never()).screen(any(), any(), any());
    }

    @Test
    void shouldAllowTransaction_whenSanctionsScreeningPasses() {
        Transaction txn = validTransaction();
        txn.setInternationalFlag(true);

        when(sanctionsClient.screen(any(), any(), any())).thenReturn(false);

        List<String> errors = validator.validate(txn);

        assertFalse(errors.stream().anyMatch(e -> e.contains("sanctions")));
        verify(sanctionsClient).screen(any(), any(), any());
    }

    // ---------------------------------------------------------------
    // Valid transaction (no errors)
    // ---------------------------------------------------------------

    @Test
    void shouldReturnNoErrors_whenTransactionIsFullyValid() {
        Transaction txn = validTransaction();

        List<String> errors = validator.validate(txn);

        assertTrue(errors.isEmpty());
    }

    // ---------------------------------------------------------------
    // State transitions
    // ---------------------------------------------------------------

    @Test
    void shouldSetFlaggedStatus_whenVelocityExceeded() {
        Transaction txn = validTransaction();
        assertEquals(TransactionStatus.PENDING, txn.getStatus());

        when(transactionRepository.countByAccountNumberAndTimestampAfter(any(), any()))
                .thenReturn(200);

        validator.validate(txn);

        assertEquals(TransactionStatus.FLAGGED, txn.getStatus());
    }

    @Test
    void shouldSetDeclinedStatus_whenSanctionsMatch() {
        Transaction txn = validTransaction();
        txn.setInternationalFlag(true);
        assertEquals(TransactionStatus.PENDING, txn.getStatus());

        when(sanctionsClient.screen(any(), any(), any())).thenReturn(true);

        validator.validate(txn);

        assertEquals(TransactionStatus.DECLINED, txn.getStatus());
    }

    // ---------------------------------------------------------------
    // Helper
    // ---------------------------------------------------------------

    private Transaction validTransaction() {
        Transaction txn = new Transaction();
        txn.setTransactionId("TXN-TEST-001");
        txn.setAccountNumber("1234567890");
        txn.setRoutingNumber("021000021");
        txn.setAmount(new BigDecimal("250.00"));
        txn.setCurrency("USD");
        txn.setType(TransactionType.DEBIT);
        txn.setCustomerName("Test User");
        txn.setCustomerEmail("test@example.com");
        txn.setCustomerSsn("123-45-6789");
        txn.setOriginatingIp("10.0.0.1");
        return txn;
    }
}
