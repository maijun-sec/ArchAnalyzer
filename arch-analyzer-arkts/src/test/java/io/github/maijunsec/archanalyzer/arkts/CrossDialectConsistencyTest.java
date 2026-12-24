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

package io.github.maijunsec.archanalyzer.arkts;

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
import io.github.maijunsec.archanalyzer.typescript.TypeScriptFrontend;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * The same code, written in ArkTS and in TypeScript, has to produce the
 * same numbers.
 *
 * <p>The two samples of the test carry the same statements, the same
 * control structures and the same members. Every measure that does not
 * depend on the conventions of a language therefore has to come out equal:
 * the complexity, the depth of the nesting, the number of parameters, the
 * number of attributes and the weight of the type.
 *
 * <p>The length of a member is the one measure that cannot be compared, and
 * neither can the types of the parameters: a TypeScript source states them
 * and an ArkTS one states them as well, but the conventions of the two
 * languages are not the same.
 *
 * <p>The coupling is part of the family that can be compared. The samples
 * hold a type that calls into another one and reads its state, and the two
 * dialects have to count that coupling the same way: the same number of call
 * relations, the same fan-out and fan-in, and the same values of AFD, ATFD,
 * FDP, LAA and CBO.
 *
 * <p>The two sides live in two directories of their own, because the ArkTS
 * frontend reads the TypeScript files of a mixed project as well: had the
 * two samples shared a directory, the model would have held the two types
 * "Sample" and "Helper" twice.
 */
class CrossDialectConsistencyTest {

    /** The TypeScript side of the pair of samples. */
    private static final Path TYPESCRIPT = Path.of("src", "test", "resources", "cross", "typescript");

    /** The ArkTS side of the pair of samples. */
    private static final Path ARKTS = Path.of("src", "test", "resources", "cross", "arkts");

    /** The measures of the model. */
    private static final MetricRegistry REGISTRY = Analyzer.defaultMetrics();

    private static SystemModel typescriptModel;
    private static SystemModel arktsModel;
    private static MetricContext typescriptContext;
    private static MetricContext arktsContext;

    private static synchronized SystemModel typescriptModel() {
        if (typescriptModel == null) {
            typescriptModel = new TypeScriptFrontend().parse(ParseRequest.ofSources(List.of(TYPESCRIPT)));
            typescriptContext = new MetricContext(typescriptModel);
        }
        return typescriptModel;
    }

    private static synchronized SystemModel arktsModel() {
        if (arktsModel == null) {
            arktsModel = new ArkTSFrontend().parse(ParseRequest.ofSources(List.of(ARKTS)));
            arktsContext = new MetricContext(arktsModel);
        }
        return arktsModel;
    }

    private static synchronized MetricContext typescriptContext() {
        typescriptModel();
        return typescriptContext;
    }

    private static synchronized MetricContext arktsContext() {
        arktsModel();
        return arktsContext;
    }

    @Test
    @DisplayName("the same code yields the same numbers in ArkTS and in TypeScript")
    void arktsYieldsTheSameNumbers() {
        for (String name : List.of("Sample", "Helper")) {
            compare(typeNamed(typescriptModel(), name), typeNamed(arktsModel(), name));
        }

        for (String name : List.of("run", "step")) {
            BehaviouralNode one = memberNamed(typeNamed(typescriptModel(), "Sample"), name);
            BehaviouralNode two = memberNamed(typeNamed(arktsModel(), "Sample"), name);
            assertEquals(one.cyclomaticComplexity(), two.cyclomaticComplexity(),
                    "the complexity of " + name);
            assertEquals(one.maxNestingDepth(), two.maxNestingDepth(),
                    "the nesting of " + name);
            assertEquals(one.parameterTypes().size(), two.parameterTypes().size(),
                    "the parameters of " + name);
        }
    }

    @Test
    @DisplayName("the same code yields the same coupling in ArkTS and in TypeScript")
    void arktsYieldsTheSameCoupling() {
        assertEquals(callRelations(typescriptModel()), callRelations(arktsModel()),
                "the number of call relations");

        for (String name : List.of("Sample", "Helper")) {
            TypeNode typescript = typeNamed(typescriptModel(), name);
            TypeNode arkts = typeNamed(arktsModel(), name);
            assertEquals(count(typescriptContext(), "FANOUT", typescript),
                    count(arktsContext(), "FANOUT", arkts), "the fan-out of " + name);
            assertEquals(count(typescriptContext(), "FANIN", typescript),
                    count(arktsContext(), "FANIN", arkts), "the fan-in of " + name);
            assertEquals(count(typescriptContext(), "CBO", typescript),
                    count(arktsContext(), "CBO", arkts), "the coupling of " + name);
            assertEquals(measure(typescriptContext(), "AFD", typescript),
                    measure(arktsContext(), "AFD", arkts), 1e-9,
                    "the average foreign data of " + name);
        }

        BehaviouralNode typescriptMethod = memberNamed(typeNamed(typescriptModel(), "Sample"), "run");
        BehaviouralNode arktsMethod = memberNamed(typeNamed(arktsModel(), "Sample"), "run");
        assertEquals(count(typescriptContext(), "ATFD", typescriptMethod),
                count(arktsContext(), "ATFD", arktsMethod), "the foreign data of run");
        assertEquals(count(typescriptContext(), "FDP", typescriptMethod),
                count(arktsContext(), "FDP", arktsMethod), "the foreign data providers of run");
        assertEquals(measure(typescriptContext(), "LAA", typescriptMethod),
                measure(arktsContext(), "LAA", arktsMethod), 1e-9,
                "the locality of the attribute accesses of run");
    }

    /** The measures that do not depend on the conventions of a language. */
    private void compare(TypeNode typescript, TypeNode other) {
        String name = typescript.simpleName();
        assertEquals(typescript.fields().size(), other.fields().size(),
                "the number of attributes of " + name);
        assertEquals(typescript.members().size(), other.members().size(),
                "the number of members of " + name);
        assertEquals(weight(typescript), weight(other), "the weight of " + name);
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
