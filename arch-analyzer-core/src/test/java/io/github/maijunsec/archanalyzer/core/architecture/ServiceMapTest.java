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

package io.github.maijunsec.archanalyzer.core.architecture;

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

import java.io.StringReader;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The architecture a project declares, and the map that is drawn from it.
 *
 * <p>The model of the tool knows packages and types. It cannot know that a
 * group of packages is a service, because only the project knows that. So
 * the project declares its services and its databases, and the tool draws
 * the map of what it was told. The tests pin down that the map comes from
 * the declaration and from the relations of the model, and that what the
 * map does not know is said out loud.
 */
class ServiceMapTest {

    private static final String SHOP = "shop-service";
    private static final String WAREHOUSE = "warehouse-service";
    private static final String ORDERS_DB = "orders-db";

    @Test
    @DisplayName("the packages of the model belong to the service that claims them")
    void thePackagesBelongToTheServiceThatClaimsThem() {
        ServiceTopology topology = ServiceTopology.of(model(), config());

        ServiceTopology.ServiceNode shop = service(topology, SHOP);
        assertTrue(shop.packages().contains("com.example.shop"),
                "the package of the service belongs to it");
        assertTrue(shop.packages().contains("com.example.shop.api"),
                "the package below the service belongs to it as well");
        assertTrue(shop.packages().contains("com.example.shop.store"),
                "the package that talks to the database belongs to it");
        assertFalse(shop.packages().contains("com.example.warehouse"),
                "the package of the other service does not belong to it");
        assertEquals(3, shop.packages().size(), "the service holds three packages");
    }

    @Test
    @DisplayName("the edges between the services come from the relations of the model")
    void theEdgesComeFromTheRelations() {
        ServiceTopology topology = ServiceTopology.of(model(), config());

        ServiceTopology.Edge toWarehouse = edge(topology.serviceEdges(), SHOP, WAREHOUSE);
        assertEquals(1, toWarehouse.weight(), "one relation is behind the edge");
        assertTrue(toWarehouse.kinds().containsKey(RelationKind.CALL),
                "the relation is a call");
        assertEquals(List.of(WAREHOUSE), topology.dependenciesOf(SHOP),
                "the shop uses the warehouse");
        assertEquals(List.of(SHOP), topology.consumersOf(WAREHOUSE),
                "the warehouse is used by the shop");
    }

    @Test
    @DisplayName("the service that reaches a database is the one that owns its packages")
    void theServiceThatReachesADatabaseIsTheOneThatOwnsIt() {
        ServiceTopology topology = ServiceTopology.of(model(), config());

        ServiceTopology.Edge edge = edge(topology.databaseEdges(), SHOP, ORDERS_DB);
        assertEquals(1, edge.weight(), "one package talks to the database");
        assertEquals(List.of(SHOP), topology.databases().get(0).services(),
                "the shop reaches the database");
        assertEquals(List.of("com.example.shop.store"),
                topology.databases().get(0).packages(),
                "the package that talks to it is named");
    }

    @Test
    @DisplayName("a package that no service claims is named")
    void aPackageThatNoServiceClaimsIsNamed() {
        ServiceTopology topology = ServiceTopology.of(model(), config());

        assertEquals(List.of("com.example.shared"),
                topology.unassignedPackages(),
                "the package that belongs to no service is named");
    }

    @Test
    @DisplayName("a package the declaration names and the model does not have is named")
    void aPackageTheDeclarationNamesAndTheModelDoesNotHaveIsNamed() {
        ArchitectureConfig config = new ArchitectureConfig(
                ArchitectureConfig.CyclicDependencies.defaults(),
                List.of(new ArchitectureConfig.Service(SHOP,
                        List.of("com.example.ordr"), List.of(), "")),
                List.of());

        ServiceTopology topology = ServiceTopology.of(model(), config);

        assertEquals(List.of(SHOP + ": com.example.ordr"), topology.missingPackages(),
                "the package that the model does not have is named");
    }

    @Test
    @DisplayName("the graph of the services holds the services and their edges")
    void theGraphOfTheServicesHoldsTheServices() {
        ServiceTopology topology = ServiceTopology.of(model(), config());

        DependencyGraph graph = DependencyGraph.of(model(),
                DependencyGraph.Level.SERVICE, topology);

        assertEquals(2, graph.nodes().size(), "one node per service");
        assertEquals(2, graph.edges().size(), "one edge per dependency between services");
        assertEquals("SERVICE", graph.nodes().get(0).kind(), "the nodes are services");
        assertEquals(DependencyGraph.Level.SERVICE, graph.level(), "the level is the one asked for");
        assertTrue(graph.nodes().get(0).inCycle(),
                "the two services depend on each other, so they are in a cycle");
    }

    @Test
    @DisplayName("the graph of the containers holds the databases as well")
    void theGraphOfTheContainersHoldsTheDatabases() {
        ServiceTopology topology = ServiceTopology.of(model(), config());

        DependencyGraph graph = DependencyGraph.of(model(),
                DependencyGraph.Level.CONTAINER, topology);

        assertEquals(3, graph.nodes().size(), "two services and one database");
        assertEquals(3, graph.edges().size(), "two edges between the services, one to the database");
        boolean foundDatabase = false;
        for (DependencyGraph.Node node : graph.nodes()) {
            if (ORDERS_DB.equals(node.id())) {
                foundDatabase = true;
                assertEquals("DATABASE", node.kind(), "the database is a database");
            }
        }
        assertTrue(foundDatabase, "the database is a node of the graph");
    }

    @Test
    @DisplayName("the service level needs the declared architecture")
    void theServiceLevelNeedsTheDeclaredArchitecture() {
        IllegalArgumentException refused = assertThrows(IllegalArgumentException.class,
                () -> DependencyGraph.of(model(), DependencyGraph.Level.SERVICE));

        assertTrue(refused.getMessage().contains("declared architecture"),
                "the message says what is missing: " + refused.getMessage());
    }

    @Test
    @DisplayName("the declaration is read from the architecture file")
    void theDeclarationIsReadFromTheArchitectureFile() {
        String yaml = """
                architecture:
                  cyclicDependencies:
                    enabled: true
                    minCycleSize: 3
                    severity: HIGH
                    score: 4.0
                  services:
                    - name: shop
                      description: The shop
                      packages:
                        - com.example.shop
                      exposes:
                        - POST /orders
                  databases:
                    - name: orders-db
                      kind: mysql
                      packages:
                        - com.example.shop.store
                """;

        ArchitectureConfig config = ArchitectureConfig.load(new StringReader(yaml));

        assertEquals(3, config.cyclicDependencies().minCycleSize(),
                "the thresholds of the architecture layer are read as well");
        assertEquals(1, config.services().size(), "the service is read");
        ArchitectureConfig.Service service = config.services().get(0);
        assertEquals("shop", service.name(), "the service has the name it was given");
        assertEquals("The shop", service.description(), "the service has its description");
        assertEquals(List.of("com.example.shop"), service.packages(), "the packages are read");
        assertEquals(List.of("POST /orders"), service.exposes(), "the interfaces are read");
        assertEquals(1, config.databases().size(), "the database is read");
        assertEquals("mysql", config.databases().get(0).kind(), "the kind of the database is read");
    }

    @Test
    @DisplayName("a declaration that says the same thing twice is refused")
    void aDeclarationThatSaysTheSameThingTwiceIsRefused() {
        String yaml = """
                architecture:
                  services:
                    - name: shop
                      packages:
                        - com.example.shop
                    - name: shop
                      packages:
                        - com.example.warehouse
                """;

        IllegalArgumentException refused = assertThrows(IllegalArgumentException.class,
                () -> ArchitectureConfig.load(new StringReader(yaml)));

        assertTrue(refused.getMessage().contains("shop"),
                "the message names the service that is declared twice: "
                        + refused.getMessage());
    }

    @Test
    @DisplayName("a project that declares nothing has an empty map")
    void aProjectThatDeclaresNothingHasAnEmptyMap() {
        ServiceTopology topology = ServiceTopology.of(model(), ArchitectureConfig.defaults());

        assertTrue(topology.isEmpty(), "the map holds nothing");
        assertEquals(0, topology.serviceEdges().size(), "there are no edges");
        assertEquals(5, topology.unassignedPackages().size(),
                "every package of the model belongs to no service");
    }

    // ---- the fixtures -------------------------------------------------------

    /** The declaration of the two services and the one database. */
    private static ArchitectureConfig config() {
        return new ArchitectureConfig(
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
                                "The orders")));
    }

    /** The service of the given name. */
    private static ServiceTopology.ServiceNode service(ServiceTopology topology, String name) {
        for (ServiceTopology.ServiceNode service : topology.services()) {
            if (service.name().equals(name)) {
                return service;
            }
        }
        throw new AssertionError("the map has no service " + name);
    }

    /** The edge between the two given names. */
    private static ServiceTopology.Edge edge(List<ServiceTopology.Edge> edges,
                                              String from,
                                              String to) {
        for (ServiceTopology.Edge edge : edges) {
            if (edge.from().equals(from) && edge.to().equals(to)) {
                return edge;
            }
        }
        throw new AssertionError("the map has no edge " + from + " -> " + to);
    }

    /** Four packages: two of them are services, one is shared, one is a store. */
    private static SystemModel model() {
        SystemModel model = new SystemModel("service-fixture", "java", CommentStyle.C_LIKE);
        TypeNode shop = type(model, "com.example.shop", "Shop");
        type(model, "com.example.shop.api", "Api");
        type(model, "com.example.shop.store", "Store");
        TypeNode warehouse = type(model, "com.example.warehouse", "Warehouse");
        type(model, "com.example.shared", "Shared");
        model.addRelation(new Relation(RelationKind.CALL, shop, warehouse));
        model.addRelation(new Relation(RelationKind.REFER, warehouse, shop));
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
        assertNotNull(type);
        return type;
    }
}
