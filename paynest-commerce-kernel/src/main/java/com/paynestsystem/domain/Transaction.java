package com.paynestsystem.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;

/**
 * One routable payment attempt: an exact rand amount, the bank it is drawn on,
 * and when it happened. This is the unit that is routed and risk-scored.
 *
 * <p>Money is a {@link BigDecimal} with exactly two decimal places, the same
 * rule {@link Product} follows: a sub-cent amount such as {@code 9.999} is
 * rejected instead of being silently rounded. {@code double} never enters the
 * domain; it would only ever be converted at a system boundary.
 */
public class Transaction {

    private final BigDecimal amount;
    private final String bank;
    private final Instant timestamp;

    /**
     * @param amount    amount in Rand, greater than zero, at most two decimal places
     * @param bank      bank identifier, e.g. {@code "FNB"} (compared case-insensitively
     *                  by the routing policy)
     * @param timestamp when the attempt happened
     */
    public Transaction(BigDecimal amount, String bank, Instant timestamp) {
        if (amount == null) {
            throw new IllegalArgumentException("Transaction amount must not be null");
        }
        if (amount.signum() <= 0) {
            throw new IllegalArgumentException("Transaction amount must be positive, was: " + amount);
        }
        if (amount.stripTrailingZeros().scale() > 2) {
            throw new IllegalArgumentException(
                    "Transaction amount must have at most 2 decimal places, was: " + amount);
        }
        if (bank == null || bank.isBlank()) {
            throw new IllegalArgumentException("Transaction bank must not be blank");
        }
        if (timestamp == null) {
            throw new IllegalArgumentException("Transaction timestamp must not be null");
        }
        this.amount = amount.setScale(2, RoundingMode.UNNECESSARY);
        this.bank = bank;
        this.timestamp = timestamp;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public String getBank() {
        return bank;
    }

    public Instant getTimestamp() {
        return timestamp;
    }

    @Override
    public String toString() {
        return "Transaction{amount=" + amount + ", bank='" + bank + "', timestamp=" + timestamp + '}';
    }
}
