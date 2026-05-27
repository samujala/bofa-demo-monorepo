package com.bofa.txn;

import com.bofa.txn.model.Transaction;

import java.util.regex.Pattern;

/**
 * Masks personally identifiable information in transaction records
 * before logging, external API calls, or analytics emission.
 *
 * Compliance: GLBA (Gramm-Leach-Bliley Act), CCPA, internal PII policy.
 *
 * CRITICAL: PII must never appear in application logs, error messages,
 * analytics events, or third-party API payloads.
 */
public class PiiMaskingService {

    private static final Pattern SSN_PATTERN = Pattern.compile("\\d{3}-?\\d{2}-?\\d{4}");
    private static final Pattern ACCOUNT_PATTERN = Pattern.compile("\\d{8,17}");
    private static final Pattern EMAIL_PATTERN = Pattern.compile("[\\w.+-]+@[\\w-]+\\.[\\w.]+");

    /**
     * Returns a deep copy of the transaction with all PII fields masked.
     * Original transaction is never modified.
     */
    public Transaction maskForLogging(Transaction original) {
        if (original == null) {
            return null;
        }

        Transaction masked = copyTransaction(original);

        // Mask SSN: 123-45-6789 -> ***-**-6789
        if (masked.getCustomerSsn() != null) {
            masked.setCustomerSsn(maskSsn(masked.getCustomerSsn()));
        }

        // Mask account number: 1234567890 -> ******7890
        if (masked.getAccountNumber() != null) {
            masked.setAccountNumber(maskAccountNumber(masked.getAccountNumber()));
        }

        // Mask email: john.doe@bank.com -> j***@bank.com
        if (masked.getCustomerEmail() != null) {
            masked.setCustomerEmail(maskEmail(masked.getCustomerEmail()));
        }

        // Mask customer name: John Doe -> J*** D***
        if (masked.getCustomerName() != null) {
            masked.setCustomerName(maskName(masked.getCustomerName()));
        }

        // Mask IP address for privacy
        if (masked.getOriginatingIp() != null) {
            masked.setOriginatingIp(maskIpAddress(masked.getOriginatingIp()));
        }

        return masked;
    }

    /**
     * Scans a free-text string for embedded PII and replaces it.
     * Used for sanitizing log messages and error descriptions.
     */
    public String sanitizeText(String text) {
        if (text == null || text.isEmpty()) {
            return text;
        }

        String result = text;

        // Replace SSNs
        result = SSN_PATTERN.matcher(result).replaceAll("[SSN-REDACTED]");

        // Replace account numbers (8-17 digit sequences)
        result = ACCOUNT_PATTERN.matcher(result).replaceAll("[ACCT-REDACTED]");

        // Replace email addresses
        result = EMAIL_PATTERN.matcher(result).replaceAll("[EMAIL-REDACTED]");

        return result;
    }

    // --- Private helpers ---

    String maskSsn(String ssn) {
        if (ssn == null) return null;
        String digits = ssn.replaceAll("[^\\d]", "");
        if (digits.length() != 9) {
            // Non-standard SSN format — mask entirely
            return "[SSN-REDACTED]";
        }
        return "***-**-" + digits.substring(5);
    }

    String maskAccountNumber(String accountNumber) {
        if (accountNumber == null) return null;
        if (accountNumber.length() <= 4) {
            return "****";
        }
        String lastFour = accountNumber.substring(accountNumber.length() - 4);
        return "*".repeat(accountNumber.length() - 4) + lastFour;
    }

    String maskEmail(String email) {
        if (email == null) return null;
        int atIndex = email.indexOf('@');
        if (atIndex <= 0) {
            return "[EMAIL-REDACTED]";
        }
        return email.charAt(0) + "***" + email.substring(atIndex);
    }

    String maskName(String name) {
        if (name == null || name.isBlank()) return name;
        String[] parts = name.trim().split("\\s+");
        StringBuilder masked = new StringBuilder();
        for (int i = 0; i < parts.length; i++) {
            if (i > 0) masked.append(" ");
            if (parts[i].length() > 0) {
                masked.append(parts[i].charAt(0)).append("***");
            }
        }
        return masked.toString();
    }

    String maskIpAddress(String ip) {
        if (ip == null) return null;
        int lastDot = ip.lastIndexOf('.');
        if (lastDot < 0) return "[IP-REDACTED]";
        return ip.substring(0, lastDot) + ".***";
    }

    private Transaction copyTransaction(Transaction original) {
        Transaction copy = new Transaction();
        copy.setTransactionId(original.getTransactionId());
        copy.setAccountNumber(original.getAccountNumber());
        copy.setRoutingNumber(original.getRoutingNumber());
        copy.setAmount(original.getAmount());
        copy.setCurrency(original.getCurrency());
        copy.setType(original.getType());
        copy.setStatus(original.getStatus());
        copy.setDescription(original.getDescription());
        copy.setMerchantName(original.getMerchantName());
        copy.setCustomerSsn(original.getCustomerSsn());
        copy.setCustomerName(original.getCustomerName());
        copy.setCustomerEmail(original.getCustomerEmail());
        copy.setTimestamp(original.getTimestamp());
        copy.setOriginatingIp(original.getOriginatingIp());
        copy.setDeviceFingerprint(original.getDeviceFingerprint());
        copy.setInternationalFlag(original.isInternationalFlag());
        return copy;
    }
}
