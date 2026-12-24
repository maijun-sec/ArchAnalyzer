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

package io.github.maijunsec.archanalyzer.typescript;

import io.github.maijunsec.archanalyzer.core.analysis.Analyzer;
import io.github.maijunsec.archanalyzer.core.frontend.ParseRequest;
import io.github.maijunsec.archanalyzer.core.metrics.MetricCalculator;
import io.github.maijunsec.archanalyzer.core.metrics.MetricContext;
import io.github.maijunsec.archanalyzer.core.metrics.MetricRegistry;
import io.github.maijunsec.archanalyzer.core.model.BehaviouralNode;
import io.github.maijunsec.archanalyzer.core.model.ModelEntity;
import io.github.maijunsec.archanalyzer.core.model.RelationKind;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import io.github.maijunsec.archanalyzer.java.JavaParserFrontend;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * The same code, written in two languages, has to produce the same numbers.
 *
 * <p>The two samples of the test carry the same statements, the same control
 * structures and the same members. Every measure that does not depend on the
 * conventions of a language therefore has to come out equal: the complexity,
 * the depth of the nesting, the number of parameters, the number of
 * attributes and the weight of the type.
 *
 * <p>The length of a member is the one measure that cannot be compared. A
 * Java method is written with braces and a TypeScript one is written with
 * braces as well, but the two spellings of the same body have a different
 * number of lines. That is a property of the languages, not a defect of the
 * analyzer.
 *
 * <p>The coupling is part of the family that can be compared. The samples
 * hold a type that calls into another one and reads its state, and the two
 * languages have to count that coupling the same way: the same number of call
 * relations, the same fan-out and fan-in, and the same values of AFD, ATFD,
 * FDP, LAA and CBO.
 */
class CrossLanguageConsistencyTest {

    private static final Path CROSS = Path.of("src", "test", "resources", "cross");

    /** The measures of the model. */
    private static final MetricRegistry REGISTRY = Analyzer.defaultMetrics();

    private static SystemModel javaModel;
    private static SystemModel typescriptModel;
    private static MetricContext javaContext;
    private static MetricContext typescriptContext;

    private static synchronized SystemModel javaModel() {
        if (javaModel == null) {
            javaModel = new JavaParserFrontend().parse(ParseRequest.ofSources(List.of(CROSS)));
            javaContext = new MetricContext(javaModel);
        }
        return javaModel;
    }

    private static synchronized SystemModel typescriptModel() {
        if (typescriptModel == null) {
            typescriptModel = new TypeScriptFrontend().parse(ParseRequest.ofSources(List.of(CROSS)));
            typescriptContext = new MetricContext(typescriptModel);
        }
        return typescriptModel;
    }

    private static synchronized MetricContext javaContext() {
        javaModel();
        return javaContext;
    }

    private static synchronized MetricContext typescriptContext() {
        typescriptModel();
        return typescriptContext;
    }

    @Test
    @DisplayName("the same code yields the same numbers in Java and in TypeScript")
    void theSameCodeYieldsTheSameNumbers() {
        for (String name : List.of("Sample", "Helper")) {
            TypeNode javaType = typeNamed(javaModel(), name);
            TypeNode typescriptType = typeNamed(typescriptModel(), name);
            assertEquals(javaType.fields().size(), typescriptType.fields().size(),
                    "the number of attributes of " + name);
            assertEquals(javaType.members().size(), typescriptType.members().size(),
                    "the number of members of " + name);
            assertEquals(weight(javaType), weight(typescriptType), "the weight of " + name);
        }

        for (String name : List.of("run", "step")) {
            BehaviouralNode javaMethod = memberNamed(typeNamed(javaModel(), "Sample"), name);
            BehaviouralNode typescriptMethod = memberNamed(typeNamed(typescriptModel(), "Sample"), name);
            assertEquals(javaMethod.cyclomaticComplexity(), typescriptMethod.cyclomaticComplexity(),
                    "the complexity of " + name);
            assertEquals(javaMethod.maxNestingDepth(), typescriptMethod.maxNestingDepth(),
                    "the nesting of " + name);
            assertEquals(javaMethod.parameterTypes().size(), typescriptMethod.parameterTypes().size(),
                    "the parameters of " + name);
        }
    }

    @Test
    @DisplayName("the same code yields the same coupling in Java and in TypeScript")
    void theSameCodeYieldsTheSameCoupling() {
        assertEquals(callRelations(javaModel()), callRelations(typescriptModel()),
                "the number of call relations");

        for (String name : List.of("Sample", "Helper")) {
            TypeNode javaType = typeNamed(javaModel(), name);
            TypeNode typescriptType = typeNamed(typescriptModel(), name);
            assertEquals(count(javaContext(), "FANOUT", javaType),
                    count(typescriptContext(), "FANOUT", typescriptType), "the fan-out of " + name);
            assertEquals(count(javaContext(), "FANIN", javaType),
                    count(typescriptContext(), "FANIN", typescriptType), "the fan-in of " + name);
            assertEquals(count(javaContext(), "CBO", javaType),
                    count(typescriptContext(), "CBO", typescriptType), "the coupling of " + name);
            assertEquals(measure(javaContext(), "AFD", javaType),
                    measure(typescriptContext(), "AFD", typescriptType), 1e-9,
                    "the average foreign data of " + name);
        }

        BehaviouralNode javaMethod = memberNamed(typeNamed(javaModel(), "Sample"), "run");
        BehaviouralNode typescriptMethod = memberNamed(typeNamed(typescriptModel(), "Sample"), "run");
        assertEquals(count(javaContext(), "ATFD", javaMethod),
                count(typescriptContext(), "ATFD", typescriptMethod), "the foreign data of run");
        assertEquals(count(javaContext(), "FDP", javaMethod),
                count(typescriptContext(), "FDP", typescriptMethod), "the foreign data providers of run");
        assertEquals(measure(javaContext(), "LAA", javaMethod),
                measure(typescriptContext(), "LAA", typescriptMethod), 1e-9,
                "the locality of the attribute accesses of run");
    }

    private TypeNode typeNamed(SystemModel model, String name) {
        return model.types().stream()
                .filter(type -> type.simpleName().equals(name))
                .findFirst()
                .orElseThrow(() -> new AssertionError("the sample has no type " + name));
    }

    private BehaviouralNode memberNamed(TypeNode type, String name) {
        return type.members().stream()
                .filter(member -> member.simpleName().equals(name))
                .findFirst()
                .orElseThrow(() -> new AssertionError(
                        "the type " + type.fqn() + " has no member " + name));
    }

    /** The sum of the complexities of the members, the weight of a type. */
    private int weight(TypeNode type) {
        int total = 0;
        for (BehaviouralNode member : type.members()) {
            total += member.cyclomaticComplexity();
        }
        return total;
    }

    /** The number of call relations of the model. */
    private long callRelations(SystemModel model) {
        return model.relations().stream()
                .filter(relation -> relation.kind() == RelationKind.CALL)
                .count();
    }

    /** The value of a measure of the model. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private double measure(MetricContext context, String id, ModelEntity entity) {
        MetricCalculator calculator = REGISTRY.find(id, entity);
        assertNotNull(calculator, "the measure " + id + " is not registered for this entity");
        Object value = context.value(calculator, entity);
        return value instanceof Number number ? number.doubleValue() : Double.NaN;
    }

    /** The value of a measure of the model that is a whole number. */
    private int count(MetricContext context, String id, ModelEntity entity) {
        return (int) measure(context, id, entity);
    }
}
