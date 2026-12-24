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
import io.github.maijunsec.archanalyzer.core.metrics.MetricScope;
import io.github.maijunsec.archanalyzer.core.model.BehaviouralNode;
import io.github.maijunsec.archanalyzer.core.model.PackageNode;
import io.github.maijunsec.archanalyzer.core.model.Relation;
import io.github.maijunsec.archanalyzer.core.model.RelationKind;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeKind;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests for the three criteria of inFusion that had no rule.
 *
 * <p>The distorted hierarchy of the documentation has two branches: a
 * hierarchy that is too deep and one that is too wide. Only the depth branch
 * was a rule; the width branch reads the number of the direct descendants of
 * a type.
 *
 * <p>The significant internal duplication is the code that is written twice
 * inside one class. The measure of it was there and no rule read it.
 *
 * <p>The blob operation is a method that is long and complicated at the same
 * time; the two single limits of the tool did not have a criterion of their
 * own for the combination.
 *
 * <p>Every case has its other side: a criterion that always fires is as
 * wrong as one that never fires, and only the two together prove it.
 */
class InFusionCriteriaTest {

    private static final double DELTA = 0.001;

    @Test
    @DisplayName("the distorted hierarchy has a width branch")
    void theDistortedHierarchyHasAWidthBranch() throws IOException {
        Rule rule = rule("DISTORTED_HIERARCHY", "/rules/class-flaws.yml");

        assertEquals(MetricScope.TYPE, rule.scope());
        assertTrue(rule.condition().describe().contains("ndd > 10"),
                "the criterion does not read the number of the descendants: "
                        + rule.condition().describe());
    }

    @Test
    @DisplayName("the significant internal duplication is a criterion of its own")
    void theSignificantInternalDuplicationIsACriterionOfItsOwn() throws IOException {
        Rule rule = rule("SIGNIFICANT_INTERNAL_DUPLICATION", "/rules/class-flaws.yml");

        assertEquals(MetricScope.TYPE, rule.scope());
        assertTrue(rule.condition().describe().contains("dup_lines_local"),
                "the criterion does not read the duplication inside the type: "
                        + rule.condition().describe());
    }

    @Test
    @DisplayName("the blob operation needs a long and a complicated method")
    void theBlobOperationNeedsALongAndAComplicatedMethod() throws IOException {
        Rule rule = rule("BLOB_OPERATION", "/rules/method-flaws.yml");

        assertEquals(MetricScope.METHOD, rule.scope());
        String condition = rule.condition().describe();
        assertTrue(condition.contains("cyclo"), "the criterion does not read the complexity: " + condition);
        assertTrue(condition.contains("loc"), "the criterion does not read the length: " + condition);
    }

    @Test
    @DisplayName("a type with many direct descendants is a distorted hierarchy")
    void aTypeWithManyDirectDescendantsIsADistortedHierarchy() throws IOException {
        List<FlawInstance> flaws = detect(model(11, false, false));

        FlawInstance flaw = flaw(flaws, "DISTORTED_HIERARCHY", "com.example.Base");
        assertNotNull(flaw, "the wide inheritance is not reported: " + flaws);
        assertEquals(11.0, evidence(flaw, "ndd"), DELTA);
    }

    @Test
    @DisplayName("a type with few direct descendants is not a distorted hierarchy")
    void aTypeWithFewDirectDescendantsIsNotADistortedHierarchy() throws IOException {
        List<FlawInstance> flaws = detect(model(3, false, false));

        assertNull(flaw(flaws, "DISTORTED_HIERARCHY", "com.example.Base"),
                "the narrow inheritance is reported: " + flaws);
    }

    @Test
    @DisplayName("the code written twice inside a class is an internal duplication")
    void theCodeWrittenTwiceInsideAClassIsAnInternalDuplication() throws IOException {
        List<FlawInstance> flaws = detect(model(0, true, false));

        FlawInstance flaw = flaw(flaws, "SIGNIFICANT_INTERNAL_DUPLICATION", "com.example.Copier");
        assertNotNull(flaw, "the copy inside the class is not reported: " + flaws);
        assertEquals(16.0, evidence(flaw, "dup_lines_local"), DELTA);
    }

    @Test
    @DisplayName("a class without a copy inside it is not an internal duplication")
    void aClassWithoutACopyInsideItIsNotAnInternalDuplication() throws IOException {
        List<FlawInstance> flaws = detect(model(0, false, false));

        assertNull(flaw(flaws, "SIGNIFICANT_INTERNAL_DUPLICATION", "com.example.Copier"),
                "the class without a copy is reported: " + flaws);
    }

    @Test
    @DisplayName("a long and a complicated method is a blob operation")
    void aLongAndAComplicatedMethodIsABlobOperation() throws IOException {
        List<FlawInstance> flaws = detect(model(0, false, true));

        FlawInstance flaw = flaw(flaws, "BLOB_OPERATION", "com.example.Worker.blob");
        assertNotNull(flaw, "the blob operation is not reported: " + flaws);
        assertEquals(12.0, evidence(flaw, "cyclo"), DELTA);
        assertEquals(50.0, evidence(flaw, "loc"), DELTA);
    }

    @Test
    @DisplayName("a long method that is not complicated is not a blob operation")
    void aLongMethodThatIsNotComplicatedIsNotABlobOperation() throws IOException {
        List<FlawInstance> flaws = detect(model(0, false, true));

        assertNull(flaw(flaws, "BLOB_OPERATION", "com.example.Worker.longButSimple"),
                "the long but simple method is reported: " + flaws);
        assertNull(flaw(flaws, "BLOB_OPERATION", "com.example.Worker.complexButShort"),
                "the complicated but short method is reported: " + flaws);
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

    /**
     * The fixture.
     *
     * @param children the number of the direct descendants of the base type
     * @param copy     whether the two members of the copier hold the same lines
     * @param blob     whether the worker holds a blob operation
     */
    private static SystemModel model(int children, boolean copy, boolean blob) {
        SystemModel model = new SystemModel("criteria-fixture", "java",
                io.github.maijunsec.archanalyzer.core.frontend.CommentStyle.C_LIKE);
        PackageNode pkg = new PackageNode("com.example", "example",
                PackageNode.Kind.PACKAGE, null, "Sample.java", 1, 200);
        model.addPackage(pkg);

        TypeNode base = new TypeNode("com.example.Base", "Base",
                TypeKind.CLASS, false, pkg, "Base.java", 1, 10);
        model.addType(base);
        pkg.addType(base);
        for (int i = 0; i < children; i++) {
            TypeNode child = new TypeNode("com.example.Child" + i, "Child" + i,
                    TypeKind.CLASS, false, pkg, "Child" + i + ".java", 1, 10);
            model.addType(child);
            pkg.addType(child);
            child.addSuperType(base);
            base.addSubType(child);
            model.addRelation(new Relation(RelationKind.INHERIT, child, base));
        }

        TypeNode copier = new TypeNode("com.example.Copier", "Copier",
                TypeKind.CLASS, false, pkg, "Copier.java", 1, 40);
        model.addType(copier);
        pkg.addType(copier);
        copier.addMember(member("com.example.Copier.first", "first", copier, pkg,
                1, 8, 8, copy ? 8 : 0));
        copier.addMember(member("com.example.Copier.second", "second", copier, pkg,
                1, 8, 8, copy ? 8 : 0));

        TypeNode worker = new TypeNode("com.example.Worker", "Worker",
                TypeKind.CLASS, false, pkg, "Worker.java", 1, 200);
        model.addType(worker);
        pkg.addType(worker);
        if (blob) {
            worker.addMember(member("com.example.Worker.blob", "blob", worker, pkg,
                    12, 50, 40, 1));
            worker.addMember(member("com.example.Worker.longButSimple", "longButSimple",
                    worker, pkg, 3, 100, 80, 1));
            worker.addMember(member("com.example.Worker.complexButShort", "complexButShort",
                    worker, pkg, 30, 10, 8, 1));
        }
        return model;
    }

    /**
     * A member of the fixture.
     *
     * @param lines the number of the lines of the body, and the number of
     *              the identical lines when the member holds a copy
     */
    private static BehaviouralNode member(String fqn, String name, TypeNode owner,
                                          PackageNode pkg, int complexity, int loc,
                                          int nloc, int lines) {
        BehaviouralNode member = new BehaviouralNode(fqn, name, owner, pkg,
                name + ".java", 1, loc, complexity, loc, nloc, false, false, true);
        for (int i = 0; i < lines; i++) {
            member.addSourceLineHash("line-" + i);
        }
        return member;
    }
}
