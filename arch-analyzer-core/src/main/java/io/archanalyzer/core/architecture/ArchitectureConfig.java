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
import java.util.Map;

/**
 * Thresholds of the architecture layer.
 *
 * <p>The architecture defects are structural rather than metric based: they are
 * read off the shape of the dependency graph. Even so, the few numbers they
 * depend on live in a YAML file, next to the detection strategies, so that a
 * team can review every threshold of the tool in one place.
 */
public record ArchitectureConfig(CyclicDependencies cyclicDependencies) {

    public ArchitectureConfig {
        if (cyclicDependencies == null) {
            cyclicDependencies = CyclicDependencies.defaults();
        }
    }

    /** The built-in defaults, used when no configuration file is supplied. */
    public static ArchitectureConfig defaults() {
        return new ArchitectureConfig(CyclicDependencies.defaults());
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
        Object cyclic = section.get("cyclicDependencies");
        if (!(cyclic instanceof Map<?, ?> cyclicMap)) {
            return defaults();
        }
        return new ArchitectureConfig(CyclicDependencies.from(cyclicMap));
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
}