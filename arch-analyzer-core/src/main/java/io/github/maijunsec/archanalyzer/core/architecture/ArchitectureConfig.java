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

import io.github.maijunsec.archanalyzer.core.detection.Severity;
import org.yaml.snakeyaml.Yaml;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Thresholds of the architecture layer, and the architecture a project declares.
 *
 * <p>The architecture defects are structural rather than metric based: they are
 * read off the shape of the dependency graph. Even so, the few numbers they
 * depend on live in a YAML file, next to the detection strategies, so that a
 * team can review every threshold of the tool in one place.
 *
 * <p>The same file carries the architecture a project declares: the services
 * and the databases it runs, and the layers it wants. The model of the tool
 * knows packages and types; it cannot know that a group of packages is a
 * service or a layer, because only the project knows that. So the project says
 * it, and the tool reports what the code does against it.
 */
public record ArchitectureConfig(CyclicDependencies cyclicDependencies,
                                 Design design,
                                 List<Service> services,
                                 List<Database> databases) {

    public ArchitectureConfig {
        if (cyclicDependencies == null) {
            cyclicDependencies = CyclicDependencies.defaults();
        }
        if (design == null) {
            design = Design.defaults();
        }
        services = List.copyOf(services);
        databases = List.copyOf(databases);
    }

    /** A configuration without a declared architecture. */
    public ArchitectureConfig(CyclicDependencies cyclicDependencies) {
        this(cyclicDependencies, Design.defaults(), List.of(), List.of());
    }

    /** A configuration with the thresholds and the declared services. */
    public ArchitectureConfig(CyclicDependencies cyclicDependencies,
                              List<Service> services,
                              List<Database> databases) {
        this(cyclicDependencies, Design.defaults(), services, databases);
    }

    /** The built-in defaults, used when no configuration file is supplied. */
    public static ArchitectureConfig defaults() {
        return new ArchitectureConfig(CyclicDependencies.defaults(), Design.defaults(),
                List.of(), List.of());
    }

    /** Loads the configuration from a YAML file. */
    public static ArchitectureConfig load(Path file) throws IOException {
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            return load(reader);
        }
    }

    /** Loads the configuration from a classpath resource. */
    public static ArchitectureConfig loadResource(String resourcePath) throws IOException {
        try (InputStream in = ArchitectureConfig.class.getResourceAsStream(resourcePath)) {
            if (in == null) {
                throw new IOException("architecture configuration not found: " + resourcePath);
            }
            return load(new InputStreamReader(in, StandardCharsets.UTF_8));
        }
    }

    @SuppressWarnings("unchecked")
    public static ArchitectureConfig load(Reader reader) {
        Yaml yaml = new Yaml();
        Object root = yaml.load(reader);
        if (!(root instanceof Map<?, ?> map)) {
            return defaults();
        }
        Object architecture = map.get("architecture");
        if (!(architecture instanceof Map<?, ?> section)) {
            return defaults();
        }
        CyclicDependencies cyclic = CyclicDependencies.defaults();
        Object cyclicSection = section.get("cyclicDependencies");
        if (cyclicSection instanceof Map<?, ?> cyclicMap) {
            cyclic = CyclicDependencies.from(cyclicMap);
        }
        return new ArchitectureConfig(cyclic,
                designOf(section.get("design")),
                servicesOf(section.get("services")),
                databasesOf(section.get("databases")));
    }

    /**
     * Settings of the cyclic dependency check.
     *
     * @param enabled       whether the check runs at all
     * @param minCycleSize  the smallest cycle that is reported
     * @param severity      severity assigned to a reported cycle
     * @param score         score contribution of a reported cycle
     */
    public record CyclicDependencies(boolean enabled,
                                    int minCycleSize,
                                    Severity severity,
                                    double score) {

        public static CyclicDependencies defaults() {
            return new CyclicDependencies(true, 2, Severity.HIGH, 3.0);
        }

        @SuppressWarnings("unchecked")
        static CyclicDependencies from(Map<?, ?> map) {
            CyclicDependencies defaults = defaults();
            Object enabled = map.get("enabled");
            Object minCycleSize = map.get("minCycleSize");
            Object severity = map.get("severity");
            Object score = map.get("score");
            return new CyclicDependencies(
                    enabled == null ? defaults.enabled() : Boolean.parseBoolean(String.valueOf(enabled)),
                    minCycleSize == null ? defaults.minCycleSize() : Integer.parseInt(String.valueOf(minCycleSize)),
                    severity == null ? defaults.severity() : Severity.valueOf(String.valueOf(severity)),
                    score == null ? defaults.score() : Double.parseDouble(String.valueOf(score)));
        }
    }

    /**
     * The architecture a project intends.
     *
     * <p>The layers are written from the most abstract to the most concrete.
     * The dependencies between them that the project allows are named in
     * {@code allowed}; when the project names none, the order of the layers
     * is the rule, and a layer may depend on the layers above it and never on
     * the ones below it.
     *
     * @param enabled  whether the design is checked at all
     * @param severity severity assigned to a violation
     * @param score    score contribution of a violation
     * @param layers   the layers of the design
     * @param allowed  the dependencies between the layers that are allowed
     */
    public record Design(boolean enabled,
                         Severity severity,
                         double score,
                         List<Layer> layers,
                         List<Allowed> allowed) {

        public Design {
            severity = severity == null ? Severity.HIGH : severity;
            layers = List.copyOf(layers);
            allowed = List.copyOf(allowed);
        }

        /** The design of a project that declares none. */
        public static Design defaults() {
            return new Design(false, Severity.HIGH, 3.0, List.of(), List.of());
        }

        /**
         * Whether a layer may depend on the other one.
         *
         * @param from the layer that would depend
         * @param to   the layer that would be depended upon
         * @return true when the design allows the dependency
         */
        public boolean allows(String from, String to) {
            if (from == null || to == null || from.equals(to)) {
                // A layer that depends on itself is not a violation.
                return true;
            }
            for (Allowed pair : allowed) {
                if (pair.from().equals(from) && pair.to().equals(to)) {
                    return true;
                }
            }
            if (!allowed.isEmpty()) {
                // The project named the dependencies that are allowed, so
                // every other one is a violation.
                return false;
            }
            int fromLayer = indexOf(from);
            int toLayer = indexOf(to);
            return fromLayer >= 0 && toLayer >= 0 && toLayer < fromLayer;
        }

        /** The place of a layer in the order of the design, or -1. */
        public int indexOf(String name) {
            for (int i = 0; i < layers.size(); i++) {
                if (layers.get(i).name().equals(name)) {
                    return i;
                }
            }
            return -1;
        }
    }

    /**
     * A layer of the design.
     *
     * @param name     the name of the layer
     * @param packages the packages that belong to it; a name covers the
     *                 package itself and the packages below it
     */
    public record Layer(String name, List<String> packages) {

        public Layer {
            if (name == null || name.isBlank()) {
                throw new IllegalArgumentException("a declared layer needs a name");
            }
            packages = List.copyOf(packages);
        }
    }

    /**
     * A dependency between two layers that the design allows.
     *
     * @param from the layer that may depend
     * @param to   the layer that may be depended upon
     */
    public record Allowed(String from, String to) {

        public Allowed {
            if (from == null || from.isBlank() || to == null || to.isBlank()) {
                throw new IllegalArgumentException(
                        "an allowed dependency needs the names of two layers");
            }
        }
    }

    /**
     * A service of the project.
     *
     * @param name        the name of the service
     * @param packages    the packages that belong to it; a name covers the
     *                    package itself and the packages below it
     * @param exposes     the interfaces the service offers
     * @param description what the service does
     */
    public record Service(String name,
                          List<String> packages,
                          List<String> exposes,
                          String description) {

        public Service {
            if (name == null || name.isBlank()) {
                throw new IllegalArgumentException("a declared service needs a name");
            }
            packages = List.copyOf(packages);
            exposes = List.copyOf(exposes);
            description = description == null ? "" : description;
        }
    }

    /**
     * A database of the project.
     *
     * @param name        the name of the database
     * @param kind        what kind of database it is
     * @param packages    the packages that talk to it
     * @param description what the database holds
     */
    public record Database(String name,
                           String kind,
                           List<String> packages,
                           String description) {

        public Database {
            if (name == null || name.isBlank()) {
                throw new IllegalArgumentException("a declared database needs a name");
            }
            kind = kind == null ? "" : kind;
            packages = List.copyOf(packages);
            description = description == null ? "" : description;
        }
    }

    // ---- the reading of the declaration --------------------------------------

    /** The design of the declaration. */
    private static Design designOf(Object section) {
        if (!(section instanceof Map<?, ?> map)) {
            return Design.defaults();
        }
        boolean enabled = true;
        Object enabledSection = map.get("enabled");
        if (enabledSection != null) {
            enabled = Boolean.parseBoolean(String.valueOf(enabledSection));
        }
        Severity severity = Severity.HIGH;
        Object severitySection = map.get("severity");
        if (severitySection != null) {
            severity = Severity.valueOf(
                    String.valueOf(severitySection).trim().toUpperCase(Locale.ROOT));
        }
        double score = 3.0;
        Object scoreSection = map.get("score");
        if (scoreSection != null) {
            score = Double.parseDouble(String.valueOf(scoreSection));
        }
        return new Design(enabled, severity, score,
                layersOf(map.get("layers")), allowedOf(map.get("allowed")));
    }

    /** The layers of the design. */
    private static List<Layer> layersOf(Object section) {
        if (!(section instanceof List<?> entries)) {
            return List.of();
        }
        List<Layer> layers = new ArrayList<>();
        Set<String> names = new LinkedHashSet<>();
        for (Object entry : entries) {
            if (!(entry instanceof Map<?, ?> map)) {
                continue;
            }
            String name = text(map.get("name"));
            if (name.isBlank()) {
                throw new IllegalArgumentException("a declared layer needs a name");
            }
            if (!names.add(name)) {
                throw new IllegalArgumentException("the layer '" + name
                        + "' is declared twice");
            }
            layers.add(new Layer(name, strings(map.get("packages"))));
        }
        return layers;
    }

    /** The dependencies between the layers that the design allows. */
    private static List<Allowed> allowedOf(Object section) {
        if (!(section instanceof List<?> entries)) {
            return List.of();
        }
        List<Allowed> allowed = new ArrayList<>();
        for (Object entry : entries) {
            if (!(entry instanceof Map<?, ?> map)) {
                continue;
            }
            allowed.add(new Allowed(text(map.get("from")), text(map.get("to"))));
        }
        return allowed;
    }

    /** The services of the declaration. */
    private static List<Service> servicesOf(Object section) {
        if (!(section instanceof List<?> entries)) {
            return List.of();
        }
        List<Service> services = new ArrayList<>();
        Set<String> names = new LinkedHashSet<>();
        for (Object entry : entries) {
            if (!(entry instanceof Map<?, ?> map)) {
                continue;
            }
            String name = text(map.get("name"));
            if (name.isBlank()) {
                throw new IllegalArgumentException("a declared service needs a name");
            }
            if (!names.add(name)) {
                throw new IllegalArgumentException("the service '" + name
                        + "' is declared twice");
            }
            services.add(new Service(name,
                    strings(map.get("packages")),
                    strings(map.get("exposes")),
                    text(map.get("description"))));
        }
        return services;
    }

    /** The databases of the declaration. */
    private static List<Database> databasesOf(Object section) {
        if (!(section instanceof List<?> entries)) {
            return List.of();
        }
        List<Database> databases = new ArrayList<>();
        Set<String> names = new LinkedHashSet<>();
        for (Object entry : entries) {
            if (!(entry instanceof Map<?, ?> map)) {
                continue;
            }
            String name = text(map.get("name"));
            if (name.isBlank()) {
                throw new IllegalArgumentException("a declared database needs a name");
            }
            if (!names.add(name)) {
                throw new IllegalArgumentException("the database '" + name
                        + "' is declared twice");
            }
            databases.add(new Database(name,
                    text(map.get("kind")),
                    strings(map.get("packages")),
                    text(map.get("description"))));
        }
        return databases;
    }

    /** A value of the declaration as text. */
    private static String text(Object value) {
        return value == null ? "" : String.valueOf(value).trim();
    }

    /** A list of values of the declaration. */
    private static List<String> strings(Object value) {
        if (value == null) {
            return List.of();
        }
        if (value instanceof List<?> list) {
            List<String> out = new ArrayList<>();
            for (Object entry : list) {
                String text = text(entry);
                if (!text.isBlank()) {
                    out.add(text);
                }
            }
            return out;
        }
        String text = text(value);
        return text.isBlank() ? List.of() : List.of(text);
    }
}
