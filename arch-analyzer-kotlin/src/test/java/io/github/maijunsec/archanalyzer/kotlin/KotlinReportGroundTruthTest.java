package io.github.maijunsec.archanalyzer.kotlin;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The ground truth of the numbers the report carries.
 *
 * <p>The report is what a reader sees, and it is written from the measures
 * of the core. A number that lands under the wrong key, or under the wrong
 * entity, is consistent and wrong at the same time: the model is right and
 * the report is not, and nothing in the model shows it.
 *
 * <p>The test therefore runs the command line over the sample of the
 * frontend - the same one the ground truth of the measures uses - and
 * compares the numbers of the report with the ones that were counted by
 * hand from the source of the sample.
 *
 * <p>Kotlin is the language where the numbers of the report differ the
 * most from the ones of the other frontends, and the differences are all
 * written down in the sample and in the counts below. The compiler makes
 * three accessors for the two attributes of the shop and one constructor
 * for every class, and the accessors are members of the class: the shop
 * therefore has seven members, of which three are accessors. The types of
 * a directory are a package of their own, and the sample sits in four
 * directories, so the report holds four packages, three of which hold no
 * type of their own.
 */
class KotlinReportGroundTruthTest {

    private static final Path SAMPLE = Path.of("src", "test", "resources", "truth");

    @Test
    @DisplayName("the report carries the numbers that were counted by hand")
    void theReportCarriesTheNumbersThatWereCountedByHand(@TempDir Path dir)
            throws Exception {
        JsonNode root = analyze(dir);
        JsonNode metrics = root.get("metrics");
        assertTrue(metrics != null, "the report holds no measures");
        assertEquals("kotlin-analysis", root.get("system").asText(), "the name of the system");
        assertEquals(new LinkedHashSet<>(List.of(
                "com.example.truth.Shop",
                "com.example.truth.Goods",
                "com.example.truth.Shop.Shop(0)",
                "com.example.truth.Shop.getOpen(0)",
                "com.example.truth.Shop.getClosed(0)",
                "com.example.truth.Shop.setClosed(1)",
                "com.example.truth.Shop.price(2)",
                "com.example.truth.Shop.count(0)",
                "com.example.truth.Shop.readOpen(0)",
                "com.example.truth.Goods.Goods(0)",
                "com.example.truth.Goods.getCount(0)",
                "com.example.truth.Goods.getWeight(0)",
                "com.example.truth.Goods.getPrice(0)",
                "com.example.truth.Goods.total(1)",
                "_root",
                "com",
                "com.example",
                "com.example.truth",
                "kotlin-analysis")),
                keysOf(metrics), "the entities of the report");

        assertValues(metrics.get("com.example.truth.Shop"), Map.ofEntries(
                Map.entry("NOM", 7.0),
                Map.entry("NOA", 2.0),
                Map.entry("NPA", 1.0),
                Map.entry("NOPUBM", 7.0),
                Map.entry("NSTATIC", 0.0),
                Map.entry("NSTATIC_FIELDS", 0.0),
                Map.entry("NOM_ACC", 3.0),
                Map.entry("NOM_NONACC", 4.0),
                Map.entry("WMC", 9.0),
                Map.entry("WOC", 9.0),
                Map.entry("WMC_SUB", 6.0),
                Map.entry("NNEW", 6.0),
                Map.entry("CYCLO", 9.0),
                Map.entry("MAX_CYCLO", 3.0),
                Map.entry("AVG_CYCLO", 9.0 / 7.0),
                Map.entry("LOC", 22.0),
                Map.entry("MAX_LOC", 13.0),
                Map.entry("AVG_LOC", 22.0 / 7.0),
                Map.entry("MAX_NESTING", 2.0),
                Map.entry("DIT", 1.0),
                Map.entry("CBO", 1.0),
                Map.entry("FANOUT", 1.0),
                Map.entry("FANIN", 0.0),
                Map.entry("ATFD_MAX", 3.0),
                Map.entry("FDP_MAX", 1.0),
                Map.entry("LAA_MIN", 0.25),
                Map.entry("IS_EXPORTED", 0.0)));

        assertValues(metrics.get("com.example.truth.Goods"), Map.ofEntries(
                Map.entry("NOM", 5.0),
                Map.entry("NOA", 3.0),
                Map.entry("NPA", 3.0),
                Map.entry("NOPUBM", 5.0),
                Map.entry("NSTATIC", 0.0),
                Map.entry("NSTATIC_FIELDS", 0.0),
                Map.entry("NOM_ACC", 3.0),
                Map.entry("NOM_NONACC", 2.0),
                Map.entry("WMC", 5.0),
                Map.entry("WOC", 5.0),
                Map.entry("WMC_SUB", 2.0),
                Map.entry("NNEW", 4.0),
                Map.entry("CYCLO", 5.0),
                Map.entry("MAX_CYCLO", 1.0),
                Map.entry("AVG_CYCLO", 1.0),
                Map.entry("LOC", 6.0),
                Map.entry("MAX_LOC", 3.0),
                Map.entry("AVG_LOC", 1.2),
                Map.entry("MAX_NESTING", 0.0),
                Map.entry("DIT", 1.0),
                Map.entry("CBO", 0.0),
                Map.entry("FANOUT", 0.0),
                Map.entry("FANIN", 1.0),
                Map.entry("ATFD_MAX", 0.0),
                Map.entry("FDP_MAX", 0.0),
                Map.entry("LAA_MIN", 1.0),
                Map.entry("IS_EXPORTED", 0.0)));

        assertValues(metrics.get("com.example.truth.Shop.price(2)"), Map.ofEntries(
                Map.entry("ATFD", 3.0),
                Map.entry("FDP", 1.0),
                Map.entry("LAA", 0.25),
                Map.entry("CYCLO", 3.0),
                Map.entry("LOC", 13.0),
                Map.entry("NLOC", 13.0),
                Map.entry("NPARAM", 2.0),
                Map.entry("MAX_NESTING", 2.0)));

        assertValues(metrics.get("com.example.truth.Goods.total(1)"), Map.ofEntries(
                Map.entry("ATFD", 0.0),
                Map.entry("FDP", 0.0),
                Map.entry("LAA", 1.0),
                Map.entry("CYCLO", 1.0),
                Map.entry("LOC", 3.0),
                Map.entry("NLOC", 3.0),
                Map.entry("NPARAM", 1.0)));

        assertValues(metrics.get("com.example.truth"), Map.ofEntries(
                Map.entry("NOC", 2.0),
                Map.entry("NOC_TREE", 2.0),
                Map.entry("CE", 0.0),
                Map.entry("CA", 0.0),
                Map.entry("IF", 0.0),
                Map.entry("PACKAGE_LOC", 28.0),
                Map.entry("PACKAGE_CYCLO", 14.0)));

        assertValues(metrics.get("kotlin-analysis"), Map.ofEntries(
                Map.entry("SYS_TYPES", 2.0),
                Map.entry("SYS_PACKAGES", 4.0),
                Map.entry("SYS_METHODS", 12.0),
                Map.entry("SYS_FREE_FUNCTIONS", 0.0),
                Map.entry("SYS_GLOBALS", 0.0),
                Map.entry("SYS_LOC", 28.0),
                Map.entry("SYS_NLOC", 28.0),
                Map.entry("SYS_COMPLEXITY", 14.0),
                Map.entry("SYS_AVG_COMPLEXITY", 14.0 / 12.0),
                Map.entry("SYS_CALLS", 0.0),
                Map.entry("SYS_DUPLICATION", 0.0),
                Map.entry("SYS_TYPE_DEPS", 1.0),
                Map.entry("SYS_PACKAGE_DEPS", 0.0)));
    }

    @Test
    @DisplayName("the report counts the system the way it was counted by hand")
    void theReportCountsTheSystemTheWayItWasCountedByHand(@TempDir Path dir)
            throws Exception {
        JsonNode root = analyze(dir);

        assertValues(root.get("pyramid"), Map.ofEntries(
                Map.entry("packages", 4.0),
                Map.entry("classes", 2.0),
                Map.entry("methods", 12.0),
                Map.entry("freeFunctions", 0.0),
                Map.entry("linesOfCode", 28.0),
                Map.entry("cyclomaticComplexity", 14.0),
                Map.entry("calls", 0.0),
                Map.entry("fanOut", 0.0),
                Map.entry("classesPerPackage", 0.5),
                Map.entry("methodsPerClass", 6.0),
                Map.entry("linesPerMethod", 2.33),
                Map.entry("complexityDensity", 0.5),
                Map.entry("couplingIntensity", 0.0),
                Map.entry("couplingDispersion", 0.0),
                Map.entry("averageInheritanceWidth", 0.0),
                Map.entry("averageInheritanceHeight", 0.0)));

        JsonNode relations = root.get("relations");
        assertEquals(8.0, relations.get("total").asDouble(), 1e-9,
                "the relations of the report");
        assertEquals(Map.ofEntries(
                Map.entry("ACCESS", 7.0),
                Map.entry("CALL", 0.0),
                Map.entry("REFER", 1.0),
                Map.entry("INHERIT", 0.0),
                Map.entry("GLOBAL_ACCESS", 0.0)),
                doubles(relations.get("byKind")), "the relations by kind");
        assertEquals(List.of(
                "ACCESS com.example.truth.Goods.total(1) -> com.example.truth.Goods.price",
                "ACCESS com.example.truth.Shop.count(0) -> com.example.truth.Shop.closed",
                "ACCESS com.example.truth.Shop.price(2) -> com.example.truth.Goods.count",
                "ACCESS com.example.truth.Shop.price(2) -> com.example.truth.Goods.price",
                "ACCESS com.example.truth.Shop.price(2) -> com.example.truth.Goods.weight",
                "ACCESS com.example.truth.Shop.price(2) -> com.example.truth.Shop.open",
                "ACCESS com.example.truth.Shop.readOpen(0) -> com.example.truth.Shop.open",
                "REFER com.example.truth.Shop.price(2) -> com.example.truth.Goods"),
                edgesOf(relations), "the edges of the report");

        JsonNode packages = root.get("packages");
        assertEquals(4, packages.get("count").asInt(),
                "the packages of the report");
        JsonNode items = packages.get("items");
        assertEquals(4, items.size(),
                "the packages of the report");
        JsonNode item0 = items.get(0);
        assertEquals("_root", item0.get("fqn").asText(),
                "the name of the package");
        assertEquals("DIRECTORY", item0.get("kind").asText(),
                "the kind of the package");
        assertEquals(new LinkedHashSet<>(List.of(
)),
                texts(item0.get("types")),
                "the types of the package");
        assertEquals(0, item0.get("freeFunctions").size(),
                "the free functions of the package");
        assertEquals(0, item0.get("globals").size(),
                "the global variables of the package");
        JsonNode item1 = items.get(1);
        assertEquals("com", item1.get("fqn").asText(),
                "the name of the package");
        assertEquals("DIRECTORY", item1.get("kind").asText(),
                "the kind of the package");
        assertEquals(new LinkedHashSet<>(List.of(
)),
                texts(item1.get("types")),
                "the types of the package");
        assertEquals(0, item1.get("freeFunctions").size(),
                "the free functions of the package");
        assertEquals(0, item1.get("globals").size(),
                "the global variables of the package");
        JsonNode item2 = items.get(2);
        assertEquals("com.example", item2.get("fqn").asText(),
                "the name of the package");
        assertEquals("DIRECTORY", item2.get("kind").asText(),
                "the kind of the package");
        assertEquals(new LinkedHashSet<>(List.of(
)),
                texts(item2.get("types")),
                "the types of the package");
        assertEquals(0, item2.get("freeFunctions").size(),
                "the free functions of the package");
        assertEquals(0, item2.get("globals").size(),
                "the global variables of the package");
        JsonNode item3 = items.get(3);
        assertEquals("com.example.truth", item3.get("fqn").asText(),
                "the name of the package");
        assertEquals("DIRECTORY", item3.get("kind").asText(),
                "the kind of the package");
        assertEquals(new LinkedHashSet<>(List.of(
                "com.example.truth.Shop",
                "com.example.truth.Goods")),
                texts(item3.get("types")),
                "the types of the package");
        assertEquals(0, item3.get("freeFunctions").size(),
                "the free functions of the package");
        assertEquals(0, item3.get("globals").size(),
                "the global variables of the package");
        JsonNode completeness = root.get("modelCompleteness");
        assertEquals(9.0, completeness.get("totalReferences").asDouble(), 1e-9,
                "the references of the model");
        assertEquals(0.0, completeness.get("unresolvedReferences").asDouble(),
                1e-9, "the references that were not found");
        assertEquals(1.0, completeness.get("resolutionRatio").asDouble(), 1e-9,
                "the share of the resolved references");
        assertEquals(Map.ofEntries(
                Map.entry("TYPE", 1.0),
                Map.entry("FIELD", 8.0),
                Map.entry("CALL", 0.0),
                Map.entry("INHERIT", 0.0),
                Map.entry("GLOBAL", 0.0)),
                totalsOf(completeness.get("byKind")), "the references by kind");

        JsonNode qdi = root.get("qdi");
        assertValues(qdi, Map.of(
                "total", 0.4,
                "normalizedPerKloc", 14.29,
                "totalLoc", 28.0));
        assertEquals(Map.ofEntries(
                Map.entry("DATA_CLASS", 0.4)),
                doubles(qdi.get("byFlawType")), "the flaws by type");
        assertEquals(Map.ofEntries(
                Map.entry("ENCAPSULATION", 0.4)),
                doubles(qdi.get("byDesignProperty")), "the flaws by property");
        assertEquals(Map.ofEntries(
                Map.entry("REUSABILITY", 0.1),
                Map.entry("MAINTAINABILITY", 0.16)),
                doubles(qdi.get("byQualityAttribute")), "the flaws by attribute");
    }

    @Test
    @DisplayName("the report finds the flaws that are there")
    void theReportFindsTheFlawsThatAreThere(@TempDir Path dir) throws Exception {
        JsonNode root = analyze(dir);
        JsonNode flaws = root.get("flaws");
        assertEquals(1, flaws.size(),
                "the flaws of the report");
        JsonNode flaw = flaws.get(0);
        assertEquals("DATA_CLASS", flaw.get("flawId").asText(),
                "the flaw that was found");
        assertEquals("com.example.truth.Goods", flaw.get("entity").asText(),
                "the entity of the flaw");
        assertEquals("LOW", flaw.get("severity").asText(),
                "the severity of the flaw");
        assertEquals(0.4, flaw.get("score").asDouble(), 1e-9,
                "the score of the flaw");
        assertEquals(Map.ofEntries(
                Map.entry("nom_acc", 3.0),
                Map.entry("noa", 3.0),
                Map.entry("nom_nonacc", 2.0),
                Map.entry("wmc_sub", 2.0)),
                doubles(flaw.get("evidence")), "the evidence of the flaw");
        JsonNode trace = flaw.get("trace");
        assertEquals(4, trace.size(),
                "the conditions of the criterion");
        assertEquals(List.of(
                "noa >= 3.0",
                "nom_acc >= 3.0",
                "nom_nonacc <= 2.0",
                "wmc_sub <= 3.0"),
                conditionsOf(trace), "the conditions of the criterion");
        for (JsonNode step : trace) {
            assertTrue(step.get("passed").asBoolean(),
                    "the condition " + step.get("condition").asText());
        }
        assertEquals(Map.ofEntries(
                Map.entry("DATA_CLASS", 1.0)),
                doubles(root.get("flawCounts")), "the flaws by type");
    }

    /**
     * Runs the command line over the sample and reads the report it writes.
     *
     * <p>The command line is run in a process of its own, because it is the
     * way a user runs it and because it is the only way to reach the entry
     * point from outside of the package of the command line.
     */
    private static JsonNode analyze(Path dir) throws IOException, InterruptedException {
        Path report = dir.resolve("report.json");
        String runtime = Path.of(System.getProperty("java.home"), "bin", "java").toString();
        String classpath = System.getProperty("java.class.path");
        ProcessBuilder builder = new ProcessBuilder(runtime, "-cp", classpath,
                "io.github.maijunsec.archanalyzer.core.cli.Main", "analyze",
                "-s", SAMPLE.toAbsolutePath().toString(),
                "--lang", "kotlin",
                "-o", report.toAbsolutePath().toString());
        builder.redirectErrorStream(true);
        Process process = builder.start();
        String output = new String(process.getInputStream().readAllBytes(),
                StandardCharsets.UTF_8);
        int code = process.waitFor();
        assertEquals(0, code, "the run of the command line failed: " + output);
        assertTrue(Files.exists(report), "the command line wrote no report");
        return new ObjectMapper().readTree(report.toFile());
    }

    /** Checks the measures of one entity against the values counted by hand. */
    private static void assertValues(JsonNode got, Map<String, Double> truth) {
        assertTrue(got != null, "the report holds no measures for the entity");
        for (Map.Entry<String, Double> entry : truth.entrySet()) {
            JsonNode value = got.get(entry.getKey());
            assertTrue(value != null, "the report holds no measure " + entry.getKey());
            assertEquals(entry.getValue(), value.asDouble(), 1e-9,
                    entry.getKey() + " of the report (expected " + entry.getValue()
                            + ", was " + value.asDouble() + ")");
        }
    }

    /** The entities the report holds measures for. */
    private static Set<String> keysOf(JsonNode metrics) {
        Set<String> keys = new LinkedHashSet<>();
        metrics.fieldNames().forEachRemaining(keys::add);
        return keys;
    }

    /** The numbers of a section of the report. */
    private static Map<String, Double> doubles(JsonNode node) {
        Map<String, Double> values = new LinkedHashMap<>();
        node.fields().forEachRemaining(entry ->
                values.put(entry.getKey(), entry.getValue().asDouble()));
        return values;
    }

    /** The counts of the references of the model, by kind. */
    private static Map<String, Double> totalsOf(JsonNode byKind) {
        Map<String, Double> totals = new LinkedHashMap<>();
        byKind.fields().forEachRemaining(entry ->
                totals.put(entry.getKey(), entry.getValue().get("total").asDouble()));
        return totals;
    }

    /** The names of a list of the report. */
    private static Set<String> texts(JsonNode node) {
        Set<String> values = new LinkedHashSet<>();
        node.forEach(entry -> values.add(entry.asText()));
        return values;
    }

    /** The edges of the model, as "KIND from -> to". */
    private static List<String> edgesOf(JsonNode relations) {
        List<String> edges = new ArrayList<>();
        relations.get("edges").forEach(entry -> edges.add(entry.get("kind").asText()
                + " " + entry.get("from").asText() + " -> " + entry.get("to").asText()));
        edges.sort(String::compareTo);
        return edges;
    }

    /** The conditions of a criterion, in the order they were checked. */
    private static List<String> conditionsOf(JsonNode trace) {
        List<String> conditions = new ArrayList<>();
        trace.forEach(entry -> conditions.add(entry.get("condition").asText()));
        return conditions;
    }
}
