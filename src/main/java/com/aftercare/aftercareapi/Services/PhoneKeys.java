package com.aftercare.aftercareapi.Services;

/** Reversed-digits key so "last four digits" is an indexed prefix search. Pure; never logs. */
public final class PhoneKeys {

    private PhoneKeys() {
    }

    /** Digits only; fewer than 7 digits gives null; the last 10 digits, reversed ({@code 514-555-0199} gives {@code 9910555415}). */
    public static String rev(String phone) {
        if (phone == null) {
            return null;
        }
        StringBuilder digits = new StringBuilder();
        for (int i = 0; i < phone.length(); i++) {
            char c = phone.charAt(i);
            if (c >= '0' && c <= '9') {
                digits.append(c);
            }
        }
        if (digits.length() < 7) {
            return null;
        }
        String last = digits.length() > 10 ? digits.substring(digits.length() - 10) : digits.toString();
        return new StringBuilder(last).reverse().toString();
    }
}
