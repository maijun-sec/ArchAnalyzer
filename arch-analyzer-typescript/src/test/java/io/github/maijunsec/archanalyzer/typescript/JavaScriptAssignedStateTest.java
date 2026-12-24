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

import io.github.maijunsec.archanalyzer.core.frontend.ParseRequest;
import io.github.maijunsec.archanalyzer.core.model.BehaviouralNode;
import io.github.maijunsec.archanalyzer.core.model.ReferenceKind;
import io.github.maijunsec.archanalyzer.core.model.Relation;
import io.github.maijunsec.archanalyzer.core.model.RelationKind;
import io.github.maijunsec.archanalyzer.core.model.StructuralNode;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The state that a JavaScript class assigns in its constructor.
 *
 * <p>A JavaScript class may declare its state as a field of the class or as
 * an assignment to {@code this} in one of its members, and the second way is
 * the ordinary one in a lot of code. A class that only assigns its state in
 * the constructor holds no field at all, and a model that does not see the
 * assignment says that the class holds no state, that it reads no data of its
 * own and that it is coupled to nothing.
 *
 * <p>The expectations of this test are written by hand, from the sample
 * program and from the definitions of the measures, and not copied from the
 * output of the frontend. The sample holds three classes:
 *
 * <ul>
 *   <li>{@code Shop} puts a helper and a count into itself in its
 *       constructor: the two are attributes of the class, the helper is of
 *       the type of the helper and the count is of no type at all, for a
 *       number is not a type of the project;</li>
 *   <li>{@code Steady} puts the same type into its state twice, and the two
 *       assignments agree, so the state keeps the type;</li>
 *   <li>{@code Confused} puts two types into its state, and the two
 *       assignments do not agree, so the state has no type;</li>
 *   <li>{@code Watcher} reads a state it never puts a value into, and a
 *       comparison is not an assignment, so the class holds no state;</li>
 *   <li>{@code OnlyBump} changes its state in place, so the state is there
 *       and it has no type, for a change in place says nothing about what
 *       it holds.</li>
 * </ul>
 */
class JavaScriptAssignedStateTest {

    /** The sample program. */
    private static final Path SAMPLE = Path.of("src", "test", "resources", "jassigned");

    /** The model of the sample program. */
    private static SystemModel model() {
        return new JavaScriptFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    /** The type of the sample that carries the given name. */
    private static TypeNode type(SystemModel model, String name) {
        return model.typeByFqn("state." + name).orElseThrow();
    }

    /** The member of the type that carries the given name. */
    private static BehaviouralNode member(SystemModel model, String typeName, String memberName) {
        return type(model, typeName).members().stream()
                .filter(candidate -> candidate.simpleName().equals(memberName))
                .findFirst()
                .orElseThrow();
    }

    /** The attribute of the type that carries the given name. */
    private static StructuralNode field(SystemModel model, String typeName, String fieldName) {
        return type(model, typeName).fields().stream()
                .filter(candidate -> candidate.simpleName().equals(fieldName))
                .findFirst()
                .orElseThrow();
    }

    @Test
    @DisplayName("the state that the constructor assigns is an attribute of the class")
    void theStateThatTheConstructorAssignsIsAnAttribute() {
        SystemModel model = model();

        // The class declares no field at all: the two names it uses are the
        // two attributes of the class.
        assertEquals(List.of("helper", "count"),
                type(model, "Shop").fields().stream().map(StructuralNode::simpleName).toList(),
                "the attributes of the shop");

        // The class that puts a helper into itself has one attribute.
        assertEquals(List.of("item"),
                type(model, "Steady").fields().stream().map(StructuralNode::simpleName).toList(),
                "the attributes of the class that assigns one type twice");
        assertEquals(List.of("item"),
                type(model, "Confused").fields().stream().map(StructuralNode::simpleName).toList(),
                "the attributes of the class that assigns two types");
    }

    @Test
    @DisplayName("the type of the state is the type of the value that is put into it")
    void theTypeOfTheStateIsTheTypeOfTheValue() {
        SystemModel model = model();

        // The helper is put into the class as a value of the type of the
        // helper, so the state is of that type.
        assertEquals("state.Helper", field(model, "Shop", "helper").typeFqn(),
                "the type of the helper of the shop");

        // The count is put into the class as a number, and a number is not a
        // type of the project: the state has no type.
        assertNull(field(model, "Shop", "count").typeFqn(),
                "the type of the count of the shop");
    }

    @Test
    @DisplayName("two assignments that agree keep the type of the state")
    void twoAssignmentsThatAgreeKeepTheTypeOfTheState() {
        SystemModel model = model();

        // Both assignments put a helper into the state, so the state is of
        // the type of the helper.
        assertEquals("state.Helper", field(model, "Steady", "item").typeFqn(),
                "the type of the state that is assigned twice");
    }

    @Test
    @DisplayName("two assignments that do not agree leave the state without a type")
    void twoAssignmentsThatDoNotAgreeLeaveTheStateWithoutAType() {
        SystemModel model = model();

        // The first assignment puts a helper into the state and the second
        // one puts another type into it: nothing says which of the two the
        // state holds, so the state has no type.
        assertNull(field(model, "Confused", "item").typeFqn(),
                "the type of the state that is assigned two types");
    }

    @Test
    @DisplayName("the members of the class read the state of their own type")
    void theMembersOfTheClassReadTheStateOfTheirOwnType() {
        SystemModel model = model();

        // The constructor puts the state into the class, and that is a read
        // of the state of its own type.
        assertTrue(hasRelation(model, RelationKind.ACCESS,
                "state.Shop.constructor(0)", "state.Shop.helper"),
                "the constructor reads the helper");
        assertTrue(hasRelation(model, RelationKind.ACCESS,
                "state.Shop.constructor(0)", "state.Shop.count"),
                "the constructor reads the count");

        // The member that totals reads the state of its own type and the
        // state of the collaborator.
        assertTrue(hasRelation(model, RelationKind.ACCESS,
                "state.Shop.total(0)", "state.Shop.helper"),
                "the member that totals reads the helper");
        assertTrue(hasRelation(model, RelationKind.ACCESS,
                "state.Shop.total(0)", "state.Shop.count"),
                "the member that totals reads the count");
        assertTrue(hasRelation(model, RelationKind.ACCESS,
                "state.Shop.total(0)", "state.Helper.total"),
                "the member that totals reads the state of the collaborator");

        // The member that counts reads the count and nothing else.
        assertTrue(hasRelation(model, RelationKind.ACCESS,
                "state.Shop.bump(0)", "state.Shop.count"),
                "the member that counts reads the count");
        assertFalse(hasRelation(model, RelationKind.ACCESS,
                "state.Shop.bump(0)", "state.Shop.helper"),
                "the member that counts reads nothing else");
    }

    @Test
    @DisplayName("a getter of the state is an accessor")
    void aGetterOfTheStateIsAnAccessor() {
        SystemModel model = model();

        // The getter carries the name of the state it reaches and takes no
        // argument, so it is an accessor of the state of its own type.
        assertTrue(member(model, "Shop", "getCount").isAccessor(),
                "the getter of the count is an accessor");

        // The member that totals reaches the state of the helper as well,
        // so it is not an accessor of the state of its own type.
        assertFalse(member(model, "Shop", "total").isAccessor(),
                "the member that totals is not an accessor");
    }

    @Test
    @DisplayName("a state that is only compared is not a state")
    void aStateThatIsOnlyComparedIsNotAState() {
        SystemModel model = model();

        // The member compares the state with the number, and it never puts
        // a value into it: the class holds no state at all.
        assertEquals(List.of(),
                type(model, "Watcher").fields().stream().map(StructuralNode::simpleName).toList(),
                "the attributes of the class that only compares a state");
    }

    @Test
    @DisplayName("a state that is only changed in place is a state without a type")
    void aStateThatIsOnlyChangedInPlaceIsAStateWithoutAType() {
        SystemModel model = model();

        // The member changes the state in place, so the state is there.
        assertEquals(List.of("value"),
                type(model, "OnlyBump").fields().stream().map(StructuralNode::simpleName).toList(),
                "the attributes of the class that changes its state in place");

        // A change in place says nothing about what the state holds, so the
        // state has no type.
        assertNull(field(model, "OnlyBump", "value").typeFqn(),
                "the type of the state that is changed in place");
    }

    @Test
    @DisplayName("the state that the class assigns leaves every reference but one resolved")
    void theStateThatTheClassAssignsLeavesEveryReferenceButOneResolved() {
        SystemModel model = model();

        // Every name of the state is found in the model, for the state is in
        // the model. The one name that is not found is the state that the
        // watcher reads and never fills: the model says that it is missing,
        // and that is the one gap of the sample.
        assertEquals(model.referenceCounts(ReferenceKind.FIELD).total() - 1,
                model.referenceCounts(ReferenceKind.FIELD).resolved(),
                "the fields that are resolved");
        assertEquals(1, model.unresolvedReferences(),
                "the references that are not resolved");
        assertEquals(1, model.unresolvedSamples().size(),
                "the samples of the references that are not resolved");
        assertEquals("ready", model.unresolvedSamples().get(0).symbol(),
                "the name of the reference that is not resolved");
    }

    // ---- helpers -------------------------------------------------------------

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
