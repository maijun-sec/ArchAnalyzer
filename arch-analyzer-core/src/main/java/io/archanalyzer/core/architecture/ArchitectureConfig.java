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

import io.archanalyzer.core.detection.Severity;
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
 * <p>The same file carries the services and the databases of the project. The
 * model of the tool knows packages and types; it cannot know that a group of
 * packages is a service, because only the project knows that. So the project
 * says it, and the tool draws the map of what it was told.
 */
public record ArchitectureConfig(CyclicDependencies cyclicDependencies,
                                 List<Service> services,
                                 List<Database> databases) {

    public ArchitectureConfig {
        if (cyclicDependencies == null) {
            cyclicDependencies = CyclicDependencies.defaults();
        }
        services = List.copyOf(services);
        databases = List.copyOf(databases);
    }

    /** A configuration without a declared architecture. */
    public ArchitectureConfig(CyclicDependencies cyclicDependencies) {
        this(cyclicDependencies, List.of(), List.of());
    }

    /** The built-in defaults, used when no configuration file is supplied. */
    public static ArchitectureConfig defaults() {
        return new ArchitectureConfig(CyclicDependencies.defaults(), List.of(), List.of());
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
