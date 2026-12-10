package com.example.homeaura;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * PhoneUtilsTest — verifies normalization of every accepted input format to
 * the same canonical 10-digit key, and rejection of invalid inputs.
 * Covers registration scenarios 5 (formatting variants) and 6 (digit count).
 */
public class PhoneUtilsTest {

    private static final String CANONICAL = "9876543210";

    // Scenario 5: accepted formatting variants must normalize identically
    @Test
    public void plainTenDigits_normalize() {
        assertEquals(CANONICAL, PhoneUtils.normalize("9876543210"));
    }

    @Test
    public void withSpaces_normalize() {
        assertEquals(CANONICAL, PhoneUtils.normalize("98765 43210"));
        assertEquals(CANONICAL, PhoneUtils.normalize("987 654 3210"));
    }

    @Test
    public void withHyphens_normalize() {
        assertEquals(CANONICAL, PhoneUtils.normalize("98765-43210"));
        assertEquals(CANONICAL, PhoneUtils.normalize("98-765-43210"));
    }

    @Test
    public void withPlus91CountryCode_normalize() {
        assertEquals(CANONICAL, PhoneUtils.normalize("+919876543210"));
        assertEquals(CANONICAL, PhoneUtils.normalize("+91 98765 43210"));
        assertEquals(CANONICAL, PhoneUtils.normalize("+91-9876543210"));
    }

    @Test
    public void with91CountryCodeNoPlus_normalize() {
        assertEquals(CANONICAL, PhoneUtils.normalize("919876543210"));
    }

    @Test
    public void withLeadingZeroTrunkPrefix_normalize() {
        assertEquals(CANONICAL, PhoneUtils.normalize("09876543210"));
    }

    @Test
    public void withParenthesesAndMixedFormatting_normalize() {
        assertEquals(CANONICAL, PhoneUtils.normalize("(+91) 98765-43210"));
    }

    @Test
    public void doesNotAlterValidDigits() {
        // Normalization must never change the actual number
        assertEquals("7410852963", PhoneUtils.normalize("+91 74108 52963"));
    }

    // Scenario 6: wrong digit counts must be rejected
    @Test
    public void nineDigits_rejected() {
        assertNull(PhoneUtils.normalize("987654321"));
        assertNull(PhoneUtils.normalize("+91987654321"));
    }

    @Test
    public void elevenDigitsWithoutPrefix_rejected() {
        assertNull(PhoneUtils.normalize("98765432101"));
    }

    @Test
    public void emptyAndNull_rejected() {
        assertNull(PhoneUtils.normalize(null));
        assertNull(PhoneUtils.normalize(""));
        assertNull(PhoneUtils.normalize("   "));
        assertNull(PhoneUtils.normalize("+-"));
    }

    // Indian mobile numbers must start with 6-9
    @Test
    public void invalidLeadingDigit_rejected() {
        assertNull(PhoneUtils.normalize("5876543210"));
        assertNull(PhoneUtils.normalize("0876543210")); // starts with 0 after strip check
    }

    @Test
    public void leadingFiveWithCountryCode_rejected() {
        assertNull(PhoneUtils.normalize("+915876543210"));
    }

    @Test
    public void letters_rejected() {
        assertNull(PhoneUtils.normalize("98765A3210"));
    }

    // isValid checks the canonical form directly
    @Test
    public void isValidAcceptsCanonicalOnly() {
        assertTrue(PhoneUtils.isValid("9876543210"));
        assertTrue(PhoneUtils.isValid("6123456789"));
        assertTrue(PhoneUtils.isValid("9123456789"));
        assertFalse(PhoneUtils.isValid("5876543210"));
        assertFalse(PhoneUtils.isValid("987654321"));
        assertFalse(PhoneUtils.isValid("0987654321"));
        assertFalse(PhoneUtils.isValid(null));
        assertFalse(PhoneUtils.isValid(""));
    }

    // Reservation document IDs must be stable per number
    @Test
    public void reservationIdIsStable() {
        assertEquals("9876543210", PhoneUtils.reservationId("9876543210"));
        assertEquals(
                PhoneUtils.reservationId(PhoneUtils.normalize("+91 98765-43210")),
                PhoneUtils.reservationId("9876543210"));
    }
}
