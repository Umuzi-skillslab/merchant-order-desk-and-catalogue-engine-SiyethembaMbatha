package com.paynestsystem.risk;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;

import com.paynestsystem.config.RoutingConfig;
import com.paynestsystem.domain.Transaction;

/**
 * First-pass risk label. Every result can be worked out by hand from two inputs:
 *
 * <ol>
 *   <li><b>Amount tier</b> (thresholds from {@link RoutingConfig}):
 *       below {@code riskMediumFrom} is LOW; from {@code riskMediumFrom} up to but
 *       not including {@code riskHighFrom} is MEDIUM; from {@code riskHighFrom} is HIGH.</li>
 *   <li><b>Velocity</b>: count this attempt plus earlier attempts from the same bank
 *       in the window that ends at this attempt's timestamp (window ends included).
 *       If that count reaches the configured limit, the level goes up one step
 *       (capped at HIGH).</li>
 * </ol>
 *
 * <p>The thresholds and velocity settings are read once, when the evaluator is built.
 * Evaluating an attempt records it in the history, so later attempts see it.
 */
public class BasicRiskEvaluator implements RiskEvaluator {

    private final BigDecimal mediumFrom;
    private final BigDecimal highFrom;
    private final int velocityLimit;
    private final Duration velocityWindow;
    private final TransactionHistory history;

    public BasicRiskEvaluator() {
        this(RoutingConfig.defaults());
    }

    public BasicRiskEvaluator(RoutingConfig config) {
        this(config, new InMemoryTransactionHistory());
    }

    public BasicRiskEvaluator(RoutingConfig config, TransactionHistory history) {
        if (config == null) {
            throw new IllegalArgumentException("BasicRiskEvaluator requires a routing config");
        }
        if (history == null) {
            throw new IllegalArgumentException("BasicRiskEvaluator requires a transaction history");
        }
        this.mediumFrom = config.threshold(RoutingConfig.RISK_MEDIUM_FROM);
        this.highFrom = config.threshold(RoutingConfig.RISK_HIGH_FROM);
        if (mediumFrom.compareTo(highFrom) > 0) {
            throw new IllegalArgumentException("riskMediumFrom (" + mediumFrom
                    + ") must not be above riskHighFrom (" + highFrom + ")");
        }
        this.velocityLimit = config.getVelocityAttemptLimit();
        this.velocityWindow = config.getVelocityWindow();
        this.history = history;
    }

    @Override
    public RiskLevel evaluate(Transaction transaction) {
        if (transaction == null) {
            throw new IllegalArgumentException("Cannot evaluate a null transaction");
        }

        RiskLevel level = tierFor(transaction.getAmount());
        if (velocityBreached(transaction)) {
            level = level.escalate();
        }

        history.record(transaction);
        return level;
    }

    private RiskLevel tierFor(BigDecimal amount) {
        if (amount.compareTo(highFrom) >= 0) {
            return RiskLevel.HIGH;
        }
        if (amount.compareTo(mediumFrom) >= 0) {
            return RiskLevel.MEDIUM;
        }
        return RiskLevel.LOW;
    }

    private boolean velocityBreached(Transaction transaction) {
        if (velocityLimit <= 0) {
            return false; // a limit of 0 switches the velocity check off
        }
        Instant now = transaction.getTimestamp();
        int earlier = history.countBetween(transaction.getBank(), now.minus(velocityWindow), now);
        return earlier + 1 >= velocityLimit; // +1 counts this attempt itself
    }
}
