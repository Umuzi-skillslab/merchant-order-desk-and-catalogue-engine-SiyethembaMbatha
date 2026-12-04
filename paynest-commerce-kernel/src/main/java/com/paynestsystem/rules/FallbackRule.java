package com.paynestsystem.rules;

import java.util.ArrayList;
import java.util.List;

import com.paynestsystem.config.RoutingConfig;
import com.paynestsystem.domain.Transaction;

/**
 * FALLBACK: applies when at least one of the configured fallback providers serves
 * the bank. The engine only consults it after every ROUTE rule has failed to
 * produce a usable provider, and it nominates the fallback providers in the
 * configured order.
 */
public class FallbackRule extends AbstractRoutingRule {

    private final RoutingConfig config;

    public FallbackRule(int priority, RoutingConfig config) {
        super(priority);
        if (config == null) {
            throw new IllegalArgumentException("FallbackRule requires a routing config");
        }
        this.config = config;
    }

    @Override
    public boolean matches(Transaction transaction) {
        return !servingFallbacks(transaction).isEmpty();
    }

    @Override
    public RuleKind kind() {
        return RuleKind.FALLBACK;
    }

    @Override
    public List<String> nominatedProviders(Transaction transaction) {
        return config.getFallbackProviders();
    }

    @Override
    public String explain(Transaction transaction) {
        String bank = RoutingConfig.normalizeBank(transaction.getBank());
        List<String> serving = servingFallbacks(transaction);
        if (!serving.isEmpty()) {
            return "bank " + bank + " is served by fallback provider(s) " + String.join(", ", serving);
        }
        if (config.getFallbackProviders().isEmpty()) {
            return "no fallback providers are configured";
        }
        return "none of the fallback providers " + config.getFallbackProviders() + " serves bank " + bank;
    }

    private List<String> servingFallbacks(Transaction transaction) {
        List<String> serving = new ArrayList<>();
        for (String providerId : config.getFallbackProviders()) {
            if (config.supports(providerId, transaction.getBank())) {
                serving.add(providerId);
            }
        }
        return serving;
    }
}
