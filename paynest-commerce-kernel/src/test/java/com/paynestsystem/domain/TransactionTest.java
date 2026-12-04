package com.paynestsystem.domain;

import java.math.BigDecimal;
import java.time.Instant;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TransactionTest {

    private static final Instant NOW = Instant.parse("2026-12-03T10:00:00Z");

    @Test
    void validTransaction_exposesItsFields() {
        Transaction transaction = new Transaction(new BigDecimal("500.00"), "FNB", NOW);

        assertEquals(new BigDecimal("500.00"), transaction.getAmount());
        assertEquals("FNB", transaction.getBank());
        assertEquals(NOW, transaction.getTimestamp());
    }

    @Test
    void amount_isAlwaysStoredWithTwoDecimalPlaces() {
        assertEquals(new BigDecimal("500.00"), new Transaction(new BigDecimal("500"), "FNB", NOW).getAmount());
        assertEquals(new BigDecimal("9.90"), new Transaction(new BigDecimal("9.9"), "FNB", NOW).getAmount());
        assertEquals(new BigDecimal("1000.00"), new Transaction(new BigDecimal("1E+3"), "FNB", NOW).getAmount());
    }

    @Test
    void amount_isExactBigDecimalNotDouble() {
        // 0.10 has no exact double form; BigDecimal keeps it exactly.
        assertEquals(new BigDecimal("0.10"), new Transaction(new BigDecimal("0.10"), "FNB", NOW).getAmount());
    }

    @Test
    void constructor_rejectsNullZeroAndNegativeAmounts() {
        assertThrows(IllegalArgumentException.class, () -> new Transaction(null, "FNB", NOW));
        assertThrows(IllegalArgumentException.class, () -> new Transaction(BigDecimal.ZERO, "FNB", NOW));
        assertThrows(IllegalArgumentException.class, () -> new Transaction(new BigDecimal("-0.01"), "FNB", NOW));
    }

    @Test
    void constructor_rejectsSubCentAmountsInsteadOfRoundingSilently() {
        assertThrows(IllegalArgumentException.class, () -> new Transaction(new BigDecimal("9.999"), "FNB", NOW));
        assertThrows(IllegalArgumentException.class, () -> new Transaction(new BigDecimal("0.001"), "FNB", NOW));
    }

    @Test
    void constructor_rejectsBlankOrNullBank() {
        assertThrows(IllegalArgumentException.class, () -> new Transaction(BigDecimal.TEN, null, NOW));
        assertThrows(IllegalArgumentException.class, () -> new Transaction(BigDecimal.TEN, "", NOW));
        assertThrows(IllegalArgumentException.class, () -> new Transaction(BigDecimal.TEN, "   ", NOW));
    }

    @Test
    void constructor_rejectsNullTimestamp() {
        assertThrows(IllegalArgumentException.class, () -> new Transaction(BigDecimal.TEN, "FNB", null));
    }

    @Test
    void toString_showsTheKeyFields() {
        String text = new Transaction(new BigDecimal("500.00"), "FNB", NOW).toString();

        assertTrue(text.contains("500.00"));
        assertTrue(text.contains("FNB"));
        assertTrue(text.contains("2026-12-03T10:00:00Z"));
    }
}
