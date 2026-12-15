package io.archanalyzer.java;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The ground truth of the numbers the report carries.
 *
 * <p>The measures of the core are computed from the model, and the report
 * is written from the measures. A report that puts a number under the wrong
 * key, or under the wrong entity, is consistent and wrong at the same time,
 * and nothing in the model shows it: the model is right and the report is
 * not.
 *
 * <p>The test of this class therefore runs the command line over the small
 * sample of the frontend - the same one the ground truth of the measures
 * uses - and compares the numbers of the report with the ones that were
 * counted by hand.
 */
class JavaReportGroundTruthTest {

    private static final Path TRUTH = Path.of("src", "test", "resources", "truth");

    @Test
    @DisplayName("the report carries the numbers that were counted by hand")
    void theReportCarriesTheNumbersThatWereCountedByHand(@TempDir Path dir) throws Exception {
        Path report = dir.resolve("report.json");
        int code = run(report);
        assertEquals(0, code, "the run of the command line failed");

        JsonNode root = new ObjectMapper().readTree(report.toFile());
        JsonNode metrics = root.get("metrics");
        assertTrue(metrics != null, "the report holds no measures");

        // The shop: the numbers of the listing of the sample.
        Map<String, Double> shop = new LinkedHashMap<>();
        shop.put("NOM", 4.0);
        shop.put("NOA", 3.0);
        shop.put("NPA", 2.0);
        shop.put("NOPUBM", 4.0);
        shop.put("WMC", 6.0);
        shop.put("WMC_SUB", 5.0);
        shop.put("WOC", 6.0);
        shop.put("CYCLO", 6.0);
        shop.put("LOC", 22.0);
        shop.put("NLOC", 22.0);
        shop.put("MAX_LOC", 13.0);
        shop.put("AVG_LOC", 5.5);
        shop.put("MAX_CYCLO", 3.0);
        shop.put("AVG_CYCLO", 1.5);
        shop.put("MAX_NESTING", 2.0);
        shop.put("NSTATIC", 1.0);
        shop.put("NSTATIC_FIELDS", 1.0);
        shop.put("NOM_ACC", 1.0);
        shop.put("NOM_NONACC", 3.0);
        shop.put("TCC", 1.0 / 3.0);
        shop.put("LCC", 1.0 / 3.0);
        shop.put("CM_PAIRS", 1.0);
        shop.put("CM", 2.0);
        shop.put("NCM", 1.0);
        shop.put("LCOM", 2.0 / 3.0);
        shop.put("LCOM_H", 1.0 / 3.0);
        shop.put("ATFD_MAX", 3.0);
        shop.put("FDP_MAX", 1.0);
        shop.put("LAA_MIN", 0.25);
        shop.put("CBO", 1.0);
        shop.put("FANOUT", 1.0);
        shop.put("FANIN", 0.0);
        assertValues(metrics.get("com.example.truth.Shop"), shop);

        // The method that reads the state of the goods.
        Map<String, Double> price = new LinkedHashMap<>();
        price.put("ATFD", 3.0);
        price.put("FDP", 1.0);
        price.put("LAA", 0.25);
        assertValues(metrics.get("com.example.truth.Shop.price(2)"), price);

        // The package of the two types.
        Map<String, Double> pkg = new LinkedHashMap<>();
        pkg.put("NOC", 2.0);
        pkg.put("NOC_TREE", 2.0);
        pkg.put("CE", 0.0);
        pkg.put("CA", 0.0);
        pkg.put("IF", 0.0);
        assertValues(metrics.get("com.example.truth"), pkg);

        // The system.
        Map<String, Double> system = new LinkedHashMap<>();
        system.put("SYS_TYPES", 2.0);
        system.put("SYS_PACKAGES", 1.0);
        system.put("SYS_METHODS", 5.0);
        system.put("SYS_FREE_FUNCTIONS", 0.0);
        system.put("SYS_GLOBALS", 0.0);
        system.put("SYS_LOC", 25.0);
        system.put("SYS_NLOC", 25.0);
        system.put("SYS_COMPLEXITY", 7.0);
        system.put("SYS_AVG_COMPLEXITY", 7.0 / 5.0);
        system.put("SYS_CALLS", 0.0);
        system.put("SYS_DUPLICATION", 0.0);
        assertValues(metrics.get(root.get("system").asText()), system);

        // The completeness of the model: the sample holds nothing the model
        // missed.
        JsonNode completeness = root.get("modelCompleteness");
        assertEquals(0, completeness.get("unresolvedReferences").asInt(),
                "the references that were not found");
        assertEquals(1.0, completeness.get("resolutionRatio").asDouble(), 1e-9,
                "the share of the resolved references");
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

    /**
     * Runs the command line over the sample and writes the report.
     *
     * <p>The command line is run in a process of its own, because it is the
     * way a user runs it and because it is the only way to reach the entry
     * point from outside of the package of the command line.
     */
    private static int run(Path report) throws IOException, InterruptedException {
        String runtime = Path.of(System.getProperty("java.home"), "bin", "java").toString();
        String classpath = System.getProperty("java.class.path");
        ProcessBuilder builder = new ProcessBuilder(runtime, "-cp", classpath,
                "io.archanalyzer.core.cli.Main", "analyze",
                "-s", TRUTH.toAbsolutePath().toString(),
                "--lang", "java",
                "-o", report.toAbsolutePath().toString());
        builder.redirectErrorStream(true);
        Process process = builder.start();
        String output = new String(process.getInputStream().readAllBytes(),
                java.nio.charset.StandardCharsets.UTF_8);
        int code = process.waitFor();
        if (code != 0) {
            System.out.println(output);
        }
        assertTrue(Files.exists(report), "the command line wrote no report");
        return code;
    }
}
