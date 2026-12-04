package com.paynestsystem.architecture;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Capstone 4 guard rails, in the same spirit as {@link DependencyRuleTest}: they read
 * the source files, so a bad import or a stray policy number fails the build.
 *
 * <pre>
 *   config     -> nothing
 *   domain     -> (Transaction) nothing new
 *   providers  -> config, domain
 *   risk       -> config, domain
 *   rules      -> config, domain, util
 *   routing    -> config, domain, providers, risk, rules, util
 *   service    -> may use all of the above
 *   app        -> composition root: the only place that names a concrete provider
 * </pre>
 *
 * That is what makes "Provider C next month" a small change: the engine and the
 * existing rules never name a provider, so only config, one provider class, one
 * rule and the wiring change.
 */
class RoutingArchitectureTest {

    private static final String ROOT = "com.paynestsystem.";
    private static final Path MAIN = Path.of(System.getProperty("basedir", "."), "src", "main", "java",
            "com", "paynestsystem");

    private static final Pattern IMPORT = Pattern.compile("^\\s*import\\s+(static\\s+)?([\\w.*]+)\\s*;", Pattern.MULTILINE);
    private static final Pattern EXTENDS_PROVIDER = Pattern.compile("class\\s+(\\w+)\\s+extends\\s+BasePaymentProvider\\b");
    private static final Pattern POLICY_LITERAL = Pattern.compile(
            "new\\s+(?:[\\w.]+\\.)?BigDecimal\\s*\\("
                    + "|(?:[\\w.]+\\.)?BigDecimal\\s*\\.\\s*valueOf\\s*\\("
                    + "|(?:[\\w.]+\\.)?Duration\\s*\\.\\s*of\\w*\\s*\\(");

    private static final List<String> NEW_LAYERS = List.of("config", "providers", "risk", "rules", "routing");

    /** For each new layer: the project packages it may import (besides itself). */
    private static final Map<String, Set<String>> ALLOWED = Map.of(
            "config", Set.of(),
            "providers", Set.of("config", "domain"),
            "risk", Set.of("config", "domain"),
            "rules", Set.of("config", "domain", "util"),
            "routing", Set.of("config", "domain", "providers", "risk", "rules", "util"));

    // ---- helpers -------------------------------------------------------------

    private static List<Path> sourcesIn(String layer) throws IOException {
        try (Stream<Path> files = Files.walk(MAIN.resolve(layer))) {
            return files.filter(p -> p.toString().endsWith(".java")).sorted().toList();
        }
    }

    private static List<String> projectImports(String source) {
        List<String> found = new ArrayList<>();
        Matcher m = IMPORT.matcher(source);
        while (m.find()) {
            if (m.group(2).startsWith(ROOT)) {
                found.add(m.group(2));
            }
        }
        return found;
    }

    private static String layerOf(String projectImport) {
        return projectImport.substring(ROOT.length()).split("\\.")[0];
    }

    private static List<String> concreteProviders() throws IOException {
        List<String> providers = new ArrayList<>();
        for (Path file : sourcesIn("providers")) {
            Matcher m = EXTENDS_PROVIDER.matcher(Files.readString(file));
            while (m.find()) {
                providers.add(m.group(1));
            }
        }
        return providers;
    }

    // ---- the dependency rule for the new layers ------------------------------

    @Test
    void everyNewLayerOnlyImportsWhatItIsAllowedTo() throws IOException {
        List<String> bad = new ArrayList<>();
        for (String layer : NEW_LAYERS) {
            for (Path file : sourcesIn(layer)) {
                for (String imp : projectImports(Files.readString(file))) {
                    String target = layerOf(imp);
                    if (!target.equals(layer) && !ALLOWED.get(layer).contains(target)) {
                        bad.add(layer + "/" + file.getFileName() + " imports " + imp);
                    }
                }
            }
        }
        assertEquals(List.of(), bad);
    }

    @Test
    void theOlderLayersNeverKnowTheRoutingLayers() throws IOException {
        List<String> bad = new ArrayList<>();
        for (String layer : List.of("domain", "payment", "util")) {
            for (Path file : sourcesIn(layer)) {
                for (String imp : projectImports(Files.readString(file))) {
                    if (NEW_LAYERS.contains(layerOf(imp))) {
                        bad.add(layer + "/" + file.getFileName() + " imports " + imp);
                    }
                }
            }
        }
        assertEquals(List.of(), bad);
    }

    // ---- only the composition root names a concrete provider -------------------

    @Test
    void onlyTheCompositionRootNamesAConcreteProvider() throws IOException {
        List<String> providers = concreteProviders();
        assertTrue(providers.containsAll(List.of("ProviderA", "ProviderB")),
                "expected ProviderA and ProviderB, found " + providers);

        List<String> bad = new ArrayList<>();
        for (String layer : List.of("config", "domain", "payment", "risk", "rules", "routing", "service", "util")) {
            for (Path file : sourcesIn(layer)) {
                String source = Files.readString(file);
                for (String provider : providers) {
                    if (Pattern.compile("\\b" + provider + "\\b").matcher(source).find()) {
                        bad.add(layer + "/" + file.getFileName() + " mentions " + provider);
                    }
                }
            }
        }
        // Inside providers, only the concrete providers may use their own names.
        for (Path file : sourcesIn("providers")) {
            String name = file.getFileName().toString().replace(".java", "");
            if (!providers.contains(name)) {
                for (String provider : providers) {
                    if (Pattern.compile("\\b" + provider + "\\b").matcher(Files.readString(file)).find()) {
                        bad.add("providers/" + file.getFileName() + " mentions " + provider);
                    }
                }
            }
        }
        assertEquals(List.of(), bad);
    }

    // ---- policy numbers live in config only ---------------------------------------

    @Test
    void noPolicyNumbersAreBuiltOutsideConfig() throws IOException {
        List<String> bad = new ArrayList<>();
        for (String layer : List.of("providers", "risk", "rules", "routing", "service")) {
            for (Path file : sourcesIn(layer)) {
                if (POLICY_LITERAL.matcher(Files.readString(file)).find()) {
                    bad.add(layer + "/" + file.getFileName() + " builds a money amount or duration itself");
                }
            }
        }
        assertEquals(List.of(), bad);
    }

    // ---- hygiene and non-vacuity ---------------------------------------------------

    @Test
    void noWildcardImportsOfProjectPackagesInTheNewLayers() throws IOException {
        List<String> bad = new ArrayList<>();
        for (String layer : List.of("config", "providers", "risk", "rules", "routing", "service", "app")) {
            for (Path file : sourcesIn(layer)) {
                for (String imp : projectImports(Files.readString(file))) {
                    if (imp.endsWith(".*")) {
                        bad.add(layer + "/" + file.getFileName() + " imports " + imp);
                    }
                }
            }
        }
        assertEquals(List.of(), bad);
    }

    @Test
    void everyNewLayerActuallyHasSources() throws IOException {
        for (String layer : NEW_LAYERS) {
            assertFalse(sourcesIn(layer).isEmpty(), layer + " has no sources - is the path right?");
        }
    }

    @Test
    void policyLiteralScanner_detectsWhatItIsMeantTo() {
        assertTrue(POLICY_LITERAL.matcher("x = new BigDecimal(\"1.00\");").find());
        assertTrue(POLICY_LITERAL.matcher("w = Duration.ofMinutes(10);").find());
        assertTrue(POLICY_LITERAL.matcher("x = new java.math.BigDecimal(\"5\");").find(),
                "a fully-qualified constructor must not slip through");
        assertTrue(POLICY_LITERAL.matcher("x = BigDecimal.valueOf(5);").find());
        assertTrue(POLICY_LITERAL.matcher("w = java.time.Duration.ofSeconds(5);").find());
        assertFalse(POLICY_LITERAL.matcher("amount.compareTo(BigDecimal.ZERO)").find());
    }
}
