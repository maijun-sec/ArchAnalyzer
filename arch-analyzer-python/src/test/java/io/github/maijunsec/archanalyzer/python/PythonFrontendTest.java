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

package io.github.maijunsec.archanalyzer.python;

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
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * End to end test of the Python frontend.
 *
 * <p>The expected numbers are the ones of the sample of the test resources,
 * counted by hand: six classes in three directories, twenty one methods of
 * those classes, two functions of the root module and the attributes that the
 * classes declare.
 */
class PythonFrontendTest {

    private static final Path SAMPLE = Path.of("src", "test", "resources", "sample");

    private SystemModel model() {
        return new PythonFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    @Test
    @DisplayName("the frontend is the Python one and it brings the Python rules")
    void namesTheLanguage() {
        PythonFrontend frontend = new PythonFrontend();
        assertEquals("python", frontend.languageId());
        assertEquals("Python (CPython ast)", frontend.displayName());
        assertEquals(37, frontend.defaultRules().size());
    }

    @Test
    @DisplayName("the packages of the sample are the directories of the project")
    void buildsThePackages() {
        SystemModel model = model();
        assertEquals(3, model.packages().size());
        assertEquals(Set.of("_root", "shop", "billing"),
                model.packages().stream().map(PackageNode::fqn).collect(Collectors.toSet()));
        for (PackageNode pkg : model.packages()) {
            assertEquals(PackageNode.Kind.DIRECTORY, pkg.kind());
        }

        PackageNode root = model.packageByFqn("_root").orElseThrow();
        assertEquals("_root", root.simpleName());
        // The two functions of the root module.
        assertEquals(2, root.members().size());
        assertEquals(0, root.fields().size());
        // The module of the root imports the shop, so the root depends on it.
        assertEquals(Set.of("shop"), root.outgoingTargets());

        PackageNode shop = model.packageByFqn("shop").orElseThrow();
        assertEquals("shop", shop.simpleName());
        assertEquals(0, shop.members().size());
        assertEquals(0, shop.fields().size());
        // The billing depends on the shop, and so does the module of the
        // root: "app.py" imports the models and the services of the shop.
        assertEquals(Set.of("billing", "_root"), shop.incomingSources());
        assertEquals(Set.of(), shop.outgoingTargets());

        PackageNode billing = model.packageByFqn("billing").orElseThrow();
        assertEquals(Set.of("shop"), billing.outgoingTargets());
        assertEquals(Set.of(), billing.incomingSources());
    }

    @Test
    @DisplayName("the classes of the sample become types of the model")
    void buildsTheTypes() {
        SystemModel model = model();
        assertEquals(6, model.types().size());
        assertEquals(Set.of("billing.Invoice", "shop.Product", "shop.Customer",
                        "shop.Order", "shop.PriceCalculator", "shop.OrderService"),
                model.types().stream().map(TypeNode::fqn).collect(Collectors.toSet()));

        TypeNode order = model.typeByFqn("shop.Order").orElseThrow();
        assertEquals(TypeKind.CLASS, order.kind());
        assertEquals("Order", order.simpleName());
        assertEquals("shop", order.owningPackage().fqn());
        assertFalse(order.isAbstract());
        assertEquals(38, order.startLine());
        assertEquals(50, order.endLine());

        // The root package holds the module of the root, so its classes are
        // qualified with it.
        assertTrue(model.typeByFqn("_root.Something").isEmpty());
    }

    @Test
    @DisplayName("the attributes of the classes become structural nodes")
    void buildsTheFields() {
        SystemModel model = model();
        assertEquals(0, model.packageByFqn("_root").orElseThrow().fields().size());

        assertEquals(List.of("sku", "price", "stock"), names(model, "shop.Product"));
        assertEquals(List.of("name", "email", "city", "orders", "credit"),
                names(model, "shop.Customer"));
        assertEquals(List.of("customer", "product", "quantity", "total", "paid"),
                names(model, "shop.Order"));
        assertEquals(List.of("discount"), names(model, "shop.PriceCalculator"));
        assertEquals(List.of("orders", "customers", "problems", "prices", "reserved",
                        "delivered", "cancelled", "refunded", "reported"),
                names(model, "shop.OrderService"));
        assertEquals(List.of("number", "order", "customer", "product", "tax", "currency", "issued"),
                names(model, "billing.Invoice"));

        // Every attribute of the sample is an instance attribute: none of them
        // is written on the class itself.
        for (TypeNode type : model.types()) {
            for (StructuralNode field : type.fields()) {
                assertFalse(field.isStatic(), field.fqn() + " is an instance attribute");
                assertEquals(type, field.owner());
            }
        }
    }

    @Test
    @DisplayName("the methods of the classes and the functions of the modules become members")
    void buildsTheMembers() {
        SystemModel model = model();
        assertEquals(List.of("__init__(3)", "label(0)", "in_stock(0)"),
                members(model, "shop.Product"));
        assertEquals(List.of("__init__(3)", "label(0)", "credit_limit(0)"),
                members(model, "shop.Customer"));
        assertEquals(List.of("__init__(3)", "recalculate(0)"), members(model, "shop.Order"));
        assertEquals(List.of("__init__(1)", "price_of(3)"), members(model, "shop.PriceCalculator"));
        assertEquals(List.of("__init__(2)", "register(2)", "check(2)", "price(2)", "reserve(2)",
                        "deliver(2)", "cancel(2)", "refund(2)", "report(2)"),
                members(model, "shop.OrderService"));
        assertEquals(List.of("__init__(7)", "amount(0)"), members(model, "billing.Invoice"));

        // Twenty one methods of the classes and two functions of the modules.
        assertEquals(21, model.types().stream().mapToInt(t -> t.members().size()).sum());
        assertEquals(2, model.packageByFqn("_root").orElseThrow().members().size());

        BehaviouralNode build = model.packageByFqn("_root").orElseThrow().members().get(0);
        assertEquals("app::build_customer(2)", build.fqn());
        assertNull(build.owner());
        assertEquals("_root", build.owningPackage().fqn());
        assertTrue(build.isStatic());
        assertEquals(List.of("str", "str"), build.parameterTypes());
    }

    @Test
    @DisplayName("the conventions of Python are recognised")
    void readsThePythonConventions() {
        SystemModel model = model();

        // The constructor of a class.
        BehaviouralNode constructor = model.typeByFqn("shop.Order").orElseThrow()
                .memberByFqn("shop.Order.__init__(3)");
        assertTrue(constructor.isConstructor());
        assertFalse(constructor.isAccessor());
        assertFalse(constructor.isStatic());

        // A property is an accessor.
        BehaviouralNode label = model.typeByFqn("shop.Product").orElseThrow()
                .memberByFqn("shop.Product.label(0)");
        assertTrue(label.isAccessor());
        assertFalse(label.isConstructor());
        assertFalse(label.isStatic());

        // A method that takes a receiver is not static.
        BehaviouralNode recalculate = model.typeByFqn("shop.Order").orElseThrow()
                .memberByFqn("shop.Order.recalculate(0)");
        assertFalse(recalculate.isStatic());
    }

    @Test
    @DisplayName("the shape of a body becomes the shape of the member")
    void measuresTheMembers() {
        SystemModel model = model();

        // Six decisions and one guard per method: the complexity is seven.
        BehaviouralNode register = model.typeByFqn("shop.OrderService").orElseThrow()
                .memberByFqn("shop.OrderService.register(2)");
        assertEquals(7, register.cyclomaticComplexity());
        assertEquals(22, register.loc());
        assertEquals(22, register.nloc());
        assertEquals(1, register.maxNestingDepth());
        // A type of the project is named by its qualified name, the way
        // the other frontends write it.
        assertEquals(List.of("shop.Order", "shop.Customer"), register.parameterTypes());

        // Four nested guards: the body is four levels deep.
        BehaviouralNode price = model.typeByFqn("shop.PriceCalculator").orElseThrow()
                .memberByFqn("shop.PriceCalculator.price_of(3)");
        assertEquals(5, price.cyclomaticComplexity());
        assertEquals(4, price.maxNestingDepth());
        assertEquals(List.of("shop.Order", "shop.Customer", "shop.Product"), price.parameterTypes());
    }

    @Test
    @DisplayName("the four kinds of edges of the model are drawn")
    void buildsTheRelations() {
        SystemModel model = model();
        assertEquals(147, model.relations().size());
        // The two calls that build a class say nothing new about the types
        // the callers depend on: both of them were named already.
        assertEquals(32, count(model, RelationKind.REFER));
        assertEquals(5, count(model, RelationKind.CALL));
        assertEquals(110, count(model, RelationKind.ACCESS));
        // The sample declares no base class.
        assertEquals(0, count(model, RelationKind.INHERIT));

        // The call of a function of a module.
        assertTrue(hasRelation(model, RelationKind.CALL, "app::register_all(2)",
                "app::build_customer(2)"));
        // The call of a method of a class.
        assertTrue(hasRelation(model, RelationKind.CALL, "app::register_all(2)",
                "shop.OrderService.register(2)"));
        assertTrue(hasRelation(model, RelationKind.CALL, "billing.Invoice.amount(0)",
                "shop.Order.recalculate(0)"));

        // The type of an attribute is known through the constructor of its class.
        assertTrue(hasRelation(model, RelationKind.REFER, "shop.Order.__init__(3)",
                "shop.Customer"));
        assertTrue(hasRelation(model, RelationKind.REFER, "shop.Order", "shop.Product"));
        assertEquals("shop.Product", model.typeByFqn("shop.Order").orElseThrow()
                .fields().stream().filter(f -> f.simpleName().equals("product"))
                .findFirst().orElseThrow().typeFqn());

        // The attributes that a method reads: seven of them belong to another
        // class, one belongs to its own.
        Set<String> read = model.relations().stream()
                .filter(r -> r.kind() == RelationKind.ACCESS)
                .filter(r -> r.source().fqn().equals("shop.OrderService.register(2)"))
                .map(r -> r.target().fqn())
                .collect(Collectors.toSet());
        assertEquals(Set.of("shop.Product.price", "shop.Order.product", "shop.Order.quantity",
                        "shop.Product.stock", "shop.Order.paid", "shop.Customer.credit",
                        "shop.Customer.city", "shop.OrderService.orders"),
                read);
    }

    @Test
    @DisplayName("the completeness of the model is reported")
    void countsTheReferences() {
        SystemModel model = model();
        // Thirty type references, a hundred and thirteen attribute
        // accesses and five method calls were looked for and found. The
        // eight calls that are made on a list of the standard library are
        // not references of the model: a list belongs to Python itself, so
        // the model does not miss it.
        assertEquals(148, model.totalReferences());
        assertEquals(0, model.unresolvedReferences());
        assertEquals(1.0, model.resolutionRatio(), 1e-9);

        // Every kind of reference is counted apart, so that the report can
        // say how far the numbers of the measures that rest on it can be
        // trusted.
        assertEquals(30, model.referenceCounts(ReferenceKind.TYPE).total());
        assertEquals(113, model.referenceCounts(ReferenceKind.FIELD).total());
        assertEquals(5, model.referenceCounts(ReferenceKind.CALL).total());
        assertEquals(0, model.referenceCounts(ReferenceKind.INHERIT).total());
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
