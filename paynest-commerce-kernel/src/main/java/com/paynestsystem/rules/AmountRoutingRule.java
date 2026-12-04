package com.paynestsystem.rules;

import java.math.BigDecimal;
import java.util.List;

import com.paynestsystem.domain.Transaction;
import com.paynestsystem.util.Money;

/**
 * ROUTE: nominates one provider for an amount band. The band is
 * {@code (minExclusive, maxInclusive]}; either end may be open. The numbers are
 * handed in by the caller from {@code RoutingConfig}, never written in here.
 *
 * <p>Two rules built from the same threshold, one {@link #atMost} and one
 * {@link #above}, split every amount between two providers with no gap and no
 * overlap: the threshold itself belongs to the {@code atMost} side.
 */
public class AmountRoutingRule extends AbstractRoutingRule {

    private final String providerId;
    private final BigDecimal minExclusive;
    private final BigDecimal maxInclusive;

    public AmountRoutingRule(int priority, String providerId, BigDecimal minExclusive, BigDecimal maxInclusive) {
        super(priority);
        if (providerId == null || providerId.isBlank()) {
            throw new IllegalArgumentException("AmountRoutingRule requires a provider id");
        }
        if (minExclusive == null && maxInclusive == null) {
            throw new IllegalArgumentException("AmountRoutingRule needs at least one amount bound");
        }
        if (minExclusive != null && maxInclusive != null && minExclusive.compareTo(maxInclusive) >= 0) {
            throw new IllegalArgumentException("Amount band is empty: " + minExclusive + " is not below " + maxInclusive);
        }
        this.providerId = providerId;
        this.minExclusive = minExclusive;
        this.maxInclusive = maxInclusive;
    }

    /** Amounts up to and including {@code maxInclusive}. */
    public static AmountRoutingRule atMost(int priority, String providerId, BigDecimal maxInclusive) {
        if (maxInclusive == null) {
            throw new IllegalArgumentException("atMost requires an upper bound");
        }
        return new AmountRoutingRule(priority, providerId, null, maxInclusive);
    }

    /** Amounts strictly above {@code minExclusive}. */
    public static AmountRoutingRule above(int priority, String providerId, BigDecimal minExclusive) {
        if (minExclusive == null) {
            throw new IllegalArgumentException("above requires a lower bound");
        }
        return new AmountRoutingRule(priority, providerId, minExclusive, null);
    }

    @Override
    public boolean matches(Transaction transaction) {
        BigDecimal amount = transaction.getAmount();
        boolean aboveMin = minExclusive == null || amount.compareTo(minExclusive) > 0;
        boolean belowMax = maxInclusive == null || amount.compareTo(maxInclusive) <= 0;
        return aboveMin && belowMax;
    }

    @Override
    public String name() {
        return "AmountRoutingRule(" + providerId + ")";
    }

    @Override
    public List<String> nominatedProviders(Transaction transaction) {
        return List.of(providerId);
    }

    @Override
    public String explain(Transaction transaction) {
        return "amount " + Money.formatRand(transaction.getAmount())
                + (matches(transaction) ? " is within" : " is outside")
                + " the band " + band();
    }

    private String band() {
        if (minExclusive == null) {
            return "up to " + Money.formatRand(maxInclusive);
        }
        if (maxInclusive == null) {
            return "above " + Money.formatRand(minExclusive);
        }
        return "above " + Money.formatRand(minExclusive) + " and up to " + Money.formatRand(maxInclusive);
    }
}
