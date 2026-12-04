package com.paynestsystem.risk;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import com.paynestsystem.config.RoutingConfig;
import com.paynestsystem.domain.Transaction;

import org.junit.jupiter.api.Test;

import static com.paynestsystem.routing.RoutingTestKit.T0;
import static com.paynestsystem.routing.RoutingTestKit.rand;
import static com.paynestsystem.routing.RoutingTestKit.tx;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class BasicRiskEvaluatorTest {

    private final RoutingConfig config = RoutingConfig.defaults();

    private BasicRiskEvaluator evaluator() {
        return new BasicRiskEvaluator(config);
    }

    /** A history that returns a fixed count and remembers what it was asked to record. */
    private static class FixedHistory implements TransactionHistory {
        private final int earlierAttempts;
        final List<Transaction> recorded = new ArrayList<>();
        Instant lastFrom;
        Instant lastTo;

        FixedHistory(int earlierAttempts) {
            this.earlierAttempts = earlierAttempts;
        }

        @Override
        public void record(Transaction transaction) {
            recorded.add(transaction);
        }

        @Override
        public int countBetween(String bank, Instant fromInclusive, Instant toInclusive) {
            lastFrom = fromInclusive;
            lastTo = toInclusive;
            return earlierAttempts;
        }
    }

    // ---- amount tiers -----------------------------------------------------

    @Test
    void amountBelowMediumThreshold_isLow() {
        assertEquals(RiskLevel.LOW, evaluator().evaluate(tx("0.01", "FNB")));
        assertEquals(RiskLevel.LOW, evaluator().evaluate(tx("4999.99", "FNB")));
    }

    @Test
    void amountAtMediumThreshold_isMedium_boundaryInclusive() {
        assertEquals(RiskLevel.MEDIUM, evaluator().evaluate(tx("5000.00", "FNB")));
        assertEquals(RiskLevel.MEDIUM, evaluator().evaluate(tx("19999.99", "FNB")));
    }

    @Test
    void amountAtHighThreshold_isHigh_boundaryInclusive() {
        assertEquals(RiskLevel.HIGH, evaluator().evaluate(tx("20000.00", "FNB")));
        assertEquals(RiskLevel.HIGH, evaluator().evaluate(tx("250000.00", "FNB")));
    }

    @Test
    void tiersFollowTheConfig_notHardCodedNumbers() {
        RoutingConfig custom = RoutingConfig.defaults();
        custom.setThreshold(RoutingConfig.RISK_MEDIUM_FROM, rand("100.00"));
        custom.setThreshold(RoutingConfig.RISK_HIGH_FROM, rand("200.00"));
        BasicRiskEvaluator evaluator = new BasicRiskEvaluator(custom);

        assertEquals(RiskLevel.LOW, evaluator.evaluate(tx("99.99", "FNB")));
        assertEquals(RiskLevel.MEDIUM, evaluator.evaluate(tx("150.00", "ABSA")));
        assertEquals(RiskLevel.HIGH, evaluator.evaluate(tx("200.00", "STANDARD")));
    }

    // ---- velocity -----------------------------------------------------------

    @Test
    void thirdAttemptFromOneBankInTheWindow_goesUpOneLevel() {
        BasicRiskEvaluator evaluator = evaluator();

        assertEquals(RiskLevel.LOW, evaluator.evaluate(tx("200.00", "ABSA", T0)));
        assertEquals(RiskLevel.LOW, evaluator.evaluate(tx("200.00", "ABSA", T0.plusSeconds(30))));
        assertEquals(RiskLevel.MEDIUM, evaluator.evaluate(tx("200.00", "ABSA", T0.plusSeconds(60))));
    }

    @Test
    void velocityEscalatesMediumToHigh_andNeverPastHigh() {
        BasicRiskEvaluator mediumAmounts = evaluator();
        mediumAmounts.evaluate(tx("6000.00", "FNB", T0));
        mediumAmounts.evaluate(tx("6000.00", "FNB", T0.plusSeconds(1)));
        assertEquals(RiskLevel.HIGH, mediumAmounts.evaluate(tx("6000.00", "FNB", T0.plusSeconds(2))));

        BasicRiskEvaluator highAmounts = evaluator();
        highAmounts.evaluate(tx("25000.00", "FNB", T0));
        highAmounts.evaluate(tx("25000.00", "FNB", T0.plusSeconds(1)));
        assertEquals(RiskLevel.HIGH, highAmounts.evaluate(tx("25000.00", "FNB", T0.plusSeconds(2))));
    }

    @Test
    void windowEndIsInclusive_anAttemptExactlyTenMinutesOldStillCounts() {
        BasicRiskEvaluator evaluator = evaluator();
        evaluator.evaluate(tx("200.00", "FNB", T0));
        evaluator.evaluate(tx("200.00", "FNB", T0.plusSeconds(300)));

        assertEquals(RiskLevel.MEDIUM, evaluator.evaluate(tx("200.00", "FNB", T0.plus(Duration.ofMinutes(10)))));
    }

    @Test
    void anAttemptJustOutsideTheWindowNoLongerCounts() {
        BasicRiskEvaluator evaluator = evaluator();
        evaluator.evaluate(tx("200.00", "FNB", T0));
        evaluator.evaluate(tx("200.00", "FNB", T0.plusSeconds(300)));

        Instant oneSecondTooLate = T0.plus(Duration.ofMinutes(10)).plusSeconds(1);
        assertEquals(RiskLevel.LOW, evaluator.evaluate(tx("200.00", "FNB", oneSecondTooLate)));
    }

    @Test
    void attemptsFromOtherBanksDoNotCount() {
        BasicRiskEvaluator evaluator = evaluator();

        assertEquals(RiskLevel.LOW, evaluator.evaluate(tx("200.00", "ABSA", T0)));
        assertEquals(RiskLevel.LOW, evaluator.evaluate(tx("200.00", "FNB", T0.plusSeconds(10))));
        assertEquals(RiskLevel.LOW, evaluator.evaluate(tx("200.00", "ABSA", T0.plusSeconds(20))));
    }

    @Test
    void bankComparisonForVelocityIgnoresCase() {
        BasicRiskEvaluator evaluator = evaluator();
        evaluator.evaluate(tx("200.00", "fnb", T0));
        evaluator.evaluate(tx("200.00", "Fnb", T0.plusSeconds(1)));

        assertEquals(RiskLevel.MEDIUM, evaluator.evaluate(tx("200.00", "FNB", T0.plusSeconds(2))));
    }

    @Test
    void aVelocityLimitOfZeroSwitchesTheCheckOff() {
        RoutingConfig off = RoutingConfig.defaults();
        off.setVelocityAttemptLimit(0);
        BasicRiskEvaluator evaluator = new BasicRiskEvaluator(off);

        for (int i = 0; i < 10; i++) {
            assertEquals(RiskLevel.LOW, evaluator.evaluate(tx("200.00", "FNB", T0.plusSeconds(i))));
        }
    }

    @Test
    void velocityLimitAndWindowFollowTheConfig() {
        RoutingConfig custom = RoutingConfig.defaults();
        custom.setVelocityAttemptLimit(2);
        custom.setVelocityWindow(Duration.ofSeconds(5));
        BasicRiskEvaluator evaluator = new BasicRiskEvaluator(custom);

        assertEquals(RiskLevel.LOW, evaluator.evaluate(tx("200.00", "FNB", T0)));
        assertEquals(RiskLevel.MEDIUM, evaluator.evaluate(tx("200.00", "FNB", T0.plusSeconds(5))));
        assertEquals(RiskLevel.LOW, evaluator.evaluate(tx("200.00", "FNB", T0.plusSeconds(60))));
    }

    // ---- history collaboration ---------------------------------------------

    @Test
    void usesTheInjectedHistory_forTheWindowEndingAtTheAttempt() {
        FixedHistory history = new FixedHistory(2);
        BasicRiskEvaluator evaluator = new BasicRiskEvaluator(config, history);

        RiskLevel level = evaluator.evaluate(tx("200.00", "FNB", T0));

        assertEquals(RiskLevel.MEDIUM, level); // 2 earlier + this one = 3 = the limit
        assertEquals(T0.minus(Duration.ofMinutes(10)), history.lastFrom);
        assertEquals(T0, history.lastTo);
    }

    @Test
    void recordsEveryEvaluatedAttempt() {
        FixedHistory history = new FixedHistory(0);
        BasicRiskEvaluator evaluator = new BasicRiskEvaluator(config, history);
        Transaction transaction = tx("200.00", "FNB", T0);

        evaluator.evaluate(transaction);

        assertEquals(List.of(transaction), history.recorded);
    }

    // ---- guards -------------------------------------------------------------

    @Test
    void constructor_failsFastOnBadConfig() {
        assertThrows(IllegalArgumentException.class, () -> new BasicRiskEvaluator(null));
        assertThrows(IllegalArgumentException.class, () -> new BasicRiskEvaluator(config, null));
        assertThrows(IllegalStateException.class, () -> new BasicRiskEvaluator(new RoutingConfig()));

        RoutingConfig inverted = RoutingConfig.defaults();
        inverted.setThreshold(RoutingConfig.RISK_MEDIUM_FROM, rand("30000.00"));
        assertThrows(IllegalArgumentException.class, () -> new BasicRiskEvaluator(inverted));
    }

    @Test
    void evaluate_rejectsANullTransaction() {
        assertThrows(IllegalArgumentException.class, () -> evaluator().evaluate(null));
    }

    @Test
    void noArgConstructor_usesTheDefaultPolicy() {
        assertEquals(RiskLevel.HIGH, new BasicRiskEvaluator().evaluate(tx("20000.00", "FNB")));
    }

    @Test
    void riskLevelEscalate_stepsUpAndCapsAtHigh() {
        assertEquals(RiskLevel.MEDIUM, RiskLevel.LOW.escalate());
        assertEquals(RiskLevel.HIGH, RiskLevel.MEDIUM.escalate());
        assertEquals(RiskLevel.HIGH, RiskLevel.HIGH.escalate());
    }
}
