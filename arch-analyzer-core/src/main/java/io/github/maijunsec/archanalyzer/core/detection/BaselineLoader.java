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

package io.github.maijunsec.archanalyzer.core.detection;

import org.yaml.snakeyaml.Yaml;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Reads a baseline file.
 *
 * <p>The file is YAML and holds a name, a description, the constants and the
 * source of every constant:
 *
 * <pre>
 * name: academic
 * description: the thresholds of the literature
 * minSamples: 30
 * constants:
 *   FEW: 5
 *   VERY_HIGH: 47
 * sources:
 *   FEW: "Lanza and Marinescu 2006"
 * </pre>
 *
 * <p>Only the constants are needed to evaluate a rule. The sources are read
 * as well, because a threshold that cannot be traced is a guess, and the
 * report shows them next to the findings.
 */
public final class BaselineLoader {

    /** The name of the baseline that ships with the tool. */
    public static final String ACADEMIC = "academic";

    /** Where the shipped baseline lives on the classpath. */
    private static final String ACADEMIC_RESOURCE = "/baselines/academic-baseline.yml";

    private BaselineLoader() {
    }

    /**
     * The baseline that ships with the tool.
     *
     * <p>The file is part of the jar, so a missing one is a packaging error
     * rather than something the caller could do anything about.
     */
    public static Baseline bundled() {
        try {
            return loadResource(ACADEMIC_RESOURCE);
        } catch (IOException ex) {
            throw new IllegalStateException(
                    "the baseline that ships with the tool is missing: " + ACADEMIC_RESOURCE, ex);
        }
    }

    /** Reads a baseline from a file. */
    public static Baseline load(Path file) throws IOException {
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            return load(reader);
        }
    }

    /** Reads a baseline from the classpath. */
    public static Baseline loadResource(String resourcePath) throws IOException {
        try (InputStream in = BaselineLoader.class.getResourceAsStream(resourcePath)) {
            if (in == null) {
                throw new IOException("baseline resource not found: " + resourcePath);
            }
            return load(new InputStreamReader(in, StandardCharsets.UTF_8));
        }
    }

    /** Reads a baseline from a reader. */
    @SuppressWarnings("unchecked")
    public static Baseline load(Reader reader) {
        Yaml yaml = new Yaml();
        Map<String, Object> root = yaml.load(reader);
        if (root == null) {
            return Baseline.empty();
        }
        String name = root.get("name") == null ? "" : String.valueOf(root.get("name"));
        String description = root.get("description") == null
                ? ""
                : String.valueOf(root.get("description"));
        int minSamples = root.get("minSamples") == null
                ? 0
                : Integer.parseInt(String.valueOf(root.get("minSamples")));

        Map<String, Double> constants = new LinkedHashMap<>();
        Object rawConstants = root.get("constants");
        if (rawConstants instanceof Map<?, ?> constantMap) {
            for (Map.Entry<?, ?> entry : constantMap.entrySet()) {
                constants.put(String.valueOf(entry.getKey()),
                        Double.parseDouble(String.valueOf(entry.getValue())));
            }
        }

        Map<String, String> sources = new LinkedHashMap<>();
        Object rawSources = root.get("sources");
        if (rawSources instanceof Map<?, ?> sourceMap) {
            for (Map.Entry<?, ?> entry : sourceMap.entrySet()) {
                sources.put(String.valueOf(entry.getKey()), String.valueOf(entry.getValue()));
            }
        }
        return new Baseline(name, description, constants, sources, minSamples);
    }
}
