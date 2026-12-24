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
import io.github.maijunsec.archanalyzer.core.model.Relation;
import io.github.maijunsec.archanalyzer.core.model.RelationKind;
import io.github.maijunsec.archanalyzer.core.model.StructuralNode;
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
 * The refused bequest is a share and not a yes-or-no answer.
 *
 * <p>inFusion reports the share of the inherited members that the child
 * neither uses nor overrides. The criterion of this tool read the state and
 * the behaviour of the parent apart and asked for both of them to be zero,
 * which left two things out: a class that inherits the operations of its
 * parent and uses none of them was never reported, and the answer said
 * nothing about a child that uses a part of what it inherits.
 *
 * <p>The criterion reads the share now: the number of the inherited members
 * that are neither used nor overridden, against the number of the inherited
 * members. Every case has its other side - a criterion that always fires is
 * as wrong as one that never fires.
 */
class RefusedBequestShareTest {

    private static final double DELTA = 0.001;

    @Test
    @DisplayName("the criterion of the refused bequest is a share of the inherited members")
    void theCriterionIsAShare() throws IOException {
        Rule rule = rule("REFUSED_BEQUEST", "/rules/class-flaws.yml");

        String condition = rule.condition().describe();
        assertTrue(condition.contains("inherited_members"),
                "the criterion does not read the number of the inherited members: " + condition);
        assertTrue(condition.contains("inherited_refused"),
                "the criterion does not read the members that are refused: " + condition);
        assertFalse(condition.contains("inherited_fields"),
                "the criterion still needs the state of the parent: " + condition);
    }

    @Test
    @DisplayName("a class that inherits the operations of its parent and uses none of them refuses it")
    void aClassThatInheritsOnlyOperationsRefusesThem() throws IOException {
        List<FlawInstance> flaws = detect(model());

        FlawInstance flaw = flaw(flaws, "REFUSED_BEQUEST", "com.example.MethodIgnorer");
        assertNotNull(flaw, "the refused operations of the parent are not reported: " + flaws);
        assertEquals(2.0, evidence(flaw, "inherited_members"), DELTA);
        assertEquals(2.0, evidence(flaw, "inherited_refused"), DELTA);
    }

    @Test
    @DisplayName("a class that uses what it inherits does not refuse it")
    void aClassThatUsesWhatItInheritsDoesNotRefuseIt() throws IOException {
        List<FlawInstance> flaws = detect(model());

        assertNull(flaw(flaws, "REFUSED_BEQUEST", "com.example.User"),
                "the class that uses the state of its parent and replaces one of its"
                + " operations is reported: " + flaws);
    }

    @Test
    @DisplayName("a class that refuses more than half of what it inherits is reported")
    void aClassThatRefusesMoreThanHalfIsReported() throws IOException {
        List<FlawInstance> flaws = detect(model());

        FlawInstance flaw = flaw(flaws, "REFUSED_BEQUEST", "com.example.Half");
        assertNotNull(flaw, "the class that refuses two of the three members is not reported: " + flaws);
        assertEquals(3.0, evidence(flaw, "inherited_members"), DELTA);
        assertEquals(2.0, evidence(flaw, "inherited_refused"), DELTA);
    }

    @Test
    @DisplayName("a class that uses nothing of what it inherits is reported")
    void aClassThatUsesNothingIsReported() throws IOException {
        List<FlawInstance> flaws = detect(model());

        FlawInstance flaw = flaw(flaws, "REFUSED_BEQUEST", "com.example.Ignorer");
        assertNotNull(flaw, "the class that uses nothing of its parent is not reported: " + flaws);
        assertEquals(3.0, evidence(flaw, "inherited_members"), DELTA);
        assertEquals(3.0, evidence(flaw, "inherited_refused"), DELTA);
    }

    @Test
    @DisplayName("a contract carries nothing to inherit")
    void aContractCarriesNothingToInherit() throws IOException {
        List<FlawInstance> flaws = detect(model());

        assertNull(flaw(flaws, "REFUSED_BEQUEST", "com.example.Keeper"),
                "the class that keeps to a contract is reported: " + flaws);
    }

    @Test
    @DisplayName("a contract that keeps to another contract refuses nothing")
    void aContractThatKeepsToAnotherContractRefusesNothing() throws IOException {
        List<FlawInstance> flaws = detect(model());

        assertNull(flaw(flaws, "REFUSED_BEQUEST", "com.example.Extended"),
                "the contract that keeps to another contract is reported: " + flaws);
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

    /** The fixture: a parent with state and behaviour, and the children of it. */
    private static SystemModel model() {
        SystemModel model = new SystemModel("refused-fixture", "java",
                io.github.maijunsec.archanalyzer.core.frontend.CommentStyle.C_LIKE);
        PackageNode pkg = new PackageNode("com.example", "example",
                PackageNode.Kind.PACKAGE, null, "Sample.java", 1, 200);
        model.addPackage(pkg);

        TypeNode base = type(model, pkg, "com.example.Base", "Base", TypeKind.CLASS);
        field(model, pkg, base, "com.example.Base.shared", "shared");
        method(model, pkg, base, "com.example.Base.work", "work");
        method(model, pkg, base, "com.example.Base.help", "help");

        // The child that uses nothing of its parent.
        TypeNode ignorer = type(model, pkg, "com.example.Ignorer", "Ignorer", TypeKind.CLASS);
        method(model, pkg, ignorer, "com.example.Ignorer.own", "own");
        inherits(model, ignorer, base);

        // The child that uses the state of its parent and replaces one of its
        // operations: one of the three members is refused, and a third of the
        // inheritance is not enough to report it.
        TypeNode user = type(model, pkg, "com.example.User", "User", TypeKind.CLASS);
        BehaviouralNode reads = method(model, pkg, user, "com.example.User.read", "read");
        reads.addDataAccess("com.example.Base", "shared", true);
        method(model, pkg, user, "com.example.User.work", "work");
        inherits(model, user, base);

        // The child that uses the state of its parent and nothing else: two of
        // the three members are refused, and that is more than half.
        TypeNode half = type(model, pkg, "com.example.Half", "Half", TypeKind.CLASS);
        BehaviouralNode uses = method(model, pkg, half, "com.example.Half.use", "use");
        uses.addDataAccess("com.example.Base", "shared", true);
        inherits(model, half, base);

        // The parent that carries behaviour only.
        TypeNode ops = type(model, pkg, "com.example.Ops", "Ops", TypeKind.CLASS);
        method(model, pkg, ops, "com.example.Ops.run", "run");
        method(model, pkg, ops, "com.example.Ops.stop", "stop");

        // The child that inherits the operations of its parent and calls none
        // of them.
        TypeNode methodIgnorer = type(model, pkg, "com.example.MethodIgnorer",
                "MethodIgnorer", TypeKind.CLASS);
        method(model, pkg, methodIgnorer, "com.example.MethodIgnorer.own", "own");
        inherits(model, methodIgnorer, ops);

        // The contract carries no state and no behaviour to inherit.
        TypeNode contract = type(model, pkg, "com.example.Contract", "Contract", TypeKind.INTERFACE);
        method(model, pkg, contract, "com.example.Contract.handle", "handle");
        TypeNode keeper = type(model, pkg, "com.example.Keeper", "Keeper", TypeKind.CLASS);
        method(model, pkg, keeper, "com.example.Keeper.handle", "handle");
        inherits(model, keeper, contract);

        // The contract that keeps to another contract: it inherits nothing
        // either, because a promise carries no implementation.
        TypeNode extended = type(model, pkg, "com.example.Extended", "Extended",
                TypeKind.INTERFACE);
        method(model, pkg, extended, "com.example.Extended.handle", "handle");
        inherits(model, extended, contract);

        return model;
    }

    private static TypeNode type(SystemModel model, PackageNode pkg, String fqn, String name,
                                 TypeKind kind) {
        TypeNode node = new TypeNode(fqn, name, kind, kind == TypeKind.INTERFACE, pkg,
                name + ".java", 1, 20);
        model.addType(node);
        pkg.addType(node);
        return node;
    }

    private static StructuralNode field(SystemModel model, PackageNode pkg, TypeNode owner,
                                        String fqn, String name) {
        StructuralNode node = new StructuralNode(fqn, name, owner, pkg, "Sample.java", 1, 1, false);
        owner.addField(node);
        return node;
    }

    private static BehaviouralNode method(SystemModel model, PackageNode pkg, TypeNode owner,
                                          String fqn, String name) {
        BehaviouralNode node = new BehaviouralNode(fqn, name, owner, pkg, "Sample.java", 1, 5,
                1, 5, 3, false, false, false);
        owner.addMember(node);
        return node;
    }

    private static void inherits(SystemModel model, TypeNode subType, TypeNode superType) {
        subType.addSuperType(superType);
        superType.addSubType(subType);
        model.addRelation(new Relation(RelationKind.INHERIT, subType, superType));
    }
}
