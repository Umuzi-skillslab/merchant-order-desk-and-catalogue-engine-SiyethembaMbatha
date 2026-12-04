package com.paynestsystem.providers;

/**
 * The typed result of one processing attempt, so a decline always has a reason.
 */
public enum ProviderOutcome {
    /** The provider accepted the payment. */
    APPROVED,
    /** The provider is switched off or down. */
    UNAVAILABLE,
    /** The provider does not serve the transaction's bank. */
    BANK_NOT_SUPPORTED
}
