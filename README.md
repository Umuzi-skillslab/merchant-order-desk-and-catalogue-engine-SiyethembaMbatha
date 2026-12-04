[![Open in Visual Studio Code](https://classroom.github.com/assets/open-in-vscode-2e0aaae1b6195c2367325f4f02e2d04e9abb55f0b24a779b69b11b9e10269abc.svg)](https://classroom.github.com/online_ide?assignment_repo_id=24002054&assignment_repo_type=AssignmentRepo)

# PayNest Commerce Kernel — Capstone 1, 3 & 4

Minimal, framework-free Java 21 commerce kernel: products with prices, a
customer, an order made of line items, a grand total printed as a readable
receipt, and **one checkout funnel that accepts any payment rail**.

## How to run the demo

```bash
cd paynest-commerce-kernel
mvn compile exec:java
```

The demo (`PayNestApplication`) builds the Capstone 1 order (a laptop ×1 and a
wireless mouse ×3), then checks it out with `new CardPayment()` through the
`PaymentMethod` interface type. Expected output:

```
Order #1 for Thandiwe Nkosi (thandiwe@example.co.za)
  Laptop               x1   R12,000.00
  Wireless Mouse       x3    R1,050.00
  ------------------------------------
  Grand Total              R13,050.00

Processing card payment for R13,050.00
Payment successful via CARD
Amount: R13,050.00
Order #1 complete for Thandiwe Nkosi via CARD (R13,050.00)
```

The output shows the order summary, the payment rail, the payment amount and
the order completion.

To demonstrate polymorphism, change only the construction line in
`PayNestApplication` (and its import) to `new EftPayment()` or
`new WalletPayment()`. The rest of the checkout code stays the same.

## How to run the tests

```bash
cd paynest-commerce-kernel   # skip this line if you are already in that folder
mvn test
```

Requires Java 21 and Maven. No database or network is needed.

This exercises:

**Catalogue, customer and order lines**
- `Product`: valid fields, a free product is allowed, blank/null name and null/negative prices are rejected, prices are stored with exactly two decimal places, and sub-cent prices (e.g. `9.999`) are rejected rather than rounded
- `Customer`: valid fields, blank/null name and email are rejected
- line subtotal = unit price × quantity, including a single-unit line
- constructor guards (zero/negative quantity, null product) throw `IllegalArgumentException`

**Order**
- an empty order totals `0.00`
- grand total = sum of line subtotals across multiple lines
- totals are exact (`0.10 + 0.20` is `0.30`, not `0.30000000000000004`) and always carry two decimal places, including the empty order (`0.00`)
- a rejected `addItem` call does not change the order's total or item list
- `getItems()` returns an unmodifiable view, so callers can't corrupt totals by mutating the backing list directly
- `printSummary()` contains the customer name, each product line, and the grand total
- `OrderService` hands out incrementing ids and rejects a null customer

**Order lifecycle (business rules)**
- a new order is unpaid; a successful checkout marks it paid
- a declined payment leaves it unpaid, and checkout can be retried
- a paid order cannot be charged again (the processor is never called) and cannot be changed
- an empty order cannot be checked out or charged

**Payment rails**
- `CardPayment`, `EftPayment` and `WalletPayment` each succeed, report their own type label (`CARD`, `EFT`, `WALLET`) and print their own message
- `PaymentProcessor` reports success for any `PaymentMethod` and prints the rail and amount
- `PaymentProcessor` reports failure when a rail declines, and rejects a null method and null or negative amounts

**Checkout**
- the amount passed to the payment method equals `order.calculateTotal()` exactly (R13,050.00 for the demo order), including a case where `double` arithmetic would have drifted
- checkout works with card, EFT and wallet (and with an ad-hoc test rail), so polymorphism is actually used
- successful checkout prints the summary, rail, amount and order completion
- a declined payment makes `checkout` return `false`, prints the failure message, and leaves the order unchanged
- a null payment method or null processor is rejected
- a supplied `PaymentProcessor` is called exactly once with the order total

**Design checks**
- `NewRailExtensibilityTest` adds a `BuyNowPayLaterPayment` as one new class (test-only) and checks it out through the existing, unchanged code
- `DependencyRuleTest` reads the sources and fails the build if an inner layer imports an outer one, or if anything except `app` names a concrete rail
- `PayNestApplicationTest` runs the demo and checks the summary, rail, amount and completion lines
- `MoneyTest` and the checkout tests check that rand amounts print as `R13,050.00` everywhere

## Architecture

The structure follows the onion idea from the PayNest onion skeleton: **dependencies point inward only**.

```
  app        composition root: the only place that picks a concrete rail
   |
  service    OrderService: creates orders with ids
   |
  domain     Customer, Product, OrderItem, Order: business rules and lifecycle
   |
  payment    PaymentMethod (the port), PaymentProcessor, and the rails
             CardPayment / EftPayment / WalletPayment (the adapters)
   |
  util       Money: how rand amounts are formatted
```

| Rule | Where it is enforced |
|---|---|
| `util` imports nothing from the project | `DependencyRuleTest` |
| `payment` knows amounts, never orders, services or the app | `DependencyRuleTest` |
| `domain` never knows `service` or `app` | `DependencyRuleTest` |
| Only `app` names `CardPayment`, `EftPayment`, `WalletPayment` | `DependencyRuleTest` |
| An order can only be paid through `checkout`, and only once | `Order` + `OrderLifecycleTest` |

The brief fixes the payment classes in `com.paynestsystem.payment`, so the
port and its adapters share that package. The architecture test therefore
guards how they are *used*: `Order` and `PaymentProcessor` see only the
`PaymentMethod` interface.

Not included, because Capstone 3 does not ask for them: an `OrderRepository`
port with a persistence adapter, and a web layer with DTOs. The same pattern
would add them (a new port in the inner ring, an adapter in the outer ring,
wired in `app`).

## Why it's shaped this way

- **`OrderItem` is its own class** rather than Order tracking two parallel
  lists (products + quantities). This keeps the per-line subtotal
  calculation next to the data it depends on, and gives future per-line
  concerns (discounts) a home without touching
  `Product` or `Order`'s public API.
- **`Order` never exposes its mutable list.** `getItems()` returns
  `Collections.unmodifiableList(...)`, so the only way to change an order's
  contents is `addItem(Product, int)`, which validates quantity > 0 and
  refuses changes once the order is paid.
- **`calculateTotal()` is the single definition of "what the customer
  owes."** `printSummary()` calls it, and `checkout()` calls it exactly
  once and passes that same value to both the receipt (`buildSummary`)
  and the payment method. The printed grand total and the amount charged
  come from one calculation, so they can never drift apart.
- **`OrderService` (not `Order`'s constructor) owns id assignment.** This
  keeps `Order` free of id-generation concerns and gives a natural extension
  point later (persistence, distributed id generation) without changing
  `Order`.
- **`Order` depends on the `PaymentMethod` interface, not on any rail.**
  `checkout(PaymentMethod)` uses a default `PaymentProcessor`, and
  `checkout(PaymentMethod, PaymentProcessor)` lets a different processor be
  supplied (this is how the tests observe exactly what gets charged).
  `Order` also prints the checkout narrative to the console, as the brief
  requires; the arithmetic itself stays in `calculateTotal()`.
- **Checkout is safe to call twice.** Success marks the order paid, and a
  paid order is rejected before any charge happens, so a customer can't be
  charged twice. A declined payment leaves the order unpaid so it can be retried.
- **`Money.formatRand` is the one place amounts are formatted**, so a rail
  message can never show `R13050.00` while the receipt shows `R13,050.00`.
- **Extending with new product fields (e.g. SKU, category, tax code) doesn't
  touch checkout math**, because `OrderItem.calculateTotal()` only ever
  reads `product.getPrice()`. Adding fields to `Product` has no effect on
  `Order`/`OrderItem` unless the pricing formula itself changes.
- **Money is `BigDecimal`, not `double`.** Binary floating point can't represent
  values like R0.10 exactly (`0.1 + 0.2` is `0.30000000000000004`), and the
  error grows with every sum or charge. Prices, line subtotals, the order total
  and the amount passed to `PaymentMethod.processPayment(BigDecimal amount)` are
  all exact. Rules that follow from this:
  - prices have at most two decimal places (cents). A price like `9.999` is
    rejected instead of being silently rounded;
  - every stored price and every total has exactly two decimal places, so
    `new BigDecimal("13050.00")` is what a checkout charges, and amounts are
    always built from strings (`new BigDecimal("350.00")`), never from `double`;
  - the brief's starter code used `processPayment(double amount)`. This is a
    deliberate, tested migration of that one type; the method names, the
    `boolean` return value and the "charge exactly the order total" rule are
    unchanged.

## Why interfaces beat a single mega-method

Using a big method with if/else or switch statements for every payment type would keep growing the method every time a new payment option is added and would risk breaking existing payment types by editing it. Instead using the PaymentMethod interface is better so Order and Payment processor just call processPayment() & getPaymentType() and each payment class handles its own details separately. So if I had to add BuyNowPayLater I'd just create one new class without changing any existing code or risking breaking any existing payment types.

```
              <<interface>>
              PaymentMethod
        --------------------------
        + processPayment(amount)
        + getPaymentType()
                  /\
                  ||
      ____________||_____________
     ||           ||            ||
      CardPayment  EftPayment  WalletPayment
```

## Capstone 4: smart rails selection and transaction risk

PayNest now connects to two upstream processors, **Provider A** and **Provider B**.
For every bank-scoped payment attempt (a `Transaction`: amount, bank, timestamp) the
router answers three questions: **which provider**, **what risk posture**, and **why**.

> A *provider* is the upstream processor that moves the money. It is not the
> customer's payment rail (`payment` package: card, EFT, wallet), which is a different idea.

### Run it and test it

```bash
cd paynest-commerce-kernel
mvn compile
java -cp target/classes com.paynestsystem.app.RoutingDemo   # six scenarios, one audit line each
mvn clean test                                                # 193 tests: 61 from Capstones 1-3, 132 new
```

The pom pins `exec:java` to the Capstone 1/3 demo, so run the routing demo with `java -cp`
as above (or press Run above `main` in `RoutingDemo.java` in VS Code).

### Where things live

```
  app        RoutingDemo           composition root: the only place that names ProviderA / ProviderB
   |
  service    TransactionRouter     risk -> route -> log
   |
  routing    DefaultRoutingEngine, RouteDecision, DecisionLogger
   |
  rules      RoutingRule, BankSupportRule, AmountRoutingRule, FallbackRule, StandardRules
  risk       BasicRiskEvaluator, TransactionHistory
  providers  PaymentProvider, BasePaymentProvider, ProviderA, ProviderB
   |
  config     RoutingConfig         every threshold, bank set and ordering lives here
  domain     Transaction           BigDecimal amount (exact money, as in Capstone 3)
```

`RoutingArchitectureTest` reads the sources and fails the build if a layer imports one it
should not, if anything except `app` names `ProviderA`/`ProviderB`, or if a money amount
or duration is built anywhere outside `RoutingConfig`.

### Rule priority

**A lower priority number runs first and wins.** The engine sorts rules by priority (then by
name), so the same input always runs the same rules in the same order.

| Priority | Rule | Kind | What it does |
|---|---|---|---|
| 10 | `BankSupportRule` | GATE | The bank must be served by some provider. If not, stop: no provider, `fallbackUsed=false`. |
| 20 | `AmountRoutingRule(PROVIDER_A)` | ROUTE | Amounts up to and including R1,000.00 nominate Provider A (the cheap rail for small payments). |
| 30 | `AmountRoutingRule(PROVIDER_B)` | ROUTE | Amounts above R1,000.00 nominate Provider B. |
| 90 | `FallbackRule` | FALLBACK | Consulted only if no ROUTE rule produced a usable provider. |

A nominated provider is *usable* when it is registered, available and serves the bank.

```
transaction
   |
   v
[10 BankSupportRule]--- bank unsupported ---> NO PROVIDER, fallbackUsed=false  (stop)
   | supported
   v
[20 / 30 amount rules] -- a nominee is usable --> choose it (lowest priority number wins), fallbackUsed=false
   | none usable
   v
[90 FallbackRule] ------- a fallback provider is usable --> choose it, fallbackUsed=true
   | none usable
   v
NO PROVIDER, fallbackUsed=true  (fallback was engaged but found nothing)
```

**Unsupported bank vs fallback** (the brief treats these differently):

| Situation | Provider | `fallbackUsed` | The reason says |
|---|---|---|---|
| Bank not supported by any provider | none | `false` | which bank, and that no provider supports it |
| Bank supported, a primary provider is usable | that provider | `false` | which rule matched and why |
| Bank supported, no primary usable, a fallback is | the fallback | `true` | why each primary was skipped, and that fallback engaged |
| Bank supported, nothing usable at all | none | `true` | fallback engaged but found no provider |

**Conflict policy (deterministic).** If several ROUTE rules produce usable providers, the winner
is decided by, in order: the lower rule priority number, then the provider's position in
`RoutingConfig.providerPriority`, then provider name, then rule name. The reason names the
winner and says which of these decided it.

### Policy lives in `RoutingConfig`

| Setting | Value | Used for |
|---|---|---|
| `smallAmountMax` | R1,000.00 | the A / B split (the threshold itself belongs to A) |
| `riskMediumFrom` / `riskHighFrom` | R5,000.00 / R20,000.00 | amount tiers for risk |
| velocity | 3 attempts in 10 minutes | raises risk one level |
| Provider A banks | FNB, ABSA, STANDARD | bank support |
| Provider B banks | FNB, ABSA, STANDARD, NEDBANK, CAPITEC | bank support |
| `providerPriority` | A, B | tie-break preference |
| `fallbackProviders` | B, A | fallback order |

`RoutingConfigTest` locks these numbers, so changing one turns a test red on purpose.

### Risk mapping

Every `RiskLevel` is derived from stated inputs by `BasicRiskEvaluator`:

1. **Amount tier:** below R5,000.00 is `LOW`; from R5,000.00 up to R20,000.00 is `MEDIUM`; from R20,000.00 is `HIGH`.
2. **Velocity:** count this attempt plus earlier attempts from the same bank in the 10 minutes
   ending at this attempt (both ends included). If the count reaches 3, the level goes up one
   step, capped at `HIGH`.

Risk is a label for downstream review, not a routing input, and it is assessed before routing,
so an attempt that cannot be routed still carries one.

### Two decision traces (replayable from this note)

**Trace 1: fallback.** Input: R300.00 from FNB at `2026-12-03T10:03:00Z`, with Provider A switched off.

| Step | Rule | Result |
|---|---|---|
| 1 | `BankSupportRule` (10) | matched: FNB is supported by PROVIDER_A, PROVIDER_B |
| 2 | `AmountRoutingRule(PROVIDER_A)` (20) | matched: R300.00 is within the band up to R1,000.00; nominee skipped because PROVIDER_A is unavailable |
| 3 | `AmountRoutingRule(PROVIDER_B)` (30) | did not match: R300.00 is outside the band above R1,000.00 |
| 4 | no primary provider qualified, so fallback engaged | |
| 5 | `FallbackRule` (90) | matched: FNB is served by PROVIDER_B, PROVIDER_A; PROVIDER_B is usable |

Decision: **PROVIDER_B, `fallbackUsed=true`**, risk `LOW` (R300.00 is under R5,000.00 and under 3 attempts).

**Trace 2: unsupported bank.** Input: R750.00 from UNKNOWN_BANK at `2026-12-03T10:02:00Z`.

| Step | Rule | Result |
|---|---|---|
| 1 | `BankSupportRule` (10) | did not match: no configured provider supports bank UNKNOWN_BANK |
| 2 | routing stops; the amount rules and `FallbackRule` never run | |

Decision: **no provider, `fallbackUsed=false`**, risk `LOW`. Fallback is never tried for an unsupported bank.

### Sample audit lines (real output of `RoutingDemo`)

One line per decision, with the rules that actually ran, in order. Low amount, unsupported bank, fallback:

```
[RouteDecision] at=2026-12-03T10:00:00Z bank=FNB amount=R500.00 risk=LOW provider=PROVIDER_A fallback=false rules=[BankSupportRule, AmountRoutingRule(PROVIDER_A), AmountRoutingRule(PROVIDER_B)] reason=BankSupportRule matched (bank FNB is supported by PROVIDER_A, PROVIDER_B); AmountRoutingRule(PROVIDER_A) matched (amount R500.00 is within the band up to R1,000.00); AmountRoutingRule(PROVIDER_B) did not match (amount R500.00 is outside the band above R1,000.00); selected PROVIDER_A via AmountRoutingRule(PROVIDER_A) (the only qualified candidate)
[RouteDecision] at=2026-12-03T10:02:00Z bank=UNKNOWN_BANK amount=R750.00 risk=LOW provider=NONE fallback=false rules=[BankSupportRule] reason=BankSupportRule did not match (no configured provider supports bank UNKNOWN_BANK); no provider selected: BankSupportRule rejected the transaction, so routing stopped and fallback was not consulted
[RouteDecision] at=2026-12-03T10:03:00Z bank=FNB amount=R300.00 risk=LOW provider=PROVIDER_B fallback=true rules=[BankSupportRule, AmountRoutingRule(PROVIDER_A), AmountRoutingRule(PROVIDER_B), FallbackRule] reason=BankSupportRule matched (bank FNB is supported by PROVIDER_A, PROVIDER_B); AmountRoutingRule(PROVIDER_A) matched (amount R300.00 is within the band up to R1,000.00); skipped PROVIDER_A: provider is unavailable; AmountRoutingRule(PROVIDER_B) did not match (amount R300.00 is outside the band above R1,000.00); no primary provider qualified, so fallback engaged; FallbackRule matched (bank FNB is served by fallback provider(s) PROVIDER_B, PROVIDER_A); selected PROVIDER_B via FallbackRule as the fallback provider
```

### Design decisions and trade-offs

- **Three rule kinds (GATE, ROUTE, FALLBACK) instead of one `matches()` boolean.** The brief treats
  an unsupported bank differently from a fallback, and one boolean cannot say which. The cost is
  four extra `default` methods on `RoutingRule`, so a rule written against the original two-method
  contract still compiles.
- **Rules name providers by id, not by class.** Rules and the engine never import a concrete
  provider, which `RoutingArchitectureTest` enforces. The cost is that a mistyped id is only found
  at run time; the engine then reports "not a registered provider" and a test locks that.
- **Every ROUTE rule runs (no early exit)** so that a conflict between two usable providers can be
  explained in the reason. The cost is a little extra work per decision.
- **`fallbackUsed` means "the fallback path engaged".** It is `true` even if the fallback found
  nothing, and `false` only for an unsupported bank or when no fallback rule is configured.
- **Velocity is counted per bank**, because `Transaction` carries no customer id. History is in
  memory; a repository would replace `InMemoryTransactionHistory` behind the same interface.
- **No silent default provider.** A provider is never picked for being first in a list; ties are
  settled by the declared order above, and "no provider" is a valid, explained outcome.
- **Compatibility with the skeleton.** `RouteDecision`'s four-argument constructor and getters,
  `DefaultRoutingEngine(rules, providers)` and the original two-method `RoutingRule` and
  `PaymentProvider` contracts still work. New behaviour is added through overloads and `default` methods.

### If PayNest signs Provider C next month

1. `RoutingConfig`: add its bank set, and its place in `providerPriority` and `fallbackProviders`.
2. Add one class: `ProviderC extends BasePaymentProvider`.
3. Add one rule line in `StandardRules.create`, for example
   `AmountRoutingRule.above(25, "PROVIDER_C", threshold)`; its priority number says where it ranks.
4. Register `ProviderC` in the composition root (`RoutingDemo`).

**What stays stable:** `DefaultRoutingEngine`, `RouteDecision`, `DecisionLogger`, `TransactionRouter`
and every existing rule. `DefaultRoutingEngineTest` proves it with a test-only Provider C.

### What the Capstone 4 tests cover

- `TransactionTest`, `RoutingConfigTest`: exact money, validation, the locked policy numbers, missing settings fail loudly
- `ProviderTest`: availability toggle, typed outcomes (`APPROVED`, `UNAVAILABLE`, `BANK_NOT_SUPPORTED`)
- `BasicRiskEvaluatorTest`: every tier boundary, velocity (count, window edges, cap at HIGH, switched off)
- `RoutingRulesTest`: amount band boundaries with no gap or overlap, gate and fallback predicates, the priority order
- `DefaultRoutingEngineTest`: low amount, unsupported bank, fallback, provider down, all providers down, no fallback rule,
  priority and tie-break cases, order-independence, a config change flipping a route, Provider C plugging in
- `RouteDecisionTest`, `DecisionLoggerTest`, `TransactionRouterTest`: the decision contract, one readable line per decision, risk attached and logged
- `RoutingDemoTest`: the three required scenarios, plus high risk and velocity
- `RoutingArchitectureTest`: the dependency rule, only `app` names a provider, no policy numbers outside config
