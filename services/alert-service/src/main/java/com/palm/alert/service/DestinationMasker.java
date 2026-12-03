package com.palm.alert.service;

/** Destinations are stored masked: an alert log must not become a PII store. */
public final class DestinationMasker {

    private DestinationMasker() {
    }

    /** {@code chris@example.test} -> {@code c***@example.test}. */
    public static String email(String email) {
        if (email == null || email.isBlank()) return null;
        int at = email.indexOf('@');
        if (at <= 0) return "***";
        return email.charAt(0) + "***" + email.substring(at);
    }

    /** {@code +1 555 010 1234} -> {@code ***1234}. */
    public static String phone(String phone) {
        if (phone == null || phone.isBlank()) return null;
        String digits = phone.replaceAll("\\D", "");
        return "***" + (digits.length() <= 4 ? digits : digits.substring(digits.length() - 4));
    }
}
