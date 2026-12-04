package com.paynestsystem.routing;

import java.util.ArrayList;
import java.util.List;

import com.paynestsystem.config.RoutingConfig;
import com.paynestsystem.domain.Transaction;
import com.paynestsystem.providers.ProviderA;
import com.paynestsystem.risk.RiskLevel;
import com.paynestsystem.rules.StandardRules;

import org.junit.jupiter.api.Test;

import static com.paynestsystem.routing.RoutingTestKit.tx;
import static com.paynestsystem.util.ConsoleCapture.capture;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DecisionLoggerTest {

    private final RoutingConfig config = RoutingConfig.defaults();
    private final ProviderA providerA = new ProviderA(config);
    private final DefaultRoutingEngine engine = new DefaultRoutingEngine(
            StandardRules.create(config), List.of(providerA), config);

    @Test
    void format_isOneLineWithEveryAuditField() {
        Transaction transaction = tx("500.00", "fnb");
        RouteDecision decision = engine.route(transaction).withRiskLevel(RiskLevel.LOW);

        String line = new DecisionLogger().format(transaction, decision);

        assertFalse(line.contains("\n") || line.contains("\r"), "one line per decision");
        assertTrue(line.startsWith("[RouteDecision] at=2026-12-03T10:00:00Z bank=FNB amount=R500.00 risk=LOW"));
        assertTrue(line.contains("provider=PROVIDER_A"));
        assertTrue(line.contains("fallback=false"));
        assertTrue(line.contains("rules=[BankSupportRule, AmountRoutingRule(PROVIDER_A), AmountRoutingRule(PROVIDER_B)]"));
        assertTrue(line.contains("reason=BankSupportRule matched"));
    }

    @Test
    void format_showsNoneAndNotAssessedWhenThereIsNoProviderOrRisk() {
        Transaction transaction = tx("500.00", "UNKNOWN_BANK");
        RouteDecision decision = engine.route(transaction);

        String line = new DecisionLogger().format(transaction, decision);

        assertTrue(line.contains("provider=NONE"));
        assertTrue(line.contains("risk=NOT_ASSESSED"));
        assertTrue(line.contains("rules=[BankSupportRule]"));
        assertTrue(line.contains("no configured provider supports bank UNKNOWN_BANK"));
    }

    @Test
    void format_withoutATransaction_stillShowsTheDecision() {
        RouteDecision decision = engine.route(tx("500.00", "FNB")).withRiskLevel(RiskLevel.MEDIUM);

        String line = new DecisionLogger().format(decision);

        assertTrue(line.startsWith("[RouteDecision] risk=MEDIUM provider=PROVIDER_A fallback=false"));
    }

    @Test
    void log_sendsExactlyOneLinePerDecisionToTheSink() {
        List<String> lines = new ArrayList<>();
        DecisionLogger logger = new DecisionLogger(lines::add);
        Transaction transaction = tx("500.00", "FNB");

        logger.log(transaction, engine.route(transaction));
        logger.log(engine.route(transaction));

        assertEquals(2, lines.size());
        assertTrue(lines.get(0).contains("amount=R500.00"));
        assertFalse(lines.get(1).contains("amount="));
    }

    @Test
    void aMultiLineReasonIsFlattenedToOneLine() {
        RouteDecision decision = new RouteDecision(providerA, "first part\nsecond part\r\nthird part", List.of(), false);

        String line = new DecisionLogger().format(tx("1.00", "FNB"), decision);

        assertTrue(line.contains("reason=first part second part third part"));
        assertFalse(line.contains("\n"));
    }

    @Test
    void theDefaultLoggerWritesToTheConsole() {
        Transaction transaction = tx("500.00", "FNB");
        RouteDecision decision = engine.route(transaction);

        String output = capture(() -> new DecisionLogger().log(transaction, decision));

        assertTrue(output.startsWith("[RouteDecision] at="));
        assertEquals(1, output.lines().count());
    }

    @Test
    void guards_rejectMissingPieces() {
        DecisionLogger logger = new DecisionLogger(line -> { });
        RouteDecision decision = engine.route(tx("500.00", "FNB"));

        assertThrows(IllegalArgumentException.class, () -> new DecisionLogger(null));
        assertThrows(IllegalArgumentException.class, () -> logger.format(null, decision));
        assertThrows(IllegalArgumentException.class, () -> logger.format(tx("1.00", "FNB"), null));
        assertThrows(IllegalArgumentException.class, () -> logger.format((RouteDecision) null));
    }
}
