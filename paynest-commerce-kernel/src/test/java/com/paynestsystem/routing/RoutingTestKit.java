package com.paynestsystem.routing;

import java.math.BigDecimal;
import java.time.Instant;

import com.paynestsystem.domain.Transaction;

/** Test helper: short builders so the tests read like the scenarios they describe. */
public final class RoutingTestKit {

    /** A fixed instant, so no test depends on the wall clock. */
    public static final Instant T0 = Instant.parse("2026-12-03T10:00:00Z");

    private RoutingTestKit() {
    }

    public static Transaction tx(String amount, String bank) {
        return tx(amount, bank, T0);
    }

    public static Transaction tx(String amount, String bank, Instant at) {
        return new Transaction(new BigDecimal(amount), bank, at);
    }

    public static BigDecimal rand(String amount) {
        return new BigDecimal(amount);
    }
}
