package io.github.maijunsec.archanalyzer.cxx;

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
 * <p>C++ counts the constructor of the shop as a member, so the shop has
 * five members where the other frontends have four. The constructor is
 * never an accessor, and the accessor of the shop is the function that
 * hands out the attribute of the same name.
 */
class CxxReportGroundTruthTest {

    private static final Path SAMPLE = Path.of("src", "test", "resources", "truth");

    @Test
    @DisplayName("the report carries the numbers that were counted by hand")
    void theReportCarriesTheNumbersThatWereCountedByHand(@TempDir Path dir)
            throws Exception {
        JsonNode root = analyze(dir);
        JsonNode metrics = root.get("metrics");
        assertTrue(metrics != null, "the report holds no measures");
        assertEquals("cxx-analysis", root.get("system").asText(), "the name of the system");
        assertEquals(new LinkedHashSet<>(List.of(
                "Goods",
                "Shop",
                "Goods::total(1)",
                "Shop::Shop(0)",
                "Shop::price(2)",
                "Shop::count(0)",
                "Shop::getOpen(0)",
                "Shop::add(2)",
                "shop",
                "cxx-analysis")),
                keysOf(metrics), "the entities of the report");

        assertValues(metrics.get("Shop"), Map.ofEntries(
                Map.entry("NOM", 5.0),
                Map.entry("NOA", 2.0),
                Map.entry("NPA", 1.0),
                Map.entry("NOPUBM", 5.0),
                Map.entry("NSTATIC", 1.0),
                Map.entry("NSTATIC_FIELDS", 0.0),
                Map.entry("NOM_ACC", 1.0),
                Map.entry("NOM_NONACC", 4.0),
                Map.entry("WMC", 7.0),
                Map.entry("WOC", 7.0),
                Map.entry("WMC_SUB", 6.0),
                Map.entry("NNEW", 4.0),
                Map.entry("CYCLO", 7.0),
                Map.entry("MAX_CYCLO", 3.0),
                Map.entry("AVG_CYCLO", 1.4),
                Map.entry("LOC", 23.0),
                Map.entry("MAX_LOC", 13.0),
                Map.entry("AVG_LOC", 4.6),
                Map.entry("MAX_NESTING", 2.0),
                Map.entry("DIT", 1.0),
                Map.entry("CBO", 1.0),
                Map.entry("FANOUT", 1.0),
                Map.entry("FANIN", 0.0),
                Map.entry("ATFD_MAX", 3.0),
                Map.entry("FDP_MAX", 1.0),
                Map.entry("LAA_MIN", 0.25)));

        assertValues(metrics.get("Goods"), Map.ofEntries(
                Map.entry("NOM", 1.0),
                Map.entry("NOA", 3.0),
                Map.entry("NPA", 3.0),
                Map.entry("NOPUBM", 1.0),
                Map.entry("NSTATIC", 0.0),
                Map.entry("NSTATIC_FIELDS", 0.0),
                Map.entry("NOM_ACC", 0.0),
                Map.entry("NOM_NONACC", 1.0),
                Map.entry("WMC", 1.0),
                Map.entry("WOC", 1.0),
                Map.entry("WMC_SUB", 1.0),
                Map.entry("NNEW", 1.0),
                Map.entry("CYCLO", 1.0),
                Map.entry("MAX_CYCLO", 1.0),
                Map.entry("AVG_CYCLO", 1.0),
                Map.entry("LOC", 3.0),
                Map.entry("MAX_LOC", 3.0),
                Map.entry("AVG_LOC", 3.0),
                Map.entry("MAX_NESTING", 0.0),
                Map.entry("DIT", 1.0),
                Map.entry("CBO", 0.0),
                Map.entry("FANOUT", 0.0),
                Map.entry("FANIN", 1.0),
                Map.entry("ATFD_MAX", 0.0),
                Map.entry("FDP_MAX", 0.0),
                Map.entry("LAA_MIN", 1.0)));

        assertValues(metrics.get("Shop::price(2)"), Map.ofEntries(
                Map.entry("ATFD", 3.0),
                Map.entry("FDP", 1.0),
                Map.entry("LAA", 0.25),
                Map.entry("CYCLO", 3.0),
                Map.entry("LOC", 13.0),
                Map.entry("NLOC", 13.0),
                Map.entry("NPARAM", 2.0),
                Map.entry("MAX_NESTING", 2.0)));

        assertValues(metrics.get("Goods::total(1)"), Map.ofEntries(
                Map.entry("ATFD", 0.0),
                Map.entry("FDP", 0.0),
                Map.entry("LAA", 1.0),
                Map.entry("CYCLO", 1.0),
                Map.entry("LOC", 3.0),
                Map.entry("NLOC", 3.0),
                Map.entry("NPARAM", 1.0)));

        assertValues(metrics.get("Shop::count(0)"), Map.ofEntries(
                Map.entry("CYCLO", 1.0),
                Map.entry("LOC", 3.0),
                Map.entry("NPARAM", 0.0)));

        assertValues(metrics.get("Shop::getOpen(0)"), Map.ofEntries(
                Map.entry("CYCLO", 1.0),
                Map.entry("LOC", 3.0),
                Map.entry("NPARAM", 0.0)));

        assertValues(metrics.get("Shop::add(2)"), Map.ofEntries(
                Map.entry("CYCLO", 1.0),
                Map.entry("LOC", 3.0),
                Map.entry("NPARAM", 2.0)));

        assertValues(metrics.get("Shop::Shop(0)"), Map.ofEntries(
                Map.entry("CYCLO", 1.0),
                Map.entry("LOC", 1.0),
                Map.entry("NPARAM", 0.0)));

        assertValues(metrics.get("shop"), Map.ofEntries(
                Map.entry("NOC", 2.0),
                Map.entry("NOC_TREE", 2.0),
                Map.entry("CE", 0.0),
                Map.entry("CA", 0.0),
                Map.entry("IF", 0.0),
                Map.entry("PACKAGE_LOC", 26.0),
                Map.entry("PACKAGE_CYCLO", 8.0)));

        assertValues(metrics.get("cxx-analysis"), Map.ofEntries(
                Map.entry("SYS_TYPES", 2.0),
                Map.entry("SYS_PACKAGES", 1.0),
                Map.entry("SYS_METHODS", 6.0),
                Map.entry("SYS_FREE_FUNCTIONS", 0.0),
                Map.entry("SYS_GLOBALS", 0.0),
                Map.entry("SYS_LOC", 26.0),
                Map.entry("SYS_NLOC", 26.0),
                Map.entry("SYS_COMPLEXITY", 8.0),
                Map.entry("SYS_AVG_COMPLEXITY", 8.0 / 6.0),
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
                Map.entry("packages", 1.0),
                Map.entry("classes", 2.0),
                Map.entry("methods", 6.0),
                Map.entry("freeFunctions", 0.0),
                Map.entry("linesOfCode", 26.0),
                Map.entry("cyclomaticComplexity", 8.0),
                Map.entry("calls", 0.0),
                Map.entry("fanOut", 0.0),
                Map.entry("classesPerPackage", 2.0),
                Map.entry("methodsPerClass", 3.0),
                Map.entry("linesPerMethod", 4.33),
                Map.entry("complexityDensity", 0.3077),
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
                "ACCESS Goods::total(1) -> Goods::price",
                "ACCESS Shop::count(0) -> Shop::closed",
                "ACCESS Shop::getOpen(0) -> Shop::open",
                "ACCESS Shop::price(2) -> Goods::count",
                "ACCESS Shop::price(2) -> Goods::price",
                "ACCESS Shop::price(2) -> Goods::weight",
                "ACCESS Shop::price(2) -> Shop::open",
                "REFER Shop::price(2) -> Goods"),
                edgesOf(relations), "the edges of the report");

        JsonNode packages = root.get("packages");
        assertEquals(1, packages.get("count").asInt(),
                "the packages of the report");
        JsonNode items = packages.get("items");
        assertEquals(1, items.size(),
                "the packages of the report");
        JsonNode item0 = items.get(0);
        assertEquals("shop", item0.get("fqn").asText(),
                "the name of the package");
        assertEquals("DIRECTORY", item0.get("kind").asText(),
                "the kind of the package");
        assertEquals(new LinkedHashSet<>(List.of(
                "Goods",
                "Shop")),
                texts(item0.get("types")),
                "the types of the package");
        assertEquals(0, item0.get("freeFunctions").size(),
                "the free functions of the package");
        assertEquals(0, item0.get("globals").size(),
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
        // The goods of the shop hand out their three attributes and they
        // have no other behaviour than one method, so they are an exposed
        // state as well as a data class.
        assertValues(qdi, Map.of(
                "total", 1.6,
                "normalizedPerKloc", 61.54,
                "totalLoc", 26.0));
        assertEquals(Map.ofEntries(
                Map.entry("DATA_CLASS", 0.4),
                Map.entry("EXPOSED_STATE", 1.2)),
                doubles(qdi.get("byFlawType")), "the flaws by type");
        assertEquals(Map.ofEntries(
                Map.entry("ENCAPSULATION", 1.6)),
                doubles(qdi.get("byDesignProperty")), "the flaws by property");
        assertEquals(Map.ofEntries(
                Map.entry("REUSABILITY", 0.4),
                Map.entry("MAINTAINABILITY", 0.64)),
                doubles(qdi.get("byQualityAttribute")), "the flaws by attribute");
    }

    @Test
    @DisplayName("the report finds the flaws that are there")
    void theReportFindsTheFlawsThatAreThere(@TempDir Path dir) throws Exception {
        JsonNode root = analyze(dir);
        JsonNode flaws = root.get("flaws");
        assertEquals(2, flaws.size(),
                "the flaws of the report");
        // The exposed state weighs more than the data class, so it comes
        // first: the goods hand out their three attributes and they have
        // no other behaviour than one method.
        JsonNode flaw = flaws.get(0);
        assertEquals("EXPOSED_STATE", flaw.get("flawId").asText(),
                "the flaw that was found");
        assertEquals("Goods", flaw.get("entity").asText(),
                "the entity of the flaw");
        assertEquals("MEDIUM", flaw.get("severity").asText(),
                "the severity of the flaw");
        assertEquals(1.2, flaw.get("score").asDouble(), 1e-9,
                "the score of the flaw");
        assertEquals(Map.ofEntries(
                Map.entry("is_interface", 0.0),
                Map.entry("is_enum", 0.0),
                Map.entry("nom", 1.0),
                Map.entry("npa", 3.0),
                Map.entry("noa", 3.0)),
                doubles(flaw.get("evidence")), "the evidence of the flaw");
        JsonNode trace = flaw.get("trace");
        assertEquals(5, trace.size(),
                "the conditions of the criterion");
        assertEquals(List.of(
                "is_interface == 0.0",
                "is_enum == 0.0",
                "noa == npa",
                "nom <= 2.0",
                "npa >= 3.0"),
                conditionsOf(trace), "the conditions of the criterion");
        for (JsonNode step : trace) {
            assertTrue(step.get("passed").asBoolean(),
                    "the condition " + step.get("condition").asText());
        }
        // The data class is the second finding of the report: the goods
        // hold three attributes and one method.
        JsonNode dataClass = flaws.get(1);
        assertEquals("DATA_CLASS", dataClass.get("flawId").asText(),
                "the flaw that was found");
        assertEquals("Goods", dataClass.get("entity").asText(),
                "the entity of the flaw");
        assertEquals("LOW", dataClass.get("severity").asText(),
                "the severity of the flaw");
        assertEquals(0.4, dataClass.get("score").asDouble(), 1e-9,
                "the score of the flaw");
        assertEquals(Map.ofEntries(
                Map.entry("wmc_sub", 1.0),
                Map.entry("noa", 3.0),
                Map.entry("nom_nonacc", 1.0)),
                doubles(dataClass.get("evidence")), "the evidence of the flaw");
        assertEquals(Map.ofEntries(
                Map.entry("DATA_CLASS", 1.0),
                Map.entry("EXPOSED_STATE", 1.0)),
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
                "--lang", "cxx",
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
