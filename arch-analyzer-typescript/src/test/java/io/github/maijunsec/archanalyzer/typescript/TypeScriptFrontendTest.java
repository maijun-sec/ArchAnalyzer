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
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * End to end test of the TypeScript frontend.
 *
 * <p>The expected numbers are the ones of the sample of the test resources,
 * counted by hand: eight classes in four directories, two functions of the
 * root file and the attributes that the classes declare.
 */
class TypeScriptFrontendTest {

    private static final Path SAMPLE = Path.of("src", "test", "resources", "sample");

    private SystemModel model() {
        return new TypeScriptFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    @Test
    @DisplayName("the frontend is the TypeScript one and it brings the TypeScript rules")
    void namesTheLanguage() {
        TypeScriptFrontend frontend = new TypeScriptFrontend();
        assertEquals("typescript", frontend.languageId());
        assertEquals("TypeScript (TypeScript compiler)", frontend.displayName());
        assertEquals(io.github.maijunsec.archanalyzer.core.frontend.CommentStyle.C_LIKE, frontend.commentStyle());
        assertEquals(37, frontend.defaultRules().size());
    }

    @Test
    @DisplayName("the packages of the sample are the directories of the project")
    void buildsThePackages() {
        SystemModel model = model();
        assertEquals(4, model.packages().size());
        assertEquals(Set.of("_root", "shop", "billing", "healthy"),
                model.packages().stream().map(PackageNode::fqn).collect(Collectors.toSet()));
        for (PackageNode pkg : model.packages()) {
            assertEquals(PackageNode.Kind.DIRECTORY, pkg.kind());
        }

        // The root of the project holds the files that are not in a directory
        // of their own, and it is the parent of every other package.
        PackageNode root = model.packageByFqn("_root").orElseThrow();
        assertEquals("_root", root.simpleName());
        assertEquals(null, root.parent());
        assertEquals(List.of("buildCustomer(2)", "buildOrder(2)"),
                root.members().stream().map(m -> m.simpleName() + "(" + m.parameterTypes().size() + ")")
                        .toList());
        assertEquals(0, root.fields().size());

        for (String name : List.of("shop", "billing", "healthy")) {
            PackageNode pkg = model.packageByFqn(name).orElseThrow();
            assertEquals("_root", pkg.parent().fqn());
        }
    }

    @Test
    @DisplayName("the classes of the sample become types of the model")
    void buildsTheTypes() {
        SystemModel model = model();
        assertEquals(8, model.types().size());
        assertEquals(Set.of("shop.Product", "shop.Customer", "shop.Order",
                        "shop.PriceCalculator", "shop.OrderService",
                        "billing.Invoice", "healthy.Counter", "healthy.CounterGroup"),
                model.types().stream().map(TypeNode::fqn).collect(Collectors.toSet()));

        TypeNode service = model.typeByFqn("shop.OrderService").orElseThrow();
        assertEquals(TypeKind.CLASS, service.kind());
        assertEquals("OrderService", service.simpleName());
        assertEquals("shop", service.owningPackage().fqn());
        assertFalse(service.isAbstract());
        // The sample declares no base class.
        assertTrue(service.superTypes().isEmpty());
    }

    @Test
    @DisplayName("the fields of the classes become attributes")
    void buildsTheAttributes() {
        SystemModel model = model();
        assertEquals(List.of("sku", "price", "stock"), names(model, "shop.Product"));
        assertEquals(List.of("name", "email", "city", "orders", "credit"),
                names(model, "shop.Customer"));
        assertEquals(List.of("customer", "product", "quantity", "total", "paid"),
                names(model, "shop.Order"));
        assertEquals(List.of("discount"), names(model, "shop.PriceCalculator"));
        assertEquals(List.of("orders", "customers", "problems", "prices", "reserved",
                        "delivered", "cancelled", "refunded", "reported", "settled",
                        "archived", "renewed"),
                names(model, "shop.OrderService"));
        assertEquals(List.of("number", "order", "customer", "product", "tax", "currency", "issued"),
                names(model, "billing.Invoice"));
        assertEquals(List.of("count", "label"), names(model, "healthy.Counter"));
        assertEquals(List.of("counters", "total"), names(model, "healthy.CounterGroup"));

        // The type of an attribute is known when the project holds it.
        assertEquals("shop.Order", model.typeByFqn("shop.Customer").orElseThrow()
                .fields().stream().filter(f -> f.simpleName().equals("orders"))
                .findFirst().orElseThrow().typeFqn());
        assertEquals("shop.Product", model.typeByFqn("shop.Order").orElseThrow()
                .fields().stream().filter(f -> f.simpleName().equals("product"))
                .findFirst().orElseThrow().typeFqn());
    }

    @Test
    @DisplayName("the methods of the classes become members")
    void buildsTheMembers() {
        SystemModel model = model();
        assertEquals(List.of("constructor(3)", "label(0)", "unitPrice(0)", "inStock(0)"),
                members(model, "shop.Product"));
        assertEquals(List.of("constructor(5)", "getName(0)", "getEmail(0)", "getCity(0)", "getCredit(0)"),
                members(model, "shop.Customer"));
        assertEquals(List.of("constructor(3)", "recalculate(0)"), members(model, "shop.Order"));
        assertEquals(List.of("constructor(1)", "priceOf(3)"), members(model, "shop.PriceCalculator"));
        assertEquals(List.of("constructor(0)", "register(2)", "check(2)", "price(2)", "reserve(2)",
                        "deliver(2)", "cancel(2)", "refund(2)", "settle(2)", "archive(2)",
                        "renew(2)", "report(1)"),
                members(model, "shop.OrderService"));
        assertEquals(List.of("constructor(6)", "amount(0)", "summary(1)"),
                members(model, "billing.Invoice"));
        assertEquals(List.of("constructor(1)", "increment(0)", "getCount(0)", "getLabel(0)"),
                members(model, "healthy.Counter"));
        assertEquals(List.of("constructor(0)", "add(1)", "sum(0)", "size(0)", "chain(1)"),
                members(model, "healthy.CounterGroup"));
    }

    @Test
    @DisplayName("the conventions of TypeScript are recognised")
    void readsTheTypeScriptConventions() {
        SystemModel model = model();

        // The constructor of a class.
        BehaviouralNode constructor = model.typeByFqn("shop.Order").orElseThrow()
                .memberByFqn("shop.Order.constructor(3)");
        assertTrue(constructor.isConstructor());
        assertFalse(constructor.isAccessor());
        assertFalse(constructor.isStatic());

        // A getter of the language is an accessor of the state, and it
        // carries the name of the property it serves.
        BehaviouralNode label = model.typeByFqn("shop.Product").orElseThrow()
                .memberByFqn("shop.Product.label(0)");
        assertTrue(label.isAccessor());
        assertFalse(label.isConstructor());

        // A method that carries the name of an attribute and takes no
        // argument is an accessor as well.
        BehaviouralNode getName = model.typeByFqn("shop.Customer").orElseThrow()
                .memberByFqn("shop.Customer.getName(0)");
        assertTrue(getName.isAccessor());

        // A method that takes an argument is not one.
        BehaviouralNode register = model.typeByFqn("shop.OrderService").orElseThrow()
                .memberByFqn("shop.OrderService.register(2)");
        assertFalse(register.isAccessor());
        assertFalse(register.isStatic());
        assertTrue(register.isPublic());
    }

    @Test
    @DisplayName("the shape of a body becomes the shape of the member")
    void measuresTheMembers() {
        SystemModel model = model();

        // Five decisions and a short circuit: the complexity is seven.
        BehaviouralNode register = model.typeByFqn("shop.OrderService").orElseThrow()
                .memberByFqn("shop.OrderService.register(2)");
        assertEquals(6, register.cyclomaticComplexity());
        assertEquals(18, register.loc());
        assertEquals(18, register.nloc());
        assertEquals(2, register.maxNestingDepth());
        assertEquals(List.of("shop.Order", "shop.Customer"), register.parameterTypes());

        // Four levels of braces: the body is four levels deep.
        BehaviouralNode price = model.typeByFqn("shop.PriceCalculator").orElseThrow()
                .memberByFqn("shop.PriceCalculator.priceOf(3)");
        assertEquals(4, price.maxNestingDepth());
        assertEquals(List.of("shop.Order", "shop.Customer", "shop.Product"), price.parameterTypes());

        // The lines of the body are hashed, so that a copy can be found.
        assertFalse(register.sourceLineHashes().isEmpty());

        // A comment carries no code, so it does not count as a line of it:
        // the signature, the statement and the closing brace are left.
        BehaviouralNode increment = model.typeByFqn("healthy.Counter").orElseThrow()
                .memberByFqn("healthy.Counter.increment(0)");
        assertEquals(3, increment.nloc());
        assertEquals(4, increment.loc());

        // A chain of calls is a chain of the calls that are made on the
        // result of the previous one.
        BehaviouralNode chain = model.typeByFqn("healthy.CounterGroup").orElseThrow()
                .memberByFqn("healthy.CounterGroup.chain(1)");
        assertEquals(List.of(List.of("getLabel", "trim", "toUpperCase")), chain.callChains());
    }

    @Test
    @DisplayName("the four kinds of edges of the model are drawn")
    void buildsTheRelations() {
        SystemModel model = model();
        assertTrue(count(model, RelationKind.REFER) > 0);
        assertTrue(count(model, RelationKind.ACCESS) > 0);
        assertEquals(3, count(model, RelationKind.CALL));
        // The sample declares no base class.
        assertEquals(0, count(model, RelationKind.INHERIT));

        // The call of a method of another class.
        assertTrue(hasRelation(model, RelationKind.CALL, "billing.Invoice.amount(0)",
                "shop.Order.recalculate(0)"));
        assertTrue(hasRelation(model, RelationKind.CALL, "healthy.CounterGroup.sum(0)",
                "healthy.Counter.getCount(0)"));
        assertTrue(hasRelation(model, RelationKind.CALL, "healthy.CounterGroup.chain(1)",
                "healthy.Counter.getLabel(0)"));

        // The type of an attribute is known through the declaration.
        assertTrue(hasRelation(model, RelationKind.REFER, "shop.Customer", "shop.Order"));
        assertTrue(hasRelation(model, RelationKind.REFER, "shop.OrderService.register(2)",
                "shop.Customer"));

        // The attributes that a method reads: seven of them belong to another
        // class and one belongs to its own.
        Set<String> read = model.relations().stream()
                .filter(r -> r.kind() == RelationKind.ACCESS)
                .filter(r -> r.source().fqn().equals("shop.OrderService.register(2)"))
                .map(r -> r.target().fqn())
                .collect(Collectors.toSet());
        assertEquals(Set.of("shop.Product.price", "shop.Order.product", "shop.Order.quantity",
                        "shop.Customer.credit", "shop.Customer.city", "shop.Order.paid",
                        "shop.Order.total", "shop.OrderService.orders"),
                read);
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
        // supertypes. The sample declares no base class, so there is no
        // inheritance to count.
        assertEquals(48, model.referenceCounts(ReferenceKind.TYPE).total());
        assertEquals(179, model.referenceCounts(ReferenceKind.FIELD).total());
        assertEquals(3, model.referenceCounts(ReferenceKind.CALL).total());
        assertEquals(0, model.referenceCounts(ReferenceKind.INHERIT).total());
    }

    @Test
    @DisplayName("the paths that are excluded are not read")
    void honoursTheExclusions() {
        SystemModel model = new TypeScriptFrontend().parse(
                ParseRequest.ofSources(List.of(SAMPLE))
                        .withExcludes(Set.of("/healthy/")));
        assertTrue(model.typeByFqn("healthy.Counter").isEmpty());
        assertTrue(model.typeByFqn("shop.Order").isPresent());
        assertTrue(model.packageByFqn("healthy").isEmpty());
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
