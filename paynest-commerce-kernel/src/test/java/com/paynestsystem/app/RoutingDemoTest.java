package com.paynestsystem.app;

import org.junit.jupiter.api.Test;

import static com.paynestsystem.util.ConsoleCapture.capture;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The brief's demo check: low amount, unsupported bank and fallback, each with the outcome the brief expects. */
class RoutingDemoTest {

    private static String line(String output, String marker) {
        return output.lines().filter(l -> l.contains(marker)).findFirst().orElseThrow();
    }

    @Test
    void demo_showsTheThreeRequiredScenarios() {
        String output = capture(() -> RoutingDemo.main(new String[0]));

        // Low amount: cheap rail, no fallback, LOW risk.
        String low = line(output, "amount=R500.00 risk=");
        assertTrue(low.contains("bank=FNB"));
        assertTrue(low.contains("risk=LOW"));
        assertTrue(low.contains("provider=PROVIDER_A"));
        assertTrue(low.contains("fallback=false"));

        // Unsupported bank: no provider, fallback not used, reason names the missing support.
        String unsupported = line(output, "bank=UNKNOWN_BANK");
        assertTrue(unsupported.contains("provider=NONE"));
        assertTrue(unsupported.contains("fallback=false"));
        assertTrue(unsupported.contains("no configured provider supports bank UNKNOWN_BANK"));

        // Fallback: used, with the reason it engaged.
        String fallback = line(output, "amount=R300.00");
        assertTrue(fallback.contains("provider=PROVIDER_B"));
        assertTrue(fallback.contains("fallback=true"));
        assertTrue(fallback.contains("no primary provider qualified, so fallback engaged"));
    }

    @Test
    void demo_alsoShowsHighRiskAndVelocity() {
        String output = capture(() -> RoutingDemo.main(new String[0]));

        assertTrue(line(output, "amount=R25,000.00").contains("risk=HIGH"));
        assertEquals(1, output.lines().filter(l -> l.contains("bank=ABSA") && l.contains("risk=MEDIUM")).count());
    }

    @Test
    void demo_printsOneAuditLinePerAttempt_andProcessesRoutedOnes() {
        String output = capture(() -> RoutingDemo.main(new String[0]));

        assertEquals(8, output.lines().filter(l -> l.startsWith("[RouteDecision]")).count());
        assertEquals(7, output.lines().filter(l -> l.contains("APPROVED")).count());
        assertEquals(1, output.lines().filter(l -> l.contains("not processed: no provider selected")).count());
    }
}
