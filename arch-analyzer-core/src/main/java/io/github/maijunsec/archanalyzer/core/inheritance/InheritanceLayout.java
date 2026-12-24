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

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The geometry of the inheritance map.
 *
 * <p>The drawing is computed on the server, so the page is the same in every
 * browser, can be archived as it is and can be printed. The rules of the
 * layout are simple:
 *
 * <ul>
 *   <li>the rows of the drawing are the depths of the inheritance tree, so
 *       a type stands under the type it extends;</li>
 *   <li>a type stands as near as it can under the types it extends: the
 *       place of a type is the middle of the places of its parents, and a
 *       type that is pushed away by a neighbour is pushed away with it;</li>
 *   <li>the rows are centred on the middle of the drawing, so that the
 *       picture stays balanced however many types there are.</li>
 * </ul>
 *
 * <p>The places of the types are never guessed twice: the drawing holds the
 * place of every type, and the edges are drawn between the places that the
 * drawing holds.
 */
public final class InheritanceLayout {

    /** The room around the drawing. */
    private static final double MARGIN = 24;
    /** The room between two types of the same row. */
    private static final double HORIZONTAL_GAP = 18;
    /** The room between two rows. */
    private static final double VERTICAL_GAP = 54;
    /** The height of a type. */
    private static final double NODE_HEIGHT = 40;
    /** The narrowest type. */
    private static final double MIN_NODE_WIDTH = 96;
    /** The widest type. */
    private static final double MAX_NODE_WIDTH = 210;
    /** The width of a letter of a name. */
    private static final double LETTER_WIDTH = 7.2;
    /** The width of a letter of the line under a name. */
    private static final double SUBTITLE_LETTER_WIDTH = 5.6;

    private InheritanceLayout() {
    }

    /**
     * A type with its place on the page.
     *
     * @param id          the name of the entity the type stands for
     * @param name        the short name of it
     * @param kind        the kind of it
     * @param contract    whether it is a contract
     * @param x           where the left side of it is
     * @param y           where the top of it is
     * @param width       how wide it is
     * @param height      how high it is
     * @param depth       the depth of the type in the inheritance tree
     * @param children    the number of the types that extend it
     * @param promises    the number of the types that keep its promise
     * @param descendants the number of the types that extend it, on every path
     * @param loc         the lines of code it holds
     * @param members     the number of the members it declares
     * @param defects     the defects that were found in it
     * @param packageName the name of the package it belongs to
     * @param subtitle    the line under the name of the type
     */
    public record NodeBox(String id,
                           String name,
                           String kind,
                           boolean contract,
                           double x,
                           double y,
                           double width,
                           double height,
                           int depth,
                           int children,
                           int promises,
                           int descendants,
                           int loc,
                           int members,
                           int defects,
                           String packageName,
                           String subtitle) {

        /** The middle of the top of the type. */
        public double topCenter() {
            return x + width / 2;
        }

        /** The middle of the bottom of the type. */
        public double bottomCenter() {
            return x + width / 2;
        }
    }

    /**
     * An edge with its place on the page.
     *
     * @param from   the type the edge starts at
     * @param to     the type the edge ends at
     * @param kind   whether the edge is an inheritance or a promise
     * @param x1     where the edge starts
     * @param y1     how high that is
     * @param x2     where the edge ends
     * @param y2     how high that is
     * @param cx1    the first bend of the edge
     * @param cy1    how high that is
     * @param cx2    the second bend of the edge
     * @param cy2    how high that is
     */
    public record EdgeLine(String from,
                           String to,
                           InheritanceMap.EdgeKind kind,
                           double x1,
                           double y1,
                           double x2,
                           double y2,
                           double cx1,
                           double cy1,
                           double cx2,
                           double cy2) {
    }

    /**
     * The whole drawing.
     *
     * @param nodes  the types with their places
     * @param edges  the edges with their places
     * @param width  how wide the drawing is
     * @param height how high the drawing is
     * @param layers how many rows the drawing has
     */
    public record Drawing(List<NodeBox> nodes,
                          List<EdgeLine> edges,
                          double width,
                          double height,
                          int layers) {
    }

    /**
     * The geometry of a map.
     *
     * @param map the map to draw
     * @return the drawing
     */
    public static Drawing draw(InheritanceMap map) {
        if (map == null || map.nodes().isEmpty()) {
            return new Drawing(List.of(), List.of(), 0, 0, 0);
        }

        Map<String, List<String>> children = new LinkedHashMap<>();
        Map<String, List<String>> parents = new LinkedHashMap<>();
        for (InheritanceMap.Edge edge : map.edges()) {
            if (edge.kind() != InheritanceMap.EdgeKind.EXTENDS) {
                continue;
            }
            children.computeIfAbsent(edge.superType(), key -> new ArrayList<>())
                    .add(edge.subType());
            parents.computeIfAbsent(edge.subType(), key -> new ArrayList<>())
                    .add(edge.superType());
        }
        for (List<String> list : children.values()) {
            list.sort(Comparator.naturalOrder());
        }
        for (List<String> list : parents.values()) {
            list.sort(Comparator.naturalOrder());
        }

        // The rows of the drawing are the depths of the types.
        int deepest = 1;
        for (InheritanceMap.Node node : map.nodes()) {
            deepest = Math.max(deepest, node.depth());
        }
        List<List<InheritanceMap.Node>> rows = new ArrayList<>();
        for (int depth = 1; depth <= deepest; depth++) {
            List<InheritanceMap.Node> row = new ArrayList<>();
            for (InheritanceMap.Node node : map.nodes()) {
                if (node.depth() == depth) {
                    row.add(node);
                }
            }
            rows.add(row);
        }

        // The place of a type is the middle of the places of its parents.
        // The first row is ordered by the trees of the map, so that the
        // classes and the contracts stay apart.
        Map<String, Double> places = new LinkedHashMap<>();
        for (InheritanceMap.Node node : map.nodes()) {
            if (node.depth() == 1) {
                places.put(node.fqn(), 0.0);
            }
        }
        orderRoots(map, places);

        for (int depth = 1; depth < rows.size(); depth++) {
            List<InheritanceMap.Node> row = rows.get(depth);
            for (InheritanceMap.Node node : row) {
                List<String> parentList = parents.getOrDefault(node.fqn(), List.of());
                if (parentList.isEmpty()) {
                    places.put(node.fqn(), 0.0);
                    continue;
                }
                double sum = 0;
                int count = 0;
                for (String parent : parentList) {
                    Double place = places.get(parent);
                    if (place != null) {
                        sum += place;
                        count++;
                    }
                }
                places.put(node.fqn(), count == 0 ? 0.0 : sum / count);
            }
            row.sort(Comparator.comparingDouble((InheritanceMap.Node node) ->
                            places.getOrDefault(node.fqn(), 0.0))
                    .thenComparing(InheritanceMap.Node::name));
            // A type that is pushed away by its neighbour is pushed away with
            // it, so that no two types of a row ever overlap.
            double cursor = Double.NEGATIVE_INFINITY;
            for (InheritanceMap.Node node : row) {
                double wanted = places.getOrDefault(node.fqn(), 0.0);
                double own = widthOfNode(node);
                if (cursor != Double.NEGATIVE_INFINITY && wanted < cursor + own + HORIZONTAL_GAP) {
                    wanted = cursor + own + HORIZONTAL_GAP;
                }
                places.put(node.fqn(), wanted);
                cursor = wanted + own;
            }
        }

        // Every row is centred on the middle of the drawing.
        double widest = 0;
        List<double[]> spans = new ArrayList<>();
        for (List<InheritanceMap.Node> row : rows) {
            if (row.isEmpty()) {
                spans.add(new double[] {0, 0});
                continue;
            }
            double left = Double.MAX_VALUE;
            double right = -Double.MAX_VALUE;
            for (InheritanceMap.Node node : row) {
                double place = places.getOrDefault(node.fqn(), 0.0);
                left = Math.min(left, place);
                right = Math.max(right, place + widthOfNode(node));
            }
            spans.add(new double[] {left, right});
            widest = Math.max(widest, right - left);
        }

        Map<String, NodeBox> boxes = new LinkedHashMap<>();
        List<NodeBox> drawn = new ArrayList<>();
        for (int depth = 0; depth < rows.size(); depth++) {
            double left = spans.get(depth)[0];
            double rowWidth = spans.get(depth)[1] - left;
            // The row stands in the middle of the drawing, and the drawing
            // begins at its left margin, so that no box hangs outside of it.
            double shift = MARGIN + widest / 2 - rowWidth / 2 - left;
            double y = MARGIN + depth * (NODE_HEIGHT + VERTICAL_GAP);
            for (InheritanceMap.Node node : rows.get(depth)) {
                String subtitle = subtitleOf(node);
                double width = Math.max(widthOf(node.name()), widthOfSubtitle(subtitle));
                double x = places.getOrDefault(node.fqn(), 0.0) + shift;
                NodeBox box = new NodeBox(node.fqn(), node.name(), node.kind(),
                        node.contract(), x, y, width, NODE_HEIGHT, node.depth(),
                        node.children(), node.promises(), node.descendants(), node.loc(),
                        node.members(), node.defects(), node.packageName(), subtitle);
                boxes.put(node.fqn(), box);
                drawn.add(box);
            }
        }

        List<EdgeLine> edges = new ArrayList<>();
        for (InheritanceMap.Edge edge : map.edges()) {
            NodeBox from = boxes.get(edge.superType());
            NodeBox to = boxes.get(edge.subType());
            if (from == null || to == null) {
                continue;
            }
            double x1 = from.bottomCenter();
            double y1 = from.y() + from.height();
            double x2 = to.topCenter();
            double y2 = to.y();
            double bend = Math.max(Math.abs(y2 - y1) / 2, 12);
            double direction = y2 >= y1 ? 1 : -1;
            edges.add(new EdgeLine(edge.superType(), edge.subType(), edge.kind(),
                    x1, y1, x2, y2,
                    x1, y1 + bend * direction,
                    x2, y2 - bend * direction));
        }

        double width = widest + 2 * MARGIN;
        double height = MARGIN * 2 + rows.size() * NODE_HEIGHT
                + Math.max(0, rows.size() - 1) * VERTICAL_GAP;
        return new Drawing(drawn, edges, width, height, rows.size());
    }

    /**
     * The order of the first row.
     *
     * <p>The trees of the map are put next to each other, the biggest one
     * first, so that the classes and the contracts of a system do not stand
     * mixed in one row.
     */
    private static void orderRoots(InheritanceMap map, Map<String, Double> places) {
        List<List<InheritanceMap.Node>> trees = map.trees();
        double cursor = 0;
        for (List<InheritanceMap.Node> tree : trees) {
            for (InheritanceMap.Node node : tree) {
                if (node.depth() == 1) {
                    places.put(node.fqn(), cursor);
                    cursor += widthOfNode(node) + HORIZONTAL_GAP;
                }
            }
        }
        // The types that are in a cycle are in no tree: they keep a place of
        // their own at the end of the row.
        for (InheritanceMap.Node node : map.nodes()) {
            if (node.depth() == 1 && !places.containsKey(node.fqn())) {
                places.put(node.fqn(), cursor);
                cursor += widthOfNode(node) + HORIZONTAL_GAP;
            }
        }
    }

    /** How wide the type of that name is. */
    private static double widthOf(String name) {
        if (name == null) {
            return MIN_NODE_WIDTH;
        }
        double width = name.length() * LETTER_WIDTH + 28;
        return Math.max(MIN_NODE_WIDTH, Math.min(MAX_NODE_WIDTH, width));
    }

    /** How wide the box of a type is. */
    private static double widthOfNode(InheritanceMap.Node node) {
        return Math.max(widthOf(node.name()), widthOfSubtitle(subtitleOf(node)));
    }

    /** The line under the name of a type. */
    private static String subtitleOf(InheritanceMap.Node node) {
        return node.kind() + " · depth " + node.depth() + " · "
                + node.children() + (node.children() == 1 ? " child" : " children");
    }

    /** How wide the line under the name is. */
    private static double widthOfSubtitle(String subtitle) {
        if (subtitle == null) {
            return MIN_NODE_WIDTH;
        }
        double width = subtitle.length() * SUBTITLE_LETTER_WIDTH + 20;
        return Math.max(MIN_NODE_WIDTH, Math.min(MAX_NODE_WIDTH, width));
    }
}
