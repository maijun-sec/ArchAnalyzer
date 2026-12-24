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

package io.github.maijunsec.archanalyzer.arkts;

import io.github.maijunsec.archanalyzer.core.frontend.CommentStyle;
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
import io.github.maijunsec.archanalyzer.core.model.Visibility;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * End to end test of the ArkTS frontend.
 *
 * <p>The expected numbers are the ones of the sample of the test resources:
 * the components of the screens, the models of the shop and the functions of
 * the utilities.
 *
 * <p>A component of ArkTS is written with the keyword "struct", and the
 * compiler of ArkTS has a node of its own for it. The model therefore holds
 * a component as a type of the kind {@code STRUCT}, with its decorators and
 * its members attached.
 */
class ArkTSFrontendTest {

    private static final Path SAMPLE = Path.of("src", "test", "resources", "arkts");

    private SystemModel model() {
        return new ArkTSFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    @Test
    @DisplayName("the frontend is the ArkTS one and it brings the ArkTS rules")
    void namesTheLanguage() {
        ArkTSFrontend frontend = new ArkTSFrontend();
        assertEquals("arkts", frontend.languageId());
        assertEquals("ArkTS (ArkTS compiler)", frontend.displayName());
        assertEquals(CommentStyle.C_LIKE, frontend.commentStyle());
        assertEquals(37, frontend.defaultRules().size());
    }

    @Test
    @DisplayName("the packages of the sample are the directories of the project")
    void buildsThePackages() {
        SystemModel model = model();
        assertEquals(5, model.packages().size());
        assertEquals(Set.of("_root", "components", "healthy", "model", "utils"),
                model.packages().stream().map(PackageNode::fqn).collect(Collectors.toSet()));

        // The functions of a file belong to the package of the file.
        PackageNode utils = model.packageByFqn("utils").orElseThrow();
        assertEquals(List.of("formatMoney(1)", "countPaid(1)"),
                utils.members().stream().map(m -> m.simpleName() + "(" + m.parameterTypes().size() + ")")
                        .toList());
    }

    @Test
    @DisplayName("the components of the sample become types of the model")
    void buildsTheTypes() {
        SystemModel model = model();
        assertEquals(7, model.types().size());
        assertEquals(Set.of("components.CounterView", "components.OrderPanel",
                        "healthy.Badge", "model.Customer", "model.Line",
                        "model.DiscountedLine", "model.Order"),
                model.types().stream().map(TypeNode::fqn).collect(Collectors.toSet()));

        // A component of ArkTS is a struct, and not a class that stands in
        // the place of one.
        TypeNode counter = model.typeByFqn("components.CounterView").orElseThrow();
        assertEquals(TypeKind.STRUCT, counter.kind());
        assertEquals("components", counter.owningPackage().fqn());

        // A class of ArkTS is a class.
        assertEquals(TypeKind.CLASS, model.typeByFqn("model.Order").orElseThrow().kind());
    }

    @Test
    @DisplayName("the state of the components becomes attributes")
    void buildsTheAttributes() {
        SystemModel model = model();
        assertEquals(List.of("count", "label", "orders", "secret"),
                names(model, "components.CounterView"));
        assertEquals(List.of("orders", "title", "count"), names(model, "components.OrderPanel"));
        assertEquals(List.of("value", "caption"), names(model, "healthy.Badge"));
        assertEquals(List.of("id", "customer", "total", "paid", "quantity", "discount", "owner"),
                names(model, "model.Order"));
    }

    @Test
    @DisplayName("the decorated declarations are the declarations of the model")
    void keepsTheDecoratedDeclarations() {
        SystemModel model = model();

        // The state of a component is declared with a decorator of the
        // language of the user interface, and the decorator does not hide
        // the declaration it stands in front of.
        StructuralView state = view(model, "components.CounterView", "count");
        assertEquals("components.CounterView.count", state.fqn());
        assertEquals(Visibility.PUBLIC, state.visibility());

        // A primitive type is not a type of the project, so it has no
        // qualified name.
        assertNull(state.typeFqn());

        // The orders of the screen are handed to it from the outside.
        StructuralView orders = view(model, "components.CounterView", "orders");
        assertEquals("model.Order", orders.typeFqn());

        // A component without a decorator of the state is a plain component.
        assertEquals("model.Order", view(model, "components.OrderPanel", "orders").typeFqn());
    }

    @Test
    @DisplayName("the methods of the components become members")
    void buildsTheMembers() {
        SystemModel model = model();
        assertEquals(List.of("build(0)", "increment(1)", "report(1)", "refresh(0)"),
                members(model, "components.CounterView"));
        assertEquals(List.of("getOrders(0)", "getTitle(0)", "getCount(0)", "build(0)"),
                members(model, "components.OrderPanel"));
        assertEquals(List.of("build(0)", "update(1)"), members(model, "healthy.Badge"));
        assertEquals(List.of("describe(0)", "ownerName(0)"), members(model, "model.Order"));
    }

    @Test
    @DisplayName("the visibility of a declaration comes from its modifiers")
    void readsTheVisibility() {
        SystemModel model = model();

        // The default of ArkTS is a public declaration, so a declaration
        // that states no keyword is public.
        assertEquals(Visibility.PUBLIC,
                member(model, "components.CounterView.build(0)").visibility());
        assertEquals(Visibility.PUBLIC,
                member(model, "components.CounterView.increment(1)").visibility());

        // A declaration that states a keyword keeps it.
        assertEquals(Visibility.PRIVATE,
                member(model, "components.CounterView.refresh(0)").visibility());
        assertEquals(Visibility.PRIVATE,
                view(model, "components.CounterView", "secret").visibility());
    }

    @Test
    @DisplayName("the compiler reads the types of an ArkTS source")
    void readsTheTypes() {
        SystemModel model = model();

        // The type of a state is known, even when it comes from another file.
        assertEquals("model.Order", view(model, "components.CounterView", "orders").typeFqn());
        assertEquals("model.Order", view(model, "components.OrderPanel", "orders").typeFqn());
        assertEquals("model.Customer", view(model, "model.Order", "owner").typeFqn());

        // The type of a parameter is the type of the class it was written
        // with, and not the name of it.
        BehaviouralNode report = member(model, "components.CounterView.report(1)");
        assertEquals(List.of("model.Order"), report.parameterTypes());
        BehaviouralNode countPaid = packageMember(model, "utils.countPaid(1)");
        assertEquals(List.of("model.Order"), countPaid.parameterTypes());
    }

    @Test
    @DisplayName("the type a member gives back is known")
    void readsTheReturnedTypes() {
        SystemModel model = model();

        // The panel hands the orders of the shop back to the screen.
        assertEquals("model.Order",
                member(model, "components.OrderPanel.getOrders(0)").returnTypeFqn());

        // A type that is not a type of the project is not guessed.
        assertNull(member(model, "components.CounterView.increment(1)").returnTypeFqn());
    }

    @Test
    @DisplayName("the edges of the model are drawn")
    void buildsTheRelations() {
        SystemModel model = model();
        assertTrue(count(model, RelationKind.REFER) > 0);
        assertTrue(count(model, RelationKind.ACCESS) > 0);
        assertTrue(count(model, RelationKind.CALL) > 0);
        assertTrue(count(model, RelationKind.INHERIT) > 0);

        // The type of an attribute is known through the declaration.
        assertTrue(hasRelation(model, RelationKind.REFER, "components.CounterView", "model.Order"));
        assertTrue(hasRelation(model, RelationKind.REFER, "components.CounterView.report(1)",
                "model.Order"));

        // The state a component reads is its own data.
        assertTrue(hasRelation(model, RelationKind.ACCESS, "components.CounterView.build(0)",
                "components.CounterView.label"));

        // The two models of the shop know each other.
        assertTrue(hasRelation(model, RelationKind.CALL, "model.Customer.orderSummary(1)",
                "model.Order.describe(0)"));
        assertTrue(hasRelation(model, RelationKind.CALL, "model.Order.ownerName(0)",
                "model.Customer.displayName(0)"));

        // A discounted line is a line.
        assertTrue(hasRelation(model, RelationKind.INHERIT,
                "model.DiscountedLine", "model.Line"));
    }

    @Test
    @DisplayName("the completeness of the model is reported")
    void countsTheReferences() {
        SystemModel model = model();
        // Every type of the project was found, so the model misses nothing.
        assertTrue(model.totalReferences() > 0);
        assertEquals(0, model.unresolvedReferences());
        assertEquals(1.0, model.resolutionRatio(), 1e-9);

        // Every kind of reference is counted: the names of the types, the
        // reads of the attributes, the calls of the members and the
        // supertypes.
        assertEquals(8, model.referenceCounts(ReferenceKind.TYPE).total());
        assertEquals(30, model.referenceCounts(ReferenceKind.FIELD).total());
        // The six calls of the builders of the tree of the interface are
        // calls the model holds, so they are counted with the two calls of
        // the project.
        assertEquals(8, model.referenceCounts(ReferenceKind.CALL).total());
        assertEquals(1, model.referenceCounts(ReferenceKind.INHERIT).total());
    }

    // ---- helpers -------------------------------------------------------------

    /** The view of one attribute of a type. */
    private record StructuralView(String fqn, Visibility visibility, String typeFqn) {
    }

    private static StructuralView view(SystemModel model, String typeFqn, String name) {
        StructuralNode field = model.typeByFqn(typeFqn).orElseThrow()
                .fields().stream()
                .filter(candidate -> candidate.simpleName().equals(name))
                .findFirst().orElseThrow();
        return new StructuralView(field.fqn(), field.visibility(), field.typeFqn());
    }

    private static List<String> names(SystemModel model, String typeFqn) {
        return model.typeByFqn(typeFqn).orElseThrow().fields().stream()
                .map(StructuralNode::simpleName).toList();
    }

    private static List<String> members(SystemModel model, String typeFqn) {
        return model.typeByFqn(typeFqn).orElseThrow().members().stream()
                .map(member -> member.simpleName() + "(" + member.parameterTypes().size() + ")")
                .toList();
    }

    private static BehaviouralNode member(SystemModel model, String fqn) {
        for (TypeNode type : model.types()) {
            BehaviouralNode found = type.memberByFqn(fqn);
            if (found != null) {
                return found;
            }
        }
        throw new AssertionError("the model has no member " + fqn);
    }

    private static BehaviouralNode packageMember(SystemModel model, String fqn) {
        for (PackageNode pkg : model.packages()) {
            for (BehaviouralNode candidate : pkg.members()) {
                if (candidate.fqn().equals(fqn)) {
                    return candidate;
                }
            }
        }
        throw new AssertionError("the model has no member " + fqn);
    }

    private static int count(SystemModel model, RelationKind kind) {
        return (int) model.relations().stream().filter(r -> r.kind() == kind).count();
    }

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
