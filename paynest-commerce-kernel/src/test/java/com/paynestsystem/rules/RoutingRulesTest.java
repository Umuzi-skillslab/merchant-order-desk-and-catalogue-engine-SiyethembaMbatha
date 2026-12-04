package com.paynestsystem.rules;

import java.util.List;

import com.paynestsystem.config.RoutingConfig;
import com.paynestsystem.domain.Transaction;

import org.junit.jupiter.api.Test;

import static com.paynestsystem.routing.RoutingTestKit.rand;
import static com.paynestsystem.routing.RoutingTestKit.tx;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RoutingRulesTest {

    private final RoutingConfig config = RoutingConfig.defaults();

    // ---- AmountRoutingRule ---------------------------------------------------

    @Test
    void atMost_includesTheThresholdItself() {
        AmountRoutingRule small = AmountRoutingRule.atMost(20, "PROVIDER_A", rand("1000.00"));

        assertTrue(small.matches(tx("0.01", "FNB")));
        assertTrue(small.matches(tx("999.99", "FNB")));
        assertTrue(small.matches(tx("1000.00", "FNB")));
        assertFalse(small.matches(tx("1000.01", "FNB")));
    }

    @Test
    void above_excludesTheThresholdItself() {
        AmountRoutingRule large = AmountRoutingRule.above(30, "PROVIDER_B", rand("1000.00"));

        assertFalse(large.matches(tx("999.99", "FNB")));
        assertFalse(large.matches(tx("1000.00", "FNB")));
        assertTrue(large.matches(tx("1000.01", "FNB")));
        assertTrue(large.matches(tx("1000000.00", "FNB")));
    }

    @Test
    void atMostAndAbove_splitEveryAmountWithNoGapAndNoOverlap() {
        AmountRoutingRule small = AmountRoutingRule.atMost(20, "PROVIDER_A", rand("1000.00"));
        AmountRoutingRule large = AmountRoutingRule.above(30, "PROVIDER_B", rand("1000.00"));

        for (String amount : List.of("0.01", "500.00", "999.99", "1000.00", "1000.01", "5000.00", "99999.99")) {
            Transaction transaction = tx(amount, "FNB");
            assertTrue(small.matches(transaction) ^ large.matches(transaction),
                    "exactly one band should take " + amount);
        }
    }

    @Test
    void bandWithBothBounds_isOpenBelowAndClosedAbove() {
        AmountRoutingRule middle = new AmountRoutingRule(25, "PROVIDER_C", rand("1000.00"), rand("5000.00"));

        assertFalse(middle.matches(tx("1000.00", "FNB")));
        assertTrue(middle.matches(tx("1000.01", "FNB")));
        assertTrue(middle.matches(tx("5000.00", "FNB")));
        assertFalse(middle.matches(tx("5000.01", "FNB")));
    }

    @Test
    void amountRule_nominatesItsProvider_andNamesItselfAfterIt() {
        AmountRoutingRule small = AmountRoutingRule.atMost(20, "PROVIDER_A", rand("1000.00"));

        assertEquals(List.of("PROVIDER_A"), small.nominatedProviders(tx("500.00", "FNB")));
        assertEquals("AmountRoutingRule(PROVIDER_A)", small.name());
        assertEquals(RuleKind.ROUTE, small.kind());
        assertEquals(20, small.priority());
    }

    @Test
    void amountRule_explainsItself() {
        AmountRoutingRule small = AmountRoutingRule.atMost(20, "PROVIDER_A", rand("1000.00"));
        AmountRoutingRule large = AmountRoutingRule.above(30, "PROVIDER_B", rand("1000.00"));
        AmountRoutingRule middle = new AmountRoutingRule(25, "PROVIDER_C", rand("1000.00"), rand("5000.00"));

        assertEquals("amount R500.00 is within the band up to R1,000.00", small.explain(tx("500.00", "FNB")));
        assertEquals("amount R5,000.00 is outside the band up to R1,000.00", small.explain(tx("5000.00", "FNB")));
        assertEquals("amount R5,000.00 is within the band above R1,000.00", large.explain(tx("5000.00", "FNB")));
        assertEquals("amount R2,000.00 is within the band above R1,000.00 and up to R5,000.00",
                middle.explain(tx("2000.00", "FNB")));
    }

    @Test
    void amountRule_rejectsBadConstruction() {
        assertThrows(IllegalArgumentException.class, () -> AmountRoutingRule.atMost(1, " ", rand("1.00")));
        assertThrows(IllegalArgumentException.class, () -> AmountRoutingRule.atMost(1, "A", null));
        assertThrows(IllegalArgumentException.class, () -> AmountRoutingRule.above(1, "A", null));
        assertThrows(IllegalArgumentException.class, () -> new AmountRoutingRule(1, "A", null, null));
        assertThrows(IllegalArgumentException.class,
                () -> new AmountRoutingRule(1, "A", rand("5.00"), rand("5.00")));
        assertThrows(IllegalArgumentException.class,
                () -> new AmountRoutingRule(1, "A", rand("9.00"), rand("5.00")));
    }

    // ---- BankSupportRule -----------------------------------------------------

    @Test
    void bankSupportRule_matchesOnlyBanksSomeProviderServes() {
        BankSupportRule rule = new BankSupportRule(10, config);

        assertTrue(rule.matches(tx("100.00", "FNB")));
        assertTrue(rule.matches(tx("100.00", "capitec")));
        assertFalse(rule.matches(tx("100.00", "UNKNOWN_BANK")));
    }

    @Test
    void bankSupportRule_isAGate_andExplainsWhatIsMissing() {
        BankSupportRule rule = new BankSupportRule(10, config);

        assertEquals(RuleKind.GATE, rule.kind());
        assertEquals("BankSupportRule", rule.name());
        assertEquals("bank FNB is supported by PROVIDER_A, PROVIDER_B", rule.explain(tx("100.00", "fnb")));
        assertEquals("bank NEDBANK is supported by PROVIDER_B", rule.explain(tx("100.00", "NEDBANK")));
        assertEquals("no configured provider supports bank UNKNOWN_BANK", rule.explain(tx("100.00", "unknown_bank")));
    }

    @Test
    void bankSupportRule_followsTheConfig() {
        RoutingConfig custom = new RoutingConfig();
        custom.setSupportedBanks("PROVIDER_A", List.of("NEDBANK"));
        BankSupportRule rule = new BankSupportRule(10, custom);

        assertTrue(rule.matches(tx("100.00", "NEDBANK")));
        assertFalse(rule.matches(tx("100.00", "FNB")));
    }

    // ---- FallbackRule --------------------------------------------------------

    @Test
    void fallbackRule_appliesWhenAFallbackProviderServesTheBank() {
        FallbackRule rule = new FallbackRule(90, config);

        assertTrue(rule.matches(tx("100.00", "FNB")));
        assertTrue(rule.matches(tx("100.00", "CAPITEC")));
        assertFalse(rule.matches(tx("100.00", "UNKNOWN_BANK")));
    }

    @Test
    void fallbackRule_isFallbackKind_nominatesInConfiguredOrder_andExplains() {
        FallbackRule rule = new FallbackRule(90, config);

        assertEquals(RuleKind.FALLBACK, rule.kind());
        assertEquals("FallbackRule", rule.name());
        assertEquals(List.of("PROVIDER_B", "PROVIDER_A"), rule.nominatedProviders(tx("100.00", "FNB")));
        assertEquals("bank FNB is served by fallback provider(s) PROVIDER_B, PROVIDER_A",
                rule.explain(tx("100.00", "FNB")));
        assertEquals("bank CAPITEC is served by fallback provider(s) PROVIDER_B",
                rule.explain(tx("100.00", "CAPITEC")));
    }

    @Test
    void fallbackRule_doesNotApplyWithoutFallbackProviders() {
        RoutingConfig noFallbacks = RoutingConfig.defaults();
        noFallbacks.setFallbackProviders(List.of());
        FallbackRule rule = new FallbackRule(90, noFallbacks);

        assertFalse(rule.matches(tx("100.00", "FNB")));
        assertEquals("no fallback providers are configured", rule.explain(tx("100.00", "FNB")));
    }

    @Test
    void fallbackRule_explainsWhenNoFallbackProviderServesTheBank() {
        FallbackRule rule = new FallbackRule(90, config);

        assertEquals("none of the fallback providers [PROVIDER_B, PROVIDER_A] serves bank UNKNOWN_BANK",
                rule.explain(tx("100.00", "UNKNOWN_BANK")));
    }

    @Test
    void rules_rejectANullConfig() {
        assertThrows(IllegalArgumentException.class, () -> new BankSupportRule(10, null));
        assertThrows(IllegalArgumentException.class, () -> new FallbackRule(90, null));
    }

    // ---- StandardRules -------------------------------------------------------

    @Test
    void standardRules_haveADocumentedPriorityOrder() {
        List<RoutingRule> rules = StandardRules.create(config);

        assertEquals(4, rules.size());
        assertEquals(List.of(10, 20, 30, 90), rules.stream().map(RoutingRule::priority).toList());
        assertEquals(List.of(RuleKind.GATE, RuleKind.ROUTE, RuleKind.ROUTE, RuleKind.FALLBACK),
                rules.stream().map(RoutingRule::kind).toList());
        assertEquals(List.of("BankSupportRule", "AmountRoutingRule(PROVIDER_A)",
                        "AmountRoutingRule(PROVIDER_B)", "FallbackRule"),
                rules.stream().map(RoutingRule::name).toList());
    }

    @Test
    void standardRules_takeTheSmallAmountLimitFromConfig() {
        RoutingConfig custom = RoutingConfig.defaults();
        custom.setThreshold(RoutingConfig.SMALL_AMOUNT_MAX, rand("500.00"));
        Transaction transaction = tx("800.00", "FNB");

        RoutingRule smallDefault = StandardRules.create(config).get(1);
        RoutingRule smallCustom = StandardRules.create(custom).get(1);

        assertTrue(smallDefault.matches(transaction));
        assertFalse(smallCustom.matches(transaction));
    }

    @Test
    void standardRules_failLoudlyWhenTheSmallAmountLimitIsMissing() {
        assertThrows(IllegalStateException.class, () -> StandardRules.create(new RoutingConfig()));
        assertThrows(IllegalArgumentException.class, () -> StandardRules.create(null));
    }

    // ---- the two-method contract still works --------------------------------

    @Test
    void aRuleWrittenAgainstTheOriginalContract_getsSensibleDefaults() {
        RoutingRule minimal = new AbstractRoutingRule(7) {
            @Override
            public boolean matches(Transaction transaction) {
                return true;
            }
        };

        assertEquals(7, minimal.priority());
        assertEquals(RuleKind.ROUTE, minimal.kind());
        assertEquals(List.of(), minimal.nominatedProviders(tx("1.00", "FNB")));
        assertEquals("no detail provided", minimal.explain(tx("1.00", "FNB")));
    }
}
