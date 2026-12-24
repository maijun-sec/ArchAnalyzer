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

package io.github.maijunsec.archanalyzer.core;

import io.github.maijunsec.archanalyzer.core.analysis.Analyzer;
import io.github.maijunsec.archanalyzer.core.detection.Rule;
import io.github.maijunsec.archanalyzer.core.detection.RuleLoader;
import io.github.maijunsec.archanalyzer.core.metrics.MetricContext;
import io.github.maijunsec.archanalyzer.core.metrics.MetricRegistry;
import io.github.maijunsec.archanalyzer.core.metrics.impl.RelationShapeMetrics;
import io.github.maijunsec.archanalyzer.core.model.BehaviouralNode;
import io.github.maijunsec.archanalyzer.core.model.PackageNode;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeKind;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The measure of the inFusion form of the god class criterion.
 *
 * <p>The help documentation of inFusion gives the God Class as "CPFD many
 * and WOC &gt; 65 and TCC &lt; 1/3". CPFD are the "Capsules Providing Foreign
 * Data": the unrelated classes a class takes its data from. The measure
 * counts them, and the rule set uses it next to the thresholds of the
 * baseline file.
 */
class CpfdMetricTest {

    private final MetricRegistry registry = Analyzer.defaultMetrics();

    @Test
    @DisplayName("the capsules of a type are the unrelated types it takes data from")
    void theCapsulesAreTheUnrelatedTypesItTakesDataFrom() {
        SystemModel model = model();
        TypeNode service = model.typeByFqn("a.Service").orElseThrow();

        // The service reads the data of "b.Other" (another package) and of
        // "a.Helper" (its own package). Only the first one is a capsule.
        assertEquals(1, cpfd(model, service));
    }

    @Test
    @DisplayName("a type of the own package is not a capsule")
    void aTypeOfTheOwnPackageIsNotACapsule() {
        SystemModel model = model();
        TypeNode helper = model.typeByFqn("a.Helper").orElseThrow();

        // The helper reads only the data of its own package.
        assertEquals(0, cpfd(model, helper));
    }

    @Test
    @DisplayName("an ancestor is not a capsule")
    void anAncestorIsNotACapsule() {
        SystemModel model = model();
        TypeNode child = model.typeByFqn("c.Child").orElseThrow();

        // The child reads the data of its base, which is not an unrelated
        // class.
        assertEquals(0, cpfd(model, child));
    }

    @Test
    @DisplayName("the measure is part of the metric set every frontend gets")
    void theMeasureIsPartOfTheDefaultMetricSet() {
        assertTrue(registry.find("cpfd").isPresent(),
                "the default metric set holds the measure");
    }

    @Test
    @DisplayName("the rule set holds the inFusion form of the god class")
    void theRuleSetHoldsTheInFusionForm() throws IOException {
        List<Rule> rules = RuleLoader.loadResource("/rules/class-flaws.yml");
        Rule rule = rules.stream()
                .filter(candidate -> candidate.id().equals("GOD_CLASS_INFUSION"))
                .findFirst()
                .orElseThrow(() -> new AssertionError("the rule is missing"));

        String condition = rule.condition().describe();
        assertTrue(condition.contains("cpfd"),
                "the criterion uses the measure: " + condition);
        assertTrue(condition.contains("woc"),
                "the criterion uses the weight of the methods: " + condition);
    }

    /** The value of the measure for a type. */
    private int cpfd(SystemModel model, TypeNode type) {
        MetricContext context = new MetricContext(model);
        return context.value(new RelationShapeMetrics.CapsulesProvidingForeignData(), type);
    }

    /**
     * A model of three packages.
     *
     * <p>"a" holds the service and a helper of its own, "b" holds the type
     * the service takes its data from, and "c" holds a class that reads the
     * data of its own base.
     */
    private SystemModel model() {
        SystemModel model = new SystemModel("cpfd");

        PackageNode a = new PackageNode("a", "a", PackageNode.Kind.PACKAGE, null, "a/A.java", 1, 50);
        PackageNode b = new PackageNode("b", "b", PackageNode.Kind.PACKAGE, null, "b/B.java", 1, 50);
        PackageNode c = new PackageNode("c", "c", PackageNode.Kind.PACKAGE, null, "c/C.java", 1, 50);
        model.addPackage(a);
        model.addPackage(b);
        model.addPackage(c);

        TypeNode service = type(model, a, "a.Service", "A.java");
        TypeNode helper = type(model, a, "a.Helper", "A.java");
        TypeNode other = type(model, b, "b.Other", "B.java");
        TypeNode base = type(model, b, "b.Base", "B.java");
        TypeNode child = type(model, c, "c.Child", "C.java");
        child.addSuperType(base);

        member(service, a, "a.Service.read", "A.java")
                .addDataAccess("b.Other", "value", false, false);
        member(service, a, "a.Service.write", "A.java")
                .addDataAccess("a.Helper", "value", false, false);
        member(helper, a, "a.Helper.read", "A.java")
                .addDataAccess("a.Service", "value", false, false);
        member(other, b, "b.Other.read", "B.java")
                .addDataAccess("a.Service", "value", false, false);
        member(child, c, "c.Child.read", "C.java")
                .addDataAccess("b.Base", "value", false, false);
        return model;
    }

    /** A type of the model. */
    private TypeNode type(SystemModel model, PackageNode pkg, String fqn, String file) {
        TypeNode type = new TypeNode(fqn, fqn.substring(fqn.indexOf('.') + 1),
                TypeKind.CLASS, false, pkg, file, 1, 50);
        model.addType(type);
        pkg.addType(type);
        return type;
    }

    /** A member of a type. */
    private BehaviouralNode member(TypeNode owner, PackageNode pkg, String fqn, String file) {
        BehaviouralNode member = new BehaviouralNode(fqn,
                fqn.substring(fqn.lastIndexOf('.') + 1), owner, pkg, file, 1, 10,
                1, 10, 10, false, false, true);
        owner.addMember(member);
        return member;
    }
}
