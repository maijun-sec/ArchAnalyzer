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

package io.archanalyzer.core.architecture;

import io.archanalyzer.core.model.ModelEntity;
import io.archanalyzer.core.model.PackageNode;
import io.archanalyzer.core.model.Relation;
import io.archanalyzer.core.model.RelationKind;
import io.archanalyzer.core.model.SystemModel;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The services and the databases a project declares, and the map between them.
 *
 * <p>The model of the tool knows packages and types, and it knows which of
 * them depend on which. It does not know that a group of packages is a
 * service, and it cannot know it: only the project does. So the project
 * declares its services and its databases in its rule file, and this class
 * turns that declaration into a map.
 *
 * <p>The declaration is the only source of the map. The tool does not guess
 * that a package is a service because it talks to the network, and it does
 * not guess that a call leaves the process: a call that leaves the process
 * calls a service of another project, and this project does not have that
 * service in its model. What the tool can say is which service of the
 * project uses which other service of the project, and which service uses
 * which database - both of them read off the declaration and the relations
 * of the model.
 *
 * <p>A package that no service claims is not lost: the topology keeps it in
 * {@link #unassignedPackages()}, and a package that the declaration names
 * but the model does not have is kept in {@link #missingPackages()}. Both
 * are said out loud in the report, because a map that hides what it does not
 * know is worth less than the one that says it.
 */
public final class ServiceTopology {

    /**
     * A service of the declared architecture.
     *
     * @param name        the name of the service
     * @param description what the service does, as the project wrote it
     * @param packages    the packages of the model that belong to it
     * @param exposes     the interfaces the service offers
     * @param weight      the amount of code the service holds
     */
    public record ServiceNode(String name,
                              String description,
                              List<String> packages,
                              List<String> exposes,
                              int weight) {

        public ServiceNode {
            description = description == null ? "" : description;
            packages = List.copyOf(packages);
            exposes = List.copyOf(exposes);
        }
    }

    /**
     * A database of the declared architecture.
     *
     * @param name        the name of the database
     * @param kind        what kind of database it is, as the project wrote it
     * @param description what the database holds, as the project wrote it
     * @param packages    the packages of the model that talk to it
     * @param services    the services that reach it
     */
    public record DatabaseNode(String name,
                                String kind,
                                String description,
                                List<String> packages,
                                List<String> services) {

        public DatabaseNode {
            kind = kind == null ? "" : kind;
            description = description == null ? "" : description;
            packages = List.copyOf(packages);
            services = List.copyOf(services);
        }
    }

    /**
     * An edge of the map: who uses whom.
     *
     * @param from   the name of the one that uses
     * @param to     the name of the one that is used
     * @param kinds  the kinds of the relations behind the edge
     * @param weight the number of relations behind the edge
     */
    public record Edge(String from,
                       String to,
                       Map<RelationKind, Integer> kinds,
                       int weight) {

        public Edge {
            kinds = Map.copyOf(kinds);
        }
    }

    private final List<ServiceNode> services;
    private final List<DatabaseNode> databases;
    private final List<Edge> serviceEdges;
    private final List<Edge> databaseEdges;
    private final List<String> unassignedPackages;
    private final List<String> missingPackages;
    private final Map<String, String> packageToService;

    private ServiceTopology(List<ServiceNode> services,
                            List<DatabaseNode> databases,
                            List<Edge> serviceEdges,
                            List<Edge> databaseEdges,
                            List<String> unassignedPackages,
                            List<String> missingPackages,
                            Map<String, String> packageToService) {
        this.services = List.copyOf(services);
        this.databases = List.copyOf(databases);
        this.serviceEdges = List.copyOf(serviceEdges);
        this.databaseEdges = List.copyOf(databaseEdges);
        this.unassignedPackages = List.copyOf(unassignedPackages);
        this.missingPackages = List.copyOf(missingPackages);
        this.packageToService = Map.copyOf(packageToService);
    }

    /** The map of a project that declares nothing. */
    public static ServiceTopology empty() {
        return new ServiceTopology(List.of(), List.of(), List.of(), List.of(),
                List.of(), List.of(), Map.of());
    }

    /**
     * Builds the map of the declared architecture.
     *
     * @param model  the model of the system
     * @param config the declaration of the services and the databases
     * @return the map of the services and the databases
     */
    public static ServiceTopology of(SystemModel model, ArchitectureConfig config) {
        ArchitectureConfig chosen = config == null ? ArchitectureConfig.defaults() : config;
        Map<String, String> packageToService = new LinkedHashMap<>();
        Map<String, Set<String>> packagesOfService = new LinkedHashMap<>();
        Map<String, Integer> weightOfService = new LinkedHashMap<>();
        List<String> missing = new ArrayList<>();

        for (ArchitectureConfig.Service declared : chosen.services()) {
            Set<String> owned = new LinkedHashSet<>();
            for (PackageNode pkg : model.packages()) {
                if (!covers(declared.packages(), pkg.fqn())) {
                    continue;
                }
                if (!owned.add(pkg.fqn())) {
                    continue;
                }
                packageToService.put(pkg.fqn(), declared.name());
                weightOfService.merge(declared.name(), weightOf(pkg), Integer::sum);
            }
            packagesOfService.computeIfAbsent(declared.name(), key -> new LinkedHashSet<>())
                    .addAll(owned);
            for (String declaredPackage : declared.packages()) {
                if (!matchesAny(model, declaredPackage)) {
                    missing.add(declared.name() + ": " + declaredPackage);
                }
            }
        }

        // The edges between the services: the relations of the model, read at
        // the level of the services.
        Map<String, EdgeShape> serviceEdges = new LinkedHashMap<>();
        for (Relation relation : model.relations()) {
            String from = serviceOf(relation.source(), packageToService);
            String to = serviceOf(relation.target(), packageToService);
            if (from == null || to == null || from.equals(to)) {
                continue;
            }
            EdgeShape edge = serviceEdges.computeIfAbsent(from + "\u0000" + to,
                    key -> new EdgeShape(from, to));
            edge.kinds.merge(relation.kind(), 1, Integer::sum);
            edge.weight++;
        }

        // The edges between the services and the databases.
        List<DatabaseNode> databases = new ArrayList<>();
        Map<String, EdgeShape> databaseEdges = new LinkedHashMap<>();
        for (ArchitectureConfig.Database declared : chosen.databases()) {
            Set<String> touched = new LinkedHashSet<>();
            Set<String> users = new LinkedHashSet<>();
            for (PackageNode pkg : model.packages()) {
                if (!covers(declared.packages(), pkg.fqn())) {
                    continue;
                }
                touched.add(pkg.fqn());
                String owner = packageToService.get(pkg.fqn());
                if (owner != null) {
                    users.add(owner);
                }
            }
            for (String declaredPackage : declared.packages()) {
                if (!matchesAny(model, declaredPackage)) {
                    missing.add(declared.name() + ": " + declaredPackage);
                }
            }
            databases.add(new DatabaseNode(declared.name(), declared.kind(),
                    declared.description(), new ArrayList<>(touched),
                    new ArrayList<>(users)));
            for (String user : users) {
                EdgeShape edge = databaseEdges.computeIfAbsent(user + "\u0000" + declared.name(),
                        key -> new EdgeShape(user, declared.name()));
                edge.weight += touched.size();
            }
        }

        List<ServiceNode> services = new ArrayList<>();
        for (ArchitectureConfig.Service declared : chosen.services()) {
            Set<String> owned = packagesOfService.getOrDefault(declared.name(), Set.of());
            services.add(new ServiceNode(declared.name(), declared.description(),
                    new ArrayList<>(owned), declared.exposes(),
                    weightOfService.getOrDefault(declared.name(), 0)));
        }

        List<String> unassigned = new ArrayList<>();
        for (PackageNode pkg : model.packages()) {
            if (!packageToService.containsKey(pkg.fqn())) {
                unassigned.add(pkg.fqn());
            }
        }

        return new ServiceTopology(services, databases,
                edges(serviceEdges), edges(databaseEdges), unassigned, missing,
                packageToService);
    }

    /** The services of the declared architecture. */
    public List<ServiceNode> services() {
        return services;
    }

    /** The databases of the declared architecture. */
    public List<DatabaseNode> databases() {
        return databases;
    }

    /** The edges between the services. */
    public List<Edge> serviceEdges() {
        return serviceEdges;
    }

    /** The edges between the services and the databases. */
    public List<Edge> databaseEdges() {
        return databaseEdges;
    }

    /** The packages of the model that no service claims. */
    public List<String> unassignedPackages() {
        return unassignedPackages;
    }

    /** The packages the declaration names but the model does not have. */
    public List<String> missingPackages() {
        return missingPackages;
    }

    /** Whether the project declared nothing at all. */
    public boolean isEmpty() {
        return services.isEmpty() && databases.isEmpty();
    }

    /**
     * The service an entity belongs to.
     *
     * @param entity the entity to place
     * @return the name of the service, or null when it belongs to none
     */
    public String serviceOf(ModelEntity entity) {
        String pkg = DependencyGraph.nodeIdOf(entity, DependencyGraph.Level.PACKAGE);
        return pkg == null ? null : packageToService.get(pkg);
    }

    /** The services that depend on the given service. */
    public List<String> consumersOf(String service) {
        List<String> out = new ArrayList<>();
        for (Edge edge : serviceEdges) {
            if (edge.to().equals(service) && !out.contains(edge.from())) {
                out.add(edge.from());
            }
        }
        return out;
    }

    /** The services the given service depends on. */
    public List<String> dependenciesOf(String service) {
        List<String> out = new ArrayList<>();
        for (Edge edge : serviceEdges) {
            if (edge.from().equals(service) && !out.contains(edge.to())) {
                out.add(edge.to());
            }
        }
        return out;
    }

    // ---- the helpers --------------------------------------------------------

    /** The name of the service an entity belongs to, or null. */
    private static String serviceOf(ModelEntity entity, Map<String, String> packageToService) {
        String pkg = DependencyGraph.nodeIdOf(entity, DependencyGraph.Level.PACKAGE);
        return pkg == null ? null : packageToService.get(pkg);
    }

    /** Whether one of the declared names covers the package. */
    private static boolean covers(List<String> declared, String packageFqn) {
        for (String name : declared) {
            if (name.equals(packageFqn) || packageFqn.startsWith(name + ".")) {
                return true;
            }
        }
        return false;
    }

    /** Whether the model has a package the declared name covers. */
    private static boolean matchesAny(SystemModel model, String declared) {
        for (PackageNode pkg : model.packages()) {
            if (pkg.fqn().equals(declared) || pkg.fqn().startsWith(declared + ".")) {
                return true;
            }
        }
        return false;
    }

    /** The amount of code a package holds. */
    private static int weightOf(PackageNode pkg) {
        return pkg.directTypes().size() + pkg.members().size() + pkg.fields().size();
    }

    /** The edges of the map, in the order they were found. */
    private static List<Edge> edges(Map<String, EdgeShape> shapes) {
        List<Edge> out = new ArrayList<>();
        for (EdgeShape shape : shapes.values()) {
            out.add(new Edge(shape.from, shape.to, shape.kinds, shape.weight));
        }
        return out;
    }

    /** What is known about an edge before its kinds are complete. */
    private static final class EdgeShape {
        private final String from;
        private final String to;
        private final Map<RelationKind, Integer> kinds = new java.util.EnumMap<>(RelationKind.class);
        private int weight;

        private EdgeShape(String from, String to) {
            this.from = from;
            this.to = to;
        }
    }
}
