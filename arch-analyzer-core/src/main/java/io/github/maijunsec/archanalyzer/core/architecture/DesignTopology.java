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

import io.github.maijunsec.archanalyzer.core.model.ModelEntity;
import io.github.maijunsec.archanalyzer.core.model.PackageNode;
import io.github.maijunsec.archanalyzer.core.model.Relation;
import io.github.maijunsec.archanalyzer.core.model.RelationKind;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The architecture a project intends, and the dependencies of the model read
 * at that level.
 *
 * <p>The design of a project says which layer may depend on which. The model
 * says what the code does. This class puts the two side by side: the layers
 * the project declared, the dependencies between them, and the ones that the
 * design does not allow.
 *
 * <p>The design is the only source of the rule. The tool does not guess that
 * a package is a layer, and it does not guess which dependency is allowed:
 * the project says so, and the tool says what the code does against it.
 */
public final class DesignTopology {

    /**
     * A layer of the design.
     *
     * @param name     the name of the layer
     * @param packages the packages of the model that belong to it
     * @param weight   the amount of code the layer holds
     */
    public record LayerNode(String name,
                            List<String> packages,
                            int weight) {

        public LayerNode {
            packages = List.copyOf(packages);
        }
    }

    /**
     * A dependency between two layers.
     *
     * @param from    the layer that depends
     * @param to      the layer that is depended upon
     * @param kinds   the kinds of the relations behind the dependency
     * @param weight  the number of relations behind the dependency
     * @param allowed whether the design allows this dependency
     */
    public record Dependency(String from,
                             String to,
                             Map<RelationKind, Integer> kinds,
                             int weight,
                             boolean allowed) {

        public Dependency {
            kinds = Map.copyOf(kinds);
        }
    }

    private final List<LayerNode> layers;
    private final List<Dependency> dependencies;
    private final List<String> outsidePackages;

    private DesignTopology(List<LayerNode> layers,
                           List<Dependency> dependencies,
                           List<String> outsidePackages) {
        this.layers = List.copyOf(layers);
        this.dependencies = List.copyOf(dependencies);
        this.outsidePackages = List.copyOf(outsidePackages);
    }

    /** The design of a project that declares none. */
    public static DesignTopology empty() {
        return new DesignTopology(List.of(), List.of(), List.of());
    }

    /**
     * Builds the map of the design of the project.
     *
     * @param model  the model of the system
     * @param design the architecture the project intends
     * @return the layers of the design and the dependencies between them
     */
    public static DesignTopology of(SystemModel model, ArchitectureConfig.Design design) {
        ArchitectureConfig.Design chosen =
                design == null ? ArchitectureConfig.Design.defaults() : design;
        Map<String, String> packageToLayer = new LinkedHashMap<>();
        Map<String, Set<String>> packagesOfLayer = new LinkedHashMap<>();
        Map<String, Integer> weightOfLayer = new LinkedHashMap<>();
        for (ArchitectureConfig.Layer layer : chosen.layers()) {
            Set<String> owned = new LinkedHashSet<>();
            for (PackageNode pkg : model.packages()) {
                if (!DeclaredPackages.covers(layer.packages(), pkg.fqn())) {
                    continue;
                }
                if (!owned.add(pkg.fqn())) {
                    continue;
                }
                packageToLayer.put(pkg.fqn(), layer.name());
                weightOfLayer.merge(layer.name(), weightOf(pkg), Integer::sum);
            }
            packagesOfLayer.computeIfAbsent(layer.name(), key -> new LinkedHashSet<>())
                    .addAll(owned);
        }

        Map<String, EdgeShape> edges = new LinkedHashMap<>();
        for (Relation relation : model.relations()) {
            String from = layerOf(relation.source(), packageToLayer);
            String to = layerOf(relation.target(), packageToLayer);
            if (from == null || to == null || from.equals(to)) {
                // A dependency inside one layer is not a dependency between
                // two layers.
                continue;
            }
            EdgeShape edge = edges.computeIfAbsent(from + "\u0000" + to,
                    key -> new EdgeShape(from, to));
            edge.kinds.merge(relation.kind(), 1, Integer::sum);
            edge.weight++;
        }

        List<Dependency> dependencies = new ArrayList<>();
        for (EdgeShape edge : edges.values()) {
            dependencies.add(new Dependency(edge.from, edge.to, edge.kinds, edge.weight,
                    chosen.allows(edge.from, edge.to)));
        }

        List<LayerNode> layers = new ArrayList<>();
        for (ArchitectureConfig.Layer layer : chosen.layers()) {
            layers.add(new LayerNode(layer.name(),
                    new ArrayList<>(packagesOfLayer.getOrDefault(layer.name(), Set.of())),
                    weightOfLayer.getOrDefault(layer.name(), 0)));
        }

        List<String> outside = new ArrayList<>();
        for (PackageNode pkg : model.packages()) {
            if (!packageToLayer.containsKey(pkg.fqn())) {
                outside.add(pkg.fqn());
            }
        }

        return new DesignTopology(layers, dependencies, outside);
    }

    /** The layers of the design. */
    public List<LayerNode> layers() {
        return layers;
    }

    /** The dependencies between the layers, with the verdict of the design. */
    public List<Dependency> dependencies() {
        return dependencies;
    }

    /** The dependencies that the design does not allow. */
    public List<Dependency> violations() {
        List<Dependency> out = new ArrayList<>();
        for (Dependency dependency : dependencies) {
            if (!dependency.allowed()) {
                out.add(dependency);
            }
        }
        return out;
    }

    /** The packages of the model that belong to no layer of the design. */
    public List<String> outsidePackages() {
        return outsidePackages;
    }

    /** Whether the design says anything at all. */
    public boolean isEmpty() {
        return layers.isEmpty();
    }

    // ---- the helpers --------------------------------------------------------

    /** The layer an entity belongs to, or null. */
    private static String layerOf(ModelEntity entity, Map<String, String> packageToLayer) {
        String pkg = DependencyGraph.nodeIdOf(entity, DependencyGraph.Level.PACKAGE);
        return pkg == null ? null : packageToLayer.get(pkg);
    }

    /** The amount of code a package holds. */
    private static int weightOf(PackageNode pkg) {
        return pkg.directTypes().size() + pkg.members().size() + pkg.fields().size();
    }

    /** What is known about an edge before its kinds are complete. */
    private static final class EdgeShape {
        private final String from;
        private final String to;
        private final Map<RelationKind, Integer> kinds = new EnumMap<>(RelationKind.class);
        private int weight;

        private EdgeShape(String from, String to) {
            this.from = from;
            this.to = to;
        }
    }
}
