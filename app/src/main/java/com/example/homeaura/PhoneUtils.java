package com.example.homeaura;

import java.util.Locale;

/**
 * PhoneUtils — Normalization and validation for Indian mobile numbers.
 *
 * The canonical stored/compared form is exactly 10 digits starting with 6-9
 * (e.g. "9876543210"). All uniqueness logic (phone_reservations documents,
 * user profile "phone"/"phoneNormalized" fields) must go through normalize()
 * so that "+91 98765 43210", "98765-43210", "09876543210" and
 * "919876543210" all resolve to the same reservation key.
 *
 * normalize() never changes the digits of a valid 10-digit number — it only
 * strips permitted formatting characters and recognised country/trunk
 * prefixes. Anything that cannot be reduced to a valid Indian mobile number
 * returns null so callers can reject it.
 */
public final class PhoneUtils {

    private PhoneUtils() {}

    /**
     * Reduces raw user input to the canonical 10-digit form, or null if the
     * input cannot represent a valid Indian mobile number.
     */
    public static String normalize(String raw) {
        if (raw == null) return null;

        // Strip every non-digit (spaces, hyphens, parentheses, '+', etc.)
        String digits = raw.replaceAll("\\D", "");
        if (digits.isEmpty()) return null;

        // Recognised prefixes on top of the 10-digit subscriber number:
        //  - leading 0   (trunk prefix)   → 11 digits total
        //  - leading 91  (country code)   → 12 digits total
        //  - leading 091 is covered by the 0-strip followed by the 91-strip
        if (digits.length() == 11 && digits.startsWith("0")) {
            digits = digits.substring(1);
        }
        if (digits.length() == 12 && digits.startsWith("91")) {
            digits = digits.substring(2);
        }

        if (!isValid(digits)) return null;

        // Canonical comparison form
        return digits;
    }

    /** True only for the canonical form: 10 digits starting 6-9. */
    public static boolean isValid(String normalized) {
        return normalized != null && normalized.matches("^[6-9]\\d{9}$");
    }

    /** Stable Firestore document ID for the reservation index. */
    public static String reservationId(String normalizedPhone) {
        return normalizedPhone.toLowerCase(Locale.ROOT);
    }
}
