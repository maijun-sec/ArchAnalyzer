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

package io.github.maijunsec.archanalyzer.core.report;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.maijunsec.archanalyzer.core.analysis.AnalysisResult;
import io.github.maijunsec.archanalyzer.core.analysis.Analyzer;
import io.github.maijunsec.archanalyzer.core.architecture.ArchitectureConfig;
import io.github.maijunsec.archanalyzer.core.architecture.DependencyGraph;
import io.github.maijunsec.archanalyzer.core.architecture.ServiceTopology;
import io.github.maijunsec.archanalyzer.core.frontend.CommentStyle;
import io.github.maijunsec.archanalyzer.core.model.BehaviouralNode;
import io.github.maijunsec.archanalyzer.core.model.PackageNode;
import io.github.maijunsec.archanalyzer.core.model.Relation;
import io.github.maijunsec.archanalyzer.core.model.RelationKind;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeKind;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The service map and the database map in the report of the tool.
 *
 * <p>The report is the place where a team looks at its architecture, and
 * the map of the services is a part of it: which service exists, what it
 * offers, which service uses it, and which database it reaches. The tests
 * pin down that the report carries that map, and that it says what it does
 * not know.
 */
class ServiceMapReportTest {

    private static final String SHOP = "shop-service";
    private static final String WAREHOUSE = "warehouse-service";
    private static final String ORDERS_DB = "orders-db";

    @Test
    @DisplayName("the report has a section for the service map")
    void theReportHasASectionForTheServiceMap() {
        String page = page();

        assertTrue(page.contains("<h2>Service map</h2>"), "the section is there");
        assertTrue(page.contains("id=\"services\""), "the section has a name of its own");
        assertTrue(page.contains(SHOP), "the service is named");
        assertTrue(page.contains(WAREHOUSE), "the other service is named as well");
    }

    @Test
    @DisplayName("the report says what a service offers and who uses it")
    void theReportSaysWhatAServiceOffers() {
        String page = page();

        assertTrue(page.contains("POST /orders"), "the interface of the service is named");
        assertTrue(page.contains("The shop"), "the description of the service is named");
    }

    @Test
    @DisplayName("the report says which service uses which")
    void theReportSaysWhichServiceUsesWhich() {
        String page = page();

        assertTrue(page.contains("Service dependencies"),
                "the dependencies of the services are in a table of their own");
        assertTrue(page.contains("kind-call"), "the kinds of the edges are named");
    }

    @Test
    @DisplayName("the report has a section for the database map")
    void theReportHasASectionForTheDatabaseMap() {
        String page = page();

        assertTrue(page.contains("<h2>Database map</h2>"), "the section is there");
        assertTrue(page.contains("id=\"databases\""), "the section has a name of its own");
        assertTrue(page.contains(ORDERS_DB), "the database is named");
        assertTrue(page.contains("mysql"), "the kind of the database is named");
    }

    @Test
    @DisplayName("the report says what the map does not cover")
    void theReportSaysWhatTheMapDoesNotCover() {
        String page = page();

        assertTrue(page.contains("belong to no declared service"),
                "the packages that belong to no service are counted");
    }

    @Test
    @DisplayName("the report says when the project declares no service")
    void theReportSaysWhenTheProjectDeclaresNoService() {
        AnalysisResult result = new Analyzer(List.of()).analyze(model());
        String page = new HtmlReportWriter("", DependencyGraph.Level.PACKAGE)
                .toHtml(result);

        assertTrue(page.contains("The project declares no service"),
                "the report says that there is no map");
        assertTrue(page.contains("The project declares no database"),
                "the report says that there is no database map");
    }

    @Test
    @DisplayName("the JSON report carries the services and the databases")
    void theJsonReportCarriesTheServicesAndTheDatabases() throws Exception {
        AnalysisResult result = new Analyzer(List.of()).analyze(model());
        String json = new ReportWriter().toJson(result, topology());

        JsonNode root = new ObjectMapper().readTree(json);
        JsonNode services = root.get("services");
        assertEquals(2, services.get("declared").size(), "both services are in the report");
        JsonNode shop = services.get("declared").get(0);
        assertEquals(SHOP, shop.get("name").asText(), "the service is named");
        assertEquals("POST /orders", shop.get("exposes").get(0).asText(),
                "the interface of the service is carried");
        assertEquals(1, shop.get("uses").size(), "the service uses another one");
        assertEquals(1, services.get("edges").size(), "the edge between the services is carried");
        assertEquals("com.example.shared",
                services.get("unassignedPackages").get(0).asText(),
                "the package that belongs to no service is carried");

        JsonNode databases = root.get("databases");
        assertEquals(1, databases.get("declared").size(), "the database is in the report");
        assertEquals(ORDERS_DB, databases.get("declared").get(0).get("name").asText(),
                "the database is named");
        assertEquals("mysql", databases.get("declared").get(0).get("kind").asText(),
                "the kind of the database is carried");
        assertEquals(1, databases.get("edges").size(), "the edge to the database is carried");
    }

    // ---- the fixtures -------------------------------------------------------

    /** The page of the report of the declared architecture. */
    private static String page() {
        AnalysisResult result = new Analyzer(List.of()).analyze(model());
        return new HtmlReportWriter("", DependencyGraph.Level.PACKAGE, topology())
                .toHtml(result);
    }

    /** The map of the declared architecture. */
    private static ServiceTopology topology() {
        return ServiceTopology.of(model(), new ArchitectureConfig(
                ArchitectureConfig.CyclicDependencies.defaults(),
                List.of(
                        new ArchitectureConfig.Service(SHOP,
                                List.of("com.example.shop"),
                                List.of("POST /orders"),
                                "The shop"),
                        new ArchitectureConfig.Service(WAREHOUSE,
                                List.of("com.example.warehouse"),
                                List.of(),
                                "The warehouse")),
                List.of(
                        new ArchitectureConfig.Database(ORDERS_DB, "mysql",
                                List.of("com.example.shop.store"),
                                "The orders"))));
    }

    /** Three packages: two of them are services, one belongs to no service. */
    private static SystemModel model() {
        SystemModel model = new SystemModel("service-fixture", "java", CommentStyle.C_LIKE);
        TypeNode shop = type(model, "com.example.shop", "Shop");
        type(model, "com.example.shop.store", "Store");
        TypeNode warehouse = type(model, "com.example.warehouse", "Warehouse");
        type(model, "com.example.shared", "Shared");
        model.addRelation(new Relation(RelationKind.CALL, shop, warehouse));
        return model;
    }

    /** A type in a package of its own. */
    private static TypeNode type(SystemModel model, String fqn, String name) {
        PackageNode pkg = new PackageNode(fqn, fqn.substring(fqn.lastIndexOf('.') + 1),
                PackageNode.Kind.PACKAGE, null, fqn + "/" + name + ".java", 1, 40);
        model.addPackage(pkg);
        TypeNode type = new TypeNode(fqn + "." + name, name, TypeKind.CLASS,
                false, pkg, pkg.sourceFile(), 1, 40);
        type.addMember(new BehaviouralNode(fqn + "." + name + ".run", "run",
                type, pkg, pkg.sourceFile(), 3, 5, 1, 3, 3, false, false, true));
        model.addType(type);
        pkg.addType(type);
        return type;
    }
}
