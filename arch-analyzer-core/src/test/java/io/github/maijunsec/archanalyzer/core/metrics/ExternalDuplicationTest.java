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
import io.github.maijunsec.archanalyzer.core.metrics.impl.PackageShapeMetrics;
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
 * The external duplication: the code that two packages write twice.
 *
 * <p>The inFusion help documentation names the significant external
 * duplication as the code that two packages write twice, and gives it the
 * scope of the package. The measures of the package had no duplication of
 * their own, so a block that two packages write could not be found: the
 * duplication was only read at the level of the type.
 *
 * <p>The model below holds four packages at once:
 *
 * <pre>
 *   package p1   Left.m, Right.m write the block d; Loner.m writes the block f
 *   package p2   Other.m, OtherTwo.m write the block d; Solo.m writes the block g
 *   package p3   Third.m writes the block f
 *   package p4   InnerOne.m, InnerTwo.m write the block h
 * </pre>
 *
 * <p>The block d is written in two packages, so the ten lines of it that p1
 * holds and the ten lines of it that p2 holds are the external duplication of
 * the two packages. The block f is written in p1 and in p3, so the five lines
 * of it in p1 and the five lines of it in p3 are external as well. The block h
 * is written twice inside p4 and nowhere else: that copy is inside the
 * package and is not an external one, although it is a duplication of the
 * types.
 */
class ExternalDuplicationTest {

    private SystemModel model;
    private MetricContext context;

    private PackageNode p1;
    private PackageNode p2;
    private PackageNode p3;
    private PackageNode p4;

    private TypeNode left;
    private TypeNode loner;
    private TypeNode innerOne;

    @BeforeEach
    void setUp() {
        model = new SystemModel("test");
        p1 = pkg("p1");
        p2 = pkg("p2");
        p3 = pkg("p3");
        p4 = pkg("p4");

        // The block that two packages write.
        left = type("p1.Left", "Left", p1);
        TypeNode right = type("p1.Right", "Right", p1);
        TypeNode other = type("p2.Other", "Other", p2);
        TypeNode otherTwo = type("p2.OtherTwo", "OtherTwo", p2);
        member("p1.Left.m", "m", left, p1, "d1", "d2", "d3", "d4", "d5");
        member("p1.Right.m", "m", right, p1, "d1", "d2", "d3", "d4", "d5");
        member("p2.Other.m", "m", other, p2, "d1", "d2", "d3", "d4", "d5");
        member("p2.OtherTwo.m", "m", otherTwo, p2, "d1", "d2", "d3", "d4", "d5");

        // The block that the first and the third package write.
        loner = type("p1.Loner", "Loner", p1);
        TypeNode third = type("p3.Third", "Third", p3);
        member("p1.Loner.m", "m", loner, p1, "f1", "f2", "f3", "f4", "f5");
        member("p3.Third.m", "m", third, p3, "f1", "f2", "f3", "f4", "f5");

        // The block that one package writes twice inside itself.
        innerOne = type("p4.InnerOne", "InnerOne", p4);
        TypeNode innerTwo = type("p4.InnerTwo", "InnerTwo", p4);
        member("p4.InnerOne.m", "m", innerOne, p4, "h1", "h2", "h3", "h4", "h5");
        member("p4.InnerTwo.m", "m", innerTwo, p4, "h1", "h2", "h3", "h4", "h5");

        // The block that nobody writes twice.
        TypeNode solo = type("p2.Solo", "Solo", p2);
        member("p2.Solo.m", "m", solo, p2, "g1", "g2", "g3", "g4", "g5");

        context = new MetricContext(model);
    }

    private PackageNode pkg(String fqn) {
        PackageNode node = new PackageNode(fqn, fqn, PackageNode.Kind.PACKAGE,
                null, null, -1, -1);
        model.addPackage(node);
        return node;
    }

    private TypeNode type(String fqn, String simpleName, PackageNode pkg) {
        TypeNode node = new TypeNode(fqn, simpleName, TypeKind.CLASS, false, pkg,
                fqn + ".java", 1, 10);
        model.addType(node);
        pkg.addType(node);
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
    @DisplayName("the lines that two packages write twice are the external duplication")
    void theLinesThatTwoPackagesWriteTwiceAreTheExternalDuplication() {
        // The first package writes the block d twice (ten lines) and the block
        // f once (five lines); both blocks are written in another package.
        assertEquals(15, context.value(new PackageShapeMetrics.DuplicatedLinesPackage(), p1));
        // The second package writes the block d twice (ten lines) and a block
        // that nobody else writes.
        assertEquals(10, context.value(new PackageShapeMetrics.DuplicatedLinesPackage(), p2));
        // The third package writes the block f, which the first one writes as
        // well.
        assertEquals(5, context.value(new PackageShapeMetrics.DuplicatedLinesPackage(), p3));
    }

    @Test
    @DisplayName("a copy that stays inside one package is not an external duplication")
    void aCopyInsideOnePackageIsNotAnExternalDuplication() {
        assertEquals(0, context.value(new PackageShapeMetrics.DuplicatedLinesPackage(), p4));
        // The copy is a duplication of the types all the same.
        assertEquals(5, context.value(new RelationShapeMetrics.DuplicatedLines(), innerOne));
        assertEquals(0, context.value(new RelationShapeMetrics.DuplicatedLinesLocal(), innerOne));
    }

    @Test
    @DisplayName("the external duplication is a part of the duplication of the types")
    void theExternalDuplicationIsAPartOfTheDuplicationOfTheTypes() {
        assertEquals(5, context.value(new RelationShapeMetrics.DuplicatedLines(), left));
        assertEquals(5, context.value(new RelationShapeMetrics.DuplicatedLines(), loner));
    }

    @Test
    @DisplayName("the rule of the external duplication fires on the packages that copy each other")
    void theRuleFiresOnThePackagesThatCopyEachOther() throws IOException {
        Rule rule = externalRule();
        assertTrue(fires(rule, p1), "the first package writes the same code as the second one");
        assertTrue(fires(rule, p2), "the second package writes the same code as the first one");
        assertFalse(fires(rule, p3), "the third package writes five lines only");
        assertFalse(fires(rule, p4), "the fourth package copies nothing outside of itself");
    }

    @Test
    @DisplayName("the criterion of the rule reads the duplication of the package")
    void theCriterionReadsTheDuplicationOfThePackage() throws IOException {
        Rule rule = externalRule();
        assertEquals(MetricScope.PACKAGE, rule.scope());
        assertTrue(rule.condition().describe().contains("dup_lines_package"),
                "the criterion does not read the duplication of the package: "
                        + rule.condition().describe());
    }

    @Test
    @DisplayName("the measure is registered under its own id")
    void theMeasureIsRegistered() {
        List<String> ids = new ArrayList<>();
        Analyzer.defaultMetrics().calculators().forEach(c -> ids.add(c.id()));
        assertTrue(ids.contains("DUP_LINES_PACKAGE"), "the measure is missing from the registry");
    }

    private Rule externalRule() throws IOException {
        for (Rule rule : RuleLoader.loadResource("/rules/package-flaws.yml")) {
            if ("SIGNIFICANT_EXTERNAL_DUPLICATION".equals(rule.id())) {
                return rule;
            }
        }
        throw new AssertionError("the rule of the external duplication is not in the rule set");
    }

    private boolean fires(Rule rule, PackageNode pkg) {
        EvaluationContext evaluation = new EvaluationContext(pkg, context, Analyzer.defaultMetrics());
        rule.variables().forEach(evaluation::with);
        Object outcome = ExpressionEvaluator.evaluate(rule.condition(), evaluation, new ArrayList<>());
        return Boolean.TRUE.equals(outcome);
    }
}
