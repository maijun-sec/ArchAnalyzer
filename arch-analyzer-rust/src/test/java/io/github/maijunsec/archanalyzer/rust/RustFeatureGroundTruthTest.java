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

import io.github.maijunsec.archanalyzer.core.analysis.Analyzer;
import io.github.maijunsec.archanalyzer.core.frontend.ParseRequest;
import io.github.maijunsec.archanalyzer.core.metrics.MetricCalculator;
import io.github.maijunsec.archanalyzer.core.metrics.MetricContext;
import io.github.maijunsec.archanalyzer.core.metrics.MetricRegistry;
import io.github.maijunsec.archanalyzer.core.model.BehaviouralNode;
import io.github.maijunsec.archanalyzer.core.model.ModelEntity;
import io.github.maijunsec.archanalyzer.core.model.PackageNode;
import io.github.maijunsec.archanalyzer.core.model.StructuralNode;
import io.github.maijunsec.archanalyzer.core.model.SystemEntity;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeKind;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The truth of the abilities of Rust that the other languages do not have.
 *
 * <p>The program of the test holds a promise and the type that keeps it, a
 * generic type, a lifetime, a variable of the module, a macro and a match.
 * Every number of this test is counted by hand from the source of the
 * program, and not read from the output of the tool.
 */
class RustFeatureGroundTruthTest {

    /** The program of the test. */
    private static final Path SAMPLE = Path.of("src", "test", "resources", "rust", "features");

    /** The model of the program. */
    private static final SystemModel MODEL = model();

    /** The context of the model: it holds the indexes of the measures. */
    private static final MetricContext CONTEXT = new MetricContext(MODEL);

    /** The model of the program. */
    private static SystemModel model() {
        return new RustFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    /** The measures of the model. */
    private static final MetricRegistry REGISTRY = Analyzer.defaultMetrics();

    /** The value of a measure of an entity. */
    private static double measure(String id, ModelEntity entity) {
        MetricCalculator<?, ?> calculator = REGISTRY.find(id, entity);
        assertNotNull(calculator, "the measure " + id + " is not registered for the entity");
        return CONTEXT.computeUnchecked(calculator, entity);
    }

    @Test
    @DisplayName("a trait is a promise and not an ancestor")
    void aTraitIsAPromiseAndNotAnAncestor() {
        SystemModel model = MODEL;
        TypeNode drawable = model.typeByFqn("features.Drawable").orElseThrow();
        TypeNode canvas = model.typeByFqn("features.Canvas").orElseThrow();

        // The trait is a promise: it is a type of the model with the kind
        // of an interface, and it is abstract.
        assertEquals(TypeKind.INTERFACE, drawable.kind());
        assertTrue(drawable.isAbstract());

        // The type that keeps the promise is below it in the model, and the
        // edge is the one of the implementation of the trait.
        assertEquals(Set.of(drawable), canvas.superTypes());
        assertEquals(Set.of(canvas), drawable.subTypes());

        // A promise is not an ancestor: the depth of the inheritance of the
        // type is one and it has no ancestor at all. The number of the
        // operations it inherits is the number of the members of the
        // promise, the member that keeps the promise replaces the member of
        // the promise, and the number of the new members it writes is zero.
        assertEquals(1.0, measure("DIT", canvas));
        assertEquals(0.0, measure("ANCESTORS", canvas));
        assertEquals(0.0, measure("NDD", canvas));
        assertEquals(0.0, measure("HIT", canvas));
        assertEquals(1.0, measure("NOI", canvas));
        assertEquals(1.0, measure("NOO", canvas));
        assertEquals(0.0, measure("NOO_SUPERCLASS", canvas));
        assertEquals(0.0, measure("NNEW", canvas));
    }

    @Test
    @DisplayName("a value of a promise reaches the member of the trait")
    void aValueOfAPromiseReachesTheMemberOfTheTrait() {
        SystemModel model = MODEL;
        BehaviouralNode member = member(model, "features.draw_anything(1)");

        // The parameter is written `&dyn Drawable`: the type of the value
        // is the promise itself, and the call reaches the member of the
        // promise and not the member of a type that keeps it.
        assertEquals(Set.of("features.Drawable.draw(0)"), member.calledMethods());
        assertEquals(Set.of("features.Drawable"), member.referencedTypes());
    }

    @Test
    @DisplayName("a generic type is an ordinary type and a type parameter is a known name")
    void aGenericTypeIsAnOrdinaryType() {
        SystemModel model = MODEL;
        TypeNode stack = model.typeByFqn("features.Stack").orElseThrow();

        // The name of the type is the name it is written with: the type
        // parameters are not part of it.
        assertEquals(TypeKind.STRUCT, stack.kind());
        assertTrue(model.typeByFqn("features.Stack<T>").isEmpty());
        assertTrue(model.typeByFqn("features.T").isEmpty());

        // The type parameter is a name the source declares, so it is never
        // a type the model is missing.
        assertEquals(0, model.unresolvedReferences());
    }

    @Test
    @DisplayName("a lifetime is not a type")
    void aLifetimeIsNotAType() {
        SystemModel model = MODEL;

        // The type that borrows for a time is an ordinary type, and the
        // lifetime is not a type of the model.
        assertTrue(model.typeByFqn("features.Holder").isPresent());
        assertTrue(model.typeByFqn("features.'a").isEmpty());

        // The member that borrows takes no parameter: the receiver is not
        // a parameter.
        BehaviouralNode get = member(model, "features.Holder.get(0)");
        assertEquals(0, get.parameterTypes().size());
    }

    @Test
    @DisplayName("a static of a module is a global variable")
    void aStaticOfAModuleIsAGlobalVariable() {
        SystemModel model = MODEL;
        PackageNode root = model.packageByFqn("features").orElseThrow();
        Set<String> globals = new LinkedHashSet<>();
        for (StructuralNode field : root.fields()) {
            globals.add(field.simpleName());
        }
        // The static of the module is a global variable of the module, and
        // the module holds it and no type does.
        assertEquals(Set.of("CALLS"), globals);
        assertEquals(1.0, measure("SYS_GLOBALS", new SystemEntity(MODEL)));

        // The member that counts reads the global, and the count of the
        // accesses to the global data is one.
        BehaviouralNode count = member(model, "features.count(0)");
        assertEquals(1.0, measure("GLOBAL_ACCESSES", count));
    }

    @Test
    @DisplayName("a macro is a member of its module and a call of a macro is a call")
    void aMacroIsAMemberOfItsModuleAndACallOfAMacroIsACall() {
        SystemModel model = MODEL;
        PackageNode root = model.packageByFqn("features").orElseThrow();
        Set<String> members = new LinkedHashSet<>();
        for (BehaviouralNode member : root.members()) {
            members.add(member.fqn());
        }
        // The macro is a member of the module that holds it, and the body
        // of the macro is not read: the grammar cannot read it.
        assertTrue(members.contains("features.twice(0)"), members.toString());

        // The call of the macro reaches the macro.
        BehaviouralNode double_ = member(model, "features.double(1)");
        assertEquals(Set.of("features.twice(0)"), double_.calledMethods());
    }

    @Test
    @DisplayName("the arms of a match are the decision points")
    void theArmsOfAMatchAreTheDecisionPoints() {
        SystemModel model = MODEL;
        BehaviouralNode classify = member(model, "features.classify(1)");

        // The match has three arms: the match itself decides nothing, the
        // arms do. The complexity is one plus the number of the arms.
        assertEquals(4, classify.cyclomaticComplexity());
        assertEquals(1, classify.maxNestingDepth());
    }

    @Test
    @DisplayName("the model of the program has no gap")
    void theModelOfTheProgramHasNoGap() {
        SystemModel model = MODEL;
        Map<String, Integer> kinds = new LinkedHashMap<>();
        for (TypeNode type : model.types()) {
            kinds.put(type.fqn(), type.kind().ordinal());
        }
        // Four types: a promise, a type that keeps it, a generic type and a
        // type that borrows for a time.
        assertEquals(Set.of("features.Drawable", "features.Canvas",
                "features.Stack", "features.Holder"), kinds.keySet());
        assertEquals(0, model.unresolvedReferences());
    }

    /** The member of a qualified name, or null when the model holds none. */
    private static BehaviouralNode member(SystemModel model, String fqn) {
        for (PackageNode pkg : model.packages()) {
            for (BehaviouralNode member : pkg.members()) {
                if (member.fqn().equals(fqn)) {
                    return member;
                }
            }
        }
        for (TypeNode type : model.types()) {
            for (BehaviouralNode member : type.members()) {
                if (member.fqn().equals(fqn)) {
                    return member;
                }
            }
        }
        return null;
    }
}
