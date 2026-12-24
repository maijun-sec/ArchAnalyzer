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
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The ground truth of the findings of the C and C++ frontend.
 *
 * <p>The measures are checked against the truth elsewhere; this class asks
 * the question that comes after it: does a criterion of the rule set of C and
 * C++ fire when it should, and does it stay quiet when it should? A rule set
 * that is quietly wrong in one direction - a criterion that never fires, or
 * one that always fires - is the failure that a reader of a report cannot see,
 * because the report looks perfectly well formed either way.
 *
 * <p>Every sample under {@code crules/} holds one kind of code, and the
 * comment of every file writes down the numbers the criterion of the rule is
 * read from. The test runs the command line over each of the seven groups and
 * compares the findings of the report with the ones that were counted by hand:
 * the rule, the entity, the level, the score and the evidence. The set is
 * compared and not only the list of the rules, so that a criterion that starts
 * firing where it should not shows up here as well.
 *
 * <p>The samples are the ones of TypeScript, of JavaScript and of Python,
 * written in C and C++, so that the four dialects can be compared rule by
 * rule. The findings are not all the ones the same code produces in the other
 * three languages, and the differences are the reason why they are written down
 * here:
 *
 * <ul>
 *   <li>the criterion of the long parameter list is one step looser: six
 *       parameters are already a long list in C and C++, so the seventeen
 *       members of the god class and the client of it are not reported;</li>
 *   <li>the criterion of the long method and the one of the deep nesting are
 *       one step looser as well, because the line of C and C++ is wide and
 *       its braces nest deeply;</li>
 *   <li>the criterion of the underutilized abstraction looks at the abstract
 *       classes and not at the interfaces, because C and C++ have no interface
 *       of its own: a class is abstract when one of its methods is pure
 *       virtual;</li>
 *   <li>the criterion of the data class has no clause about the accessors,
 *       because a C or C++ attribute is usually public: the criterion takes
 *       the "many public attributes" branch of the inFusion wording rather
 *       than the "many getters" one;</li>
 *   <li>the rule set of C and C++ has a rule about the global data and no
 *       rule about the unnecessary coupling, for the two reasons that the
 *       other languages have not;</li>
 *   <li>the name of a type is its plain name and not a qualified one, for C
 *       and C++ have no package of their own, and the name of a member holds
 *       the number of its parameters: {@code Chained::length(0)};</li>
 *   <li>the package of a type is the directory of the first file that names
 *       it, and the files are read in the order of their paths. The samples
 *       of the packages and of the architecture are built around that fact:
 *       the package that is depended upon is named first, and the two halves
 *       of a cycle are wired together in a third directory, for the half that
 *       is read first must not name the other one;</li>
 *   <li>a chain of calls is broken after its second link when it is written
 *       on one line, for the parser of C and C++ gives every call of a line
 *       its own identity. The chain of the sample is therefore written on
 *       seven lines;</li>
 *   <li>the duplicated block of a member holds the line that declares it and
 *       the lines of its body, and the closing brace is counted in the size of
 *       the member but not in the block: the block of ten lines of the
 *       sample is therefore eleven lines long;</li>
 *   <li>the constructor that the language writes for a type is a call like
 *       any other, so a member that builds a type of another package calls two
 *       methods and is no pure delegation.</li>
 * </ul>
 */
class CxxRuleGroundTruthTest {

    private static final Path RULES = Path.of("src", "test", "resources", "crules");

    @Test
    @DisplayName("the rules of the simple kinds fire on their own samples")
    void theRulesOfTheSimpleKindsFireOnTheirOwnSamples(@TempDir Path dir) throws Exception {
        assertFindings(dir.resolve("simple.json"), RULES.resolve("simple"), List.of(
                finding("DATA_MODULE", "exposed", "MEDIUM", 1.6, "package_attributes", 12.0, "package_methods", 0.0),
                finding("EXPOSED_STATE", "Exposed", "HIGH", 3.6,
                        "noa", 12.0, "npa", 12.0, "is_enum", 0.0, "nom", 0.0,
                        "is_interface", 0.0),
                finding("EXPOSED_STATE", "DataCarrier", "MEDIUM", 1.2, "is_interface", 0.0, "is_enum", 0.0, "nom", 2.0, "npa", 3.0, "noa", 3.0),
                finding("EXPOSED_STATE", "Shared", "MEDIUM", 1.2, "is_interface", 0.0, "is_enum", 0.0, "nom", 0.0, "npa", 3.0, "noa", 3.0),
                // The two packages of the sample write the same block, so
                // the copy that crosses the packages is the external
                // duplication of the inFusion documentation.
                finding("SIGNIFICANT_EXTERNAL_DUPLICATION", "dup",
                        "HIGH", 4.8, "dup_lines_package", 22.0),
                finding("SIGNIFICANT_EXTERNAL_DUPLICATION", "sibling",
                        "HIGH", 4.8, "dup_lines_package", 22.0),
                finding("DUPLICATED_CODE", "CopyPaste", "MEDIUM", 1.98,
                        "dup_lines", 11.0, "dup_ratio", 11.0 / 12.0),
                finding("DUPLICATED_CODE", "CopyAgain", "MEDIUM", 1.98,
                        "dup_lines", 11.0, "dup_ratio", 11.0 / 12.0),
                finding("DUPLICATED_CODE", "SiblingOne", "MEDIUM", 1.98,
                        "dup_lines", 11.0, "dup_ratio", 11.0 / 12.0),
                finding("DUPLICATED_CODE", "SiblingTwo", "MEDIUM", 1.98,
                        "dup_lines", 11.0, "dup_ratio", 11.0 / 12.0),
                finding("SHOTGUN_SURGERY", "Shared", "MEDIUM", 1.8,
                        "shared_attributes", 2.0, "noa", 3.0),
                finding("DATA_CLUMPS", "ClumpCarrier", "MEDIUM", 1.6,
                        "clump_params", 2.0),
                finding("DATA_CLUMPS", "ClumpSourceOne", "MEDIUM", 1.6,
                        "clump_params", 2.0),
                finding("DATA_CLUMPS", "ClumpSourceTwo", "MEDIUM", 1.6,
                        "clump_params", 2.0),
                finding("DATA_CLUMPS", "ClumpSourceThree", "MEDIUM", 1.6,
                        "clump_params", 2.0),
                finding("DIVERGENT_CHANGE", "DivergeTarget", "MEDIUM", 1.6,
                        "client_classes", 5.0, "nom", 8.0),
                finding("SIGNIFICANT_SIBLING_DUPLICATION", "SiblingOne", "MEDIUM", 1.76,
                        "dup_lines_sibling", 11.0),
                finding("REFUSED_BEQUEST", "SiblingOne", "MEDIUM", 3.6,
                        "ancestors", 1.0, "inherited_members", 1.0, "inherited_refused", 1.0),
                finding("REFUSED_BEQUEST", "SiblingTwo", "MEDIUM", 3.6,
                        "ancestors", 1.0, "inherited_members", 1.0, "inherited_refused", 1.0),
                finding("SIGNIFICANT_SIBLING_DUPLICATION", "SiblingTwo", "MEDIUM", 1.76,
                        "dup_lines_sibling", 11.0),
                finding("DATA_CLASS", "Exposed", "MEDIUM", 1.6, "nom_nonacc", 0.0, "wmc_sub", 0.0, "noa", 12.0),
                finding("DATA_CLASS", "DataCarrier", "LOW", 0.4,
                        "noa", 3.0, "nom_nonacc", 2.0, "wmc_sub", 2.0),
                finding("DATA_CLASS", "Shared", "LOW", 0.4,
                        "noa", 3.0, "nom_nonacc", 0.0, "wmc_sub", 0.0),
                finding("MIDDLE_MAN", "Forwarder", "LOW", 0.8,
                        "nom", 2.0, "delegations", 2.0),
                finding("SPECULATIVE_GENERALITY", "Speculative", "LOW", 0.64,
                        "nom", 8.0, "unused_members", 8.0),
                finding("UNDERUTILIZED_INTERFACE", "Lonely", "LOW", 0.3,
                        "fanin", 0.0, "is_abstract", 1.0, "nom", 1.0),
                finding("UTILITY_CLASS", "Helpers", "LOW", 0.3,
                        "nom", 3.0, "nstatic", 3.0, "noa", 0.0)));
    }

    @Test
    @DisplayName("the rules of the hierarchies fire on their own samples")
    void theRulesOfTheHierarchiesFireOnTheirOwnSamples(@TempDir Path dir) throws Exception {
        assertFindings(dir.resolve("hierarchy.json"), RULES.resolve("hierarchy"), List.of(
                finding("REFUSED_BEQUEST", "Refuser", "MEDIUM", 3.6,
                        "ancestors", 1.0, "inherited_members", 2.0,
                        "inherited_refused", 2.0),
                finding("REFUSED_BEQUEST", "MethodRefuser", "MEDIUM", 3.6,
                        "ancestors", 1.0, "inherited_members", 1.0,
                        "inherited_refused", 1.0),
                finding("DISTORTED_HIERARCHY", "Level6", "MEDIUM", 1.4,
                        "dit", 7.0, "ndd", 1.0),
                finding("DISTORTED_HIERARCHY", "Level7", "MEDIUM", 1.6,
                        "dit", 8.0, "ndd", 0.0),
                finding("TRADITION_BREAKER", "Child", "LOW", 0.4,
                        "nnew", 0.0, "noo_superclass", 1.0)));
    }

    @Test
    @DisplayName("the rules of the members fire on their own samples")
    void theRulesOfTheMembersFireOnTheirOwnSamples(@TempDir Path dir) throws Exception {
        assertFindings(dir.resolve("method.json"), RULES.resolve("method"), List.of(
                finding("EXPOSED_STATE", "Bag", "HIGH", 3.6, "is_interface", 0.0, "is_enum", 0.0, "nom", 0.0, "npa", 6.0, "noa", 6.0),
                finding("BLOB_OPERATION", "ComplexOne::complex(1)",
                        "MEDIUM", 3.2, "cyclo", 22.0, "loc", 67.0),
                finding("MESSAGE_CHAINS", "Chained::length(0)", "HIGH", 3.36,
                        "chain_length", 7.0),
                finding("FEATURE_ENVY", "Envious::total(1)", "MEDIUM", 2.4,
                        "atfd", 6.0, "fdp", 1.0, "laa", 0.0),
                finding("INTENSIVE_COUPLING", "Intensive::total(3)", "MEDIUM", 1.92,
                        "external_calls", 12.0, "external_types", 3.0),
                finding("DEEP_NESTING", "DeeplyNested::nested(1)", "MEDIUM", 1.4,
                        "max_nesting", 4.0),
                finding("COMPLEX_METHOD", "ComplexOne::complex(1)", "LOW", 0.44,
                        "cyclo", 22.0),
                finding("DATA_CLASS", "Bag", "LOW", 0.8,
                        "noa", 6.0, "nom_nonacc", 0.0, "wmc_sub", 0.0),
                finding("LONG_METHOD", "LongOne::long_method(1)", "LOW", 0.47,
                        "loc", 94.0),
                finding("LONG_PARAMETER_LIST", "ManyParameters::combine(6)", "LOW", 0.48,
                        "nparam", 6.0)));
    }

    @Test
    @DisplayName("the rules of the coupling fire on their own samples")
    void theRulesOfTheCouplingFireOnTheirOwnSamples(@TempDir Path dir) throws Exception {
        List<Map<String, Object>> expected = new ArrayList<>();
        expected.add(finding("SIGNIFICANT_INTERNAL_DUPLICATION", "GodClass",
                "HIGH", 4.8, "dup_lines_local", 255.0));
        // The package of the capsules holds five concrete types that one
        // package depends on, so it breaks the stable abstraction principle:
        // C and C++ have no abstract class that could hold the promise.
        expected.add(finding("SAP_BREAKER", "capsules", "HIGH", 6.0,
                "a", 0.0, "ca", 1.0, "ce", 0.0, "if", 0.0));
        // The seventeen members of the god class read ten attributes of five
        // capsules and nothing of their own class, so every one of them is
        // a feature envy as well.
        for (int index = 1; index <= 17; index++) {
            expected.add(finding("FEATURE_ENVY",
                    "GodClass::member" + index + "(5)", "MEDIUM", 4.0,
                    "atfd", 10.0, "fdp", 5.0, "laa", 0.0));
        }
        expected.add(finding("GOD_CLASS", "GodClass", "MEDIUM", 4.0,
                "afd", 10.0, "atfd_max", 10.0, "tcc", 0.0, "wmc", 68.0));
        expected.add(finding("GOD_CLASS_INFUSION", "GodClass", "MEDIUM", 3.33,
                "cpfd", 5.0, "tcc", 0.0, "woc", 68.0));
        expected.add(finding("SCHIZOPHRENIC_CLASS", "Schizophrenic",
                "MEDIUM", 3.2, "tcc", 0.0, "nif", 2.0, "client_classes", 3.0));

        expected.add(finding("EXCESSIVE_COUPLING", "Excessive", "MEDIUM", 1.54,
                "cbo", 22.0));
        // The threshold of the long parameter list is one step looser in C and
        // C++: six parameters are a long list, so the members of the god class
        // and the client of it are not reported here.
        expected.add(finding("MIDDLE_MAN", "Excessive", "LOW", 0.8,
                "delegations", 21.0, "nom", 21.0));
        expected.add(finding("MIDDLE_MAN", "Schizophrenic", "LOW", 0.8,
                "delegations", 13.0, "nom", 13.0));
        // The client of the god class calls thirteen of its members and the
        // client of the excessive class calls seventeen of them: both make
        // many calls that concentrate in one type, so both are intensive
        // couplings.
        expected.add(finding("INTENSIVE_COUPLING", "ExcessiveClient::use(0)", "MEDIUM", 2.72,
                "external_calls", 17.0, "external_types", 1.0));
        expected.add(finding("INTENSIVE_COUPLING", "GodClient::use(5)", "MEDIUM", 2.08,
                "external_calls", 13.0, "external_types", 1.0));
        expected.add(finding("DATA_MODULE", "capsules", "MEDIUM", 1.6, "package_attributes", 10.0, "package_methods", 0.0));
        assertFindings(dir.resolve("coupling.json"), RULES.resolve("coupling"), expected);
    }

    @Test
    @DisplayName("the rules of the packages fire on their own samples")
    void theRulesOfThePackagesFireOnTheirOwnSamples(@TempDir Path dir) throws Exception {
        assertFindings(dir.resolve("packages.json"), RULES.resolve("packages"), List.of(
                // The core package depends on nothing and one package depends
                // on it, so it is stable and it is concrete: the distance from
                // the main sequence is one.
                finding("SAP_BREAKER", "core", "HIGH", 6.0,
                        "a", 0.0, "ca", 1.0, "ce", 0.0, "if", 0.0),
                // The top package depends on one package and three packages
                // depend on it, so its instability is one divided by four.
                finding("SAP_BREAKER", "top", "HIGH", 6.0,
                        "a", 0.0, "ca", 3.0, "ce", 1.0, "if", 0.25),
                // The middle package depends on one package and one package
                // depends on it, so its instability is one divided by two and
                // it stands exactly on the main sequence.
                finding("SAP_BREAKER", "mid", "MEDIUM", 3.33,
                        "a", 0.0, "ca", 1.0, "ce", 1.0, "if", 0.5),
                // The top package is more stable than the package it depends
                // on, so the stable dependency principle is broken.
                finding("UNSTABLE_DEPENDENCIES", "top", "HIGH", 2.25,
                        "ca", 3.0, "ce", 1.0, "if", 0.25, "max_dep_if", 0.5),
                // Two of the three members of the middle package forward to the
                // core type and touch no data.
                finding("MIDDLE_MAN", "Mid", "LOW", 0.6,
                        "delegations", 2.0, "nom", 3.0)));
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
                finding("GLOBAL_DATA_ACCESS", "Reader", "MEDIUM", 0.8,
                        "cross_package_global_accesses", 1.0)));
    }

    @Test
    @DisplayName("the rule of the architecture fires on a cycle of two packages")
    void theRuleOfTheArchitectureFiresOnACycleOfTwoPackages(@TempDir Path dir) throws Exception {
        JsonNode root = report(dir.resolve("architecture.json"),
                RULES.resolve("architecture"));
        JsonNode flaws = root.get("flaws");

        // The finding set: the cycle itself, and the two package rules that
        // fire on the same two packages - the packages of a cycle depend on
        // each other, so neither of them is stable, and neither of them is
        // abstract.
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
        // A hundred members of sixteen lines each, with a blank line in front
        // of every one of them: the size of a type is the sum of the lines of
        // its members, so the class holds a hundred times sixteen lines, and
        // every member decides four times, so the complexity is five hundred.
        StringBuilder text = new StringBuilder();
        text.append("class Blob {\n");
        text.append("public:\n");
        for (int index = 0; index < 100; index++) {
            text.append("\n    int member").append(index).append("(int value) {\n");
            text.append("        int result = value;\n");
            for (int step = 0; step < 4; step++) {
                text.append("        if (result > ").append(step).append(") {\n");
                text.append("            result = result + 1;\n");
                text.append("        }\n");
            }
            text.append("        return result;\n");
            text.append("    }\n");
        }
        text.append("};\n");
        Files.writeString(source.resolve("Blob.cpp"), text.toString(),
                StandardCharsets.UTF_8);

        assertFindings(dir.resolve("blob.json"), source, List.of(
                finding("BLOB_MODULE", "", "MEDIUM", 2.8, "package_loc", 1600.0, "package_cyclo", 500.0),
                finding("GOD_MODULE", "", "MEDIUM", 2.13, "package_cyclo", 500.0),
                finding("SIGNIFICANT_INTERNAL_DUPLICATION", "Blob",
                        "HIGH", 4.8, "dup_lines_local", 1500.0),
                finding("BLOB_CLASS", "Blob", "MEDIUM", 2.8,
                        "loc", 1600.0, "cyclo", 500.0),
                finding("SPECULATIVE_GENERALITY", "Blob", "LOW", 0.8,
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
                "--lang", "cxx",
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
