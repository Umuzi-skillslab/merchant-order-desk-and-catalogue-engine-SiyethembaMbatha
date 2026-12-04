package com.paynestsystem.providers;

import com.paynestsystem.domain.Transaction;

/**
 * An upstream payment processor (a "provider"): the party that actually moves
 * the money for a bank-scoped payment attempt. Not to be confused with the
 * {@code payment} package, which models the customer's payment rail.
 *
 * <p>The two {@code default} methods exist so that a provider written against the
 * original two-method contract still compiles; the real providers override both.
 */
public interface PaymentProvider {

    /**
     * Attempts to process the transaction through this provider.
     *
     * @param transaction the transaction to process
     * @return true if processing succeeded, false if it was declined
     */
    boolean process(Transaction transaction);

    /**
     * @return true if this provider is currently available for routing
     */
    boolean isAvailable();

    /**
     * Stable id used by rules, config and the audit trail (e.g. {@code "PROVIDER_A"}).
     */
    default String getName() {
        return getClass().getSimpleName();
    }

    /**
     * @return true if this provider can serve the given bank
     */
    default boolean supportsBank(String bank) {
        return true;
    }
}
