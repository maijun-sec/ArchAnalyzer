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

package io.github.maijunsec.archanalyzer.core.detection;

import io.github.maijunsec.archanalyzer.core.analysis.Analyzer;
import io.github.maijunsec.archanalyzer.core.model.BehaviouralNode;
import io.github.maijunsec.archanalyzer.core.model.PackageNode;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeKind;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The intensive coupling counts the calls that a method makes to the operations
 * of the other types.
 *
 * <p>inFusion describes the flaw as a method that calls a large number of the
 * external methods, and as those external methods concentrating in a few
 * classes. The criterion of this tool read the foreign data of the method
 * instead: the number of the foreign attributes it reads and the number of the
 * types they come from. A method that reads a lot of state was reported as
 * an intensive coupling, and a method that calls the operations of a few types
 * many times was not.
 *
 * <p>Two measures carry the reading now:
 *
 * <ul>
 *   <li>{@code EXTERNAL_CALLS} the operations of the other types that the
 *       method calls,</li>
 *   <li>{@code EXTERNAL_TYPES} the types that declare them.</li>
 * </ul>
 *
 * <p>Every case has its other side: a criterion that always fires is as wrong
 * as one that never fires.
 */
class IntensiveCouplingCallsTest {

    private static final double DELTA = 0.001;

    @Test
    @DisplayName("the criterion of the intensive coupling reads the calls that the method makes")
    void theCriterionReadsTheCalls() throws IOException {
        Rule rule = rule("INTENSIVE_COUPLING", "/rules/method-flaws.yml");

        String condition = rule.condition().describe();
        assertTrue(condition.contains("external_calls"),
                "the criterion does not read the number of the external calls: " + condition);
        assertTrue(condition.contains("external_types"),
                "the criterion does not read the types the calls concentrate in: " + condition);
        assertFalse(condition.contains("atfd"),
                "the criterion still reads the foreign data: " + condition);
        assertFalse(condition.contains("fdp"),
                "the criterion still reads the foreign types: " + condition);
    }

    @Test
    @DisplayName("a method that calls many operations of a few types is reported")
    void aMethodThatCallsManyOperationsOfAFewTypesIsReported() throws IOException {
        List<FlawInstance> flaws = detect(model());

        FlawInstance flaw = flaw(flaws, "INTENSIVE_COUPLING", "com.example.Caller.many(0)");
        assertNotNull(flaw, "the method that calls the twelve operations of three types is not reported: " + flaws);
        assertEquals(12.0, evidence(flaw, "external_calls"), DELTA);
        assertEquals(3.0, evidence(flaw, "external_types"), DELTA);
    }

    @Test
    @DisplayName("a method that calls the same number of operations of many types is not reported")
    void aMethodThatCallsManyOperationsOfManyTypesIsNotReported() throws IOException {
        List<FlawInstance> flaws = detect(model());

        assertNull(flaw(flaws, "INTENSIVE_COUPLING", "com.example.Caller.spread(0)"),
                "the method whose twelve calls spread over four types is reported: " + flaws);
    }

    @Test
    @DisplayName("a method that calls few operations is not reported")
    void aMethodThatCallsFewOperationsIsNotReported() throws IOException {
        List<FlawInstance> flaws = detect(model());

        assertNull(flaw(flaws, "INTENSIVE_COUPLING", "com.example.Caller.few(0)"),
                "the method that calls three operations of one type is reported: " + flaws);
    }

    @Test
    @DisplayName("a method that calls the operations of its own type is not reported")
    void aMethodThatCallsItsOwnTypeIsNotReported() throws IOException {
        List<FlawInstance> flaws = detect(model());

        assertNull(flaw(flaws, "INTENSIVE_COUPLING", "com.example.Caller.own(0)"),
                "the method that calls twelve operations of its own type is reported: " + flaws);
    }

    // ---- the fixtures -------------------------------------------------------

    /** The rule of the given id, out of the rule file of the core. */
    private static Rule rule(String id, String resource) throws IOException {
        for (Rule rule : RuleLoader.loadResource(resource)) {
            if (rule.id().equals(id)) {
                return rule;
            }
        }
        throw new AssertionError("the rule " + id + " is not in " + resource);
    }

    /** The findings of the rules of the core over the given model. */
    private static List<FlawInstance> detect(SystemModel model) throws IOException {
        List<Rule> rules = new ArrayList<>();
        rules.addAll(RuleLoader.loadResource("/rules/class-flaws.yml"));
        rules.addAll(RuleLoader.loadResource("/rules/method-flaws.yml"));
        return new DetectionEngine(model, Analyzer.defaultMetrics(), rules).detect();
    }

    /** The value of a measure in the evidence of a finding. */
    private static double evidence(FlawInstance flaw, String name) {
        Object value = flaw.evidence().get(name);
        return value instanceof Number number ? number.doubleValue() : Double.NaN;
    }

    /** The finding of the given kind on the given entity, if there is one. */
    private static FlawInstance flaw(List<FlawInstance> flaws, String id, String entity) {
        for (FlawInstance flaw : flaws) {
            if (flaw.flawId().equals(id) && flaw.entityFqn().equals(entity)) {
                return flaw;
            }
        }
        return null;
    }

    /** The fixture: a caller and the types whose operations it calls. */
    private static SystemModel model() {
        SystemModel model = new SystemModel("intensive-fixture", "java",
                io.github.maijunsec.archanalyzer.core.frontend.CommentStyle.C_LIKE);
        PackageNode pkg = new PackageNode("com.example", "example",
                PackageNode.Kind.PACKAGE, null, "Sample.java", 1, 200);
        model.addPackage(pkg);

        // The three types whose operations the caller reaches.
        for (String name : List.of("First", "Second", "Third", "Fourth")) {
            TypeNode provider = type(model, pkg, "com.example." + name, name);
            for (int index = 1; index <= 4; index++) {
                operation(model, pkg, provider, "com.example." + name + ".op" + index + "(0)", "op" + index);
            }
        }

        TypeNode caller = type(model, pkg, "com.example.Caller", "Caller");

        // The method that calls the twelve operations of three types.
        BehaviouralNode many = operation(model, pkg, caller, "com.example.Caller.many(0)", "many");
        for (String name : List.of("First", "Second", "Third")) {
            for (int index = 1; index <= 4; index++) {
                many.addCall("com.example." + name + ".op" + index + "(0)", "com.example." + name);
            }
        }

        // The method that calls as many operations, but of four types: the
        // calls are many and they do not concentrate.
        BehaviouralNode spread = operation(model, pkg, caller, "com.example.Caller.spread(0)", "spread");
        for (String name : List.of("First", "Second", "Third", "Fourth")) {
            for (int index = 1; index <= 3; index++) {
                spread.addCall("com.example." + name + ".op" + index + "(0)", "com.example." + name);
            }
        }

        // The method that calls three operations of one type: too few calls.
        BehaviouralNode few = operation(model, pkg, caller, "com.example.Caller.few(0)", "few");
        for (int index = 1; index <= 3; index++) {
            few.addCall("com.example.First.op" + index + "(0)", "com.example.First");
        }

        // The method that calls the operations of its own type: they are not
        // external ones.
        BehaviouralNode own = operation(model, pkg, caller, "com.example.Caller.own(0)", "own");
        for (int index = 1; index <= 12; index++) {
            own.addCall("com.example.Caller.op" + index + "(0)", "com.example.Caller");
        }
        for (int index = 1; index <= 12; index++) {
            operation(model, pkg, caller, "com.example.Caller.op" + index + "(0)", "op" + index);
        }

        return model;
    }

    private static TypeNode type(SystemModel model, PackageNode pkg, String fqn, String name) {
        TypeNode node = new TypeNode(fqn, name, TypeKind.CLASS, false, pkg,
                name + ".java", 1, 20);
        model.addType(node);
        pkg.addType(node);
        return node;
    }

    private static BehaviouralNode operation(SystemModel model, PackageNode pkg, TypeNode owner,
                                             String fqn, String name) {
        BehaviouralNode node = new BehaviouralNode(fqn, name, owner, pkg, "Sample.java", 1, 5,
                1, 5, 3, false, false, false);
        owner.addMember(node);
        return node;
    }
}
