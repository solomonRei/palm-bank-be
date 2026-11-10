package com.palm.common.utils;

import java.security.SecureRandom;
import java.util.Random;

public class AccountUtils {

    private static final Random RANDOM = new SecureRandom();

    private AccountUtils() {
    }

    /** Generates a fictional account number like MD123456K. */
    public static String generateAccountNum() {
        int digits = 100000 + RANDOM.nextInt(900000);
        char letter = (char) ('A' + RANDOM.nextInt(26));
        return "MD" + digits + letter;
    }
}
