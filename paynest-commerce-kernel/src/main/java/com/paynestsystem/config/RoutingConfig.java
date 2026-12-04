package com.paynestsystem.config;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * Every number and list that drives routing and risk lives here, so policy can
 * change without touching a rule, the engine or the risk evaluator.
 *
 * <p>What it holds:
 * <ul>
 *   <li><b>providerPriority</b>: provider preference order. It is the declared
 *       tie-break when two rules of equal priority nominate different providers.</li>
 *   <li><b>thresholds</b>: named rand amounts ({@link #SMALL_AMOUNT_MAX},
 *       {@link #RISK_MEDIUM_FROM}, {@link #RISK_HIGH_FROM}). {@link BigDecimal}, never double.</li>
 *   <li><b>supportedBanks</b>: which banks each provider can serve.</li>
 *   <li><b>fallbackProviders</b>: the ordered providers the fallback rule may use.</li>
 *   <li><b>velocity</b>: how many attempts from one bank inside a time window raise
 *       the risk level. A limit of {@code 0} switches the velocity check off.</li>
 * </ul>
 *
 * <p>{@code new RoutingConfig()} is deliberately empty (no provider supports any bank).
 * {@link #defaults()} is the PayNest policy used by the demo and the tests.
 */
public class RoutingConfig {

    /** Id of the first upstream processor (cheap for small payments). */
    public static final String PROVIDER_A = "PROVIDER_A";
    /** Id of the second upstream processor (broader bank coverage, handles large payments). */
    public static final String PROVIDER_B = "PROVIDER_B";

    /** Largest amount (inclusive) that counts as a small payment. */
    public static final String SMALL_AMOUNT_MAX = "smallAmountMax";
    /** Smallest amount (inclusive) that is at least MEDIUM risk. */
    public static final String RISK_MEDIUM_FROM = "riskMediumFrom";
    /** Smallest amount (inclusive) that is HIGH risk. */
    public static final String RISK_HIGH_FROM = "riskHighFrom";

    private List<String> providerPriority = new ArrayList<>();
    private Map<String, BigDecimal> thresholds = new LinkedHashMap<>();
    private final Map<String, Set<String>> supportedBanks = new LinkedHashMap<>();
    private List<String> fallbackProviders = new ArrayList<>();
    private int velocityAttemptLimit;
    private Duration velocityWindow = Duration.ZERO;

    public RoutingConfig() {
    }

    /** The PayNest policy. Change a number here and routing and risk behaviour change with it. */
    public static RoutingConfig defaults() {
        RoutingConfig config = new RoutingConfig();

        // Provider A is preferred when two rules tie.
        config.setProviderPriority(List.of(PROVIDER_A, PROVIDER_B));

        // Fallback tries B first (wider coverage), then A.
        config.setFallbackProviders(List.of(PROVIDER_B, PROVIDER_A));

        // Payments up to and including R1,000.00 are "small": A is the cheap rail for them.
        config.setThreshold(SMALL_AMOUNT_MAX, new BigDecimal("1000.00"));
        // Risk tiers by amount: from R5,000.00 MEDIUM, from R20,000.00 HIGH.
        config.setThreshold(RISK_MEDIUM_FROM, new BigDecimal("5000.00"));
        config.setThreshold(RISK_HIGH_FROM, new BigDecimal("20000.00"));

        config.setSupportedBanks(PROVIDER_A, List.of("FNB", "ABSA", "STANDARD"));
        config.setSupportedBanks(PROVIDER_B, List.of("FNB", "ABSA", "STANDARD", "NEDBANK", "CAPITEC"));

        // Velocity: the 3rd attempt from one bank inside 10 minutes raises risk one level.
        config.setVelocityAttemptLimit(3);
        config.setVelocityWindow(Duration.ofMinutes(10));
        return config;
    }

    // ---- provider preference -------------------------------------------

    public List<String> getProviderPriority() {
        return Collections.unmodifiableList(providerPriority);
    }

    public void setProviderPriority(List<String> providerPriority) {
        this.providerPriority = copyOfIds(providerPriority, "providerPriority");
    }

    /** Position in the preference order (0 is most preferred); unlisted providers rank last. */
    public int providerRank(String providerId) {
        int index = providerPriority.indexOf(providerId);
        return index < 0 ? Integer.MAX_VALUE : index;
    }

    // ---- thresholds (money) --------------------------------------------

    public Map<String, BigDecimal> getThresholds() {
        return Collections.unmodifiableMap(thresholds);
    }

    public void setThresholds(Map<String, BigDecimal> thresholds) {
        Map<String, BigDecimal> copy = new LinkedHashMap<>();
        if (thresholds != null) {
            thresholds.forEach(copy::put);
        }
        copy.forEach(RoutingConfig::requireValidThreshold);
        this.thresholds = copy;
    }

    public void setThreshold(String name, BigDecimal value) {
        requireValidThreshold(name, value);
        thresholds.put(name, value);
    }

    /** A threshold that must exist: a missing one fails loudly instead of defaulting silently. */
    public BigDecimal threshold(String name) {
        BigDecimal value = thresholds.get(name);
        if (value == null) {
            throw new IllegalStateException("Routing config has no threshold named '" + name + "'");
        }
        return value;
    }

    private static void requireValidThreshold(String name, BigDecimal value) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Threshold name must not be blank");
        }
        if (value == null || value.signum() < 0) {
            throw new IllegalArgumentException(
                    "Threshold '" + name + "' must be a non-negative amount, was: " + value);
        }
    }

    // ---- bank support --------------------------------------------------

    public Map<String, Set<String>> getSupportedBanks() {
        Map<String, Set<String>> copy = new LinkedHashMap<>();
        supportedBanks.forEach((provider, banks) -> copy.put(provider, Collections.unmodifiableSet(banks)));
        return Collections.unmodifiableMap(copy);
    }

    public void setSupportedBanks(String providerId, Collection<String> banks) {
        if (providerId == null || providerId.isBlank()) {
            throw new IllegalArgumentException("Provider id must not be blank");
        }
        Set<String> normalised = new TreeSet<>();
        if (banks != null) {
            for (String bank : banks) {
                if (bank == null || bank.isBlank()) {
                    throw new IllegalArgumentException("Supported bank must not be blank (provider " + providerId + ")");
                }
                normalised.add(normalizeBank(bank));
            }
        }
        supportedBanks.put(providerId, normalised);
    }

    /** True if this provider can serve the bank. Unknown providers support nothing. */
    public boolean supports(String providerId, String bank) {
        Set<String> banks = supportedBanks.get(providerId);
        return banks != null && banks.contains(normalizeBank(bank));
    }

    /** True if at least one configured provider can serve the bank. */
    public boolean isBankSupported(String bank) {
        return !providersSupporting(bank).isEmpty();
    }

    /** Providers that can serve the bank, in preference order (then by id). */
    public List<String> providersSupporting(String bank) {
        List<String> result = new ArrayList<>();
        for (String providerId : supportedBanks.keySet()) {
            if (supports(providerId, bank)) {
                result.add(providerId);
            }
        }
        result.sort((a, b) -> {
            int byRank = Integer.compare(providerRank(a), providerRank(b));
            return byRank != 0 ? byRank : a.compareTo(b);
        });
        return result;
    }

    /** One place decides how a bank id is compared: trimmed, upper case. */
    public static String normalizeBank(String bank) {
        return bank == null ? null : bank.trim().toUpperCase(Locale.ROOT);
    }

    // ---- fallback ------------------------------------------------------

    public List<String> getFallbackProviders() {
        return Collections.unmodifiableList(fallbackProviders);
    }

    public void setFallbackProviders(List<String> fallbackProviders) {
        this.fallbackProviders = copyOfIds(fallbackProviders, "fallbackProviders");
    }

    // ---- velocity ------------------------------------------------------

    public int getVelocityAttemptLimit() {
        return velocityAttemptLimit;
    }

    public void setVelocityAttemptLimit(int velocityAttemptLimit) {
        if (velocityAttemptLimit < 0) {
            throw new IllegalArgumentException("Velocity attempt limit must not be negative, was: " + velocityAttemptLimit);
        }
        this.velocityAttemptLimit = velocityAttemptLimit;
    }

    public Duration getVelocityWindow() {
        return velocityWindow;
    }

    public void setVelocityWindow(Duration velocityWindow) {
        if (velocityWindow == null || velocityWindow.isNegative()) {
            throw new IllegalArgumentException("Velocity window must not be null or negative, was: " + velocityWindow);
        }
        this.velocityWindow = velocityWindow;
    }

    // ---- helpers -------------------------------------------------------

    private static List<String> copyOfIds(List<String> ids, String what) {
        List<String> copy = new ArrayList<>();
        if (ids != null) {
            for (String id : ids) {
                if (id == null || id.isBlank()) {
                    throw new IllegalArgumentException(what + " must not contain a blank provider id");
                }
                if (copy.contains(id)) {
                    throw new IllegalArgumentException(what + " lists '" + id + "' more than once");
                }
                copy.add(id);
            }
        }
        return copy;
    }
}
