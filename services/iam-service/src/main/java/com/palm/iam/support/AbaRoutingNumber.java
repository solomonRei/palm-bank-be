package com.palm.iam.support;

/**
 * ABA routing transit number check: nine digits whose weighted sum with weights 3-7-1 repeated is a
 * multiple of ten, i.e. {@code 3(d1+d4+d7) + 7(d2+d5+d8) + (d3+d6+d9) ≡ 0 (mod 10)}.
 */
public final class AbaRoutingNumber {

    private static final int[] WEIGHTS = {3, 7, 1, 3, 7, 1, 3, 7, 1};

    private AbaRoutingNumber() {
    }

    public static boolean isValid(String routingNumber) {
        if (routingNumber == null || !routingNumber.matches("\\d{9}")) {
            return false;
        }
        int sum = 0;
        for (int i = 0; i < 9; i++) {
            sum += WEIGHTS[i] * (routingNumber.charAt(i) - '0');
        }
        return sum % 10 == 0;
    }
}
