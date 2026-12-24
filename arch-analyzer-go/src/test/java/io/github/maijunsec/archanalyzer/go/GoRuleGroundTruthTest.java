package io.github.maijunsec.archanalyzer.go;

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
 * the question that comes after it: does a criterion of the rule set of Go
 * fire when it should, and does it stay quiet when it should? A rule set
 * that is quietly wrong in one direction - a criterion that never fires,
 * or one that always fires - is the failure that a reader of a report cannot
 * see, because the report looks perfectly well formed either way.
 *
 * <p>Every sample under {@code grules/} holds one kind of code, and the
 * comment of every file writes down the numbers the criterion of the rule is
 * read from. The test runs the command line over each of the seven groups
 * and compares the findings of the report with the ones that were counted by
 * hand: the rule, the entity, the level, the score and the evidence. The set
 * is compared and not only the list of the rules, so that a criterion that
 * starts firing where it should not shows up here as well.
 *
 * <p>The rule set of Go holds twenty-seven rules and the rule of the
 * architecture layer, and it differs from the one of the core in seven
 * places, which are written down:
 *
 * <ul>
 *   <li>the criterion of the data class asks for no accessors: Go has no
 *       getters, so the accessors are not part of the criterion;</li>
 *   <li>the criterion of the deep nesting is one step tighter:
 *       {@code max_nesting >= 3};</li>
 *   <li>the criterion of the distorted hierarchy asks for a depth of three
 *       and not of six, for the hierarchy of Go is the embedding of an
 *       interface and three levels of it are already hard to read;</li>
 *   <li>the criterion of the long method is one step tighter:
 *       {@code loc > 70};</li>
 *   <li>the criterion of the long parameter list is one step tighter:
 *       {@code nparam > 4}, so the seventeen members of the god class are
 *       reported and are not reported in the other frontends;</li>
 *   <li>the criterion of the tradition breaker looks at the interfaces,
 *       for Go has no class to take the behaviour of;</li>
 *   <li>the criterion of the utility class asks for no static members, for
 *       Go has no static members at all, so every type that holds only
 *       methods is a utility class.</li>
 * </ul>
 *
 * <p>Two rules of the core are not carried over: the rule about the refused
 * bequest and the rule about the unnecessary coupling. Go has no import
 * that could be unused, for an import that is not used is a mistake of the
 * compiler and not a smell of the design, and Go has no inheritance, so
 * there is no bequest to refuse.
 *
 * <p>Writing this truth also pinned down the facts of the language that the
 * report rests on:
 *
 * <ul>
 *   <li>the package of a type is the directory it stands in;</li>
 *   <li>the hierarchy of Go is the embedding of an interface: a type that
 *       embeds an interface is a child of it, so the depth of a type is the
 *       number of the interfaces it embeds on the way to the root and two
 *       types that embed the same interface are its siblings; the embedding
 *       of a struct is an attribute of it and not an edge, so the depth of
 *       such a chain stays one;</li>
 *   <li>the members of a type are its methods and its attributes are its
 *       fields;</li>
 *   <li>the constructor that the convention of the language writes
 *       ({@code NewXxx}) is a free function of the package and not a member
 *       of the type;</li>
 *   <li>the accessor is decided on the body of the member and not on its
 *       name, for Go has no convention of getters;</li>
 *   <li>the methods of an interface are the members of the interface;</li>
 *   <li>the hash of a member holds the line of its declaration, so two
 *       members of the same name in two types share it;</li>
 *   <li>the chain of calls is built of the calls alone, for the reading of
 *       an attribute is not a call.</li>
 * </ul>
 * <p>The blob operation has a sample of its own as well: a method that is
 * forty lines long and that decides twelve times - long and complicated at
 * the same time, and over the limit of the long method and of the complex
 * method neither of them.
 */
class GoRuleGroundTruthTest {

    private static final Path RULES = Path.of("src", "test", "resources", "grules");

    @Test
    @DisplayName("the rules of the simple kinds fire on their own samples")
    void theRulesOfTheSimpleKindsFireOnTheirOwnSamples(@TempDir Path dir) throws Exception {
        assertFindings(dir.resolve("simple.json"), RULES.resolve("simple"), List.of(
                finding("DATA_MODULE", "exposed", "MEDIUM", 1.6, "package_attributes", 12.0, "package_methods", 0.0),
                finding("EXPOSED_STATE", "exposed.Exposed", "HIGH", 3.6,
                        "is_interface", 0.0, "is_enum", 0.0, "nom", 0.0, "npa", 12.0,
                        "noa", 12.0),
                // The two packages of the sample write the same block, so
                // the copy that crosses the packages is the external
                // duplication of the inFusion documentation.
                finding("SIGNIFICANT_EXTERNAL_DUPLICATION", "dup",
                        "HIGH", 4.8, "dup_lines_package", 24.0),
                finding("SIGNIFICANT_EXTERNAL_DUPLICATION", "sibling",
                        "MEDIUM", 2.56, "dup_lines_package", 16.0),
                // The two members of the copier write the same eight lines and
                // the member of the other type writes them as well, so nine
                // lines of each member of the copier are duplicated: the
                // type holds twenty-two lines, and the share is eighteen
                // divided by twenty-two.
                finding("DUPLICATED_CODE", "dup.Copier", "MEDIUM", 3.24,
                        "dup_lines", 18.0, "dup_ratio", 18.0 / 22.0),
                // The two siblings write the same ten lines and their names
                // are of the same length, so the line of the declaration is
                // the same as well: eleven lines of each of them.
                finding("DUPLICATED_CODE", "sibling.SiblingOne", "MEDIUM", 1.98,
                        "dup_lines", 11.0, "dup_ratio", 11.0 / 12.0),
                finding("DUPLICATED_CODE", "sibling.SiblingTwo", "MEDIUM", 1.98,
                        "dup_lines", 11.0, "dup_ratio", 11.0 / 12.0),
                // The two attributes that the three readers read are read
                // by three other types, so they are the change hotspots of
                // the type: noa = 3 and shared_attributes = 2.
                finding("SHOTGUN_SURGERY", "shotgun.Shared", "MEDIUM", 1.8,
                        "noa", 3.0, "shared_attributes", 2.0),
                finding("DATA_CLUMPS", "clump.Carrier", "MEDIUM", 1.6,
                        "clump_params", 2.0),
                finding("DATA_CLUMPS", "clump.SourceOne", "MEDIUM", 1.6,
                        "clump_params", 2.0),
                finding("DATA_CLUMPS", "clump.SourceThree", "MEDIUM", 1.6,
                        "clump_params", 2.0),
                finding("DATA_CLUMPS", "clump.SourceTwo", "MEDIUM", 1.6,
                        "clump_params", 2.0),
                finding("DIVERGENT_CHANGE", "diverge.Target", "MEDIUM", 1.6,
                        "client_classes", 5.0, "nom", 8.0),
                // The two siblings embed the same interface, so they are the
                // children of it and their siblings: the duplication between
                // them is the one of the siblings.
                finding("SIGNIFICANT_SIBLING_DUPLICATION", "sibling.SiblingOne",
                        "MEDIUM", 1.76, "dup_lines_sibling", 11.0),
                finding("SIGNIFICANT_SIBLING_DUPLICATION", "sibling.SiblingTwo",
                        "MEDIUM", 1.76, "dup_lines_sibling", 11.0),
                finding("DATA_CLASS", "exposed.Exposed", "LOW", 0.8, "nom_nonacc", 0.0, "noa", 12.0, "wmc_sub", 0.0),
                finding("DATA_CLASS", "data.Carrier", "LOW", 0.4,
                        "noa", 3.0, "nom_nonacc", 1.0, "wmc_sub", 1.0),
                finding("DATA_CLASS", "shotgun.Shared", "LOW", 0.4,
                        "noa", 3.0, "nom_nonacc", 0.0, "wmc_sub", 0.0),
                finding("MIDDLE_MAN", "middleman.Forwarder", "LOW", 0.8,
                        "delegations", 2.0, "nom", 2.0),
                finding("SPECULATIVE_GENERALITY", "speculative.Speculative", "LOW", 0.64,
                        "nom", 8.0, "unused_members", 8.0),
                finding("UNDERUTILIZED_INTERFACE", "iface.Lonely", "LOW", 0.3,
                        "fanin", 0.0, "is_interface", 1.0, "nom", 1.0),
                // The criterion of the utility class of Go asks for no static
                // members, for Go has no static members at all, so the type
                // that holds only methods is a utility class as well.
                finding("UTILITY_CLASS", "diverge.Target", "LOW", 0.6,
                        "noa", 0.0, "nom", 8.0),
                finding("UTILITY_CLASS", "speculative.Speculative", "LOW", 0.6,
                        "noa", 0.0, "nom", 8.0),
                finding("UTILITY_CLASS", "utility.Helpers", "LOW", 0.3,
                        "noa", 0.0, "nom", 3.0)));
    }

    @Test
    @DisplayName("the rules of the hierarchies fire on their own samples")
    void theRulesOfTheHierarchiesFireOnTheirOwnSamples(@TempDir Path dir) throws Exception {
        // The hierarchy of Go is the embedding of an interface: the depth of
        // a type is the number of the interfaces it embeds on the way to the
        // root, so the chain of the deep sample is three levels deep and the
        // rule about the distorted hierarchy fires on the two types that are
        // deeper than two levels. The embedding of a struct is an attribute
        // and not an edge, so the chain of the embed sample stays one level
        // deep and the rule is quiet there.
        assertFindings(dir.resolve("hierarchy.json"), RULES.resolve("hierarchy"), List.of(
                finding("DATA_MODULE", "embed", "LOW", 0.67, "package_attributes", 5.0, "package_methods", 0.0),
                finding("DISTORTED_HIERARCHY", "deep.Level2", "MEDIUM", 1.8, "dit", 3.0, "ndd", 1.0),
                finding("DISTORTED_HIERARCHY", "deep.Level3", "MEDIUM", 2.4, "dit", 4.0, "ndd", 0.0),
                finding("TRADITION_BREAKER", "tradition.Child", "LOW", 0.4,
                        "is_interface", 1.0, "nnew", 0.0, "noi", 1.0)));
    }

    @Test
    @DisplayName("the rules of the methods fire on their own samples")
    void theRulesOfTheMethodsFireOnTheirOwnSamples(@TempDir Path dir) throws Exception {
        assertFindings(dir.resolve("method.json"), RULES.resolve("method"), List.of(
                finding("EXPOSED_STATE", "envy.Bag", "MEDIUM", 1.44, "is_interface", 0.0, "is_enum", 0.0, "nom", 0.0, "npa", 6.0, "noa", 6.0),
                finding("FEATURE_ENVY", "envy.Envious.Total(1)", "MEDIUM", 2.4,
                        "atfd", 6.0, "fdp", 1.0, "laa", 0.0),
                finding("INTENSIVE_COUPLING", "intensive.Intensive.Total(3)", "MEDIUM", 1.92,
                        "external_calls", 12.0, "external_types", 3.0),
                finding("BLOB_OPERATION", "blob.Blob.Blob(1)",
                        "MEDIUM", 1.92, "cyclo", 12.0, "loc", 40.0),
                finding("MESSAGE_CHAINS", "chains.Chained.Length(0)", "MEDIUM", 1.92,
                        "chain_length", 6.0),
                finding("DEEP_NESTING", "nesting.DeeplyNested.Nested(1)", "MEDIUM", 1.87,
                        "max_nesting", 4.0),
                finding("COMPLEX_METHOD", "complex.ComplexOne.Complex(1)", "LOW", 0.44,
                        "cyclo", 22.0),
                // The criterion of the data class of Go asks for no accessors,
                // for Go has no getters to ask for, so the types that hold
                // nothing but attributes are data classes as well.
                finding("DATA_CLASS", "envy.Bag", "LOW", 0.8,
                        "noa", 6.0, "nom_nonacc", 0.0, "wmc_sub", 0.0),
                finding("LONG_METHOD", "lengthy.LongOne.Long(1)", "LOW", 0.48,
                        "loc", 84.0),
                finding("LONG_PARAMETER_LIST", "params.ManyParameters.Combine(6)", "LOW", 0.6,
                        "nparam", 6.0),
                // Go has no static members, so a type that holds
                // nothing but its methods is a utility class as well.
                finding("UTILITY_CLASS", "intensive.First", "LOW", 0.4,
                        "nom", 4.0, "noa", 0.0),
                finding("UTILITY_CLASS", "intensive.Second", "LOW", 0.4,
                        "nom", 4.0, "noa", 0.0),
                finding("UTILITY_CLASS", "intensive.Third", "LOW", 0.4,
                        "nom", 4.0, "noa", 0.0),
                finding("UTILITY_CLASS", "intensive.Sparse", "LOW", 0.3,
                        "nom", 3.0, "noa", 0.0)));
    }

    @Test
    @DisplayName("the rules of the coupling fire on their own samples")
    void theRulesOfTheCouplingFireOnTheirOwnSamples(@TempDir Path dir) throws Exception {
        List<Map<String, Object>> expected = new ArrayList<>();
        expected.add(finding("SIGNIFICANT_INTERNAL_DUPLICATION", "god.GodClass",
                "HIGH", 4.8, "dup_lines_local", 221.0));
        // The package of the capsules is not abstract, it depends on nobody
        // and one package depends on it, so it breaks the stable abstraction.
        expected.add(finding("SAP_BREAKER", "capsules", "HIGH", 6.0,
                "a", 0.0, "ca", 1.0, "ce", 0.0, "if", 0.0));
        // The seventeen members of the god class read ten attributes of five
        // capsules and nothing of their own type, so every one of them is a
        // feature envy as well.
        for (int index = 1; index <= 17; index++) {
            expected.add(finding("FEATURE_ENVY",
                    "god.GodClass.Member" + index + "(5)", "MEDIUM", 4.0,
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
        // Five parameters are a long list in Go, so the seventeen members of
        // the god class are reported.
        for (int index = 1; index <= 17; index++) {
            expected.add(finding("LONG_PARAMETER_LIST",
                    "god.GodClass.Member" + index + "(5)", "LOW", 0.5, "nparam", 5.0));
        }
        expected.add(finding("MIDDLE_MAN", "excessive.Excessive", "LOW", 0.8,
                "delegations", 21.0, "nom", 21.0));
        expected.add(finding("MIDDLE_MAN", "schizo.Schizophrenic", "LOW", 0.8,
                "delegations", 13.0, "nom", 13.0));
        expected.add(finding("SPECULATIVE_GENERALITY", "god.GodClass", "LOW", 0.8,
                "nom", 17.0, "unused_members", 17.0));
        expected.add(finding("UTILITY_CLASS", "excessive.Excessive", "LOW", 0.6,
                "noa", 0.0, "nom", 21.0));

        expected.add(finding("UTILITY_CLASS", "god.GodClass", "LOW", 0.6,
                "noa", 0.0, "nom", 17.0));
        expected.add(finding("UTILITY_CLASS", "schizo.Schizophrenic", "LOW", 0.6,
                "noa", 0.0, "nom", 13.0));
        // The client of the excessive class calls seventeen of its members:
        // the calls are many and they concentrate in one type, so it is an
        // intensive coupling. The god class of Go has no client.
        expected.add(finding("INTENSIVE_COUPLING", "excessive.ExcessiveClient.Use(0)",
                "MEDIUM", 2.72, "external_calls", 17.0, "external_types", 1.0));
        expected.add(finding("DATA_MODULE", "capsules", "MEDIUM", 1.6, "package_attributes", 10.0, "package_methods", 0.0));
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
                        "ca", 3.0, "ce", 1.0, "if", 0.25, "max_dep_if", 2.0 / 3.0)));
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
    @DisplayName("the blob class rule fires on a type of more than a thousand lines")
    void theBlobClassRuleFiresOnABigType(@TempDir Path dir) throws Exception {
        Path source = dir.resolve("blob");
        Files.createDirectories(source);
        // A hundred members of fifteen lines each: the type holds a
        // thousand and a half lines. Every member decides four times, so
        // the complexity of the type is five hundred.
        StringBuilder text = new StringBuilder();
        text.append("package blob\n");
        text.append("\n");
        text.append("// Blob holds more than a thousand lines.\n");
        text.append("type Blob struct {\n");
        text.append("}\n");
        for (int index = 0; index < 100; index++) {
            text.append("\n");
            text.append("// Member").append(index).append(" decides three times.\n");
            text.append("func (b *Blob) Member").append(index).append("(value int) int {\n");
            text.append("\tresult := value\n");
            text.append("\tfor step := 0; step < 3; step++ {\n");
            for (int step = 0; step < 3; step++) {
                text.append("\t\tif result > ").append(step).append(" {\n");
                text.append("\t\t\tresult = result + 1\n");
                text.append("\t\t}\n");
            }
            text.append("\t}\n");
            text.append("\treturn result\n");
            text.append("}\n");
        }
        Files.writeString(source.resolve("blob.go"), text.toString());

        assertFindings(dir.resolve("blob.json"), source, List.of(
                finding("BLOB_MODULE", "blob", "MEDIUM", 2.8, "package_loc", 1500.0, "package_cyclo", 500.0),
                finding("GOD_MODULE", "blob", "MEDIUM", 2.13, "package_cyclo", 500.0),
                finding("SIGNIFICANT_INTERNAL_DUPLICATION", "blob.Blob",
                        "HIGH", 4.8, "dup_lines_local", 1400.0),
                finding("BLOB_CLASS", "blob.Blob", "MEDIUM", 2.8,
                        "cyclo", 500.0, "loc", 1500.0),
                finding("SPECULATIVE_GENERALITY", "blob.Blob", "LOW", 0.8,
                        "nom", 100.0, "unused_members", 100.0),
                finding("UTILITY_CLASS", "blob.Blob", "LOW", 0.6,
                        "noa", 0.0, "nom", 100.0)));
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
                "--lang", "go",
                "-o", report.toAbsolutePath().toString());
        builder.redirectErrorStream(true);
        Process process = builder.start();
        String output = new String(process.getInputStream().readAllBytes(),
                StandardCharsets.UTF_8);
        int code = process.waitFor();
        assertEquals(0, code, "the run of the command line failed: " + output);
    }
}
