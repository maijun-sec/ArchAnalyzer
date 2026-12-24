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

package io.github.maijunsec.archanalyzer.kotlin;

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
import io.github.maijunsec.archanalyzer.core.model.UnresolvedReference;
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
 * End to end test of the Kotlin frontend.
 *
 * <p>The expected numbers are the ones of the sample of the test resources:
 * eight directories, forty three types and the members that they declare.
 * The sample carries the shapes that Kotlin has and the other languages do
 * not have: a data class, a sealed class, an object, a companion object, a
 * top level function and property, an extension function, an interface and a
 * hierarchy.
 */
class KotlinFrontendTest {

    private static final Path SAMPLE = Path.of("src", "test", "resources", "sample");

    /** The model of the sample. Reading it again and again is expensive. */
    private static SystemModel model;

    private static synchronized SystemModel model() {
        if (model == null) {
            model = new KotlinFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
        }
        return model;
    }

    @Test
    @DisplayName("the frontend is the Kotlin one and it brings the Kotlin rules")
    void namesTheLanguage() {
        KotlinFrontend frontend = new KotlinFrontend();
        assertEquals("kotlin", frontend.languageId());
        assertEquals("Kotlin (Kotlin compiler)", frontend.displayName());
        assertEquals(CommentStyle.C_LIKE, frontend.commentStyle());
        assertEquals(36, frontend.defaultRules().size());
    }

    @Test
    @DisplayName("the packages of the sample are the directories of the project")
    void buildsThePackages() {
        SystemModel model = model();
        assertEquals(8, model.packages().size());
        assertEquals(Set.of("_root", "api", "billing", "core", "gateway", "healthy", "plugin", "shop"),
                model.packages().stream().map(PackageNode::fqn).collect(Collectors.toSet()));
        for (PackageNode pkg : model.packages()) {
            assertEquals(PackageNode.Kind.DIRECTORY, pkg.kind());
        }

        // The root of the project holds the files that are not in a directory
        // of their own, and it is the parent of every other package.
        PackageNode root = model.packageByFqn("_root").orElseThrow();
        assertEquals("_root", root.simpleName());
        assertNull(root.parent());
        assertEquals(List.of("describe(0)", "greeting(1)"),
                root.members().stream().map(m -> m.simpleName() + "(" + m.parameterTypes().size() + ")")
                        .sorted().toList());
        assertEquals(1, root.fields().size());
        assertEquals("applicationVersion", root.fields().get(0).simpleName());

        for (String name : List.of("api", "billing", "core", "gateway", "healthy", "plugin", "shop")) {
            PackageNode pkg = model.packageByFqn(name).orElseThrow();
            assertEquals("_root", pkg.parent().fqn());
        }
    }

    @Test
    @DisplayName("the types of the sample become types of the model")
    void buildsTheTypes() {
        SystemModel model = model();
        assertEquals(43, model.types().size());
        assertEquals(Set.of("api.Api", "_root.Notification", "_root.Notification.Email",
                        "_root.Notification.Sms", "_root.Notifier", "_root.Archive", "_root.Registry",
                        "_root.EmailNotifier", "_root.Application", "_root.Application.Companion",
                        "billing.InvoiceService", "core.Core", "gateway.Gateway",
                        "healthy.Counter", "healthy.Counters", "plugin.Plugin",
                        "shop.Level1", "shop.Level2", "shop.Level3", "shop.Level4", "shop.Level5",
                        "shop.Level6", "shop.Level7", "shop.Level8", "shop.Base", "shop.Refused",
                        "shop.Repeater", "shop.Customer", "shop.Order", "shop.Product", "shop.Line",
                        "shop.Cart", "shop.Address", "shop.Payment", "shop.Shipment", "shop.Discount",
                        "shop.Coupon", "shop.Pricing", "shop.Receipt", "shop.OrderService",
                        "shop.OrderFacade", "shop.Reporting", "shop.Checkout"),
                model.types().stream().map(TypeNode::fqn).collect(Collectors.toSet()));

        // A data class carries data and nothing else: it is a record.
        assertEquals(TypeKind.RECORD, model.typeByFqn("shop.Customer").orElseThrow().kind());
        assertEquals(TypeKind.RECORD, model.typeByFqn("shop.Order").orElseThrow().kind());
        // An interface is an interface, and it is abstract.
        TypeNode notifier = model.typeByFqn("_root.Notifier").orElseThrow();
        assertEquals(TypeKind.INTERFACE, notifier.kind());
        assertTrue(notifier.isAbstract());
        // A sealed class and an object are classes.
        assertEquals(TypeKind.CLASS, model.typeByFqn("_root.Notification").orElseThrow().kind());
        assertEquals(TypeKind.CLASS, model.typeByFqn("_root.Registry").orElseThrow().kind());
        assertEquals(TypeKind.CLASS, model.typeByFqn("_root.Application.Companion").orElseThrow().kind());

        TypeNode service = model.typeByFqn("shop.OrderService").orElseThrow();
        assertEquals(TypeKind.CLASS, service.kind());
        assertEquals("OrderService", service.simpleName());
        assertEquals("shop", service.owningPackage().fqn());
        assertFalse(service.isAbstract());
        assertTrue(service.superTypes().isEmpty());
    }

    @Test
    @DisplayName("the properties of the classes become attributes")
    void buildsTheAttributes() {
        SystemModel model = model();
        assertEquals(List.of("id", "name", "email", "phone"), names(model, "shop.Customer"));
        assertEquals(List.of("id", "customer", "total", "date"), names(model, "shop.Order"));
        assertEquals(List.of("owner", "lines"), names(model, "shop.Cart"));
        assertEquals(List.of("count"), names(model, "healthy.Counter"));
        assertEquals(List.of("orders", "customers", "problems", "prices", "reserved",
                        "delivered", "cancelled", "refunded", "settled"),
                names(model, "shop.OrderService"));
        assertEquals(List.of("address", "subject"), names(model, "_root.Notification.Email"));

        // The type of an attribute is known when the project holds it.
        assertEquals("shop.Customer", typeOf(model, "shop.Order", "customer"));
        assertEquals("shop.OrderService", typeOf(model, "api.Api", "service"));
        assertEquals("_root.Registry", typeOf(model, "_root.Application", "registry"));
        // A collection names the type of what it holds, and that is the type
        // the project depends on.
        assertEquals("shop.Line", typeOf(model, "shop.Cart", "lines"));
        assertEquals("healthy.Counter", typeOf(model, "healthy.Counters", "first"));
        // A type of the standard library is not a type of the project.
        assertNull(typeOf(model, "shop.Customer", "id"));
    }

    @Test
    @DisplayName("the members of the classes become members")
    void buildsTheMembers() {
        SystemModel model = model();
        assertEquals(List.of("Customer(4)", "getId(0)", "getName(0)", "getEmail(0)", "getPhone(0)"),
                members(model, "shop.Customer"));
        assertEquals(List.of("Order(4)", "getId(0)", "getCustomer(0)", "getTotal(0)", "getDate(0)"),
                members(model, "shop.Order"));
        assertEquals(List.of("Line(3)", "getSku(0)", "getQuantity(0)", "getPrice(0)"),
                members(model, "shop.Line"));
        assertEquals(List.of("Counter(1)", "getCount(0)", "setCount(1)", "increment(0)", "value(0)"),
                members(model, "healthy.Counter"));
        assertEquals(List.of("Counters(2)", "getFirst(0)", "getSecond(0)", "total(0)"),
                members(model, "healthy.Counters"));
        // The compiler writes a getter and a setter for the property that
        // the body of the class holds, "private var started: Boolean = false",
        // the same way it writes them for a component of the constructor.
        assertEquals(List.of("Application(3)", "getRegistry(0)", "getApi(0)", "getCore(0)",
                        "getStarted(0)", "setStarted(1)", "start(0)", "greet(1)", "place(2)"),
                members(model, "_root.Application"));
        assertEquals(List.of("create(0)", "of(1)", "name(0)"),
                members(model, "_root.Application.Companion"));
        // The compiler writes the getter of "private val entries" as well.
        assertEquals(List.of("getEntries(0)", "register(2)", "lookup(1)"), members(model, "_root.Registry"));
        // The nine properties of the body of the class get the nine getters
        // and the five setters that the compiler writes for them, so the
        // class holds its seventeen methods, its constructor and its
        // fourteen accessors.
        assertEquals(32, model.typeByFqn("shop.OrderService").orElseThrow().members().size());
        // The compiler writes a constructor for a class that declares none,
        // and the model holds it.
        assertEquals(List.of("Level1(0)"), members(model, "shop.Level1"));
    }

    @Test
    @DisplayName("the conventions of Kotlin are recognised")
    void readsTheKotlinConventions() {
        SystemModel model = model();

        // The constructor of a class.
        BehaviouralNode constructor = model.typeByFqn("shop.Order").orElseThrow()
                .memberByFqn("shop.Order.Order(4)");
        assertTrue(constructor.isConstructor());
        assertFalse(constructor.isAccessor());
        assertFalse(constructor.isStatic());
        assertTrue(constructor.isPublic());

        // The compiler writes an accessor for every component of the primary
        // constructor: a getter for a val and a setter for a var.
        assertTrue(model.typeByFqn("shop.Customer").orElseThrow()
                .memberByFqn("shop.Customer.getId(0)").isAccessor());
        assertTrue(model.typeByFqn("healthy.Counter").orElseThrow()
                .memberByFqn("healthy.Counter.getCount(0)").isAccessor());
        assertTrue(model.typeByFqn("healthy.Counter").orElseThrow()
                .memberByFqn("healthy.Counter.setCount(1)").isAccessor());
        // A function that does something else is not an accessor.
        assertFalse(model.typeByFqn("healthy.Counter").orElseThrow()
                .memberByFqn("healthy.Counter.increment(0)").isAccessor());

        // The members of a companion object belong to the object itself.
        BehaviouralNode create = model.typeByFqn("_root.Application.Companion").orElseThrow()
                .memberByFqn("_root.Application.Companion.create(0)");
        assertTrue(create.isStatic());
        assertFalse(create.isConstructor());

        // A member of an ordinary class is not static.
        BehaviouralNode register = model.typeByFqn("shop.OrderService").orElseThrow()
                .memberByFqn("shop.OrderService.register(2)");
        assertFalse(register.isStatic());
        assertTrue(register.isPublic());

        // An internal constructor is not visible outside of its module.
        assertFalse(model.typeByFqn("_root.Application").orElseThrow()
                .memberByFqn("_root.Application.Application(3)").isPublic());

        // The constructor the compiler writes for a class that declares none
        // is a constructor of the model.
        BehaviouralNode implicit = model.typeByFqn("shop.Level1").orElseThrow()
                .memberByFqn("shop.Level1.Level1(0)");
        assertTrue(implicit.isConstructor());
        assertTrue(implicit.isPublic());
    }

    @Test
    @DisplayName("the shape of a body becomes the shape of the member")
    void measuresTheMembers() {
        SystemModel model = model();

        // Four decisions and a branch: the complexity is five.
        BehaviouralNode register = model.typeByFqn("shop.OrderService").orElseThrow()
                .memberByFqn("shop.OrderService.register(2)");
        assertEquals(5, register.cyclomaticComplexity());
        assertEquals(17, register.loc());
        assertEquals(17, register.nloc());
        assertEquals(2, register.maxNestingDepth());
        assertEquals(List.of("shop.Order", "shop.Customer"), register.parameterTypes());

        // Four levels of braces: the body is four levels deep.
        BehaviouralNode deep = model.typeByFqn("shop.OrderService").orElseThrow()
                .memberByFqn("shop.OrderService.deep(3)");
        assertEquals(4, deep.maxNestingDepth());
        assertEquals(5, deep.cyclomaticComplexity());

        // A when with twenty two branches: the complexity follows them.
        assertEquals(24, model.typeByFqn("shop.OrderService").orElseThrow()
                .memberByFqn("shop.OrderService.classify(1)").cyclomaticComplexity());

        // A body that is long on purpose.
        assertEquals(94, model.typeByFqn("shop.OrderService").orElseThrow()
                .memberByFqn("shop.OrderService.fullReport(4)").loc());

        // A loop is one decision and one level of nesting.
        BehaviouralNode total = model.typeByFqn("shop.Cart").orElseThrow()
                .memberByFqn("shop.Cart.total(0)");
        assertEquals(2, total.cyclomaticComplexity());
        assertEquals(1, total.maxNestingDepth());

        // The lines of the body are hashed, so that a copy can be found.
        assertFalse(register.sourceLineHashes().isEmpty());

        // A chain of calls is a chain of the calls that are made on the
        // result of the previous one.
        BehaviouralNode receipt = model.typeByFqn("shop.OrderService").orElseThrow()
                .memberByFqn("shop.OrderService.receipt(3)");
        assertEquals(List.of(List.of("shop.Receipt.Receipt", "shop.Receipt.withCustomer",
                        "shop.Receipt.withTotal", "shop.Receipt.withNote",
                        "shop.Receipt.withStamp", "shop.Receipt.rendered")),
                receipt.callChains());
        assertTrue(receipt.calledMethods().contains("shop.Receipt.withCustomer(1)"));
    }

    @Test
    @DisplayName("the four kinds of edges of the model are drawn")
    void buildsTheRelations() {
        SystemModel model = model();
        assertEquals(317, model.relations().size());
        assertEquals(148, count(model, RelationKind.ACCESS));
        // The call that builds the plugin of the core is one more: the
        // initialiser of a property runs while the object is built, and it
        // is read as such.
        assertEquals(34, count(model, RelationKind.CALL));
        assertEquals(123, count(model, RelationKind.REFER));
        assertEquals(12, count(model, RelationKind.INHERIT));
        // The sample declares one global variable and no member of a type
        // reads it, so no edge of the new kind is drawn.
        assertEquals(0, count(model, RelationKind.GLOBAL_ACCESS));

        // A class that extends another one.
        assertTrue(hasRelation(model, RelationKind.INHERIT, "shop.Level2", "shop.Level1"));
        assertTrue(hasRelation(model, RelationKind.INHERIT, "shop.Level8", "shop.Level7"));
        // A class that implements an interface.
        assertTrue(hasRelation(model, RelationKind.INHERIT, "_root.EmailNotifier", "_root.Notifier"));
        // A class that extends a sealed class.
        assertTrue(hasRelation(model, RelationKind.INHERIT, "_root.Notification.Email",
                "_root.Notification"));

        // The call of a method of another class.
        assertTrue(hasRelation(model, RelationKind.CALL, "api.Api.place(2)",
                "shop.OrderService.register(2)"));
        assertTrue(hasRelation(model, RelationKind.CALL, "healthy.Counters.total(0)",
                "healthy.Counter.value(0)"));
        // The call of a constructor reaches the constructor of the model.
        assertTrue(hasRelation(model, RelationKind.CALL, "_root.Application.Companion.create(0)",
                "_root.Application.Application(3)"));

        // The type of a parameter is known through the declaration.
        assertTrue(hasRelation(model, RelationKind.REFER, "api.Api.place(2)", "shop.Order"));
        assertTrue(hasRelation(model, RelationKind.REFER, "core.Core", "plugin.Plugin"));

        // The attributes that a method reads: twelve of them, and all of them
        // belong to another class.
        Set<String> read = model.relations().stream()
                .filter(r -> r.kind() == RelationKind.ACCESS)
                .filter(r -> r.source().fqn().equals("shop.OrderService.inspect(3)"))
                .map(r -> r.target().fqn())
                .collect(Collectors.toSet());
        assertEquals(Set.of("shop.Order.id", "shop.Order.total", "shop.Order.date",
                        "shop.Order.customer", "shop.Customer.id", "shop.Customer.name",
                        "shop.Customer.email", "shop.Customer.phone", "shop.Product.sku",
                        "shop.Product.name", "shop.Product.stock", "shop.Product.price"),
                read);

        // A property of another class is reached through its accessor.
        assertTrue(hasRelation(model, RelationKind.ACCESS, "healthy.Counter.increment(0)",
                "healthy.Counter.count"));
    }

    @Test
    @DisplayName("the completeness of the model is reported")
    void countsTheReferences() {
        SystemModel model = model();
        // Every type of the project was found, and so was every attribute
        // that the bodies of the project reach.
        assertEquals(106, model.referenceCounts(ReferenceKind.TYPE).total());
        assertEquals(106, model.referenceCounts(ReferenceKind.TYPE).resolved());
        assertEquals(272, model.referenceCounts(ReferenceKind.FIELD).total());
        assertEquals(272, model.referenceCounts(ReferenceKind.FIELD).resolved());
        assertEquals(12, model.referenceCounts(ReferenceKind.INHERIT).total());
        assertEquals(12, model.referenceCounts(ReferenceKind.INHERIT).resolved());
        // Every call was found: the five calls that reach the constructor
        // the compiler writes for a class that declares none reach a member
        // of the model.
        assertEquals(40, model.referenceCounts(ReferenceKind.CALL).total());
        assertEquals(40, model.referenceCounts(ReferenceKind.CALL).resolved());
        assertEquals(0, model.referenceCounts(ReferenceKind.CALL).unresolved());
        // The global variable of the sample is read by nobody.
        assertEquals(0, model.referenceCounts(ReferenceKind.GLOBAL).total());
        assertEquals(0, model.referenceCounts(ReferenceKind.GLOBAL).resolved());
        assertEquals(0, model.referenceCounts(ReferenceKind.GLOBAL).unresolved());

        assertEquals(430, model.totalReferences());
        assertEquals(0, model.unresolvedReferences());
        assertEquals(1.0, model.resolutionRatio(), 1e-9);
    }

    @Test
    @DisplayName("every reference of the sample was found")
    void findsEveryReference() {
        SystemModel model = model();
        // The model holds every reference of the sample, so the list of the
        // references that were not found is empty.
        List<UnresolvedReference> samples = model.unresolvedSamples();
        assertEquals(0, samples.size());
        assertEquals(0, model.unresolvedReferences());
    }

    @Test
    @DisplayName("the paths that are excluded are not read")
    void honoursTheExclusions() {
        SystemModel model = new KotlinFrontend().parse(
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

    private static String typeOf(SystemModel model, String typeFqn, String fieldName) {
        return model.typeByFqn(typeFqn).orElseThrow().fields().stream()
                .filter(field -> field.simpleName().equals(fieldName))
                .findFirst().orElseThrow().typeFqn();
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
