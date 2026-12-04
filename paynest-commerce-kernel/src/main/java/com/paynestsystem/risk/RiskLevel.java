package com.paynestsystem.risk;

/**
 * Coarse risk label on a payment attempt, so downstream teams can prioritise reviews.
 * Every label is derived from stated inputs by {@link BasicRiskEvaluator}.
 */
public enum RiskLevel {
    LOW,
    MEDIUM,
    HIGH;

    /** One step up, capped at {@link #HIGH}. */
    public RiskLevel escalate() {
        return this == LOW ? MEDIUM : HIGH;
    }
}
