package com.paynestsystem.routing;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.paynestsystem.config.RoutingConfig;
import com.paynestsystem.domain.Transaction;
import com.paynestsystem.providers.PaymentProvider;
import com.paynestsystem.rules.RoutingRule;
import com.paynestsystem.rules.RuleKind;

/**
 * Policy-driven router. It knows how rules are ordered and combined, but nothing
 * about any particular rule or provider, so a new one plugs in without a change here.
 *
 * <h3>How a transaction is routed</h3>
 * <ol>
 *   <li>Rules are sorted: <b>lower {@code priority()} first</b>, equal priority by rule name.
 *       The same input always produces the same order.</li>
 *   <li>They run in that order and each one that runs is recorded in the decision.
 *       <ul>
 *         <li>A <b>GATE</b> that does not match stops routing at once: no provider,
 *             {@code fallbackUsed=false}, and the reason says what is missing.
 *             Fallback is never consulted.</li>
 *         <li>A <b>ROUTE</b> rule that matches nominates provider(s). The first nominee that is
 *             registered, available and serves the bank becomes a candidate.</li>
 *         <li><b>FALLBACK</b> rules are held back until every other rule has run.</li>
 *       </ul></li>
 *   <li><b>Conflict policy.</b> If several candidates exist, the winner is decided by, in order:
 *       the lower rule priority number, then the provider's position in the configured
 *       preference order, then provider name, then rule name. The reason names the winner and
 *       says which of these decided it.</li>
 *   <li><b>Fallback.</b> If the bank is supported but no candidate exists, {@code fallbackUsed}
 *       is {@code true}, the reason says why, and the FALLBACK rules choose a provider. If they
 *       find none either, there is no provider (and the reason says so).</li>
 * </ol>
 *
 * <p>No provider is ever picked just because it comes first in a list.
 */
public class DefaultRoutingEngine implements RoutingEngine {

    private final List<RoutingRule> rules;
    private final Map<String, PaymentProvider> providersByName;
    private final RoutingConfig config;

    /**
     * Uses {@link RoutingConfig#defaults()} for the provider preference order.
     */
    public DefaultRoutingEngine(List<RoutingRule> rules, List<PaymentProvider> providers) {
        this(rules, providers, RoutingConfig.defaults());
    }

    /**
     * @param config supplies the provider preference order used to break ties
     */
    public DefaultRoutingEngine(List<RoutingRule> rules, List<PaymentProvider> providers, RoutingConfig config) {
        if (rules == null) {
            throw new IllegalArgumentException("Routing engine requires a list of rules");
        }
        if (providers == null) {
            throw new IllegalArgumentException("Routing engine requires a list of providers");
        }
        if (config == null) {
            throw new IllegalArgumentException("Routing engine requires a routing config");
        }

        List<RoutingRule> sorted = new ArrayList<>();
        for (RoutingRule rule : rules) {
            if (rule == null) {
                throw new IllegalArgumentException("Routing engine rules must not contain null");
            }
            sorted.add(rule);
        }
        sorted.sort(Comparator.comparingInt(RoutingRule::priority).thenComparing(RoutingRule::name));
        this.rules = Collections.unmodifiableList(sorted);

        Map<String, PaymentProvider> byName = new LinkedHashMap<>();
        for (PaymentProvider provider : providers) {
            if (provider == null) {
                throw new IllegalArgumentException("Routing engine providers must not contain null");
            }
            if (byName.put(provider.getName(), provider) != null) {
                throw new IllegalArgumentException("Two providers share the name '" + provider.getName() + "'");
            }
        }
        this.providersByName = byName;
        this.config = config;
    }

    @Override
    public RouteDecision route(Transaction transaction) {
        if (transaction == null) {
            throw new IllegalArgumentException("Cannot route a null transaction");
        }

        List<String> ran = new ArrayList<>();
        List<String> trail = new ArrayList<>();
        List<Candidate> candidates = new ArrayList<>();
        List<RoutingRule> fallbackRules = new ArrayList<>();

        for (RoutingRule rule : rules) {
            RuleKind kind = rule.kind() == null ? RuleKind.ROUTE : rule.kind();
            if (kind == RuleKind.FALLBACK) {
                fallbackRules.add(rule);
                continue;
            }

            ran.add(rule.name());
            boolean matched = rule.matches(transaction);
            trail.add(describe(rule, transaction, matched));

            if (kind == RuleKind.GATE) {
                if (!matched) {
                    trail.add("no provider selected: " + rule.name()
                            + " rejected the transaction, so routing stopped and fallback was not consulted");
                    return new RouteDecision(null, join(trail), ran, false);
                }
                continue;
            }

            if (!matched) {
                continue;
            }
            List<String> nominees = rule.nominatedProviders(transaction);
            if (nominees == null || nominees.isEmpty()) {
                trail.add(rule.name() + " nominated no provider");
                continue;
            }
            PaymentProvider chosen = firstQualified(nominees, transaction, trail);
            if (chosen != null) {
                candidates.add(new Candidate(rule, chosen));
            }
        }

        if (!candidates.isEmpty()) {
            candidates.sort(candidateOrder());
            trail.add(selectionClause(candidates));
            return new RouteDecision(candidates.get(0).provider(), join(trail), ran, false);
        }

        if (fallbackRules.isEmpty()) {
            trail.add("no primary provider qualified and no fallback rule is configured, so no provider was selected");
            return new RouteDecision(null, join(trail), ran, false);
        }

        trail.add("no primary provider qualified, so fallback engaged");
        for (RoutingRule rule : fallbackRules) {
            ran.add(rule.name());
            boolean matched = rule.matches(transaction);
            trail.add(describe(rule, transaction, matched));
            if (!matched) {
                continue;
            }
            PaymentProvider chosen = firstQualified(rule.nominatedProviders(transaction), transaction, trail);
            if (chosen != null) {
                trail.add("selected " + chosen.getName() + " via " + rule.name() + " as the fallback provider");
                return new RouteDecision(chosen, join(trail), ran, true);
            }
        }
        trail.add("no fallback provider qualified, so no provider was selected");
        return new RouteDecision(null, join(trail), ran, true);
    }

    // ---- helpers -------------------------------------------------------

    /** First nominee that is registered, available and serves the bank; every skip is explained. */
    private PaymentProvider firstQualified(List<String> nominees, Transaction transaction, List<String> trail) {
        if (nominees == null) {
            return null;
        }
        String bank = RoutingConfig.normalizeBank(transaction.getBank());
        for (String id : nominees) {
            PaymentProvider provider = providersByName.get(id);
            if (provider == null) {
                trail.add("skipped " + id + ": not a registered provider");
            } else if (!provider.isAvailable()) {
                trail.add("skipped " + id + ": provider is unavailable");
            } else if (!provider.supportsBank(transaction.getBank())) {
                trail.add("skipped " + id + ": it does not serve bank " + bank);
            } else {
                return provider;
            }
        }
        return null;
    }

    private Comparator<Candidate> candidateOrder() {
        return Comparator
                .comparingInt((Candidate c) -> c.rule().priority())
                .thenComparingInt(c -> config.providerRank(c.provider().getName()))
                .thenComparing(c -> c.provider().getName())
                .thenComparing(c -> c.rule().name());
    }

    private String selectionClause(List<Candidate> sortedCandidates) {
        Candidate winner = sortedCandidates.get(0);
        String head = "selected " + winner.provider().getName() + " via " + winner.rule().name();
        if (sortedCandidates.size() == 1) {
            return head + " (the only qualified candidate)";
        }

        List<String> listing = new ArrayList<>();
        for (Candidate c : sortedCandidates) {
            listing.add(c.rule().name() + " -> " + c.provider().getName());
        }
        return head + " from " + sortedCandidates.size() + " qualified candidates " + listing
                + ": " + tieBreak(winner, sortedCandidates.get(1));
    }

    private String tieBreak(Candidate winner, Candidate runnerUp) {
        int wp = winner.rule().priority();
        int rp = runnerUp.rule().priority();
        if (wp != rp) {
            return "rule priority " + wp + " is lower than " + rp + " and lower numbers win";
        }
        String wn = winner.provider().getName();
        String rn = runnerUp.provider().getName();
        if (config.providerRank(wn) != config.providerRank(rn)) {
            return "equal rule priority " + wp + ", so the configured provider preference puts "
                    + wn + " ahead of " + rn;
        }
        if (!wn.equals(rn)) {
            return "equal rule priority " + wp + " and provider preference, so the alphabetical order of provider names puts "
                    + wn + " first";
        }
        return "equal rule priority " + wp + " and the same provider, so the alphabetical order of rule names puts "
                + winner.rule().name() + " first";
    }

    private static String describe(RoutingRule rule, Transaction transaction, boolean matched) {
        return rule.name() + (matched ? " matched" : " did not match") + " (" + rule.explain(transaction) + ")";
    }

    private static String join(List<String> trail) {
        return String.join("; ", trail);
    }

    private record Candidate(RoutingRule rule, PaymentProvider provider) {
    }
}
