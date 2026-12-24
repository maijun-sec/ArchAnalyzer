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

package io.github.maijunsec.archanalyzer.core.inheritance;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The inheritance of a system.
 *
 * <p>The map draws the shape of the types: the tree of the classes and the
 * tree of the contracts, and the promises that join them. The tests pin
 * down where the numbers come from: the depth of a type is the depth of the
 * inheritance tree, the children are the types that extend it, the promises
 * are the types that keep its promise, and the defects are the defects of
 * the type and of its members.
 */
class InheritanceMapTest {

    @Test
    @DisplayName("the map holds the types that stand in an inheritance")
    void theMapHoldsTheTypesThatStandInAnInheritance() {
        InheritanceMap map = InheritanceMap.of(InheritanceFixture.clean());

        assertEquals(5, map.nodes().size(),
                "five types stand in a relation, the sixth stands in none");
        assertNotNull(map.node("com.example.core.Circle"), "the circle is in the map");
        assertNull(map.node("com.example.core.App"),
                "the app extends nothing and is extended by nothing");
        assertEquals(1, map.typesOutside(), "the app is the one type outside");
    }

    @Test
    @DisplayName("an inheritance and a promise are two kinds of edge")
    void anInheritanceAndAPromiseAreTwoKindsOfEdge() {
        InheritanceMap map = InheritanceMap.of(InheritanceFixture.clean());

        assertEquals(5, map.edges().size(), "the model holds five relations");
        int extendsEdges = 0;
        int promises = 0;
        for (InheritanceMap.Edge edge : map.edges()) {
            if (edge.kind() == InheritanceMap.EdgeKind.EXTENDS) {
                extendsEdges++;
            } else {
                promises++;
            }
        }
        assertEquals(3, extendsEdges,
                "circle and square extend shape, printable extends drawable");
        assertEquals(2, promises,
                "circle keeps drawable and square keeps printable");
        assertTrue(hasEdge(map, "com.example.core.Drawable", "com.example.core.Circle",
                InheritanceMap.EdgeKind.IMPLEMENTS),
                "the promise of drawable is kept by the circle");
        assertTrue(hasEdge(map, "com.example.core.Drawable", "com.example.core.Printable",
                InheritanceMap.EdgeKind.EXTENDS),
                "printable extends drawable");
    }

    @Test
    @DisplayName("the depth of a type is the depth of the inheritance tree")
    void theDepthOfATypeIsTheDepthOfTheInheritanceTree() {
        InheritanceMap map = InheritanceMap.of(InheritanceFixture.clean());

        assertEquals(1, node(map, "Shape").depth(),
                "the shape extends nothing and has a depth of one");
        assertEquals(2, node(map, "Circle").depth(), "the circle stands under the shape");
        assertEquals(2, node(map, "Square").depth(), "the square stands under the shape");
        assertEquals(1, node(map, "Drawable").depth(), "the contract has a depth of one");
        assertEquals(2, node(map, "Printable").depth(), "the contract extends the other");
        assertEquals(2, map.height(), "the deepest type of the map is two steps down");
    }

    @Test
    @DisplayName("the children are the types that extend a type")
    void theChildrenAreTheTypesThatExtendAType() {
        InheritanceMap map = InheritanceMap.of(InheritanceFixture.clean());

        assertEquals(2, node(map, "Shape").children(),
                "the circle and the square extend the shape");
        assertEquals(1, node(map, "Drawable").children(),
                "the printable extends the drawable");
        assertEquals(0, node(map, "Printable").children(),
                "a class that keeps a promise does not extend the contract");
        assertEquals(2, node(map, "Shape").descendants(),
                "the circle and the square are under the shape on every path");
        assertEquals(1, node(map, "Drawable").descendants(),
                "the printable is under the drawable");
    }

    @Test
    @DisplayName("the promises of a contract are counted apart")
    void thePromisesOfAContractAreCountedApart() {
        InheritanceMap map = InheritanceMap.of(InheritanceFixture.clean());

        assertEquals(1, node(map, "Drawable").promises(),
                "the circle keeps the promise of the drawable");
        assertEquals(1, node(map, "Printable").promises(),
                "the square keeps the promise of the printable");
        assertEquals(0, node(map, "Shape").promises(),
                "a class keeps no promise");
    }

    @Test
    @DisplayName("the roots and the leaves are the ends of the map")
    void theRootsAndTheLeavesAreTheEndsOfTheMap() {
        InheritanceMap map = InheritanceMap.of(InheritanceFixture.clean());

        assertEquals(List.of("Drawable", "Shape"), names(map.roots()),
                "the shape and the drawable extend nothing");
        assertEquals(List.of("Circle", "Square"), names(map.leaves()),
                "nothing extends the circle or the square");
    }

    @Test
    @DisplayName("the classes and the contracts are two trees")
    void theClassesAndTheContractsAreTwoTrees() {
        InheritanceMap map = InheritanceMap.of(InheritanceFixture.clean());

        assertEquals(2, map.trees().size(),
                "the tree of the classes and the tree of the contracts");
        for (List<InheritanceMap.Node> tree : map.trees()) {
            boolean contract = tree.get(0).contract();
            for (InheritanceMap.Node node : tree) {
                assertEquals(contract, node.contract(),
                        "a tree holds the classes or the contracts, not both");
            }
        }
    }

    @Test
    @DisplayName("the defects of a type count the defects of its members")
    void theDefectsOfATypeCountTheDefectsOfItsMembers() {
        InheritanceMap map = InheritanceMap.of(InheritanceFixture.analysis());

        assertEquals(2, node(map, "Shape").defects(),
                "the shape holds two members and both are long enough");
        assertEquals(1, node(map, "Circle").defects(), "the circle holds one member");
        assertEquals(8, node(map, "Shape").loc(),
                "the shape holds three and five lines of code");
    }

    @Test
    @DisplayName("the depth of the map is the measure DIT of the run")
    void theDepthOfTheMapIsTheMeasureDitOfTheRun() {
        var result = InheritanceFixture.clean();

        InheritanceMap map = InheritanceMap.of(result);
        for (InheritanceMap.Node node : map.nodes()) {
            Map<String, Double> metrics = result.metrics().get(node.fqn());
            assertNotNull(metrics, "the measure of " + node.fqn() + " is there");
            Double dit = metrics.get("DIT");
            assertNotNull(dit, "the measure DIT of " + node.fqn() + " is there");
            assertEquals(dit.intValue(), node.depth(),
                    "the map and the measure count the depth the same way for "
                            + node.fqn());
        }
    }

    @Test
    @DisplayName("a descendant that two paths share is one descendant")
    void aDescendantThatTwoPathsShareIsOneDescendant() {
        var result = new io.github.maijunsec.archanalyzer.core.analysis.Analyzer(List.of())
                .analyze(InheritanceFixture.diamondModel());

        InheritanceMap map = InheritanceMap.of(result);
        assertEquals(3, diamond(map, "Base").descendants(),
                "the base is reached by the left, by the right and by the bottom");
        assertEquals(1, diamond(map, "Left").descendants(),
                "the left reaches the bottom");
        assertEquals(1, diamond(map, "Right").descendants(),
                "the right reaches the bottom as well, and it is one descendant");
        assertEquals(0, diamond(map, "Bottom").descendants(),
                "the bottom is extended by nothing");
        assertEquals(2, diamond(map, "Base").children(),
                "the base is extended by two types");
        assertEquals(3, diamond(map, "Bottom").depth(),
                "the bottom is three steps down the tree");
        assertEquals(1, diamond(map, "Base").depth(),
                "the base extends nothing and has a depth of one");
    }

    @Test
    @DisplayName("a map of nothing is empty")
    void aMapOfNothingIsEmpty() {
        InheritanceMap map = InheritanceMap.empty();

        assertTrue(map.nodes().isEmpty(), "there is no type");
        assertTrue(map.edges().isEmpty(), "there is no edge");
        assertEquals(0, map.height(), "the map has no height");
        assertEquals(0, map.typesOutside(), "there is no type outside");
        assertNull(map.node("nothing"), "there is no node");
    }

    /** The node of a type of the diamond. */
    private static InheritanceMap.Node diamond(InheritanceMap map, String name) {
        InheritanceMap.Node node = map.node("com.example.diamond." + name);
        assertNotNull(node, "the map holds " + name);
        return node;
    }

    /** The node of a type of the fixture. */
    private static InheritanceMap.Node node(InheritanceMap map, String name) {
        InheritanceMap.Node node = map.node("com.example.core." + name);
        assertNotNull(node, "the map holds " + name);
        return node;
    }

    /** The names of the nodes, in the order they are in. */
    private static List<String> names(List<InheritanceMap.Node> nodes) {
        return nodes.stream().map(InheritanceMap.Node::name).toList();
    }

    /** Whether the map holds the edge. */
    private static boolean hasEdge(InheritanceMap map,
                                   String from,
                                   String to,
                                   InheritanceMap.EdgeKind kind) {
        for (InheritanceMap.Edge edge : map.edges()) {
            if (edge.superType().equals(from) && edge.subType().equals(to)
                    && edge.kind() == kind) {
                return true;
            }
        }
        return false;
    }
}
