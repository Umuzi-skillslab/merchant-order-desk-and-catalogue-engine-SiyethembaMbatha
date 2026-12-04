package com.paynestsystem.config;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RoutingConfigTest {

    // ---- the policy numbers are locked: change one and this goes red ----

    @Test
    void defaults_lockThePayNestPolicyNumbers() {
        RoutingConfig config = RoutingConfig.defaults();

        assertEquals(new BigDecimal("1000.00"), config.threshold(RoutingConfig.SMALL_AMOUNT_MAX));
        assertEquals(new BigDecimal("5000.00"), config.threshold(RoutingConfig.RISK_MEDIUM_FROM));
        assertEquals(new BigDecimal("20000.00"), config.threshold(RoutingConfig.RISK_HIGH_FROM));
        assertEquals(3, config.getVelocityAttemptLimit());
        assertEquals(Duration.ofMinutes(10), config.getVelocityWindow());
        assertEquals(List.of("PROVIDER_A", "PROVIDER_B"), config.getProviderPriority());
        assertEquals(List.of("PROVIDER_B", "PROVIDER_A"), config.getFallbackProviders());
    }

    @Test
    void defaults_lockWhichBanksEachProviderServes() {
        RoutingConfig config = RoutingConfig.defaults();

        assertTrue(config.supports(RoutingConfig.PROVIDER_A, "FNB"));
        assertTrue(config.supports(RoutingConfig.PROVIDER_A, "ABSA"));
        assertTrue(config.supports(RoutingConfig.PROVIDER_A, "STANDARD"));
        assertFalse(config.supports(RoutingConfig.PROVIDER_A, "NEDBANK"));
        assertFalse(config.supports(RoutingConfig.PROVIDER_A, "CAPITEC"));

        assertTrue(config.supports(RoutingConfig.PROVIDER_B, "FNB"));
        assertTrue(config.supports(RoutingConfig.PROVIDER_B, "NEDBANK"));
        assertTrue(config.supports(RoutingConfig.PROVIDER_B, "CAPITEC"));
    }

    // ---- bank matching ------------------------------------------------

    @Test
    void bankSupport_ignoresCaseAndSurroundingSpaces() {
        RoutingConfig config = RoutingConfig.defaults();

        assertTrue(config.supports(RoutingConfig.PROVIDER_A, "fnb"));
        assertTrue(config.supports(RoutingConfig.PROVIDER_A, "  Fnb "));
        assertTrue(config.isBankSupported("capitec"));
    }

    @Test
    void unknownProviderSupportsNothing_andUnknownBankIsUnsupported() {
        RoutingConfig config = RoutingConfig.defaults();

        assertFalse(config.supports("PROVIDER_Z", "FNB"));
        assertFalse(config.isBankSupported("UNKNOWN_BANK"));
        assertEquals(List.of(), config.providersSupporting("UNKNOWN_BANK"));
    }

    @Test
    void providersSupporting_isInPreferenceOrder() {
        RoutingConfig config = RoutingConfig.defaults();

        assertEquals(List.of("PROVIDER_A", "PROVIDER_B"), config.providersSupporting("FNB"));
        assertEquals(List.of("PROVIDER_B"), config.providersSupporting("NEDBANK"));

        config.setProviderPriority(List.of("PROVIDER_B", "PROVIDER_A"));
        assertEquals(List.of("PROVIDER_B", "PROVIDER_A"), config.providersSupporting("FNB"));
    }

    @Test
    void providerRank_followsPreferenceOrderAndUnlistedRankLast() {
        RoutingConfig config = RoutingConfig.defaults();

        assertEquals(0, config.providerRank("PROVIDER_A"));
        assertEquals(1, config.providerRank("PROVIDER_B"));
        assertEquals(Integer.MAX_VALUE, config.providerRank("PROVIDER_Z"));
    }

    // ---- thresholds -----------------------------------------------------

    @Test
    void threshold_failsLoudlyWhenMissing() {
        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> new RoutingConfig().threshold(RoutingConfig.SMALL_AMOUNT_MAX));

        assertTrue(error.getMessage().contains(RoutingConfig.SMALL_AMOUNT_MAX));
    }

    @Test
    void setThreshold_changesWhatIsRead() {
        RoutingConfig config = RoutingConfig.defaults();

        config.setThreshold(RoutingConfig.SMALL_AMOUNT_MAX, new BigDecimal("500.00"));

        assertEquals(new BigDecimal("500.00"), config.threshold(RoutingConfig.SMALL_AMOUNT_MAX));
    }

    @Test
    void thresholds_rejectBlankNamesNullAndNegativeValues() {
        RoutingConfig config = new RoutingConfig();

        assertThrows(IllegalArgumentException.class, () -> config.setThreshold(" ", BigDecimal.ONE));
        assertThrows(IllegalArgumentException.class, () -> config.setThreshold("x", null));
        assertThrows(IllegalArgumentException.class, () -> config.setThreshold("x", new BigDecimal("-1")));
    }

    @Test
    void setThresholds_copiesTheMapAndAcceptsNullAsEmpty() {
        RoutingConfig config = new RoutingConfig();
        Map<String, BigDecimal> source = new HashMap<>();
        source.put("a", new BigDecimal("1.00"));

        config.setThresholds(source);
        source.put("b", new BigDecimal("2.00"));

        assertEquals(Map.of("a", new BigDecimal("1.00")), config.getThresholds());

        config.setThresholds(null);
        assertTrue(config.getThresholds().isEmpty());
    }

    // ---- empty config, validation, immutability -----------------------

    @Test
    void newConfig_isEmptyAndSupportsNothing() {
        RoutingConfig config = new RoutingConfig();

        assertTrue(config.getProviderPriority().isEmpty());
        assertTrue(config.getFallbackProviders().isEmpty());
        assertTrue(config.getSupportedBanks().isEmpty());
        assertFalse(config.isBankSupported("FNB"));
        assertEquals(0, config.getVelocityAttemptLimit());
    }

    @Test
    void lists_rejectBlankAndDuplicateProviderIds() {
        RoutingConfig config = new RoutingConfig();

        assertThrows(IllegalArgumentException.class, () -> config.setProviderPriority(List.of("A", " ")));
        assertThrows(IllegalArgumentException.class, () -> config.setProviderPriority(List.of("A", "A")));
        assertThrows(IllegalArgumentException.class, () -> config.setFallbackProviders(List.of("A", "A")));
    }

    @Test
    void setSupportedBanks_rejectsBlankProviderOrBank() {
        RoutingConfig config = new RoutingConfig();

        assertThrows(IllegalArgumentException.class, () -> config.setSupportedBanks(" ", List.of("FNB")));
        assertThrows(IllegalArgumentException.class, () -> config.setSupportedBanks("A", List.of("FNB", "")));
    }

    @Test
    void velocitySettings_rejectNegativeValues() {
        RoutingConfig config = new RoutingConfig();

        assertThrows(IllegalArgumentException.class, () -> config.setVelocityAttemptLimit(-1));
        assertThrows(IllegalArgumentException.class, () -> config.setVelocityWindow(Duration.ofSeconds(-1)));
        assertThrows(IllegalArgumentException.class, () -> config.setVelocityWindow(null));
    }

    @Test
    void getters_returnViewsThatCannotCorruptTheConfig() {
        RoutingConfig config = RoutingConfig.defaults();

        assertThrows(UnsupportedOperationException.class, () -> config.getProviderPriority().add("X"));
        assertThrows(UnsupportedOperationException.class, () -> config.getFallbackProviders().add("X"));
        assertThrows(UnsupportedOperationException.class, () -> config.getThresholds().put("x", BigDecimal.ONE));
        assertThrows(UnsupportedOperationException.class, () -> config.getSupportedBanks().clear());
        assertThrows(UnsupportedOperationException.class,
                () -> config.getSupportedBanks().get(RoutingConfig.PROVIDER_A).add("X"));
    }

    @Test
    void normalizeBank_trimsAndUpperCases() {
        assertEquals("FNB", RoutingConfig.normalizeBank("  fnb "));
        assertEquals(null, RoutingConfig.normalizeBank(null));
    }
}
