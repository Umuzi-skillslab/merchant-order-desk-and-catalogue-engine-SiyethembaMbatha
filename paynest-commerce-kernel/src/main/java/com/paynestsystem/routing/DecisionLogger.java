package com.paynestsystem.routing;

import java.util.function.Consumer;

import com.paynestsystem.config.RoutingConfig;
import com.paynestsystem.domain.Transaction;
import com.paynestsystem.util.Money;

/**
 * Audit hook: one readable line per routing decision.
 *
 * <pre>
 * [RouteDecision] at=2026-12-03T10:00:00Z bank=FNB amount=R500.00 risk=LOW provider=PROVIDER_A
 *   fallback=false rules=[...] reason=...
 * </pre>
 * (shown wrapped here; the real output is a single line.)
 *
 * <p>By default lines go to the console; pass a sink to send them elsewhere
 * (the tests collect them in a list).
 */
public class DecisionLogger {

    private final Consumer<String> sink;

    public DecisionLogger() {
        this(line -> System.out.println(line));
    }

    public DecisionLogger(Consumer<String> sink) {
        if (sink == null) {
            throw new IllegalArgumentException("DecisionLogger requires a sink");
        }
        this.sink = sink;
    }

    /** Logs a decision without the transaction details. */
    public void log(RouteDecision decision) {
        sink.accept(format(decision));
    }

    /** Logs a decision together with the transaction it was made for. */
    public void log(Transaction transaction, RouteDecision decision) {
        sink.accept(format(transaction, decision));
    }

    public String format(RouteDecision decision) {
        return "[RouteDecision] " + decisionFields(decision);
    }

    public String format(Transaction transaction, RouteDecision decision) {
        if (transaction == null) {
            throw new IllegalArgumentException("Cannot log a decision without its transaction");
        }
        return "[RouteDecision] at=" + transaction.getTimestamp()
                + " bank=" + RoutingConfig.normalizeBank(transaction.getBank())
                + " amount=" + Money.formatRand(transaction.getAmount())
                + " " + decisionFields(decision);
    }

    private static String decisionFields(RouteDecision decision) {
        if (decision == null) {
            throw new IllegalArgumentException("Cannot log a null decision");
        }
        String provider = decision.hasProvider() ? decision.getSelectedProvider().getName() : "NONE";
        String risk = decision.getRiskLevel().map(Enum::name).orElse("NOT_ASSESSED");
        String reason = decision.getReason().replaceAll("\\R+", " ");
        return "risk=" + risk
                + " provider=" + provider
                + " fallback=" + decision.isFallbackUsed()
                + " rules=" + decision.getAppliedRules()
                + " reason=" + reason;
    }
}
