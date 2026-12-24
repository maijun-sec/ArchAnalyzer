package io.github.maijunsec.archanalyzer.core.metrics;

import io.github.maijunsec.archanalyzer.core.analysis.Analyzer;
import io.github.maijunsec.archanalyzer.core.model.BehaviouralNode;
import io.github.maijunsec.archanalyzer.core.model.ModelEntity;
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
import java.util.List;
import java.util.Locale;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * The ground truth of the measures: every value counted by hand.
 *
 * <p>The other tests of the repository compare a frontend with another
 * frontend: the same code in two languages has to give the same numbers.
 * That is a good check of the consistency, but it says nothing about the
 * correctness: when every frontend is wrong in the same way, the comparison
 * stays green. The tests of this class therefore assert the absolute values,
 * computed by hand from the definitions of the measures.
 *
 * <p>The expectations are derived from the definitions, not from the output of
 * the tool. The models below are small enough to be checked with a pencil:
 * every member carries the complexity, the length and the number of code
 * lines that the test says it has, and every access, call and inheritance
 * edge is written down explicitly.
 *
 * <p>The last test of the class is the one that keeps the list complete: it
 * compares the measures of the registry with the measures that this file
 * checks, so that a measure that is added later cannot enter the tool
 * without a value to be compared against.
 */
class MetricGroundTruthTest {

    /** The measures of the model. */
    private static final MetricRegistry REGISTRY = Analyzer.defaultMetrics();

    // ---- the shared helpers ---------------------------------------------------

    /**
     * Checks one measure against a value that was counted by hand.
     *
     * <p>The check also remembers that the measure was exercised, so that the
     * test of the completeness of the list can compare the two.
     */
    static void assertMetric(MetricContext context,
                              Set<String> covered,
                              String id,
                              ModelEntity entity,
                              double expected) {
        MetricCalculator calculator = REGISTRY.find(id, entity);
        assertNotNull(calculator, "the measure " + id + " is not registered for "
                + entity.getClass().getSimpleName());
        double actual = context.computeUnchecked(calculator, entity);
        assertEquals(expected, actual, 1e-9,
                id + " of " + entity.fqn() + " (expected " + expected + ", was " + actual + ")");
        covered.add(calculator.id().toUpperCase(Locale.ROOT) + "@" + calculator.scope());
    }

    /** A model with a name. */
    private static SystemModel newModel(String name) {
        return new SystemModel(name);
    }

    /** A package of a model. */
    private static PackageNode newPackage(SystemModel model, String fqn, PackageNode parent) {
        PackageNode pkg = new PackageNode(fqn, fqn, PackageNode.Kind.PACKAGE,
                parent, fqn + ".java", 1, 100);
        model.addPackage(pkg);
        if (parent != null) {
            parent.addChild(pkg);
        }
        return pkg;
    }

    /** A type of a package. */
    private static TypeNode newType(SystemModel model,
                                    PackageNode pkg,
                                    String simple,
                                    TypeKind kind,
                                    boolean isAbstract) {
        TypeNode type = new TypeNode(pkg.fqn() + "." + simple, simple, kind, isAbstract,
                pkg, simple + ".java", 1, 100);
        model.addType(type);
        pkg.addType(type);
        return type;
    }

    /** An attribute of a type. */
    private static StructuralNode newField(TypeNode owner,
                                           String name,
                                           Visibility visibility,
                                           boolean isStatic) {
        StructuralNode field = new StructuralNode(owner.fqn() + "." + name, name,
                owner, owner.owningPackage(), name + ".java", 1, 1, isStatic);
        field.setVisibility(visibility);
        owner.addField(field);
        return field;
    }

    /** A member of a type. */
    private static BehaviouralNode newMember(TypeNode owner,
                                             String name,
                                             int arity,
                                             int complexity,
                                             int loc,
                                             int nloc,
                                             boolean isStatic,
                                             boolean isConstructor,
                                             Visibility visibility) {
        BehaviouralNode member = new BehaviouralNode(
                owner.fqn() + "." + name + "(" + arity + ")", name, owner,
                owner.owningPackage(), name + ".java", 1, 1 + loc,
                complexity, loc, nloc, isConstructor, isStatic,
                visibility == Visibility.PUBLIC);
        member.setVisibility(visibility);
        owner.addMember(member);
        return member;
    }

    // ---- the size and the shape ----------------------------------------------

    /**
     * The size and the shape family, on a type whose every number is known.
     *
     * <pre>
     *   class A {
     *     public  int af1;      // a public attribute
     *     private int af2;      // a private attribute
     *     public  static int as1;   // a static attribute
     *
     *     public int m1(int p, String q) { ... }  // complexity 3, 10 lines, 4 code lines
     *     public int m2() { ... }                // complexity 1, 5 lines, 2 code lines, an accessor
     *     public static int m3() { ... }         // complexity 1, 4 lines, 2 code lines, static
     *     A() { ... }                           // complexity 1, 3 lines, 1 code line, a constructor
     *   }
     * </pre>
     *
     * <p>The type has four members and three attributes. The weight of the
     * type is the sum of the complexities of its members, six, and the
     * weight without the accessors is five, because the accessor is one of
     * the six. The type spans twenty-two lines and nine of them carry code.
     */
    static void assertSizeAndShape(Set<String> covered) {
        SystemModel model = newModel("size");
        PackageNode pkg = newPackage(model, "p", null);
        TypeNode type = newType(model, pkg, "A", TypeKind.CLASS, false);
        type.setExported(true);
        type.addUnusedImport("java.util.List");

        newField(type, "af1", Visibility.PUBLIC, false);
        newField(type, "af2", Visibility.PRIVATE, false);
        newField(type, "as1", Visibility.PUBLIC, true);

        BehaviouralNode m1 = newMember(type, "m1", 2, 3, 10, 4, false, false, Visibility.PUBLIC);
        m1.addParameterType("int");
        m1.addParameterType("java.lang.String");
        m1.setMaxNestingDepth(2);
        BehaviouralNode m2 = newMember(type, "m2", 0, 1, 5, 2, false, false, Visibility.PUBLIC);
        m2.markAccessor();
        newMember(type, "m3", 0, 1, 4, 2, true, false, Visibility.PUBLIC);
        newMember(type, "A", 0, 1, 3, 1, false, true, Visibility.PACKAGE);

        TypeNode contract = newType(model, pkg, "I", TypeKind.INTERFACE, true);
        TypeNode enumeration = newType(model, pkg, "E", TypeKind.ENUM, false);
        TypeNode structure = newType(model, pkg, "S", TypeKind.STRUCT, false);
        TypeNode abstractType = newType(model, pkg, "Ab", TypeKind.CLASS, true);

        MetricContext context = new MetricContext(model);

        assertMetric(context, covered, "NOM", type, 4);
        assertMetric(context, covered, "NOA", type, 3);
        assertMetric(context, covered, "NOPUBM", type, 3);
        assertMetric(context, covered, "NOM_ACC", type, 1);
        assertMetric(context, covered, "NOM_NONACC", type, 3);
        assertMetric(context, covered, "WMC", type, 6);
        assertMetric(context, covered, "WMC_SUB", type, 5);
        assertMetric(context, covered, "WOC", type, 6);
        assertMetric(context, covered, "CYCLO", type, 6);
        assertMetric(context, covered, "LOC", type, 22);
        assertMetric(context, covered, "NLOC", type, 9);
        assertMetric(context, covered, "MAX_LOC", type, 10);
        assertMetric(context, covered, "AVG_LOC", type, 5.5);
        assertMetric(context, covered, "MAX_CYCLO", type, 3);
        assertMetric(context, covered, "AVG_CYCLO", type, 1.5);
        assertMetric(context, covered, "MAX_NESTING", type, 2);
        assertMetric(context, covered, "NSTATIC", type, 1);
        assertMetric(context, covered, "NSTATIC_FIELDS", type, 1);
        assertMetric(context, covered, "NPA", type, 2);
        assertMetric(context, covered, "IS_INTERFACE", type, 0);
        assertMetric(context, covered, "IS_ABSTRACT", type, 0);
        assertMetric(context, covered, "IS_ENUM", type, 0);
        assertMetric(context, covered, "IS_STRUCT", type, 0);
        assertMetric(context, covered, "IS_EXPORTED", type, 1);
        assertMetric(context, covered, "UNUSED_IMPORTS", type, 1);

        assertMetric(context, covered, "IS_INTERFACE", contract, 1);
        assertMetric(context, covered, "IS_ABSTRACT", contract, 1);
        assertMetric(context, covered, "IS_ENUM", enumeration, 1);
        assertMetric(context, covered, "IS_STRUCT", structure, 1);
        assertMetric(context, covered, "IS_ABSTRACT", abstractType, 1);

        assertMetric(context, covered, "NPARAM", m1, 2);
        assertMetric(context, covered, "CYCLO", m1, 3);
        assertMetric(context, covered, "LOC", m1, 10);
        assertMetric(context, covered, "NLOC", m1, 4);
        assertMetric(context, covered, "MAX_NESTING", m1, 2);
    }

    // ---- the cohesion ---------------------------------------------------------

    /**
     * The cohesion family, on four members whose relations are known.
     *
     * <pre>
     *   class X {
     *     int xf1; int xf2;
     *     void x1() { read xf1; }        // shares xf1 with x2
     *     void x2() { read xf1; }        // shares xf1 with x1
     *     void x3() { read xf2; call x1; }   // related to x1 by the call
     *     void x4() { }                  // related to nobody
     *   }
     * </pre>
     *
     * <p>There are six pairs of members. One pair shares an attribute
     * ({@code x1} and {@code x2}), so the tight cohesion is one sixth. The
     * loose cohesion also counts the pair {@code x3} and {@code x1}, which is
     * related by a call, so it is two sixths.
     *
     * <p>The cohesive members are counted by the tight relation, as Lanza and
     * Marinescu define them: a member is cohesive when it shares an
     * attribute with another member. Two members are cohesive therefore,
     * and the other two are not, so the lack of cohesion is one half.
     */
    static void assertCohesion(Set<String> covered) {
        SystemModel model = newModel("cohesion");
        PackageNode pkg = newPackage(model, "p", null);
        TypeNode type = newType(model, pkg, "X", TypeKind.CLASS, false);
        newField(type, "xf1", Visibility.PRIVATE, false);
        newField(type, "xf2", Visibility.PRIVATE, false);

        BehaviouralNode x1 = newMember(type, "x1", 0, 1, 2, 1, false, false, Visibility.PUBLIC);
        BehaviouralNode x2 = newMember(type, "x2", 0, 1, 2, 1, false, false, Visibility.PUBLIC);
        BehaviouralNode x3 = newMember(type, "x3", 0, 1, 2, 1, false, false, Visibility.PUBLIC);
        newMember(type, "x4", 0, 1, 2, 1, false, false, Visibility.PUBLIC);

        x1.addDataAccess("p.X", "xf1", true);
        x2.addDataAccess("p.X", "xf1", true);
        x3.addDataAccess("p.X", "xf2", true);
        x3.addCall("p.X.x1(0)", "p.X");

        MetricContext context = new MetricContext(model);

        assertMetric(context, covered, "TCC", type, 1.0 / 6.0);
        assertMetric(context, covered, "LCC", type, 2.0 / 6.0);
        assertMetric(context, covered, "CM_PAIRS", type, 1);
        assertMetric(context, covered, "CM", type, 2);
        assertMetric(context, covered, "NCM", type, 2);
        assertMetric(context, covered, "LCOM", type, 1.0 - 2.0 / 6.0);
        assertMetric(context, covered, "LCOM_H", type, 0.5);
    }

    // ---- the coupling ---------------------------------------------------------

    /**
     * The coupling family, on a type that reaches into two other types.
     *
     * <pre>
     *   package p;  package q;
     *
     *   class U {                  // the type under test
     *     int uf1;
     *     void u1(X x) { read uf1; read q.V.vf1; read q.V.vf2 through its accessor;
     *                     read q.W.wf1; call q.V.v1(); }   // a chain of three
     *     int u2() { read uf1; }  // an accessor
     *     void u3() { call q.V.v1(); }             // a delegation
     *     void u4() { call u4(); call u1(); }      // recursive
     *     void u5() { }           // nobody calls it
     *   }
     *
     *   class V { int vf1; int vf2; void v1() { call q.W.w1(); } void v2() { read p.U.uf1; } }
     *   class W { int wf1; void w1() { call p.U.u1(); call q.X.x1(); }
     *                     void w2() { call p.U.u3(); read p.U.uf1; } }
     *   class X { void x1() { } void x2() { read p.U.uf1; } }
     * </pre>
     *
     * <p>The member {@code u1} reads one attribute of its own type and three
     * attributes of two other types, so it has an ATFD of three, an FDP of
     * two and an LAA of a quarter. Two of the three foreign attributes are
     * reached by touching the field itself and one through an accessor, so
     * the weighted ATFD is five.
     *
     * <p>The type is coupled to three types: the one it calls, the one whose
     * attribute it reads and the one whose member calls it. Its fan-out is
     * two, because the type it calls and the type it names in a signature
     * are the two it depends on. Two members call it, so the number of the
     * callers of {@code u1} is two, and the number of the members of the
     * system that would have to be looked at when a member of the type
     * changes is three, the third one being the recursive member itself.
     *
     * <p>The external calls of a member are the calls it makes to the
     * operations of the other types: the member {@code u1} calls one
     * operation of {@code V}, the member {@code u3} calls the same one, and
     * the member {@code u4} calls two operations of its own type, which are
     * not external at all. The member {@code w1} calls one operation of
     * {@code U} and one of {@code X}, so it calls two operations of two
     * types.
     */
    static void assertCoupling(Set<String> covered) {
        SystemModel model = newModel("coupling");
        PackageNode pkgP = newPackage(model, "p", null);
        PackageNode pkgQ = newPackage(model, "q", null);

        TypeNode u = newType(model, pkgP, "U", TypeKind.CLASS, false);
        TypeNode v = newType(model, pkgQ, "V", TypeKind.CLASS, false);
        TypeNode w = newType(model, pkgQ, "W", TypeKind.CLASS, false);
        TypeNode x = newType(model, pkgQ, "X", TypeKind.CLASS, false);

        newField(u, "uf1", Visibility.PUBLIC, false);
        newField(v, "vf1", Visibility.PUBLIC, false);
        newField(v, "vf2", Visibility.PUBLIC, false);
        newField(w, "wf1", Visibility.PUBLIC, false);

        BehaviouralNode u1 = newMember(u, "u1", 1, 1, 4, 3, false, false, Visibility.PUBLIC);
        u1.addParameterType("p.X");
        BehaviouralNode u2 = newMember(u, "u2", 0, 1, 2, 1, false, false, Visibility.PUBLIC);
        BehaviouralNode u3 = newMember(u, "u3", 0, 1, 2, 1, false, false, Visibility.PUBLIC);
        BehaviouralNode u4 = newMember(u, "u4", 0, 1, 2, 1, false, false, Visibility.PUBLIC);
        newMember(u, "u5", 0, 1, 2, 1, false, false, Visibility.PUBLIC);

        BehaviouralNode v1 = newMember(v, "v1", 0, 1, 2, 1, false, false, Visibility.PUBLIC);
        BehaviouralNode w1 = newMember(w, "w1", 0, 1, 2, 1, false, false, Visibility.PUBLIC);
        newMember(x, "x1", 0, 1, 2, 1, false, false, Visibility.PUBLIC);

        // The members that read the attribute of U from the outside, so that
        // the measure of the shared attributes has something to count.
        BehaviouralNode v2 = newMember(v, "v2", 0, 1, 2, 1, false, false, Visibility.PUBLIC);
        BehaviouralNode w2 = newMember(w, "w2", 0, 1, 2, 1, false, false, Visibility.PUBLIC);
        BehaviouralNode x2 = newMember(x, "x2", 0, 1, 2, 1, false, false, Visibility.PUBLIC);
        v2.addDataAccess("p.U", "uf1", false);
        w2.addDataAccess("p.U", "uf1", false);
        x2.addDataAccess("p.U", "uf1", false);

        u1.addDataAccess("p.U", "uf1", true);
        u1.addDataAccess("q.V", "vf1", false, false);
        u1.addDataAccess("q.V", "vf2", false, true);
        u1.addDataAccess("q.W", "wf1", false, false);
        u1.addCall("q.V.v1(0)", "q.V");
        u1.addReferencedType("q.X");
        u1.addCallChain(List.of("a", "b", "c"));

        u2.addDataAccess("p.U", "uf1", true);
        u2.markAccessor();

        u3.addCall("q.V.v1(0)", "q.V");

        u4.addCall("p.U.u4(0)", "p.U");
        u4.addCall("p.U.u1(1)", "p.U");

        v1.addCall("q.W.w1(0)", "q.W");
        w1.addCall("p.U.u1(1)", "p.U");
        w1.addCall("q.X.x1(0)", "q.X");
        w2.addCall("p.U.u3(0)", "p.U");

        model.addRelation(new Relation(RelationKind.REFER, u1, x));

        MetricContext context = new MetricContext(model);

        assertMetric(context, covered, "ATFD", u1, 3);
        assertMetric(context, covered, "ATFD_W", u1, 5);
        assertMetric(context, covered, "FDP", u1, 2);
        assertMetric(context, covered, "LAA", u1, 0.25);
        assertMetric(context, covered, "ATFD", u2, 0);
        assertMetric(context, covered, "FDP", u2, 0);
        assertMetric(context, covered, "LAA", u2, 1.0);

        assertMetric(context, covered, "ATFD_MAX", u, 3);
        assertMetric(context, covered, "FDP_MAX", u, 2);
        assertMetric(context, covered, "LAA_MIN", u, 0.25);
        assertMetric(context, covered, "AFD", u, 0.6);

        assertMetric(context, covered, "CBO", u, 3);
        assertMetric(context, covered, "FANOUT", u, 2);
        assertMetric(context, covered, "FANIN", u, 1);
        assertMetric(context, covered, "CALLERS", u1, 2);
        assertMetric(context, covered, "CLIENT_CLASSES", u, 1);
        assertMetric(context, covered, "AFFECTED_CALLERS", u, 3);
        assertMetric(context, covered, "INDIRECT_DEPS", u, 3);
        assertMetric(context, covered, "UNUSED_MEMBERS", u, 1);
        assertMetric(context, covered, "RECURSIVE", u1, 0);
        assertMetric(context, covered, "RECURSIVE", u4, 1);
        assertMetric(context, covered, "CHAIN_LENGTH", u1, 3);
        assertMetric(context, covered, "DELEGATIONS", u, 1);
        assertMetric(context, covered, "ATTR", u, 4);
        assertMetric(context, covered, "ACCESSED_TYPES", u, 2);
        assertMetric(context, covered, "CPFD", u, 2);
        assertMetric(context, covered, "SHARED_ATTRIBUTES", u, 1);

        // The external calls of a member are the calls it makes to the
        // operations of the other types, and the external types are the
        // types that declare them.
        assertMetric(context, covered, "EXTERNAL_CALLS", u1, 1);
        assertMetric(context, covered, "EXTERNAL_TYPES", u1, 1);
        assertMetric(context, covered, "EXTERNAL_CALLS", u3, 1);
        assertMetric(context, covered, "EXTERNAL_TYPES", u3, 1);
        // The two calls of u4 are calls of its own type, so they are not
        // external ones.
        assertMetric(context, covered, "EXTERNAL_CALLS", u4, 0);
        assertMetric(context, covered, "EXTERNAL_TYPES", u4, 0);
        assertMetric(context, covered, "EXTERNAL_CALLS", v1, 1);
        assertMetric(context, covered, "EXTERNAL_TYPES", v1, 1);
        // The calls of w1 reach two types, so there are two external types.
        assertMetric(context, covered, "EXTERNAL_CALLS", w1, 2);
        assertMetric(context, covered, "EXTERNAL_TYPES", w1, 2);
        assertMetric(context, covered, "EXTERNAL_CALLS", w2, 1);
        assertMetric(context, covered, "EXTERNAL_TYPES", w2, 1);

        // The type V calls one method, so the response for class is one.
        assertMetric(context, covered, "RFC", v, 1);
    }

    // ---- the completeness of the list ----------------------------------------

    @Nested
    class SizeAndShape {

        @Test
        @DisplayName("the size and the shape of a type are the ones counted by hand")
        void theSizeAndTheShapeAreTheOnesCountedByHand() {
            assertSizeAndShape(new HashSet<>());
        }
    }

    @Nested
    class Cohesion {

        @Test
        @DisplayName("the cohesion of a type is the one counted by hand")
        void theCohesionIsTheOneCountedByHand() {
            assertCohesion(new HashSet<>());
        }
    }

    @Nested
    class Coupling {

        @Test
        @DisplayName("the coupling of a type is the one counted by hand")
        void theCouplingIsTheOneCountedByHand() {
            assertCoupling(new HashSet<>());
        }
    }

    @Test
    @DisplayName("every measure of the registry has a value counted by hand")
    void everyMeasureHasAValueCountedByHand() {
        Set<String> covered = new HashSet<>();
        assertSizeAndShape(covered);
        assertCohesion(covered);
        assertCoupling(covered);
        MetricGroundTruthStructureTest.assertInheritance(covered);
        MetricGroundTruthStructureTest.assertPackageAndSystem(covered);
        MetricGroundTruthStructureTest.assertGlobalData(covered);
        MetricGroundTruthStructureTest.assertDuplication(covered);
        MetricGroundTruthStructureTest.assertClumpParameters(covered);

        List<String> missing = REGISTRY.calculators().stream()
                .map(calculator -> calculator.id().toUpperCase(Locale.ROOT)
                        + "@" + calculator.scope())
                .distinct()
                .filter(key -> !covered.contains(key))
                .sorted()
                .toList();
        assertEquals(List.of(), missing,
                "every measure of the registry needs a value that was counted by hand");
    }
}
