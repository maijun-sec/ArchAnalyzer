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

import io.github.maijunsec.archanalyzer.core.frontend.CommentStyle;
import io.github.maijunsec.archanalyzer.core.frontend.ParseRequest;
import io.github.maijunsec.archanalyzer.core.model.BehaviouralNode;
import io.github.maijunsec.archanalyzer.core.model.PackageNode;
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
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * End to end test of the JavaScript frontend.
 *
 * <p>The expected numbers are the ones of the sample of the test resources,
 * counted by hand: eight classes in three directories, two functions of the
 * root file, two functions of the shop and the attributes that the classes
 * declare.
 */
class JavaScriptFrontendTest {

    private static final Path SAMPLE = Path.of("src", "test", "resources", "jsample");

    private SystemModel model() {
        return new JavaScriptFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    @Test
    @DisplayName("the frontend is the JavaScript one and it brings the JavaScript rules")
    void namesTheLanguage() {
        JavaScriptFrontend frontend = new JavaScriptFrontend();
        assertEquals("javascript", frontend.languageId());
        assertEquals("JavaScript (TypeScript compiler)", frontend.displayName());
        assertEquals(CommentStyle.C_LIKE, frontend.commentStyle());
        assertEquals(37, frontend.defaultRules().size());
    }

    @Test
    @DisplayName("the packages of the sample are the directories of the project")
    void buildsThePackages() {
        SystemModel model = model();
        assertEquals(3, model.packages().size());
        assertEquals(Set.of("_root", "shop", "healthy"),
                model.packages().stream().map(PackageNode::fqn).collect(Collectors.toSet()));

        // The functions of a file belong to the package of the file.
        PackageNode root = model.packageByFqn("_root").orElseThrow();
        assertEquals(List.of("buildCustomer(2)", "buildOrder(2)"),
                root.members().stream().map(m -> m.simpleName() + "(" + m.parameterTypes().size() + ")")
                        .toList());
        PackageNode shop = model.packageByFqn("shop").orElseThrow();
        assertEquals(List.of("labelsOf(1)", "valueOf(1)"),
                shop.members().stream().map(m -> m.simpleName() + "(" + m.parameterTypes().size() + ")")
                        .toList());
    }

    @Test
    @DisplayName("the classes of the sample become types of the model")
    void buildsTheTypes() {
        SystemModel model = model();
        assertEquals(8, model.types().size());
        assertEquals(Set.of("shop.Product", "shop.Customer", "shop.PremiumCustomer",
                        "shop.Order", "shop.Basket", "shop.OrderService",
                        "healthy.Counter", "healthy.CounterGroup"),
                model.types().stream().map(TypeNode::fqn).collect(Collectors.toSet()));

        // The class that inherits from another one says so.
        TypeNode premium = model.typeByFqn("shop.PremiumCustomer").orElseThrow();
        assertEquals(Set.of("shop.Customer"),
                premium.superTypes().stream().map(TypeNode::fqn).collect(Collectors.toSet()));
    }

    @Test
    @DisplayName("the fields of the classes become attributes")
    void buildsTheAttributes() {
        SystemModel model = model();
        assertEquals(List.of("sku", "price", "stock"), names(model, "shop.Product"));
        assertEquals(List.of("name", "email", "city", "orders", "credit"),
                names(model, "shop.Customer"));
        assertEquals(List.of("discount"), names(model, "shop.PremiumCustomer"));
        assertEquals(List.of("customer", "product", "quantity", "total", "paid"),
                names(model, "shop.Order"));
        assertEquals(List.of("items", "total", "owner"), names(model, "shop.Basket"));
        assertEquals(List.of("orders", "customers", "reserved", "delivered", "cancelled"),
                names(model, "shop.OrderService"));
        assertEquals(List.of("count", "label"), names(model, "healthy.Counter"));
        assertEquals(List.of("counters", "total"), names(model, "healthy.CounterGroup"));
    }

    @Test
    @DisplayName("the methods of the classes become members")
    void buildsTheMembers() {
        SystemModel model = model();
        assertEquals(List.of("constructor(3)", "getLabel(0)", "inStock(0)"),
                members(model, "shop.Product"));
        assertEquals(List.of("constructor(5)", "getName(0)", "getEmail(0)", "getCity(0)", "getCredit(0)"),
                members(model, "shop.Customer"));
        assertEquals(List.of("constructor(6)", "getDiscount(0)"), members(model, "shop.PremiumCustomer"));
        assertEquals(List.of("constructor(3)", "recalculate(0)"), members(model, "shop.Order"));
        assertEquals(List.of("getItems(0)", "getTotal(0)"), members(model, "shop.Basket"));
        assertEquals(List.of("register(2)", "check(2)", "reserve(2)", "deliver(2)", "cancel(2)", "price(2)"),
                members(model, "shop.OrderService"));
        assertEquals(List.of("constructor(1)", "increment(0)", "getCount(0)", "getLabel(0)"),
                members(model, "healthy.Counter"));
        assertEquals(List.of("constructor(0)", "add(1)", "sum(0)", "size(0)"),
                members(model, "healthy.CounterGroup"));
    }

    @Test
    @DisplayName("the compiler reads the types of a JavaScript source")
    void readsTheTypes() {
        SystemModel model = model();

        // A JavaScript source states its types in the documentation and not
        // in an annotation of TypeScript, and the compiler knows them.
        assertEquals("shop.Order", model.typeByFqn("shop.Customer").orElseThrow()
                .fields().stream().filter(f -> f.simpleName().equals("orders"))
                .findFirst().orElseThrow().typeFqn());
        assertEquals("shop.Customer", model.typeByFqn("shop.Order").orElseThrow()
                .fields().stream().filter(f -> f.simpleName().equals("customer"))
                .findFirst().orElseThrow().typeFqn());

        // The type of a parameter is the type of the class it was written
        // with, and not the name of it.
        BehaviouralNode register = member(model, "shop.OrderService.register(2)");
        assertEquals(List.of("shop.Order", "shop.Customer"), register.parameterTypes());
    }

    @Test
    @DisplayName("the four kinds of edges of the model are drawn")
    void buildsTheRelations() {
        SystemModel model = model();
        assertTrue(count(model, RelationKind.REFER) > 0);
        assertTrue(count(model, RelationKind.ACCESS) > 0);
        assertTrue(count(model, RelationKind.CALL) > 0);
        assertTrue(count(model, RelationKind.INHERIT) > 0);

        // The class that inherits from another one.
        assertTrue(hasRelation(model, RelationKind.INHERIT, "shop.PremiumCustomer", "shop.Customer"));

        // The call of a method of another class, from inside a callback.
        assertTrue(hasRelation(model, RelationKind.CALL, "shop.labelsOf(1)",
                "shop.Product.getLabel(0)"));

        // The type of an attribute is known through the declaration.
        assertTrue(hasRelation(model, RelationKind.REFER, "shop.Customer", "shop.Order"));
        assertTrue(hasRelation(model, RelationKind.REFER, "shop.OrderService.register(2)",
                "shop.Customer"));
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
        assertEquals(31, model.referenceCounts(ReferenceKind.TYPE).total());
        assertEquals(101, model.referenceCounts(ReferenceKind.FIELD).total());
        assertEquals(3, model.referenceCounts(ReferenceKind.CALL).total());
        assertEquals(1, model.referenceCounts(ReferenceKind.INHERIT).total());
    }

    // ---- helpers -------------------------------------------------------------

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
