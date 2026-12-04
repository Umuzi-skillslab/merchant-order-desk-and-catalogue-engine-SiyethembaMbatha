package com.paynestsystem.rules;

import java.util.List;

import com.paynestsystem.domain.Transaction;

/**
 * A rule that may influence which payment provider is selected.
 *
 * <p>Only {@link #matches} and {@link #priority} are required. The {@code default}
 * methods let the engine audit a rule and let a rule nominate providers, and they
 * keep any rule written against the two-method contract compiling.
 *
 * <p><b>Priority policy:</b> a <em>lower</em> number is evaluated first and wins.
 */
public interface RoutingRule {

    /**
     * @param transaction the transaction being routed
     * @return true if this rule applies to the transaction
     */
    boolean matches(Transaction transaction);

    /**
     * Lower numbers are evaluated first and win ties against higher numbers.
     *
     * @return priority value for ordering rules
     */
    int priority();

    /** Identifier recorded in the audit trail. */
    default String name() {
        return getClass().getSimpleName();
    }

    /** What the engine does with this rule. */
    default RuleKind kind() {
        return RuleKind.ROUTE;
    }

    /**
     * Provider ids this rule nominates for the transaction, best first. Only used
     * for {@link RuleKind#ROUTE} and {@link RuleKind#FALLBACK} rules that matched.
     */
    default List<String> nominatedProviders(Transaction transaction) {
        return List.of();
    }

    /** A short human-readable account of why this rule did or did not match. */
    default String explain(Transaction transaction) {
        return "no detail provided";
    }
}
