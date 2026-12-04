package com.paynestsystem.providers;

import com.paynestsystem.config.RoutingConfig;
import com.paynestsystem.domain.Transaction;

import org.junit.jupiter.api.Test;

import static com.paynestsystem.routing.RoutingTestKit.tx;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProviderTest {

    private final RoutingConfig config = RoutingConfig.defaults();

    /** A provider written against the original two-method contract. */
    private static class MinimalProvider implements PaymentProvider {
        @Override
        public boolean process(Transaction transaction) {
            return true;
        }

        @Override
        public boolean isAvailable() {
            return true;
        }
    }

    @Test
    void providersHaveStableIds() {
        assertEquals("PROVIDER_A", new ProviderA(config).getName());
        assertEquals("PROVIDER_B", new ProviderB(config).getName());
    }

    @Test
    void providerA_approvesABankItServes() {
        ProviderA provider = new ProviderA(config);

        assertEquals(ProviderOutcome.APPROVED, provider.attempt(tx("500.00", "FNB")));
        assertTrue(provider.process(tx("500.00", "FNB")));
    }

    @Test
    void providerA_declinesABankItDoesNotServe_withATypedReason() {
        ProviderA provider = new ProviderA(config);

        assertEquals(ProviderOutcome.BANK_NOT_SUPPORTED, provider.attempt(tx("500.00", "CAPITEC")));
        assertFalse(provider.process(tx("500.00", "CAPITEC")));
    }

    @Test
    void providerB_servesCapitecAndNedbank() {
        ProviderB provider = new ProviderB(config);

        assertTrue(provider.process(tx("500.00", "CAPITEC")));
        assertTrue(provider.process(tx("25000.00", "NEDBANK")));
    }

    @Test
    void availabilityToggle_simulatesDowntime_andRecovery() {
        ProviderA provider = new ProviderA(config);
        assertTrue(provider.isAvailable());

        provider.setAvailable(false);
        assertFalse(provider.isAvailable());
        assertEquals(ProviderOutcome.UNAVAILABLE, provider.attempt(tx("500.00", "FNB")));
        assertFalse(provider.process(tx("500.00", "FNB")));

        provider.setAvailable(true);
        assertTrue(provider.process(tx("500.00", "FNB")));
    }

    @Test
    void unavailableIsReportedBeforeBankSupport() {
        ProviderA provider = new ProviderA(config);
        provider.setAvailable(false);

        assertEquals(ProviderOutcome.UNAVAILABLE, provider.attempt(tx("500.00", "CAPITEC")));
    }

    @Test
    void supportsBank_ignoresCase() {
        assertTrue(new ProviderA(config).supportsBank("fnb"));
        assertFalse(new ProviderA(config).supportsBank("nedbank"));
    }

    @Test
    void providersFollowTheConfigTheyAreGiven() {
        RoutingConfig custom = new RoutingConfig();
        custom.setSupportedBanks(RoutingConfig.PROVIDER_A, java.util.List.of("NEDBANK"));

        assertTrue(new ProviderA(custom).supportsBank("NEDBANK"));
        assertFalse(new ProviderA(custom).supportsBank("FNB"));
    }

    @Test
    void noArgConstructors_useTheDefaultPolicy() {
        assertTrue(new ProviderA().supportsBank("FNB"));
        assertTrue(new ProviderB().supportsBank("CAPITEC"));
    }

    @Test
    void constructors_rejectANullConfig() {
        assertThrows(IllegalArgumentException.class, () -> new ProviderA(null));
        assertThrows(IllegalArgumentException.class, () -> new ProviderB(null));
    }

    @Test
    void attempt_rejectsANullTransaction() {
        assertThrows(IllegalArgumentException.class, () -> new ProviderA(config).attempt(null));
    }

    @Test
    void toString_flagsAnUnavailableProvider() {
        ProviderA provider = new ProviderA(config);
        assertEquals("PROVIDER_A", provider.toString());

        provider.setAvailable(false);
        assertEquals("PROVIDER_A (unavailable)", provider.toString());
    }

    @Test
    void originalTwoMethodContract_stillWorksThroughDefaults() {
        PaymentProvider provider = new MinimalProvider();

        assertEquals("MinimalProvider", provider.getName());
        assertTrue(provider.supportsBank("ANY_BANK"));
    }
}
