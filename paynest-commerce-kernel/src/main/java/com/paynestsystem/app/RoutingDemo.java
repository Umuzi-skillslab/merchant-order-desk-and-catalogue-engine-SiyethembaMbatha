package com.paynestsystem.app;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import com.paynestsystem.config.RoutingConfig;
import com.paynestsystem.domain.Transaction;
import com.paynestsystem.providers.PaymentProvider;
import com.paynestsystem.providers.ProviderA;
import com.paynestsystem.providers.ProviderB;
import com.paynestsystem.risk.BasicRiskEvaluator;
import com.paynestsystem.routing.DecisionLogger;
import com.paynestsystem.routing.DefaultRoutingEngine;
import com.paynestsystem.routing.RouteDecision;
import com.paynestsystem.rules.StandardRules;
import com.paynestsystem.service.TransactionRouter;

/**
 * Capstone 4 demo and composition root for routing: the only place that names the
 * concrete providers. It wires config, providers, rules, risk and the engine, then
 * routes a set of attempts and prints one audit line for each.
 *
 * <p>Run with: {@code mvn compile}, then
 * {@code java -cp target/classes com.paynestsystem.app.RoutingDemo}
 * (or press Run above {@code main} in VS Code). The pom pins the exec plugin to
 * {@code PayNestApplication}, so {@code exec:java} would run the Capstone 1/3 demo instead.
 */
public class RoutingDemo {

    public static void main(String[] args) {
        RoutingConfig config = RoutingConfig.defaults();

        ProviderA providerA = new ProviderA(config);
        ProviderB providerB = new ProviderB(config);
        List<PaymentProvider> providers = List.of(providerA, providerB);

        TransactionRouter router = new TransactionRouter(
                new BasicRiskEvaluator(config),
                new DefaultRoutingEngine(StandardRules.create(config), providers, config),
                new DecisionLogger());

        Instant start = Instant.parse("2026-12-03T10:00:00Z");

        heading("Scenario 1: low amount -> the cheap rail (Provider A)");
        route(router, "500.00", "FNB", start);

        heading("Scenario 2: large amount, high risk -> Provider B");
        route(router, "25000.00", "NEDBANK", start.plusSeconds(60));

        heading("Scenario 3: unsupported bank -> no provider, no fallback");
        route(router, "750.00", "UNKNOWN_BANK", start.plusSeconds(120));

        heading("Scenario 4: fallback -> Provider A is switched off");
        providerA.setAvailable(false);
        route(router, "300.00", "FNB", start.plusSeconds(180));
        providerA.setAvailable(true);

        heading("Scenario 5: fallback -> the primary rail does not serve the bank");
        route(router, "200.00", "CAPITEC", start.plusSeconds(240));

        heading("Scenario 6: velocity -> the 3rd attempt from one bank in 10 minutes");
        route(router, "200.00", "ABSA", start.plusSeconds(300));
        route(router, "200.00", "ABSA", start.plusSeconds(330));
        route(router, "200.00", "ABSA", start.plusSeconds(360));
    }

    private static void route(TransactionRouter router, String amount, String bank, Instant at) {
        Transaction transaction = new Transaction(new BigDecimal(amount), bank, at);
        RouteDecision decision = router.route(transaction);

        if (decision.hasProvider()) {
            boolean approved = decision.getSelectedProvider().process(transaction);
            System.out.println("    -> processed by " + decision.getSelectedProvider().getName()
                    + ": " + (approved ? "APPROVED" : "DECLINED"));
        } else {
            System.out.println("    -> not processed: no provider selected");
        }
    }

    private static void heading(String text) {
        System.out.println();
        System.out.println("== " + text);
    }
}
