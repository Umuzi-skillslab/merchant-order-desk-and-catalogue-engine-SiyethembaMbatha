package com.paynestsystem.routing;

import java.util.ArrayList;
import java.util.List;

import com.paynestsystem.config.RoutingConfig;
import com.paynestsystem.providers.PaymentProvider;
import com.paynestsystem.providers.ProviderA;
import com.paynestsystem.risk.RiskLevel;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The decision contract: provider, reason, applied rules, fallback flag. */
class RouteDecisionTest {

    private final PaymentProvider provider = new ProviderA(RoutingConfig.defaults());

    @Test
    void fourArgumentContract_exposesProviderReasonRulesAndFallbackFlag() {
        RouteDecision decision = new RouteDecision(provider, "because", List.of("RuleOne", "RuleTwo"), true);

        assertSame(provider, decision.getSelectedProvider());
        assertTrue(decision.hasProvider());
        assertEquals("because", decision.getReason());
        assertEquals(List.of("RuleOne", "RuleTwo"), decision.getAppliedRules());
        assertTrue(decision.isFallbackUsed());
        assertTrue(decision.getRiskLevel().isEmpty());
    }

    @Test
    void aDecisionWithoutAProvider_saysSo() {
        RouteDecision decision = new RouteDecision(null, "nothing fits", List.of(), false);

        assertNull(decision.getSelectedProvider());
        assertFalse(decision.hasProvider());
    }

    @Test
    void appliedRules_areACopyAndCannotBeChangedAfterwards() {
        List<String> source = new ArrayList<>(List.of("RuleOne"));
        RouteDecision decision = new RouteDecision(provider, "because", source, false);

        source.add("Sneaky");

        assertEquals(List.of("RuleOne"), decision.getAppliedRules());
        assertThrows(UnsupportedOperationException.class, () -> decision.getAppliedRules().add("Sneaky"));
    }

    @Test
    void nullAppliedRules_becomeAnEmptyList() {
        assertEquals(List.of(), new RouteDecision(provider, "because", null, false).getAppliedRules());
    }

    @Test
    void aDecisionMustCarryAReadableReason() {
        assertThrows(IllegalArgumentException.class, () -> new RouteDecision(provider, null, List.of(), false));
        assertThrows(IllegalArgumentException.class, () -> new RouteDecision(provider, "  ", List.of(), false));
    }

    @Test
    void withRiskLevel_returnsACopyThatKeepsEverythingElse() {
        RouteDecision original = new RouteDecision(provider, "because", List.of("RuleOne"), true);

        RouteDecision scored = original.withRiskLevel(RiskLevel.HIGH);

        assertEquals(RiskLevel.HIGH, scored.getRiskLevel().orElseThrow());
        assertSame(provider, scored.getSelectedProvider());
        assertEquals("because", scored.getReason());
        assertEquals(List.of("RuleOne"), scored.getAppliedRules());
        assertTrue(scored.isFallbackUsed());
        assertTrue(original.getRiskLevel().isEmpty(), "the original is not changed");
    }

    @Test
    void toString_summarisesTheDecision() {
        String text = new RouteDecision(provider, "because", List.of("RuleOne"), false)
                .withRiskLevel(RiskLevel.LOW).toString();

        assertTrue(text.contains("PROVIDER_A"));
        assertTrue(text.contains("fallbackUsed=false"));
        assertTrue(text.contains("risk=LOW"));
        assertTrue(text.contains("RuleOne"));
        assertTrue(text.contains("because"));
        assertTrue(new RouteDecision(null, "x", List.of(), false).toString().contains("provider=NONE"));
    }
}
