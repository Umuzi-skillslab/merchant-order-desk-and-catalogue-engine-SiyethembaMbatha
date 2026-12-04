package com.paynestsystem.rules;

import com.paynestsystem.config.RoutingConfig;
import com.paynestsystem.domain.Transaction;

/**
 * GATE: the bank must be served by at least one configured provider. If it is
 * not, routing stops there: no provider, and fallback is never consulted,
 * because fallback is for supported banks only.
 */
public class BankSupportRule extends AbstractRoutingRule {

    private final RoutingConfig config;

    public BankSupportRule(int priority, RoutingConfig config) {
        super(priority);
        if (config == null) {
            throw new IllegalArgumentException("BankSupportRule requires a routing config");
        }
        this.config = config;
    }

    @Override
    public boolean matches(Transaction transaction) {
        return config.isBankSupported(transaction.getBank());
    }

    @Override
    public RuleKind kind() {
        return RuleKind.GATE;
    }

    @Override
    public String explain(Transaction transaction) {
        String bank = RoutingConfig.normalizeBank(transaction.getBank());
        if (matches(transaction)) {
            return "bank " + bank + " is supported by " + String.join(", ", config.providersSupporting(bank));
        }
        return "no configured provider supports bank " + bank;
    }
}
