package com.paynestsystem.risk;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.paynestsystem.config.RoutingConfig;
import com.paynestsystem.domain.Transaction;

/**
 * Simple in-memory history for the demo and the tests. It keeps every attempt
 * for the life of the process; a production version would also expire old entries.
 */
public class InMemoryTransactionHistory implements TransactionHistory {

    private final Map<String, List<Instant>> attemptsByBank = new HashMap<>();

    @Override
    public synchronized void record(Transaction transaction) {
        if (transaction == null) {
            throw new IllegalArgumentException("Cannot record a null transaction");
        }
        attemptsByBank
                .computeIfAbsent(RoutingConfig.normalizeBank(transaction.getBank()), key -> new ArrayList<>())
                .add(transaction.getTimestamp());
    }

    @Override
    public synchronized int countBetween(String bank, Instant fromInclusive, Instant toInclusive) {
        List<Instant> attempts = attemptsByBank.get(RoutingConfig.normalizeBank(bank));
        if (attempts == null) {
            return 0;
        }
        int count = 0;
        for (Instant attempt : attempts) {
            if (!attempt.isBefore(fromInclusive) && !attempt.isAfter(toInclusive)) {
                count++;
            }
        }
        return count;
    }
}
