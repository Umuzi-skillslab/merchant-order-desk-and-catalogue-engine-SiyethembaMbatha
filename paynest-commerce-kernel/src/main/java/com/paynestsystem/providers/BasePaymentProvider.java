package com.paynestsystem.providers;

import com.paynestsystem.config.RoutingConfig;
import com.paynestsystem.domain.Transaction;

/**
 * Honest simulation shared by the providers. There is no network call; the point
 * is that every outcome has a cause the routing demo can show:
 * <ol>
 *   <li>if the provider has been switched off ({@link #setAvailable}), the attempt is
 *       {@link ProviderOutcome#UNAVAILABLE};</li>
 *   <li>if the bank is not in this provider's supported set (from {@link RoutingConfig}),
 *       it is {@link ProviderOutcome#BANK_NOT_SUPPORTED};</li>
 *   <li>otherwise it is {@link ProviderOutcome#APPROVED}.</li>
 * </ol>
 */
public abstract class BasePaymentProvider implements PaymentProvider {

    private final String name;
    private final RoutingConfig config;
    private volatile boolean available = true;

    protected BasePaymentProvider(String name, RoutingConfig config) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Provider name must not be blank");
        }
        if (config == null) {
            throw new IllegalArgumentException("Provider requires a routing config");
        }
        this.name = name;
        this.config = config;
    }

    @Override
    public String getName() {
        return name;
    }

    @Override
    public boolean isAvailable() {
        return available;
    }

    /** Availability toggle used to simulate downtime. */
    public void setAvailable(boolean available) {
        this.available = available;
    }

    @Override
    public boolean supportsBank(String bank) {
        return config.supports(name, bank);
    }

    /** Runs the attempt and says exactly what happened. */
    public ProviderOutcome attempt(Transaction transaction) {
        if (transaction == null) {
            throw new IllegalArgumentException("Provider " + name + " requires a transaction");
        }
        if (!available) {
            return ProviderOutcome.UNAVAILABLE;
        }
        if (!supportsBank(transaction.getBank())) {
            return ProviderOutcome.BANK_NOT_SUPPORTED;
        }
        return ProviderOutcome.APPROVED;
    }

    @Override
    public boolean process(Transaction transaction) {
        return attempt(transaction) == ProviderOutcome.APPROVED;
    }

    @Override
    public String toString() {
        return name + (available ? "" : " (unavailable)");
    }
}
