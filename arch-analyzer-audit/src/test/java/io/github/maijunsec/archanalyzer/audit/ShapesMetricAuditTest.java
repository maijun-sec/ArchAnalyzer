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

package io.github.maijunsec.archanalyzer.audit;

import io.github.maijunsec.archanalyzer.core.analysis.Analyzer;
import io.github.maijunsec.archanalyzer.core.frontend.FrontendRegistry;
import io.github.maijunsec.archanalyzer.core.frontend.ParseRequest;
import io.github.maijunsec.archanalyzer.core.frontend.SourceFrontend;
import io.github.maijunsec.archanalyzer.core.metrics.MetricCalculator;
import io.github.maijunsec.archanalyzer.core.metrics.MetricContext;
import io.github.maijunsec.archanalyzer.core.metrics.MetricRegistry;
import io.github.maijunsec.archanalyzer.core.model.BehaviouralNode;
import io.github.maijunsec.archanalyzer.core.model.ModelEntity;
import io.github.maijunsec.archanalyzer.core.model.PackageNode;
import io.github.maijunsec.archanalyzer.core.model.SystemEntity;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The audit of the measures on the shapes program: the same program in eight languages,
 * measure by measure.
 *
 * <p>The first program of the audit is small: two types and a collaborator. The program
 * of this test is the second one, and it holds the shapes that the first one does not
 * have: a hierarchy of three types, a contract and the type that keeps it, an
 * enumeration, the counter of the module, a recursion, two members with the same body
 * and a call across the packages. Every measure of the registry is measured on it, so a
 * measure that the first program does not exercise is exercised here.
 *
 * <p>The table below holds the value of every measure of every entity of the program, for
 * the eight languages. The column of Java is the truth counted by hand: the program holds
 * ten types and ten members, the base of the hierarchy is abstract and holds the state,
 * the middle calls the member of the base and the leaf calls the member of the middle,
 * the recursion holds a decision and calls itself, the two members of the twin have the
 * same body, and the application calls the counter and the contract of the other package.
 * The other columns record the behaviour of the other languages, and every difference from
 * the column of Java is a fact of the language, not a difference in the measure:
 *
 * <ul>
 *   <li>Java, TypeScript, ArkTS and Kotlin have an enumeration, so the kind of the colour is
 *       the kind of an enumeration. Python has no enumeration type: the colour is a class
 *       that derives from the enumeration of the standard library. Go has no enumeration
 *       either: the colour is a type of an integer. JavaScript has no enumeration at all:
 *       an object of constants is not a type, so the program holds nine types and not ten.
 *       The column of JavaScript of the colour is therefore empty.</li>
 *   <li>Java has no module level variable, so the state of the module is a static attribute
 *       of the type that owns it: the system holds no global and the counter holds an
 *       attribute. The other languages keep the counter of the module in a variable of the
 *       module, and Go writes the three colours as constants, so its system holds four
 *       globals and not one.</li>
 *   <li>Java, TypeScript, ArkTS and Kotlin have an interface, so the contract is one. Python,
 *       C++, Go and JavaScript have no interface, so the contract is a class.</li>
 *   <li>Python writes the constructor of the base down, so it is a member of the type and
 *       the measures that count the members count it. C++ writes a destructor for every
 *       type, so it has two members more than the others. Kotlin writes an accessor for
 *       every property and a constructor for every type, so it has nine members more.</li>
 *   <li>Java, TypeScript, ArkTS and Kotlin can write an abstract class, so the base of the
 *       hierarchy is abstract. The other languages cannot.</li>
 *   <li>JavaScript does not state the type of a parameter, so the compiler cannot tell which
 *       type the receiver of a call belongs to, and the measures of the coupling of the types
 *       stay at zero. This is a fact of the language: the frontend does not guess, because a
 *       guess would invent couplings that the code does not have. The application lives in a
 *       package of its own and imports the package of the core, so the package graph follows
 *       the import, and the measures of the coupling of the packages count the dependency
 *       that the import states even when the types it names stay out of the model.</li>
 *   <li>Go writes its types as structures, so the eight types of the program are structures
 *       and not classes, and it writes the name of a type with a capital letter, so they
 *       are exported. Rust writes its types as structures and exports them with the
 *       {@code pub} keyword, so its ten types are exported as well.</li>
 *   <li>Python reads the global data of the module with the parse tree and not with a text
 *       scan, so the counter of the module is read as a global and the measure of the
 *       global accesses is one.</li>
 * </ul>
 *
 * <p>The test does not only compare the languages with one another. It also checks that every
 * measure of the registry is in the table, so that a measure that is added later cannot enter
 * the tool without a value to be compared against.
 */
class ShapesMetricAuditTest {

    /** The languages of the audit, in the order of the columns of the table. */
    private static final List<String> LANGUAGES = List.of(
            "java", "python", "cxx", "typescript", "javascript", "arkts", "kotlin", "go", "rust");

    /** The entities of the program that the audit looks at. */
    private static final List<String> ROLES = List.of(
            "system", "pkg:core",
            "type:Base", "type:Middle", "type:Leaf", "type:Contract", "type:ContractImpl",
            "type:Color", "type:Counter", "type:Recur", "type:Twin", "type:App",
            "method:Base.value", "method:Middle.twice", "method:Recur.fact",
            "method:Twin.one", "method:Counter.bump", "method:App.use");

    /**
     * The number of the cells of the table that differ from the column of Java, per
     * language. A language that starts or stops differing has to be written down in the
     * documentation of the audit.
     */
    private static final Map<String, Integer> DIFFERING = Map.of(
            "java", 0, "python", 85, "cxx", 73, "typescript", 20,
            "javascript", 49, "arkts", 20, "kotlin", 97, "go", 71, "rust", 75);

    /** The measures of the model. */
    private static final MetricRegistry REGISTRY = Analyzer.defaultMetrics();

    /** The value of every measure of every entity of the program, per language. */
    private static final Map<String, double[]> TABLE = table();

    /**
     * The table of the program, measure by measure.
     *
     * <p>The table is filled one measure at a time and not in one call: a call
     * with hundreds of arguments makes the compiler guess the type of every one
     * of them, and the guess takes minutes.
     */
    private static Map<String, double[]> table() {
        Map<String, double[]> table = new LinkedHashMap<>();
        table.put("system|SYS_TYPES", new double[] {10.0,10.0,10.0,10.0,9.0,10.0,10.0,10.0,10.0});
        table.put("system|SYS_PACKAGES", new double[] {2.0,2.0,3.0,4.0,4.0,4.0,4.0,2.0,4.0});
        table.put("system|SYS_METHODS", new double[] {10.0,11.0,12.0,10.0,10.0,10.0,19.0,10.0,10.0});
        table.put("system|SYS_FREE_FUNCTIONS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("system|SYS_GLOBALS", new double[] {0.0,1.0,1.0,1.0,2.0,1.0,1.0,4.0,1.0});
        table.put("system|SYS_LOC", new double[] {42.0,36.0,44.0,42.0,44.0,42.0,43.0,41.0,44.0});
        table.put("system|SYS_NLOC", new double[] {42.0,36.0,44.0,42.0,44.0,42.0,43.0,41.0,44.0});
        table.put("system|SYS_COMPLEXITY", new double[] {11.0,12.0,13.0,11.0,11.0,11.0,20.0,11.0,11.0});
        table.put("system|SYS_AVG_COMPLEXITY", new double[] {1.1,1.0909090909090908,1.0833333333333333,1.1,1.1,1.1,1.0526315789473684,1.1,1.1});
        table.put("system|SYS_ABSTRACTNESS", new double[] {0.2,0.0,0.1,0.2,0.0,0.2,0.2,0.1,0.1});
        table.put("system|SYS_AVG_FANOUT", new double[] {0.5, 0.45454545454545453, 0.4166666666666667, 0.5, 0.5, 0.5, 0.2631578947368421, 0.5, 0.5});
        table.put("system|SYS_CALLS", new double[] {5.0, 5.0, 5.0, 5.0, 5.0, 5.0, 5.0, 5.0, 5.0});
        table.put("system|SYS_DUPLICATION", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("system|SYS_TYPE_DEPS", new double[] {5.0, 5.0, 5.0, 5.0, 5.0, 5.0, 5.0, 5.0, 5.0});
        table.put("system|SYS_PACKAGE_DEPS", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("pkg:core|NOC", new double[] {9.0,9.0,9.0,9.0,8.0,9.0,9.0,9.0,9.0});
        table.put("pkg:core|NOC_TREE", new double[] {9.0,9.0,9.0,9.0,8.0,9.0,9.0,9.0,9.0});
        table.put("pkg:core|IF", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("pkg:core|CE", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("pkg:core|CA", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("pkg:core|MAX_DEP_IF", new double[] {-1.0,-1.0,-1.0,-1.0,-1.0,-1.0,-1.0,-1.0,-1.0});
        table.put("pkg:core|A", new double[] {0.2222222222222222,0.0,0.1111111111111111,0.2222222222222222,0.0,0.2222222222222222,0.2222222222222222,0.1111111111111111,0.1111111111111111});
        table.put("pkg:core|DESCENDANT_RATIO", new double[] {0.2222222222222222,0.3333333333333333,0.3333333333333333,0.2222222222222222,0.375,0.2222222222222222,0.2222222222222222,0.0,0.0});
        table.put("pkg:core|AVG_NDD", new double[] {0.2222222222222222,0.3333333333333333,0.3333333333333333,0.2222222222222222,0.375,0.2222222222222222,0.2222222222222222,0.0,0.0});
        table.put("pkg:core|AVG_HIT", new double[] {0.2857142857142857,0.5,0.5,0.2857142857142857,0.6,0.2857142857142857,0.2857142857142857,0.0,0.0});
        table.put("pkg:core|D", new double[] {0.7777777777777778,1.0,0.8888888888888888,0.7777777777777778,1.0,0.7777777777777778,0.7777777777777778,0.8888888888888888,0.8888888888888888});
        table.put("pkg:core|MIF", new double[] {0.1,0.1,0.1,0.1,0.1111111111111111,0.1,0.1,0.1,0.1});
        table.put("pkg:core|PACKAGE_LOC", new double[] {39.0,34.0,41.0,39.0,41.0,39.0,40.0,38.0,41.0});
        table.put("pkg:core|PACKAGE_CYCLO", new double[] {10.0,11.0,12.0,10.0,10.0,10.0,18.0,10.0,10.0});
        table.put("pkg:core|PACKAGE_ATTRIBUTES", new double[] {5.0,5.0,5.0,5.0,3.0,5.0,5.0,7.0,4.0});
        table.put("pkg:core|PACKAGE_METHODS", new double[] {9.0,10.0,11.0,9.0,9.0,9.0,17.0,9.0,9.0});
        table.put("pkg:core|DUP_LINES_PACKAGE", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Base|NOM", new double[] {1.0,2.0,2.0,1.0,1.0,1.0,3.0,1.0,1.0});
        table.put("type:Base|NOA", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:Base|NOPUBM", new double[] {1.0,2.0,2.0,1.0,1.0,1.0,3.0,1.0,1.0});
        table.put("type:Base|NOM_ACC", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,1.0,1.0,1.0});
        table.put("type:Base|NOM_NONACC", new double[] {1.0,2.0,2.0,1.0,1.0,1.0,2.0,0.0,0.0});
        table.put("type:Base|WMC", new double[] {1.0,2.0,2.0,1.0,1.0,1.0,3.0,1.0,1.0});
        table.put("type:Base|WMC_SUB", new double[] {1.0,2.0,2.0,1.0,1.0,1.0,2.0,0.0,0.0});
        table.put("type:Base|CYCLO", new double[] {1.0,2.0,2.0,1.0,1.0,1.0,3.0,1.0,1.0});
        table.put("type:Base|WOC", new double[] {1.0,2.0,2.0,1.0,1.0,1.0,3.0,1.0,1.0});
        table.put("type:Base|LOC", new double[] {3.0,4.0,4.0,3.0,3.0,3.0,4.0,3.0,3.0});
        table.put("type:Base|TCC", new double[] {1.0,1.0,0.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:Base|LCC", new double[] {1.0,1.0,0.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:Base|CBO", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:Base|FANOUT", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Base|FANIN", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:Base|AFD", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Base|ATFD_MAX", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Base|FDP_MAX", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Base|LAA_MIN", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:Base|DIT", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:Base|ANCESTORS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Base|NDD", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,0.0,0.0});
        table.put("type:Base|HIT", new double[] {2.0,2.0,2.0,2.0,2.0,2.0,2.0,0.0,0.0});
        table.put("type:Base|IS_INTERFACE", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Base|IS_ABSTRACT", new double[] {1.0,0.0,0.0,1.0,0.0,1.0,1.0,0.0,0.0});
        table.put("type:Base|IS_ENUM", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Base|IS_STRUCT", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,1.0,1.0});
        table.put("type:Base|IS_EXPORTED", new double[] {0.0,0.0,0.0,1.0,1.0,1.0,0.0,1.0,1.0});
        table.put("type:Base|UNUSED_IMPORTS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Base|GAGD", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Base|CROSS_PACKAGE_GLOBAL_ACCESSES", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Base|NLOC", new double[] {3.0,4.0,4.0,3.0,3.0,3.0,4.0,3.0,3.0});
        table.put("type:Base|MAX_LOC", new double[] {3.0,2.0,3.0,3.0,3.0,3.0,3.0,3.0,3.0});
        table.put("type:Base|AVG_LOC", new double[] {3.0,2.0,2.0,3.0,3.0,3.0,1.3333333333333333,3.0,3.0});
        table.put("type:Base|MAX_CYCLO", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:Base|AVG_CYCLO", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:Base|MAX_NESTING", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Base|NSTATIC", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Base|NSTATIC_FIELDS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Base|RFC", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Base|NOO", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Base|NOO_SUPERCLASS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Base|NOI", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Base|NNEW", new double[] {1.0,1.0,2.0,1.0,1.0,1.0,2.0,1.0,1.0});
        table.put("type:Base|INHERITED_USED", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Base|INHERITED_OPS_USED", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Base|ATTR", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:Base|ACCESSED_TYPES", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Base|CPFD", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Base|DELEGATIONS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Base|DUP_LINES", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Base|DUP_LINES_LOCAL", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Base|DUP_LINES_SIBLING", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Base|DUP_RATIO", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Base|CLIENT_CLASSES", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:Base|INDIRECT_DEPS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Base|UNUSED_MEMBERS", new double[] {0.0,0.0,1.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Base|AFFECTED_CALLERS", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:Base|SHARED_ATTRIBUTES", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Base|INHERITED_FIELDS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Base|INHERITED_MEMBERS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Base|INHERITED_REFUSED", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Base|CM_PAIRS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,1.0,0.0,0.0});
        table.put("type:Base|CM", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,2.0,0.0,0.0});
        table.put("type:Base|NCM", new double[] {1.0,1.0,2.0,1.0,1.0,1.0,0.0,1.0,1.0});
        table.put("type:Base|LCOM", new double[] {0.0,0.0,1.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Base|LCOM_H", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,0.0,1.0,1.0});
        table.put("type:Base|CLUMP_PARAMS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Base|NPA", new double[] {0.0,1.0,1.0,0.0,1.0,0.0,0.0,0.0,0.0});
        table.put("type:Base|NIF", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Middle|NOM", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,2.0,1.0,1.0});
        table.put("type:Middle|NOA", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,1.0,1.0});
        table.put("type:Middle|NOPUBM", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,2.0,1.0,1.0});
        table.put("type:Middle|NOM_ACC", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Middle|NOM_NONACC", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,2.0,1.0,1.0});
        table.put("type:Middle|WMC", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,2.0,1.0,1.0});
        table.put("type:Middle|WMC_SUB", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,2.0,1.0,1.0});
        table.put("type:Middle|CYCLO", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,2.0,1.0,1.0});
        table.put("type:Middle|WOC", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,2.0,1.0,1.0});
        table.put("type:Middle|LOC", new double[] {3.0,2.0,3.0,3.0,3.0,3.0,3.0,3.0,3.0});
        table.put("type:Middle|TCC", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:Middle|LCC", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:Middle|CBO", new double[] {2.0,2.0,2.0,2.0,2.0,2.0,2.0,2.0,2.0});
        table.put("type:Middle|FANOUT", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:Middle|FANIN", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:Middle|AFD", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Middle|ATFD_MAX", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Middle|FDP_MAX", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Middle|LAA_MIN", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:Middle|DIT", new double[] {2.0,2.0,2.0,2.0,2.0,2.0,2.0,1.0,1.0});
        table.put("type:Middle|ANCESTORS", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,0.0,0.0});
        table.put("type:Middle|NDD", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,0.0,0.0});
        table.put("type:Middle|HIT", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,0.0,0.0});
        table.put("type:Middle|IS_INTERFACE", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Middle|IS_ABSTRACT", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Middle|IS_ENUM", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Middle|IS_STRUCT", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,1.0,1.0});
        table.put("type:Middle|IS_EXPORTED", new double[] {0.0,0.0,0.0,1.0,1.0,1.0,0.0,1.0,1.0});
        table.put("type:Middle|UNUSED_IMPORTS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Middle|GAGD", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Middle|CROSS_PACKAGE_GLOBAL_ACCESSES", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Middle|NLOC", new double[] {3.0,2.0,3.0,3.0,3.0,3.0,3.0,3.0,3.0});
        table.put("type:Middle|MAX_LOC", new double[] {3.0,2.0,3.0,3.0,3.0,3.0,3.0,3.0,3.0});
        table.put("type:Middle|AVG_LOC", new double[] {3.0,2.0,3.0,3.0,3.0,3.0,1.5,3.0,3.0});
        table.put("type:Middle|MAX_CYCLO", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:Middle|AVG_CYCLO", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:Middle|MAX_NESTING", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Middle|NSTATIC", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Middle|NSTATIC_FIELDS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Middle|RFC", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:Middle|NOO", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Middle|NOO_SUPERCLASS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Middle|NOI", new double[] {1.0,1.0,2.0,1.0,1.0,1.0,2.0,0.0,0.0});
        table.put("type:Middle|NNEW", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:Middle|INHERITED_USED", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Middle|INHERITED_OPS_USED", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,0.0,0.0});
        table.put("type:Middle|ATTR", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,1.0});
        table.put("type:Middle|ACCESSED_TYPES", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Middle|CPFD", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Middle|DELEGATIONS", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,0.0});
        table.put("type:Middle|DUP_LINES", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Middle|DUP_LINES_LOCAL", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Middle|DUP_LINES_SIBLING", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Middle|DUP_RATIO", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Middle|CLIENT_CLASSES", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:Middle|INDIRECT_DEPS", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:Middle|UNUSED_MEMBERS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Middle|AFFECTED_CALLERS", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:Middle|SHARED_ATTRIBUTES", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Middle|INHERITED_FIELDS", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,0.0,0.0});
        table.put("type:Middle|INHERITED_MEMBERS", new double[] {2.0,2.0,3.0,2.0,2.0,2.0,3.0,0.0,0.0});
        table.put("type:Middle|INHERITED_REFUSED", new double[] {1.0,1.0,2.0,1.0,1.0,1.0,2.0,0.0,0.0});
        table.put("type:Middle|CM_PAIRS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Middle|CM", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Middle|NCM", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:Middle|LCOM", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Middle|LCOM_H", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:Middle|CLUMP_PARAMS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Middle|NPA", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,1.0,0.0});
        table.put("type:Middle|NIF", new double[] {1.0,0.0,0.0,1.0,0.0,1.0,1.0,0.0,0.0});
        table.put("type:Leaf|NOM", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,2.0,1.0,1.0});
        table.put("type:Leaf|NOA", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,1.0,1.0});
        table.put("type:Leaf|NOPUBM", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,2.0,1.0,1.0});
        table.put("type:Leaf|NOM_ACC", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Leaf|NOM_NONACC", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,2.0,1.0,1.0});
        table.put("type:Leaf|WMC", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,2.0,1.0,1.0});
        table.put("type:Leaf|WMC_SUB", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,2.0,1.0,1.0});
        table.put("type:Leaf|CYCLO", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,2.0,1.0,1.0});
        table.put("type:Leaf|WOC", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,2.0,1.0,1.0});
        table.put("type:Leaf|LOC", new double[] {3.0,2.0,3.0,3.0,3.0,3.0,3.0,3.0,3.0});
        table.put("type:Leaf|TCC", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:Leaf|LCC", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:Leaf|CBO", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:Leaf|FANOUT", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:Leaf|FANIN", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Leaf|AFD", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Leaf|ATFD_MAX", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Leaf|FDP_MAX", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Leaf|LAA_MIN", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:Leaf|DIT", new double[] {3.0,3.0,3.0,3.0,3.0,3.0,3.0,1.0,1.0});
        table.put("type:Leaf|ANCESTORS", new double[] {2.0,2.0,2.0,2.0,2.0,2.0,2.0,0.0,0.0});
        table.put("type:Leaf|NDD", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Leaf|HIT", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Leaf|IS_INTERFACE", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Leaf|IS_ABSTRACT", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Leaf|IS_ENUM", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Leaf|IS_STRUCT", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,1.0,1.0});
        table.put("type:Leaf|IS_EXPORTED", new double[] {0.0,0.0,0.0,1.0,1.0,1.0,0.0,1.0,1.0});
        table.put("type:Leaf|UNUSED_IMPORTS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Leaf|GAGD", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Leaf|CROSS_PACKAGE_GLOBAL_ACCESSES", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Leaf|NLOC", new double[] {3.0,2.0,3.0,3.0,3.0,3.0,3.0,3.0,3.0});
        table.put("type:Leaf|MAX_LOC", new double[] {3.0,2.0,3.0,3.0,3.0,3.0,3.0,3.0,3.0});
        table.put("type:Leaf|AVG_LOC", new double[] {3.0,2.0,3.0,3.0,3.0,3.0,1.5,3.0,3.0});
        table.put("type:Leaf|MAX_CYCLO", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:Leaf|AVG_CYCLO", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:Leaf|MAX_NESTING", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Leaf|NSTATIC", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Leaf|NSTATIC_FIELDS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Leaf|RFC", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:Leaf|NOO", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Leaf|NOO_SUPERCLASS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Leaf|NOI", new double[] {2.0,2.0,3.0,2.0,2.0,2.0,3.0,0.0,0.0});
        table.put("type:Leaf|NNEW", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:Leaf|INHERITED_USED", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Leaf|INHERITED_OPS_USED", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,0.0,0.0});
        table.put("type:Leaf|ATTR", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,1.0});
        table.put("type:Leaf|ACCESSED_TYPES", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Leaf|CPFD", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Leaf|DELEGATIONS", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,0.0});
        table.put("type:Leaf|DUP_LINES", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Leaf|DUP_LINES_LOCAL", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Leaf|DUP_LINES_SIBLING", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Leaf|DUP_RATIO", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Leaf|CLIENT_CLASSES", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Leaf|INDIRECT_DEPS", new double[] {2.0,2.0,2.0,2.0,2.0,2.0,2.0,2.0,2.0});
        table.put("type:Leaf|UNUSED_MEMBERS", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:Leaf|AFFECTED_CALLERS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Leaf|SHARED_ATTRIBUTES", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Leaf|INHERITED_FIELDS", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,0.0,0.0});
        table.put("type:Leaf|INHERITED_MEMBERS", new double[] {3.0,3.0,4.0,3.0,3.0,3.0,4.0,0.0,0.0});
        table.put("type:Leaf|INHERITED_REFUSED", new double[] {2.0,2.0,3.0,2.0,2.0,2.0,3.0,0.0,0.0});
        table.put("type:Leaf|CM_PAIRS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Leaf|CM", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Leaf|NCM", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:Leaf|LCOM", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Leaf|LCOM_H", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:Leaf|CLUMP_PARAMS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Leaf|NPA", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,1.0,0.0});
        table.put("type:Leaf|NIF", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Contract|NOM", new double[] {1.0,1.0,2.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:Contract|NOA", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Contract|NOPUBM", new double[] {0.0,1.0,2.0,1.0,1.0,1.0,1.0,1.0,0.0});
        table.put("type:Contract|NOM_ACC", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Contract|NOM_NONACC", new double[] {1.0,1.0,2.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:Contract|WMC", new double[] {1.0,1.0,2.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:Contract|WMC_SUB", new double[] {1.0,1.0,2.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:Contract|CYCLO", new double[] {1.0,1.0,2.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:Contract|WOC", new double[] {1.0,1.0,2.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:Contract|LOC", new double[] {1.0,2.0,2.0,1.0,3.0,1.0,1.0,0.0,1.0});
        table.put("type:Contract|TCC", new double[] {1.0,1.0,0.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:Contract|LCC", new double[] {1.0,1.0,0.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:Contract|CBO", new double[] {1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0});
        table.put("type:Contract|FANOUT", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Contract|FANIN", new double[] {2.0, 2.0, 2.0, 2.0, 2.0, 2.0, 2.0, 2.0, 2.0});
        table.put("type:Contract|AFD", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Contract|ATFD_MAX", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Contract|FDP_MAX", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Contract|LAA_MIN", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:Contract|DIT", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:Contract|ANCESTORS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Contract|NDD", new double[] {0.0,1.0,1.0,0.0,1.0,0.0,0.0,0.0,0.0});
        table.put("type:Contract|HIT", new double[] {0.0,1.0,1.0,0.0,1.0,0.0,0.0,0.0,0.0});
        table.put("type:Contract|IS_INTERFACE", new double[] {1.0,0.0,0.0,1.0,0.0,1.0,1.0,1.0,1.0});
        table.put("type:Contract|IS_ABSTRACT", new double[] {1.0,0.0,1.0,1.0,0.0,1.0,1.0,1.0,1.0});
        table.put("type:Contract|IS_ENUM", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Contract|IS_STRUCT", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Contract|IS_EXPORTED", new double[] {0.0,0.0,0.0,1.0,1.0,1.0,0.0,1.0,1.0});
        table.put("type:Contract|UNUSED_IMPORTS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Contract|GAGD", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Contract|CROSS_PACKAGE_GLOBAL_ACCESSES", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Contract|NLOC", new double[] {1.0,2.0,2.0,1.0,3.0,1.0,1.0,0.0,1.0});
        table.put("type:Contract|MAX_LOC", new double[] {1.0,2.0,1.0,1.0,3.0,1.0,1.0,0.0,1.0});
        table.put("type:Contract|AVG_LOC", new double[] {1.0,2.0,1.0,1.0,3.0,1.0,1.0,0.0,1.0});
        table.put("type:Contract|MAX_CYCLO", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:Contract|AVG_CYCLO", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:Contract|MAX_NESTING", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Contract|NSTATIC", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Contract|NSTATIC_FIELDS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Contract|RFC", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Contract|NOO", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Contract|NOO_SUPERCLASS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Contract|NOI", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Contract|NNEW", new double[] {1.0,1.0,2.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:Contract|INHERITED_USED", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Contract|INHERITED_OPS_USED", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Contract|ATTR", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Contract|ACCESSED_TYPES", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Contract|CPFD", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Contract|DELEGATIONS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Contract|DUP_LINES", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Contract|DUP_LINES_LOCAL", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Contract|DUP_LINES_SIBLING", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Contract|DUP_RATIO", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Contract|CLIENT_CLASSES", new double[] {1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0});
        table.put("type:Contract|INDIRECT_DEPS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Contract|UNUSED_MEMBERS", new double[] {0.0, 0.0, 1.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0});
        table.put("type:Contract|AFFECTED_CALLERS", new double[] {1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0});
        table.put("type:Contract|SHARED_ATTRIBUTES", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Contract|INHERITED_FIELDS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Contract|INHERITED_MEMBERS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Contract|INHERITED_REFUSED", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Contract|CM_PAIRS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Contract|CM", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Contract|NCM", new double[] {1.0,1.0,2.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:Contract|LCOM", new double[] {0.0,0.0,1.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Contract|LCOM_H", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:Contract|CLUMP_PARAMS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Contract|NPA", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Contract|NIF", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:ContractImpl|NOM", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,2.0,1.0,1.0});
        table.put("type:ContractImpl|NOA", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:ContractImpl|NOPUBM", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,2.0,1.0,0.0});
        table.put("type:ContractImpl|NOM_ACC", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:ContractImpl|NOM_NONACC", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,2.0,1.0,1.0});
        table.put("type:ContractImpl|WMC", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,2.0,1.0,1.0});
        table.put("type:ContractImpl|WMC_SUB", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,2.0,1.0,1.0});
        table.put("type:ContractImpl|CYCLO", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,2.0,1.0,1.0});
        table.put("type:ContractImpl|WOC", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,2.0,1.0,1.0});
        table.put("type:ContractImpl|LOC", new double[] {3.0,2.0,3.0,3.0,3.0,3.0,3.0,3.0,3.0});
        table.put("type:ContractImpl|TCC", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:ContractImpl|LCC", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:ContractImpl|CBO", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:ContractImpl|FANOUT", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:ContractImpl|FANIN", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:ContractImpl|AFD", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:ContractImpl|ATFD_MAX", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:ContractImpl|FDP_MAX", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:ContractImpl|LAA_MIN", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:ContractImpl|DIT", new double[] {1.0,2.0,2.0,1.0,2.0,1.0,1.0,1.0,1.0});
        table.put("type:ContractImpl|ANCESTORS", new double[] {0.0,1.0,1.0,0.0,1.0,0.0,0.0,0.0,0.0});
        table.put("type:ContractImpl|NDD", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:ContractImpl|HIT", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:ContractImpl|IS_INTERFACE", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:ContractImpl|IS_ABSTRACT", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:ContractImpl|IS_ENUM", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:ContractImpl|IS_STRUCT", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,1.0,1.0});
        table.put("type:ContractImpl|IS_EXPORTED", new double[] {0.0,0.0,0.0,1.0,1.0,1.0,0.0,1.0,1.0});
        table.put("type:ContractImpl|UNUSED_IMPORTS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:ContractImpl|GAGD", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:ContractImpl|CROSS_PACKAGE_GLOBAL_ACCESSES", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:ContractImpl|NLOC", new double[] {3.0,2.0,3.0,3.0,3.0,3.0,3.0,3.0,3.0});
        table.put("type:ContractImpl|MAX_LOC", new double[] {3.0,2.0,3.0,3.0,3.0,3.0,3.0,3.0,3.0});
        table.put("type:ContractImpl|AVG_LOC", new double[] {3.0,2.0,3.0,3.0,3.0,3.0,1.5,3.0,3.0});
        table.put("type:ContractImpl|MAX_CYCLO", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:ContractImpl|AVG_CYCLO", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:ContractImpl|MAX_NESTING", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:ContractImpl|NSTATIC", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:ContractImpl|NSTATIC_FIELDS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:ContractImpl|RFC", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:ContractImpl|NOO", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:ContractImpl|NOO_SUPERCLASS", new double[] {0.0,1.0,1.0,0.0,1.0,0.0,0.0,0.0,0.0});
        table.put("type:ContractImpl|NOI", new double[] {1.0,1.0,2.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:ContractImpl|NNEW", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:ContractImpl|INHERITED_USED", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:ContractImpl|INHERITED_OPS_USED", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:ContractImpl|ATTR", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:ContractImpl|ACCESSED_TYPES", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:ContractImpl|CPFD", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:ContractImpl|DELEGATIONS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:ContractImpl|DUP_LINES", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:ContractImpl|DUP_LINES_LOCAL", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:ContractImpl|DUP_LINES_SIBLING", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:ContractImpl|DUP_RATIO", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:ContractImpl|CLIENT_CLASSES", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:ContractImpl|INDIRECT_DEPS", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:ContractImpl|UNUSED_MEMBERS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:ContractImpl|AFFECTED_CALLERS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:ContractImpl|SHARED_ATTRIBUTES", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:ContractImpl|INHERITED_FIELDS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:ContractImpl|INHERITED_MEMBERS", new double[] {0.0,1.0,2.0,0.0,1.0,0.0,0.0,0.0,0.0});
        table.put("type:ContractImpl|INHERITED_REFUSED", new double[] {0.0,0.0,1.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:ContractImpl|CM_PAIRS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:ContractImpl|CM", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:ContractImpl|NCM", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:ContractImpl|LCOM", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:ContractImpl|LCOM_H", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:ContractImpl|CLUMP_PARAMS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:ContractImpl|NPA", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:ContractImpl|NIF", new double[] {1.0,0.0,1.0,1.0,0.0,1.0,1.0,1.0,1.0});
        table.put("type:Color|NOM", new double[] {0.0,0.0,0.0,0.0,Double.NaN,0.0,0.0,0.0,0.0});
        table.put("type:Color|NOA", new double[] {3.0,3.0,3.0,3.0,Double.NaN,3.0,3.0,0.0,0.0});
        table.put("type:Color|NOPUBM", new double[] {0.0,0.0,0.0,0.0,Double.NaN,0.0,0.0,0.0,0.0});
        table.put("type:Color|NOM_ACC", new double[] {0.0,0.0,0.0,0.0,Double.NaN,0.0,0.0,0.0,0.0});
        table.put("type:Color|NOM_NONACC", new double[] {0.0,0.0,0.0,0.0,Double.NaN,0.0,0.0,0.0,0.0});
        table.put("type:Color|WMC", new double[] {0.0,0.0,0.0,0.0,Double.NaN,0.0,0.0,0.0,0.0});
        table.put("type:Color|WMC_SUB", new double[] {0.0,0.0,0.0,0.0,Double.NaN,0.0,0.0,0.0,0.0});
        table.put("type:Color|CYCLO", new double[] {0.0,0.0,0.0,0.0,Double.NaN,0.0,0.0,0.0,0.0});
        table.put("type:Color|WOC", new double[] {0.0,0.0,0.0,0.0,Double.NaN,0.0,0.0,0.0,0.0});
        table.put("type:Color|LOC", new double[] {0.0,0.0,0.0,0.0,Double.NaN,0.0,0.0,0.0,0.0});
        table.put("type:Color|TCC", new double[] {1.0,1.0,1.0,1.0,Double.NaN,1.0,1.0,1.0,1.0});
        table.put("type:Color|LCC", new double[] {1.0,1.0,1.0,1.0,Double.NaN,1.0,1.0,1.0,1.0});
        table.put("type:Color|CBO", new double[] {0.0,0.0,0.0,0.0,Double.NaN,0.0,0.0,0.0,0.0});
        table.put("type:Color|FANOUT", new double[] {0.0,0.0,0.0,0.0,Double.NaN,0.0,0.0,0.0,0.0});
        table.put("type:Color|FANIN", new double[] {0.0,0.0,0.0,0.0,Double.NaN,0.0,0.0,0.0,0.0});
        table.put("type:Color|AFD", new double[] {0.0,0.0,0.0,0.0,Double.NaN,0.0,0.0,0.0,0.0});
        table.put("type:Color|ATFD_MAX", new double[] {0.0,0.0,0.0,0.0,Double.NaN,0.0,0.0,0.0,0.0});
        table.put("type:Color|FDP_MAX", new double[] {0.0,0.0,0.0,0.0,Double.NaN,0.0,0.0,0.0,0.0});
        table.put("type:Color|LAA_MIN", new double[] {1.0,1.0,1.0,1.0,Double.NaN,1.0,1.0,1.0,1.0});
        table.put("type:Color|DIT", new double[] {1.0,1.0,1.0,1.0,Double.NaN,1.0,1.0,1.0,1.0});
        table.put("type:Color|ANCESTORS", new double[] {0.0,0.0,0.0,0.0,Double.NaN,0.0,0.0,0.0,0.0});
        table.put("type:Color|NDD", new double[] {0.0,0.0,0.0,0.0,Double.NaN,0.0,0.0,0.0,0.0});
        table.put("type:Color|HIT", new double[] {0.0,0.0,0.0,0.0,Double.NaN,0.0,0.0,0.0,0.0});
        table.put("type:Color|IS_INTERFACE", new double[] {0.0,0.0,0.0,0.0,Double.NaN,0.0,0.0,0.0,0.0});
        table.put("type:Color|IS_ABSTRACT", new double[] {0.0,0.0,0.0,0.0,Double.NaN,0.0,0.0,0.0,0.0});
        table.put("type:Color|IS_ENUM", new double[] {1.0,0.0,1.0,1.0,Double.NaN,1.0,1.0,0.0,1.0});
        table.put("type:Color|IS_STRUCT", new double[] {0.0,0.0,0.0,0.0,Double.NaN,0.0,0.0,0.0,0.0});
        table.put("type:Color|IS_EXPORTED", new double[] {0.0,0.0,0.0,1.0,Double.NaN,1.0,0.0,1.0,1.0});
        table.put("type:Color|UNUSED_IMPORTS", new double[] {0.0,0.0,0.0,0.0,Double.NaN,0.0,0.0,0.0,0.0});
        table.put("type:Color|GAGD", new double[] {0.0,0.0,0.0,0.0,Double.NaN,0.0,0.0,0.0,0.0});
        table.put("type:Color|CROSS_PACKAGE_GLOBAL_ACCESSES", new double[] {0.0,0.0,0.0,0.0,Double.NaN,0.0,0.0,0.0,0.0});
        table.put("type:Color|NLOC", new double[] {0.0,0.0,0.0,0.0,Double.NaN,0.0,0.0,0.0,0.0});
        table.put("type:Color|MAX_LOC", new double[] {0.0,0.0,0.0,0.0,Double.NaN,0.0,0.0,0.0,0.0});
        table.put("type:Color|AVG_LOC", new double[] {0.0,0.0,0.0,0.0,Double.NaN,0.0,0.0,0.0,0.0});
        table.put("type:Color|MAX_CYCLO", new double[] {0.0,0.0,0.0,0.0,Double.NaN,0.0,0.0,0.0,0.0});
        table.put("type:Color|AVG_CYCLO", new double[] {0.0,0.0,0.0,0.0,Double.NaN,0.0,0.0,0.0,0.0});
        table.put("type:Color|MAX_NESTING", new double[] {0.0,0.0,0.0,0.0,Double.NaN,0.0,0.0,0.0,0.0});
        table.put("type:Color|NSTATIC", new double[] {0.0,0.0,0.0,0.0,Double.NaN,0.0,0.0,0.0,0.0});
        table.put("type:Color|NSTATIC_FIELDS", new double[] {3.0,3.0,0.0,0.0,Double.NaN,0.0,3.0,0.0,0.0});
        table.put("type:Color|RFC", new double[] {0.0,0.0,0.0,0.0,Double.NaN,0.0,0.0,0.0,0.0});
        table.put("type:Color|NOO", new double[] {0.0,0.0,0.0,0.0,Double.NaN,0.0,0.0,0.0,0.0});
        table.put("type:Color|NOO_SUPERCLASS", new double[] {0.0,0.0,0.0,0.0,Double.NaN,0.0,0.0,0.0,0.0});
        table.put("type:Color|NOI", new double[] {0.0,0.0,0.0,0.0,Double.NaN,0.0,0.0,0.0,0.0});
        table.put("type:Color|NNEW", new double[] {0.0,0.0,0.0,0.0,Double.NaN,0.0,0.0,0.0,0.0});
        table.put("type:Color|INHERITED_USED", new double[] {0.0,0.0,0.0,0.0,Double.NaN,0.0,0.0,0.0,0.0});
        table.put("type:Color|INHERITED_OPS_USED", new double[] {0.0,0.0,0.0,0.0,Double.NaN,0.0,0.0,0.0,0.0});
        table.put("type:Color|ATTR", new double[] {0.0,0.0,0.0,0.0,Double.NaN,0.0,0.0,0.0,0.0});
        table.put("type:Color|ACCESSED_TYPES", new double[] {0.0,0.0,0.0,0.0,Double.NaN,0.0,0.0,0.0,0.0});
        table.put("type:Color|CPFD", new double[] {0.0,0.0,0.0,0.0,Double.NaN,0.0,0.0,0.0,0.0});
        table.put("type:Color|DELEGATIONS", new double[] {0.0,0.0,0.0,0.0,Double.NaN,0.0,0.0,0.0,0.0});
        table.put("type:Color|DUP_LINES", new double[] {0.0,0.0,0.0,0.0,Double.NaN,0.0,0.0,0.0,0.0});
        table.put("type:Color|DUP_LINES_LOCAL", new double[] {0.0,0.0,0.0,0.0,Double.NaN,0.0,0.0,0.0,0.0});
        table.put("type:Color|DUP_LINES_SIBLING", new double[] {0.0,0.0,0.0,0.0,Double.NaN,0.0,0.0,0.0,0.0});
        table.put("type:Color|DUP_RATIO", new double[] {0.0,0.0,0.0,0.0,Double.NaN,0.0,0.0,0.0,0.0});
        table.put("type:Color|CLIENT_CLASSES", new double[] {0.0,0.0,0.0,0.0,Double.NaN,0.0,0.0,0.0,0.0});
        table.put("type:Color|INDIRECT_DEPS", new double[] {0.0,0.0,0.0,0.0,Double.NaN,0.0,0.0,0.0,0.0});
        table.put("type:Color|UNUSED_MEMBERS", new double[] {0.0,0.0,0.0,0.0,Double.NaN,0.0,0.0,0.0,0.0});
        table.put("type:Color|AFFECTED_CALLERS", new double[] {0.0,0.0,0.0,0.0,Double.NaN,0.0,0.0,0.0,0.0});
        table.put("type:Color|SHARED_ATTRIBUTES", new double[] {0.0,0.0,0.0,0.0,Double.NaN,0.0,0.0,0.0,0.0});
        table.put("type:Color|INHERITED_FIELDS", new double[] {0.0,0.0,0.0,0.0,Double.NaN,0.0,0.0,0.0,0.0});
        table.put("type:Color|INHERITED_MEMBERS", new double[] {0.0,0.0,0.0,0.0,Double.NaN,0.0,0.0,0.0,0.0});
        table.put("type:Color|INHERITED_REFUSED", new double[] {0.0,0.0,0.0,0.0,Double.NaN,0.0,0.0,0.0,0.0});
        table.put("type:Color|CM_PAIRS", new double[] {0.0,0.0,0.0,0.0,Double.NaN,0.0,0.0,0.0,0.0});
        table.put("type:Color|CM", new double[] {0.0,0.0,0.0,0.0,Double.NaN,0.0,0.0,0.0,0.0});
        table.put("type:Color|NCM", new double[] {0.0,0.0,0.0,0.0,Double.NaN,0.0,0.0,0.0,0.0});
        table.put("type:Color|LCOM", new double[] {0.0,0.0,0.0,0.0,Double.NaN,0.0,0.0,0.0,0.0});
        table.put("type:Color|LCOM_H", new double[] {0.0,0.0,0.0,0.0,Double.NaN,0.0,0.0,0.0,0.0});
        table.put("type:Color|CLUMP_PARAMS", new double[] {0.0,0.0,0.0,0.0,Double.NaN,0.0,0.0,0.0,0.0});
        table.put("type:Color|NPA", new double[] {3.0,3.0,3.0,3.0,Double.NaN,3.0,3.0,0.0,0.0});
        table.put("type:Color|NIF", new double[] {0.0,0.0,0.0,0.0,Double.NaN,0.0,0.0,0.0,0.0});
        table.put("type:Counter|NOM", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,2.0,1.0,1.0});
        table.put("type:Counter|NOA", new double[] {1.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Counter|NOPUBM", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,2.0,1.0,1.0});
        table.put("type:Counter|NOM_ACC", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Counter|NOM_NONACC", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,2.0,1.0,1.0});
        table.put("type:Counter|WMC", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,2.0,1.0,1.0});
        table.put("type:Counter|WMC_SUB", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,2.0,1.0,1.0});
        table.put("type:Counter|CYCLO", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,2.0,1.0,1.0});
        table.put("type:Counter|WOC", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,2.0,1.0,1.0});
        table.put("type:Counter|LOC", new double[] {4.0,4.0,4.0,4.0,4.0,4.0,4.0,4.0,6.0});
        table.put("type:Counter|TCC", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:Counter|LCC", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:Counter|CBO", new double[] {1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0});
        table.put("type:Counter|FANOUT", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Counter|FANIN", new double[] {1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0});
        table.put("type:Counter|AFD", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Counter|ATFD_MAX", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Counter|FDP_MAX", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Counter|LAA_MIN", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:Counter|DIT", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:Counter|ANCESTORS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Counter|NDD", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Counter|HIT", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Counter|IS_INTERFACE", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Counter|IS_ABSTRACT", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Counter|IS_ENUM", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Counter|IS_STRUCT", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,1.0,1.0});
        table.put("type:Counter|IS_EXPORTED", new double[] {0.0,0.0,0.0,1.0,1.0,1.0,0.0,1.0,1.0});
        table.put("type:Counter|UNUSED_IMPORTS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Counter|GAGD", new double[] {0.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:Counter|CROSS_PACKAGE_GLOBAL_ACCESSES", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Counter|NLOC", new double[] {4.0,4.0,4.0,4.0,4.0,4.0,4.0,4.0,6.0});
        table.put("type:Counter|MAX_LOC", new double[] {4.0,4.0,4.0,4.0,4.0,4.0,4.0,4.0,6.0});
        table.put("type:Counter|AVG_LOC", new double[] {4.0,4.0,4.0,4.0,4.0,4.0,2.0,4.0,6.0});
        table.put("type:Counter|MAX_CYCLO", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:Counter|AVG_CYCLO", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:Counter|MAX_NESTING", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Counter|NSTATIC", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Counter|NSTATIC_FIELDS", new double[] {1.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Counter|RFC", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Counter|NOO", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Counter|NOO_SUPERCLASS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Counter|NOI", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Counter|NNEW", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:Counter|INHERITED_USED", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Counter|INHERITED_OPS_USED", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Counter|ATTR", new double[] {1.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Counter|ACCESSED_TYPES", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Counter|CPFD", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Counter|DELEGATIONS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Counter|DUP_LINES", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Counter|DUP_LINES_LOCAL", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Counter|DUP_LINES_SIBLING", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Counter|DUP_RATIO", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Counter|CLIENT_CLASSES", new double[] {1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0});
        table.put("type:Counter|INDIRECT_DEPS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Counter|UNUSED_MEMBERS", new double[] {0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0});
        table.put("type:Counter|AFFECTED_CALLERS", new double[] {1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0});
        table.put("type:Counter|SHARED_ATTRIBUTES", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Counter|INHERITED_FIELDS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Counter|INHERITED_MEMBERS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Counter|INHERITED_REFUSED", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Counter|CM_PAIRS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Counter|CM", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Counter|NCM", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:Counter|LCOM", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Counter|LCOM_H", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:Counter|CLUMP_PARAMS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Counter|NPA", new double[] {1.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Counter|NIF", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Recur|NOM", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,2.0,1.0,1.0});
        table.put("type:Recur|NOA", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Recur|NOPUBM", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,2.0,1.0,1.0});
        table.put("type:Recur|NOM_ACC", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Recur|NOM_NONACC", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,2.0,1.0,1.0});
        table.put("type:Recur|WMC", new double[] {2.0,2.0,2.0,2.0,2.0,2.0,3.0,2.0,2.0});
        table.put("type:Recur|WMC_SUB", new double[] {2.0,2.0,2.0,2.0,2.0,2.0,3.0,2.0,2.0});
        table.put("type:Recur|CYCLO", new double[] {2.0,2.0,2.0,2.0,2.0,2.0,3.0,2.0,2.0});
        table.put("type:Recur|WOC", new double[] {2.0,2.0,2.0,2.0,2.0,2.0,3.0,2.0,2.0});
        table.put("type:Recur|LOC", new double[] {6.0,4.0,6.0,6.0,6.0,6.0,6.0,6.0,6.0});
        table.put("type:Recur|TCC", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:Recur|LCC", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:Recur|CBO", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Recur|FANOUT", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Recur|FANIN", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Recur|AFD", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Recur|ATFD_MAX", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Recur|FDP_MAX", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Recur|LAA_MIN", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:Recur|DIT", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:Recur|ANCESTORS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Recur|NDD", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Recur|HIT", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Recur|IS_INTERFACE", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Recur|IS_ABSTRACT", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Recur|IS_ENUM", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Recur|IS_STRUCT", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,1.0,1.0});
        table.put("type:Recur|IS_EXPORTED", new double[] {0.0,0.0,0.0,1.0,1.0,1.0,0.0,1.0,1.0});
        table.put("type:Recur|UNUSED_IMPORTS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Recur|GAGD", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Recur|CROSS_PACKAGE_GLOBAL_ACCESSES", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Recur|NLOC", new double[] {6.0,4.0,6.0,6.0,6.0,6.0,6.0,6.0,6.0});
        table.put("type:Recur|MAX_LOC", new double[] {6.0,4.0,6.0,6.0,6.0,6.0,6.0,6.0,6.0});
        table.put("type:Recur|AVG_LOC", new double[] {6.0,4.0,6.0,6.0,6.0,6.0,3.0,6.0,6.0});
        table.put("type:Recur|MAX_CYCLO", new double[] {2.0,2.0,2.0,2.0,2.0,2.0,2.0,2.0,2.0});
        table.put("type:Recur|AVG_CYCLO", new double[] {2.0,2.0,2.0,2.0,2.0,2.0,1.5,2.0,2.0});
        table.put("type:Recur|MAX_NESTING", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:Recur|NSTATIC", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Recur|NSTATIC_FIELDS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Recur|RFC", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:Recur|NOO", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Recur|NOO_SUPERCLASS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Recur|NOI", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Recur|NNEW", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:Recur|INHERITED_USED", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Recur|INHERITED_OPS_USED", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Recur|ATTR", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Recur|ACCESSED_TYPES", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Recur|CPFD", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Recur|DELEGATIONS", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:Recur|DUP_LINES", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Recur|DUP_LINES_LOCAL", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Recur|DUP_LINES_SIBLING", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Recur|DUP_RATIO", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Recur|CLIENT_CLASSES", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Recur|INDIRECT_DEPS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Recur|UNUSED_MEMBERS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Recur|AFFECTED_CALLERS", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:Recur|SHARED_ATTRIBUTES", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Recur|INHERITED_FIELDS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Recur|INHERITED_MEMBERS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Recur|INHERITED_REFUSED", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Recur|CM_PAIRS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Recur|CM", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Recur|NCM", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:Recur|LCOM", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Recur|LCOM_H", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:Recur|CLUMP_PARAMS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Recur|NPA", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Recur|NIF", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Twin|NOM", new double[] {2.0,2.0,2.0,2.0,2.0,2.0,3.0,2.0,2.0});
        table.put("type:Twin|NOA", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Twin|NOPUBM", new double[] {2.0,2.0,2.0,2.0,2.0,2.0,3.0,2.0,2.0});
        table.put("type:Twin|NOM_ACC", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Twin|NOM_NONACC", new double[] {2.0,2.0,2.0,2.0,2.0,2.0,3.0,2.0,2.0});
        table.put("type:Twin|WMC", new double[] {2.0,2.0,2.0,2.0,2.0,2.0,3.0,2.0,2.0});
        table.put("type:Twin|WMC_SUB", new double[] {2.0,2.0,2.0,2.0,2.0,2.0,3.0,2.0,2.0});
        table.put("type:Twin|CYCLO", new double[] {2.0,2.0,2.0,2.0,2.0,2.0,3.0,2.0,2.0});
        table.put("type:Twin|WOC", new double[] {2.0,2.0,2.0,2.0,2.0,2.0,3.0,2.0,2.0});
        table.put("type:Twin|LOC", new double[] {16.0,14.0,16.0,16.0,16.0,16.0,16.0,16.0,16.0});
        table.put("type:Twin|TCC", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Twin|LCC", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Twin|CBO", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Twin|FANOUT", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Twin|FANIN", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Twin|AFD", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Twin|ATFD_MAX", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Twin|FDP_MAX", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Twin|LAA_MIN", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:Twin|DIT", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:Twin|ANCESTORS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Twin|NDD", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Twin|HIT", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Twin|IS_INTERFACE", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Twin|IS_ABSTRACT", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Twin|IS_ENUM", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Twin|IS_STRUCT", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,1.0,1.0});
        table.put("type:Twin|IS_EXPORTED", new double[] {0.0,0.0,0.0,1.0,1.0,1.0,0.0,1.0,1.0});
        table.put("type:Twin|UNUSED_IMPORTS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Twin|GAGD", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Twin|CROSS_PACKAGE_GLOBAL_ACCESSES", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Twin|NLOC", new double[] {16.0,14.0,16.0,16.0,16.0,16.0,16.0,16.0,16.0});
        table.put("type:Twin|MAX_LOC", new double[] {8.0,7.0,8.0,8.0,8.0,8.0,8.0,8.0,8.0});
        table.put("type:Twin|AVG_LOC", new double[] {8.0,7.0,8.0,8.0,8.0,8.0,5.333333333333333,8.0,8.0});
        table.put("type:Twin|MAX_CYCLO", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:Twin|AVG_CYCLO", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:Twin|MAX_NESTING", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Twin|NSTATIC", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Twin|NSTATIC_FIELDS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Twin|RFC", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Twin|NOO", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Twin|NOO_SUPERCLASS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Twin|NOI", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Twin|NNEW", new double[] {2.0,2.0,2.0,2.0,2.0,2.0,2.0,2.0,2.0});
        table.put("type:Twin|INHERITED_USED", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Twin|INHERITED_OPS_USED", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Twin|ATTR", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Twin|ACCESSED_TYPES", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Twin|CPFD", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Twin|DELEGATIONS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Twin|DUP_LINES", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Twin|DUP_LINES_LOCAL", new double[] {14.0,14.0,14.0,14.0,14.0,14.0,14.0,14.0,14.0});
        table.put("type:Twin|DUP_LINES_SIBLING", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Twin|DUP_RATIO", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Twin|CLIENT_CLASSES", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Twin|INDIRECT_DEPS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Twin|UNUSED_MEMBERS", new double[] {2.0,2.0,2.0,2.0,2.0,2.0,2.0,2.0,2.0});
        table.put("type:Twin|AFFECTED_CALLERS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Twin|SHARED_ATTRIBUTES", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Twin|INHERITED_FIELDS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Twin|INHERITED_MEMBERS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Twin|INHERITED_REFUSED", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Twin|CM_PAIRS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Twin|CM", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Twin|NCM", new double[] {2.0,2.0,2.0,2.0,2.0,2.0,2.0,2.0,2.0});
        table.put("type:Twin|LCOM", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:Twin|LCOM_H", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:Twin|CLUMP_PARAMS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Twin|NPA", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Twin|NIF", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:App|NOM", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,2.0,1.0,1.0});
        table.put("type:App|NOA", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:App|NOPUBM", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,2.0,1.0,1.0});
        table.put("type:App|NOM_ACC", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:App|NOM_NONACC", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,2.0,1.0,1.0});
        table.put("type:App|WMC", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,2.0,1.0,1.0});
        table.put("type:App|WMC_SUB", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,2.0,1.0,1.0});
        table.put("type:App|CYCLO", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,2.0,1.0,1.0});
        table.put("type:App|WOC", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,2.0,1.0,1.0});
        table.put("type:App|LOC", new double[] {3.0,2.0,3.0,3.0,3.0,3.0,3.0,3.0,3.0});
        table.put("type:App|TCC", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:App|LCC", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:App|CBO", new double[] {2.0, 2.0, 2.0, 2.0, 2.0, 2.0, 2.0, 2.0, 2.0});
        table.put("type:App|FANOUT", new double[] {2.0, 2.0, 2.0, 2.0, 2.0, 2.0, 2.0, 2.0, 2.0});
        table.put("type:App|FANIN", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:App|AFD", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:App|ATFD_MAX", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:App|FDP_MAX", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:App|LAA_MIN", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:App|DIT", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:App|ANCESTORS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:App|NDD", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:App|HIT", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:App|IS_INTERFACE", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:App|IS_ABSTRACT", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:App|IS_ENUM", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:App|IS_STRUCT", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,1.0,1.0});
        table.put("type:App|IS_EXPORTED", new double[] {0.0,0.0,0.0,1.0,1.0,1.0,0.0,1.0,1.0});
        table.put("type:App|UNUSED_IMPORTS", new double[] {0.0,0.0,0.0,0.0,2.0,0.0,0.0,0.0,0.0});
        table.put("type:App|GAGD", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:App|CROSS_PACKAGE_GLOBAL_ACCESSES", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:App|NLOC", new double[] {3.0,2.0,3.0,3.0,3.0,3.0,3.0,3.0,3.0});
        table.put("type:App|MAX_LOC", new double[] {3.0,2.0,3.0,3.0,3.0,3.0,3.0,3.0,3.0});
        table.put("type:App|AVG_LOC", new double[] {3.0,2.0,3.0,3.0,3.0,3.0,1.5,3.0,3.0});
        table.put("type:App|MAX_CYCLO", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:App|AVG_CYCLO", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:App|MAX_NESTING", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:App|NSTATIC", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:App|NSTATIC_FIELDS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:App|RFC", new double[] {2.0, 2.0, 2.0, 2.0, 2.0, 2.0, 2.0, 2.0, 2.0});
        table.put("type:App|NOO", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:App|NOO_SUPERCLASS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:App|NOI", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:App|NNEW", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:App|INHERITED_USED", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:App|INHERITED_OPS_USED", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:App|ATTR", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:App|ACCESSED_TYPES", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:App|CPFD", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:App|DELEGATIONS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:App|DUP_LINES", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:App|DUP_LINES_LOCAL", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:App|DUP_LINES_SIBLING", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:App|DUP_RATIO", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:App|CLIENT_CLASSES", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:App|INDIRECT_DEPS", new double[] {2.0, 2.0, 2.0, 2.0, 2.0, 2.0, 2.0, 2.0, 2.0});
        table.put("type:App|UNUSED_MEMBERS", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:App|AFFECTED_CALLERS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:App|SHARED_ATTRIBUTES", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:App|INHERITED_FIELDS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:App|INHERITED_MEMBERS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:App|INHERITED_REFUSED", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:App|CM_PAIRS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:App|CM", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:App|NCM", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:App|LCOM", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:App|LCOM_H", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:App|CLUMP_PARAMS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:App|NPA", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:App|NIF", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("method:Base.value|CYCLO", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("method:Base.value|LOC", new double[] {3.0,2.0,3.0,3.0,3.0,3.0,3.0,3.0,3.0});
        table.put("method:Base.value|ATFD", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("method:Base.value|FDP", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("method:Base.value|LAA", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("method:Base.value|CALLERS", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("method:Base.value|GLOBAL_ACCESSES", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("method:Base.value|NPARAM", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("method:Base.value|NLOC", new double[] {3.0,2.0,3.0,3.0,3.0,3.0,3.0,3.0,3.0});
        table.put("method:Base.value|MAX_NESTING", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("method:Base.value|CHAIN_LENGTH", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("method:Base.value|ATFD_W", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("method:Base.value|RECURSIVE", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("method:Base.value|EXTERNAL_CALLS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("method:Base.value|EXTERNAL_TYPES", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("method:Middle.twice|CYCLO", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("method:Middle.twice|LOC", new double[] {3.0,2.0,3.0,3.0,3.0,3.0,3.0,3.0,3.0});
        table.put("method:Middle.twice|ATFD", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("method:Middle.twice|FDP", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("method:Middle.twice|LAA", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("method:Middle.twice|CALLERS", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("method:Middle.twice|GLOBAL_ACCESSES", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("method:Middle.twice|NPARAM", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("method:Middle.twice|NLOC", new double[] {3.0,2.0,3.0,3.0,3.0,3.0,3.0,3.0,3.0});
        table.put("method:Middle.twice|MAX_NESTING", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("method:Middle.twice|CHAIN_LENGTH", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("method:Middle.twice|ATFD_W", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("method:Middle.twice|RECURSIVE", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("method:Middle.twice|EXTERNAL_CALLS", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("method:Middle.twice|EXTERNAL_TYPES", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("method:Recur.fact|CYCLO", new double[] {2.0,2.0,2.0,2.0,2.0,2.0,2.0,2.0,2.0});
        table.put("method:Recur.fact|LOC", new double[] {6.0,4.0,6.0,6.0,6.0,6.0,6.0,6.0,6.0});
        table.put("method:Recur.fact|ATFD", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("method:Recur.fact|FDP", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("method:Recur.fact|LAA", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("method:Recur.fact|CALLERS", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("method:Recur.fact|GLOBAL_ACCESSES", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("method:Recur.fact|NPARAM", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("method:Recur.fact|NLOC", new double[] {6.0,4.0,6.0,6.0,6.0,6.0,6.0,6.0,6.0});
        table.put("method:Recur.fact|MAX_NESTING", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("method:Recur.fact|CHAIN_LENGTH", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("method:Recur.fact|ATFD_W", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("method:Recur.fact|RECURSIVE", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("method:Recur.fact|EXTERNAL_CALLS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("method:Recur.fact|EXTERNAL_TYPES", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("method:Twin.one|CYCLO", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("method:Twin.one|LOC", new double[] {8.0,7.0,8.0,8.0,8.0,8.0,8.0,8.0,8.0});
        table.put("method:Twin.one|ATFD", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("method:Twin.one|FDP", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("method:Twin.one|LAA", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("method:Twin.one|CALLERS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("method:Twin.one|GLOBAL_ACCESSES", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("method:Twin.one|NPARAM", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("method:Twin.one|NLOC", new double[] {8.0,7.0,8.0,8.0,8.0,8.0,8.0,8.0,8.0});
        table.put("method:Twin.one|MAX_NESTING", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("method:Twin.one|CHAIN_LENGTH", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("method:Twin.one|ATFD_W", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("method:Twin.one|RECURSIVE", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("method:Twin.one|EXTERNAL_CALLS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("method:Twin.one|EXTERNAL_TYPES", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("method:Counter.bump|CYCLO", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("method:Counter.bump|LOC", new double[] {4.0,4.0,4.0,4.0,4.0,4.0,4.0,4.0,6.0});
        table.put("method:Counter.bump|ATFD", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("method:Counter.bump|FDP", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("method:Counter.bump|LAA", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("method:Counter.bump|CALLERS", new double[] {1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0});
        table.put("method:Counter.bump|GLOBAL_ACCESSES", new double[] {0.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("method:Counter.bump|NPARAM", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("method:Counter.bump|NLOC", new double[] {4.0,4.0,4.0,4.0,4.0,4.0,4.0,4.0,6.0});
        table.put("method:Counter.bump|MAX_NESTING", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("method:Counter.bump|CHAIN_LENGTH", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("method:Counter.bump|ATFD_W", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("method:Counter.bump|RECURSIVE", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("method:Counter.bump|EXTERNAL_CALLS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("method:Counter.bump|EXTERNAL_TYPES", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("method:App.use|CYCLO", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("method:App.use|LOC", new double[] {3.0,2.0,3.0,3.0,3.0,3.0,3.0,3.0,3.0});
        table.put("method:App.use|ATFD", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("method:App.use|FDP", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("method:App.use|LAA", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("method:App.use|CALLERS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("method:App.use|GLOBAL_ACCESSES", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("method:App.use|NPARAM", new double[] {2.0,2.0,2.0,2.0,2.0,2.0,2.0,2.0,2.0});
        table.put("method:App.use|NLOC", new double[] {3.0,2.0,3.0,3.0,3.0,3.0,3.0,3.0,3.0});
        table.put("method:App.use|MAX_NESTING", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("method:App.use|CHAIN_LENGTH", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("method:App.use|ATFD_W", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("method:App.use|RECURSIVE", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("method:App.use|EXTERNAL_CALLS", new double[] {2.0, 2.0, 2.0, 2.0, 2.0, 2.0, 2.0, 2.0, 2.0});
        table.put("method:App.use|EXTERNAL_TYPES", new double[] {2.0, 2.0, 2.0, 2.0, 2.0, 2.0, 2.0, 2.0, 2.0});
        return table;
    }

    /** The model of every language, built once. */
    private static final Map<String, SystemModel> MODELS = buildModels();

    /** The context of every language, built once: it holds the indexes of the measures. */
    private static final Map<String, MetricContext> CONTEXTS = buildContexts();

    private static Map<String, MetricContext> buildContexts() {
        Map<String, MetricContext> contexts = new LinkedHashMap<>();
        for (String language : LANGUAGES) {
            contexts.put(language, new MetricContext(MODELS.get(language)));
        }
        return contexts;
    }

    private static Map<String, SystemModel> buildModels() {
        Map<String, SystemModel> models = new LinkedHashMap<>();
        for (String language : LANGUAGES) {
            SourceFrontend frontend = FrontendRegistry.find(language).orElseThrow(
                    () -> new IllegalStateException("the frontend of " + language + " is missing"));
            Path root = Path.of("src", "test", "resources", "shapes", language);
            models.put(language, frontend.parse(ParseRequest.ofSources(List.of(root))));
        }
        return models;
    }

    /** The entity of a role of a language, or null when the language has no such entity. */
    private static ModelEntity entityOf(String language, String role) {
        SystemModel model = MODELS.get(language);
        if (role.equals("system")) {
            return new SystemEntity(model);
        }
        String[] parts = role.split(":");
        if (parts[0].equals("pkg")) {
            for (PackageNode pkg : model.packages()) {
                String fqn = pkg.fqn();
                if (fqn.equals(parts[1])
                        || fqn.endsWith("." + parts[1])
                        || fqn.endsWith("::" + parts[1])) {
                    return pkg;
                }
            }
            return null;
        }
        if (parts[0].equals("type")) {
            return typeNamed(model, parts[1]);
        }
        int dot = parts[1].indexOf('.');
        TypeNode owner = typeNamed(model, parts[1].substring(0, dot));
        if (owner == null) {
            return null;
        }
        String wanted = parts[1].substring(dot + 1);
        for (BehaviouralNode member : owner.members()) {
            // Go writes the members that are exported with a capital letter, so the name of
            // a member is looked for without regard to the case.
            if (member.simpleName().equalsIgnoreCase(wanted)) {
                return member;
            }
        }
        return null;
    }

    /** The type of a program, or null when the program has no type of that name. */
    private static TypeNode typeNamed(SystemModel model, String simpleName) {
        for (TypeNode type : model.types()) {
            if (type.simpleName().equals(simpleName)) {
                return type;
            }
        }
        return null;
    }

    /** The value of a measure of an entity. */
    private static double measure(String language, String role, String id) {
        ModelEntity entity = entityOf(language, role);
        MetricCalculator calculator = REGISTRY.find(id, entity);
        assertNotNull(calculator, "the measure " + id + " is not registered for the entity of " + role);
        return CONTEXTS.get(language).computeUnchecked(calculator, entity);
    }

    @Test
    @DisplayName("every measure of the shapes program has the value of the table in every language")
    void everyMeasureHasTheValueOfTheTable() {
        for (String role : ROLES) {
            for (Map.Entry<String, double[]> entry : TABLE.entrySet()) {
                String[] parts = entry.getKey().split("\\|");
                if (!parts[0].equals(role)) {
                    continue;
                }
                for (int index = 0; index < LANGUAGES.size(); index++) {
                    String language = LANGUAGES.get(index);
                    double expected = entry.getValue()[index];
                    if (Double.isNaN(expected)) {
                        // The program of the language holds no such entity, so the measure
                        // of the entity is not measured at all.
                        assertNull(entityOf(language, role),
                                "the language " + language + " holds the entity " + role);
                        continue;
                    }
                    double actual = measure(language, role, parts[1]);
                    assertEquals(expected, actual, 1e-9,
                            "the measure " + parts[1] + " of the " + role
                            + " in " + language);
                }
            }
        }
    }

    @Test
    @DisplayName("every measure of the registry is in the table of the shapes program")
    void everyMeasureOfTheRegistryIsInTheTable() {
        for (String role : ROLES) {
            Set<String> inTable = new LinkedHashSet<>();
            for (String key : TABLE.keySet()) {
                String[] parts = key.split("\\|");
                if (parts[0].equals(role)) {
                    inTable.add(parts[1]);
                }
            }
            Set<String> applicable = new LinkedHashSet<>();
            ModelEntity entity = entityOf("java", role);
            for (MetricCalculator<?, ?> calculator : REGISTRY.calculators()) {
                if (REGISTRY.find(calculator.id(), entity) != null) {
                    applicable.add(calculator.id());
                }
            }
            assertEquals(applicable, inTable, "the measures of the " + role + " in the table");
        }
    }

    @Test
    @DisplayName("the measures of the shapes program that differ from Java are the ones the audit writes down")
    void theMeasuresThatDifferFromJavaAreTheOnesTheAuditWritesDown() {
        for (int index = 1; index < LANGUAGES.size(); index++) {
            String language = LANGUAGES.get(index);
            int differing = 0;
            for (double[] values : TABLE.values()) {
                if (Double.isNaN(values[index])) {
                    continue;
                }
                if (values[0] != values[index]) {
                    differing++;
                }
            }
            assertEquals(DIFFERING.get(language).intValue(), differing,
                    "the number of the measures of " + language + " that differ from Java");
        }
    }

    @Test
    @DisplayName("no measure of the shapes program is missing in any language")
    void noMeasureIsMissingInAnyLanguage() {
        for (String language : LANGUAGES) {
            for (String role : ROLES) {
                ModelEntity entity = entityOf(language, role);
                if (entity == null) {
                    continue;
                }
                for (MetricCalculator<?, ?> calculator : REGISTRY.calculators()) {
                    if (REGISTRY.find(calculator.id(), entity) == null) {
                        continue;
                    }
                    double value = measure(language, role, calculator.id());
                    assertTrue(Double.isFinite(value),
                            "the measure " + calculator.id() + " of the " + role
                            + " in " + language + " is not a number");
                }
            }
        }
    }
}
