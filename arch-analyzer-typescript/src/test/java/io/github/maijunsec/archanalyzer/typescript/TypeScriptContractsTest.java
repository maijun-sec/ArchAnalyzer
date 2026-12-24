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
import io.github.maijunsec.archanalyzer.core.model.ModelEntity;
import io.github.maijunsec.archanalyzer.core.model.Relation;
import io.github.maijunsec.archanalyzer.core.model.RelationKind;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * An implemented interface is a contract and not a base class.
 *
 * <p>The class has to provide the operations of the interface, but it
 * inherits nothing from it: the state of the interface is not its state and
 * the interface is not one of its ancestors. The tree of the classes and the
 * tree of the contracts are therefore two trees, and the measures of the
 * inheritance family count the one the type belongs to.
 *
 * <p>The model still holds the promise - the interface is a parent type of
 * the class - because that is what the source says. It is the measure that
 * decides that the promise is not an inheritance.
 */
class TypeScriptContractsTest {

    private static final Path CONTRACTS = Path.of("src", "test", "resources", "contracts");

    /** The measures of the model. */
    private static final MetricRegistry REGISTRY = Analyzer.defaultMetrics();

    private SystemModel model() {
        return new TypeScriptFrontend().parse(ParseRequest.ofSources(List.of(CONTRACTS)));
    }

    @Test
    @DisplayName("the interface a type implements is not one of its ancestors")
    void theInterfaceIsNotAnAncestor() {
        SystemModel model = model();
        MetricContext context = new MetricContext(model);

        // The class inherits from the base class and from nothing else: the
        // interface is a promise and not an ancestor.
        assertEquals(2, count(context, "DIT", type(model, "sample.Service")),
                "the depth of the tree of the class");
        assertEquals(1, count(context, "ANCESTORS", type(model, "sample.Service")),
                "the number of ancestors of the class");
    }

    @Test
    @DisplayName("the class that keeps to a promise is not a subclass of it")
    void theImplementerIsNotASubclass() {
        SystemModel model = model();
        MetricContext context = new MetricContext(model);

        // The interface has no subclass: the class that implements it does
        // not inherit from it.
        assertEquals(0, count(context, "NDD", type(model, "sample.Controller")),
                "the number of subclasses of the interface");
        // The tree of the contracts is a tree of its own.
        assertEquals(1, count(context, "NDD", type(model, "sample.Handler")),
                "the number of subclasses of the contract");
        // The tree of the classes is a tree of its own.
        assertEquals(1, count(context, "NDD", type(model, "sample.Base")),
                "the number of subclasses of the base class");
    }

    @Test
    @DisplayName("the tree of the contracts is a tree of its own")
    void theContractTreeIsItsOwn() {
        SystemModel model = model();
        MetricContext context = new MetricContext(model);

        assertEquals(2, count(context, "DIT", type(model, "sample.Controller")),
                "the depth of the tree of the contracts");
        assertEquals(1, count(context, "ANCESTORS", type(model, "sample.Controller")),
                "the number of ancestors of the contract");
        assertEquals(1, count(context, "HIT", type(model, "sample.Handler")),
                "the height of the tree of the contracts");
    }

    @Test
    @DisplayName("the model keeps the promise that the class makes")
    void theModelKeepsThePromise() {
        SystemModel model = model();

        // The model says what the source says: the interface is a parent type
        // of the class, next to the base class.
        Set<String> parents = type(model, "sample.Service").superTypes().stream()
                .map(TypeNode::fqn).collect(Collectors.toSet());
        assertEquals(Set.of("sample.Base", "sample.Controller"), parents);
        assertTrue(hasRelation(model, RelationKind.INHERIT, "sample.Service", "sample.Controller"),
                "the promise is not in the model: " + model.relations());
    }

    @Test
    @DisplayName("the coupling is not lost: the interface is used by the class that implements it")
    void theCouplingIsNotLost() {
        SystemModel model = model();
        MetricContext context = new MetricContext(model);

        // The class depends on the interface it keeps to, so the interface
        // has a user.
        assertEquals(1, count(context, "FANIN", type(model, "sample.Controller")),
                "the interface has no user");
    }

    // ---- helpers -------------------------------------------------------------

    /** The type of the model, which has to be there. */
    private static TypeNode type(SystemModel model, String fqn) {
        return model.typeByFqn(fqn).orElseThrow(() -> new AssertionError("no type " + fqn));
    }

    /** The value of a measure of the model that is a whole number. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static int count(MetricContext context, String id, ModelEntity entity) {
        MetricCalculator calculator = REGISTRY.find(id, entity);
        assertNotNull(calculator, "the measure " + id + " is not registered for this entity");
        Object value = context.value(calculator, entity);
        return value instanceof Number number ? number.intValue() : -1;
    }

    private static boolean hasRelation(SystemModel model, RelationKind kind,
                                       String source, String target) {
        for (Relation relation : model.relations()) {
            if (relation.kind() == kind
                    && relation.source().fqn().equals(source)
                    && relation.target().fqn().equals(target)) {
                return true;
            }
        }
        return false;
    }
}
