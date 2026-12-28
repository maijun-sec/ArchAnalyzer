/*
 * Copyright (c) 2026 maijun
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in all
 * copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
 * SOFTWARE.
 */

package io.github.maijunsec.archanalyzer.rust;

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
 * The ground truth of the numbers the report of Rust carries.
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
 * <p>The sample of Rust is a crate of two modules: the crate root holds a
 * structure, an enumeration, a promise, an inherent implementation, the
 * implementation of the promise, a static, a generic structure and
 * seventeen free functions, and the other module holds a union and a free
 * function. Rust has no class hierarchy, so the promise is not an ancestor
 * of the structure and the family of the inheritance is empty on this
 * sample.
 */
class RustReportGroundTruthTest {

    /** The sample program. */
    private static final Path SAMPLE =
            Path.of("src", "test", "resources", "rust", "simple");

    @Test
    @DisplayName("the report carries the numbers that were counted by hand")
    void theReportCarriesTheNumbersThatWereCountedByHand(@TempDir Path dir)
            throws Exception {
        JsonNode root = analyze(dir);
        JsonNode metrics = root.get("metrics");
        assertTrue(metrics != null, "the report holds no measures");
        assertEquals("rust-analysis", root.get("system").asText(),
                "the name of the system");
        assertEquals(new LinkedHashSet<>(List.of(
                "simple.Point",
                "simple.State",
                "simple.Startable",
                "simple.Stack",
                "simple.helpers.Value",
                "simple.Point.new(2)",
                "simple.Point.norm(0)",
                "simple.Point.start(0)",
                "simple.Startable.start(0)",
                "simple.Startable.stop(0)",
                "simple.Stack.push(1)",
                "simple.Stack.len(0)",
                "simple.countdown(1)",
                "simple.size_of(1)",
                "simple.value_or_zero(1)",
                "simple.entries(1)",
                "simple.twice_a(1)",
                "simple.twice_b(1)",
                "simple.hello(0)",
                "simple.starts(0)",
                "simple.grade(1)",
                "simple.digits(1)",
                "simple.contains(2)",
                "simple.out_of_range(1)",
                "simple.digital_root(1)",
                "simple.join(0)",
                "simple.double(0)",
                "simple.twice_with_a_macro(1)",
                "simple.helpers.greeting(1)",
                "simple",
                "simple.helpers",
                "rust-analysis")),
                keysOf(metrics), "the entities of the report");

        // The structure holds three attributes and three members, and the
        // two fields are read by the member that computes the norm.
        assertValues(metrics.get("simple.Point"), Map.ofEntries(
                e("NOM", 3), e("NOA", 3), e("NPA", 3), e("NOPUBM", 2),
                e("NSTATIC", 0), e("NSTATIC_FIELDS", 0), e("NOM_ACC", 1),
                e("NOM_NONACC", 2), e("WMC", 3), e("WOC", 3), e("WMC_SUB", 2),
                e("NNEW", 1), e("CYCLO", 3), e("MAX_CYCLO", 1), e("AVG_CYCLO", 1),
                e("LOC", 9), e("NLOC", 9), e("MAX_LOC", 3), e("AVG_LOC", 3),
                e("MAX_NESTING", 0), e("DIT", 1), e("ANCESTORS", 0), e("NDD", 0),
                e("HIT", 0), e("TCC", 0), e("LCC", 1), e("CM", 0),
                e("CM_PAIRS", 0), e("NCM", 2), e("LCOM", 0), e("LCOM_H", 1),
                e("IS_STRUCT", 1), e("IS_ENUM", 0), e("IS_INTERFACE", 0),
                e("IS_ABSTRACT", 0), e("IS_EXPORTED", 1), e("ATTR", 2),
                e("ACCESSED_TYPES", 0), e("ATFD_MAX", 0), e("FDP_MAX", 0),
                e("LAA_MIN", 1), e("RFC", 1), e("NOO", 1), e("NOO_SUPERCLASS", 0),
                e("NOI", 2), e("INHERITED_USED", 0), e("INHERITED_OPS_USED", 1),
                e("INHERITED_FIELDS", 0), e("DELEGATIONS", 1),
                e("UNUSED_MEMBERS", 0), e("CLIENT_CLASSES", 0),
                e("AFFECTED_CALLERS", 1), e("SHARED_ATTRIBUTES", 0),
                e("CPFD", 0), e("AFD", 0), e("CLUMP_PARAMS", 0), e("CBO", 1),
                e("FANOUT", 0), e("FANIN", 0), e("DUP_LINES", 0),
                e("DUP_LINES_LOCAL", 0), e("DUP_LINES_SIBLING", 0),
                e("DUP_RATIO", 0), e("GAGD", 0),
                e("CROSS_PACKAGE_GLOBAL_ACCESSES", 0), e("UNUSED_IMPORTS", 0)));

        // The generic structure holds one private attribute and two
        // members, and they share it: the cohesion is whole.
        assertValues(metrics.get("simple.Stack"), Map.ofEntries(
                e("NOM", 2), e("NOA", 1), e("NPA", 0), e("NOPUBM", 2),
                e("NSTATIC", 0), e("NSTATIC_FIELDS", 0), e("NOM_ACC", 0),
                e("NOM_NONACC", 2), e("WMC", 2), e("WOC", 2), e("WMC_SUB", 2),
                e("NNEW", 2), e("CYCLO", 2), e("MAX_CYCLO", 1), e("AVG_CYCLO", 1),
                e("LOC", 6), e("NLOC", 6), e("MAX_LOC", 3), e("AVG_LOC", 3),
                e("MAX_NESTING", 0), e("DIT", 1), e("ANCESTORS", 0), e("NDD", 0),
                e("HIT", 0), e("TCC", 1), e("LCC", 1), e("CM", 2),
                e("CM_PAIRS", 1), e("NCM", 0), e("LCOM", 0), e("LCOM_H", 0),
                e("IS_STRUCT", 1), e("IS_ENUM", 0), e("IS_INTERFACE", 0),
                e("IS_ABSTRACT", 0), e("IS_EXPORTED", 1), e("ATTR", 1),
                e("ACCESSED_TYPES", 0), e("ATFD_MAX", 0), e("FDP_MAX", 0),
                e("LAA_MIN", 1), e("RFC", 2), e("NOO", 0), e("NOO_SUPERCLASS", 0),
                e("NOI", 0), e("INHERITED_USED", 0), e("INHERITED_OPS_USED", 0),
                e("INHERITED_FIELDS", 0), e("DELEGATIONS", 0),
                e("UNUSED_MEMBERS", 2), e("CLIENT_CLASSES", 0),
                e("AFFECTED_CALLERS", 0), e("SHARED_ATTRIBUTES", 0),
                e("CPFD", 0), e("AFD", 0), e("CLUMP_PARAMS", 0), e("CBO", 0),
                e("FANOUT", 0), e("FANIN", 0), e("DUP_LINES", 0),
                e("DUP_LINES_LOCAL", 0), e("DUP_LINES_SIBLING", 0),
                e("DUP_RATIO", 0), e("GAGD", 0),
                e("CROSS_PACKAGE_GLOBAL_ACCESSES", 0), e("UNUSED_IMPORTS", 0)));

        // The enumeration holds no member, and the variants of a Rust
        // enumeration are not the attributes of the model.
        assertValues(metrics.get("simple.State"), Map.ofEntries(
                e("NOM", 0), e("NOA", 0), e("NPA", 0), e("NOPUBM", 0),
                e("NSTATIC", 0), e("NSTATIC_FIELDS", 0), e("NOM_ACC", 0),
                e("NOM_NONACC", 0), e("WMC", 0), e("WOC", 0), e("WMC_SUB", 0),
                e("NNEW", 0), e("CYCLO", 0), e("MAX_CYCLO", 0), e("AVG_CYCLO", 0),
                e("LOC", 0), e("NLOC", 0), e("MAX_LOC", 0), e("AVG_LOC", 0),
                e("MAX_NESTING", 0), e("DIT", 1), e("ANCESTORS", 0), e("NDD", 0),
                e("HIT", 0), e("TCC", 1), e("LCC", 1), e("CM", 0),
                e("CM_PAIRS", 0), e("NCM", 0), e("LCOM", 0), e("LCOM_H", 0),
                e("IS_STRUCT", 0), e("IS_ENUM", 1), e("IS_INTERFACE", 0),
                e("IS_ABSTRACT", 0), e("IS_EXPORTED", 1), e("ATTR", 0),
                e("ACCESSED_TYPES", 0), e("ATFD_MAX", 0), e("FDP_MAX", 0),
                e("LAA_MIN", 1), e("RFC", 0), e("NOO", 0), e("NOO_SUPERCLASS", 0),
                e("NOI", 0), e("INHERITED_USED", 0), e("INHERITED_OPS_USED", 0),
                e("INHERITED_FIELDS", 0), e("DELEGATIONS", 0),
                e("UNUSED_MEMBERS", 0), e("CLIENT_CLASSES", 0),
                e("AFFECTED_CALLERS", 0), e("SHARED_ATTRIBUTES", 0),
                e("CPFD", 0), e("AFD", 0), e("CLUMP_PARAMS", 0), e("CBO", 0),
                e("FANOUT", 0), e("FANIN", 0), e("DUP_LINES", 0),
                e("DUP_LINES_LOCAL", 0), e("DUP_LINES_SIBLING", 0),
                e("DUP_RATIO", 0), e("GAGD", 0),
                e("CROSS_PACKAGE_GLOBAL_ACCESSES", 0), e("UNUSED_IMPORTS", 0)));

        // The promise holds two members and no attribute. The structure
        // that keeps it is no subclass of it in the tree of the
        // inheritance: the edge between a class and a promise is the
        // keeping of a promise and not an inheritance.
        assertValues(metrics.get("simple.Startable"), Map.ofEntries(
                e("NOM", 2), e("NOA", 0), e("NPA", 0), e("NOPUBM", 0),
                e("NSTATIC", 0), e("NSTATIC_FIELDS", 0), e("NOM_ACC", 0),
                e("NOM_NONACC", 2), e("WMC", 2), e("WOC", 2), e("WMC_SUB", 2),
                e("NNEW", 2), e("CYCLO", 2), e("MAX_CYCLO", 1), e("AVG_CYCLO", 1),
                e("LOC", 4), e("NLOC", 4), e("MAX_LOC", 3), e("AVG_LOC", 2),
                e("MAX_NESTING", 0), e("DIT", 1), e("ANCESTORS", 0), e("NDD", 0),
                e("HIT", 0), e("TCC", 0), e("LCC", 0), e("CM", 0),
                e("CM_PAIRS", 0), e("NCM", 2), e("LCOM", 1), e("LCOM_H", 1),
                e("IS_STRUCT", 0), e("IS_ENUM", 0), e("IS_INTERFACE", 1),
                e("IS_ABSTRACT", 1), e("IS_EXPORTED", 1), e("ATTR", 0),
                e("ACCESSED_TYPES", 0), e("ATFD_MAX", 0), e("FDP_MAX", 0),
                e("LAA_MIN", 1), e("RFC", 0), e("NOO", 0), e("NOO_SUPERCLASS", 0),
                e("NOI", 0), e("INHERITED_USED", 0), e("INHERITED_OPS_USED", 0),
                e("INHERITED_FIELDS", 0), e("DELEGATIONS", 0),
                e("UNUSED_MEMBERS", 2), e("CLIENT_CLASSES", 0),
                e("AFFECTED_CALLERS", 0), e("SHARED_ATTRIBUTES", 0),
                e("CPFD", 0), e("AFD", 0), e("CLUMP_PARAMS", 0), e("CBO", 0),
                e("FANOUT", 0), e("FANIN", 1), e("DUP_LINES", 0),
                e("DUP_LINES_LOCAL", 0), e("DUP_LINES_SIBLING", 0),
                e("DUP_RATIO", 0), e("GAGD", 0),
                e("CROSS_PACKAGE_GLOBAL_ACCESSES", 0), e("UNUSED_IMPORTS", 0)));

        // The union of the other module holds two public attributes and no
        // member.
        assertValues(metrics.get("simple.helpers.Value"), Map.ofEntries(
                e("NOM", 0), e("NOA", 2), e("NPA", 2), e("NOPUBM", 0),
                e("NSTATIC", 0), e("NSTATIC_FIELDS", 0), e("NOM_ACC", 0),
                e("NOM_NONACC", 0), e("WMC", 0), e("WOC", 0), e("WMC_SUB", 0),
                e("NNEW", 0), e("CYCLO", 0), e("MAX_CYCLO", 0), e("AVG_CYCLO", 0),
                e("LOC", 0), e("NLOC", 0), e("MAX_LOC", 0), e("AVG_LOC", 0),
                e("MAX_NESTING", 0), e("DIT", 1), e("ANCESTORS", 0), e("NDD", 0),
                e("HIT", 0), e("TCC", 1), e("LCC", 1), e("CM", 0),
                e("CM_PAIRS", 0), e("NCM", 0), e("LCOM", 0), e("LCOM_H", 0),
                e("IS_STRUCT", 1), e("IS_ENUM", 0), e("IS_INTERFACE", 0),
                e("IS_ABSTRACT", 0), e("IS_EXPORTED", 1), e("ATTR", 0),
                e("ACCESSED_TYPES", 0), e("ATFD_MAX", 0), e("FDP_MAX", 0),
                e("LAA_MIN", 1), e("RFC", 0), e("NOO", 0), e("NOO_SUPERCLASS", 0),
                e("NOI", 0), e("INHERITED_USED", 0), e("INHERITED_OPS_USED", 0),
                e("INHERITED_FIELDS", 0), e("DELEGATIONS", 0),
                e("UNUSED_MEMBERS", 0), e("CLIENT_CLASSES", 0),
                e("AFFECTED_CALLERS", 0), e("SHARED_ATTRIBUTES", 0),
                e("CPFD", 0), e("AFD", 0), e("CLUMP_PARAMS", 0), e("CBO", 0),
                e("FANOUT", 0), e("FANIN", 0), e("DUP_LINES", 0),
                e("DUP_LINES_LOCAL", 0), e("DUP_LINES_SIBLING", 0),
                e("DUP_RATIO", 0), e("GAGD", 0),
                e("CROSS_PACKAGE_GLOBAL_ACCESSES", 0), e("UNUSED_IMPORTS", 0)));

        // The constructor of the structure takes two parameters and is
        // called by nobody.
        assertValues(metrics.get("simple.Point.new(2)"), Map.ofEntries(
                e("ATFD", 0), e("ATFD_W", 0), e("CALLERS", 0), e("CHAIN_LENGTH", 0),
                e("CYCLO", 1), e("FDP", 0), e("GLOBAL_ACCESSES", 0), e("LAA", 1),
                e("LOC", 3), e("MAX_NESTING", 0), e("NLOC", 3), e("NPARAM", 2),
                e("RECURSIVE", 0)));

        // The member that reads the two attributes of its own type is
        // called by the implementation of the promise.
        assertValues(metrics.get("simple.Point.norm(0)"), Map.ofEntries(
                e("ATFD", 0), e("ATFD_W", 0), e("CALLERS", 1), e("CHAIN_LENGTH", 0),
                e("CYCLO", 1), e("FDP", 0), e("GLOBAL_ACCESSES", 0), e("LAA", 1),
                e("LOC", 3), e("MAX_NESTING", 0), e("NLOC", 3), e("NPARAM", 0),
                e("RECURSIVE", 0)));

        // The member that keeps the promise calls the member that reads
        // the attributes.
        assertValues(metrics.get("simple.Point.start(0)"), Map.ofEntries(
                e("ATFD", 0), e("ATFD_W", 0), e("CALLERS", 0), e("CHAIN_LENGTH", 0),
                e("CYCLO", 1), e("FDP", 0), e("GLOBAL_ACCESSES", 0), e("LAA", 1),
                e("LOC", 3), e("MAX_NESTING", 0), e("NLOC", 3), e("NPARAM", 0),
                e("RECURSIVE", 0)));

        // The free function that counts down has one decision point and
        // calls itself. A member that calls itself is one of its own
        // callers.
        assertValues(metrics.get("simple.countdown(1)"), Map.ofEntries(
                e("ATFD", 0), e("ATFD_W", 0), e("CALLERS", 1), e("CHAIN_LENGTH", 0),
                e("CYCLO", 2), e("FDP", 0), e("GLOBAL_ACCESSES", 0), e("LAA", 1),
                e("LOC", 7), e("MAX_NESTING", 1), e("NLOC", 7), e("NPARAM", 1),
                e("RECURSIVE", 1)));

        // The free function that reads the static of the module reads one
        // global variable.
        assertValues(metrics.get("simple.starts(0)"), Map.ofEntries(
                e("ATFD", 0), e("ATFD_W", 0), e("CALLERS", 0), e("CHAIN_LENGTH", 0),
                e("CYCLO", 1), e("FDP", 0), e("GLOBAL_ACCESSES", 1), e("LAA", 1),
                e("LOC", 3), e("MAX_NESTING", 0), e("NLOC", 3), e("NPARAM", 0),
                e("RECURSIVE", 0)));

        // The two free functions with the same body are no copy: the block
        // of the duplication is five lines long and they are three.
        assertValues(metrics.get("simple.twice_a(1)"), Map.ofEntries(
                e("ATFD", 0), e("ATFD_W", 0), e("CALLERS", 0), e("CHAIN_LENGTH", 0),
                e("CYCLO", 1), e("FDP", 0), e("GLOBAL_ACCESSES", 0), e("LAA", 1),
                e("LOC", 3), e("MAX_NESTING", 0), e("NLOC", 3), e("NPARAM", 1),
                e("RECURSIVE", 0)));

        // The free function with the two loops and the branch of the
        // sample is the longest one.
        assertValues(metrics.get("simple.digital_root(1)"), Map.ofEntries(
                e("ATFD", 0), e("ATFD_W", 0), e("CALLERS", 0), e("CHAIN_LENGTH", 0),
                e("CYCLO", 4), e("FDP", 0), e("GLOBAL_ACCESSES", 0), e("LAA", 1),
                e("LOC", 13), e("MAX_NESTING", 2), e("NLOC", 13), e("NPARAM", 1),
                e("RECURSIVE", 0)));

        // The free function of the other module is called by the crate
        // root.
        assertValues(metrics.get("simple.helpers.greeting(1)"), Map.ofEntries(
                e("ATFD", 0), e("ATFD_W", 0), e("CALLERS", 1), e("CHAIN_LENGTH", 0),
                e("CYCLO", 1), e("FDP", 0), e("GLOBAL_ACCESSES", 0), e("LAA", 1),
                e("LOC", 3), e("MAX_NESTING", 0), e("NLOC", 3), e("NPARAM", 1),
                e("RECURSIVE", 0)));

        // The crate root holds four types and calls the other module.
        assertValues(metrics.get("simple"), Map.ofEntries(
                e("NOC", 4), e("NOC_TREE", 5), e("IF", 1), e("CE", 1), e("CA", 0),
                e("MAX_DEP_IF", 0), e("A", 0.25), e("DESCENDANT_RATIO", 0),
                e("AVG_NDD", 0), e("AVG_HIT", 0), e("D", 0.25), e("MIF", 0.2),
                e("PACKAGE_LOC", 110), e("PACKAGE_CYCLO", 38)));

        // The other module holds one type and is called by the crate root.
        assertValues(metrics.get("simple.helpers"), Map.ofEntries(
                e("NOC", 1), e("NOC_TREE", 1), e("IF", 0), e("CE", 0), e("CA", 1),
                e("MAX_DEP_IF", -1), e("A", 0), e("DESCENDANT_RATIO", 0),
                e("AVG_NDD", 0), e("AVG_HIT", 0), e("D", 1), e("MIF", 0.5),
                e("PACKAGE_LOC", 3), e("PACKAGE_CYCLO", 1)));

        // The system holds five types, twenty-four members, seventeen
        // free functions and one global variable.
        assertValues(metrics.get("rust-analysis"), Map.ofEntries(
                e("SYS_TYPES", 5), e("SYS_PACKAGES", 2), e("SYS_METHODS", 24),
                e("SYS_FREE_FUNCTIONS", 17), e("SYS_GLOBALS", 1), e("SYS_LOC", 113),
                e("SYS_NLOC", 113), e("SYS_COMPLEXITY", 39),
                e("SYS_AVG_COMPLEXITY", 1.625), e("SYS_ABSTRACTNESS", 0.2),
                e("SYS_AVG_FANOUT", 1.0 / 24.0), e("SYS_CALLS", 9),
                e("SYS_DUPLICATION", 0), e("SYS_TYPE_DEPS", 1),
                e("SYS_PACKAGE_DEPS", 1)));
    }

    @Test
    @DisplayName("the report counts the system the way it was counted by hand")
    void theReportCountsTheSystemTheWayItWasCountedByHand(@TempDir Path dir)
            throws Exception {
        JsonNode root = analyze(dir);

        // The pyramid of the sample: two packages, five types, twenty-four
        // members and seventeen free functions.
        assertValues(root.get("pyramid"), Map.ofEntries(
                e("packages", 2), e("classes", 5), e("methods", 24),
                e("freeFunctions", 17), e("linesOfCode", 113),
                e("cyclomaticComplexity", 39), e("calls", 9), e("fanOut", 1),
                e("classesPerPackage", 2.5), e("methodsPerClass", 4.8),
                e("linesPerMethod", 4.71), e("complexityDensity", 0.3451),
                e("couplingIntensity", 0.38), e("couplingDispersion", 0.04),
                e("averageInheritanceWidth", 0), e("averageInheritanceHeight", 0)));

        JsonNode relations = root.get("relations");
        assertEquals(12.0, relations.get("total").asDouble(), 1e-9,
                "the relations of the report");
        assertEquals(Map.ofEntries(
                e("ACCESS", 4), e("CALL", 4), e("REFER", 2), e("INHERIT", 1),
                e("GLOBAL_ACCESS", 1)),
                doubles(relations.get("byKind")), "the relations by kind");
        assertEquals(List.of(
                "ACCESS simple.Point.norm(0) -> simple.Point.x",
                "ACCESS simple.Point.norm(0) -> simple.Point.y",
                "ACCESS simple.Stack.len(0) -> simple.Stack.items",
                "ACCESS simple.Stack.push(1) -> simple.Stack.items",
                "CALL simple.Point.start(0) -> simple.Point.norm(0)",
                "CALL simple.countdown(1) -> simple.countdown(1)",
                "CALL simple.hello(0) -> simple.helpers.greeting(1)",
                "CALL simple.twice_with_a_macro(1) -> simple.double(0)",
                "GLOBAL_ACCESS simple.starts(0) -> simple.STARTS",
                "INHERIT simple.Point -> simple.Startable",
                "REFER simple.Point.new(2) -> simple.Point",
                "REFER simple.size_of(1) -> simple.State"),
                edgesOf(relations), "the edges of the report");

        JsonNode packages = root.get("packages");
        assertEquals(2, packages.get("count").asInt(),
                "the packages of the report");
        JsonNode items = packages.get("items");
        assertEquals(2, items.size(),
                "the packages of the report");
        JsonNode crate = items.get(0);
        assertEquals("simple", crate.get("fqn").asText(),
                "the name of the package");
        assertEquals("PACKAGE", crate.get("kind").asText(),
                "the kind of the package");
        assertEquals(new LinkedHashSet<>(List.of(
                "simple.Point",
                "simple.State",
                "simple.Startable",
                "simple.Stack")),
                texts(crate.get("types")),
                "the types of the package");
        assertEquals(16, crate.get("freeFunctions").size(),
                "the free functions of the package");
        assertEquals(1, crate.get("globals").size(),
                "the global variables of the package");
        assertEquals("simple.STARTS", crate.get("globals").get(0).get("fqn").asText(),
                "the global variable of the package");
        JsonNode other = items.get(1);
        assertEquals("simple.helpers", other.get("fqn").asText(),
                "the name of the other package");
        assertEquals(new LinkedHashSet<>(List.of("simple.helpers.Value")),
                texts(other.get("types")),
                "the types of the other package");
        assertEquals(1, other.get("freeFunctions").size(),
                "the free functions of the other package");
        assertEquals(0, other.get("globals").size(),
                "the global variables of the other package");

        // The model holds no gap: the type of the standard library that
        // the entries function takes is not a type the project should
        // hold, and its absence is not a gap of the model.
        JsonNode completeness = root.get("modelCompleteness");
        assertEquals(15.0, completeness.get("totalReferences").asDouble(), 1e-9,
                "the references of the model");
        assertEquals(0.0, completeness.get("unresolvedReferences").asDouble(), 1e-9,
                "the references that were not found");
        assertEquals(1.0, completeness.get("resolutionRatio").asDouble(), 1e-9,
                "the share of the resolved references");
        assertEquals(Map.ofEntries(
                e("TYPE", 3), e("FIELD", 6), e("CALL", 4), e("INHERIT", 1),
                e("GLOBAL", 1)),
                totalsOf(completeness.get("byKind")), "the references by kind");
        assertEquals(Map.ofEntries(
                e("TYPE", 0), e("FIELD", 0), e("CALL", 0), e("INHERIT", 0),
                e("GLOBAL", 0)),
                unresolvedOf(completeness.get("byKind")),
                "the references that were not found, by kind");
    }

    @Test
    @DisplayName("the report finds the flaws that are there")
    void theReportFindsTheFlawsThatAreThere(@TempDir Path dir) throws Exception {
        JsonNode root = analyze(dir);
        JsonNode flaws = root.get("flaws");
        assertEquals(2, flaws.size(),
                "the flaws of the report");

        // The structure holds three attributes and no behaviour: it is a
        // data class.
        JsonNode dataClass = flawOf(flaws, "DATA_CLASS");
        assertEquals("simple.Point", dataClass.get("entity").asText(),
                "the entity of the flaw");
        assertEquals("LOW", dataClass.get("severity").asText(),
                "the severity of the flaw");
        assertEquals(0.4, dataClass.get("score").asDouble(), 1e-9,
                "the score of the flaw");
        assertEquals(Map.ofEntries(
                e("noa", 3), e("nom_nonacc", 2), e("wmc_sub", 2)),
                doubles(dataClass.get("evidence")), "the evidence of the flaw");
        assertEquals(List.of(
                "noa >= 3.0",
                "nom_nonacc <= 2.0",
                "wmc_sub <= 3.0"),
                conditionsOf(dataClass.get("trace")), "the conditions of the criterion");
        for (JsonNode step : dataClass.get("trace")) {
            assertTrue(step.get("passed").asBoolean(),
                    "the condition " + step.get("condition").asText());
        }

        // The other module is a leaf of the package tree and it is
        // concrete: it breaks the stable abstraction principle.
        JsonNode sap = flawOf(flaws, "SAP_BREAKER");
        assertEquals("simple.helpers", sap.get("entity").asText(),
                "the entity of the flaw");
        assertEquals("HIGH", sap.get("severity").asText(),
                "the severity of the flaw");
        assertEquals(6.0, sap.get("score").asDouble(), 1e-9,
                "the score of the flaw");
        assertEquals(Map.ofEntries(
                e("ce", 0), e("ca", 1), e("a", 0), e("if", 0)),
                doubles(sap.get("evidence")), "the evidence of the flaw");
        assertEquals(List.of(
                "(ce + ca) > 0.0",
                "abs(((a + if) - 1.0)) > 0.3"),
                conditionsOf(sap.get("trace")), "the conditions of the criterion");
        for (JsonNode step : sap.get("trace")) {
            assertTrue(step.get("passed").asBoolean(),
                    "the condition " + step.get("condition").asText());
        }

        assertEquals(Map.ofEntries(
                e("DATA_CLASS", 1), e("SAP_BREAKER", 1)),
                doubles(root.get("flawCounts")), "the flaws by type");

        JsonNode qdi = root.get("qdi");
        assertValues(qdi, Map.of(
                "total", 6.4,
                "normalizedPerKloc", 56.64,
                "totalLoc", 113.0));
        assertEquals(Map.ofEntries(
                e("DATA_CLASS", 0.4), e("SAP_BREAKER", 6.0)),
                doubles(qdi.get("byFlawType")), "the flaws by type");
        assertEquals(Map.ofEntries(
                e("COUPLING", 6.0), e("ENCAPSULATION", 6.4)),
                doubles(qdi.get("byDesignProperty")), "the flaws by property");
        assertEquals(Map.ofEntries(
                e("REUSABILITY", 3.1), e("MAINTAINABILITY", 4.96)),
                doubles(qdi.get("byQualityAttribute")), "the flaws by attribute");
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
                "--lang", "rust",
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

    /** One measure of the truth, as an entry of a map. */
    private static Map.Entry<String, Double> e(String key, double value) {
        return Map.entry(key, value);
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

    /** The counts of the references of the model that were not found, by kind. */
    private static Map<String, Double> unresolvedOf(JsonNode byKind) {
        Map<String, Double> totals = new LinkedHashMap<>();
        byKind.fields().forEachRemaining(entry ->
                totals.put(entry.getKey(), entry.getValue().get("unresolved").asDouble()));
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

    /** The flaw of a kind, or a failure. */
    private static JsonNode flawOf(JsonNode flaws, String id) {
        for (JsonNode flaw : flaws) {
            if (id.equals(flaw.get("flawId").asText())) {
                return flaw;
            }
        }
        throw new AssertionError("the report holds no flaw named " + id);
    }
}