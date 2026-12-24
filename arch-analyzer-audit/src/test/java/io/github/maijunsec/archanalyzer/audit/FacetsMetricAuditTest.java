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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The audit of the facets that the three other programs of the audit do not reach.
 *
 * <p>The shapes program, the cross program and the reach program hold the
 * measures of the model that a program of the audit can hold, and the measure
 * that none of them reaches is compared with the other languages at zero: a
 * change in it would not turn the build red. This program holds the facets
 * that those three programs do not have, and it is written in the nine
 * languages, so that every one of them is measured in every language that can
 * hold it.
 *
 * <p>The program is made of two packages. The core holds a type with an
 * accessor, a base type and the type that overrides its member, a type that
 * holds the data that the other package reads, the second type of the pair of
 * parameters that travel together, a type that is abstract in the language
 * that has abstract classes and a type that is an alias in the language that
 * has type aliases; the app holds three readers that take the same pair of
 * parameters and read the data of the other package, and the caller that
 * fills their parameters.
 *
 * <p>The column of Java is the truth counted by hand: the reader of the type
 * of the other package reads three attributes of it, so the measure of the
 * foreign data is three and the measure of the providers is one; the three
 * readers take the same two types, so they carry a clump of parameters; the
 * helper is read by three types, so its attributes are shared; the reader of
 * the state of its own type is an accessor; the type that overrides the
 * member of its base overrides one member; and the import of the file of the
 * core is used by nothing.
 *
 * <p>The other columns record the behaviour of the other languages, and every
 * difference from the column of Java is a fact of the language:
 *
 * <ul>
 *   <li>C and C++ have no import and Go refuses an import that nothing uses,
 *       so the measure of the unused import is zero in them.</li>
 *   <li>Go and Rust have no class inheritance, so the type that overrides the
 *       member of its base is not in their program.</li>
 *   <li>Python has abstract classes, so the type that is abstract in the
 *       language that has them is abstract in Python.</li>
 *   <li>TypeScript and ArkTS have a type alias, and Go and Rust have a
 *       structure, so the measure of the structure is one in the four
 *       languages that have one.</li>
 * </ul>
 *
 * <p>The JavaScript column is the one that changed: the program of
 * JavaScript states no type for a parameter, and the types of the parameters
 * come from the call sites that fill them, so the coupling of the program is
 * the coupling of the program of Java. That is what the fix of the gap D72
 * bought, and the column that differs from Java in nothing is the evidence
 * of it.
 */
class FacetsMetricAuditTest {

    /** The languages of the audit, in the order of the columns of the table. */
    private static final List<String> LANGUAGES = List.of(
            "java", "python", "cxx", "typescript", "javascript", "arkts", "kotlin", "go", "rust");

    /**
     * The number of the cells of the table that differ from the column of Java, per
     * language. A language that starts or stops differing has to be written down in the
     * documentation of the audit.
     */
    private static final Map<String, Integer> DIFFERING = Map.of(
            "java", 0, "python", 1, "cxx", 1, "typescript", 1, "javascript", 0,
            "arkts", 1, "kotlin", 0, "go", 3, "rust", 3);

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
        table.put("type:Holder|NOM_ACC",
                new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:Holder|UNUSED_IMPORTS",
                new double[] {1.0,1.0,0.0,1.0,1.0,1.0,1.0,0.0,1.0});
        table.put("type:Derived|NOO_SUPERCLASS",
                new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,Double.NaN,Double.NaN});
        table.put("method:ReaderOne.read|ATFD",
                new double[] {3.0,3.0,3.0,3.0,3.0,3.0,3.0,3.0,3.0});
        table.put("method:ReaderOne.read|FDP",
                new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:ReaderOne|CPFD",
                new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:ReaderOne|CLUMP_PARAMS",
                new double[] {1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0,1.0});
        table.put("type:Helper|SHARED_ATTRIBUTES",
                new double[] {3.0,3.0,3.0,3.0,3.0,3.0,3.0,3.0,3.0});
        table.put("type:Sketch|IS_ABSTRACT",
                new double[] {0.0,1.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0});
        table.put("type:Alias|IS_STRUCT",
                new double[] {0.0,0.0,0.0,1.0,0.0,1.0,0.0,1.0,1.0});
        table.put("type:Square|DUP_LINES_SIBLING",
                new double[] {Double.NaN,Double.NaN,Double.NaN,Double.NaN,Double.NaN,
                        Double.NaN,Double.NaN,Double.NaN,6.0});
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
            Path root = Path.of("src", "test", "resources", "facets", language);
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

    @Test
    @DisplayName("the coupling of a JavaScript program that writes no type down is the coupling of a Java program")
    void theCouplingOfJavaScriptIsTheCouplingOfJava() {
        for (Map.Entry<String, double[]> entry : TABLE.entrySet()) {
            if (!entry.getKey().endsWith("|ATFD") && !entry.getKey().endsWith("|FDP")
                    && !entry.getKey().endsWith("|CPFD")
                    && !entry.getKey().endsWith("|CLUMP_PARAMS")
                    && !entry.getKey().endsWith("|SHARED_ATTRIBUTES")) {
                continue;
            }
            double expected = entry.getValue()[0];
            double actual = entry.getValue()[4];
            assertEquals(expected, actual,
                    "the measure of " + entry.getKey() + " in JavaScript");
        }
    }

    @Test
    @DisplayName("the model of the program holds no gap in any of the nine languages")
    void theModelOfTheProgramHoldsNoGap() {
        for (String language : LANGUAGES) {
            SystemModel model = MODELS.get(language);
            assertEquals(0, model.unresolvedReferences(),
                    "the references that were not found in " + language);
        }
    }

    // ---- helpers -------------------------------------------------------------

    /** The entity of a role of a language, or null when the program holds none. */
    private static ModelEntity entityOf(SystemModel model, String role) {
        if (role.equals("system")) {
            return new SystemEntity(model);
        }
        String[] parts = role.split(":");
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
