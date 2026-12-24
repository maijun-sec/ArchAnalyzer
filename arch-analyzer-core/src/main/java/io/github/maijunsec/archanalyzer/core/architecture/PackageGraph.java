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

import io.github.maijunsec.archanalyzer.core.model.PackageNode;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The package-level dependency graph.
 *
 * <p>Architecture-level defects are structural: they concern the shape of the
 * dependency graph rather than the values of individual metrics, so they are
 * computed here instead of through the metric expression language.
 */
public final class PackageGraph {

    private final Map<String, PackageNode> nodes = new LinkedHashMap<>();
    private final Map<String, Set<String>> outgoing = new LinkedHashMap<>();
    private final Map<String, Set<String>> incoming = new LinkedHashMap<>();

    private PackageGraph() {
    }

    /** Builds the graph from the model, following package-level dependencies. */
    public static PackageGraph from(SystemModel model) {
        PackageGraph graph = new PackageGraph();
        for (PackageNode pkg : model.packages()) {
            graph.nodes.put(pkg.fqn(), pkg);
            graph.outgoing.put(pkg.fqn(), new LinkedHashSet<>());
            graph.incoming.put(pkg.fqn(), new LinkedHashSet<>());
        }
        for (PackageNode pkg : model.packages()) {
            for (String target : pkg.outgoingTargets()) {
                if (!graph.nodes.containsKey(target)) {
                    continue;
                }
                graph.outgoing.get(pkg.fqn()).add(target);
                graph.incoming.get(target).add(pkg.fqn());
            }
        }
        return graph;
    }

    /** The packages in the graph. */
    public List<PackageNode> packages() {
        return new ArrayList<>(nodes.values());
    }

    /** The packages a package depends on. */
    public Set<String> dependenciesOf(String packageFqn) {
        return outgoing.getOrDefault(packageFqn, Set.of());
    }

    /** The packages that depend on a package. */
    public Set<String> dependentsOf(String packageFqn) {
        return incoming.getOrDefault(packageFqn, Set.of());
    }

    /**
     * Finds every strongly connected component of the graph, using Tarjan's
     * algorithm. A component with more than one member, or a single member with a
     * self-loop, is a cyclic dependency.
     */
    public List<List<String>> stronglyConnectedComponents() {
        Map<String, Integer> index = new HashMap<>();
        Map<String, Integer> lowLink = new HashMap<>();
        Map<String, Boolean> onStack = new HashMap<>();
        Deque<String> stack = new ArrayDeque<>();
        List<List<String>> components = new ArrayList<>();
        int[] counter = {0};

        for (String node : nodes.keySet()) {
            if (!index.containsKey(node)) {
                strongConnect(node, index, lowLink, onStack, stack, components, counter);
            }
        }
        return components;
    }

    private void strongConnect(String node,
                               Map<String, Integer> index,
                               Map<String, Integer> lowLink,
                               Map<String, Boolean> onStack,
                               Deque<String> stack,
                               List<List<String>> components,
                               int[] counter) {
        index.put(node, counter[0]);
        lowLink.put(node, counter[0]);
        counter[0]++;
        stack.push(node);
        onStack.put(node, true);

        for (String neighbour : dependenciesOf(node)) {
            if (!index.containsKey(neighbour)) {
                strongConnect(neighbour, index, lowLink, onStack, stack, components, counter);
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

    /** The cyclic components: those that contain a cycle. */
    public List<List<String>> cycles() {
        List<List<String>> cycles = new ArrayList<>();
        for (List<String> component : stronglyConnectedComponents()) {
            if (component.size() > 1) {
                cycles.add(component);
            } else {
                String only = component.get(0);
                if (dependenciesOf(only).contains(only)) {
                    cycles.add(component);
                }
            }
        }
        return cycles;
    }

    /**
     * The edge that closes a cycle: the dependency of a member of the cycle on
     * another member of it, whose removal breaks the cycle.
     *
     * <p>An edge closes a cycle when the member it starts at reaches the member
     * it ends at only through it. That edge is the one that caused the cycle,
     * and it is the one a reader has to look at - the members of the cycle and
     * the place to break it do not name it.
     *
     * @param cycle the members of the cycle
     * @return the two ends of the edge, or an empty list when the cycle has no
     *     such edge
     */
    public List<String> closingEdge(List<String> cycle) {
        Set<String> members = new HashSet<>(cycle);
        for (String from : cycle) {
            for (String to : dependenciesOf(from)) {
                if (members.contains(to) && !reachesWithout(from, to)) {
                    return List.of(from, to);
                }
            }
        }
        return List.of();
    }

    /**
     * Whether the graph reaches the target from the source without the edge
     * between them: the edge that is tested is the one that is left out.
     */
    private boolean reachesWithout(String source, String target) {
        if (source.equals(target)) {
            return false;
        }
        Deque<String> queue = new ArrayDeque<>();
        Set<String> seen = new HashSet<>();
        queue.add(source);
        seen.add(source);
        while (!queue.isEmpty()) {
            String current = queue.poll();
            for (String next : dependenciesOf(current)) {
                if (current.equals(source) && next.equals(target)) {
                    continue;
                }
                if (seen.add(next)) {
                    if (next.equals(target)) {
                        return true;
                    }
                    queue.add(next);
                }
            }
        }
        return false;
    }

    /** The types that cause the dependency of one package on another. */
    public Set<String> originsOf(String from, String to) {
        PackageNode node = nodes.get(from);
        return node == null ? Set.of() : node.originsFor(to);
    }

    /**
     * Suggests where to break a cycle: the member with the fewest external
     * dependencies is the cheapest to extract.
     */
    public String bestBreakPoint(List<String> cycle) {
        String best = null;
        int bestScore = Integer.MAX_VALUE;
        Set<String> members = new HashSet<>(cycle);
        for (String member : cycle) {
            int external = 0;
            for (String dependency : dependenciesOf(member)) {
                if (!members.contains(dependency)) {
                    external++;
                }
            }
            if (external < bestScore) {
                bestScore = external;
                best = member;
            }
        }
        return best;
    }
}
