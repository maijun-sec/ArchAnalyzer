package io.github.maijunsec.archanalyzer.kotlin;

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
 * The ground truth of the measures for the Kotlin frontend.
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
 *   class Shop {
 *     val open: Int = 0                // line 14, a public attribute
 *     private var closed: Int = 0       // line 17, a private attribute
 *
 *     fun price(goods: Goods, limit: Int): Int {   // lines 26-38
 *       var result = open              // reads its own attribute
 *       if (goods.count > limit) {     // a decision
 *         if (goods.weight > 0) {      // a decision inside the first one
 *           result = result + goods.price;   // reads a foreign attribute
 *         } else {
 *           result = result - 1;
 *         }
 *       } else {
 *         result = 0;
 *       }
 *       return result;
 *     }
 *
 *     fun count() {                     // lines 46-48
 *       closed = closed + 1;           // writes its own attribute
 *     }
 *
 *     fun readOpen(): Int {             // lines 57-59
 *       return open;                   // reads its own attribute
 *     }
 *   }
 * </pre>
 *
 * <p>The expectations of the test are counted from this listing, and they
 * count the members that Kotlin writes by itself as well:
 *
 * <ul>
 *   <li>The class has two attributes: the property that holds the open
 *       state and the property that holds the closed one. A property that
 *       is not written down is an attribute of its class, and the
 *       accessors that the compiler writes for it are members of the class:
 *       a getter for the open one, a getter and a setter for the closed
 *       one. Those three accessors are the accessors of the class.</li>
 *   <li>The class has a constructor as well, although it writes none down:
 *       the compiler writes one, and the model holds it as a member with no
 *       lines of its own. Seven members in all.</li>
 *   <li>The method {@code price} spans thirteen lines and every one of them
 *       carries code. Its complexity is three, because it holds two
 *       decisions, and its nesting is two, because the second decision sits
 *       inside the first one.</li>
 *   <li>The method {@code count} spans three lines, has the complexity one
 *       and no nesting.</li>
 *   <li>The method {@code readOpen} reads the state of its own class and
 *       does nothing else, but Kotlin does not make a function an accessor
 *       by its name: only a property is one.</li>
 *   <li>The six members that are neither static nor constructors are the
 *       ones the cohesion looks at: the three accessors and the three
 *       functions. The pairs are fifteen. Only the pair price and readOpen
 *       shares an attribute, because the accessors the compiler writes
 *       reach no attribute of their own, so the tight cohesion is a
 *       fifteenth.</li>
 * </ul>
 */
class KotlinMetricGroundTruthTest {

    private static final Path TRUTH = Path.of("src", "test", "resources", "truth");

    /** The measures of the model. */
    private static final MetricRegistry REGISTRY = Analyzer.defaultMetrics();

    private SystemModel model;
    private MetricContext context;
    private TypeNode shop;
    private TypeNode goods;

    private void parse() {
        model = new KotlinFrontend().parse(ParseRequest.ofSources(List.of(TRUTH)));
        context = new MetricContext(model);
        // The package of a Kotlin file is the one the file declares.
        shop = model.typeByFqn("com.example.truth.Shop").orElseThrow();
        goods = model.typeByFqn("com.example.truth.Goods").orElseThrow();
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
        assertEquals(0, model.unresolvedReferences(), "the references that were not found");
        assertEquals(1.0, model.resolutionRatio(), 1e-9, "the share of the resolved references");
    }

    @Test
    @DisplayName("the attributes are the two of the listing, with their visibility")
    void theAttributesAreTheTwoOfTheListing() {
        parse();
        assertEquals(2, shop.fields().size(), "the number of attributes of the shop");
        assertEquals(Visibility.PUBLIC, field(shop, "open").visibility(), "the open attribute");
        assertEquals(Visibility.PRIVATE, field(shop, "closed").visibility(), "the closed attribute");
        assertEquals(false, field(shop, "open").isStatic(), "the open attribute is not static");
        assertEquals(3, goods.fields().size(), "the number of attributes of the goods");
        assertEquals(Visibility.PUBLIC, field(goods, "count").visibility(), "the count attribute");
    }

    @Test
    @DisplayName("the members are the seven of the listing")
    void theMembersAreTheSevenOfTheListing() {
        parse();
        // The constructor the compiler writes, the three accessors it writes
        // for the two properties, and the three functions of the class.
        assertEquals(7, shop.members().size(), "the number of members of the shop");
        assertEquals(5, goods.members().size(), "the number of members of the goods");
        assertEquals(true, member(shop, "Shop").isConstructor(), "the constructor is a constructor");
        assertEquals(0, member(shop, "Shop").loc(), "the constructor has no lines of its own");
        assertEquals(true, member(shop, "getOpen").isAccessor(), "getOpen is an accessor");
        assertEquals(true, member(shop, "getClosed").isAccessor(), "getClosed is an accessor");
        assertEquals(true, member(shop, "setClosed").isAccessor(), "setClosed is an accessor");
        assertEquals(1, member(shop, "setClosed").parameterTypes().size(), "the parameters of setClosed");
        assertEquals(false, member(shop, "readOpen").isAccessor(),
                "a function is not an accessor in Kotlin");
        assertEquals(2, member(shop, "price").parameterTypes().size(), "the parameters of price");
        assertEquals(1, member(goods, "total").parameterTypes().size(), "the parameters of total");
    }

    @Test
    @DisplayName("the complexity is the one counted by hand")
    void theComplexityIsTheOneCountedByHand() {
        parse();
        assertEquals(3, member(shop, "price").cyclomaticComplexity(), "the complexity of price");
        assertEquals(1, member(shop, "count").cyclomaticComplexity(), "the complexity of count");
        assertEquals(1, member(shop, "readOpen").cyclomaticComplexity(), "the complexity of readOpen");
        assertEquals(1, member(shop, "getOpen").cyclomaticComplexity(), "the complexity of getOpen");
        assertEquals(1, member(goods, "total").cyclomaticComplexity(), "the complexity of total");
        assertEquals(2, member(shop, "price").maxNestingDepth(), "the nesting of price");
        assertEquals(0, member(shop, "count").maxNestingDepth(), "the nesting of count");
    }

    @Test
    @DisplayName("the length of a member is the one counted by hand")
    void theLengthOfAMemberIsTheOneCountedByHand() {
        parse();
        // The method price spans the thirteen lines from its declaration to
        // its closing brace, and every one of them carries code. The
        // accessors the compiler writes have the line of their property and
        // nothing else.
        assertEquals(13, member(shop, "price").loc(), "the length of price");
        assertEquals(13, member(shop, "price").nloc(), "the code lines of price");
        assertEquals(3, member(shop, "count").loc(), "the length of count");
        assertEquals(3, member(shop, "count").nloc(), "the code lines of count");
        assertEquals(3, member(shop, "readOpen").loc(), "the length of readOpen");
        assertEquals(1, member(shop, "getOpen").loc(), "the length of getOpen");
        assertEquals(1, member(shop, "getClosed").loc(), "the length of getClosed");
        assertEquals(3, member(goods, "total").loc(), "the length of total");
    }

    @Test
    @DisplayName("the measures of the size of the shop are the ones counted by hand")
    void theMeasuresOfTheSizeOfTheShopAreTheOnesCountedByHand() {
        parse();
        assertEquals(7, measure("NOM", shop), "the number of members");
        assertEquals(2, measure("NOA", shop), "the number of attributes");
        assertEquals(1, measure("NPA", shop), "the number of public attributes");
        assertEquals(7, measure("NOPUBM", shop), "the number of public members");
        // The weight is the sum of the complexities of the members: the
        // constructor, the three accessors and the three functions.
        assertEquals(9, measure("WMC", shop), "the weight of the shop");
        assertEquals(6, measure("WMC_SUB", shop), "the weight without the accessors");
        assertEquals(9, measure("WOC", shop), "the second name of the weight");
        assertEquals(9, measure("CYCLO", shop), "the complexity of the shop");
        // The length of a type is the length of its members: thirteen lines
        // for the price, three for each of the two functions, one for each
        // of the three accessors, and none for the constructor.
        assertEquals(22, measure("LOC", shop), "the length of the shop");
        assertEquals(22, measure("NLOC", shop), "the code lines of the shop");
        assertEquals(13, measure("MAX_LOC", shop), "the length of the longest member");
        assertEquals(22.0 / 7.0, measure("AVG_LOC", shop), 1e-9, "the average length");
        assertEquals(3, measure("MAX_CYCLO", shop), "the complexity of the most complex member");
        assertEquals(9.0 / 7.0, measure("AVG_CYCLO", shop), 1e-9, "the average complexity");
        assertEquals(2, measure("MAX_NESTING", shop), "the deepest nesting");
        assertEquals(0, measure("NSTATIC", shop), "the number of static members");
        assertEquals(0, measure("NSTATIC_FIELDS", shop), "the number of static attributes");
        assertEquals(3, measure("NOM_ACC", shop), "the number of accessors");
        assertEquals(4, measure("NOM_NONACC", shop), "the number of other members");
    }

    @Test
    @DisplayName("the cohesion of the shop is the one counted by hand")
    void theCohesionOfTheShopIsTheOneCountedByHand() {
        parse();
        // The six members that are neither static nor constructors are the
        // ones the cohesion looks at: the three accessors and the three
        // functions. The pairs are fifteen.
        //
        // The accessor of a property reads the property it serves, so the
        // getter of open and the getter of closed reach the data of their
        // own class. The pairs that share an attribute are therefore six:
        // getOpen with price, getOpen with readOpen, getClosed with
        // setClosed, getClosed with count, setClosed with count and price
        // with readOpen.
        assertEquals(6.0 / 15.0, measure("TCC", shop), 1e-9, "the tight cohesion");
        assertEquals(6.0 / 15.0, measure("LCC", shop), 1e-9, "the loose cohesion");
        assertEquals(6, measure("CM_PAIRS", shop), "the number of the related pairs");
        assertEquals(6, measure("CM", shop), "the number of the cohesive members");
        assertEquals(0, measure("NCM", shop), "the number of the other members");
        assertEquals(1.0 - 6.0 / 15.0, measure("LCOM", shop), 1e-9, "the lack of cohesion");
        assertEquals(0.0, measure("LCOM_H", shop), 1e-9,
                "the lack of cohesion of Hitz and Montazeri");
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
        var pkg = model.packageByFqn("com.example.truth").orElseThrow();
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
        assertEquals(7 + 5, measure("SYS_METHODS", system), "the number of members");
        assertEquals(0, measure("SYS_FREE_FUNCTIONS", system), "the number of free functions");
        assertEquals(0, measure("SYS_GLOBALS", system), "the number of global variables");
        assertEquals(28, measure("SYS_LOC", system), "the length of the system");
        assertEquals(28, measure("SYS_NLOC", system), "the code lines of the system");
        assertEquals(14, measure("SYS_COMPLEXITY", system), "the complexity of the system");
        assertEquals(14.0 / 12.0, measure("SYS_AVG_COMPLEXITY", system), 1e-9, "the average complexity");
        assertEquals(0, measure("SYS_CALLS", system), "the number of calls");
        assertEquals(0.0, measure("SYS_DUPLICATION", system), 1e-9, "the share of the duplicated code");
    }
}
