package com.paynestsystem.risk;

import java.time.Instant;

import com.paynestsystem.domain.Transaction;

/**
 * What the risk evaluator remembers about earlier attempts, kept behind an
 * interface so the velocity check can be tested with any history.
 */
public interface TransactionHistory {

    /** Remembers an attempt. */
    void record(Transaction transaction);

    /**
     * How many remembered attempts from this bank happened between the two
     * instants, both ends included. Banks are compared case-insensitively.
     */
    int countBetween(String bank, Instant fromInclusive, Instant toInclusive);
}
