package com.paynestsystem.routing;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import com.paynestsystem.config.RoutingConfig;
import com.paynestsystem.domain.Transaction;
import com.paynestsystem.providers.BasePaymentProvider;
import com.paynestsystem.providers.PaymentProvider;
import com.paynestsystem.providers.ProviderA;
import com.paynestsystem.providers.ProviderB;
import com.paynestsystem.rules.AbstractRoutingRule;
import com.paynestsystem.rules.AmountRoutingRule;
import com.paynestsystem.rules.RoutingRule;
import com.paynestsystem.rules.RuleKind;
import com.paynestsystem.rules.StandardRules;

import org.junit.jupiter.api.Test;

import static com.paynestsystem.routing.RoutingTestKit.rand;
import static com.paynestsystem.routing.RoutingTestKit.tx;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DefaultRoutingEngineTest {

    private final RoutingConfig config = RoutingConfig.defaults();
    private final ProviderA providerA = new ProviderA(config);
    private final ProviderB providerB = new ProviderB(config);
    private final DefaultRoutingEngine engine =
            new DefaultRoutingEngine(StandardRules.create(config), List.of(providerA, providerB), config);

    /** A configurable rule so priority and tie-break cases can be built exactly. */
    private static class StubRule extends AbstractRoutingRule {
        private final String name;
        private final RuleKind kind;
        private final boolean matches;
        private final List<String> nominees;

        StubRule(String name, int priority, RuleKind kind, boolean matches, String... nominees) {
            super(priority);
            this.name = name;
            this.kind = kind;
            this.matches = matches;
            this.nominees = List.of(nominees);
        }

        @Override
        public boolean matches(Transaction transaction) {
            return matches;
        }

        @Override
        public String name() {
            return name;
        }

        @Override
        public RuleKind kind() {
            return kind;
        }

        @Override
        public List<String> nominatedProviders(Transaction transaction) {
            return nominees;
        }

        @Override
        public String explain(Transaction transaction) {
            return "stub";
        }
    }

    private static StubRule route(String name, int priority, String provider) {
        return new StubRule(name, priority, RuleKind.ROUTE, true, provider);
    }

    private DefaultRoutingEngine engineWith(RoutingConfig cfg, List<RoutingRule> rules) {
        return new DefaultRoutingEngine(rules, List.of(providerA, providerB), cfg);
    }

    // ---- the three scenarios the brief demands ---------------------------------

    @Test
    void lowAmount_goesToTheCheapRail_withoutFallback() {
        RouteDecision decision = engine.route(tx("500.00", "FNB"));

        assertSame(providerA, decision.getSelectedProvider());
        assertFalse(decision.isFallbackUsed());
        assertEquals(List.of("BankSupportRule", "AmountRoutingRule(PROVIDER_A)", "AmountRoutingRule(PROVIDER_B)"),
                decision.getAppliedRules());
        assertTrue(decision.getReason().contains("selected PROVIDER_A via AmountRoutingRule(PROVIDER_A)"));
        assertTrue(decision.getReason().contains("amount R500.00 is within the band up to R1,000.00"));
    }

    @Test
    void unsupportedBank_hasNoProvider_noFallback_andNamesTheMissingSupport() {
        RouteDecision decision = engine.route(tx("500.00", "UNKNOWN_BANK"));

        assertNull(decision.getSelectedProvider());
        assertFalse(decision.hasProvider());
        assertFalse(decision.isFallbackUsed());
        assertEquals(List.of("BankSupportRule"), decision.getAppliedRules());
        assertTrue(decision.getReason().contains("no configured provider supports bank UNKNOWN_BANK"));
        assertTrue(decision.getReason().contains("fallback was not consulted"));
    }

    @Test
    void fallback_whenThePrimaryProviderIsDown() {
        providerA.setAvailable(false);

        RouteDecision decision = engine.route(tx("300.00", "FNB"));

        assertSame(providerB, decision.getSelectedProvider());
        assertTrue(decision.isFallbackUsed());
        assertEquals("FallbackRule", decision.getAppliedRules().get(decision.getAppliedRules().size() - 1));
        assertTrue(decision.getReason().contains("skipped PROVIDER_A: provider is unavailable"));
        assertTrue(decision.getReason().contains("no primary provider qualified, so fallback engaged"));
        assertTrue(decision.getReason().contains("selected PROVIDER_B via FallbackRule as the fallback provider"));
    }

    // ---- more routing outcomes --------------------------------------------------

    @Test
    void theSmallAmountThreshold_belongsToTheCheapRail() {
        assertSame(providerA, engine.route(tx("1000.00", "FNB")).getSelectedProvider());
        assertSame(providerB, engine.route(tx("1000.01", "FNB")).getSelectedProvider());
    }

    @Test
    void largeAmount_goesToTheLargeRail() {
        RouteDecision decision = engine.route(tx("12000.00", "FNB"));

        assertSame(providerB, decision.getSelectedProvider());
        assertFalse(decision.isFallbackUsed());
    }

    @Test
    void aBankOnlyTheLargeRailServes_isRoutedThereWithoutFallbackWhenTheAmountIsLarge() {
        RouteDecision decision = engine.route(tx("25000.00", "NEDBANK"));

        assertSame(providerB, decision.getSelectedProvider());
        assertFalse(decision.isFallbackUsed());
    }

    @Test
    void fallback_whenThePrimaryRailDoesNotServeTheBank() {
        RouteDecision decision = engine.route(tx("200.00", "CAPITEC"));

        assertSame(providerB, decision.getSelectedProvider());
        assertTrue(decision.isFallbackUsed());
        assertTrue(decision.getReason().contains("skipped PROVIDER_A: it does not serve bank CAPITEC"));
    }

    @Test
    void fallback_whenTheLargeRailIsDown_usesTheOtherProvider() {
        providerB.setAvailable(false);

        RouteDecision decision = engine.route(tx("5000.00", "FNB"));

        assertSame(providerA, decision.getSelectedProvider());
        assertTrue(decision.isFallbackUsed());
        assertTrue(decision.getReason().contains("skipped PROVIDER_B: provider is unavailable"));
    }

    @Test
    void whenEveryProviderIsDown_thereIsNoProvider_butFallbackWasEngaged() {
        providerA.setAvailable(false);
        providerB.setAvailable(false);

        RouteDecision decision = engine.route(tx("300.00", "FNB"));

        assertNull(decision.getSelectedProvider());
        assertTrue(decision.isFallbackUsed());
        assertTrue(decision.getReason().contains("no fallback provider qualified, so no provider was selected"));
    }

    @Test
    void whenNoFallbackRuleExists_aFailedPrimaryMeansNoProviderAndNoFallbackFlag() {
        providerA.setAvailable(false);
        List<RoutingRule> withoutFallback = new ArrayList<>(StandardRules.create(config));
        withoutFallback.removeIf(rule -> rule.kind() == RuleKind.FALLBACK);

        RouteDecision decision = engineWith(config, withoutFallback).route(tx("300.00", "FNB"));

        assertNull(decision.getSelectedProvider());
        assertFalse(decision.isFallbackUsed());
        assertTrue(decision.getReason().contains("no fallback rule is configured"));
    }

    @Test
    void fallbackIsNotConsulted_whenAPrimaryProviderQualifies() {
        RouteDecision decision = engine.route(tx("500.00", "FNB"));

        assertFalse(decision.getAppliedRules().contains("FallbackRule"));
        assertFalse(decision.isFallbackUsed());
    }

    @Test
    void unsupportedBank_staysUnsupported_evenWhenEveryFallbackProviderIsUp() {
        RoutingConfig everyoneIsAFallback = RoutingConfig.defaults();
        everyoneIsAFallback.setFallbackProviders(List.of("PROVIDER_A", "PROVIDER_B"));
        DefaultRoutingEngine custom = engineWith(everyoneIsAFallback, StandardRules.create(everyoneIsAFallback));

        RouteDecision decision = custom.route(tx("100.00", "UNKNOWN_BANK"));

        assertNull(decision.getSelectedProvider());
        assertFalse(decision.isFallbackUsed());
    }

    @Test
    void aGateThatRejects_stopsEverythingAfterIt() {
        List<RoutingRule> rules = List.of(
                new StubRule("StubGate", 1, RuleKind.GATE, false),
                route("NeverRuns", 2, "PROVIDER_A"));

        RouteDecision decision = engineWith(config, rules).route(tx("100.00", "FNB"));

        assertNull(decision.getSelectedProvider());
        assertFalse(decision.isFallbackUsed());
        assertEquals(List.of("StubGate"), decision.getAppliedRules());
    }

    // ---- priority, conflicts and tie-breaks ---------------------------------------

    @Test
    void whenRulesConflict_theLowerPriorityNumberWins_andTheReasonSaysSo() {
        List<RoutingRule> rules = List.of(route("LateRule", 7, "PROVIDER_A"), route("EarlyRule", 5, "PROVIDER_B"));

        RouteDecision decision = engineWith(config, rules).route(tx("100.00", "FNB"));

        assertSame(providerB, decision.getSelectedProvider());
        assertEquals(List.of("EarlyRule", "LateRule"), decision.getAppliedRules());
        assertTrue(decision.getReason().contains("rule priority 5 is lower than 7 and lower numbers win"));
    }

    @Test
    void onEqualPriority_theConfiguredProviderPreferenceDecides() {
        List<RoutingRule> rules = List.of(route("RuleForB", 20, "PROVIDER_B"), route("RuleForA", 20, "PROVIDER_A"));

        RouteDecision decision = engineWith(config, rules).route(tx("100.00", "FNB"));

        assertSame(providerA, decision.getSelectedProvider());
        assertTrue(decision.getReason().contains(
                "equal rule priority 20, so the configured provider preference puts PROVIDER_A ahead of PROVIDER_B"));
    }

    @Test
    void changingTheConfiguredPreference_changesTheTieBreak() {
        RoutingConfig bFirst = RoutingConfig.defaults();
        bFirst.setProviderPriority(List.of("PROVIDER_B", "PROVIDER_A"));
        List<RoutingRule> rules = List.of(route("RuleForA", 20, "PROVIDER_A"), route("RuleForB", 20, "PROVIDER_B"));

        RouteDecision decision = engineWith(bFirst, rules).route(tx("100.00", "FNB"));

        assertSame(providerB, decision.getSelectedProvider());
        assertTrue(decision.getReason().contains("puts PROVIDER_B ahead of PROVIDER_A"));
    }

    @Test
    void whenNeitherProviderIsRanked_thereIsStillADeterministicDeclaredTieBreak() {
        RoutingConfig unranked = RoutingConfig.defaults();
        unranked.setProviderPriority(List.of());
        List<RoutingRule> rules = List.of(route("RuleForB", 20, "PROVIDER_B"), route("RuleForA", 20, "PROVIDER_A"));

        RouteDecision decision = engineWith(unranked, rules).route(tx("100.00", "FNB"));

        assertSame(providerA, decision.getSelectedProvider());
        assertTrue(decision.getReason().contains(
                "alphabetical order of provider names puts PROVIDER_A first"));
    }

    @Test
    void theDecisionDoesNotDependOnTheOrderTheRulesWereSuppliedIn() {
        List<RoutingRule> forwards = StandardRules.create(config);
        List<RoutingRule> backwards = new ArrayList<>(forwards);
        Collections.reverse(backwards);
        Transaction transaction = tx("300.00", "FNB");
        providerA.setAvailable(false);

        RouteDecision first = engineWith(config, forwards).route(transaction);
        RouteDecision second = engineWith(config, backwards).route(transaction);

        assertSame(first.getSelectedProvider(), second.getSelectedProvider());
        assertEquals(first.getReason(), second.getReason());
        assertEquals(first.getAppliedRules(), second.getAppliedRules());
    }

    @Test
    void routingTheSameTransactionTwice_givesTheSameDecision() {
        Transaction transaction = tx("500.00", "FNB");

        RouteDecision first = engine.route(transaction);
        RouteDecision second = engine.route(transaction);

        assertSame(first.getSelectedProvider(), second.getSelectedProvider());
        assertEquals(first.getReason(), second.getReason());
        assertEquals(first.getAppliedRules(), second.getAppliedRules());
    }

    // ---- policy lives in config: change a threshold and routing changes -------------

    @Test
    void changingTheSmallAmountThreshold_changesWhereAPaymentGoes() {
        Transaction transaction = tx("800.00", "FNB");
        assertSame(providerA, engine.route(transaction).getSelectedProvider());

        RoutingConfig tighter = RoutingConfig.defaults();
        tighter.setThreshold(RoutingConfig.SMALL_AMOUNT_MAX, rand("500.00"));
        DefaultRoutingEngine tighterEngine = engineWith(tighter, StandardRules.create(tighter));

        assertSame(providerB, tighterEngine.route(transaction).getSelectedProvider());
    }

    // ---- a new provider plugs in without touching the engine ------------------------

    /** Test-only Provider C: one new class. */
    private static class ProviderC extends BasePaymentProvider {
        ProviderC(RoutingConfig config) {
            super("PROVIDER_C", config);
        }
    }

    @Test
    void aNewProviderPlugsInWithConfigPlusOneRule_andTheEngineIsUnchanged() {
        RoutingConfig withC = RoutingConfig.defaults();
        withC.setSupportedBanks("PROVIDER_C", List.of("FNB", "ABSA"));
        ProviderC providerC = new ProviderC(withC);

        List<RoutingRule> rules = new ArrayList<>(StandardRules.create(withC));
        rules.add(AmountRoutingRule.above(25, "PROVIDER_C", rand("10000.00"))); // the one new line of policy
        DefaultRoutingEngine engineWithC =
                new DefaultRoutingEngine(rules, List.of(providerA, providerB, providerC), withC);

        // Existing behaviour is untouched ...
        assertSame(providerA, engineWithC.route(tx("500.00", "FNB")).getSelectedProvider());
        assertSame(providerB, engineWithC.route(tx("5000.00", "FNB")).getSelectedProvider());
        // ... and the new provider wins where its rule outranks the old one, with the reason recorded.
        RouteDecision decision = engineWithC.route(tx("15000.00", "FNB"));
        assertSame(providerC, decision.getSelectedProvider());
        assertTrue(decision.getReason().contains("rule priority 25 is lower than 30 and lower numbers win"));
    }

    // ---- other provider problems ------------------------------------------------------

    @Test
    void aRuleNominatingAnUnregisteredProvider_isSkippedWithAReason() {
        List<RoutingRule> rules = new ArrayList<>(StandardRules.create(config));
        rules.add(route("GhostRule", 5, "PROVIDER_Z"));

        RouteDecision decision = engineWith(config, rules).route(tx("500.00", "FNB"));

        assertSame(providerA, decision.getSelectedProvider());
        assertTrue(decision.getReason().contains("skipped PROVIDER_Z: not a registered provider"));
    }

    @Test
    void aMatchingRuleThatNominatesNobody_isNotedAndIgnored() {
        List<RoutingRule> rules = List.of(new StubRule("EmptyRule", 5, RuleKind.ROUTE, true));

        RouteDecision decision = engineWith(config, rules).route(tx("500.00", "FNB"));

        assertNull(decision.getSelectedProvider());
        assertTrue(decision.getReason().contains("EmptyRule nominated no provider"));
    }

    // ---- guards -------------------------------------------------------------------------

    @Test
    void route_rejectsANullTransaction() {
        assertThrows(IllegalArgumentException.class, () -> engine.route(null));
    }

    @Test
    void constructor_rejectsNullsAndAmbiguousProviders() {
        List<RoutingRule> rules = StandardRules.create(config);
        List<PaymentProvider> providers = List.of(providerA, providerB);

        assertThrows(IllegalArgumentException.class, () -> new DefaultRoutingEngine(null, providers, config));
        assertThrows(IllegalArgumentException.class, () -> new DefaultRoutingEngine(rules, null, config));
        assertThrows(IllegalArgumentException.class, () -> new DefaultRoutingEngine(rules, providers, null));
        assertThrows(IllegalArgumentException.class,
                () -> new DefaultRoutingEngine(java.util.Arrays.asList((RoutingRule) null), providers, config));
        assertThrows(IllegalArgumentException.class,
                () -> new DefaultRoutingEngine(rules, java.util.Arrays.asList((PaymentProvider) null), config));
        assertThrows(IllegalArgumentException.class,
                () -> new DefaultRoutingEngine(rules, List.of(providerA, new ProviderA(config)), config));
    }

    @Test
    void twoArgumentConstructor_stillWorks_usingTheDefaultPreferenceOrder() {
        DefaultRoutingEngine twoArg = new DefaultRoutingEngine(StandardRules.create(config), List.of(providerA, providerB));

        assertSame(providerA, twoArg.route(tx("500.00", "FNB")).getSelectedProvider());
    }

    @Test
    void engineKeepsItsOwnCopyOfTheRuleList() {
        List<RoutingRule> rules = new ArrayList<>(StandardRules.create(config));
        DefaultRoutingEngine copyEngine = engineWith(config, rules);

        rules.clear();

        assertSame(providerA, copyEngine.route(tx("500.00", "FNB")).getSelectedProvider());
    }
}
