package com.paynestsystem.rules;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import com.paynestsystem.config.RoutingConfig;

/**
 * The PayNest rule set, in one place, so the priority order is easy to read and
 * easy to extend.
 *
 * <pre>
 *   10  BankSupportRule                    GATE      bank must be supported, else stop
 *   20  AmountRoutingRule(PROVIDER_A)      ROUTE     small payments (up to the small-amount limit)
 *   30  AmountRoutingRule(PROVIDER_B)      ROUTE     larger payments (above the small-amount limit)
 *   90  FallbackRule                       FALLBACK  only if no ROUTE rule gave a usable provider
 * </pre>
 *
 * <p><b>Adding Provider C:</b> add its id, bank set and fallback position to
 * {@code RoutingConfig}, write one {@code ProviderC} class, and add one line here
 * (a new rule, with a priority number that says where it ranks). The engine,
 * {@code RouteDecision}, the logger and the existing rules do not change.
 */
public final class StandardRules {

    /** Runs first: nothing else matters if no provider serves the bank. */
    public static final int BANK_SUPPORT_PRIORITY = 10;
    /** The cheap rail for small payments. */
    public static final int SMALL_AMOUNT_PRIORITY = 20;
    /** The rail for larger payments. */
    public static final int LARGE_AMOUNT_PRIORITY = 30;
    /** Runs last, and only when nothing above produced a usable provider. */
    public static final int FALLBACK_PRIORITY = 90;

    private StandardRules() {
    }

    public static List<RoutingRule> create(RoutingConfig config) {
        if (config == null) {
            throw new IllegalArgumentException("StandardRules requires a routing config");
        }
        BigDecimal smallAmountMax = config.threshold(RoutingConfig.SMALL_AMOUNT_MAX);

        List<RoutingRule> rules = new ArrayList<>();
        rules.add(new BankSupportRule(BANK_SUPPORT_PRIORITY, config));
        rules.add(AmountRoutingRule.atMost(SMALL_AMOUNT_PRIORITY, RoutingConfig.PROVIDER_A, smallAmountMax));
        rules.add(AmountRoutingRule.above(LARGE_AMOUNT_PRIORITY, RoutingConfig.PROVIDER_B, smallAmountMax));
        rules.add(new FallbackRule(FALLBACK_PRIORITY, config));
        return rules;
    }
}
