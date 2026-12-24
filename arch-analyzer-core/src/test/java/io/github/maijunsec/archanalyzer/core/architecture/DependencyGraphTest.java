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

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The dependency graph and its drawing.
 *
 * <p>The graph is what the dependency map of the tool shows. If it is wrong,
 * the picture is a picture of something else, so the shape of the graph and
 * the shape of the drawing are pinned down here.
 */
class DependencyGraphTest {

    private static final String APP = "com.example.app";
    private static final String DOMAIN = "com.example.domain";
    private static final String INFRA = "com.example.infra";

    @Test
    @DisplayName("the package graph holds the dependencies of the model")
    void thePackageGraphHoldsTheDependencies() {
        DependencyGraph graph = DependencyGraph.of(chain(), DependencyGraph.Level.PACKAGE);

        assertEquals(3, graph.nodes().size(), "one node per package");
        assertEquals(2, graph.edges().size(), "one edge per dependency between packages");

        DependencyGraph.Node app = node(graph, APP);
        assertEquals(1, app.fanIn(), "the app package is depended upon by the domain");
        assertEquals(0, app.fanOut(), "the app package depends on nothing");
        assertFalse(app.inCycle(), "the chain has no cycle");

        DependencyGraph.Node domain = node(graph, DOMAIN);
        assertEquals(1, domain.fanIn(), "the domain package is depended upon by the infra");
        assertEquals(1, domain.fanOut(), "the domain package depends on the app");

        DependencyGraph.Node infra = node(graph, INFRA);
        assertEquals(0, infra.fanIn(), "nothing depends on the infra package");
        assertEquals(1, infra.fanOut(), "the infra package depends on the domain");
    }

    @Test
    @DisplayName("the edge of the graph carries the kinds of the relations behind it")
    void theEdgeCarriesTheKinds() {
        DependencyGraph graph = DependencyGraph.of(chain(), DependencyGraph.Level.PACKAGE);

        DependencyGraph.Edge edge = edge(graph, DOMAIN, APP);
        assertEquals(1, edge.weight(), "one relation is behind the edge");
        assertTrue(edge.kinds().containsKey(RelationKind.REFER), "the relation is a reference");
        assertEquals(RelationKind.REFER, edge.primaryKind(), "the reference names the edge");
        assertEquals(List.of("REFER"), edge.kindNames(), "the kinds are named for the page");
    }

    @Test
    @DisplayName("the graph finds the cycle of the packages")
    void theGraphFindsTheCycle() {
        DependencyGraph graph = DependencyGraph.of(cyclic(), DependencyGraph.Level.PACKAGE);

        assertEquals(1, graph.cycles().size(), "the three packages form one cycle");
        List<String> cycle = graph.cycles().get(0);
        assertEquals(3, cycle.size(), "every package of the cycle is a member of it");
        assertTrue(cycle.contains(APP), "the app package is in the cycle: " + cycle);
        assertTrue(cycle.contains(DOMAIN), "the domain package is in the cycle: " + cycle);
        assertTrue(cycle.contains(INFRA), "the infra package is in the cycle: " + cycle);

        for (DependencyGraph.Node node : graph.nodes()) {
            assertTrue(node.inCycle(), "the node is in the cycle: " + node.id());
        }
    }

    @Test
    @DisplayName("an edge closes a cycle only when it does")
    void anEdgeClosesACycleOnlyWhenItDoes() {
        DependencyGraph chain = DependencyGraph.of(chain(), DependencyGraph.Level.PACKAGE);

        assertFalse(chain.edgeInCycle(DOMAIN, APP),
                "the edge of a chain does not close a cycle");
        assertFalse(chain.edgeInCycle(INFRA, DOMAIN),
                "the edge of a chain does not close a cycle");

        DependencyGraph cyclic = DependencyGraph.of(cyclic(), DependencyGraph.Level.PACKAGE);

        assertTrue(cyclic.edgeInCycle(DOMAIN, APP), "the edge of the cycle closes it");
        assertTrue(cyclic.edgeInCycle(INFRA, DOMAIN), "the edge of the cycle closes it");
        assertTrue(cyclic.edgeInCycle(APP, INFRA), "the edge of the cycle closes it");
    }

    @Test
    @DisplayName("the type graph holds the types of the model")
    void theTypeGraphHoldsTheTypes() {
        DependencyGraph graph = DependencyGraph.of(chain(), DependencyGraph.Level.TYPE);

        assertEquals(3, graph.nodes().size(), "one node per type");
        assertEquals(2, graph.edges().size(), "one edge per dependency between types");
        assertEquals(DependencyGraph.Level.TYPE, graph.level(), "the level is the one asked for");
    }

    @Test
    @DisplayName("the hubs of the graph are the nodes that are coupled the most")
    void theHubsAreTheMostCoupledNodes() {
        DependencyGraph graph = DependencyGraph.of(chain(), DependencyGraph.Level.PACKAGE);

        List<DependencyGraph.Node> hubs = graph.hubs(3);
        assertEquals(3, hubs.size(), "the graph has three nodes");
        assertEquals(DOMAIN, hubs.get(0).id(),
                "the domain package depends on one package and is depended upon by one");
    }

    @Test
    @DisplayName("the layers of the drawing follow the direction of the dependencies")
    void theLayersFollowTheDependencies() {
        DependencyGraph graph = DependencyGraph.of(chain(), DependencyGraph.Level.PACKAGE);
        DependencyGraphLayout.Drawing drawing = DependencyGraphLayout.draw(graph);

        assertEquals(3, drawing.layers(), "the chain has three layers");
        assertEquals(0, drawing.of(APP).layer(), "the app package is depended upon by nobody");
        assertEquals(1, drawing.of(DOMAIN).layer(), "the domain package is one layer down");
        assertEquals(2, drawing.of(INFRA).layer(), "the infra package is two layers down");
    }

    @Test
    @DisplayName("the drawing is the same every time")
    void theDrawingIsTheSameEveryTime() {
        DependencyGraph graph = DependencyGraph.of(cyclic(), DependencyGraph.Level.PACKAGE);

        DependencyGraphLayout.Drawing first = DependencyGraphLayout.draw(graph);
        DependencyGraphLayout.Drawing second = DependencyGraphLayout.draw(graph);

        assertEquals(first.placements(), second.placements(),
                "the drawing of a graph does not change between two runs");
        assertEquals(first.width(), second.width(), "the width does not change either");
        assertEquals(first.height(), second.height(), "the height does not change either");
    }

    @Test
    @DisplayName("every node of the graph is drawn inside the drawing")
    void everyNodeIsDrawn() {
        DependencyGraph graph = DependencyGraph.of(cyclic(), DependencyGraph.Level.PACKAGE);
        DependencyGraphLayout.Drawing drawing = DependencyGraphLayout.draw(graph);

        for (DependencyGraph.Node node : graph.nodes()) {
            DependencyGraphLayout.Placement place = drawing.of(node.id());
            assertNotNull(place, "the node is drawn: " + node.id());
            assertTrue(place.x() >= 0, "the node is inside the drawing: " + node.id());
            assertTrue(place.x() + place.width() <= drawing.width(),
                    "the node does not stick out on the right: " + node.id());
            assertTrue(place.y() >= 0, "the node is inside the drawing: " + node.id());
            assertTrue(place.y() + place.height() <= drawing.height(),
                    "the node does not stick out at the bottom: " + node.id());
        }
    }

    @Test
    @DisplayName("the nodes of a cycle share a layer")
    void theNodesOfACycleShareALayer() {
        DependencyGraph graph = DependencyGraph.of(cyclic(), DependencyGraph.Level.PACKAGE);
        DependencyGraphLayout.Drawing drawing = DependencyGraphLayout.draw(graph);

        int layer = drawing.of(APP).layer();
        assertEquals(layer, drawing.of(DOMAIN).layer(),
                "the members of a cycle have no place above one another");
        assertEquals(layer, drawing.of(INFRA).layer(),
                "the members of a cycle have no place above one another");
    }

    @Test
    @DisplayName("the level is read from the command line")
    void theLevelIsReadFromTheCommandLine() {
        assertEquals(DependencyGraph.Level.PACKAGE, DependencyGraph.Level.parse("package"));
        assertEquals(DependencyGraph.Level.PACKAGE, DependencyGraph.Level.parse("PACKAGES"));
        assertEquals(DependencyGraph.Level.TYPE, DependencyGraph.Level.parse("type"));
        assertEquals(DependencyGraph.Level.PACKAGE, DependencyGraph.Level.parse(null));
        assertEquals(DependencyGraph.Level.PACKAGE, DependencyGraph.Level.parse("  "));
        try {
            DependencyGraph.Level.parse("module");
            assertTrue(false, "an unknown level is refused");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("module"),
                    "the message names the level that was not understood");
        }
    }

    // ---- the models ---------------------------------------------------------

    private static DependencyGraph.Node node(DependencyGraph graph, String id) {
        for (DependencyGraph.Node node : graph.nodes()) {
            if (node.id().equals(id)) {
                return node;
            }
        }
        throw new AssertionError("the graph has no node " + id);
    }

    private static DependencyGraph.Edge edge(DependencyGraph graph,
                                             String from,
                                             String to) {
        for (DependencyGraph.Edge edge : graph.edges()) {
            if (edge.from().equals(from) && edge.to().equals(to)) {
                return edge;
            }
        }
        throw new AssertionError("the graph has no edge " + from + " -> " + to);
    }

    /** Three packages that depend on each other in a chain. */
    private static SystemModel chain() {
        SystemModel model = model();
        TypeNode app = type(model, APP, "App");
        TypeNode domain = type(model, DOMAIN, "Domain");
        TypeNode infra = type(model, INFRA, "Infra");
        model.addRelation(new Relation(RelationKind.REFER, domain, app));
        model.addRelation(new Relation(RelationKind.CALL, infra, domain));
        return model;
    }

    /** The same three packages, but the chain is closed into a cycle. */
    private static SystemModel cyclic() {
        SystemModel model = model();
        TypeNode app = type(model, APP, "App");
        TypeNode domain = type(model, DOMAIN, "Domain");
        TypeNode infra = type(model, INFRA, "Infra");
        model.addRelation(new Relation(RelationKind.REFER, domain, app));
        model.addRelation(new Relation(RelationKind.CALL, infra, domain));
        model.addRelation(new Relation(RelationKind.REFER, app, infra));
        return model;
    }

    /** The skeleton the two models above are built on. */
    private static SystemModel model() {
        SystemModel model = new SystemModel("graph-fixture", "java", CommentStyle.C_LIKE);
        packageOf(model, APP, "app");
        packageOf(model, DOMAIN, "domain");
        packageOf(model, INFRA, "infra");
        return model;
    }

    private static PackageNode packageOf(SystemModel model, String fqn, String name) {
        PackageNode pkg = new PackageNode(fqn, name, PackageNode.Kind.PACKAGE,
                null, name + "/" + name + ".java", 1, 40);
        model.addPackage(pkg);
        return pkg;
    }

    private static TypeNode type(SystemModel model, String fqn, String name) {
        PackageNode pkg = model.packages().stream()
                .filter(candidate -> candidate.fqn().equals(fqn))
                .findFirst()
                .orElseThrow();
        TypeNode type = new TypeNode(fqn + "." + name, name, TypeKind.CLASS,
                false, pkg, pkg.sourceFile(), 1, 40);
        type.addMember(new BehaviouralNode(fqn + "." + name + ".run", "run",
                type, pkg, pkg.sourceFile(), 3, 5, 1, 3, 3, false, false, true));
        model.addType(type);
        pkg.addType(type);
        return type;
    }
}
