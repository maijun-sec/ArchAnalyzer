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

import io.github.maijunsec.archanalyzer.core.frontend.ParseRequest;
import io.github.maijunsec.archanalyzer.core.model.BehaviouralNode;
import io.github.maijunsec.archanalyzer.core.model.PackageNode;
import io.github.maijunsec.archanalyzer.core.model.ReferenceKind;
import io.github.maijunsec.archanalyzer.core.model.Relation;
import io.github.maijunsec.archanalyzer.core.model.RelationKind;
import io.github.maijunsec.archanalyzer.core.model.StructuralNode;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeKind;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The ground truth of the resolver of the Rust frontend.
 *
 * <p>The expectations of this test are written by hand, from the sample
 * program and from the definitions of the metrics, and not copied from the
 * output of the frontend. The sample is small and every call it makes is
 * counted here, so that a call that is bound to the wrong member shows up.
 *
 * <p>The document of the measures is the one of the core, see
 * docs/en/metric-definitions.md.
 */
class RustResolverGroundTruthTest {

    /** The sample program. */
    private static final Path SAMPLE = Path.of("src", "test", "resources", "rust", "resolver");

    /** The model of the sample program. */
    private static SystemModel model() {
        return new RustFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    @Test
    void theModulesAreThePackagesOfTheModel() {
        SystemModel model = model();
        Set<String> packages = new LinkedHashSet<>();
        for (PackageNode pkg : model.packages()) {
            packages.add(pkg.fqn());
        }
        // The crate root is the module of the file main.rs, helper.rs is the
        // module helper of the crate root and shapes.rs is the module shapes
        // of the crate root.
        assertEquals(Set.of("resolver", "resolver.helper", "resolver.shapes"), packages);

        // The use declaration of the crate root is a dependency of the
        // package on the package of the module it names.
        PackageNode root = model.packageByFqn("resolver").orElseThrow();
        assertEquals(Set.of("resolver.helper"), root.outgoingTargets());
    }

    @Test
    void theTypesAreTheOnesOfTheSample() {
        SystemModel model = model();
        // A structure and a trait in the crate root.
        assertEquals(TypeKind.STRUCT, model.typeByFqn("resolver.Counter").orElseThrow().kind());
        assertEquals(TypeKind.INTERFACE, model.typeByFqn("resolver.Countable").orElseThrow().kind());

        // The field of the structure is the attribute of its type.
        assertEquals(Set.of("value"),
                namesOf(model.typeByFqn("resolver.Counter").orElseThrow().fields()));

        // The trait is a promise and not an ancestor: the type keeps it.
        TypeNode counter = model.typeByFqn("resolver.Counter").orElseThrow();
        TypeNode countable = model.typeByFqn("resolver.Countable").orElseThrow();
        assertEquals(Set.of(countable), counter.superTypes());
        assertEquals(Set.of(counter), countable.subTypes());

        // The promise of the second module is kept by a type of its own.
        TypeNode contract = model.typeByFqn("resolver.shapes.Contract").orElseThrow();
        TypeNode implementation = model.typeByFqn("resolver.shapes.ContractImpl").orElseThrow();
        assertEquals(TypeKind.INTERFACE, contract.kind());
        assertEquals(Set.of(contract), implementation.superTypes());
    }

    @Test
    void theMembersAreTheFunctionsOfTheSample() {
        SystemModel model = model();
        Set<String> members = new LinkedHashSet<>();
        for (PackageNode pkg : model.packages()) {
            for (BehaviouralNode member : pkg.members()) {
                members.add(member.fqn());
            }
        }
        for (TypeNode type : model.types()) {
            for (BehaviouralNode member : type.members()) {
                members.add(member.fqn());
            }
        }
        // The receiver of a method is not a parameter, so the arity of a
        // method counts the other parameters only. The macro is a free
        // function of its module, and it takes no argument.
        assertEquals(Set.of(
                "resolver.Counter.add(1)",
                "resolver.Counter.plus(1)",
                "resolver.Counter.increase(1)",
                "resolver.Counter.value(0)",
                "resolver.Countable.value(0)",
                "resolver.Countable.doubled(0)",
                "resolver.twice(0)",
                "resolver.doubled(1)",
                "resolver.increased(1)",
                "resolver.scaled(1)",
                "resolver.doubled_number(1)",
                "resolver.countdown(1)",
                "resolver.digits(1)",
                "resolver.helper.scale(1)",
                "resolver.shapes.Base.value(0)",
                "resolver.shapes.Middle.twice(0)",
                "resolver.shapes.Contract.contract(0)",
                "resolver.shapes.ContractImpl.contract(0)",
                "resolver.shapes.Counter.bump(0)",
                "resolver.shapes.Recur.fact(1)",
                "resolver.shapes.App.run(2)",
                "resolver.shapes.number_of_digits(1)"), members);
    }

    @Test
    void theCallOfAMethodOfTheSameTypeIsBound() {
        SystemModel model = model();
        // The body of increase calls two methods of its own type.
        assertEquals(Set.of("resolver.Counter.add(1)", "resolver.Counter.plus(1)"),
                callsOf(model, "resolver.Counter.increase(1)"));
    }

    @Test
    void theCallOnAValueOfAnotherTypeIsBound() {
        SystemModel model = model();
        // The body of increased calls a method of the counter, which is a
        // local variable of the body.
        assertEquals(Set.of("resolver.Counter.add(1)"),
                callsOf(model, "resolver.increased(1)"));
    }

    @Test
    void theCallOfATraitMemberGoesThroughTheTypeThatKeepsThePromise() {
        SystemModel model = model();
        // The counter keeps the promise of the trait, and the trait holds the
        // member that the counter does not write itself: the call reaches
        // the member of the trait.
        assertEquals(Set.of("resolver.Countable.doubled(0)"),
                callsOf(model, "resolver.doubled(1)"));

        // The default member of the trait calls the member the trait
        // promises.
        assertEquals(Set.of("resolver.Countable.value(0)"),
                callsOf(model, "resolver.Countable.doubled(0)"));

        // The members of the promise are the members of the trait, and the
        // implementation of the promise is a member of the type.
        assertEquals(Set.of("resolver.Countable.value(0)", "resolver.Countable.doubled(0)"),
                namesOfMembers(model.typeByFqn("resolver.Countable").orElseThrow().members()));
        assertTrue(namesOfMembers(model.typeByFqn("resolver.Counter").orElseThrow().members())
                .contains("resolver.Counter.value(0)"));
    }

    @Test
    void theCallOfAFreeFunctionOfAnotherModuleIsBound() {
        SystemModel model = model();
        // The body of scaled calls the function of the other module.
        assertEquals(Set.of("resolver.helper.scale(1)"),
                callsOf(model, "resolver.scaled(1)"));
    }

    @Test
    void theCallOfAMacroIsBound() {
        SystemModel model = model();
        // The macro is a free function of its module, and it is called like
        // one.
        assertEquals(Set.of("resolver.twice(0)"),
                callsOf(model, "resolver.doubled_number(1)"));
    }

    @Test
    void theRecursiveCallIsBound() {
        SystemModel model = model();
        // The body of countdown calls itself.
        assertEquals(Set.of("resolver.countdown(1)"),
                callsOf(model, "resolver.countdown(1)"));
    }

    @Test
    void theCallOnAFieldOfTheEnclosingTypeIsBound() {
        SystemModel model = model();
        // The body of twice calls a method of the base, which is a field of
        // the middle that holds it.
        assertEquals(Set.of("resolver.shapes.Base.value(0)"),
                callsOf(model, "resolver.shapes.Middle.twice(0)"));
    }

    @Test
    void theCallOnAVariableOfTheBodyIsBound() {
        SystemModel model = model();
        // The body of run calls a method of the counter, which is a
        // parameter of the body.
        assertTrue(callsOf(model, "resolver.shapes.App.run(2)")
                .contains("resolver.shapes.Counter.bump(0)"));
    }

    @Test
    void theCallOnATraitObjectReachesThePromise() {
        SystemModel model = model();
        // The body of run calls a method of the contract, which is a trait
        // object: the call reaches the member of the promise and not the
        // member of the type that keeps the promise.
        assertTrue(callsOf(model, "resolver.shapes.App.run(2)")
                .contains("resolver.shapes.Contract.contract(0)"));
        assertFalse(callsOf(model, "resolver.shapes.App.run(2)")
                .contains("resolver.shapes.ContractImpl.contract(0)"));
    }

    @Test
    void theCallByItsPathIsBound() {
        SystemModel model = model();
        // The body of fact calls itself by its path.
        assertEquals(Set.of("resolver.shapes.Recur.fact(1)"),
                callsOf(model, "resolver.shapes.Recur.fact(1)"));

        // The body of run calls the free function of its module by its path.
        assertTrue(callsOf(model, "resolver.shapes.App.run(2)")
                .contains("resolver.shapes.number_of_digits(1)"));
    }

    @Test
    void theFieldsAreReadAndWritten() {
        SystemModel model = model();
        // The body of add writes the value of the counter and reads it
        // again: the two of them are accesses of the attribute of the type.
        assertEquals(Set.of("resolver.Counter#value"),
                member(model, "resolver.Counter.add(1)").accessesOwnData());
        assertTrue(member(model, "resolver.Counter.add(1)").accessesForeignData().isEmpty());
        assertEquals(1, accessCount(model, "resolver.Counter.add(1)"));

        // The body of plus reads the value of the counter.
        assertEquals(Set.of("resolver.Counter#value"),
                member(model, "resolver.Counter.plus(1)").accessesOwnData());

        // The implementation of the promise reads the value of the counter.
        assertEquals(Set.of("resolver.Counter#value"),
                member(model, "resolver.Counter.value(0)").accessesOwnData());

        // The body of increased reads the value of the counter through a
        // reference: the data of another type is not the data of its own.
        assertEquals(Set.of("resolver.Counter#value"),
                member(model, "resolver.increased(1)").accessesForeignData());
        assertTrue(member(model, "resolver.increased(1)").accessesOwnData().isEmpty());

        // The body of twice reads the base that the middle holds.
        assertEquals(Set.of("resolver.shapes.Middle#base"),
                member(model, "resolver.shapes.Middle.twice(0)").accessesOwnData());
    }

    @Test
    void theCallThatReachesNothingLeavesNoEdge() {
        SystemModel model = model();
        // The body of digits calls two members of the standard library, and
        // the model of the project holds none of them: the calls are not
        // bound, and no edge is drawn.
        assertTrue(callsOf(model, "resolver.digits(1)").isEmpty());
        assertTrue(model.outgoingFrom(member(model, "resolver.digits(1)"),
                RelationKind.CALL).isEmpty());

        // The body of number_of_digits calls two members of the standard
        // library as well.
        assertTrue(callsOf(model, "resolver.shapes.number_of_digits(1)").isEmpty());
        assertTrue(model.outgoingFrom(member(model, "resolver.shapes.number_of_digits(1)"),
                RelationKind.CALL).isEmpty());

        // The thirteen calls of the sample that reach a member of the
        // project are counted, and every one of them is bound.
        assertEquals(13, model.referenceCounts(ReferenceKind.CALL).total());
        assertEquals(13, model.referenceCounts(ReferenceKind.CALL).resolved());
        assertEquals(0, model.referenceCounts(ReferenceKind.CALL).unresolved());

        // The four calls of the standard library are not a gap of the model:
        // the model of the project does not miss them.
        assertEquals(0, model.unresolvedReferences());
    }

    @Test
    void theReadsOfTheFieldsReachTheFieldsOfTheProject() {
        SystemModel model = model();
        // Seven reads of a field reach a field of the project: the write and
        // the read of the body of add, the read of the body of plus, the
        // read of the implementation of the promise, the read of the body of
        // increased, the read of the state of the base and the read of the
        // base the middle holds.
        assertEquals(7, model.referenceCounts(ReferenceKind.FIELD).total());
        assertEquals(7, model.referenceCounts(ReferenceKind.FIELD).resolved());
        assertEquals(0, model.referenceCounts(ReferenceKind.FIELD).unresolved());

        // Five references name a type of the project: the two parameters
        // that name the counter, the base the middle holds, the counter the
        // application takes and the promise the application takes.
        assertEquals(5, model.referenceCounts(ReferenceKind.TYPE).total());
        assertEquals(5, model.referenceCounts(ReferenceKind.TYPE).resolved());
        assertEquals(2, model.referenceCounts(ReferenceKind.INHERIT).total());
        assertEquals(0, model.referenceCounts(ReferenceKind.INHERIT).unresolved());
    }

    @Test
    void theComplexityIsTheNumberOfTheDecisionPoints() {
        SystemModel model = model();
        // The body of countdown takes a branch, and the other bodies do not.
        assertEquals(2, member(model, "resolver.countdown(1)").cyclomaticComplexity());
        assertEquals(1, member(model, "resolver.Counter.add(1)").cyclomaticComplexity());
        assertEquals(1, member(model, "resolver.Counter.increase(1)").cyclomaticComplexity());
        assertEquals(1, member(model, "resolver.Countable.doubled(0)").cyclomaticComplexity());
        assertEquals(1, member(model, "resolver.helper.scale(1)").cyclomaticComplexity());

        // The factorial takes a branch as well.
        assertEquals(2, member(model, "resolver.shapes.Recur.fact(1)").cyclomaticComplexity());
        assertEquals(1, member(model, "resolver.shapes.Middle.twice(0)").cyclomaticComplexity());
    }

    @Test
    void theAccessorIsAMemberThatOnlyReadsItsOwnData() {
        SystemModel model = model();
        // Rust has no convention of getters, so the decision is made on the
        // body: a member that reads the data of its own type, calls nothing,
        // takes no branch and writes nothing is a reader.
        assertTrue(member(model, "resolver.Counter.plus(1)").isAccessor());
        assertTrue(member(model, "resolver.Counter.value(0)").isAccessor());
        assertTrue(member(model, "resolver.shapes.Base.value(0)").isAccessor());

        // A member that writes the data of its own type is no reader.
        assertFalse(member(model, "resolver.Counter.add(1)").isAccessor());

        // A member that calls something is no reader.
        assertFalse(member(model, "resolver.Counter.increase(1)").isAccessor());
        assertFalse(member(model, "resolver.Countable.doubled(0)").isAccessor());
        assertFalse(member(model, "resolver.shapes.Middle.twice(0)").isAccessor());

        // A free function reads no data of its own type.
        assertFalse(member(model, "resolver.doubled(1)").isAccessor());
    }

    @Test
    void theResolverReadsTheShapeOfTheCall() {
        SystemModel model = model();
        RustResolver resolver = resolverOf(model);
        BehaviouralNode caller = member(model, "resolver.shapes.App.run(2)");
        BehaviouralNode recurer = member(model, "resolver.shapes.Recur.fact(1)");

        // A call that is made on a value reaches a member of the type of the
        // value.
        BehaviouralNode bump = resolver.resolveOn(caller, "resolver.shapes.Counter",
                "bump", List.of());
        assertNotNull(bump);
        assertEquals("resolver.shapes.Counter.bump(0)", bump.fqn());

        // A call that is made on a promise reaches the member of the
        // promise, and not the member of the type that keeps it.
        BehaviouralNode contract = resolver.resolveOn(caller, "resolver.shapes.Contract",
                "contract", List.of());
        assertNotNull(contract);
        assertEquals("resolver.shapes.Contract.contract(0)", contract.fqn());

        // A call that is made on a value of a type the project does not hold
        // reaches no member, and it is not bound to a member of another
        // type.
        assertNull(resolver.resolveOn(caller, "std::collections::HashMap", "len", List.of()));

        // A call that is made by its path reaches an associated function.
        BehaviouralNode fact = resolver.resolveByPath(recurer, "fact", List.of(""));
        assertNotNull(fact);
        assertEquals("resolver.shapes.Recur.fact(1)", fact.fqn());

        // A call of the standard library reaches no member.
        assertNull(resolver.resolveByPath(recurer, "to_string", List.of()));
    }


    /** A resolver that reads the model that was parsed. */
    private static RustResolver resolverOf(SystemModel model) {
        Map<String, TypeNode> typesByFqn = new LinkedHashMap<>();
        for (TypeNode type : model.types()) {
            typesByFqn.put(type.fqn(), type);
        }
        return new RustResolver(new RustModelBuilder(model), typesByFqn);
    }

    /** The member of a qualified name, or a failure. */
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
        throw new AssertionError("the model holds no member " + fqn);
    }

    /** The members a member calls, by qualified name. */
    private static Set<String> callsOf(SystemModel model, String fqn) {
        Set<String> calls = new LinkedHashSet<>();
        for (Relation relation : model.outgoingFrom(member(model, fqn), RelationKind.CALL)) {
            calls.add(relation.target().fqn());
        }
        return calls;
    }

    /**
     * The number of the attributes a member reaches.
     *
     * <p>The write of an attribute and the read of the same attribute are
     * two accesses of it, and the model keeps the edge of an access once.
     */
    private static int accessCount(SystemModel model, String fqn) {
        return model.outgoingFrom(member(model, fqn), RelationKind.ACCESS).size();
    }

    /** The names of a list of attributes. */
    private static Set<String> namesOf(List<StructuralNode> fields) {
        Set<String> names = new LinkedHashSet<>();
        for (StructuralNode field : fields) {
            names.add(field.simpleName());
        }
        return names;
    }

    /** The names of a list of members. */
    private static Set<String> namesOfMembers(List<BehaviouralNode> members) {
        Set<String> names = new LinkedHashSet<>();
        for (BehaviouralNode member : members) {
            names.add(member.fqn());
        }
        return names;
    }
}
