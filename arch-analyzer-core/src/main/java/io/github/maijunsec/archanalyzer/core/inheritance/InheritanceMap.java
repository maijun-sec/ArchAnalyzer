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

import io.github.maijunsec.archanalyzer.core.analysis.AnalysisResult;
import io.github.maijunsec.archanalyzer.core.detection.FlawInstance;
import io.github.maijunsec.archanalyzer.core.model.BehaviouralNode;
import io.github.maijunsec.archanalyzer.core.model.PackageNode;
import io.github.maijunsec.archanalyzer.core.model.StructuralNode;
import io.github.maijunsec.archanalyzer.core.model.TypeKind;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The inheritance of a system.
 *
 * <p>The model holds the edges that come from a type that extends another
 * one and from a type that keeps the promise of a contract, and the other
 * views of the model - the dependency map and the city - draw the
 * dependencies. The shape of the types themselves was in the model and in
 * no picture: a reader could see how many types there were and how they
 * depended on each other, but not how they stand to each other.
 *
 * <p>This map is that picture. The tree of the classes and the tree of the
 * contracts are two trees, because a class that keeps the promise of an
 * interface inherits nothing from it: the class has to provide the
 * operations of the interface, but it takes no member and no field from it.
 * The map therefore draws two kinds of edges - a solid one for the
 * inheritance and a dashed one for the promise - and keeps the two trees
 * apart.
 *
 * <p>The numbers of a node are the numbers of the run: the depth of a node
 * is the depth of the inheritance tree (a type without a parent has a depth
 * of one, as the measure DIT counts it), the number of its children is the
 * number of the types that extend it, and the lines of code and the defects
 * are the ones of the analysis.
 */
public final class InheritanceMap {

    /** The kinds of edges of the map. */
    public enum EdgeKind {

        /**
         * The subtype takes the members of the supertype.
         *
         * <p>Either between two classes or between two contracts: the
         * inheritance of a class and the inheritance of an interface are
         * the same kind of edge.
         */
        EXTENDS,

        /**
         * The subtype keeps the promise of the supertype.
         *
         * <p>A class that implements an interface has to provide the
         * operations of the interface, but it inherits nothing from it.
         */
        IMPLEMENTS
    }

    /**
     * A type of the map.
     *
     * @param fqn         the qualified name of the type
     * @param name        the short name of it
     * @param kind        the kind of it: CLASS, INTERFACE, ENUM, RECORD ...
     * @param contract    whether it is a contract (an interface or an
     *                    annotation)
     * @param packageFqn  the qualified name of the package it belongs to
     * @param packageName the short name of that package
     * @param loc         the lines of code it holds
     * @param members     the number of the members and the fields it declares
     * @param defects     the defects that were found in it and in its members
     * @param depth       the depth of the type in the inheritance tree: a
     *                    type without a parent has a depth of one
     * @param children    the number of the types that extend it
     * @param promises    the number of the types that keep its promise
     * @param descendants the number of the types that extend it, on every
     *                    path
     */
    public record Node(String fqn,
                       String name,
                       String kind,
                       boolean contract,
                       String packageFqn,
                       String packageName,
                       int loc,
                       int members,
                       int defects,
                       int depth,
                       int children,
                       int promises,
                       int descendants) {
    }

    /**
     * An edge of the map.
     *
     * @param superType the qualified name of the type the edge starts at
     * @param subType   the qualified name of the type the edge ends at
     * @param kind      whether the edge is an inheritance or a promise
     */
    public record Edge(String superType, String subType, EdgeKind kind) {
    }

    private final List<Node> nodes;
    private final List<Edge> edges;
    private final List<List<Node>> trees;
    private final List<Node> roots;
    private final List<Node> leaves;
    private final int typesOutside;

    private InheritanceMap(List<Node> nodes,
                           List<Edge> edges,
                           List<List<Node>> trees,
                           List<Node> roots,
                           List<Node> leaves,
                           int typesOutside) {
        this.nodes = List.copyOf(nodes);
        this.edges = List.copyOf(edges);
        this.trees = List.copyOf(trees);
        this.roots = List.copyOf(roots);
        this.leaves = List.copyOf(leaves);
        this.typesOutside = typesOutside;
    }

    /** A map of nothing. */
    public static InheritanceMap empty() {
        return new InheritanceMap(List.of(), List.of(), List.of(),
                List.of(), List.of(), 0);
    }

    /**
     * The map of a run.
     *
     * @param result the analysis whose model holds the system
     * @return the map
     */
    public static InheritanceMap of(AnalysisResult result) {
        if (result == null || result.model() == null) {
            return empty();
        }

        Map<String, Integer> defects = defectsByEntity(result);
        Map<String, List<String>> children = new LinkedHashMap<>();
        Map<String, List<String>> parents = new LinkedHashMap<>();
        Map<String, Integer> promises = new LinkedHashMap<>();
        List<Edge> edges = new ArrayList<>();
        Set<String> participating = new LinkedHashSet<>();

        for (TypeNode type : result.model().types()) {
            for (TypeNode superType : type.superTypes()) {
                if (superType == null) {
                    continue;
                }
                EdgeKind kind = isContract(type) == isContract(superType)
                        ? EdgeKind.EXTENDS : EdgeKind.IMPLEMENTS;
                edges.add(new Edge(superType.fqn(), type.fqn(), kind));
                participating.add(superType.fqn());
                participating.add(type.fqn());
                if (kind == EdgeKind.EXTENDS) {
                    children.computeIfAbsent(superType.fqn(), key -> new ArrayList<>())
                            .add(type.fqn());
                    parents.computeIfAbsent(type.fqn(), key -> new ArrayList<>())
                            .add(superType.fqn());
                } else {
                    promises.merge(superType.fqn(), 1, Integer::sum);
                }
            }
        }

        Map<String, Integer> depths = new HashMap<>();
        List<Node> nodes = new ArrayList<>();
        for (TypeNode type : result.model().types()) {
            if (!participating.contains(type.fqn())) {
                continue;
            }
            PackageNode pkg = type.owningPackage();
            nodes.add(new Node(type.fqn(),
                    type.simpleName(),
                    type.kind().name(),
                    isContract(type),
                    pkg == null ? "" : pkg.fqn(),
                    pkg == null ? "" : pkg.simpleName(),
                    locOf(result, type),
                    type.members().size() + type.fields().size(),
                    typeDefects(type, defects),
                    depthOf(type.fqn(), parents, depths, new LinkedHashSet<>()),
                    children.getOrDefault(type.fqn(), List.of()).size(),
                    promises.getOrDefault(type.fqn(), 0),
                    descendantsOf(type.fqn(), children, new LinkedHashSet<>())));
        }
        nodes.sort(Comparator.comparingInt(Node::depth)
                .thenComparing(Node::name)
                .thenComparing(Node::fqn));

        List<List<Node>> trees = treesOf(nodes, children);

        Set<String> extended = new LinkedHashSet<>();
        for (Edge edge : edges) {
            extended.add(edge.superType());
        }
        List<Node> roots = new ArrayList<>();
        List<Node> leaves = new ArrayList<>();
        for (Node node : nodes) {
            // A root is a type that extends nothing: it is not a key of the
            // map of the parents. A leaf is a type that nothing extends:
            // it starts no edge of the map.
            if (!parents.containsKey(node.fqn())) {
                roots.add(node);
            }
            if (!extended.contains(node.fqn())) {
                leaves.add(node);
            }
        }

        int outside = result.model().types().size() - participating.size();
        return new InheritanceMap(nodes, edges, trees, roots, leaves,
                Math.max(outside, 0));
    }

    /** The types of the map. */
    public List<Node> nodes() {
        return nodes;
    }

    /** The edges of the map. */
    public List<Edge> edges() {
        return edges;
    }

    /**
     * The trees of the inheritance.
     *
     * <p>Every tree is a connected part of the forest of the inheritance
     * edges: a group of types that reach each other by extending. The trees
     * of the classes and the trees of the contracts never belong to the
     * same group, because a promise is not an inheritance.
     */
    public List<List<Node>> trees() {
        return trees;
    }

    /**
     * The types that extend nothing.
     *
     * <p>A type that keeps the promise of a contract is a root as well: it
     * inherits from nothing, it only keeps a promise.
     */
    public List<Node> roots() {
        return roots;
    }

    /**
     * The types that nothing extends.
     *
     * <p>They are the bottom of the map: no type takes a member from them
     * and no type keeps their promise.
     */
    public List<Node> leaves() {
        return leaves;
    }

    /**
     * The depth of the deepest type of the map.
     *
     * @return the height of the inheritance
     */
    public int height() {
        int deepest = 0;
        for (Node node : nodes) {
            deepest = Math.max(deepest, node.depth());
        }
        return deepest;
    }

    /**
     * The number of the types of the model that stand in no relation of
     * inheritance at all.
     *
     * <p>They are not drawn: a type that extends nothing and is extended by
     * nothing has nothing to show in the map. The number is on the page, so
     * that the reader knows what the map leaves out.
     */
    public int typesOutside() {
        return typesOutside;
    }

    /** The node of a type, null when the type is not in the map. */
    public Node node(String fqn) {
        for (Node node : nodes) {
            if (node.fqn().equals(fqn)) {
                return node;
            }
        }
        return null;
    }

    // ---- the builders -------------------------------------------------------

    /**
     * Whether the type carries a promise and not an implementation.
     *
     * <p>An interface (and an annotation, which is an interface of the
     * language of Java) states what a type has to do and not what it has.
     */
    private static boolean isContract(TypeNode type) {
        return type.kind() == TypeKind.INTERFACE || type.kind() == TypeKind.ANNOTATION;
    }

    /** The defects of the run, counted by the entity they were found in. */
    private static Map<String, Integer> defectsByEntity(AnalysisResult result) {
        Map<String, Integer> defects = new HashMap<>();
        for (FlawInstance flaw : result.flaws()) {
            String fqn = flaw.entityFqn();
            if (fqn != null && !fqn.isEmpty()) {
                defects.merge(fqn, 1, Integer::sum);
            }
        }
        return defects;
    }

    /** The defects of a type, with the ones of its members and its fields. */
    private static int typeDefects(TypeNode type, Map<String, Integer> defects) {
        int sum = defects.getOrDefault(type.fqn(), 0);
        for (BehaviouralNode member : type.members()) {
            sum += defects.getOrDefault(member.fqn(), 0);
        }
        for (StructuralNode field : type.fields()) {
            sum += defects.getOrDefault(field.fqn(), 0);
        }
        return sum;
    }

    /**
     * The lines of code of a type.
     *
     * <p>The measure of the run is the first answer; the lines of the
     * members are the second one, for the types the measure does not cover.
     */
    private static int locOf(AnalysisResult result, TypeNode type) {
        Map<String, Double> metrics = result.metrics().get(type.fqn());
        if (metrics != null) {
            Double loc = metrics.get("LOC");
            if (loc != null && !loc.isNaN()) {
                return (int) Math.round(loc);
            }
        }
        int sum = 0;
        for (BehaviouralNode member : type.members()) {
            sum += member.loc();
        }
        return sum;
    }

    /**
     * The depth of a type in the inheritance tree.
     *
     * <p>The depth is the length of the longest path from the type to a
     * root, so a type without a parent has a depth of one. This is the
     * measure DIT, counted the same way.
     */
    private static int depthOf(String fqn,
                               Map<String, List<String>> parents,
                               Map<String, Integer> memo,
                               Set<String> path) {
        Integer known = memo.get(fqn);
        if (known != null) {
            return known;
        }
        if (!path.add(fqn)) {
            // A cycle in the inheritance of the model: the walk stops here
            // instead of running in circles.
            return 0;
        }
        int deepest = 0;
        for (String parent : parents.getOrDefault(fqn, List.of())) {
            deepest = Math.max(deepest, depthOf(parent, parents, memo, path));
        }
        path.remove(fqn);
        int depth = deepest + 1;
        memo.put(fqn, depth);
        return depth;
    }

    /**
     * The number of the types that extend a type, on every path.
     *
     * <p>The types are counted once, even when two of them reach the same
     * descendant: the walk keeps the types it has seen. The count of one
     * type is therefore not the sum of the counts of its children - a
     * descendant that two of them share is one descendant - and the walk
     * of every type starts with an empty set of the types it has seen.
     */
    private static int descendantsOf(String fqn,
                                     Map<String, List<String>> children,
                                     Set<String> seen) {
        int sum = 0;
        for (String child : children.getOrDefault(fqn, List.of())) {
            if (!seen.add(child)) {
                continue;
            }
            sum += 1 + descendantsOf(child, children, seen);
        }
        return sum;
    }

    /**
     * The connected parts of the forest of the inheritance edges.
     *
     * <p>The groups are found by walking from every type that has no
     * parent, and the types that are left over - the ones that stand in a
     * cycle - make a group of their own.
     */
    private static List<List<Node>> treesOf(List<Node> nodes,
                                            Map<String, List<String>> children) {
        Map<String, Node> byFqn = new LinkedHashMap<>();
        for (Node node : nodes) {
            byFqn.put(node.fqn(), node);
        }
        Map<String, List<String>> parents = new LinkedHashMap<>();
        for (Map.Entry<String, List<String>> entry : children.entrySet()) {
            for (String child : entry.getValue()) {
                parents.computeIfAbsent(child, key -> new ArrayList<>()).add(entry.getKey());
            }
        }

        Set<String> visited = new LinkedHashSet<>();
        List<List<Node>> trees = new ArrayList<>();
        for (Node node : nodes) {
            if (visited.contains(node.fqn())) {
                continue;
            }
            if (!parents.getOrDefault(node.fqn(), List.of()).isEmpty()) {
                continue;
            }
            List<Node> tree = new ArrayList<>();
            collectTree(node.fqn(), children, byFqn, visited, tree);
            if (!tree.isEmpty()) {
                trees.add(tree);
            }
        }
        // The types that are in a cycle are not reached from a root: they
        // make a group of their own rather than disappearing from the map.
        for (Node node : nodes) {
            if (visited.contains(node.fqn())) {
                continue;
            }
            List<Node> tree = new ArrayList<>();
            collectTree(node.fqn(), children, byFqn, visited, tree);
            if (!tree.isEmpty()) {
                trees.add(tree);
            }
        }
        trees.sort(Comparator.comparingInt((List<Node> tree) -> tree.size()).reversed()
                .thenComparing(tree -> tree.get(0).name()));
        return trees;
    }

    /** The types that reach a type by extending it, the type itself aside. */
    private static void collectTree(String fqn,
                                    Map<String, List<String>> children,
                                    Map<String, Node> byFqn,
                                    Set<String> visited,
                                    List<Node> tree) {
        if (!visited.add(fqn)) {
            return;
        }
        Node node = byFqn.get(fqn);
        if (node != null) {
            tree.add(node);
        }
        for (String child : children.getOrDefault(fqn, List.of())) {
            collectTree(child, children, byFqn, visited, tree);
        }
    }
}
