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

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The drawing of a dependency graph.
 *
 * <p>The picture of an architecture is a drawing with layers: the packages
 * that nothing depends on are at the top, the packages that depend on them
 * are below, and a package that depends on a package below it is drawn as a
 * line that goes back up. A drawing like that shows the direction of the
 * architecture at a glance, which is exactly what a list of edges cannot.
 *
 * <p>The layout is computed here and not in the browser, for three reasons:
 * the picture is the same in every browser, the page can be printed and
 * archived as it is, and the tests can check the geometry.
 *
 * <p>The three steps of the layout are the classical ones:
 *
 * <ol>
 *   <li>The cyclic components are condensed into single blocks, because the
 *       members of a cycle depend on each other and no order of them is
 *       right.</li>
 *   <li>The blocks are put into layers: a block is one layer below the
 *       deepest block it depends on.</li>
 *   <li>The blocks inside a layer are ordered by the barycentre of their
 *       neighbours, so that the lines of the picture cross as little as
 *       possible.</li>
 * </ol>
 */
public final class DependencyGraphLayout {

    /** The height of a node in the drawing. */
    public static final double NODE_HEIGHT = 30;

    /** The vertical distance between two layers. */
    public static final double LAYER_GAP = 74;

    /** The horizontal distance between two nodes of the same layer. */
    public static final double NODE_GAP = 20;

    /** The margin around the drawing. */
    public static final double MARGIN = 48;

    /** The room above the first layer, for the label of the layer. */
    public static final double TOP = 70;

    /**
     * Where a node is drawn.
     *
     * @param id     the FQN of the node
     * @param layer  the layer of the node, counted from the top
     * @param order  the place of the node inside its layer
     * @param x      the left edge of the node
     * @param y      the top edge of the node
     * @param width  the width of the node
     * @param height the height of the node
     */
    public record Placement(String id,
                             int layer,
                             int order,
                             double x,
                             double y,
                             double width,
                             double height) {

        /** The horizontal centre of the node. */
        public double centerX() {
            return x + width / 2;
        }

        /** The vertical centre of the node. */
        public double centerY() {
            return y + height / 2;
        }
    }

    /**
     * The whole drawing.
     *
     * @param placements where every node is drawn
     * @param width     the width of the drawing
     * @param height    the height of the drawing
     * @param layers    the number of layers of the drawing
     */
    public record Drawing(List<Placement> placements,
                          double width,
                          double height,
                          int layers) {

        /** The placement of a node, or null when the node is not in it. */
        public Placement of(String id) {
            for (Placement placement : placements) {
                if (placement.id().equals(id)) {
                    return placement;
                }
            }
            return null;
        }
    }

    private DependencyGraphLayout() {
    }

    /**
     * Draws the graph.
     *
     * @param graph the graph to draw
     * @return the drawing of the graph
     */
    public static Drawing draw(DependencyGraph graph) {
        List<String> ids = graph.nodes().stream().map(DependencyGraph.Node::id).toList();
        Map<String, Set<String>> outgoing = new LinkedHashMap<>();
        Map<String, Set<String>> incoming = new LinkedHashMap<>();
        for (String id : ids) {
            outgoing.put(id, new LinkedHashSet<>());
            incoming.put(id, new LinkedHashSet<>());
        }
        for (DependencyGraph.Edge edge : graph.edges()) {
            if (outgoing.containsKey(edge.from()) && incoming.containsKey(edge.to())) {
                outgoing.get(edge.from()).add(edge.to());
                incoming.get(edge.to()).add(edge.from());
            }
        }

        Map<String, Integer> componentOf = new HashMap<>();
        List<List<String>> components = graph.components();
        for (int index = 0; index < components.size(); index++) {
            for (String member : components.get(index)) {
                componentOf.put(member, index);
            }
        }

        // the blocks and the edges between them
        Map<Integer, Set<Integer>> blockOutgoing = new LinkedHashMap<>();
        Map<Integer, Set<Integer>> blockIncoming = new LinkedHashMap<>();
        for (int index = 0; index < components.size(); index++) {
            blockOutgoing.put(index, new LinkedHashSet<>());
            blockIncoming.put(index, new LinkedHashSet<>());
        }
        for (String id : ids) {
            Integer from = componentOf.get(id);
            for (String target : outgoing.getOrDefault(id, Set.of())) {
                Integer to = componentOf.get(target);
                if (from == null || to == null || from.equals(to)) {
                    continue;
                }
                blockOutgoing.get(from).add(to);
                blockIncoming.get(to).add(from);
            }
        }

        // The layer of a block: the block that is depended upon is at the
        // top, and the block that depends on it is one layer below.
        Map<Integer, Integer> layerOfBlock = new LinkedHashMap<>();
        for (int index = 0; index < components.size(); index++) {
            layerOfBlock.put(index, 0);
        }
        for (int round = 0; round < components.size(); round++) {
            boolean changed = false;
            for (int index = 0; index < components.size(); index++) {
                int layer = layerOfBlock.get(index);
                for (int depended : blockOutgoing.get(index)) {
                    layer = Math.max(layer, layerOfBlock.get(depended) + 1);
                }
                if (layer != layerOfBlock.get(index)) {
                    layerOfBlock.put(index, layer);
                    changed = true;
                }
            }
            if (!changed) {
                break;
            }
        }

        Map<String, Integer> layerOf = new LinkedHashMap<>();
        int layers = 0;
        for (String id : ids) {
            Integer block = componentOf.get(id);
            int layer = block == null ? 0 : layerOfBlock.getOrDefault(block, 0);
            layerOf.put(id, layer);
            layers = Math.max(layers, layer + 1);
        }

        // the nodes of every layer, in the order of the model
        List<List<String>> byLayer = new ArrayList<>();
        for (int layer = 0; layer < layers; layer++) {
            byLayer.add(new ArrayList<>());
        }
        for (String id : ids) {
            byLayer.get(layerOf.get(id)).add(id);
        }

        order(byLayer, outgoing, incoming);

        // the drawing itself
        Map<String, Double> widthOf = new LinkedHashMap<>();
        for (String id : ids) {
            widthOf.put(id, widthOf(graph, id));
        }
        double widest = 0;
        for (List<String> layer : byLayer) {
            widest = Math.max(widest, widthOfLayer(layer, widthOf));
        }
        double canvasWidth = widest + 2 * MARGIN;
        double canvasHeight = TOP + Math.max(1, layers) * NODE_HEIGHT
                + Math.max(0, layers - 1) * LAYER_GAP + MARGIN;

        List<Placement> placements = new ArrayList<>();
        for (int layer = 0; layer < layers; layer++) {
            List<String> row = byLayer.get(layer);
            double rowWidth = widthOfLayer(row, widthOf);
            double x = MARGIN + (widest - rowWidth) / 2;
            double y = TOP + layer * (NODE_HEIGHT + LAYER_GAP);
            for (int order = 0; order < row.size(); order++) {
                String id = row.get(order);
                placements.add(new Placement(id, layer, order, x, y,
                        widthOf.get(id), NODE_HEIGHT));
                x += widthOf.get(id) + NODE_GAP;
            }
        }
        return new Drawing(placements, canvasWidth, canvasHeight, layers);
    }

    /**
     * The width of the node: the length of its name decides it, and the
     * width is clamped so that a long name does not make a wall.
     */
    private static double widthOf(DependencyGraph graph, String id) {
        String label = id;
        for (DependencyGraph.Node node : graph.nodes()) {
            if (node.id().equals(id)) {
                label = node.label();
                break;
            }
        }
        double width = 24 + 7.2 * label.length();
        return Math.max(72, Math.min(260, width));
    }

    /** The width of a row of nodes. */
    private static double widthOfLayer(List<String> row, Map<String, Double> widthOf) {
        if (row.isEmpty()) {
            return 0;
        }
        double width = 0;
        for (String id : row) {
            width += widthOf.get(id);
        }
        return width + NODE_GAP * (row.size() - 1);
    }

    /**
     * Orders the nodes inside their layers, so that the lines of the drawing
     * cross as little as possible.
     *
     * <p>The order is computed twice per direction: first downwards, with the
     * nodes above a node as its neighbours, then upwards, with the nodes
     * below it. The result is stable: the same graph is always drawn the same
     * way, which is what makes the drawing a record of a run.
     */
    private static void order(List<List<String>> byLayer,
                              Map<String, Set<String>> outgoing,
                              Map<String, Set<String>> incoming) {
        for (int round = 0; round < 4; round++) {
            // Downwards: a node is placed after the nodes it depends on,
            // which are the ones above it. Upwards: it is placed after the
            // nodes that depend on it, which are the ones below it.
            sweep(byLayer, outgoing, true);
            sweep(byLayer, incoming, false);
        }
    }

    /**
     * One sweep over the layers.
     *
     * @param byLayer  the nodes of every layer
     * @param side     the neighbours to look at
     * @param downwards whether the sweep goes from the top layer down
     */
    private static void sweep(List<List<String>> byLayer,
                              Map<String, Set<String>> side,
                              boolean downwards) {
        List<Integer> order = new ArrayList<>();
        for (int layer = 0; layer < byLayer.size(); layer++) {
            order.add(layer);
        }
        if (!downwards) {
            java.util.Collections.reverse(order);
        }
        Map<String, Double> position = new LinkedHashMap<>();
        for (int layer : order) {
            List<String> row = byLayer.get(layer);
            Map<String, Double> barycentre = new LinkedHashMap<>();
            for (int index = 0; index < row.size(); index++) {
                String id = row.get(index);
                position.put(id, (double) index);
                List<Double> neighbours = new ArrayList<>();
                for (String neighbour : side.getOrDefault(id, Set.of())) {
                    Double where = position.get(neighbour);
                    if (where != null) {
                        neighbours.add(where);
                    }
                }
                barycentre.put(id, median(neighbours));
            }
            List<String> sorted = new ArrayList<>(row);
            Map<String, Integer> before = new LinkedHashMap<>();
            for (int index = 0; index < row.size(); index++) {
                before.put(row.get(index), index);
            }
            sorted.sort(Comparator
                    .comparingDouble((String id) -> barycentre.get(id))
                    .thenComparingInt(before::get)
                    .thenComparing(id -> id));
            byLayer.set(layer, sorted);
        }
    }

    /** The middle of a list of places; zero when the list is empty. */
    private static double median(List<Double> values) {
        if (values.isEmpty()) {
            return 0;
        }
        List<Double> sorted = new ArrayList<>(values);
        java.util.Collections.sort(sorted);
        int middle = sorted.size() / 2;
        if (sorted.size() % 2 == 1) {
            return sorted.get(middle);
        }
        return (sorted.get(middle - 1) + sorted.get(middle)) / 2.0;
    }
}
