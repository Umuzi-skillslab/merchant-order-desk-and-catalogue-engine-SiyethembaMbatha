package com.paynestsystem.service;

import java.util.ArrayList;
import java.util.List;

import com.paynestsystem.config.RoutingConfig;
import com.paynestsystem.domain.Transaction;
import com.paynestsystem.providers.ProviderA;
import com.paynestsystem.providers.ProviderB;
import com.paynestsystem.risk.BasicRiskEvaluator;
import com.paynestsystem.risk.RiskEvaluator;
import com.paynestsystem.risk.RiskLevel;
import com.paynestsystem.routing.DecisionLogger;
import com.paynestsystem.routing.DefaultRoutingEngine;
import com.paynestsystem.routing.RouteDecision;
import com.paynestsystem.routing.RoutingEngine;
import com.paynestsystem.rules.StandardRules;

import org.junit.jupiter.api.Test;

import static com.paynestsystem.routing.RoutingTestKit.T0;
import static com.paynestsystem.routing.RoutingTestKit.tx;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TransactionRouterTest {

    private final RoutingConfig config = RoutingConfig.defaults();
    private final ProviderA providerA = new ProviderA(config);
    private final ProviderB providerB = new ProviderB(config);
    private final List<String> auditLines = new ArrayList<>();

    private TransactionRouter router() {
        return new TransactionRouter(
                new BasicRiskEvaluator(config),
                new DefaultRoutingEngine(StandardRules.create(config), List.of(providerA, providerB), config),
                new DecisionLogger(auditLines::add));
    }

    // ---- the three questions answered together ---------------------------------------

    @Test
    void lowAmount_isRoutedScoredAndLogged() {
        RouteDecision decision = router().route(tx("500.00", "FNB"));

        assertSame(providerA, decision.getSelectedProvider());
        assertEquals(RiskLevel.LOW, decision.getRiskLevel().orElseThrow());
        assertFalse(decision.isFallbackUsed());
        assertEquals(1, auditLines.size());
        assertTrue(auditLines.get(0).contains("provider=PROVIDER_A"));
        assertTrue(auditLines.get(0).contains("risk=LOW"));
    }

    @Test
    void unsupportedBank_stillGetsARiskLabelAndAnAuditLine() {
        RouteDecision decision = router().route(tx("25000.00", "UNKNOWN_BANK"));

        assertFalse(decision.hasProvider());
        assertFalse(decision.isFallbackUsed());
        assertEquals(RiskLevel.HIGH, decision.getRiskLevel().orElseThrow());
        assertEquals(1, auditLines.size());
        assertTrue(auditLines.get(0).contains("provider=NONE"));
        assertTrue(auditLines.get(0).contains("risk=HIGH"));
    }

    @Test
    void fallback_isRecordedOnTheDecisionAndInTheLog() {
        providerA.setAvailable(false);

        RouteDecision decision = router().route(tx("300.00", "FNB"));

        assertSame(providerB, decision.getSelectedProvider());
        assertTrue(decision.isFallbackUsed());
        assertTrue(auditLines.get(0).contains("fallback=true"));
        assertTrue(auditLines.get(0).contains("skipped PROVIDER_A: provider is unavailable"));
    }

    @Test
    void velocity_isRememberedAcrossCallsToTheSameRouter() {
        TransactionRouter router = router();

        router.route(tx("200.00", "ABSA", T0));
        router.route(tx("200.00", "ABSA", T0.plusSeconds(30)));
        RouteDecision third = router.route(tx("200.00", "ABSA", T0.plusSeconds(60)));

        assertEquals(RiskLevel.MEDIUM, third.getRiskLevel().orElseThrow());
        assertEquals(3, auditLines.size());
    }

    // ---- collaboration with its parts --------------------------------------------------

    @Test
    void usesTheRiskEvaluatorAndEngineItIsGiven() {
        RiskEvaluator alwaysHigh = transaction -> RiskLevel.HIGH;
        RoutingEngine fixedEngine = transaction ->
                new RouteDecision(providerB, "fixed for the test", List.of("StubRule"), false);
        TransactionRouter router = new TransactionRouter(alwaysHigh, fixedEngine, new DecisionLogger(auditLines::add));

        RouteDecision decision = router.route(tx("1.00", "FNB"));

        assertSame(providerB, decision.getSelectedProvider());
        assertEquals(RiskLevel.HIGH, decision.getRiskLevel().orElseThrow());
        assertTrue(auditLines.get(0).contains("reason=fixed for the test"));
    }

    // ---- guards ---------------------------------------------------------------------------

    @Test
    void constructor_rejectsMissingParts() {
        RiskEvaluator risk = new BasicRiskEvaluator(config);
        RoutingEngine engine = new DefaultRoutingEngine(StandardRules.create(config), List.of(providerA), config);
        DecisionLogger logger = new DecisionLogger(line -> { });

        assertThrows(IllegalArgumentException.class, () -> new TransactionRouter(null, engine, logger));
        assertThrows(IllegalArgumentException.class, () -> new TransactionRouter(risk, null, logger));
        assertThrows(IllegalArgumentException.class, () -> new TransactionRouter(risk, engine, null));
    }

    @Test
    void route_rejectsANullTransaction() {
        assertThrows(IllegalArgumentException.class, () -> router().route((Transaction) null));
    }
}
