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

import io.github.maijunsec.archanalyzer.core.model.BehaviouralNode;
import io.github.maijunsec.archanalyzer.core.model.PackageNode;
import io.github.maijunsec.archanalyzer.core.model.Relation;
import io.github.maijunsec.archanalyzer.core.model.RelationKind;
import io.github.maijunsec.archanalyzer.core.model.StructuralNode;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * The dependency graph of a system, on one level of abstraction.
 *
 * <p>The report of the tool already carries every edge of the model, but a
 * list of edges is not a picture of the architecture: a reader has to hold
 * hundreds of pairs of names in their head to see that two packages form a
 * cycle or that one package is depended on by everything. This class turns
 * the edges into a graph that can be drawn, and it is the same graph for
 * every view that draws it - the HTML page, the Mermaid export and the
 * tests.
 *
 * <p>Two levels are offered, because they answer different questions:
 *
 * <ul>
 *   <li>{@link Level#PACKAGE} - which part of the system depends on which
 *       other part. This is the view of the architecture.</li>
 *   <li>{@link Level#TYPE} - which type depends on which type. This is the
 *       view of the code.</li>
 * </ul>
 *
 * <p>The edges come from the relations of the model, so that the picture and
 * the JSON report always tell the same story. An edge of the package level
 * is the union of the edges of the types it holds; the kind of an edge is
 * the set of the kinds of the relations behind it, and its weight is their
 * number.
 */
public final class DependencyGraph {

    /** The level of abstraction the graph is built on. */
    public enum Level {

        /** The packages of the system. */
        PACKAGE,

        /** The types of the system. */
        TYPE,

        /** The services the project declares. */
        SERVICE,

        /** The services and the databases the project declares. */
        CONTAINER;

        /**
         * Reads the level from the command line.
         *
         * @param value the name of the level
         * @return the level it names
         * @throws IllegalArgumentException when the name is not a level
         */
        public static Level parse(String value) {
            if (value == null || value.isBlank()) {
                return PACKAGE;
            }
            String name = value.trim().toLowerCase(Locale.ROOT);
            return switch (name) {
                case "package", "packages" -> PACKAGE;
                case "type", "types", "class", "classes" -> TYPE;
                case "service", "services" -> SERVICE;
                case "container", "containers" -> CONTAINER;
                default -> throw new IllegalArgumentException(
                        "unknown dependency graph level: " + value
                                + " (package, type, service or container)");
            };
        }

        /** The name of the level, for the report and for the map. */
        public String label() {
            return switch (this) {
                case PACKAGE -> "Package level";
                case TYPE -> "Type level";
                case SERVICE -> "Service level";
                case CONTAINER -> "Container level";
            };
        }
    }

    /**
     * A node of the graph.
     *
     * @param id     the identity of the node: the FQN of the package or type
     * @param label  the name to show on the node
     * @param parent the FQN of the package the node belongs to, empty for a
     *               package without a parent
     * @param kind   the kind of the node: the kind of the package or of the
     *               type
     * @param fanIn  the number of nodes that depend on this one
     * @param fanOut the number of nodes this one depends on
     * @param weight the amount of code the node holds
     * @param inCycle whether the node is part of a cycle
     */
    public record Node(String id,
                        String label,
                        String parent,
                        String kind,
                        int fanIn,
                        int fanOut,
                        int weight,
                        boolean inCycle) {
    }

    /**
     * An edge of the graph.
     *
     * @param from   the FQN of the node that depends
     * @param to     the FQN of the node that is depended upon
     * @param kinds  the kinds of the relations behind the edge and their
     *               numbers
     * @param weight the number of relations behind the edge
     */
    public record Edge(String from,
                       String to,
                       Map<RelationKind, Integer> kinds,
                       int weight) {

        /** The edge is built once and never changed. */
        public Edge {
            kinds = Map.copyOf(kinds);
        }

        /** The kinds as a sorted list, for the page and for the export. */
        public List<String> kindNames() {
            return kinds.keySet().stream().map(Enum::name).sorted().toList();
        }

        /**
         * The kind that names the edge: the one that is behind most of the
         * relations of the edge. When two kinds are equally strong, the
         * first one of the enumeration wins, so that the answer is always
         * the same one.
         */
        public RelationKind primaryKind() {
            RelationKind best = null;
            int bestCount = -1;
            for (RelationKind kind : RelationKind.values()) {
                Integer count = kinds.get(kind);
                if (count != null && count > bestCount) {
                    best = kind;
                    bestCount = count;
                }
            }
            return best;
        }

        /** The kinds of the edge and their numbers, for the tooltip. */
        public String kindSummary() {
            StringBuilder out = new StringBuilder();
            kinds.keySet().stream()
                    .sorted(Comparator.comparing(Enum::name))
                    .forEach(kind -> {
                        if (out.length() > 0) {
                            out.append(", ");
                        }
                        out.append(kind.name()).append(" x")
                                .append(kinds.get(kind));
                    });
            return out.toString();
        }
    }

    private final Level level;
    private final List<Node> nodes;
    private final List<Edge> edges;
    private final List<List<String>> cycles;
    private final List<List<String>> components;

    private DependencyGraph(Level level,
                            List<Node> nodes,
                            List<Edge> edges,
                            List<List<String>> cycles,
                            List<List<String>> components) {
        this.level = level;
        this.nodes = List.copyOf(nodes);
        this.edges = List.copyOf(edges);
        this.cycles = List.copyOf(cycles);
        this.components = List.copyOf(components);
    }

    /**
     * Builds the graph of the model on the given level.
     *
     * @param model the model of the system
     * @param level the level of abstraction
     * @return the graph of the dependencies of the model
     */
    public static DependencyGraph of(SystemModel model, Level level) {
        Level chosen = level == null ? Level.PACKAGE : level;
        if (chosen == Level.SERVICE || chosen == Level.CONTAINER) {
            throw new IllegalArgumentException("the level " + chosen
                    + " needs the declared architecture; use of(model, level, topology)");
        }
        return of(model, chosen, null);
    }

    /**
     * Builds the graph of the model on the given level.
     *
     * <p>The service and the container level are the levels the project
     * declares: the nodes are the services and the databases it named, and
     * the edges are the relations of the model read at that level.
     *
     * @param model    the model of the system
     * @param level    the level of abstraction
     * @param topology the architecture the project declares
     * @return the graph of the dependencies of the model
     */
    public static DependencyGraph of(SystemModel model,
                                     Level level,
                                     ServiceTopology topology) {
        Level chosen = level == null ? Level.PACKAGE : level;
        if (chosen == Level.SERVICE || chosen == Level.CONTAINER) {
            return ofDeclared(chosen, topology);
        }
        Map<String, NodeShape> shapes = shapes(model, chosen);
        Map<String, EdgeShape> edges = new LinkedHashMap<>();
        for (Relation relation : model.relations()) {
            String from = nodeIdOf(relation.source(), chosen);
            String to = nodeIdOf(relation.target(), chosen);
            if (from == null || to == null || from.equals(to)) {
                // A dependency inside one node is not a dependency between
                // two nodes: it is an internal detail of the node.
                continue;
            }
            String key = from + "\u0000" + to;
            EdgeShape edge = edges.computeIfAbsent(key,
                    k -> new EdgeShape(from, to));
            edge.kinds.merge(relation.kind(), 1, Integer::sum);
            edge.weight++;
        }
        return assemble(chosen, shapes, edges);
    }

    /** The graph of the architecture that the project declares. */
    private static DependencyGraph ofDeclared(Level level, ServiceTopology topology) {
        ServiceTopology chosen = topology == null ? ServiceTopology.empty() : topology;
        Map<String, NodeShape> shapes = new LinkedHashMap<>();
        Map<String, EdgeShape> edges = new LinkedHashMap<>();
        for (ServiceTopology.ServiceNode service : chosen.services()) {
            shapes.put(service.name(), new NodeShape(service.name(), "", "SERVICE",
                    service.weight()));
        }
        if (level == Level.CONTAINER) {
            for (ServiceTopology.DatabaseNode database : chosen.databases()) {
                shapes.put(database.name(), new NodeShape(database.name(), "", "DATABASE",
                        database.packages().size()));
            }
        }
        for (ServiceTopology.Edge edge : chosen.serviceEdges()) {
            EdgeShape shape = edges.computeIfAbsent(edge.from() + "\u0000" + edge.to(),
                    key -> new EdgeShape(edge.from(), edge.to()));
            shape.kinds.putAll(edge.kinds());
            shape.weight += edge.weight();
        }
        if (level == Level.CONTAINER) {
            for (ServiceTopology.Edge edge : chosen.databaseEdges()) {
                EdgeShape shape = edges.computeIfAbsent(edge.from() + "\u0000" + edge.to(),
                        key -> new EdgeShape(edge.from(), edge.to()));
                shape.weight += edge.weight();
            }
        }
        return assemble(level, shapes, edges);
    }

    /**
     * The nodes and the edges of a graph, with their degrees and their cycles.
     */
    private static DependencyGraph assemble(Level level,
                                            Map<String, NodeShape> shapes,
                                            Map<String, EdgeShape> edges) {
        Map<String, Set<String>> outgoing = new LinkedHashMap<>();
        Map<String, Set<String>> incoming = new LinkedHashMap<>();
        for (String id : shapes.keySet()) {
            outgoing.put(id, new LinkedHashSet<>());
            incoming.put(id, new LinkedHashSet<>());
        }
        for (EdgeShape edge : edges.values()) {
            if (!outgoing.containsKey(edge.from) || !outgoing.containsKey(edge.to)) {
                // An edge between two nodes that are not in the graph is
                // not an edge of the graph.
                continue;
            }
            outgoing.get(edge.from).add(edge.to);
            incoming.get(edge.to).add(edge.from);
        }

        List<List<String>> components = stronglyConnectedComponents(
                shapes.keySet(), outgoing);
        Set<String> inCycle = new LinkedHashSet<>();
        for (List<String> component : components) {
            if (component.size() > 1) {
                inCycle.addAll(component);
            } else if (outgoing.get(component.get(0)).contains(component.get(0))) {
                inCycle.add(component.get(0));
            }
        }

        List<Node> nodes = new ArrayList<>();
        for (Map.Entry<String, NodeShape> entry : shapes.entrySet()) {
            String id = entry.getKey();
            NodeShape shape = entry.getValue();
            nodes.add(new Node(id,
                    shape.label,
                    shape.parent,
                    shape.kind,
                    incoming.get(id).size(),
                    outgoing.get(id).size(),
                    shape.weight,
                    inCycle.contains(id)));
        }

        List<Edge> result = new ArrayList<>();
        for (EdgeShape edge : edges.values()) {
            result.add(new Edge(edge.from, edge.to,
                    edge.kinds, edge.weight));
        }

        List<List<String>> cycles = new ArrayList<>();
        for (List<String> component : components) {
            if (component.size() > 1
                    || outgoing.get(component.get(0)).contains(component.get(0))) {
                List<String> cycle = new ArrayList<>(component);
                cycle.sort(String::compareTo);
                cycles.add(cycle);
            }
        }

        return new DependencyGraph(level, nodes, result, cycles, components);
    }

    /** The level of abstraction the graph was built on. */
    public Level level() {
        return level;
    }

    /** The nodes of the graph, in the order of the model. */
    public List<Node> nodes() {
        return nodes;
    }

    /** The edges of the graph, in the order they were found. */
    public List<Edge> edges() {
        return edges;
    }

    /** The cyclic components of the graph, each of them sorted. */
    public List<List<String>> cycles() {
        return cycles;
    }

    /**
     * The strongly connected components of the graph.
     *
     * <p>The layout needs them: a component is drawn as one block, because
     * its members depend on each other and have no place above one another.
     *
     * @return the components, in the order Tarjan's algorithm found them
     */
    public List<List<String>> components() {
        return components;
    }

    /** The component every node belongs to, built when it is first needed. */
    private Map<String, Integer> componentIndex;

    /**
     * Whether the edge between two nodes closes a cycle.
     *
     * <p>An edge closes a cycle when both of its ends lie in the same
     * strongly connected component: then a path leads from the head of the
     * edge back to its tail, and the edge is the last piece of the loop.
     * Two nodes that are each in a cycle are not enough - the edge between
     * them may run from one cycle into the other and close neither.
     *
     * @param from the node that depends
     * @param to   the node that is depended upon
     * @return whether the edge closes a cycle
     */
    public boolean edgeInCycle(String from, String to) {
        Map<String, Integer> index = componentIndex();
        Integer head = index.get(from);
        Integer tail = index.get(to);
        if (head == null || tail == null || !head.equals(tail)) {
            return false;
        }
        return components.get(head).size() > 1;
    }

    /** The component of every node, numbered in the order they were found. */
    private Map<String, Integer> componentIndex() {
        if (componentIndex == null) {
            Map<String, Integer> owner = new LinkedHashMap<>();
            for (int i = 0; i < components.size(); i++) {
                for (String member : components.get(i)) {
                    owner.put(member, i);
                }
            }
            componentIndex = owner;
        }
        return componentIndex;
    }

    /** The nodes that depend on the given node. */
    public List<String> dependentsOf(String id) {
        List<String> out = new ArrayList<>();
        for (Edge edge : edges) {
            if (edge.to().equals(id)) {
                out.add(edge.from());
            }
        }
        return out;
    }

    /** The nodes the given node depends on. */
    public List<String> dependenciesOf(String id) {
        List<String> out = new ArrayList<>();
        for (Edge edge : edges) {
            if (edge.from().equals(id)) {
                out.add(edge.to());
            }
        }
        return out;
    }

    /**
     * The nodes that are coupled the most, the ones that depend on many
     * nodes and are depended on by many nodes.
     *
     * @param limit the number of nodes to return
     * @return the hubs of the graph, the most coupled ones first
     */
    public List<Node> hubs(int limit) {
        List<Node> sorted = new ArrayList<>(nodes);
        sorted.sort((left, right) -> {
            int byCoupling = Integer.compare(
                    right.fanIn() + right.fanOut(),
                    left.fanIn() + left.fanOut());
            if (byCoupling != 0) {
                return byCoupling;
            }
            return left.id().compareTo(right.id());
        });
        return sorted.size() <= limit ? sorted : sorted.subList(0, limit);
    }

    // ---- the shapes of the nodes --------------------------------------------

    /** What is known about a node before its degrees are known. */
    private static final class NodeShape {
        private final String label;
        private final String parent;
        private final String kind;
        private int weight;

        private NodeShape(String label, String parent, String kind, int weight) {
            this.label = label;
            this.parent = parent;
            this.kind = kind;
            this.weight = weight;
        }
    }

    /** What is known about an edge before its kinds are complete. */
    private static final class EdgeShape {
        private final String from;
        private final String to;
        private final Map<RelationKind, Integer> kinds =
                new EnumMap<>(RelationKind.class);
        private int weight;

        private EdgeShape(String from, String to) {
            this.from = from;
            this.to = to;
        }
    }

    /** The nodes of the graph, with their labels and their sizes. */
    private static Map<String, NodeShape> shapes(SystemModel model, Level level) {
        Map<String, NodeShape> shapes = new LinkedHashMap<>();
        if (level == Level.PACKAGE) {
            for (PackageNode pkg : model.packages()) {
                int weight = pkg.directTypes().size()
                        + pkg.members().size()
                        + pkg.fields().size();
                shapes.put(pkg.fqn(), new NodeShape(
                        labelOf(pkg),
                        pkg.parent() == null ? "" : pkg.parent().fqn(),
                        pkg.kind().name(),
                        weight));
            }
        } else {
            for (TypeNode type : model.types()) {
                int weight = type.members().size() + type.fields().size();
                shapes.put(type.fqn(), new NodeShape(
                        type.simpleName(),
                        type.owningPackage() == null ? "" : type.owningPackage().fqn(),
                        type.kind().name(),
                        weight));
            }
        }
        return shapes;
    }

    /** The name of a package: the last part of its FQN. */
    private static String labelOf(PackageNode pkg) {
        String fqn = pkg.fqn();
        int cut = fqn.lastIndexOf('.');
        String tail = cut < 0 ? fqn : fqn.substring(cut + 1);
        return tail.isBlank() ? fqn : tail;
    }

    /**
     * The FQN of the node an entity belongs to, or null when it has none.
     *
     * <p>The insight query and the report both need to know the package or
     * the type an entity belongs to, so the lookup is part of the face of
     * the graph.
     *
     * @param entity the entity to place
     * @param level  the level to place it on
     * @return the FQN of the node, or null when the entity belongs to none
     */
    public static String nodeIdOf(io.github.maijunsec.archanalyzer.core.model.ModelEntity entity,
                                  Level level) {
        if (entity == null) {
            return null;
        }
        if (level == Level.PACKAGE) {
            PackageNode owner = packageOf(entity);
            return owner == null ? null : owner.fqn();
        }
        TypeNode owner = typeOf(entity);
        return owner == null ? null : owner.fqn();
    }

    /** The package an entity belongs to. */
    private static PackageNode packageOf(io.github.maijunsec.archanalyzer.core.model.ModelEntity entity) {
        if (entity instanceof PackageNode pkg) {
            return pkg;
        }
        if (entity instanceof TypeNode type) {
            return type.owningPackage();
        }
        if (entity instanceof BehaviouralNode member) {
            if (member.owner() != null) {
                return member.owner().owningPackage();
            }
            return member.owningPackage();
        }
        if (entity instanceof StructuralNode field) {
            if (field.owner() != null) {
                return field.owner().owningPackage();
            }
            return field.owningPackage();
        }
        return null;
    }

    /** The type an entity belongs to. */
    private static TypeNode typeOf(io.github.maijunsec.archanalyzer.core.model.ModelEntity entity) {
        if (entity instanceof TypeNode type) {
            return type;
        }
        if (entity instanceof BehaviouralNode member) {
            return member.owner();
        }
        if (entity instanceof StructuralNode field) {
            return field.owner();
        }
        return null;
    }

    // ---- the cycles ---------------------------------------------------------

    /**
     * Finds the strongly connected components of the graph, with Tarjan's
     * algorithm. A component with more than one member, or a single member
     * with a self-loop, is a cycle.
     */
    private static List<List<String>> stronglyConnectedComponents(
            Set<String> ids,
            Map<String, Set<String>> outgoing) {
        Map<String, Integer> index = new HashMap<>();
        Map<String, Integer> lowLink = new HashMap<>();
        Map<String, Boolean> onStack = new HashMap<>();
        Deque<String> stack = new ArrayDeque<>();
        List<List<String>> components = new ArrayList<>();
        int[] counter = {0};
        for (String id : ids) {
            if (!index.containsKey(id)) {
                strongConnect(id, index, lowLink, onStack, stack, components,
                        outgoing, counter);
            }
        }
        return components;
    }

    private static void strongConnect(String node,
                                      Map<String, Integer> index,
                                      Map<String, Integer> lowLink,
                                      Map<String, Boolean> onStack,
                                      Deque<String> stack,
                                      List<List<String>> components,
                                      Map<String, Set<String>> outgoing,
                                      int[] counter) {
        index.put(node, counter[0]);
        lowLink.put(node, counter[0]);
        counter[0]++;
        stack.push(node);
        onStack.put(node, true);

        for (String neighbour : outgoing.getOrDefault(node, Set.of())) {
            if (!index.containsKey(neighbour)) {
                strongConnect(neighbour, index, lowLink, onStack, stack, components,
                        outgoing, counter);
                lowLink.put(node, Math.min(lowLink.get(node), lowLink.get(neighbour)));
            } else if (Boolean.TRUE.equals(onStack.get(neighbour))) {
                lowLink.put(node, Math.min(lowLink.get(node), index.get(neighbour)));
            }
        }

        if (lowLink.get(node).equals(index.get(node))) {
            List<String> component = new ArrayList<>();
            String member;
            do {
                member = stack.pop();
                onStack.put(member, false);
                component.add(member);
            } while (!member.equals(node));
            components.add(component);
        }
    }
}
