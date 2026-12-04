package com.paynestsystem.routing;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import com.paynestsystem.providers.PaymentProvider;
import com.paynestsystem.risk.RiskLevel;

/**
 * Result of a routing decision: which provider was chosen, why, which rules ran
 * (in order), and whether the fallback path was used.
 *
 * <ul>
 *   <li>{@code selectedProvider} is {@code null} when no provider could be chosen;
 *       {@link #hasProvider()} says so without a null check.</li>
 *   <li>{@code fallbackUsed} is {@code true} only when the bank is supported but no primary
 *       provider qualified, so the fallback path engaged (even if it then found nothing).
 *       It is {@code false} for an unsupported bank.</li>
 *   <li>{@code riskLevel} is optional: the router attaches it with {@link #withRiskLevel}.</li>
 * </ul>
 */
public class RouteDecision {

    private final PaymentProvider selectedProvider;
    private final String reason;
    private final List<String> appliedRules;
    private final boolean fallbackUsed;
    private final RiskLevel riskLevel;

    public RouteDecision(
            PaymentProvider selectedProvider,
            String reason,
            List<String> appliedRules,
            boolean fallbackUsed) {
        this(selectedProvider, reason, appliedRules, fallbackUsed, null);
    }

    public RouteDecision(
            PaymentProvider selectedProvider,
            String reason,
            List<String> appliedRules,
            boolean fallbackUsed,
            RiskLevel riskLevel) {
        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("A routing decision must carry a reason");
        }
        this.selectedProvider = selectedProvider;
        this.reason = reason;
        this.appliedRules = appliedRules != null
                ? new ArrayList<>(appliedRules)
                : new ArrayList<>();
        this.fallbackUsed = fallbackUsed;
        this.riskLevel = riskLevel;
    }

    public PaymentProvider getSelectedProvider() {
        return selectedProvider;
    }

    public boolean hasProvider() {
        return selectedProvider != null;
    }

    public String getReason() {
        return reason;
    }

    /** Names of the rules that actually ran, in the order they ran. */
    public List<String> getAppliedRules() {
        return Collections.unmodifiableList(appliedRules);
    }

    public boolean isFallbackUsed() {
        return fallbackUsed;
    }

    public Optional<RiskLevel> getRiskLevel() {
        return Optional.ofNullable(riskLevel);
    }

    /** A copy of this decision carrying the given risk label. */
    public RouteDecision withRiskLevel(RiskLevel level) {
        return new RouteDecision(selectedProvider, reason, appliedRules, fallbackUsed, level);
    }

    @Override
    public String toString() {
        return "RouteDecision{provider=" + (selectedProvider == null ? "NONE" : selectedProvider.getName())
                + ", fallbackUsed=" + fallbackUsed
                + ", risk=" + (riskLevel == null ? "NOT_ASSESSED" : riskLevel)
                + ", rules=" + appliedRules
                + ", reason='" + reason + "'}";
    }
}
