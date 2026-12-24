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

package io.github.maijunsec.archanalyzer.core.accuracy;

import io.github.maijunsec.archanalyzer.core.analysis.Analyzer;
import io.github.maijunsec.archanalyzer.core.metrics.MetricRegistry;
import io.github.maijunsec.archanalyzer.core.model.BehaviouralNode;
import io.github.maijunsec.archanalyzer.core.model.GapReason;
import io.github.maijunsec.archanalyzer.core.model.PackageNode;
import io.github.maijunsec.archanalyzer.core.model.ReferenceKind;
import io.github.maijunsec.archanalyzer.core.model.StructuralNode;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeKind;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The audit has to say how far the numbers can be trusted.
 *
 * <p>The model below is the one of the metric tests: two types, a member that
 * reads the state of the other one and a member that is called by it. It is
 * small enough for every figure to be checked by hand.
 */
class AccuracyAuditTest {

    private SystemModel model;
    private TypeNode typeA;
    private TypeNode typeB;
    private BehaviouralNode m1;

    private static final MetricRegistry REGISTRY = Analyzer.defaultMetrics();

    @BeforeEach
    void setUp() {
        model = new SystemModel("test");
        PackageNode pkg = new PackageNode("p", "p", PackageNode.Kind.PACKAGE,
                null, null, -1, -1);
        model.addPackage(pkg);

        typeA = new TypeNode("p.A", "A", TypeKind.CLASS, false, pkg, "A.java", 1, 20);
        typeB = new TypeNode("p.B", "B", TypeKind.CLASS, false, pkg, "B.java", 1, 20);
        model.addType(typeA);
        model.addType(typeB);

        field("p.A.f1", "f1", typeA, pkg);
        field("p.B.g1", "g1", typeB, pkg);

        m1 = method("p.A.m1", "m1", typeA, pkg, 2);
        method("p.A.m2", "m2", typeA, pkg, 1);
        method("p.B.n1", "n1", typeB, pkg, 1);

        // m1 reads one attribute of its own type and one of the other one.
        m1.addDataAccess("p.A", "f1", true);
        m1.addDataAccess("p.B", "g1", false);
        m1.addCall("p.B.n1", "p.B");
        m1.addReferencedType("p.B");
    }

    private StructuralNode field(String fqn, String name, TypeNode owner, PackageNode pkg) {
        StructuralNode node = new StructuralNode(fqn, name, owner, pkg, "Test.java", 1, 1, false);
        owner.addField(node);
        return node;
    }

    private BehaviouralNode method(String fqn, String name, TypeNode owner,
                                  PackageNode pkg, int complexity) {
        BehaviouralNode node = new BehaviouralNode(fqn, name, owner, pkg, "Test.java", 1, 5,
                complexity, 5, 3, false, false, true);
        owner.addMember(node);
        return node;
    }

    private AccuracyAudit audit() {
        return AccuracyAudit.of(model, REGISTRY);
    }

    @Test
    @DisplayName("the resolution of every kind of reference is reported")
    void theResolutionIsReportedPerKind() {
        model.countReference(ReferenceKind.FIELD, true);
        model.countReference(ReferenceKind.FIELD, true);
        model.countReference(ReferenceKind.FIELD, false);
        model.countReference(ReferenceKind.CALL, true);

        AccuracyAudit audit = audit();
        AccuracyAudit.ReferenceAccuracy field = accuracy(audit, ReferenceKind.FIELD);
        assertEquals(3, field.total());
        assertEquals(2, field.resolved());
        assertEquals(1, field.unresolved());
        assertEquals(2.0 / 3.0, field.ratio(), 1e-9);

        AccuracyAudit.ReferenceAccuracy call = accuracy(audit, ReferenceKind.CALL);
        assertEquals(1, call.total());
        assertEquals(1.0, call.ratio(), 1e-9);
    }

    @Test
    @DisplayName("the references that were not found are listed with where they stand")
    void theUnresolvedReferencesAreListed() {
        model.countUnresolved(ReferenceKind.TYPE, "A.java", 12, "Missing");

        AccuracyAudit audit = audit();
        assertEquals(1, audit.unresolvedReferences().size());
        var sample = audit.unresolvedReferences().get(0);
        assertEquals(ReferenceKind.TYPE, sample.kind());
        assertEquals("A.java", sample.file());
        assertEquals(12, sample.line());
        assertEquals("Missing", sample.symbol());
        assertEquals("A.java:12", sample.location());
        assertEquals(GapReason.TYPE.text(), sample.reason(),
                "the wording of the gap is not the one of the core");
        assertEquals(1, audit.unresolvedByFile().get("A.java"));
    }

    @Test
    @DisplayName("the verdict says whether the model is complete")
    void theVerdictSaysWhetherTheModelIsComplete() {
        // Every kind a measure rests on has to be counted, and every one of
        // them has to be resolved, before the verdict can be COMPLETE.
        model.countReference(ReferenceKind.FIELD, true);
        model.countReference(ReferenceKind.CALL, true);
        model.countReference(ReferenceKind.TYPE, true);
        assertEquals("COMPLETE", audit().verdict().state());

        model.countUnresolved(ReferenceKind.FIELD, "A.java", 3, "f9");
        AccuracyAudit audit = audit();
        assertEquals("INCOMPLETE", audit.verdict().state());
        assertFalse(audit.verdict().findings().isEmpty());
    }

    @Test
    @DisplayName("a model that looked for nothing says so")
    void aModelThatLookedForNothingSaysSo() {
        AccuracyAudit audit = audit();
        assertEquals("UNMEASURED", audit.verdict().state());
    }

    @Test
    @DisplayName("a measure that cannot be computed is reported as such")
    void aMeasureThatCannotBeComputedIsReported() {
        model.countReference(ReferenceKind.FIELD, true);
        AccuracyAudit audit = audit();

        AccuracyAudit.MetricAccuracy atfd = metric(audit, "ATFD");
        assertEquals("METHOD", atfd.scope());
        assertEquals(3, atfd.entities());
        assertTrue(atfd.computed() > 0, "ATFD could not be computed for any member");

        // The id LOC is used at two scopes: the length of a type and the
        // length of a member. The audit tells them apart by their scope.
        AccuracyAudit.MetricAccuracy loc = metric(audit, "LOC", "METHOD");
        assertEquals(3, loc.entities());
        assertEquals(3, loc.computed());
        assertEquals(0, loc.notApplicable());
        assertEquals(1.0, loc.coverage(), 1e-9);
        assertEquals(2, metric(audit, "LOC", "TYPE").entities());
    }

    @Test
    @DisplayName("the kinds of reference a measure rests on are measured, not declared")
    void theDependenciesAreMeasured() {
        model.countReference(ReferenceKind.FIELD, true);
        AccuracyAudit audit = audit();

        // ATFD counts the attributes of the other types that a member reads,
        // so it reads the attribute accesses and nothing else.
        assertTrue(metric(audit, "ATFD").dependsOn().contains(ReferenceKind.FIELD),
                "ATFD does not depend on the attribute accesses");

        // The length of a member is measured by the frontend and rests on
        // nothing the model resolves.
        assertFalse(metric(audit, "LOC").dependsOn().contains(ReferenceKind.FIELD),
                "LOC depends on the attribute accesses");
    }

    @Test
    @DisplayName("a kind that was looked for and found nothing is measured, not a gap")
    void aKindThatWasLookedForAndFoundNothingIsMeasured() {
        typeA.addSuperType(typeB);
        model.declareAllReferenceKinds();
        model.countReference(ReferenceKind.FIELD, true);

        AccuracyAudit audit = audit();
        AccuracyAudit.MetricAccuracy dit = metric(audit, "DIT");
        assertTrue(dit.dependsOn().contains(ReferenceKind.INHERIT),
                "the depth of the inheritance tree does not depend on the inheritance");
        assertFalse(dit.unmeasuredDependencies().contains(ReferenceKind.INHERIT),
                "the inheritance was looked for, so it is measured");
        assertEquals(1.0, dit.resolution().get(ReferenceKind.INHERIT), 1e-9);
    }

    @Test
    @DisplayName("a measure that rests on a kind the frontend never counted says so")
    void aMeasureThatRestsOnAnUncountedKindSaysSo() {
        model.countReference(ReferenceKind.FIELD, true);
        AccuracyAudit audit = audit();

        List<AccuracyAudit.MetricAccuracy> restingOnCalls = audit.metricAccuracy().stream()
                .filter(m -> m.unmeasuredDependencies().contains(ReferenceKind.CALL))
                .toList();
        assertFalse(restingOnCalls.isEmpty(),
                "no measure rests on the calls, so nothing is tested");
        AccuracyAudit.MetricAccuracy one = restingOnCalls.get(0);
        assertFalse(one.resolution().containsKey(ReferenceKind.CALL),
                "a kind that was never counted must not be given a share");
        assertTrue(one.note().contains("did not count"),
                "the note does not say that the kind was never counted: " + one.note());

        // The numbers of that measure were computed, but nothing says how
        // well the references behind them were resolved.
        assertEquals("INCOMPLETE", audit.verdict().state());
        assertTrue(audit.verdict().findings().stream()
                        .anyMatch(finding -> finding.contains("did not count the method call")),
                "the verdict does not name the kind that was never counted: "
                        + audit.verdict().findings());
    }

    @Test
    @DisplayName("a measure that rests on an unresolved kind says so")
    void aMeasureThatRestsOnAnUnresolvedKindSaysSo() {
        model.countReference(ReferenceKind.FIELD, true);
        model.countUnresolved(ReferenceKind.FIELD, "A.java", 3, "f9");
        AccuracyAudit audit = audit();

        AccuracyAudit.MetricAccuracy atfd = metric(audit, "ATFD");
        assertTrue(atfd.note().contains("attribute access"),
                "the note of ATFD does not name the kind it rests on: " + atfd.note());
        assertEquals(0.5, atfd.resolution().get(ReferenceKind.FIELD), 1e-9);
    }

    private AccuracyAudit.ReferenceAccuracy accuracy(AccuracyAudit audit, ReferenceKind kind) {
        return audit.referenceAccuracy().stream()
                .filter(one -> one.kind() == kind)
                .findFirst()
                .orElseThrow(() -> new AssertionError("the audit does not report " + kind));
    }

    private AccuracyAudit.MetricAccuracy metric(AccuracyAudit audit, String id) {
        return audit.metricAccuracy().stream()
                .filter(one -> one.id().equals(id))
                .findFirst()
                .orElseThrow(() -> new AssertionError("the audit does not report " + id));
    }

    private AccuracyAudit.MetricAccuracy metric(AccuracyAudit audit, String id, String scope) {
        return audit.metricAccuracy().stream()
                .filter(one -> one.id().equals(id) && one.scope().equals(scope))
                .findFirst()
                .orElseThrow(() -> new AssertionError(
                        "the audit does not report " + id + " at the scope " + scope));
    }
}
