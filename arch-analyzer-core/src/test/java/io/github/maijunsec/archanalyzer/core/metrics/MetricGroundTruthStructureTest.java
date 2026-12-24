package io.github.maijunsec.archanalyzer.core.metrics;

import io.github.maijunsec.archanalyzer.core.model.BehaviouralNode;
import io.github.maijunsec.archanalyzer.core.model.PackageNode;
import io.github.maijunsec.archanalyzer.core.model.Relation;
import io.github.maijunsec.archanalyzer.core.model.RelationKind;
import io.github.maijunsec.archanalyzer.core.model.StructuralNode;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeKind;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import io.github.maijunsec.archanalyzer.core.model.Visibility;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static io.github.maijunsec.archanalyzer.core.metrics.MetricGroundTruthTest.assertMetric;

/**
 * The ground truth of the measures of the structure: the inheritance, the
 * packages, the system, the global data and the duplicated code.
 *
 * <p>Every expectation of this class is counted by hand from the
 * definitions of the measures, and not read from the output of the tool.
 * The models are written out in the comments of the methods, so that the
 * numbers can be checked with a pencil.
 *
 * <p>See {@link MetricGroundTruthTest} for the size, the shape, the cohesion
 * and the coupling.
 */
class MetricGroundTruthStructureTest {

    // ---- the inheritance -----------------------------------------------------

    /**
     * The inheritance family, on a tree of three classes and a pair of a
     * contract and its implementation.
     *
     * <pre>
     *   class Base { int bf1; void b1() {} void b2() {} }
     *   class Mid  extends Base {
     *     void b1() {}            // replaces the operation of the base
     *     void m2() { read bf1; call Base.b1(); }
     *   }
     *   class Leaf extends Mid { int lf1; void l1() { read lf1; } }
     *
     *   interface Iface { int if1; void i1(); }
     *   class Impl implements Iface {
     *     void i1() {}            // keeps the promise of the contract
     *     void i2() {}            // an operation of its own
     *   }
     * </pre>
     *
     * <p>The tree of the classes is three deep, so the depth of the leaf is
     * three and the height of the base is two. The contract stands outside
     * that tree: a class that keeps a promise inherits nothing from it, so
     * the depth of the implementation is one and its ancestors are none.
     * The inherited attributes follow the same rule: the attribute of the
     * interface is not an attribute that the implementation inherits.
     */
    static void assertInheritance(Set<String> covered) {
        SystemModel model = new SystemModel("inheritance");
        PackageNode pkg = new PackageNode("p", "p", PackageNode.Kind.PACKAGE,
                null, "p.java", 1, 100);
        model.addPackage(pkg);

        TypeNode base = new TypeNode("p.Base", "Base", TypeKind.CLASS, true,
                pkg, "Base.java", 1, 100);
        TypeNode mid = new TypeNode("p.Mid", "Mid", TypeKind.CLASS, false,
                pkg, "Mid.java", 1, 100);
        TypeNode leaf = new TypeNode("p.Leaf", "Leaf", TypeKind.CLASS, false,
                pkg, "Leaf.java", 1, 100);
        TypeNode contract = new TypeNode("p.Iface", "Iface", TypeKind.INTERFACE, true,
                pkg, "Iface.java", 1, 100);
        TypeNode impl = new TypeNode("p.Impl", "Impl", TypeKind.CLASS, false,
                pkg, "Impl.java", 1, 100);
        for (TypeNode type : new TypeNode[]{base, mid, leaf, contract, impl}) {
            model.addType(type);
            pkg.addType(type);
        }

        mid.addSuperType(base);
        base.addSubType(mid);
        leaf.addSuperType(mid);
        mid.addSubType(leaf);
        impl.addSuperType(contract);
        contract.addSubType(impl);
        model.addRelation(new Relation(RelationKind.INHERIT, mid, base));
        model.addRelation(new Relation(RelationKind.INHERIT, leaf, mid));
        model.addRelation(new Relation(RelationKind.INHERIT, impl, contract));

        StructuralNode bf1 = new StructuralNode("p.Base.bf1", "bf1", base, pkg,
                "Base.java", 1, 1, false);
        bf1.setVisibility(Visibility.PUBLIC);
        base.addField(bf1);
        StructuralNode lf1 = new StructuralNode("p.Leaf.lf1", "lf1", leaf, pkg,
                "Leaf.java", 1, 1, false);
        lf1.setVisibility(Visibility.PUBLIC);
        leaf.addField(lf1);
        StructuralNode if1 = new StructuralNode("p.Iface.if1", "if1", contract, pkg,
                "Iface.java", 1, 1, false);
        if1.setVisibility(Visibility.PUBLIC);
        contract.addField(if1);

        member(base, "b1", 0);
        member(base, "b2", 0);
        BehaviouralNode midB1 = member(mid, "b1", 0);
        BehaviouralNode midM2 = member(mid, "m2", 0);
        BehaviouralNode leafL1 = member(leaf, "l1", 0);
        member(contract, "i1", 0);
        member(impl, "i1", 0);
        member(impl, "i2", 0);

        midM2.addDataAccess("p.Base", "bf1", true);
        midM2.addCall("p.Base.b1(0)", "p.Base");
        leafL1.addDataAccess("p.Leaf", "lf1", true);

        MetricContext context = new MetricContext(model);

        assertMetric(context, covered, "DIT", base, 1);
        assertMetric(context, covered, "DIT", mid, 2);
        assertMetric(context, covered, "DIT", leaf, 3);
        assertMetric(context, covered, "DIT", contract, 1);
        assertMetric(context, covered, "DIT", impl, 1);

        assertMetric(context, covered, "ANCESTORS", base, 0);
        assertMetric(context, covered, "ANCESTORS", mid, 1);
        assertMetric(context, covered, "ANCESTORS", leaf, 2);
        assertMetric(context, covered, "ANCESTORS", contract, 0);
        assertMetric(context, covered, "ANCESTORS", impl, 0);

        assertMetric(context, covered, "NDD", base, 1);
        assertMetric(context, covered, "NDD", mid, 1);
        assertMetric(context, covered, "NDD", leaf, 0);
        assertMetric(context, covered, "NDD", contract, 0);
        assertMetric(context, covered, "NDD", impl, 0);

        assertMetric(context, covered, "HIT", base, 2);
        assertMetric(context, covered, "HIT", mid, 1);
        assertMetric(context, covered, "HIT", leaf, 0);
        assertMetric(context, covered, "HIT", contract, 0);
        assertMetric(context, covered, "HIT", impl, 0);

        assertMetric(context, covered, "NOI", base, 0);
        assertMetric(context, covered, "NOI", mid, 2);
        assertMetric(context, covered, "NOI", leaf, 3);
        assertMetric(context, covered, "NOI", contract, 0);
        assertMetric(context, covered, "NOI", impl, 1);

        assertMetric(context, covered, "NOO", base, 0);
        assertMetric(context, covered, "NOO", mid, 1);
        assertMetric(context, covered, "NOO", leaf, 0);
        assertMetric(context, covered, "NOO", contract, 0);
        assertMetric(context, covered, "NOO", impl, 1);

        assertMetric(context, covered, "NOO_SUPERCLASS", base, 0);
        assertMetric(context, covered, "NOO_SUPERCLASS", mid, 1);
        assertMetric(context, covered, "NOO_SUPERCLASS", leaf, 0);
        assertMetric(context, covered, "NOO_SUPERCLASS", contract, 0);
        assertMetric(context, covered, "NOO_SUPERCLASS", impl, 0);

        assertMetric(context, covered, "NNEW", base, 2);
        // The base of the tree is an abstract class and the contract is an
        // interface, so the middle class and the implementation fulfil one
        // contract each; the leaf fulfils none, because the middle class is
        // not an abstraction.
        assertMetric(context, covered, "NIF", base, 0);
        assertMetric(context, covered, "NIF", mid, 1);
        assertMetric(context, covered, "NIF", leaf, 0);
        assertMetric(context, covered, "NIF", contract, 0);
        assertMetric(context, covered, "NIF", impl, 1);
        assertMetric(context, covered, "NNEW", mid, 1);
        assertMetric(context, covered, "NNEW", leaf, 1);
        assertMetric(context, covered, "NNEW", contract, 1);
        assertMetric(context, covered, "NNEW", impl, 1);

        assertMetric(context, covered, "INHERITED_FIELDS", base, 0);
        assertMetric(context, covered, "INHERITED_FIELDS", mid, 1);
        assertMetric(context, covered, "INHERITED_FIELDS", leaf, 1);
        assertMetric(context, covered, "INHERITED_FIELDS", contract, 0);
        assertMetric(context, covered, "INHERITED_FIELDS", impl, 0);

        assertMetric(context, covered, "INHERITED_USED", base, 0);
        assertMetric(context, covered, "INHERITED_USED", mid, 1);
        assertMetric(context, covered, "INHERITED_USED", leaf, 0);
        assertMetric(context, covered, "INHERITED_USED", contract, 0);
        assertMetric(context, covered, "INHERITED_USED", impl, 0);

        assertMetric(context, covered, "INHERITED_OPS_USED", base, 0);
        assertMetric(context, covered, "INHERITED_OPS_USED", mid, 2);
        assertMetric(context, covered, "INHERITED_OPS_USED", leaf, 0);
        assertMetric(context, covered, "INHERITED_OPS_USED", contract, 0);
        assertMetric(context, covered, "INHERITED_OPS_USED", impl, 1);
        // The members a type can inherit are the attributes and the
        // operations of its parent classes: the middle inherits the field
        // and the two operations of the base, the leaf inherits that field,
        // the two operations of the base and the two operations of the
        // middle, the operation that the two of them share counted once.
        // The middle reads the field of the base and replaces one of its
        // two operations, so only the other one is refused; the leaf uses
        // none of them, so all the four are refused.
        assertMetric(context, covered, "INHERITED_MEMBERS", base, 0);
        assertMetric(context, covered, "INHERITED_MEMBERS", mid, 3);
        assertMetric(context, covered, "INHERITED_MEMBERS", leaf, 4);
        assertMetric(context, covered, "INHERITED_MEMBERS", contract, 0);
        assertMetric(context, covered, "INHERITED_MEMBERS", impl, 0);

        assertMetric(context, covered, "INHERITED_REFUSED", base, 0);
        assertMetric(context, covered, "INHERITED_REFUSED", mid, 1);
        assertMetric(context, covered, "INHERITED_REFUSED", leaf, 4);
        assertMetric(context, covered, "INHERITED_REFUSED", contract, 0);
        assertMetric(context, covered, "INHERITED_REFUSED", impl, 0);

        // The package holds the five types: the average number of direct
        // descendants is two fifths, the average height of the trees that
        // are rooted in it is two thirds, and the share of the transitive
        // descendants is two fifths as well.
        assertMetric(context, covered, "AVG_NDD", pkg, 0.4);
        assertMetric(context, covered, "AVG_HIT", pkg, 2.0 / 3.0);
        assertMetric(context, covered, "DESCENDANT_RATIO", pkg, 0.4);

        assertNotUsed(midB1);
    }

    /**
     * The tree of the contracts: a contract that keeps to another contract
     * inherits nothing from it.
     *
     * <pre>
     *   interface Iface { int if1; void i1(); }
     *   interface Ext extends Iface { void i1(); }
     * </pre>
     *
     * <p>The two of them are contracts, so the edge between them is an edge
     * of the inheritance family and the depth of the extension is two. What
     * it does not carry is any member to inherit: a contract states what a
     * type has to do and not what it has, so the operations of the promise
     * are not members that the extension inherits. The criterion of the
     * refused bequest reads the share of the inherited members that are
     * neither used nor overridden, and a contract that inherits nothing has
     * no share to refuse - it is not a refused bequest.
     */
    static void assertContractTree(Set<String> covered) {
        SystemModel model = new SystemModel("contract-tree");
        PackageNode pkg = new PackageNode("p", "p", PackageNode.Kind.PACKAGE,
                null, "p.java", 1, 100);
        model.addPackage(pkg);

        TypeNode contract = new TypeNode("p.Iface", "Iface", TypeKind.INTERFACE, true,
                pkg, "Iface.java", 1, 100);
        TypeNode extended = new TypeNode("p.Ext", "Ext", TypeKind.INTERFACE, true,
                pkg, "Ext.java", 1, 100);
        for (TypeNode type : new TypeNode[]{contract, extended}) {
            model.addType(type);
            pkg.addType(type);
        }
        extended.addSuperType(contract);
        contract.addSubType(extended);
        model.addRelation(new Relation(RelationKind.INHERIT, extended, contract));

        StructuralNode if1 = new StructuralNode("p.Iface.if1", "if1", contract, pkg,
                "Iface.java", 1, 1, false);
        if1.setVisibility(Visibility.PUBLIC);
        contract.addField(if1);

        member(contract, "i1", 0);
        member(extended, "i1", 0);

        MetricContext context = new MetricContext(model);

        assertMetric(context, covered, "INHERITED_MEMBERS", contract, 0);
        assertMetric(context, covered, "INHERITED_MEMBERS", extended, 0);
        assertMetric(context, covered, "INHERITED_REFUSED", contract, 0);
        assertMetric(context, covered, "INHERITED_REFUSED", extended, 0);
    }

    private static void assertNotUsed(BehaviouralNode member) {
        // The member is kept in the model so that the reader of the test can
        // see that the overriding operation exists; it carries no value of
        // its own.
        assert member.owner() != null;
    }

    // ---- the packages and the system -----------------------------------------

    /**
     * The package family and the system family, on a project of three
     * packages.
     *
     * <pre>
     *   package app {           // two types, one of them abstract
     *     class A { void a1() { call lib.D.d1(); } }    // 10 lines, 4 code lines, complexity 3
     *     abstract class B { void b1() {} }             // 5 lines, 2 code lines, complexity 1
     *     void freeFn() {}                             // 4 lines, 2 code lines, complexity 1
     *   }
     *   package app.util {      // one type
     *     class C { void c1() { call lib.D.d1(); } }    // 7 lines, 3 code lines, complexity 2
     *   }
     *   package lib {           // one type
     *     class D { void d1() {} }                     // 3 lines, 1 code line, complexity 1
     *   }
     * </pre>
     *
     * <p>The package {@code app} depends on {@code lib} and nothing depends
     * on it, so its instability is one. The package {@code lib} depends on
     * nobody, so it is perfectly stable: its instability is zero, and the
     * two packages that depend on it are its afferent coupling. Half of the
     * types of {@code app} are abstract, so the distance of that package from
     * the main sequence is a half.
     */
    static void assertPackageAndSystem(Set<String> covered) {
        SystemModel model = new SystemModel("packages");
        PackageNode app = new PackageNode("app", "app", PackageNode.Kind.PACKAGE,
                null, "app.java", 1, 100);
        PackageNode appUtil = new PackageNode("app.util", "app.util",
                PackageNode.Kind.PACKAGE, app, "util.java", 1, 100);
        PackageNode lib = new PackageNode("lib", "lib", PackageNode.Kind.PACKAGE,
                null, "lib.java", 1, 100);
        model.addPackage(app);
        model.addPackage(appUtil);
        model.addPackage(lib);
        app.addChild(appUtil);

        TypeNode a = new TypeNode("app.A", "A", TypeKind.CLASS, false, app, "A.java", 1, 100);
        TypeNode b = new TypeNode("app.B", "B", TypeKind.CLASS, true, app, "B.java", 1, 100);
        TypeNode c = new TypeNode("app.util.C", "C", TypeKind.CLASS, false, appUtil, "C.java", 1, 100);
        TypeNode d = new TypeNode("lib.D", "D", TypeKind.CLASS, false, lib, "D.java", 1, 100);
        for (TypeNode type : new TypeNode[]{a, b, c, d}) {
            model.addType(type);
            type.owningPackage().addType(type);
        }

        BehaviouralNode a1 = member(a, "a1", 0, 3, 10, 4);
        member(b, "b1", 0, 1, 5, 2);
        BehaviouralNode c1 = member(c, "c1", 0, 2, 7, 3);
        BehaviouralNode d1 = member(d, "d1", 0, 1, 3, 1);
        BehaviouralNode freeFn = new BehaviouralNode("app.freeFn(0)", "freeFn", null,
                app, "app.java", 1, 5, 1, 4, 2, false, false, false);
        app.addMember(freeFn);

        // The data of the package: the attribute of the type A and the
        // attribute of the type D. The package app.util holds no type with
        // an attribute.
        a.addField(new StructuralNode("app.A.field", "field", a, app, "A.java", 1, 1, false));
        d.addField(new StructuralNode("lib.D.field", "field", d, lib, "D.java", 1, 1, false));

        a1.addCall("lib.D.d1(0)", "lib.D");
        c1.addCall("lib.D.d1(0)", "lib.D");
        model.addRelation(new Relation(RelationKind.CALL, a1, d1));
        model.addRelation(new Relation(RelationKind.CALL, c1, d1));
        model.addRelation(new Relation(RelationKind.REFER, c1, d));

        model.derivePackageDependencies();

        MetricContext context = new MetricContext(model);

        assertMetric(context, covered, "NOC", app, 2);
        assertMetric(context, covered, "NOC", appUtil, 1);
        assertMetric(context, covered, "NOC", lib, 1);
        assertMetric(context, covered, "NOC_TREE", app, 3);
        assertMetric(context, covered, "NOC_TREE", appUtil, 1);
        assertMetric(context, covered, "NOC_TREE", lib, 1);

        // The data and the behaviour of the package: the attributes of the
        // types it holds, and the members of those types with the free
        // functions it declares. The package app holds the members a1 and b1
        // and the free function freeFn, so it holds three of them.
        assertMetric(context, covered, "PACKAGE_ATTRIBUTES", app, 1);
        assertMetric(context, covered, "PACKAGE_ATTRIBUTES", appUtil, 0);
        assertMetric(context, covered, "PACKAGE_ATTRIBUTES", lib, 1);
        assertMetric(context, covered, "PACKAGE_METHODS", app, 3);
        assertMetric(context, covered, "PACKAGE_METHODS", appUtil, 1);
        assertMetric(context, covered, "PACKAGE_METHODS", lib, 1);

        assertMetric(context, covered, "CE", app, 1);
        assertMetric(context, covered, "CE", appUtil, 1);
        assertMetric(context, covered, "CE", lib, 0);
        assertMetric(context, covered, "CA", app, 0);
        assertMetric(context, covered, "CA", appUtil, 0);
        assertMetric(context, covered, "CA", lib, 2);

        assertMetric(context, covered, "IF", app, 1.0);
        assertMetric(context, covered, "IF", appUtil, 1.0);
        assertMetric(context, covered, "IF", lib, 0.0);

        assertMetric(context, covered, "A", app, 0.5);
        assertMetric(context, covered, "A", appUtil, 0.0);
        assertMetric(context, covered, "A", lib, 0.0);

        assertMetric(context, covered, "D", app, 0.5);
        assertMetric(context, covered, "D", appUtil, 0.0);
        assertMetric(context, covered, "D", lib, 1.0);

        assertMetric(context, covered, "MIF", app, 1.0 / 3.0);
        assertMetric(context, covered, "MIF", appUtil, 0.5);
        assertMetric(context, covered, "MIF", lib, 2.0 / 3.0);

        assertMetric(context, covered, "MAX_DEP_IF", app, 0.0);
        assertMetric(context, covered, "MAX_DEP_IF", appUtil, 0.0);
        assertMetric(context, covered, "MAX_DEP_IF", lib, -1.0);

        assertMetric(context, covered, "PACKAGE_LOC", app, 19);
        assertMetric(context, covered, "PACKAGE_CYCLO", app, 5);
        assertMetric(context, covered, "PACKAGE_LOC", appUtil, 7);
        assertMetric(context, covered, "PACKAGE_CYCLO", appUtil, 2);
        assertMetric(context, covered, "PACKAGE_LOC", lib, 3);
        assertMetric(context, covered, "PACKAGE_CYCLO", lib, 1);

        io.github.maijunsec.archanalyzer.core.model.SystemEntity system =
                new io.github.maijunsec.archanalyzer.core.model.SystemEntity(model);
        assertMetric(context, covered, "SYS_TYPES", system, 4);
        assertMetric(context, covered, "SYS_PACKAGES", system, 3);
        assertMetric(context, covered, "SYS_METHODS", system, 5);
        assertMetric(context, covered, "SYS_FREE_FUNCTIONS", system, 1);
        assertMetric(context, covered, "SYS_GLOBALS", system, 0);
        assertMetric(context, covered, "SYS_LOC", system, 29);
        assertMetric(context, covered, "SYS_NLOC", system, 12);
        assertMetric(context, covered, "SYS_COMPLEXITY", system, 8);
        assertMetric(context, covered, "SYS_AVG_COMPLEXITY", system, 1.6);
        assertMetric(context, covered, "SYS_ABSTRACTNESS", system, 0.25);
        assertMetric(context, covered, "SYS_AVG_FANOUT", system, 0.4);
        assertMetric(context, covered, "SYS_CALLS", system, 2);
        assertMetric(context, covered, "SYS_DUPLICATION", system, 0.0);
        assertMetric(context, covered, "SYS_TYPE_DEPS", system, 2);
        assertMetric(context, covered, "SYS_PACKAGE_DEPS", system, 2);
    }

    // ---- the global data -----------------------------------------------------

    /**
     * The family of the global data, on two packages that each hold a
     * variable of the file scope.
     *
     * <pre>
     *   package g { int shared;  class S { void s1() { read shared; } } }
     *   package h { int local;   class T { void t1() { read shared; read local; } } }
     * </pre>
     *
     * <p>The member of the other package reads two global variables, one of
     * them in a package of its own, so it reaches one global variable of
     * another package.
     */
    static void assertGlobalData(Set<String> covered) {
        SystemModel model = new SystemModel("globals");
        PackageNode g = new PackageNode("g", "g", PackageNode.Kind.PACKAGE,
                null, "g.java", 1, 100);
        PackageNode h = new PackageNode("h", "h", PackageNode.Kind.PACKAGE,
                null, "h.java", 1, 100);
        model.addPackage(g);
        model.addPackage(h);

        TypeNode s = new TypeNode("g.S", "S", TypeKind.CLASS, false, g, "S.java", 1, 100);
        TypeNode t = new TypeNode("h.T", "T", TypeKind.CLASS, false, h, "T.java", 1, 100);
        model.addType(s);
        model.addType(t);
        g.addType(s);
        h.addType(t);

        StructuralNode shared = new StructuralNode("g.shared", "shared", null, g,
                "g.java", 1, 1, false);
        g.addField(shared);
        StructuralNode local = new StructuralNode("h.local", "local", null, h,
                "h.java", 1, 1, false);
        h.addField(local);

        BehaviouralNode s1 = member(s, "s1", 0);
        BehaviouralNode t1 = member(t, "t1", 0);
        model.addRelation(new Relation(RelationKind.GLOBAL_ACCESS, s1, shared));
        model.addRelation(new Relation(RelationKind.GLOBAL_ACCESS, t1, shared));
        model.addRelation(new Relation(RelationKind.GLOBAL_ACCESS, t1, local));

        MetricContext context = new MetricContext(model);

        assertMetric(context, covered, "GAGD", s, 1);
        assertMetric(context, covered, "GAGD", t, 2);
        assertMetric(context, covered, "GLOBAL_ACCESSES", s1, 1);
        assertMetric(context, covered, "GLOBAL_ACCESSES", t1, 2);
        assertMetric(context, covered, "CROSS_PACKAGE_GLOBAL_ACCESSES", s, 0);
        assertMetric(context, covered, "CROSS_PACKAGE_GLOBAL_ACCESSES", t, 1);
    }

    // ---- the duplicated code -------------------------------------------------

    /**
     * The family of the duplicated code, on four types.
     *
     * <pre>
     *   package d
     *     class DBase { }
     *     class D1 extends DBase { m1(...) }   // the same five lines as m2
     *     class D2 extends DBase { m2(...) }   // the same five lines as m1
     *     class D3 { n1(...); n2(...) }        // the same five lines in one type
     *   package e
     *     class E1 { e1(...) }                 // the same five lines as m1 and m2
     * </pre>
     *
     * <p>The five lines that {@code m1} and {@code m2} share are written in
     * two types that share a parent, so they are counted twice: once as the
     * duplicated code of the criterion and once as the duplication of the
     * siblings. The five lines that {@code n1} and {@code n2} share stay
     * inside one type, so they are counted as the copy inside a class and
     * not as the duplicated code of the criterion.
     *
     * <p>The package {@code e} writes the same five lines as the two types
     * of the package {@code d}, so those five lines are written in two
     * packages: the ten lines of them that the package {@code d} holds
     * and the five lines that the package {@code e} holds are the
     * external duplication of the two packages. The five lines that
     * {@code n1} and {@code n2} share stay inside the package, so they
     * are not an external duplication.
     */
    static void assertDuplication(Set<String> covered) {
        SystemModel model = new SystemModel("duplication");
        PackageNode pkg = new PackageNode("d", "d", PackageNode.Kind.PACKAGE,
                null, "d.java", 1, 100);
        model.addPackage(pkg);

        TypeNode dbase = new TypeNode("d.DBase", "DBase", TypeKind.CLASS, false,
                pkg, "DBase.java", 1, 100);
        TypeNode d1 = new TypeNode("d.D1", "D1", TypeKind.CLASS, false,
                pkg, "D1.java", 1, 100);
        TypeNode d2 = new TypeNode("d.D2", "D2", TypeKind.CLASS, false,
                pkg, "D2.java", 1, 100);
        TypeNode d3 = new TypeNode("d.D3", "D3", TypeKind.CLASS, false,
                pkg, "D3.java", 1, 100);
        for (TypeNode type : new TypeNode[]{dbase, d1, d2, d3}) {
            model.addType(type);
            pkg.addType(type);
        }
        PackageNode pkgE = new PackageNode("e", "e", PackageNode.Kind.PACKAGE,
                null, "e.java", 1, 100);
        model.addPackage(pkgE);
        TypeNode e1 = new TypeNode("e.E1", "E1", TypeKind.CLASS, false,
                pkgE, "E1.java", 1, 100);
        model.addType(e1);
        pkgE.addType(e1);

        d1.addSuperType(dbase);
        dbase.addSubType(d1);
        d2.addSuperType(dbase);
        dbase.addSubType(d2);

        BehaviouralNode m1 = member(d1, "m1", 0, 1, 5, 5);
        BehaviouralNode m3 = member(d1, "m3", 0, 1, 3, 3);
        BehaviouralNode m2 = member(d2, "m2", 0, 1, 5, 5);
        BehaviouralNode n1 = member(d3, "n1", 0, 1, 5, 5);
        BehaviouralNode n2 = member(d3, "n2", 0, 1, 5, 5);
        BehaviouralNode e1m = member(e1, "e1", 0, 1, 5, 5);

        for (int i = 0; i < 5; i++) {
            m1.addSourceLineHash("h" + i);
            m2.addSourceLineHash("h" + i);
            n1.addSourceLineHash("g" + i);
            n2.addSourceLineHash("g" + i);
            e1m.addSourceLineHash("h" + i);
        }
        m3.addSourceLineHash("x0");

        MetricContext context = new MetricContext(model);

        assertMetric(context, covered, "DUP_LINES", d1, 5);
        assertMetric(context, covered, "DUP_LINES", d2, 5);
        assertMetric(context, covered, "DUP_LINES", d3, 0);
        assertMetric(context, covered, "DUP_LINES_LOCAL", d1, 0);
        assertMetric(context, covered, "DUP_LINES_LOCAL", d3, 10);
        assertMetric(context, covered, "DUP_LINES_SIBLING", d1, 5);
        assertMetric(context, covered, "DUP_LINES_SIBLING", d2, 5);
        assertMetric(context, covered, "DUP_LINES_SIBLING", d3, 0);
        assertMetric(context, covered, "DUP_RATIO", d1, 5.0 / 8.0);
        assertMetric(context, covered, "DUP_RATIO", d3, 0.0);
        assertMetric(context, covered, "DUP_LINES", e1, 5);

        // The five lines that the two packages write are the external
        // duplication: ten of them in the first package and five in the
        // second one.
        assertMetric(context, covered, "DUP_LINES_PACKAGE", pkg, 10);
        assertMetric(context, covered, "DUP_LINES_PACKAGE", pkgE, 5);
    }

    // ---- the clumps of parameters ---------------------------------------------

    /**
     * The measure of the clumps of parameters, on three types that carry the
     * same pair of parameters.
     *
     * <p>The pair travels together in the signatures of three types, which
     * is the threshold of the measure, so every one of the three carries a
     * clump.
     */
    static void assertClumpParameters(Set<String> covered) {
        SystemModel model = new SystemModel("clumps");
        PackageNode pkg = new PackageNode("c", "c", PackageNode.Kind.PACKAGE,
                null, "c.java", 1, 100);
        model.addPackage(pkg);

        TypeNode c1 = new TypeNode("c.C1", "C1", TypeKind.CLASS, false, pkg, "C1.java", 1, 100);
        TypeNode c2 = new TypeNode("c.C2", "C2", TypeKind.CLASS, false, pkg, "C2.java", 1, 100);
        TypeNode c3 = new TypeNode("c.C3", "C3", TypeKind.CLASS, false, pkg, "C3.java", 1, 100);
        for (TypeNode type : new TypeNode[]{c1, c2, c3}) {
            model.addType(type);
            pkg.addType(type);
            BehaviouralNode member = member(type, "handle", 0);
            member.addParameterType("c.Money");
            member.addParameterType("c.Period");
        }

        MetricContext context = new MetricContext(model);

        assertMetric(context, covered, "CLUMP_PARAMS", c1, 1);
        assertMetric(context, covered, "CLUMP_PARAMS", c2, 1);
        assertMetric(context, covered, "CLUMP_PARAMS", c3, 1);
    }

    // ---- the helpers ----------------------------------------------------------

    /** A member with one line of code and a complexity of one. */
    private static BehaviouralNode member(TypeNode owner, String name, int arity) {
        return member(owner, name, arity, 1, 1, 1);
    }

    /** A member with the given numbers. */
    private static BehaviouralNode member(TypeNode owner,
                                         String name,
                                         int arity,
                                         int complexity,
                                         int loc,
                                         int nloc) {
        BehaviouralNode member = new BehaviouralNode(
                owner.fqn() + "." + name + "(" + arity + ")", name, owner,
                owner.owningPackage(), name + ".java", 1, 1 + loc,
                complexity, loc, nloc, false, false, true);
        owner.addMember(member);
        return member;
    }

    // ---- the tests ------------------------------------------------------------

    @Nested
    class Inheritance {

        @Test
        @DisplayName("the inheritance of the types is the one counted by hand")
        void theInheritanceIsTheOneCountedByHand() {
            assertInheritance(new HashSet<>());
        }

        @Test
        @DisplayName("a contract that keeps to another contract inherits nothing")
        void aContractThatKeepsToAnotherContractInheritsNothing() {
            assertContractTree(new HashSet<>());
        }
    }

    @Nested
    class PackagesAndSystem {

        @Test
        @DisplayName("the packages and the system are the ones counted by hand")
        void thePackagesAndTheSystemAreTheOnesCountedByHand() {
            assertPackageAndSystem(new HashSet<>());
        }
    }

    @Nested
    class GlobalData {

        @Test
        @DisplayName("the global data is the one counted by hand")
        void theGlobalDataIsTheOneCountedByHand() {
            assertGlobalData(new HashSet<>());
        }
    }

    @Nested
    class Duplication {

        @Test
        @DisplayName("the duplicated code is the one counted by hand")
        void theDuplicatedCodeIsTheOneCountedByHand() {
            assertDuplication(new HashSet<>());
        }
    }

    @Nested
    class ClumpParameters {

        @Test
        @DisplayName("the clumps of parameters are the ones counted by hand")
        void theClumpsOfParametersAreTheOnesCountedByHand() {
            assertClumpParameters(new HashSet<>());
        }
    }
}
