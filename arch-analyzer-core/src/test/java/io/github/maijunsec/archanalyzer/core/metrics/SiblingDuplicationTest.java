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

package io.github.maijunsec.archanalyzer.core.metrics;

import io.github.maijunsec.archanalyzer.core.analysis.Analyzer;
import io.github.maijunsec.archanalyzer.core.detection.EvaluationContext;
import io.github.maijunsec.archanalyzer.core.detection.ExpressionEvaluator;
import io.github.maijunsec.archanalyzer.core.detection.Rule;
import io.github.maijunsec.archanalyzer.core.detection.RuleLoader;
import io.github.maijunsec.archanalyzer.core.metrics.impl.RelationShapeMetrics;
import io.github.maijunsec.archanalyzer.core.model.BehaviouralNode;
import io.github.maijunsec.archanalyzer.core.model.PackageNode;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeKind;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The third kind of duplication: the code that two siblings write twice.
 *
 * <p>The inFusion help documentation names three kinds of duplication - inside
 * one type, across types and between siblings. The third one is the code that
 * belongs in a common parent and is written below it twice. The model below
 * holds all three cases at once:
 *
 * <pre>
 *   package p
 *     interface Shape { }
 *     class Base { }
 *     class Left  extends Base implements Shape { void m() {} void m2() {} }
 *     class Right extends Base implements Shape { void m() {} void m2() {} }
 *     class Loner extends Base                  { void m() {} }
 *     class Other                                { void m() {} }
 * </pre>
 *
 * <p>Left and Right are siblings: they share the parent Base and the
 * interface Shape. They write two blocks of five lines twice, so ten lines
 * of each of them are the sibling duplication. Other writes one of those
 * blocks as well, but it is not a sibling of anybody: the duplication with
 * it is the cross-type one. Loner shares a block with Other and with nobody
 * else, so its duplication is not the sibling kind either.
 */
class SiblingDuplicationTest {

    private SystemModel model;
    private MetricContext context;

    private TypeNode base;
    private TypeNode shape;
    private TypeNode left;
    private TypeNode right;
    private TypeNode loner;
    private TypeNode other;

    @BeforeEach
    void setUp() {
        model = new SystemModel("test");
        PackageNode pkg = new PackageNode("p", "p", PackageNode.Kind.PACKAGE,
                null, null, -1, -1);
        model.addPackage(pkg);

        base = type("p.Base", "Base", TypeKind.CLASS, pkg);
        shape = type("p.Shape", "Shape", TypeKind.INTERFACE, pkg);
        left = type("p.Left", "Left", TypeKind.CLASS, pkg);
        right = type("p.Right", "Right", TypeKind.CLASS, pkg);
        loner = type("p.Loner", "Loner", TypeKind.CLASS, pkg);
        other = type("p.Other", "Other", TypeKind.CLASS, pkg);

        left.addSuperType(base);
        left.addSuperType(shape);
        right.addSuperType(base);
        right.addSuperType(shape);
        loner.addSuperType(base);

        // The block that Left, Right and Other write: five lines each.
        member("p.Left.m", "m", left, pkg, "d1", "d2", "d3", "d4", "d5");
        member("p.Right.m", "m", right, pkg, "d1", "d2", "d3", "d4", "d5");
        member("p.Other.m", "m", other, pkg, "d1", "d2", "d3", "d4", "d5");

        // The second block that only the two siblings write.
        member("p.Left.m2", "m2", left, pkg, "e1", "e2", "e3", "e4", "e5");
        member("p.Right.m2", "m2", right, pkg, "e1", "e2", "e3", "e4", "e5");

        // The block that Loner and Other write, and nobody else.
        member("p.Loner.m", "m", loner, pkg, "f1", "f2", "f3", "f4", "f5");
        member("p.Other.m2", "m2", other, pkg, "f1", "f2", "f3", "f4", "f5");

        context = new MetricContext(model);
    }

    private TypeNode type(String fqn, String simpleName, TypeKind kind, PackageNode pkg) {
        TypeNode node = new TypeNode(fqn, simpleName, kind, false, pkg, fqn + ".java", 1, 10);
        model.addType(node);
        return node;
    }

    private BehaviouralNode member(String fqn, String simpleName, TypeNode owner,
                                  PackageNode pkg, String... hashes) {
        BehaviouralNode node = new BehaviouralNode(fqn, simpleName, owner, pkg,
                fqn + ".java", 1, 10, 1, 10, 5, false, false, true);
        owner.addMember(node);
        for (String hash : hashes) {
            node.addSourceLineHash(hash);
        }
        return node;
    }

    @Test
    @DisplayName("the lines that two siblings write twice are the sibling duplication")
    void siblingsShareTheirDuplication() {
        // Left and Right write two blocks of five lines twice.
        assertEquals(10, context.value(new RelationShapeMetrics.DuplicatedLinesSibling(), left));
        assertEquals(10, context.value(new RelationShapeMetrics.DuplicatedLinesSibling(), right));
        // Other writes one of the blocks as well, but it is no sibling of
        // anybody, so the duplication with it is the cross-type one.
        assertEquals(0, context.value(new RelationShapeMetrics.DuplicatedLinesSibling(), other));
        // Loner shares its block with Other, which is not one of its siblings.
        assertEquals(0, context.value(new RelationShapeMetrics.DuplicatedLinesSibling(), loner));
    }

    @Test
    @DisplayName("the sibling duplication is a part of the cross-type duplication")
    void theSiblingDuplicationIsAlsoCrossType() {
        assertEquals(10, context.value(new RelationShapeMetrics.DuplicatedLines(), left));
        assertEquals(10, context.value(new RelationShapeMetrics.DuplicatedLines(), right));
        // Other writes both of its blocks twice, but neither of them with a sibling.
        assertEquals(10, context.value(new RelationShapeMetrics.DuplicatedLines(), other));
        // Loner writes its block once, together with a type that is no sibling.
        assertEquals(5, context.value(new RelationShapeMetrics.DuplicatedLines(), loner));
        // Nothing is copied inside a single type here.
        assertEquals(0, context.value(new RelationShapeMetrics.DuplicatedLinesLocal(), left));
    }

    @Test
    @DisplayName("the rule of the sibling duplication fires on the siblings only")
    void theRuleFiresOnTheSiblings() throws IOException {
        Rule rule = siblingRule();
        assertTrue(fires(rule, left), "Left and Right write the same code twice");
        assertTrue(fires(rule, right), "Right and Left write the same code twice");
        assertFalse(fires(rule, other), "Other has no sibling");
        assertFalse(fires(rule, loner), "Loner shares its code with a type that is no sibling");
    }

    private Rule siblingRule() throws IOException {
        for (Rule rule : RuleLoader.loadResource("/rules/class-flaws.yml")) {
            if ("SIGNIFICANT_SIBLING_DUPLICATION".equals(rule.id())) {
                return rule;
            }
        }
        throw new AssertionError("the rule of the sibling duplication is not in the rule set");
    }

    private boolean fires(Rule rule, TypeNode type) {
        EvaluationContext evaluation = new EvaluationContext(type, context, Analyzer.defaultMetrics());
        rule.variables().forEach(evaluation::with);
        Object outcome = ExpressionEvaluator.evaluate(rule.condition(), evaluation, new ArrayList<>());
        return Boolean.TRUE.equals(outcome);
    }

    @Test
    @DisplayName("the measure is registered under its own id")
    void theMeasureIsRegistered() {
        List<String> ids = new ArrayList<>();
        Analyzer.defaultMetrics().calculators().forEach(c -> ids.add(c.id()));
        assertTrue(ids.contains("DUP_LINES_SIBLING"), "the measure is missing from the registry");
    }
}
