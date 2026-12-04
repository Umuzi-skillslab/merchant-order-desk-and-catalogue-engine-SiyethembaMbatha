package com.paynestsystem.service;

import com.paynestsystem.domain.Transaction;
import com.paynestsystem.risk.RiskEvaluator;
import com.paynestsystem.risk.RiskLevel;
import com.paynestsystem.routing.DecisionLogger;
import com.paynestsystem.routing.RouteDecision;
import com.paynestsystem.routing.RoutingEngine;

/**
 * Answers the three questions for every payment attempt, in one place:
 * <ol>
 *   <li>which provider is appropriate (the {@link RoutingEngine}),</li>
 *   <li>what risk posture applies (the {@link RiskEvaluator}),</li>
 *   <li>why the decision was taken (the reason and rule trail on the decision,
 *       written out by the {@link DecisionLogger}).</li>
 * </ol>
 * Risk is assessed first, so even an attempt that cannot be routed (unsupported
 * bank) still carries a risk label for the review team.
 */
public class TransactionRouter {

    private final RiskEvaluator riskEvaluator;
    private final RoutingEngine routingEngine;
    private final DecisionLogger decisionLogger;

    public TransactionRouter(RiskEvaluator riskEvaluator, RoutingEngine routingEngine, DecisionLogger decisionLogger) {
        if (riskEvaluator == null) {
            throw new IllegalArgumentException("TransactionRouter requires a risk evaluator");
        }
        if (routingEngine == null) {
            throw new IllegalArgumentException("TransactionRouter requires a routing engine");
        }
        if (decisionLogger == null) {
            throw new IllegalArgumentException("TransactionRouter requires a decision logger");
        }
        this.riskEvaluator = riskEvaluator;
        this.routingEngine = routingEngine;
        this.decisionLogger = decisionLogger;
    }

    /** Scores, routes and logs one attempt; the returned decision carries the risk label. */
    public RouteDecision route(Transaction transaction) {
        if (transaction == null) {
            throw new IllegalArgumentException("Cannot route a null transaction");
        }
        RiskLevel risk = riskEvaluator.evaluate(transaction);
        RouteDecision decision = routingEngine.route(transaction).withRiskLevel(risk);
        decisionLogger.log(transaction, decision);
        return decision;
    }
}
