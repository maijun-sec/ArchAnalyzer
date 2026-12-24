package io.github.maijunsec.archanalyzer.go;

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
 * The ground truth of the measures for the Go frontend.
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
 *   type Shop struct {
 *     Open   int                 // line 13, a public attribute
 *     closed int                 // line 16, a private attribute
 *   }
 *
 *   func NewShop() *Shop {       // lines 36-38
 *     return &amp;Shop{}                // the constructor of the shop
 *   }
 *
 *   func (s *Shop) Price(goods *Goods, limit int) int {   // lines 45-57
 *     result := s.Open            // reads its own attribute
 *     if goods.Count > limit {   // a decision
 *       if goods.Weight > 0 {    // a decision inside the first one
 *         result = result + goods.Price;   // reads a foreign attribute
 *       } else {
 *         result = result - 1;
 *       }
 *     } else {
 *       result = 0;
 *     }
 *     return result;
 *   }
 *
 *   func (s *Shop) Count() {     // lines 63-65
 *     s.closed = s.closed + 1     // writes its own attribute
 *   }
 *
 *   func (s *Shop) ReadOpen() int {   // lines 72-74
 *     return s.Open               // an accessor of its own attribute
 *   }
 * </pre>
 *
 * <p>The expectations of the test are counted from this listing:
 *
 * <ul>
 *   <li>The shop has two attributes: the one that starts with a capital
 *       letter is exported, the other one is not.</li>
 *   <li>The shop has three members. The constructor is not one of them:
 *       Go writes no constructor, so the function that builds the shop
 *       belongs to the package and not to the type.</li>
 *   <li>The method {@code Price} spans thirteen lines and every one of them
 *       carries code. Its complexity is three, because it holds two
 *       decisions, and its nesting is two, because the second decision sits
 *       inside the first one.</li>
 *   <li>The method {@code Count} spans three lines, has the complexity one
 *       and no nesting.</li>
 *   <li>The method {@code ReadOpen} spans three lines and is an accessor:
 *       it reads the attribute {@code Open} of its own type and does
 *       nothing else. Go has no getters, so the decision is made on the
 *       body of the method and not on its name.</li>
 * </ul>
 */
class GoMetricGroundTruthTest {

    private static final Path TRUTH = Path.of("src", "test", "resources", "truth");

    /** The measures of the model. */
    private static final MetricRegistry REGISTRY = Analyzer.defaultMetrics();

    private SystemModel model;
    private MetricContext context;
    private TypeNode shop;
    private TypeNode goods;

    private void parse() {
        model = new GoFrontend().parse(ParseRequest.ofSources(List.of(TRUTH)));
        context = new MetricContext(model);
        // The directory of the file is the package of the file, the way it
        // is in every other language.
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
    @DisplayName("the attributes are the two of the listing, with their visibility")
    void theAttributesAreTheTwoOfTheListing() {
        parse();
        assertEquals(2, shop.fields().size(), "the number of attributes of the shop");
        assertEquals(Visibility.PUBLIC, field(shop, "Open").visibility(), "the open attribute");
        assertEquals(Visibility.PRIVATE, field(shop, "closed").visibility(), "the closed attribute");
        assertEquals(3, goods.fields().size(), "the number of attributes of the goods");
        assertEquals(Visibility.PUBLIC, field(goods, "Count").visibility(), "the count attribute");
    }

    @Test
    @DisplayName("the members are the three of the listing, and the constructor is not one")
    void theMembersAreTheThreeOfTheListing() {
        parse();
        assertEquals(3, shop.members().size(), "the number of members of the shop");
        assertEquals(0, goods.members().size(), "the number of members of the goods");
        assertEquals(2, member(shop, "Price").parameterTypes().size(), "the parameters of Price");
        assertEquals(0, member(shop, "Count").parameterTypes().size(), "the parameters of Count");
        assertEquals(0, member(shop, "ReadOpen").parameterTypes().size(),
                "the parameters of ReadOpen");

        // The function that builds the shop belongs to the package: Go writes
        // no constructor, so the model keeps it where the language has it.
        var pkg = model.packageByFqn("shop").orElseThrow();
        assertEquals(1, pkg.members().size(), "the number of the members of the package");
        assertEquals("NewShop", pkg.members().get(0).simpleName(), "the member of the package");
        assertEquals(true, pkg.members().get(0).isConstructor(),
                "the function that builds the shop is its constructor");
    }

    @Test
    @DisplayName("the complexity is the one counted by hand")
    void theComplexityIsTheOneCountedByHand() {
        parse();
        assertEquals(3, member(shop, "Price").cyclomaticComplexity(), "the complexity of Price");
        assertEquals(1, member(shop, "Count").cyclomaticComplexity(), "the complexity of Count");
        assertEquals(1, member(shop, "ReadOpen").cyclomaticComplexity(),
                "the complexity of ReadOpen");
        assertEquals(2, member(shop, "Price").maxNestingDepth(), "the nesting of Price");
        assertEquals(0, member(shop, "Count").maxNestingDepth(), "the nesting of Count");
    }

    @Test
    @DisplayName("the length of a member is the one counted by hand")
    void theLengthOfAMemberIsTheOneCountedByHand() {
        parse();
        // The method Price spans the thirteen lines from its declaration to
        // its closing brace, and every one of them carries code.
        assertEquals(13, member(shop, "Price").loc(), "the length of Price");
        assertEquals(13, member(shop, "Price").nloc(), "the code lines of Price");
        assertEquals(3, member(shop, "Count").loc(), "the length of Count");
        assertEquals(3, member(shop, "Count").nloc(), "the code lines of Count");
        assertEquals(3, member(shop, "ReadOpen").loc(), "the length of ReadOpen");
    }

    @Test
    @DisplayName("the accessor is the one counted by hand")
    void theAccessorIsTheOneCountedByHand() {
        parse();
        assertEquals(true, member(shop, "ReadOpen").isAccessor(), "ReadOpen is an accessor");
        assertEquals(false, member(shop, "Price").isAccessor(), "Price is not an accessor");
        assertEquals(false, member(shop, "Count").isAccessor(), "Count is not an accessor");
    }

    @Test
    @DisplayName("the measures of the size of the shop are the ones counted by hand")
    void theMeasuresOfTheSizeOfTheShopAreTheOnesCountedByHand() {
        parse();
        assertEquals(3, measure("NOM", shop), "the number of members");
        assertEquals(2, measure("NOA", shop), "the number of attributes");
        assertEquals(1, measure("NPA", shop), "the number of public attributes");
        assertEquals(3, measure("NOPUBM", shop), "the number of public members");
        assertEquals(5, measure("WMC", shop), "the weight of the shop");
        assertEquals(4, measure("WMC_SUB", shop), "the weight without the accessors");
        assertEquals(5, measure("WOC", shop), "the second name of the weight");
        assertEquals(5, measure("CYCLO", shop), "the complexity of the shop");
        // The length of a type is the length of its members: the thirteen
        // lines of the price and three lines for each of the others.
        assertEquals(19, measure("LOC", shop), "the length of the shop");
        assertEquals(19, measure("NLOC", shop), "the code lines of the shop");
        assertEquals(13, measure("MAX_LOC", shop), "the length of the longest member");
        assertEquals(19.0 / 3.0, measure("AVG_LOC", shop), 1e-9, "the average length");
        assertEquals(3, measure("MAX_CYCLO", shop), "the complexity of the most complex member");
        assertEquals(5.0 / 3.0, measure("AVG_CYCLO", shop), 1e-9, "the average complexity");
        assertEquals(2, measure("MAX_NESTING", shop), "the deepest nesting");
        assertEquals(0, measure("NSTATIC", shop), "the number of static members");
        assertEquals(0, measure("NSTATIC_FIELDS", shop), "the number of static attributes");
        assertEquals(1, measure("NOM_ACC", shop), "the number of accessors");
        assertEquals(2, measure("NOM_NONACC", shop), "the number of other members");
    }

    @Test
    @DisplayName("the cohesion of the shop is the one counted by hand")
    void theCohesionOfTheShopIsTheOneCountedByHand() {
        parse();
        // The three members that are neither static nor constructors are the
        // ones the cohesion looks at: Price, Count and ReadOpen. The pairs
        // are three. The pair Price and ReadOpen shares the attribute Open,
        // the other two pairs share nothing, so the tight cohesion is a
        // third.
        assertEquals(1.0 / 3.0, measure("TCC", shop), 1e-9, "the tight cohesion");
        assertEquals(1.0 / 3.0, measure("LCC", shop), 1e-9, "the loose cohesion");
        assertEquals(1, measure("CM_PAIRS", shop), "the number of the related pairs");
        assertEquals(2, measure("CM", shop), "the number of the cohesive members");
        assertEquals(1, measure("NCM", shop), "the number of the other members");
        assertEquals(1.0 - 1.0 / 3.0, measure("LCOM", shop), 1e-9, "the lack of cohesion");
        assertEquals(1.0 / 3.0, measure("LCOM_H", shop), 1e-9,
                "the lack of cohesion of Hitz and Montazeri");
    }

    @Test
    @DisplayName("the coupling of the shop is the one counted by hand")
    void theCouplingOfTheShopIsTheOneCountedByHand() {
        parse();
        // The method Price reads the attribute Open of its own type and the
        // three attributes Count, Weight and Price of the goods. The three
        // foreign attributes come from one type, so the FDP is one, and the
        // LAA is the own attribute over all of them, a quarter.
        BehaviouralNode price = member(shop, "Price");
        assertEquals(3, measure("ATFD", price), "the foreign attributes of Price");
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
        // The three members of the shop and the function that builds it.
        assertEquals(4, measure("SYS_METHODS", system), "the number of members");
        assertEquals(1, measure("SYS_FREE_FUNCTIONS", system), "the number of free functions");
        assertEquals(0, measure("SYS_GLOBALS", system), "the number of global variables");
        assertEquals(22, measure("SYS_LOC", system), "the length of the system");
        assertEquals(22, measure("SYS_NLOC", system), "the code lines of the system");
        assertEquals(6, measure("SYS_COMPLEXITY", system), "the complexity of the system");
        assertEquals(6.0 / 4.0, measure("SYS_AVG_COMPLEXITY", system), 1e-9, "the average complexity");
        assertEquals(0, measure("SYS_CALLS", system), "the number of calls");
        assertEquals(0.0, measure("SYS_DUPLICATION", system), 1e-9, "the share of the duplicated code");
    }
}
