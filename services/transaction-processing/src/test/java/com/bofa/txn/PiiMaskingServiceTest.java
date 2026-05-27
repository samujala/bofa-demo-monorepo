package com.bofa.txn;

import com.bofa.txn.model.Transaction;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;

class PiiMaskingServiceTest {

    private PiiMaskingService service;

    @BeforeEach
    void setUp() {
        service = new PiiMaskingService();
    }

    // ---------------------------------------------------------------
    // maskForLogging — null handling
    // ---------------------------------------------------------------

    @Test
    void shouldReturnNull_whenOriginalTransactionIsNull() {
        assertNull(service.maskForLogging(null));
    }

    // ---------------------------------------------------------------
    // maskForLogging — deep copy does not modify original
    // ---------------------------------------------------------------

    @Test
    void shouldNotModifyOriginalTransaction_whenMasking() {
        Transaction original = fullTransaction();
        String originalSsn = original.getCustomerSsn();
        String originalAccount = original.getAccountNumber();
        String originalEmail = original.getCustomerEmail();

        service.maskForLogging(original);

        assertEquals(originalSsn, original.getCustomerSsn());
        assertEquals(originalAccount, original.getAccountNumber());
        assertEquals(originalEmail, original.getCustomerEmail());
    }

    // ---------------------------------------------------------------
    // maskForLogging — all PII fields masked
    // ---------------------------------------------------------------

    @Test
    void shouldMaskAllPiiFields_whenAllPresent() {
        Transaction original = fullTransaction();

        Transaction masked = service.maskForLogging(original);

        assertNotEquals(original.getCustomerSsn(), masked.getCustomerSsn());
        assertNotEquals(original.getAccountNumber(), masked.getAccountNumber());
        assertNotEquals(original.getCustomerEmail(), masked.getCustomerEmail());
        assertNotEquals(original.getCustomerName(), masked.getCustomerName());
        assertNotEquals(original.getOriginatingIp(), masked.getOriginatingIp());
    }

    @Test
    void shouldPreserveNonPiiFields_whenMasking() {
        Transaction original = fullTransaction();

        Transaction masked = service.maskForLogging(original);

        assertEquals(original.getTransactionId(), masked.getTransactionId());
        assertEquals(original.getAmount(), masked.getAmount());
        assertEquals(original.getCurrency(), masked.getCurrency());
        assertEquals(original.getType(), masked.getType());
        assertEquals(original.getStatus(), masked.getStatus());
        assertEquals(original.getDescription(), masked.getDescription());
    }

    @Test
    void shouldHandleNullPiiFields_whenMasking() {
        Transaction txn = new Transaction();
        txn.setTransactionId("TXN-001");
        txn.setAmount(new BigDecimal("100.00"));

        Transaction masked = service.maskForLogging(txn);

        assertNull(masked.getCustomerSsn());
        assertNull(masked.getAccountNumber());
        assertNull(masked.getCustomerEmail());
        assertNull(masked.getCustomerName());
        assertNull(masked.getOriginatingIp());
    }

    // ---------------------------------------------------------------
    // SSN masking
    // ---------------------------------------------------------------

    @Test
    void shouldMaskSsn_whenStandardDashedFormat() {
        assertEquals("***-**-6789", service.maskSsn("123-45-6789"));
    }

    @Test
    void shouldMaskSsn_whenNoDashes() {
        assertEquals("***-**-6789", service.maskSsn("123456789"));
    }

    @Test
    void shouldRedactEntireSsn_whenNonStandardFormat() {
        assertEquals("[SSN-REDACTED]", service.maskSsn("12345"));
    }

    @Test
    void shouldReturnNull_whenSsnIsNull() {
        assertNull(service.maskSsn(null));
    }

    // ---------------------------------------------------------------
    // SSN never leaks into masked output
    // ---------------------------------------------------------------

    @Test
    void shouldNeverContainOriginalSsn_whenMasked() {
        String originalSsn = "123-45-6789";
        Transaction txn = fullTransaction();
        txn.setCustomerSsn(originalSsn);

        Transaction masked = service.maskForLogging(txn);

        assertFalse(masked.getCustomerSsn().contains("123-45-6789"));
        assertFalse(masked.getCustomerSsn().contains("12345"));
    }

    // ---------------------------------------------------------------
    // Account number masking
    // ---------------------------------------------------------------

    @Test
    void shouldMaskAccountNumber_whenStandardLength() {
        assertEquals("******7890", service.maskAccountNumber("1234567890"));
    }

    @Test
    void shouldMaskAccountNumber_whenShortAccount() {
        assertEquals("****", service.maskAccountNumber("1234"));
    }

    @Test
    void shouldMaskAccountNumber_whenExactlyFourDigits() {
        assertEquals("****", service.maskAccountNumber("9876"));
    }

    @Test
    void shouldReturnNull_whenAccountNumberIsNull() {
        assertNull(service.maskAccountNumber(null));
    }

    @Test
    void shouldNeverContainOriginalAccountNumber_whenMasked() {
        String originalAccount = "1234567890";
        Transaction txn = fullTransaction();
        txn.setAccountNumber(originalAccount);

        Transaction masked = service.maskForLogging(txn);

        assertFalse(masked.getAccountNumber().contains("123456"));
    }

    // ---------------------------------------------------------------
    // Email masking
    // ---------------------------------------------------------------

    @Test
    void shouldMaskEmail_whenStandardFormat() {
        assertEquals("j***@bank.com", service.maskEmail("john.doe@bank.com"));
    }

    @Test
    void shouldRedactEmail_whenNoAtSign() {
        assertEquals("[EMAIL-REDACTED]", service.maskEmail("invalid-email"));
    }

    @Test
    void shouldRedactEmail_whenAtSignAtStart() {
        assertEquals("[EMAIL-REDACTED]", service.maskEmail("@domain.com"));
    }

    @Test
    void shouldReturnNull_whenEmailIsNull() {
        assertNull(service.maskEmail(null));
    }

    @Test
    void shouldNeverContainOriginalEmail_whenMasked() {
        String originalEmail = "john.doe@example.com";
        Transaction txn = fullTransaction();
        txn.setCustomerEmail(originalEmail);

        Transaction masked = service.maskForLogging(txn);

        assertFalse(masked.getCustomerEmail().contains("john.doe"));
    }

    // ---------------------------------------------------------------
    // Name masking
    // ---------------------------------------------------------------

    @Test
    void shouldMaskName_whenFullName() {
        assertEquals("J*** D***", service.maskName("John Doe"));
    }

    @Test
    void shouldMaskName_whenSingleName() {
        assertEquals("J***", service.maskName("John"));
    }

    @Test
    void shouldMaskName_whenMultipleParts() {
        assertEquals("J*** M*** D***", service.maskName("John Michael Doe"));
    }

    @Test
    void shouldReturnBlankName_whenBlank() {
        assertEquals("  ", service.maskName("  "));
    }

    @Test
    void shouldReturnNull_whenNameIsNull() {
        assertNull(service.maskName(null));
    }

    // ---------------------------------------------------------------
    // IP address masking
    // ---------------------------------------------------------------

    @Test
    void shouldMaskIpAddress_whenStandardIpv4() {
        assertEquals("192.168.1.***", service.maskIpAddress("192.168.1.100"));
    }

    @Test
    void shouldRedactIp_whenNoDots() {
        assertEquals("[IP-REDACTED]", service.maskIpAddress("localhost"));
    }

    @Test
    void shouldReturnNull_whenIpIsNull() {
        assertNull(service.maskIpAddress(null));
    }

    // ---------------------------------------------------------------
    // sanitizeText — null/empty handling
    // ---------------------------------------------------------------

    @Test
    void shouldReturnNull_whenTextIsNull() {
        assertNull(service.sanitizeText(null));
    }

    @Test
    void shouldReturnEmpty_whenTextIsEmpty() {
        assertEquals("", service.sanitizeText(""));
    }

    // ---------------------------------------------------------------
    // sanitizeText — PII redaction in free text
    // ---------------------------------------------------------------

    @Test
    void shouldRedactSsn_whenEmbeddedInText() {
        String input = "Customer SSN is 123-45-6789 on file";
        String result = service.sanitizeText(input);

        assertFalse(result.contains("123-45-6789"));
        assertTrue(result.contains("[SSN-REDACTED]"));
    }

    @Test
    void shouldRedactSsn_whenNoDashesInText() {
        String input = "SSN: 123456789";
        String result = service.sanitizeText(input);

        assertFalse(result.contains("123456789"));
    }

    @Test
    void shouldRedactAccountNumber_whenEmbeddedInText() {
        String input = "Account 1234567890 has been flagged";
        String result = service.sanitizeText(input);

        assertFalse(result.contains("1234567890"));
    }

    @Test
    void shouldRedactEmail_whenEmbeddedInText() {
        String input = "Notification sent to john.doe@bank.com";
        String result = service.sanitizeText(input);

        assertFalse(result.contains("john.doe@bank.com"));
        assertTrue(result.contains("[EMAIL-REDACTED]"));
    }

    @Test
    void shouldRedactMultiplePiiTypes_whenMixedInText() {
        String input = "User 123-45-6789 acct 1234567890 email user@test.com";
        String result = service.sanitizeText(input);

        assertFalse(result.contains("123-45-6789"));
        assertFalse(result.contains("1234567890"));
        assertFalse(result.contains("user@test.com"));
    }

    @Test
    void shouldNotModifyText_whenNoPiiPresent() {
        String input = "Transaction approved successfully";
        assertEquals(input, service.sanitizeText(input));
    }

    // ---------------------------------------------------------------
    // Helper
    // ---------------------------------------------------------------

    private Transaction fullTransaction() {
        Transaction txn = new Transaction();
        txn.setTransactionId("TXN-MASK-001");
        txn.setAccountNumber("9876543210");
        txn.setRoutingNumber("021000021");
        txn.setAmount(new BigDecimal("500.00"));
        txn.setCurrency("USD");
        txn.setType(Transaction.TransactionType.DEBIT);
        txn.setDescription("Test payment");
        txn.setCustomerSsn("987-65-4321");
        txn.setCustomerName("Jane Smith");
        txn.setCustomerEmail("jane.smith@example.com");
        txn.setOriginatingIp("10.0.0.50");
        return txn;
    }
}
