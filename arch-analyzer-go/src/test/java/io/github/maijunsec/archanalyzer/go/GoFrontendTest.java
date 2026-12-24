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

package io.github.maijunsec.archanalyzer.go;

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
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests for the Go frontend: the identity of the frontend, the shape of the
 * model it builds and the completeness of that model.
 */
class GoFrontendTest {

    private static final Path SAMPLE = Path.of("src", "test", "resources", "sample");

    private SystemModel model() {
        return new GoFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    @Test
    @DisplayName("the frontend announces itself")
    void theFrontendAnnouncesItself() {
        GoFrontend frontend = new GoFrontend();
        assertEquals("go", frontend.languageId());
        assertFalse(frontend.displayName().isBlank());
        assertEquals(CommentStyle.C_LIKE, frontend.commentStyle());
    }

    @Test
    @DisplayName("the frontend ships a rule set")
    void theFrontendShipsRules() {
        assertEquals(35, new GoFrontend().defaultRules().size());
    }

    @Test
    @DisplayName("a directory of Go files becomes one package")
    void aDirectoryBecomesAPackage() {
        SystemModel model = model();
        List<String> names = model.packages().stream().map(PackageNode::fqn).sorted().toList();
        assertEquals(List.of("alpha.stock", "beta.stock", "billing", "clean", "shop"), names);
    }

    @Test
    @DisplayName("two packages of the same name are kept apart")
    void twoPackagesOfTheSameNameAreKeptApart() {
        SystemModel model = model();
        // Both directories of the sample declare the package "stock", and the
        // model keeps the two of them apart.
        assertNotNull(model.packageByFqn("alpha.stock").orElse(null));
        assertNotNull(model.packageByFqn("beta.stock").orElse(null));
        assertEquals("stock", model.packageByFqn("alpha.stock").orElseThrow().simpleName());
        assertEquals("stock", model.packageByFqn("beta.stock").orElseThrow().simpleName());
        assertEquals(2, model.typesBySimpleName("Part").size(),
                "the two Part types belong to two packages");
        assertNotNull(model.typeByFqn("alpha.stock.Part").orElse(null));
        assertNotNull(model.typeByFqn("beta.stock.Part").orElse(null));
    }

    @Test
    @DisplayName("a structure is a type, and an interface is a type as well")
    void structuresAndInterfacesAreTypes() {
        SystemModel model = model();
        TypeNode order = model.typeByFqn("shop.Order").orElseThrow();
        assertEquals(TypeKind.STRUCT, order.kind());
        assertFalse(order.isAbstract());

        TypeNode pricer = model.typeByFqn("shop.Pricer").orElseThrow();
        assertEquals(TypeKind.INTERFACE, pricer.kind());
        assertTrue(pricer.isAbstract());
    }

    @Test
    @DisplayName("the fields of a structure are the attributes of its type")
    void theFieldsOfAStructureAreAttributes() {
        SystemModel model = model();
        TypeNode order = model.typeByFqn("shop.Order").orElseThrow();
        assertEquals(8, order.fields().size());
        List<String> names = order.fields().stream()
                .map(StructuralNode::simpleName).sorted().toList();
        assertEquals(List.of("Created", "Currency", "Customer", "ID", "Items", "Paid",
                "Status", "Total"), names);
    }

    @Test
    @DisplayName("a method with a receiver belongs to its type")
    void aMethodWithAReceiverBelongsToItsType() {
        SystemModel model = model();
        TypeNode engine = model.typeByFqn("shop.ShopEngine").orElseThrow();
        assertEquals(7, engine.members().size());
        BehaviouralNode quote = engine.members().stream()
                .filter(member -> member.simpleName().equals("Quote"))
                .findFirst().orElseThrow();
        assertEquals("shop.ShopEngine.Quote(5)", quote.fqn());
        assertFalse(quote.isStatic());
        assertTrue(quote.isPublic());
        assertEquals(5, quote.parameterTypes().size());
    }

    @Test
    @DisplayName("a function without a receiver belongs to its package")
    void aFunctionWithoutAReceiverBelongsToItsPackage() {
        SystemModel model = model();
        PackageNode shop = model.packageByFqn("shop").orElseThrow();
        List<String> names = shop.members().stream()
                .map(BehaviouralNode::simpleName).sorted().toList();
        assertEquals(List.of("Describe", "NewRepository", "Slug"), names);
        // The variables of the package are the globals of the package.
        assertEquals(List.of("DefaultCurrency", "ErrNotFound", "MaxItems"),
                shop.fields().stream().map(StructuralNode::simpleName).sorted().toList());
    }

    @Test
    @DisplayName("the model carries the four kinds of edge")
    void theModelCarriesTheFourKindsOfEdge() {
        SystemModel model = model();
        Map<RelationKind, Integer> counts = new EnumMap<>(RelationKind.class);
        for (Relation relation : model.relations()) {
            counts.merge(relation.kind(), 1, Integer::sum);
        }
        assertTrue(counts.get(RelationKind.ACCESS) > 0, "no access edge");
        assertTrue(counts.get(RelationKind.CALL) > 0, "no call edge");
        assertTrue(counts.get(RelationKind.REFER) > 0, "no reference edge");
        assertTrue(counts.get(RelationKind.INHERIT) > 0, "no inheritance edge");
    }

    @Test
    @DisplayName("an interface that embeds another one is an inheritance edge")
    void anEmbeddedInterfaceIsAnInheritanceEdge() {
        SystemModel model = model();
        TypeNode full = model.typeByFqn("shop.FullReader").orElseThrow();
        assertEquals(1, full.superTypes().size());
        assertEquals("shop.StockReader", full.superTypes().iterator().next().fqn());
    }

    @Test
    @DisplayName("the model of the sample is complete")
    void theModelOfTheSampleIsComplete() {
        SystemModel model = model();
        // The two satisfactions of the clean package count as two references
        // more: the rectangle and the square implement the shape of the
        // clean package without ever naming it.
        assertEquals(199, model.totalReferences());
        // A type of the standard library is not a gap of the model: the
        // model of the project does not miss it. Only a type that a package
        // of the project should hold and does not is counted as a gap, and
        // the other frontends count it the same way.
        assertEquals(0, model.unresolvedReferences());
        assertEquals(1.0, model.resolutionRatio(), 1e-9);

        // Every kind of reference is counted apart, so that the report can
        // say how far the numbers of the measures that rest on it can be
        // trusted.
        assertEquals(76, model.referenceCounts(ReferenceKind.TYPE).total());
        assertEquals(104, model.referenceCounts(ReferenceKind.FIELD).total());
        assertEquals(10, model.referenceCounts(ReferenceKind.CALL).total());
        // The four embeddings of interfaces, plus the two types of the
        // clean package that satisfy the shape it declares.
        assertEquals(6, model.referenceCounts(ReferenceKind.INHERIT).total());
        // The three reads of a global variable of the package: the currency
        // of the shop is read twice and its error once.
        assertEquals(3, model.referenceCounts(ReferenceKind.GLOBAL).total());
    }
}
