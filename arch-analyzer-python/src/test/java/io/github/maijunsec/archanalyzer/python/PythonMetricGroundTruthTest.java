package io.github.maijunsec.archanalyzer.python;

import io.github.maijunsec.archanalyzer.core.analysis.Analyzer;
import io.github.maijunsec.archanalyzer.core.frontend.ParseRequest;
import io.github.maijunsec.archanalyzer.core.metrics.MetricCalculator;
import io.github.maijunsec.archanalyzer.core.metrics.MetricContext;
import io.github.maijunsec.archanalyzer.core.metrics.MetricRegistry;
import io.github.maijunsec.archanalyzer.core.model.BehaviouralNode;
import io.github.maijunsec.archanalyzer.core.model.ModelEntity;
import io.github.maijunsec.archanalyzer.core.model.StructuralNode;
import io.github.maijunsec.archanalyzer.core.model.SystemEntity;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import io.github.maijunsec.archanalyzer.core.model.Visibility;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * The ground truth of the measures for the Python frontend.
 *
 * <p>The measures of the core are computed from the model, and the model
 * comes from the frontend. A frontend that reads a file wrongly therefore
 * makes every measure of that file wrong, and the error is invisible in the
 * reports: the numbers are consistent, they are just not the numbers of the
 * code.
 *
 * <p>The test of this class therefore reads a small file whose every number
 * can be counted by hand and compares the measures with them. The file is
 * the one of the test resources:
 *
 * <pre>
 *   class Shop:
 *     shared = 0                       // line 13, a class attribute
 *
 *     def __init__(self, goods, limit):    // lines 15-19
 *       self.open = 0                  // a public attribute
 *       self.closed = 0                // a public attribute
 *       self._secret = 0               // an attribute of the module
 *       self.__hidden = 0              // an attribute of the class alone
 *
 *     def price(self, goods, limit) -> int:  // lines 21-30
 *       result = self.open             // reads its own attribute
 *       if goods.count > limit:        // a decision
 *         if goods.weight > 0:         // a decision inside the first one
 *           result = result + goods.price;   // reads a foreign attribute
 *         else:
 *           result = result - 1;
 *       else:
 *         result = 0;
 *       return result;
 *
 *     def count(self) -> None:         // lines 32-33
 *       self.closed = self.closed + 1   // writes its own attribute
 *
 *     @property
 *     def get_open(self) -> int:       // lines 36-37
 *       return self.open               // an accessor of its own attribute
 *
 *     @staticmethod
 *     def add(left, right) -> int:     // lines 40-41
 *       return left + right            // a static member
 * </pre>
 *
 * <p>The expectations of the test are counted from this listing:
 *
 * <ul>
 *   <li>The class has five attributes: four that the methods write on the
 *       receiver and one that the class body writes. Three of them are
 *       public, one is internal to the module and one is private to the
 *       class.</li>
 *   <li>The class has five members: the constructor is a member of Python,
 *       and the static one is a member as well. The members the cohesion
 *       looks at are the three that are neither: the constructor and the
 *       static member are left out.</li>
 *   <li>The method {@code price} spans ten lines and every one of them
 *       carries code. Its complexity is three, because it holds two
 *       decisions, and its nesting is two, because the second decision sits
 *       inside the first one.</li>
 *   <li>The method {@code count} spans two lines, has the complexity one
 *       and no nesting.</li>
 *   <li>The method {@code get_open} spans two lines and is an accessor: it
 *       reads the attribute {@code open} of its own class and does nothing
 *       else. The decorator is not part of the body of the method, so it is
 *       not part of its length either.</li>
 * </ul>
 */
class PythonMetricGroundTruthTest {

    private static final Path TRUTH = Path.of("src", "test", "resources", "truth");

    /** The measures of the model. */
    private static final MetricRegistry REGISTRY = Analyzer.defaultMetrics();

    private SystemModel model;
    private MetricContext context;
    private TypeNode shop;
    private TypeNode goods;

    private void parse() {
        model = new PythonFrontend().parse(ParseRequest.ofSources(List.of(TRUTH)));
        context = new MetricContext(model);
        // The directory of the module is the package of the module, the way
        // it is in every other language.
        shop = model.typeByFqn("shop.Shop").orElseThrow();
        goods = model.typeByFqn("shop.Goods").orElseThrow();
    }

    /** The value of a measure of the model. */
    private double measure(String id, ModelEntity entity) {
        MetricCalculator calculator = REGISTRY.find(id, entity);
        assertNotNull(calculator, "the measure " + id + " is not registered for "
                + entity.getClass().getSimpleName());
        return context.computeUnchecked(calculator, entity);
    }

    /** The member of a type. */
    private BehaviouralNode member(TypeNode type, String name) {
        return type.members().stream()
                .filter(m -> m.simpleName().equals(name))
                .findFirst()
                .orElseThrow(() -> new AssertionError(
                        "the type " + type.fqn() + " has no member " + name));
    }

    /** The attribute of a type. */
    private StructuralNode field(TypeNode type, String name) {
        return type.fields().stream()
                .filter(f -> f.simpleName().equals(name))
                .findFirst()
                .orElseThrow(() -> new AssertionError(
                        "the type " + type.fqn() + " has no attribute " + name));
    }

    @Test
    @DisplayName("the model holds the two types of the sample and nothing else")
    void theModelHoldsTheTwoTypesOfTheSample() {
        parse();
        assertEquals(2, model.types().size(), "the number of types");
        assertEquals(1, model.packages().size(), "the number of packages");
        assertEquals(0, model.unresolvedReferences(), "the references that were not found");
        assertEquals(1.0, model.resolutionRatio(), 1e-9, "the share of the resolved references");
    }

    @Test
    @DisplayName("the attributes are the five of the listing, with their visibility")
    void theAttributesAreTheFiveOfTheListing() {
        parse();
        assertEquals(5, shop.fields().size(), "the number of attributes of the shop");
        assertEquals(Visibility.PUBLIC, field(shop, "open").visibility(), "the open attribute");
        assertEquals(Visibility.PUBLIC, field(shop, "closed").visibility(), "the closed attribute");
        assertEquals(Visibility.PROTECTED, field(shop, "_secret").visibility(),
                "the attribute that starts with one underscore");
        assertEquals(Visibility.PRIVATE, field(shop, "__hidden").visibility(),
                "the attribute that starts with two underscores");
        assertEquals(Visibility.PUBLIC, field(shop, "shared").visibility(), "the shared attribute");
        assertEquals(true, field(shop, "shared").isStatic(), "the shared attribute is static");
        assertEquals(false, field(shop, "open").isStatic(), "the open attribute is not static");
        assertEquals(3, goods.fields().size(), "the number of attributes of the goods");
    }

    @Test
    @DisplayName("the members are the five of the listing")
    void theMembersAreTheFiveOfTheListing() {
        parse();
        assertEquals(5, shop.members().size(), "the number of members of the shop");
        assertEquals(2, goods.members().size(), "the number of members of the goods");
        assertEquals(true, member(shop, "__init__").isConstructor(), "the constructor is a constructor");
        assertEquals(true, member(shop, "add").isStatic(), "the add member is static");
        assertEquals(false, member(shop, "price").isStatic(), "the price member is not static");
        assertEquals(2, member(shop, "price").parameterTypes().size(), "the parameters of price");
        assertEquals(2, member(shop, "add").parameterTypes().size(), "the parameters of add");
        assertEquals(1, member(goods, "total").parameterTypes().size(), "the parameters of total");
    }

    @Test
    @DisplayName("the complexity is the one counted by hand")
    void theComplexityIsTheOneCountedByHand() {
        parse();
        assertEquals(3, member(shop, "price").cyclomaticComplexity(), "the complexity of price");
        assertEquals(1, member(shop, "count").cyclomaticComplexity(), "the complexity of count");
        assertEquals(1, member(shop, "get_open").cyclomaticComplexity(), "the complexity of get_open");
        assertEquals(1, member(shop, "add").cyclomaticComplexity(), "the complexity of add");
        assertEquals(1, member(shop, "__init__").cyclomaticComplexity(), "the complexity of the constructor");
        assertEquals(1, member(goods, "total").cyclomaticComplexity(), "the complexity of total");
        assertEquals(2, member(shop, "price").maxNestingDepth(), "the nesting of price");
        assertEquals(0, member(shop, "count").maxNestingDepth(), "the nesting of count");
    }

    @Test
    @DisplayName("the length of a member is the one counted by hand")
    void theLengthOfAMemberIsTheOneCountedByHand() {
        parse();
        // The method price spans the ten lines from its declaration to its
        // last line, and every one of them carries code.
        assertEquals(10, member(shop, "price").loc(), "the length of price");
        assertEquals(10, member(shop, "price").nloc(), "the code lines of price");
        assertEquals(5, member(shop, "__init__").loc(), "the length of the constructor");
        assertEquals(2, member(shop, "count").loc(), "the length of count");
        assertEquals(2, member(shop, "count").nloc(), "the code lines of count");
        assertEquals(2, member(shop, "get_open").loc(), "the length of get_open");
        assertEquals(2, member(shop, "add").loc(), "the length of add");
        assertEquals(4, member(goods, "__init__").loc(), "the length of the constructor of the goods");
        assertEquals(2, member(goods, "total").loc(), "the length of total");
    }

    @Test
    @DisplayName("the accessor is the one counted by hand")
    void theAccessorIsTheOneCountedByHand() {
        parse();
        assertEquals(true, member(shop, "get_open").isAccessor(), "get_open is an accessor");
        assertEquals(false, member(shop, "price").isAccessor(), "price is not an accessor");
        assertEquals(false, member(shop, "count").isAccessor(), "count is not an accessor");
        assertEquals(false, member(shop, "add").isAccessor(), "add is not an accessor");
    }

    @Test
    @DisplayName("the measures of the size of the shop are the ones counted by hand")
    void theMeasuresOfTheSizeOfTheShopAreTheOnesCountedByHand() {
        parse();
        assertEquals(5, measure("NOM", shop), "the number of members");
        assertEquals(5, measure("NOA", shop), "the number of attributes");
        assertEquals(3, measure("NPA", shop), "the number of public attributes");
        assertEquals(5, measure("NOPUBM", shop), "the number of public members");
        assertEquals(7, measure("WMC", shop), "the weight of the shop");
        assertEquals(6, measure("WMC_SUB", shop), "the weight without the accessors");
        assertEquals(7, measure("WOC", shop), "the second name of the weight");
        assertEquals(7, measure("CYCLO", shop), "the complexity of the shop");
        // The length of a type is the length of its members: the ten lines of
        // the price, five for the constructor and two for each of the others.
        assertEquals(21, measure("LOC", shop), "the length of the shop");
        assertEquals(21, measure("NLOC", shop), "the code lines of the shop");
        assertEquals(10, measure("MAX_LOC", shop), "the length of the longest member");
        assertEquals(4.2, measure("AVG_LOC", shop), 1e-9, "the average length");
        assertEquals(3, measure("MAX_CYCLO", shop), "the complexity of the most complex member");
        assertEquals(1.4, measure("AVG_CYCLO", shop), 1e-9, "the average complexity");
        assertEquals(2, measure("MAX_NESTING", shop), "the deepest nesting");
        assertEquals(1, measure("NSTATIC", shop), "the number of static members");
        assertEquals(1, measure("NSTATIC_FIELDS", shop), "the number of static attributes");
        assertEquals(1, measure("NOM_ACC", shop), "the number of accessors");
        assertEquals(4, measure("NOM_NONACC", shop), "the number of other members");
    }

    @Test
    @DisplayName("the cohesion of the shop is the one counted by hand")
    void theCohesionOfTheShopIsTheOneCountedByHand() {
        parse();
        // The three members that are neither static nor constructors are the
        // ones the cohesion looks at: price, count and get_open. The pairs
        // are three. The pair price and get_open shares the attribute open,
        // the other two pairs share nothing, so the tight cohesion is a
        // third.
        assertEquals(1.0 / 3.0, measure("TCC", shop), 1e-9, "the tight cohesion");
        assertEquals(1.0 / 3.0, measure("LCC", shop), 1e-9, "the loose cohesion");
        assertEquals(1, measure("CM_PAIRS", shop), "the number of the related pairs");
        assertEquals(2, measure("CM", shop), "the number of the cohesive members");
        assertEquals(1, measure("NCM", shop), "the number of the other members");
        assertEquals(1.0 - 1.0 / 3.0, measure("LCOM", shop), 1e-9, "the lack of cohesion");
        assertEquals(1.0 / 3.0, measure("LCOM_H", shop), 1e-9, "the lack of cohesion of Hitz and Montazeri");
    }

    @Test
    @DisplayName("the coupling of the shop is the one counted by hand")
    void theCouplingOfTheShopIsTheOneCountedByHand() {
        parse();
        // The method price reads the attribute open of its own class and the
        // three attributes count, weight and price of the goods. The three
        // foreign attributes come from one type, so the FDP is one, and the
        // LAA is the own attribute over all of them, a quarter.
        BehaviouralNode price = member(shop, "price");
        assertEquals(3, measure("ATFD", price), "the foreign attributes of price");
        assertEquals(1, measure("FDP", price), "the providers of the foreign attributes");
        assertEquals(0.25, measure("LAA", price), 1e-9, "the locality of the attribute accesses");
        assertEquals(3, measure("ATFD_MAX", shop), "the largest ATFD of the shop");
        assertEquals(1, measure("FDP_MAX", shop), "the largest FDP of the shop");
        assertEquals(0.25, measure("LAA_MIN", shop), 1e-9, "the smallest LAA of the shop");

        // The shop names the goods in a signature and reads the state of the
        // goods, so it is coupled to one type.
        assertEquals(1, measure("CBO", shop), "the coupling of the shop");
        assertEquals(1, measure("FANOUT", shop), "the fan-out of the shop");
        assertEquals(0, measure("FANIN", shop), "the fan-in of the shop");
        assertEquals(1, measure("FANIN", goods), "the fan-in of the goods");

        // The shop reads the state of the goods and names the goods in a
        // signature, but it never calls a member of the goods, so the goods
        // has no client among the types of the project.
        assertEquals(0, measure("CLIENT_CLASSES", goods), "the clients of the goods");
        assertEquals(0, measure("AFFECTED_CALLERS", goods), "the callers of the goods");
    }

    @Test
    @DisplayName("the package holds the two types and depends on nothing")
    void thePackageHoldsTheTwoTypesAndDependsOnNothing() {
        parse();
        var pkg = model.packageByFqn("shop").orElseThrow();
        assertEquals(2, measure("NOC", pkg), "the number of the types of the package");
        assertEquals(2, measure("NOC_TREE", pkg), "the number of the types of the package tree");
        assertEquals(0, measure("CE", pkg), "the packages this one depends on");
        assertEquals(0, measure("CA", pkg), "the packages that depend on this one");
        assertEquals(0.0, measure("IF", pkg), 1e-9, "the instability of the package");
    }

    @Test
    @DisplayName("the measures of the system are the ones counted by hand")
    void theMeasuresOfTheSystemAreTheOnesCountedByHand() {
        parse();
        var system = new SystemEntity(model);
        assertEquals(2, measure("SYS_TYPES", system), "the number of types");
        assertEquals(1, measure("SYS_PACKAGES", system), "the number of packages");
        assertEquals(7, measure("SYS_METHODS", system), "the number of members");
        assertEquals(0, measure("SYS_FREE_FUNCTIONS", system), "the number of free functions");
        assertEquals(0, measure("SYS_GLOBALS", system), "the number of global variables");
        assertEquals(27, measure("SYS_LOC", system), "the length of the system");
        assertEquals(27, measure("SYS_NLOC", system), "the code lines of the system");
        assertEquals(9, measure("SYS_COMPLEXITY", system), "the complexity of the system");
        assertEquals(9.0 / 7.0, measure("SYS_AVG_COMPLEXITY", system), 1e-9, "the average complexity");
        assertEquals(0, measure("SYS_CALLS", system), "the number of calls");
        assertEquals(0.0, measure("SYS_DUPLICATION", system), 1e-9, "the share of the duplicated code");
    }
}
