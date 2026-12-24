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
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The ground truth of the findings: every rule, on a sample of its own.
 *
 * <p>The measures are checked against the truth elsewhere; this class asks
 * the question that comes after it: does a criterion of the rule set of
 * Kotlin fire when it should, and does it stay quiet when it should? A rule
 * set that is quietly wrong in one direction - a criterion that never fires,
 * or one that always fires - is the failure that a reader of a report cannot
 * see, because the report looks perfectly well formed either way.
 *
 * <p>Every sample under {@code krules/} holds one kind of code, and the
 * comment of every file writes down the numbers the criterion of the rule is
 * read from. The test runs the command line over each of the seven groups and
 * compares the findings of the report with the ones that were counted by
 * hand: the rule, the entity, the level, the score and the evidence. The set
 * is compared and not only the list of the rules, so that a criterion that
 * starts firing where it should not shows up here as well.
 *
 * <p>The samples are the ones of Java, of TypeScript, of JavaScript, of
 * Python and of C and C++, written in Kotlin, so that the dialects can be
 * compared rule by rule. The rule set of Kotlin differs from the one of the
 * core in **four** places, and the findings are not all the ones the same
 * code produces in the other languages; the three differences that show up
 * in the findings are the reason why they are written down here:
 *
 * <ul>
 *   <li>the criterion of the long parameter list is one step tighter:
 *       {@code nparam > 4}, so the seventeen members of the god class and the
 *       client of it are reported and are not reported in TypeScript;</li>
 *   <li>the criterion of the god class asks for three attributes of foreign
 *       data instead of five, so a class that the core would not report is
 *       reported here;</li>
 *   <li>the criterion of the data class asks for three accessors instead of
 *       four, and the compiler writes the accessor of a property, so a class
 *       of three attributes is a data class in Kotlin and is not one in
 *       TypeScript.</li>
 * </ul>
 *
 * <p>The fourth place is the band of the data class, which asks for eight
 * attributes and six accessors instead of ten and eight; no sample of the
 * rule layer reaches it, so it shows up in no finding.
 *
 * <p>Four more facts of the language show up in the findings, and they are
 * written down as well:
 *
 * <ul>
 *   <li>the chain of calls is built of the calls alone, for the reading of a
 *       property is not a call: the chain of the sample is 6 and is 7 in
 *       TypeScript, and the level stays MEDIUM where the one of TypeScript
 *       goes to HIGH;</li>
 *   <li>the compiler writes a constructor for every class, and the
 *       constructor is a member: a class with one forwarding method has two
 *       members and is a middle man;</li>
 *   <li>the members of a companion object belong to the companion object and
 *       not to the class that holds it, so the utility class of the samples
 *       is reported on the companion;</li>
 *   <li>the constructor that the language writes is a call like any other,
 *       so a member that builds a type of another package calls two methods
 *       and is no pure delegation.</li>
 * </ul>
 *
 * <p>The packages of Kotlin are the directories of the source, and the root
 * of the analysis is called {@code _root}.
 * <p>The blob operation has a sample of its own as well: a method that is
 * forty-five lines long and that decides twelve times - long and complicated at
 * the same time, and over the limit of the long method and of the complex
 * method neither of them.
 */
class KotlinRuleGroundTruthTest {

    private static final Path RULES = Path.of("src", "test", "resources", "krules");

    @Test
    @DisplayName("the rules of the simple kinds fire on their own samples")
    void theRulesOfTheSimpleKindsFireOnTheirOwnSamples(@TempDir Path dir) throws Exception {
        assertFindings(dir.resolve("simple.json"), RULES.resolve("simple"), List.of(
                finding("EXPOSED_STATE", "exposed.Exposed", "HIGH", 3.6,
                        "nom_nonacc", 1.0, "is_interface", 0.0, "is_enum", 0.0,
                        "npa", 12.0, "noa", 12.0),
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
                finding("DUPLICATED_CODE", "sibling.SiblingOne", "MEDIUM", 1.98,
                        "dup_lines", 11.0, "dup_ratio", 11.0 / 12.0),
                finding("DUPLICATED_CODE", "sibling.SiblingTwo", "MEDIUM", 1.98,
                        "dup_lines", 11.0, "dup_ratio", 11.0 / 12.0),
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
                finding("DIVERGENT_CHANGE", "diverge.DivergeTarget", "MEDIUM", 1.8,
                        "client_classes", 5.0, "nom", 9.0),
                finding("SIGNIFICANT_SIBLING_DUPLICATION", "sibling.SiblingOne",
                        "MEDIUM", 1.76, "dup_lines_sibling", 11.0),
                finding("SIGNIFICANT_SIBLING_DUPLICATION", "sibling.SiblingTwo",
                        "MEDIUM", 1.76, "dup_lines_sibling", 11.0),
                // The compiler writes the accessor of a property, so three
                // attributes are three accessors and the carrier is a data
                // class.
                finding("DATA_CLASS", "exposed.Exposed", "MEDIUM", 1.6,
                        "nom_acc", 12.0, "noa", 12.0, "nom_nonacc", 1.0, "wmc_sub", 1.0),
                finding("DATA_CLASS", "data.DataCarrier", "LOW", 0.4,
                        "nom_acc", 3.0, "nom_nonacc", 2.0, "noa", 3.0, "wmc_sub", 2.0),
                finding("DATA_CLASS", "shotgun.Shared", "LOW", 0.4,
                        "nom_acc", 3.0, "nom_nonacc", 1.0, "noa", 3.0, "wmc_sub", 1.0),
                // The compiler writes a constructor for every class, so a
                // client with one forwarding method has two members.
                finding("MIDDLE_MAN", "diverge.Client1", "LOW", 0.4,
                        "delegations", 1.0, "nom", 2.0),
                finding("MIDDLE_MAN", "diverge.Client2", "LOW", 0.4,
                        "delegations", 1.0, "nom", 2.0),
                finding("MIDDLE_MAN", "diverge.Client3", "LOW", 0.4,
                        "delegations", 1.0, "nom", 2.0),
                finding("MIDDLE_MAN", "diverge.Client4", "LOW", 0.4,
                        "delegations", 1.0, "nom", 2.0),
                finding("MIDDLE_MAN", "diverge.Client5", "LOW", 0.4,
                        "delegations", 1.0, "nom", 2.0),
                finding("MIDDLE_MAN", "middleman.Forwarder", "LOW", 0.6,
                        "delegations", 2.0, "nom", 3.0),
                finding("SPECULATIVE_GENERALITY", "speculative.Speculative", "LOW", 0.64,
                        "nom", 9.0, "unused_members", 8.0),
                finding("UNDERUTILIZED_INTERFACE", "iface.Lonely", "LOW", 0.3,
                        "is_interface", 1.0, "fanin", 0.0, "nom", 1.0),
                finding("UNNECESSARY_COUPLING", "imports.ImportHolder", "LOW", 0.3,
                        "unused_imports", 1.0),
                // The members of a companion object belong to the companion
                // object and not to the class that holds it.
                finding("UTILITY_CLASS", "utility.Helpers.Companion", "LOW", 0.3,
                        "nom", 3.0, "nstatic", 3.0, "noa", 0.0)));
    }

    @Test
    @DisplayName("the rules of the hierarchies fire on their own samples")
    void theRulesOfTheHierarchiesFireOnTheirOwnSamples(@TempDir Path dir) throws Exception {
        assertFindings(dir.resolve("hierarchy.json"), RULES.resolve("hierarchy"), List.of(
                finding("REFUSED_BEQUEST", "refused.Refuser", "MEDIUM", 3.6,
                        "ancestors", 1.0, "inherited_members", 3.0,
                        "inherited_refused", 3.0),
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
                finding("EXPOSED_STATE", "envy.Bag", "MEDIUM", 2.0 * (1.0 + 1.0 / 5.0) * 0.6,
                        "nom_nonacc", 1.0, "is_interface", 0.0, "is_enum", 0.0,
                        "npa", 6.0, "noa", 6.0),
                // The chain is built of the calls alone, so the reading of the
                // property is not a link of it and the chain is 6 and not 7.
                finding("MESSAGE_CHAINS", "chains.Chained.length(0)", "MEDIUM", 1.92,
                        "chain_length", 6.0),
                finding("FEATURE_ENVY", "envy.Envious.total(1)", "MEDIUM", 2.4,
                        "atfd", 6.0, "fdp", 1.0, "laa", 0.0),
                finding("INTENSIVE_COUPLING", "intensive.Intensive.total(3)",
                        "MEDIUM", 1.92, "external_calls", 12.0, "external_types", 3.0),
                finding("BLOB_OPERATION", "blob.Blob.blob(1)",
                        "MEDIUM", 1.92, "cyclo", 12.0, "loc", 45.0),
                finding("DEEP_NESTING", "nesting.DeeplyNested.nested(1)", "MEDIUM", 1.4,
                        "max_nesting", 4.0),
                finding("COMPLEX_METHOD", "complex.ComplexOne.complex(1)", "LOW", 0.44,
                        "cyclo", 22.0),
                // The attributes of the bag and of the three types of the
                // intensive sample have their accessor written by the
                // compiler, so they are data classes.
                finding("DATA_CLASS", "envy.Bag", "LOW", 0.8,
                        "noa", 6.0, "nom_acc", 6.0, "nom_nonacc", 1.0, "wmc_sub", 1.0),
                finding("LONG_METHOD", "lengthy.LongOne.longMethod(1)", "LOW", 0.47,
                        "loc", 94.0),
                finding("LONG_PARAMETER_LIST", "params.ManyParameters.combine(6)",
                        "LOW", 0.6, "nparam", 6.0)));
    }

    @Test
    @DisplayName("the rules of the coupling fire on their own samples")
    void theRulesOfTheCouplingFireOnTheirOwnSamples(@TempDir Path dir) throws Exception {
        List<Map<String, Object>> expected = new ArrayList<>();
        expected.add(finding("SIGNIFICANT_INTERNAL_DUPLICATION", "god.GodClass",
                "HIGH", 4.8, "dup_lines_local", 255.0));
        // The seventeen members of the god class read ten attributes of five
        // capsules and nothing of their own class, so every one of them is
        // a feature envy as well.
        for (int index = 1; index <= 17; index++) {
            expected.add(finding("FEATURE_ENVY",
                    "god.GodClass.member" + index + "(5)", "MEDIUM", 4.0,
                    "atfd", 10.0, "fdp", 5.0, "laa", 0.0));
        }
        expected.add(finding("GOD_CLASS", "god.GodClass", "MEDIUM", 4.0,
                "afd", 10.0, "atfd_max", 10.0, "tcc", 0.0, "wmc", 69.0));
        expected.add(finding("GOD_CLASS_INFUSION", "god.GodClass", "MEDIUM", 3.33,
                "cpfd", 5.0, "tcc", 0.0, "woc", 69.0));
        expected.add(finding("SCHIZOPHRENIC_CLASS", "schizo.Schizophrenic",
                "MEDIUM", 3.2, "tcc", 0.0, "nif", 2.0, "client_classes", 3.0));

        expected.add(finding("EXCESSIVE_COUPLING", "excessive.Excessive", "MEDIUM", 1.54,
                "cbo", 22.0));
        // Five parameters are a long list in Kotlin, so the seventeen members
        // of the god class and the client of it are reported.
        for (int index = 1; index <= 17; index++) {
            expected.add(finding("LONG_PARAMETER_LIST",
                    "god.GodClass.member" + index + "(5)", "LOW", 0.5, "nparam", 5.0));
        }
        expected.add(finding("LONG_PARAMETER_LIST", "god.GodClient.use(5)",
                "LOW", 0.5, "nparam", 5.0));
        expected.add(finding("MIDDLE_MAN", "excessive.Excessive", "LOW", 0.8,
                "delegations", 21.0, "nom", 22.0));
        expected.add(finding("MIDDLE_MAN", "schizo.Schizophrenic", "LOW", 0.8,
                "delegations", 13.0, "nom", 14.0));
        // The client of the god class calls thirteen of its members and
        // builds one of them, so it makes fourteen calls of one type: it is
        // an intensive coupling. The client of the excessive class builds
        // seventeen targets of its own, so its thirty-five calls spread over
        // eighteen types and it is not one.
        expected.add(finding("INTENSIVE_COUPLING", "god.GodClient.use(5)", "MEDIUM", 2.24,
                "external_calls", 14.0, "external_types", 1.0));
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
                // The client has one forwarding method and the constructor
                // the language writes, so it is a middle man; the unstable
                // package is not one, for its members build a type of another
                // package and call a method of it.
                finding("MIDDLE_MAN", "client1.Client1", "LOW", 0.4,
                        "delegations", 1.0, "nom", 2.0),
                finding("MIDDLE_MAN", "client2.Client2", "LOW", 0.4,
                        "delegations", 1.0, "nom", 2.0),
                finding("MIDDLE_MAN", "client3.Client3", "LOW", 0.4,
                        "delegations", 1.0, "nom", 2.0)));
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
        // A hundred members of fifteen lines each: the class holds more
        // than a thousand lines. Every member decides four times and the
        // constructor the compiler writes decides once, so the complexity of
        // the class is five hundred and one - and five hundred is the
        // complexity of the criterion of the god module.
        StringBuilder text = new StringBuilder();
        text.append("class Blob {\n");
        for (int index = 0; index < 100; index++) {
            text.append("\n    fun member").append(index).append("(value: Int): Int {\n");
            text.append("        var result = value\n");
            for (int step = 0; step < 4; step++) {
                text.append("        if (result > ").append(step).append(") {\n");
                text.append("            result = result + 1\n");
                text.append("        }\n");
            }
            text.append("        return result\n");
            text.append("    }\n");
        }
        text.append("}\n");
        Files.writeString(source.resolve("Blob.kt"), text.toString());

        assertFindings(dir.resolve("blob.json"), source, List.of(
                finding("BLOB_MODULE", "_root", "MEDIUM", 2.8, "package_loc", 1600.0, "package_cyclo", 501.0),
                finding("GOD_MODULE", "_root", "MEDIUM", 2.13, "package_cyclo", 501.0),
                finding("SIGNIFICANT_INTERNAL_DUPLICATION", "_root.Blob",
                        "HIGH", 4.8, "dup_lines_local", 1500.0),
                finding("BLOB_CLASS", "_root.Blob", "MEDIUM", 2.8, "loc", 1600.0, "cyclo", 501.0),
                finding("SPECULATIVE_GENERALITY", "_root.Blob", "LOW", 0.8,
                        "nom", 101.0, "unused_members", 100.0)));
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
                "--lang", "kotlin",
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
