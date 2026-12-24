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
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The audit of the measures: the same program in nine languages, measure by measure.
 *
 * <p>The core computes the measures from the model, and the model comes from a
 * frontend. Every frontend therefore has to be checked against the others, and
 * the check has to cover every measure of the registry: a measure that is
 * never compared is a measure that nobody knows to be right.
 *
 * <p>The program of the test is the one of the cross-language samples of the
 * repository: two types, a collaborator, a decision inside a decision and a
 * write to the state of the type. It is small enough to be counted with a
 * pencil and it is written in all nine languages.
 *
 * <p>The table below holds the value of every measure of every entity of the
 * program, for the nine languages. The column of Java is the truth counted by
 * hand: the class holds two attributes and two methods, the method run holds
 * two decisions and reads the state of the collaborator, and the method step
 * writes the state of its own type. The other columns record the behaviour of
 * the other languages, and every difference from the column of Java is a fact
 * of the language, not a difference in the measure:
 *
 * <ul>
 *   <li>Python, TypeScript, JavaScript and ArkTS write a constructor down,
 *       so the constructor is a member of the type and the measures that count
 *       the members count it.</li>
 *   <li>Python keeps the attributes of an instance public, so the number of
 *       the public attributes is two and not zero.</li>
 *   <li>TypeScript, JavaScript and ArkTS export their types, so the type is
 *       exported; ArkTS writes its types as structures, so the type is a
 *       structure.</li>
 *   <li>Kotlin writes an accessor for every property, so a type with two
 *       properties has four accessors, and the measures of the members count
 *       them; the property of another type is reached through its accessor, so
 *       the weighted ATFD counts it once and not twice.</li>
 *   <li>C++ has a namespace above the file, so the system holds two packages;
 *       the state of a structure is public, so the number of the public
 *       attributes is one.</li>
 *   <li>Go writes the members that are not exported with a small letter, so
 *       the number of the public members is zero. Go writes a type that the
 *       other packages may use with a capital letter, so the type is exported,
 *       and Go writes its types as structures, so the type is a structure.</li>
 *   <li>Rust writes its types as structures and exports them with the
 *       {@code pub} keyword, so the type is a structure and it is exported. The
 *       name of the file is the name of a module, so the system holds two
 *       packages. Rust has no convention of getters, so the accessor is
 *       decided on the body: the member that writes the state of its own type
 *       and does nothing else is an accessor, and the measures that leave the
 *       accessors out count it out as well. The state of the collaborator is
 *       private, so the number of the attributes that are not private is zero.
 *   </li>
 *   <li>JavaScript does not state the type of a parameter, so the compiler
 *       cannot tell which type the receiver of a call belongs to, and the
 *       measures of the coupling would stay at zero. The type comes from the
 *       call sites that fill the parameter, and a method that nobody calls has
 *       no call site. The body says something else: the members that are
 *       called on a parameter are members of its type, and the frontend uses
 *       that when the call sites say nothing. Only one candidate may survive,
 *       because a guess would invent couplings that the code does not have.</li>
 * </ul>
 *
 * <p>The test does not only compare the languages with one another. It also
 * checks that every measure of the registry is in the table, so that a measure
 * that is added later cannot enter the tool without a value to be compared
 * against.
 */
class CrossLanguageMetricAuditTest {

    /** The languages of the audit, in the order of the columns of the table. */
    private static final List<String> LANGUAGES = List.of(
            "java", "python", "cxx", "typescript", "javascript", "arkts", "kotlin", "go", "rust");

    /** The entities of the program that the audit looks at. */
    private static final List<String> ROLES = List.of(
            "system", "pkg", "type:Sample", "type:Helper",
            "method:Sample.run", "method:Sample.step", "method:Helper.add");

    /**
     * The number of the cells of the table that differ from the column of
     * Java, per language. A language that starts or stops differing has to be
     * written down in the documentation of the audit.
     */
    private static final Map<String, Integer> DIFFERING = Map.of("java", 0, "python", 38, "cxx", 2, "typescript", 34, "javascript", 35, "arkts", 37, "kotlin", 47, "go", 6, "rust", 5);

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
        table.put("system|SYS_ABSTRACTNESS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("system|SYS_AVG_COMPLEXITY", new double[] {1.6666666666666667,1.4,1.6666666666666667,1.4,1.4,1.4,1.1818181818181819,1.6666666666666667,1.6666666666666667});
        table.put("system|SYS_AVG_FANOUT", new double[] {0.3333333333333333, 0.2, 0.3333333333333333, 0.2, 0.2, 0.2, 0.09090909090909091, 0.3333333333333333, 0.3333333333333333});
        table.put("system|SYS_CALLS", new double[] {1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0});
        table.put("system|SYS_COMPLEXITY", new double[] {5.0,7.0,5.0,7.0,7.0,7.0,13.0,5.0,5.0});
        table.put("system|SYS_DUPLICATION", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("system|SYS_FREE_FUNCTIONS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("system|SYS_GLOBALS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("system|SYS_LOC", new double[] {23.0,23.0,23.0,30.0,30.0,30.0,36.0,23.0,23.0});
        table.put("system|SYS_METHODS", new double[] {3.0,5.0,3.0,5.0,5.0,5.0,11.0,3.0,3.0});
        table.put("system|SYS_NLOC", new double[] {23.0,23.0,23.0,30.0,30.0,30.0,36.0,23.0,23.0});
        table.put("system|SYS_PACKAGES", new double[] {1.0,1.0,2.0,1.0,1.0,1.0,1.0,1.0,2.0});
        table.put("system|SYS_PACKAGE_DEPS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("system|SYS_TYPES", new double[] {2.0,2.0,2.0,2.0,2.0,2.0,2.0,2.0,2.0});
        table.put("system|SYS_TYPE_DEPS", new double[] {1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0});
        table.put("pkg|A", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("pkg|AVG_HIT", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("pkg|AVG_NDD", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("pkg|CA", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("pkg|CE", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("pkg|D", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("pkg|DESCENDANT_RATIO", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("pkg|DUP_LINES_PACKAGE", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("pkg|IF", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("pkg|MAX_DEP_IF", new double[] {-1.0,-1.0,-1.0,-1.0,-1.0,-1.0,-1.0,-1.0,-1.0});
        table.put("pkg|MIF", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("pkg|NOC", new double[] {2.0,2.0,2.0,2.0,2.0,2.0,2.0,2.0,2.0});
        table.put("pkg|NOC_TREE", new double[] {2.0,2.0,2.0,2.0,2.0,2.0,2.0,2.0,2.0});
        table.put("pkg|PACKAGE_ATTRIBUTES", new double[] {3.0,3.0,3.0,3.0,3.0,3.0,3.0,3.0,3.0});
        table.put("pkg|PACKAGE_CYCLO", new double[] {5.0,7.0,5.0,7.0,7.0,7.0,13.0,5.0,5.0});
        table.put("pkg|PACKAGE_METHODS", new double[] {3.0,5.0,3.0,5.0,5.0,5.0,11.0,3.0,3.0});
        table.put("pkg|PACKAGE_LOC", new double[] {23.0,23.0,23.0,30.0,30.0,30.0,36.0,23.0,23.0});
        table.put("type:Sample|ACCESSED_TYPES", new double[] {1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0});
        table.put("type:Sample|AFD", new double[] {0.5, 0.5, 0.5, 0.5, 0.5, 0.5, 0.16666666666666666, 0.5, 0.5});
        table.put("type:Sample|AFFECTED_CALLERS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Sample|ANCESTORS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Sample|ATFD_MAX", new double[] {1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0});
        table.put("type:Sample|ATTR", new double[] {2.0, 3.0, 2.0, 3.0, 3.0, 3.0, 3.0, 2.0, 2.0});
        table.put("type:Sample|AVG_CYCLO", new double[] {2.0,1.6666666666666667,2.0,1.6666666666666667,1.6666666666666667,1.6666666666666667,1.2857142857142858,2.0,2.0});
        table.put("type:Sample|AVG_LOC", new double[] {9.5,6.0,9.5,7.666666666666667,7.666666666666667,7.666666666666667,3.857142857142857,9.5,9.5});
        table.put("type:Sample|CBO", new double[] {1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0});
        table.put("type:Sample|CLIENT_CLASSES", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Sample|CLUMP_PARAMS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Sample|CM", new double[] {2.0,2.0,2.0,2.0,2.0,2.0,6.0,2.0,2.0});
        table.put("type:Sample|CM_PAIRS", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,7.0,1.0,1.0});
        table.put("type:Sample|CPFD", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Sample|CROSS_PACKAGE_GLOBAL_ACCESSES", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Sample|CYCLO", new double[] {4.0,5.0,4.0,5.0,5.0,5.0,9.0,4.0,4.0});
        table.put("type:Sample|DELEGATIONS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Sample|DIT", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:Sample|DUP_LINES", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Sample|DUP_LINES_LOCAL", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Sample|DUP_LINES_SIBLING", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Sample|DUP_RATIO", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Sample|FANIN", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Sample|FANOUT", new double[] {1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0});
        table.put("type:Sample|FDP_MAX", new double[] {1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0});
        table.put("type:Sample|GAGD", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Sample|HIT", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Sample|INDIRECT_DEPS", new double[] {1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0});
        table.put("type:Sample|INHERITED_FIELDS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Sample|INHERITED_MEMBERS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Sample|INHERITED_REFUSED", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Sample|INHERITED_OPS_USED", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Sample|INHERITED_USED", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Sample|IS_ABSTRACT", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Sample|IS_ENUM", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Sample|IS_EXPORTED", new double[] {0.0,0.0,0.0,1.0,1.0,1.0,0.0,1.0,1.0});
        table.put("type:Sample|IS_INTERFACE", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Sample|IS_STRUCT", new double[] {0.0,0.0,0.0,0.0,0.0,1.0,0.0,1.0,1.0});
        table.put("type:Sample|LAA_MIN", new double[] {0.5, 0.5, 0.5, 0.5, 0.5, 0.5, 0.5, 0.5, 0.5});
        table.put("type:Sample|LCC", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,0.4666666666666667,1.0,1.0});
        table.put("type:Sample|LCOM", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.5333333333333333,0.0,0.0});
        table.put("type:Sample|LCOM_H", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Sample|LOC", new double[] {19.0,18.0,19.0,23.0,23.0,23.0,27.0,19.0,19.0});
        table.put("type:Sample|MAX_CYCLO", new double[] {3.0,3.0,3.0,3.0,3.0,3.0,3.0,3.0,3.0});
        table.put("type:Sample|MAX_LOC", new double[] {16.0,13.0,16.0,16.0,16.0,16.0,16.0,16.0,16.0});
        table.put("type:Sample|MAX_NESTING", new double[] {2.0,2.0,2.0,2.0,2.0,2.0,2.0,2.0,2.0});
        table.put("type:Sample|NCM", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Sample|NDD", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Sample|NLOC", new double[] {19.0,18.0,19.0,23.0,23.0,23.0,27.0,19.0,19.0});
        table.put("type:Sample|NNEW", new double[] {2.0,2.0,2.0,2.0,2.0,2.0,6.0,2.0,2.0});
        table.put("type:Sample|NOA", new double[] {2.0,2.0,2.0,2.0,2.0,2.0,2.0,2.0,2.0});
        table.put("type:Sample|NOI", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Sample|NOM", new double[] {2.0,3.0,2.0,3.0,3.0,3.0,7.0,2.0,2.0});
        table.put("type:Sample|NOM_ACC", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,4.0,0.0,0.0});
        table.put("type:Sample|NOM_NONACC", new double[] {2.0,3.0,2.0,3.0,3.0,3.0,3.0,2.0,2.0});
        table.put("type:Sample|NOO", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Sample|NOO_SUPERCLASS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Sample|NOPUBM", new double[] {2.0,3.0,2.0,3.0,3.0,3.0,7.0,0.0,2.0});
        table.put("type:Sample|NPA", new double[] {0.0,2.0,0.0,0.0,2.0,2.0,0.0,0.0,0.0});
        table.put("type:Sample|NSTATIC", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Sample|NSTATIC_FIELDS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Sample|RFC", new double[] {1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0});
        table.put("type:Sample|SHARED_ATTRIBUTES", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Sample|TCC", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,0.4666666666666667,1.0,1.0});
        table.put("type:Sample|UNUSED_IMPORTS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Sample|UNUSED_MEMBERS", new double[] {2.0,2.0,2.0,2.0,2.0,2.0,2.0,2.0,2.0});
        table.put("type:Sample|WMC", new double[] {4.0,5.0,4.0,5.0,5.0,5.0,9.0,4.0,4.0});
        table.put("type:Sample|WMC_SUB", new double[] {4.0,5.0,4.0,5.0,5.0,5.0,5.0,4.0,4.0});
        table.put("type:Sample|WOC", new double[] {4.0,5.0,4.0,5.0,5.0,5.0,9.0,4.0,4.0});
        table.put("type:Sample|NIF", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Helper|ACCESSED_TYPES", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Helper|AFD", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Helper|AFFECTED_CALLERS", new double[] {1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0});
        table.put("type:Helper|ANCESTORS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Helper|ATFD_MAX", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Helper|ATTR", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:Helper|AVG_CYCLO", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:Helper|AVG_LOC", new double[] {4.0,2.5,4.0,3.5,3.5,3.5,2.25,4.0,4.0});
        table.put("type:Helper|CBO", new double[] {1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0});
        table.put("type:Helper|CLIENT_CLASSES", new double[] {1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0});
        table.put("type:Helper|CLUMP_PARAMS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Helper|CM", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,3.0,0.0,0.0});
        table.put("type:Helper|CM_PAIRS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,3.0,0.0,0.0});
        table.put("type:Helper|CPFD", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Helper|CROSS_PACKAGE_GLOBAL_ACCESSES", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Helper|CYCLO", new double[] {1.0,2.0,1.0,2.0,2.0,2.0,4.0,1.0,1.0});
        table.put("type:Helper|DELEGATIONS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Helper|DIT", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:Helper|DUP_LINES", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Helper|DUP_LINES_LOCAL", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Helper|DUP_LINES_SIBLING", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Helper|DUP_RATIO", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Helper|FANIN", new double[] {1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0});
        table.put("type:Helper|FANOUT", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Helper|FDP_MAX", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Helper|GAGD", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Helper|HIT", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Helper|INDIRECT_DEPS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Helper|INHERITED_FIELDS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Helper|INHERITED_MEMBERS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Helper|INHERITED_REFUSED", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Helper|INHERITED_OPS_USED", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Helper|INHERITED_USED", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Helper|IS_ABSTRACT", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Helper|IS_ENUM", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Helper|IS_EXPORTED", new double[] {0.0,0.0,0.0,1.0,1.0,1.0,0.0,1.0,1.0});
        table.put("type:Helper|IS_INTERFACE", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Helper|IS_STRUCT", new double[] {0.0,0.0,0.0,0.0,0.0,1.0,0.0,1.0,1.0});
        table.put("type:Helper|LAA_MIN", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:Helper|LCC", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:Helper|LCOM", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Helper|LCOM_H", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,0.0,1.0,1.0});
        table.put("type:Helper|LOC", new double[] {4.0,5.0,4.0,7.0,7.0,7.0,9.0,4.0,4.0});
        table.put("type:Helper|MAX_CYCLO", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:Helper|MAX_LOC", new double[] {4.0,3.0,4.0,4.0,4.0,4.0,4.0,4.0,4.0});
        table.put("type:Helper|MAX_NESTING", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Helper|NCM", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,0.0,1.0,1.0});
        table.put("type:Helper|NDD", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Helper|NLOC", new double[] {4.0,5.0,4.0,7.0,7.0,7.0,9.0,4.0,4.0});
        table.put("type:Helper|NNEW", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,3.0,1.0,1.0});
        table.put("type:Helper|NOA", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:Helper|NOI", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Helper|NOM", new double[] {1.0,2.0,1.0,2.0,2.0,2.0,4.0,1.0,1.0});
        table.put("type:Helper|NOM_ACC", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,2.0,0.0,0.0});
        table.put("type:Helper|NOM_NONACC", new double[] {1.0,2.0,1.0,2.0,2.0,2.0,2.0,1.0,1.0});
        table.put("type:Helper|NOO", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Helper|NOO_SUPERCLASS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Helper|NOPUBM", new double[] {1.0,2.0,1.0,2.0,2.0,2.0,4.0,0.0,1.0});
        table.put("type:Helper|NPA", new double[] {0.0,1.0,1.0,1.0,1.0,1.0,1.0,0.0,0.0});
        table.put("type:Helper|NSTATIC", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Helper|NSTATIC_FIELDS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Helper|RFC", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Helper|SHARED_ATTRIBUTES", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Helper|TCC", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:Helper|UNUSED_IMPORTS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Helper|UNUSED_MEMBERS", new double[] {0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0});
        table.put("type:Helper|WMC", new double[] {1.0,2.0,1.0,2.0,2.0,2.0,4.0,1.0,1.0});
        table.put("type:Helper|WMC_SUB", new double[] {1.0,2.0,1.0,2.0,2.0,2.0,2.0,1.0,1.0});
        table.put("type:Helper|WOC", new double[] {1.0,2.0,1.0,2.0,2.0,2.0,4.0,1.0,1.0});
        table.put("type:Helper|NIF", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("method:Sample.run|ATFD", new double[] {1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0});
        table.put("method:Sample.run|ATFD_W", new double[] {2.0, 2.0, 2.0, 2.0, 2.0, 2.0, 1.0, 2.0, 2.0});
        table.put("method:Sample.run|CALLERS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("method:Sample.run|CHAIN_LENGTH", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("method:Sample.run|CYCLO", new double[] {3.0,3.0,3.0,3.0,3.0,3.0,3.0,3.0,3.0});
        table.put("method:Sample.run|FDP", new double[] {1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0});
        table.put("method:Sample.run|GLOBAL_ACCESSES", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("method:Sample.run|LAA", new double[] {0.5, 0.5, 0.5, 0.5, 0.5, 0.5, 0.5, 0.5, 0.5});
        table.put("method:Sample.run|LOC", new double[] {16.0,13.0,16.0,16.0,16.0,16.0,16.0,16.0,16.0});
        table.put("method:Sample.run|MAX_NESTING", new double[] {2.0,2.0,2.0,2.0,2.0,2.0,2.0,2.0,2.0});
        table.put("method:Sample.run|NLOC", new double[] {16.0,13.0,16.0,16.0,16.0,16.0,16.0,16.0,16.0});
        table.put("method:Sample.run|NPARAM", new double[] {4.0,4.0,4.0,4.0,4.0,4.0,4.0,4.0,4.0});
        table.put("method:Sample.run|RECURSIVE", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("method:Sample.run|EXTERNAL_CALLS", new double[] {1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0});
        table.put("method:Sample.run|EXTERNAL_TYPES", new double[] {1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0});
        table.put("method:Sample.step|ATFD", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("method:Sample.step|ATFD_W", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("method:Sample.step|CALLERS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("method:Sample.step|CHAIN_LENGTH", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("method:Sample.step|CYCLO", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("method:Sample.step|FDP", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("method:Sample.step|GLOBAL_ACCESSES", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("method:Sample.step|LAA", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("method:Sample.step|LOC", new double[] {3.0,2.0,3.0,3.0,3.0,3.0,3.0,3.0,3.0});
        table.put("method:Sample.step|MAX_NESTING", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("method:Sample.step|NLOC", new double[] {3.0,2.0,3.0,3.0,3.0,3.0,3.0,3.0,3.0});
        table.put("method:Sample.step|NPARAM", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("method:Sample.step|RECURSIVE", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("method:Sample.step|EXTERNAL_CALLS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("method:Sample.step|EXTERNAL_TYPES", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("method:Helper.add|ATFD", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("method:Helper.add|ATFD_W", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("method:Helper.add|CALLERS", new double[] {1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0});
        table.put("method:Helper.add|CHAIN_LENGTH", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("method:Helper.add|CYCLO", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("method:Helper.add|FDP", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("method:Helper.add|GLOBAL_ACCESSES", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("method:Helper.add|LAA", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("method:Helper.add|LOC", new double[] {4.0,3.0,4.0,4.0,4.0,4.0,4.0,4.0,4.0});
        table.put("method:Helper.add|MAX_NESTING", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("method:Helper.add|NLOC", new double[] {4.0,3.0,4.0,4.0,4.0,4.0,4.0,4.0,4.0});
        table.put("method:Helper.add|NPARAM", new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("method:Helper.add|RECURSIVE", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("method:Helper.add|EXTERNAL_CALLS", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("method:Helper.add|EXTERNAL_TYPES", new double[] {0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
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
            Path root = Path.of("src", "test", "resources", "cross", language);
            models.put(language, frontend.parse(ParseRequest.ofSources(List.of(root))));
        }
        return models;
    }

    /** The entity of a role of a language. */
    private static ModelEntity entityOf(String language, String role) {
        SystemModel model = MODELS.get(language);
        if (role.equals("system")) {
            return new SystemEntity(model);
        }
        if (role.equals("pkg")) {
            for (PackageNode pkg : model.packages()) {
                if (!pkg.directTypes().isEmpty()) {
                    return pkg;
                }
            }
            throw new AssertionError("the program of " + language + " has no package with types");
        }
        String[] parts = role.split(":");
        if (parts[0].equals("method")) {
            int dot = parts[1].indexOf('.');
            String typeName = parts[1].substring(0, dot);
            String memberName = parts[1].substring(dot + 1);
            TypeNode owner = typeNamed(model, language, typeName);
            for (BehaviouralNode member : owner.members()) {
                if (member.simpleName().equals(memberName)) {
                    return member;
                }
            }
            throw new AssertionError("the type " + typeName + " of " + language
                    + " has no member " + memberName);
        }
        return typeNamed(model, language, parts[1]);
    }

    /** The type of a program. */
    private static TypeNode typeNamed(SystemModel model, String language, String simpleName) {
        for (TypeNode type : model.types()) {
            if (type.simpleName().equals(simpleName)) {
                return type;
            }
        }
        throw new AssertionError("the program of " + language + " has no type " + simpleName);
    }

    /** The value of a measure of an entity. */
    private static double measure(String language, String role, String id) {
        ModelEntity entity = entityOf(language, role);
        MetricCalculator calculator = REGISTRY.find(id, entity);
        assertNotNull(calculator, "the measure " + id + " is not registered for the entity of " + role);
        return CONTEXTS.get(language).computeUnchecked(calculator, entity);
    }

    @Test
    @DisplayName("every measure of the program has the value of the table in every language")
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
                    double actual = measure(language, role, parts[1]);
                    assertEquals(expected, actual, 1e-9,
                            "the measure " + parts[1] + " of the " + role
                            + " in " + language);
                }
            }
        }
    }

    @Test
    @DisplayName("every measure of the registry is in the table")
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
    @DisplayName("the measures that differ from Java are the ones the audit writes down")
    void theMeasuresThatDifferFromJavaAreTheOnesTheAuditWritesDown() {
        for (int index = 1; index < LANGUAGES.size(); index++) {
            String language = LANGUAGES.get(index);
            int differing = 0;
            for (double[] values : TABLE.values()) {
                if (values[0] != values[index]) {
                    differing++;
                }
            }
            assertEquals(DIFFERING.get(language).intValue(), differing,
                    "the number of the measures of " + language + " that differ from Java");
        }
    }

    @Test
    @DisplayName("no measure of the program is missing in any language")
    void noMeasureIsMissingInAnyLanguage() {
        for (String language : LANGUAGES) {
            for (String role : ROLES) {
                ModelEntity entity = entityOf(language, role);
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