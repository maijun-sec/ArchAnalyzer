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
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The audit of the thirteen measures that the two other programs never reach.
 *
 * <p>The shapes program and the cross program of the audit hold 86 of the 106
 * measures in Java, and a measure that never leaves zero is compared with the
 * other languages at zero: a change in it would not turn the build red. This
 * program holds the thirteen features that those two programs do not have, and
 * it is written in the nine languages, so that every one of the thirteen is
 * measured in every language that can hold it.
 *
 * <p>The program is made of two packages. The core holds a hierarchy of three
 * types, two twins that write the same lines, a registry that three types
 * read, three readers that take the same group of parameters, a chain of
 * calls, a type with a static member and a reader of the data of the other
 * package; the configuration holds the settings that the core reads, a
 * global variable of its own and a third copy of the body of the twins, so
 * that the two packages write the same lines.
 *
 * <p>The column of Java is the truth counted by hand: the twins write five
 * lines that are the same, so the six lines of their body fall into a
 * duplicated block and the share of the type is six lines out of seven; the
 * middle reads the state of its ancestor, so the measure of the inherited
 * state is one; the type with the static member holds one static member; the
 * registry is read by three types, so its attribute is shared; the three
 * readers take the same two types, so they carry a clump of parameters; the
 * reader of the other package takes its data from the settings of that
 * package, so the measure of the foreign data is one; the chain of the calls
 * is two calls long; the two packages write the same six lines, so the twelve
 * lines of them that the core holds and the six lines that the configuration
 * holds are the external duplication of the two packages; and the program
 * holds eighteen lines that are written twice out of the fifty-two lines of
 * code, so the share of the duplication of the system is eighteen
 * fifty-seconds.
 *
 * <p>The other columns record the behaviour of the other languages, and every
 * difference from the column of Java is a fact of the language:
 *
 * <ul>
 *   <li>Python writes a docstring in every method, so the body of the twins
 *       holds seven lines and the whole of the body is duplicated. The copy
 *       that the other package holds is seven lines as well, so the external
 *       duplication of the two packages is fourteen lines and not twelve.</li>
 *   <li>Go writes the receiver of a method into the line that declares it,
 *       and the name of the type of the receiver is part of that line, so
 *       the copy in the other package matches only the five lines of the
 *       body and not the line that declares the method: the external
 *       duplication of the two packages is ten lines and not twelve.</li>
 *   <li>Java has no free function and no global variable, so the two measures
 *       of the system are zero in Java and one in the eight other languages
 *       that have them.</li>
 *   <li>Go and Rust have no class inheritance, so the measure of the
 *       inherited state is zero in them; Rust has no supertype at all, so the
 *       duplication of the siblings is zero in it, while Go reaches it
 *       through the promise that the two twins keep.</li>
 *   <li>Go and Rust have no static member, so the type that holds one in the
 *       other seven languages is not in their program.</li>
 *   <li>Kotlin writes the static member in the companion object of the type,
 *       so the measure of the static members of the type is zero there.</li>
 *   <li>JavaScript states no type for a parameter, so the compiler cannot
 *       tell which type the receiver of a call belongs to, and the measures
 *       that rest on it stay at zero: the clump of the parameters, the
 *       foreign data and the shared attributes.</li>
 * </ul>
 */
class ReachMetricAuditTest {

    /** The languages of the audit, in the order of the columns of the table. */
    private static final List<String> LANGUAGES = List.of(
            "java", "python", "cxx", "typescript", "javascript", "arkts", "kotlin", "go", "rust");

    /** The entities of the program that the audit looks at. */
    private static final List<String> ROLES = List.of(
            "system", "pkg:core", "pkg:config",
            "type:TwinOne", "type:TwinTwo", "type:Middle", "type:Tally",
            "type:Registry", "type:ReaderOne", "type:Reader", "method:Chain.run");

    /**
     * The thirteen measures the two other programs of the audit never reach.
     *
     * <p>They are the ones the third program of the audit holds.
     */
    private static final List<String> THE_THIRTEEN = List.of(
            "CHAIN_LENGTH", "CLUMP_PARAMS", "CPFD", "CROSS_PACKAGE_GLOBAL_ACCESSES",
            "DUP_LINES", "DUP_LINES_PACKAGE", "DUP_LINES_SIBLING", "DUP_RATIO",
            "INHERITED_USED", "NSTATIC",
            "SHARED_ATTRIBUTES", "SYS_DUPLICATION", "SYS_FREE_FUNCTIONS");

    /**
     * The number of the cells of the table that differ from the column of
     * Java, per language. A language that starts or stops differing has to be
     * written down in the documentation of the audit.
     */
    private static final Map<String, Integer> DIFFERING = Map.of(
            "java", 0, "python", 8, "cxx", 3, "typescript", 3, "javascript", 6,
            "arkts", 3, "kotlin", 4, "go", 7, "rust", 6);

    /** The measures of the model. */
    private static final MetricRegistry REGISTRY = Analyzer.defaultMetrics();

    /**
     * The value of every measure of every entity of the program, per language.
     *
     * <p>The table is filled one measure at a time and not in one call: a call
     * with hundreds of arguments makes the compiler guess the type of every one
     * of them, and the guess takes minutes.
     */
    private static Map<String, double[]> table() {
        Map<String, double[]> table = new LinkedHashMap<>();
        table.put("method:Chain.run|CHAIN_LENGTH",
                new double[] {2.0,2.0,2.0,2.0,2.0,2.0,2.0,2.0,2.0});
        table.put("type:ReaderOne|CLUMP_PARAMS",
                new double[] {1.0,1.0,1.0,1.0,0.0,1.0,1.0,1.0,1.0});
        table.put("type:Reader|CPFD",
                new double[] {1.0,1.0,1.0,1.0,0.0,1.0,1.0,1.0,1.0});
        table.put("type:Reader|CROSS_PACKAGE_GLOBAL_ACCESSES",
                new double[] {0.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:TwinOne|DUP_LINES",
                new double[] {6.0,7.0,6.0,6.0,6.0,6.0,6.0,6.0,6.0});
        table.put("type:TwinOne|DUP_LINES_SIBLING",
                new double[] {6.0,7.0,6.0,6.0,6.0,6.0,6.0,6.0,0.0});
        table.put("type:TwinOne|DUP_RATIO",
                new double[] {0.8571428571428571,1.0,0.8571428571428571,
                        0.8571428571428571,0.8571428571428571,0.8571428571428571,
                        0.8571428571428571,0.8571428571428571,0.8571428571428571});
        table.put("type:Middle|INHERITED_USED",
                new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,0.0,0.0});
        table.put("type:Tally|NSTATIC",
                new double[] {1.0,1.0,1.0,1.0,1.0,1.0,0.0,Double.NaN,Double.NaN});
        table.put("type:Registry|SHARED_ATTRIBUTES",
                new double[] {1.0,1.0,1.0,1.0,0.0,1.0,1.0,1.0,1.0});
        table.put("system|SYS_DUPLICATION",
                new double[] {0.34615384615384615,0.3442622950819672,0.3050847457627119,
                        0.32727272727272727,0.32727272727272727,0.32727272727272727,
                        0.2903225806451613,0.3333333333333333,0.35294117647058826});
        table.put("system|SYS_FREE_FUNCTIONS",
                new double[] {0.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("pkg:core|DUP_LINES_PACKAGE",
                new double[] {12.0,14.0,12.0,12.0,12.0,12.0,12.0,10.0,12.0});
        table.put("pkg:config|DUP_LINES_PACKAGE",
                new double[] {6.0,7.0,6.0,6.0,6.0,6.0,6.0,5.0,6.0});
        return table;
    }

    /** The value of every measure of every entity of the program, per language. */
    private static final Map<String, double[]> TABLE = table();

    /** The models of the program, one per language. */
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
            Path root = Path.of("src", "test", "resources", "reach", language);
            models.put(language, frontend.parse(ParseRequest.ofSources(List.of(root))));
        }
        return models;
    }

    @Test
    @DisplayName("every measure of the program has the value of the table in every language")
    void everyMeasureHasTheValueOfTheTable() {
        for (Map.Entry<String, double[]> entry : TABLE.entrySet()) {
            String[] parts = entry.getKey().split("\\|");
            for (int index = 0; index < LANGUAGES.size(); index++) {
                String language = LANGUAGES.get(index);
                double expected = entry.getValue()[index];
                if (Double.isNaN(expected)) {
                    // The measure is not applicable in the language: the
                    // program does not hold the feature it needs, and the
                    // entity it would be measured on is not there.
                    assertNull(entityOf(MODELS.get(language), parts[0]),
                            "the entity of the " + parts[0] + " in " + language);
                    continue;
                }
                double actual = measure(language, parts[0], parts[1]);
                assertEquals(expected, actual, 1e-9,
                        "the measure " + parts[1] + " of the " + parts[0]
                                + " in " + language);
            }
        }
    }

    @Test
    @DisplayName("the thirteen measures the other programs never reach are all in the table")
    void theThirteenMeasuresAreInTheTable() {
        Set<String> inTable = new TreeSet<>();
        for (String key : TABLE.keySet()) {
            inTable.add(key.substring(key.indexOf('|') + 1));
        }
        assertEquals(new TreeSet<>(THE_THIRTEEN), inTable,
                "the measures of the table that are not one of the thirteen");
    }

    @Test
    @DisplayName("every measure of the thirteen is reached by the program")
    void everyMeasureOfTheThirteenIsReached() {
        for (String id : THE_THIRTEEN) {
            boolean reached = false;
            for (Map.Entry<String, double[]> entry : TABLE.entrySet()) {
                if (!entry.getKey().endsWith("|" + id)) {
                    continue;
                }
                for (double value : entry.getValue()) {
                    if (!Double.isNaN(value) && value != 0.0) {
                        reached = true;
                    }
                }
            }
            assertTrue(reached, "the measure " + id + " is zero in every language");
        }
    }

    @Test
    @DisplayName("the measures that differ from Java are the ones the audit writes down")
    void theMeasuresThatDifferFromJavaAreTheOnesTheAuditWritesDown() {
        for (int index = 1; index < LANGUAGES.size(); index++) {
            String language = LANGUAGES.get(index);
            int differing = 0;
            for (Map.Entry<String, double[]> entry : TABLE.entrySet()) {
                double expected = entry.getValue()[0];
                double actual = entry.getValue()[index];
                if (Double.isNaN(expected) != Double.isNaN(actual)) {
                    differing++;
                    continue;
                }
                if (!Double.isNaN(expected) && expected != actual) {
                    differing++;
                }
            }
            assertEquals(DIFFERING.get(language).intValue(), differing,
                    "the number of the measures of " + language + " that differ from Java");
        }
    }

    // ---- helpers -------------------------------------------------------------

    /** The entity of a role of a language, or null when the program holds none. */
    private static ModelEntity entityOf(SystemModel model, String role) {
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
        if (parts[0].equals("method")) {
            int dot = parts[1].indexOf('.');
            TypeNode owner = typeNamed(model, parts[1].substring(0, dot));
            if (owner == null) {
                return null;
            }
            for (BehaviouralNode member : owner.members()) {
                // The name of a member is written as it is in Java, and the
                // lookup ignores the case, for Go writes the name of a
                // member with a capital letter.
                if (member.simpleName().equalsIgnoreCase(parts[1].substring(dot + 1))) {
                    return member;
                }
            }
            return null;
        }
        return typeNamed(model, parts[1]);
    }

    /** The type of a program, or null when the program holds none. */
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
        ModelEntity entity = entityOf(MODELS.get(language), role);
        assertNotNull(entity, "the entity of the " + role + " in " + language);
        MetricCalculator calculator = REGISTRY.find(id, entity);
        assertNotNull(calculator, "the measure " + id + " is not registered for the entity of " + role);
        return CONTEXTS.get(language).computeUnchecked(calculator, entity);
    }
}
