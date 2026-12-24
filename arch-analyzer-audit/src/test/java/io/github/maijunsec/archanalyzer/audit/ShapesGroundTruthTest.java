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
package io.github.maijunsec.archanalyzer.audit;

import io.github.maijunsec.archanalyzer.core.analysis.Analyzer;
import io.github.maijunsec.archanalyzer.core.frontend.FrontendRegistry;
import io.github.maijunsec.archanalyzer.core.frontend.ParseRequest;
import io.github.maijunsec.archanalyzer.core.frontend.SourceFrontend;
import io.github.maijunsec.archanalyzer.core.metrics.MetricCalculator;
import io.github.maijunsec.archanalyzer.core.metrics.MetricContext;
import io.github.maijunsec.archanalyzer.core.metrics.MetricRegistry;
import io.github.maijunsec.archanalyzer.core.model.BehaviouralNode;
import io.github.maijunsec.archanalyzer.core.model.ModelEntity;
import io.github.maijunsec.archanalyzer.core.model.SystemEntity;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * The truth of the shapes program, counted by hand.
 *
 * <p>The table of the audit records what the frontends answer. This test is
 * the other side of it: the values below are counted from the program itself,
 * following the definitions of the measures, and the frontends have to agree
 * with them. A value that is copied out of a report is not a truth, it is a
 * snapshot of the implementation, and it cannot tell an implementation that
 * is wrong.
 *
 * <p>The program is the shapes program of the audit, written in Java:
 *
 * <ul>
 *   <li>ten types: the base, the middle and the leaf of a hierarchy, a
 *       contract and the type that keeps it, an enumeration, the counter of
 *       the module, the recursion, the twin and the application;</li>
 *   <li>ten members, and the lines of them add up to forty two;</li>
 *   <li>five calls: the middle calls the base, the leaf calls the middle,
 *       the recursion calls itself, and the application calls the counter and
 *       the contract of the other package;</li>
 *   <li>one decision, the one of the recursion, so the complexity of the
 *       system is eleven and not ten.</li>
 * </ul>
 */
class ShapesGroundTruthTest {

    /** The measures of the model. */
    private static final MetricRegistry REGISTRY = Analyzer.defaultMetrics();

    /** The model of the Java program of the audit. */
    private static final SystemModel MODEL = javaModel();

    private static SystemModel javaModel() {
        SourceFrontend frontend = FrontendRegistry.find("java").orElseThrow(
                () -> new IllegalStateException("the frontend of Java is missing"));
        Path root = Path.of("src", "test", "resources", "shapes", "java");
        return frontend.parse(ParseRequest.ofSources(List.of(root)));
    }

    /** The value of a measure of an entity of the program. */
    private static double measure(String role, String id) {
        ModelEntity entity = entityOf(role);
        MetricCalculator calculator = REGISTRY.find(id, entity);
        assertNotNull(calculator, "the measure " + id + " is not registered for " + role);
        MetricContext context = new MetricContext(MODEL);
        return context.computeUnchecked(calculator, entity);
    }

    /** The entity of a role of the program. */
    private static ModelEntity entityOf(String role) {
        if (role.equals("system")) {
            return new SystemEntity(MODEL);
        }
        String[] parts = role.split(":");
        if (parts[0].equals("type")) {
            for (TypeNode type : MODEL.types()) {
                if (type.simpleName().equals(parts[1])) {
                    return type;
                }
            }
            throw new AssertionError("the program has no type " + parts[1]);
        }
        int dot = parts[1].indexOf('.');
        TypeNode owner = null;
        for (TypeNode type : MODEL.types()) {
            if (type.simpleName().equals(parts[1].substring(0, dot))) {
                owner = type;
            }
        }
        if (owner == null) {
            throw new AssertionError("the program has no type " + parts[1].substring(0, dot));
        }
        for (BehaviouralNode member : owner.members()) {
            if (member.simpleName().equals(parts[1].substring(dot + 1))) {
                return member;
            }
        }
        throw new AssertionError("the program has no member " + parts[1]);
    }

    @Test
    @DisplayName("the system of the shapes program holds ten types, two packages and ten members")
    void theSystemOfTheShapesProgram() {
        // The program holds ten types: the base, the middle and the leaf, the
        // contract and the type that keeps it, the colour, the counter, the
        // recursion, the twin and the application.
        assertEquals(10.0, measure("system", "SYS_TYPES"), "the types of the system");
        // The program holds two packages: the core and the application.
        assertEquals(2.0, measure("system", "SYS_PACKAGES"), "the packages of the system");
        // The program holds ten members: one per type and two in the twin.
        assertEquals(10.0, measure("system", "SYS_METHODS"), "the members of the system");
        // Java has no module level variable, so the state of the module is a
        // static attribute of the counter and the system holds no global.
        assertEquals(0.0, measure("system", "SYS_GLOBALS"), "the globals of the system");
        // The lines of the ten members add up to forty two: 3 + 3 + 3 + 1 + 3
        // + 4 + 6 + 8 + 8 + 3.
        assertEquals(42.0, measure("system", "SYS_LOC"), "the lines of the system");
        assertEquals(42.0, measure("system", "SYS_NLOC"), "the code lines of the system");
        // The recursion holds one decision, so the complexity of the system is
        // nine members of one and one member of two: eleven.
        assertEquals(11.0, measure("system", "SYS_COMPLEXITY"), "the complexity of the system");
        assertEquals(1.1, measure("system", "SYS_AVG_COMPLEXITY"), "the mean complexity of the system");
        // The base and the contract are the two abstract types of the ten.
        assertEquals(0.2, measure("system", "SYS_ABSTRACTNESS"), "the abstractness of the system");
        // Five calls: the middle calls the base, the leaf calls the middle, the
        // recursion calls itself, and the application calls the counter and the
        // contract.
        assertEquals(5.0, measure("system", "SYS_CALLS"), "the calls of the system");
        // Five types are reached by those calls: the base, the middle, the
        // recursion, the counter and the contract.
        assertEquals(5.0, measure("system", "SYS_TYPE_DEPS"), "the type dependencies of the system");
        // The application of the other package calls the core, and nothing else
        // crosses the packages.
        assertEquals(1.0, measure("system", "SYS_PACKAGE_DEPS"), "the package dependencies of the system");
        // The five calls reach five types over the ten members: a mean fanout
        // of a half.
        assertEquals(0.5, measure("system", "SYS_AVG_FANOUT"), "the mean fanout of the system");
        // The copy of the twin stays inside one type, so the system holds no
        // duplicated line that belongs to two types.
        assertEquals(0.0, measure("system", "SYS_DUPLICATION"), "the duplication of the system");
    }

    @Test
    @DisplayName("the hierarchy of the shapes program has three levels")
    void theHierarchyOfTheShapesProgram() {
        // The base is abstract, holds the state and reads it: one member, one
        // attribute, three lines, no decision.
        assertEquals(1.0, measure("type:Base", "NOM"), "the members of the base");
        assertEquals(1.0, measure("type:Base", "NOA"), "the attributes of the base");
        assertEquals(1.0, measure("type:Base", "ATTR"), "the attributes of the base");
        assertEquals(3.0, measure("type:Base", "LOC"), "the lines of the base");
        assertEquals(1.0, measure("type:Base", "CYCLO"), "the complexity of the base");
        assertEquals(1.0, measure("type:Base", "WMC"), "the weighted complexity of the base");
        // The base has no parent, so its depth is one, and the middle and the
        // leaf stand below it, so it has one descendant and a height of two.
        assertEquals(1.0, measure("type:Base", "DIT"), "the depth of the base");
        assertEquals(0.0, measure("type:Base", "ANCESTORS"), "the ancestors of the base");
        assertEquals(1.0, measure("type:Base", "NDD"), "the descendants of the base");
        assertEquals(2.0, measure("type:Base", "HIT"), "the height of the base");
        // The base declares an operation of its own and inherits nothing.
        assertEquals(0.0, measure("type:Base", "NOO"), "the overridden operations of the base");
        assertEquals(0.0, measure("type:Base", "NOI"), "the inherited operations of the base");
        assertEquals(1.0, measure("type:Base", "NNEW"), "the new operations of the base");
        assertEquals(0.0, measure("type:Base", "NOO_SUPERCLASS"), "the operations the base inherits from a class");
        // The base is abstract and it is not a contract and not an enumeration.
        assertEquals(1.0, measure("type:Base", "IS_ABSTRACT"), "the base is abstract");
        assertEquals(0.0, measure("type:Base", "IS_INTERFACE"), "the base is a contract");
        assertEquals(0.0, measure("type:Base", "IS_ENUM"), "the base is an enumeration");
        // The middle calls the member of the base, so it reaches the base and
        // the leaf, and it is reached by the leaf.
        assertEquals(1.0, measure("type:Middle", "FANOUT"), "the fanout of the middle");
        assertEquals(1.0, measure("type:Middle", "FANIN"), "the fanin of the middle");
        assertEquals(2.0, measure("type:Middle", "CBO"), "the coupling of the middle");
        assertEquals(1.0, measure("type:Middle", "RFC"), "the responses of the middle");
        assertEquals(1.0, measure("type:Middle", "DELEGATIONS"), "the delegations of the middle");
        // The middle stands one step below the base and above the leaf.
        assertEquals(2.0, measure("type:Middle", "DIT"), "the depth of the middle");
        assertEquals(1.0, measure("type:Middle", "ANCESTORS"), "the ancestors of the middle");
        assertEquals(1.0, measure("type:Middle", "NDD"), "the descendants of the middle");
        assertEquals(1.0, measure("type:Middle", "HIT"), "the height of the middle");
        // The middle inherits the operation of the base and adds one of its own.
        assertEquals(1.0, measure("type:Middle", "NOI"), "the inherited operations of the middle");
        assertEquals(0.0, measure("type:Middle", "NOO"), "the overridden operations of the middle");
        assertEquals(1.0, measure("type:Middle", "NNEW"), "the new operations of the middle");
        assertEquals(1.0, measure("type:Middle", "INHERITED_FIELDS"), "the inherited fields of the middle");
        assertEquals(1.0, measure("type:Middle", "INHERITED_OPS_USED"), "the inherited operations the middle uses");
        // The leaf stands two steps below the base and inherits the operations
        // of the middle and of the base.
        assertEquals(3.0, measure("type:Leaf", "DIT"), "the depth of the leaf");
        assertEquals(2.0, measure("type:Leaf", "ANCESTORS"), "the ancestors of the leaf");
        assertEquals(0.0, measure("type:Leaf", "NDD"), "the descendants of the leaf");
        assertEquals(0.0, measure("type:Leaf", "HIT"), "the height of the leaf");
        assertEquals(2.0, measure("type:Leaf", "NOI"), "the inherited operations of the leaf");
    }

    @Test
    @DisplayName("the contract of the shapes program is kept by one type")
    void theContractOfTheShapesProgram() {
        // The contract is an interface with one operation and no state.
        assertEquals(1.0, measure("type:Contract", "IS_INTERFACE"), "the contract is an interface");
        assertEquals(1.0, measure("type:Contract", "IS_ABSTRACT"), "the contract is abstract");
        assertEquals(1.0, measure("type:Contract", "NOM"), "the members of the contract");
        assertEquals(0.0, measure("type:Contract", "NOA"), "the attributes of the contract");
        assertEquals(1.0, measure("type:Contract", "LOC"), "the lines of the contract");
        assertEquals(0.0, measure("type:Contract", "ANCESTORS"), "the ancestors of the contract");
        assertEquals(0.0, measure("type:Contract", "NDD"), "the descendants of the contract");
        assertEquals(0.0, measure("type:Contract", "HIT"), "the height of the contract");
        // The type that keeps the contract replaces the operation of the
        // contract and adds nothing of its own.
        assertEquals(1.0, measure("type:ContractImpl", "NOO"), "the overridden operations of the keeper");
        assertEquals(1.0, measure("type:ContractImpl", "NOI"), "the inherited operations of the keeper");
        assertEquals(0.0, measure("type:ContractImpl", "NNEW"), "the new operations of the keeper");
        assertEquals(0.0, measure("type:ContractImpl", "NOO_SUPERCLASS"), "the operations the keeper inherits from a class");
        assertEquals(0.0, measure("type:ContractImpl", "IS_INTERFACE"), "the keeper is a contract");
        assertEquals(1.0, measure("type:ContractImpl", "NOM"), "the members of the keeper");
        assertEquals(3.0, measure("type:ContractImpl", "LOC"), "the lines of the keeper");
    }

    @Test
    @DisplayName("the enumeration of the shapes program holds three constants")
    void theEnumerationOfTheShapesProgram() {
        // The colour is an enumeration of three constants and it holds no
        // member at all.
        assertEquals(1.0, measure("type:Color", "IS_ENUM"), "the colour is an enumeration");
        assertEquals(3.0, measure("type:Color", "NOA"), "the attributes of the colour");
        assertEquals(3.0, measure("type:Color", "NSTATIC_FIELDS"), "the static attributes of the colour");
        assertEquals(0.0, measure("type:Color", "NOM"), "the members of the colour");
        assertEquals(0.0, measure("type:Color", "LOC"), "the lines of the colour");
        assertEquals(0.0, measure("type:Color", "CYCLO"), "the complexity of the colour");
        assertEquals(0.0, measure("type:Color", "NDD"), "the descendants of the colour");
    }

    @Test
    @DisplayName("the two members of the twin copy each other")
    void theTwoMembersOfTheTwinCopyEachOther() {
        // The twin holds two members of eight lines each.
        assertEquals(2.0, measure("type:Twin", "NOM"), "the members of the twin");
        assertEquals(16.0, measure("type:Twin", "LOC"), "the lines of the twin");
        assertEquals(2.0, measure("type:Twin", "CYCLO"), "the complexity of the twin");
        // The body of the two members is seven lines long and it is written
        // twice, so fourteen lines are copied inside the type.
        assertEquals(14.0, measure("type:Twin", "DUP_LINES_LOCAL"), "the lines copied inside the twin");
        // The copy stays inside the type: no line of it is copied in another
        // type, and the twin has no sibling.
        assertEquals(0.0, measure("type:Twin", "DUP_LINES"), "the lines copied in another type");
        assertEquals(0.0, measure("type:Twin", "DUP_LINES_SIBLING"), "the lines copied in a sibling");
        assertEquals(0.0, measure("type:Twin", "DUP_RATIO"), "the share of the copied lines of the twin");
    }

    @Test
    @DisplayName("the recursion of the shapes program holds one decision")
    void theRecursionOfTheShapesProgram() {
        // The factorial holds one decision and it calls itself, so it is one
        // decision more than the others.
        assertEquals(2.0, measure("type:Recur", "CYCLO"), "the complexity of the recursion");
        assertEquals(2.0, measure("type:Recur", "WMC"), "the weighted complexity of the recursion");
        assertEquals(6.0, measure("type:Recur", "LOC"), "the lines of the recursion");
        assertEquals(1.0, measure("type:Recur", "RFC"), "the responses of the recursion");
        assertEquals(1.0, measure("type:Recur", "DELEGATIONS"), "the delegations of the recursion");
        assertEquals(2.0, measure("method:Recur.fact", "CYCLO"), "the complexity of the factorial");
        assertEquals(6.0, measure("method:Recur.fact", "LOC"), "the lines of the factorial");
    }

    @Test
    @DisplayName("the counter of the module holds the state of the module in Java")
    void theCounterOfTheModule() {
        // Java has no module level variable, so the state of the module is a
        // static attribute of the counter: the counter holds one attribute and
        // the system holds no global.
        assertEquals(1.0, measure("type:Counter", "NOA"), "the attributes of the counter");
        assertEquals(1.0, measure("type:Counter", "ATTR"), "the attributes of the counter");
        assertEquals(1.0, measure("type:Counter", "NOM"), "the members of the counter");
        assertEquals(4.0, measure("type:Counter", "LOC"), "the lines of the counter");
        assertEquals(0.0, measure("type:Counter", "GAGD"), "the globals of the counter reaches");
        assertEquals(0.0, measure("type:Counter", "CROSS_PACKAGE_GLOBAL_ACCESSES"),
                "the globals of the counter reaches from another package");
        // The application calls the counter, so the counter is reached from
        // another package.
        assertEquals(2.0, measure("type:App", "FANOUT"), "the fanout of the application");
        assertEquals(2.0, measure("type:App", "CBO"), "the coupling of the application");
        assertEquals(2.0, measure("type:App", "RFC"), "the responses of the application");
        assertEquals(3.0, measure("type:App", "LOC"), "the lines of the application");
    }

    @Test
    @DisplayName("the members of the shapes program hold the lines they are counted with")
    void theMembersOfTheShapesProgram() {
        assertEquals(1.0, measure("method:Base.value", "CYCLO"), "the complexity of the reader");
        assertEquals(3.0, measure("method:Base.value", "LOC"), "the lines of the reader");
        assertEquals(1.0, measure("method:Middle.twice", "CYCLO"), "the complexity of the doubler");
        assertEquals(3.0, measure("method:Middle.twice", "LOC"), "the lines of the doubler");
        assertEquals(1.0, measure("method:Twin.one", "CYCLO"), "the complexity of the first twin");
        assertEquals(8.0, measure("method:Twin.one", "LOC"), "the lines of the first twin");
        assertEquals(1.0, measure("method:Counter.bump", "CYCLO"), "the complexity of the counter");
        assertEquals(4.0, measure("method:Counter.bump", "LOC"), "the lines of the counter");
        assertEquals(1.0, measure("method:App.use", "CYCLO"), "the complexity of the application");
        assertEquals(3.0, measure("method:App.use", "LOC"), "the lines of the application");
    }
}