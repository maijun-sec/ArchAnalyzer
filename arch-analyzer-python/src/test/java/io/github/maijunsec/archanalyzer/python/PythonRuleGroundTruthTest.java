package io.github.maijunsec.archanalyzer.python;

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
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The ground truth of the findings of the Python frontend.
 *
 * <p>The measures are checked against the truth elsewhere; this class asks
 * the question that comes after it: does a criterion of the rule set of
 * Python fire when it should, and does it stay quiet when it should?
 * A rule set that is quietly wrong in one direction - a criterion that never
 * fires, or one that always fires - is the failure that a reader of a
 * report cannot see, because the report looks perfectly well formed either
 * way.
 *
 * <p>Every sample under {@code prules/} holds one kind of code, and the
 * comment of every file writes down the numbers the criterion of the rule
 * is read from. The test runs the command line over each of the seven groups
 * and compares the findings of the report with the ones that were counted
 * by hand: the rule, the entity, the level, the score and the evidence.
 * The set is compared and not only the list of the rules, so that a
 * criterion that starts firing where it should not shows up here as well.
 *
 * <p>The samples are the ones of TypeScript and of JavaScript, written in
 * Python, so that the three dialects can be compared rule by rule. The
 * findings are not all the ones the same code produces in the other two
 * languages, and the differences are the reason why they are written down
 * here:
 *
 * <ul>
 *   <li>the criterion of the long parameter list is one step tighter: five
 *       parameters are already a long list in Python, so the seventeen
 *       members of the god class and the client of it are reported as
 *       well;</li>
 *   <li>the criterion of the long method and the one of the deep nesting
 *       are one step tighter as well: Python writes one statement per
 *       line, and its indentation makes three levels of nesting already
 *       hard to read;</li>
 *   <li>the criterion of the underutilized abstraction looks at the
 *       abstract classes and not at the interfaces, because Python has no
 *       interface at all: a class is abstract when one of its methods is
 *       decorated as abstract;</li>
 *   <li>the criterion of the data class looks at the state and at the
 *       behaviour, because Python has no getters and setters: a class
 *       that carries attributes and a constructor is a data class, and the
 *       bag of the envy sample and the three types of the intensive sample
 *       are therefore reported;</li>
 *   <li>the types of Python are inferred, so every parameter of the samples
 *       that has to be known carries its annotation - a parameter without
 *       one would be an unknown object and would count as no reference at
 *       all;</li>
 *   <li>the duplication is counted in the lines of the members, and the
 *       documentation of a member is a line of code in Python: the block
 *       that the two siblings write is therefore twelve lines long and not
 *       eleven.</li>
 * </ul>
 */
class PythonRuleGroundTruthTest {

    private static final Path RULES = Path.of("src", "test", "resources", "prules");

    @Test
    @DisplayName("the rules of the simple kinds fire on their own samples")
    void theRulesOfTheSimpleKindsFireOnTheirOwnSamples(@TempDir Path dir) throws Exception {
        assertFindings(dir.resolve("simple.json"), RULES.resolve("simple"), List.of(
                finding("DATA_MODULE", "exposed", "MEDIUM", 1.6, "package_attributes", 12.0, "package_methods", 0.0),
                finding("EXPOSED_STATE", "exposed.Exposed", "HIGH", 3.6,
                        "is_enum", 0.0, "nom", 0.0, "is_interface", 0.0, "noa", 12.0,
                        "npa", 12.0),
                // The two packages of the sample write the same block, so
                // the copy that crosses the packages is the external
                // duplication of the inFusion documentation.
                finding("SIGNIFICANT_EXTERNAL_DUPLICATION", "dup",
                        "MEDIUM", 1.6, "dup_lines_package", 10.0),
                finding("SIGNIFICANT_EXTERNAL_DUPLICATION", "sibling",
                        "MEDIUM", 1.6, "dup_lines_package", 10.0),
                finding("SIGNIFICANT_INTERNAL_DUPLICATION", "dup.CopyPaste",
                        "MEDIUM", 1.6, "dup_lines_local", 10.0),
                finding("DUPLICATED_CODE", "dup.CopyPaste", "MEDIUM", 1.8,
                        "dup_lines", 10.0, "dup_ratio", 0.625),
                finding("DUPLICATED_CODE", "sibling.SiblingOne", "MEDIUM", 2.16,
                        "dup_lines", 12.0, "dup_ratio", 1.0),
                finding("DUPLICATED_CODE", "sibling.SiblingTwo", "MEDIUM", 2.16,
                        "dup_lines", 12.0, "dup_ratio", 1.0),
                finding("SHOTGUN_SURGERY", "shotgun.Shared", "MEDIUM", 1.8,
                        "shared_attributes", 2.0, "noa", 3.0),
                finding("DATA_CLUMPS", "clump.ClumpCarrier", "MEDIUM", 1.6,
                        "clump_params", 2.0),
                finding("DATA_CLUMPS", "clump.ClumpSourceOne", "MEDIUM", 1.6,
                        "clump_params", 2.0),
                finding("DATA_CLUMPS", "clump.ClumpSourceTwo", "MEDIUM", 1.6,
                        "clump_params", 2.0),
                finding("DATA_CLUMPS", "clump.ClumpSourceThree", "MEDIUM", 1.6,
                        "clump_params", 2.0),
                finding("DIVERGENT_CHANGE", "diverge.DivergeTarget", "MEDIUM", 1.6,
                        "client_classes", 5.0, "nom", 8.0),
                finding("SIGNIFICANT_SIBLING_DUPLICATION", "sibling.SiblingOne",
                        "MEDIUM", 1.92, "dup_lines_sibling", 12.0),
                finding("SIGNIFICANT_SIBLING_DUPLICATION", "sibling.SiblingTwo",
                        "MEDIUM", 1.92, "dup_lines_sibling", 12.0),
                finding("DATA_CLASS", "exposed.Exposed", "LOW", 0.8, "noa", 12.0, "nom_nonacc", 0.0, "wmc_sub", 0.0),
                finding("DATA_CLASS", "data.DataCarrier", "LOW", 0.4,
                        "noa", 3.0, "nom_nonacc", 2.0, "wmc_sub", 2.0),
                finding("DATA_CLASS", "shotgun.Shared", "LOW", 0.4,
                        "noa", 3.0, "nom_nonacc", 1.0, "wmc_sub", 1.0),
                finding("MIDDLE_MAN", "middleman.Forwarder", "LOW", 0.8,
                        "nom", 2.0, "delegations", 2.0),
                finding("SPECULATIVE_GENERALITY", "speculative.Speculative", "LOW", 0.64,
                        "nom", 8.0, "unused_members", 8.0),
                finding("UNDERUTILIZED_INTERFACE", "iface.Lonely", "LOW", 0.3,
                        "fanin", 0.0, "is_abstract", 1.0, "nom", 1.0),
                finding("UNNECESSARY_COUPLING", "imports.ImportHolder", "LOW", 0.3,
                        "unused_imports", 1.0),
                finding("UTILITY_CLASS", "utility.Helpers", "LOW", 0.3,
                        "nom", 3.0, "nstatic", 3.0, "noa", 0.0)));
    }

    @Test
    @DisplayName("the rules of the hierarchies fire on their own samples")
    void theRulesOfTheHierarchiesFireOnTheirOwnSamples(@TempDir Path dir) throws Exception {
        assertFindings(dir.resolve("hierarchy.json"), RULES.resolve("hierarchy"), List.of(
                finding("REFUSED_BEQUEST", "refused.Refuser", "MEDIUM", 3.6,
                        "ancestors", 1.0, "inherited_members", 2.0,
                        "inherited_refused", 2.0),
                finding("REFUSED_BEQUEST", "refused.MethodRefuser", "MEDIUM", 3.6,
                        "ancestors", 1.0, "inherited_members", 1.0,
                        "inherited_refused", 1.0),
                finding("DISTORTED_HIERARCHY", "deep.Level6", "MEDIUM", 1.4,
                        "dit", 7.0, "ndd", 1.0),
                finding("DISTORTED_HIERARCHY", "deep.Level7", "MEDIUM", 1.6,
                        "dit", 8.0, "ndd", 0.0),
                finding("TRADITION_BREAKER", "tradition.Child", "LOW", 0.4,
                        "nnew", 0.0, "noo_superclass", 1.0)));
    }

    @Test
    @DisplayName("the rules of the members fire on their own samples")
    void theRulesOfTheMembersFireOnTheirOwnSamples(@TempDir Path dir) throws Exception {
        assertFindings(dir.resolve("method.json"), RULES.resolve("method"), List.of(
                finding("EXPOSED_STATE", "envy.Bag", "MEDIUM", 1.2, "is_interface", 0.0, "is_enum", 0.0, "nom", 1.0, "npa", 6.0, "noa", 6.0),
                finding("BLOB_OPERATION", "complex.ComplexOne.complex(1)",
                        "MEDIUM", 3.2, "cyclo", 22.0, "loc", 46.0),
                finding("MESSAGE_CHAINS", "chains.Chained.length(0)", "HIGH", 3.36,
                        "chain_length", 7.0),
                finding("FEATURE_ENVY", "envy.Envious.total(1)", "MEDIUM", 2.4,
                        "atfd", 6.0, "fdp", 1.0, "laa", 0.0),
                finding("INTENSIVE_COUPLING", "intensive.Intensive.total(3)",
                        "MEDIUM", 1.92, "external_calls", 12.0, "external_types", 3.0),
                finding("DEEP_NESTING", "nesting.DeeplyNested.nested(1)", "MEDIUM", 1.87,
                        "max_nesting", 4.0),
                finding("COMPLEX_METHOD", "complex.ComplexOne.complex(1)", "LOW", 0.44,
                        "cyclo", 22.0),
                finding("DATA_CLASS", "envy.Bag", "LOW", 0.8,
                        "noa", 6.0, "nom_nonacc", 1.0, "wmc_sub", 1.0),
                finding("LONG_METHOD", "lengthy.LongOne.long_method(1)", "LOW", 0.54,
                        "loc", 94.0),
                finding("LONG_PARAMETER_LIST", "params.ManyParameters.combine(6)",
                        "LOW", 0.6, "nparam", 6.0)));
    }

    @Test
    @DisplayName("the rules of the coupling fire on their own samples")
    void theRulesOfTheCouplingFireOnTheirOwnSamples(@TempDir Path dir) throws Exception {
        List<Map<String, Object>> expected = new ArrayList<>();
        expected.add(finding("SIGNIFICANT_INTERNAL_DUPLICATION", "god.GodClass",
                "HIGH", 4.8, "dup_lines_local", 221.0));
        // The package of the capsules holds five concrete types that one
        // package depends on, so it breaks the stable abstraction principle:
        // Python has no abstract class that could hold the promise.
        expected.add(finding("SAP_BREAKER", "capsules", "HIGH", 6.0,
                "a", 0.0, "ca", 1.0, "ce", 0.0, "if", 0.0));
        // The seventeen members of the god class read ten attributes of five
        // capsules and nothing of their own class, so every one of them is
        // a feature envy as well.
        for (int index = 1; index <= 17; index++) {
            expected.add(finding("FEATURE_ENVY",
                    "god.GodClass.member" + index + "(5)", "MEDIUM", 4.0,
                    "atfd", 10.0, "fdp", 5.0, "laa", 0.0));
        }
        expected.add(finding("GOD_CLASS", "god.GodClass", "MEDIUM", 4.0,
                "afd", 10.0, "atfd_max", 10.0, "tcc", 0.0, "wmc", 68.0));
        expected.add(finding("GOD_CLASS_INFUSION", "god.GodClass", "MEDIUM", 3.33,
                "cpfd", 5.0, "tcc", 0.0, "woc", 68.0));
        expected.add(finding("SCHIZOPHRENIC_CLASS", "schizo.Schizophrenic",
                "MEDIUM", 3.2, "tcc", 0.0, "nif", 2.0, "client_classes", 3.0));

        expected.add(finding("EXCESSIVE_COUPLING", "excessive.Excessive", "MEDIUM", 1.54,
                "cbo", 22.0));
        // The threshold of the long parameter list is one step tighter in
        // Python: five parameters are already a long list, so the members
        // of the god class and the client of it are reported here and not in
        // TypeScript.
        for (int index = 1; index <= 17; index++) {
            expected.add(finding("LONG_PARAMETER_LIST",
                    "god.GodClass.member" + index + "(5)", "LOW", 0.5,
                    "nparam", 5.0));
        }
        expected.add(finding("LONG_PARAMETER_LIST", "god.GodClient.use(5)",
                "LOW", 0.5, "nparam", 5.0));
        expected.add(finding("MIDDLE_MAN", "excessive.Excessive", "LOW", 0.8,
                "delegations", 21.0, "nom", 21.0));
        expected.add(finding("MIDDLE_MAN", "schizo.Schizophrenic", "LOW", 0.8,
                "delegations", 13.0, "nom", 13.0));
        // The client of the god class calls thirteen of its members and the
        // client of the excessive class calls seventeen of them: both make
        // many calls that concentrate in one type, so both are intensive
        // couplings.
        expected.add(finding("INTENSIVE_COUPLING", "excessive.ExcessiveClient.use(0)", "MEDIUM", 2.72,
                "external_calls", 17.0, "external_types", 1.0));
        expected.add(finding("INTENSIVE_COUPLING", "god.GodClient.use(5)", "MEDIUM", 2.08,
                "external_calls", 13.0, "external_types", 1.0));
        assertFindings(dir.resolve("coupling.json"), RULES.resolve("coupling"), expected);
    }

    @Test
    @DisplayName("the rules of the packages fire on their own samples")
    void theRulesOfThePackagesFireOnTheirOwnSamples(@TempDir Path dir) throws Exception {
        assertFindings(dir.resolve("packages.json"), RULES.resolve("packages"), List.of(
                finding("SAP_BREAKER", "p1", "HIGH", 6.0,
                        "a", 0.0, "ca", 1.0, "ce", 0.0, "if", 0.0),
                finding("SAP_BREAKER", "p2", "HIGH", 6.0,
                        "a", 0.0, "ca", 1.0, "ce", 0.0, "if", 0.0),
                finding("SAP_BREAKER", "stable", "HIGH", 6.0,
                        "a", 0.0, "ca", 3.0, "ce", 1.0, "if", 0.25),
                finding("SAP_BREAKER", "unstable", "MEDIUM", 2.22,
                        "a", 0.0, "ca", 1.0, "ce", 2.0, "if", 2.0 / 3.0),
                finding("UNSTABLE_DEPENDENCIES", "stable", "HIGH", 2.44,
                        "ca", 3.0, "ce", 1.0, "if", 0.25, "max_dep_if", 2.0 / 3.0),
                finding("MIDDLE_MAN", "unstable.Unstable", "LOW", 0.8,
                        "delegations", 2.0, "nom", 2.0)));
    }

    @Test
    @DisplayName("the schizophrenic module fires on its own sample")
    void theSchizophrenicModuleFiresOnItsOwnSample(@TempDir Path dir) throws Exception {
        // The sample holds eleven packages: five of them use the module and
        // the module uses five of them, so ca = 5 and ce = 5 and the
        // criterion of the schizophrenic module holds. The value is exactly
        // the threshold, so the degree of the finding is zero and the score is
        // the score of the band (2.0) times the weight of the rule (0.8).
        assertFindings(dir.resolve("split.json"), RULES.resolve("split"), List.of(
                finding("SCHIZOPHRENIC_MODULE", "center", "MEDIUM", 1.6,
                        "ca", 5.0, "ce", 5.0)));
    }

    @Test
    @DisplayName("the rule of the global data fires on its own sample")
    void theRuleOfTheGlobalDataFiresOnItsOwnSample(@TempDir Path dir) throws Exception {
        // The package of the global variable holds no type of its own and
        // one package depends on it, so it is neither abstract nor stable:
        // the criterion of the stable abstraction principle holds for it as
        // well.
        assertFindings(dir.resolve("globals.json"), RULES.resolve("globals"), List.of(
                finding("SAP_BREAKER", "source", "HIGH", 6.0,
                        "a", 0.0, "ca", 1.0, "ce", 0.0, "if", 0.0),
                finding("GLOBAL_DATA_ACCESS", "reader.Reader", "MEDIUM", 0.8,
                        "cross_package_global_accesses", 1.0)));
    }

    @Test
    @DisplayName("the rule of the architecture fires on a cycle of two packages")
    void theRuleOfTheArchitectureFiresOnACycleOfTwoPackages(@TempDir Path dir) throws Exception {
        JsonNode root = report(dir.resolve("architecture.json"),
                RULES.resolve("architecture"));
        JsonNode flaws = root.get("flaws");

        // The finding set: the cycle itself, and the two package rules
        // that fire on the same two packages - the packages of a cycle
        // depend on each other, so neither of them is stable, and neither
        // of them is abstract.
        TreeSet<String> wanted = new TreeSet<>(List.of(
                "CYCLIC_DEPENDENCIES ",
                "SAP_BREAKER left",
                "SAP_BREAKER right",
                "UNSTABLE_DEPENDENCIES left",
                "UNSTABLE_DEPENDENCIES right"));
        TreeSet<String> actual = new TreeSet<>();
        for (JsonNode flaw : flaws) {
            actual.add(flaw.get("flawId").asText() + " " + entity(flaw));
        }
        assertEquals(wanted, actual, "the findings of the report");

        // The cycle: two packages, and the break point is one of them.
        JsonNode cycle = flaw(flaws, "CYCLIC_DEPENDENCIES");
        assertEquals("HIGH", cycle.get("severity").asText());
        assertEquals(3.2, cycle.get("score").asDouble(), 1e-9);
        assertEquals(2.0, cycle.get("evidence").get("cycleSize").asDouble(), 1e-9);
        TreeSet<String> members = new TreeSet<>();
        cycle.get("evidence").get("cycleMembers")
                .forEach(node -> members.add(node.asText()));
        assertEquals(new TreeSet<>(List.of("left", "right")), members);
        String breakPoint = cycle.get("evidence").get("suggestedBreakPoint").asText();
        assertTrue(members.contains(breakPoint),
                "the break point is one of the packages of the cycle");

        // The edge that closes the cycle is named, and the origin of the edge
        // as well: that is the drill-down to the cause that inFusion asks for.
        String closingEdge = cycle.get("evidence").get("closingEdge").asText();
        String[] ends = closingEdge.split(" -> ");
        assertEquals(2, ends.length, "the edge that closes the cycle has two ends");
        assertTrue(members.contains(ends[0]) && members.contains(ends[1]),
                "the two ends of the edge that closes the cycle are the packages of the cycle");
        JsonNode origins = cycle.get("evidence").get("closingEdgeOrigins");
        assertTrue(origins.isArray() && origins.size() > 0,
                "the edge that closes the cycle has an origin");
        boolean originInPackage = false;
        for (JsonNode origin : origins) {
            if (holdsEntity(root, ends[0], origin.asText())) {
                originInPackage = true;
            }
        }
        assertTrue(originInPackage,
                "the origin of the edge is an entity of the package the edge starts at");

        // The package that breaks the stable abstraction: it is not
        // abstract, it depends on one package and one package depends on
        // it, so its instability is one divided by two.
        JsonNode sap = flaw(flaws, "SAP_BREAKER", "left");
        assertEquals("MEDIUM", sap.get("severity").asText());
        assertEquals(3.33, sap.get("score").asDouble(), 1e-9);
        assertEquals(0.0, sap.get("evidence").get("a").asDouble(), 1e-9);
        assertEquals(1.0, sap.get("evidence").get("ca").asDouble(), 1e-9);
        assertEquals(1.0, sap.get("evidence").get("ce").asDouble(), 1e-9);
        assertEquals(0.5, sap.get("evidence").get("if").asDouble(), 1e-9);

        // The package that breaks the stable dependency: it depends on a
        // package that is just as unstable as it is.
        JsonNode unstable = flaw(flaws, "UNSTABLE_DEPENDENCIES", "left");
        assertEquals("MEDIUM", unstable.get("severity").asText());
        assertEquals(1.0, unstable.get("score").asDouble(), 1e-9);
        assertEquals(0.5, unstable.get("evidence").get("max_dep_if").asDouble(), 1e-9);
    }

    @Test
    @DisplayName("the blob class rule fires on a class of more than a thousand lines")
    void theBlobClassRuleFiresOnABigClass(@TempDir Path dir) throws Exception {
        Path source = dir.resolve("blob");
        Files.createDirectories(source);
        // A hundred members of twelve lines each: the class holds more
        // than a thousand lines and its complexity is five hundred.
        StringBuilder text = new StringBuilder();
        text.append("class Blob:\n");
        text.append("    \"\"\"The big class.\"\"\"\n");
        for (int index = 0; index < 100; index++) {
            text.append("\n    def member").append(index).append("(self, value: int) -> int:\n");
            text.append("        \"\"\"The member number ").append(index).append(".\"\"\"\n");
            text.append("        result = value\n");
            for (int step = 0; step < 4; step++) {
                text.append("        if result > ").append(step).append(":\n");
                text.append("            result = result + 1\n");
            }
            text.append("        return result\n");
        }
        Files.writeString(source.resolve("Blob.py"), text.toString());

        assertFindings(dir.resolve("blob.json"), source, List.of(
                finding("BLOB_MODULE", "_root", "MEDIUM", 2.8, "package_loc", 1200.0, "package_cyclo", 500.0),
                finding("GOD_MODULE", "_root", "MEDIUM", 2.13, "package_cyclo", 500.0),
                finding("SIGNIFICANT_INTERNAL_DUPLICATION", "_root.Blob",
                        "HIGH", 4.8, "dup_lines_local", 1200.0),
                finding("BLOB_CLASS", "_root.Blob", "MEDIUM", 2.8, "loc", 1200.0, "cyclo", 500.0),
                finding("SPECULATIVE_GENERALITY", "_root.Blob", "LOW", 0.8,
                        "nom", 100.0, "unused_members", 100.0)));
    }

    /**
     * Runs the command line over the sample and compares the findings of the
     * report with the ones that were counted by hand.
     */
    private static void assertFindings(Path report, Path source,
                                       List<Map<String, Object>> expected)
            throws IOException, InterruptedException {
        JsonNode root = report(report, source);
        JsonNode flaws = root.get("flaws");

        TreeSet<String> wanted = new TreeSet<>();
        for (Map<String, Object> finding : expected) {
            wanted.add(finding.get("id") + " " + finding.get("entity"));
        }
        TreeSet<String> actual = new TreeSet<>();
        for (JsonNode flaw : flaws) {
            actual.add(flaw.get("flawId").asText() + " " + entity(flaw));
        }
        assertEquals(wanted, actual, "the findings of the report");

        for (JsonNode flaw : flaws) {
            String key = flaw.get("flawId").asText() + " " + entity(flaw);
            Map<String, Object> finding = expected.stream()
                    .filter(candidate -> key.equals(candidate.get("id") + " "
                            + candidate.get("entity")))
                    .findFirst()
                    .orElseThrow(() -> new AssertionError("no truth for " + key));
            assertEquals(finding.get("severity"), flaw.get("severity").asText(),
                    "the level of " + key);
            assertEquals((Double) finding.get("score"), flaw.get("score").asDouble(), 1e-9,
                    "the score of " + key);
            Map<String, Double> evidence = new LinkedHashMap<>();
            flaw.get("evidence").fields().forEachRemaining(entry ->
                    evidence.put(entry.getKey(), entry.getValue().asDouble()));
            assertEquals(finding.get("evidence"), evidence, "the evidence of " + key);
        }
    }

    /** Runs the command line over the sample and returns the report. */
    private static JsonNode report(Path report, Path source)
            throws IOException, InterruptedException {
        run(source, report);
        JsonNode root = new ObjectMapper().readTree(report.toFile());
        assertTrue(root.get("flaws") != null, "the report holds no findings");
        return root;
    }

    /**
     * Whether the package of the report holds the entity.
     *
     * <p>The entity is the type itself or one of its members: the name of a
     * member begins with the name of its type. The name of a type does not
     * begin with the name of its package in every language - in C/C++ the
     * package is the directory of the file that names the type - so the
     * report is asked, and not the naming convention.
     */
    private static boolean holdsEntity(JsonNode root, String packageFqn, String entityFqn) {
        for (JsonNode pkg : root.get("packages").get("items")) {
            if (!packageFqn.equals(pkg.get("fqn").asText())) {
                continue;
            }
            for (JsonNode type : pkg.get("types")) {
                String typeFqn = type.asText();
                if (entityFqn.equals(typeFqn)) {
                    return true;
                }
                if (entityFqn.length() > typeFqn.length() && entityFqn.startsWith(typeFqn)) {
                    char next = entityFqn.charAt(typeFqn.length());
                    if (!Character.isLetterOrDigit(next) && next != '_') {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /** The entity of a finding; a finding of the architecture layer has none. */
    private static String entity(JsonNode flaw) {
        JsonNode value = flaw.get("entity");
        return value == null || value.isNull() ? "" : value.asText();
    }

    /** The finding of the report with the given rule and entity. */
    private static JsonNode flaw(JsonNode flaws, String id, String entity) {
        for (JsonNode flaw : flaws) {
            if (flaw.get("flawId").asText().equals(id) && entity(flaw).equals(entity)) {
                return flaw;
            }
        }
        throw new AssertionError("the report holds no finding " + id + " " + entity);
    }

    /** The finding of the report with the given rule; it has no entity. */
    private static JsonNode flaw(JsonNode flaws, String id) {
        return flaw(flaws, id, "");
    }

    /** The truth of one finding: the rule, the entity, the level, the score and the evidence. */
    private static Map<String, Object> finding(String id, String entity, String severity,
                                                double score, Object... evidence) {
        Map<String, Object> finding = new LinkedHashMap<>();
        finding.put("id", id);
        finding.put("entity", entity);
        finding.put("severity", severity);
        finding.put("score", score);
        Map<String, Double> values = new LinkedHashMap<>();
        for (int index = 0; index < evidence.length; index += 2) {
            values.put((String) evidence[index], (Double) evidence[index + 1]);
        }
        finding.put("evidence", values);
        return finding;
    }

    /**
     * Runs the command line over the sample and writes the report.
     *
     * <p>The command line is run in a process of its own, because it is the
     * way a user runs it and because it is the only way to reach the entry
     * point from outside of the package of the command line.
     */
    private static void run(Path source, Path report) throws IOException, InterruptedException {
        String runtime = Path.of(System.getProperty("java.home"), "bin", "java").toString();
        String classpath = System.getProperty("java.class.path");
        ProcessBuilder builder = new ProcessBuilder(runtime, "-cp", classpath,
                "io.github.maijunsec.archanalyzer.core.cli.Main", "analyze",
                "-s", source.toAbsolutePath().toString(),
                "--lang", "python",
                "-o", report.toAbsolutePath().toString());
        builder.redirectErrorStream(true);
        Process process = builder.start();
        String output = new String(process.getInputStream().readAllBytes(),
                StandardCharsets.UTF_8);
        int code = process.waitFor();
        assertEquals(0, code, "the run of the command line failed: " + output);
        assertTrue(Files.exists(report), "the command line wrote no report");
    }
}
