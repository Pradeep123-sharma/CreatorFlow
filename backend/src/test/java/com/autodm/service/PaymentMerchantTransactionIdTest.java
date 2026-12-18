package com.autodm.service;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PaymentMerchantTransactionIdTest {

    @Test
    void generatedIdsFitPayusLimitAndRetainUuidUniqueness() {
        Set<String> transactionIds = new HashSet<>();

        for (int index = 0; index < 1_000; index++) {
            String transactionId = PaymentPersistenceService.generateMerchantTransactionId();
            assertTrue(transactionId.length() <= 25);
            assertTrue(transactionId.matches("[0-9a-z]+"));
            transactionIds.add(transactionId);
        }

        assertEquals(1_000, transactionIds.size());
    }
}
