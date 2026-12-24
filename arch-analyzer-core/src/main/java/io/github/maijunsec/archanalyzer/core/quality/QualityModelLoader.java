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

package io.github.maijunsec.archanalyzer.core.quality;

import org.yaml.snakeyaml.Yaml;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Reads a quality model file.
 *
 * <p>The file is YAML and holds the mapping of the design properties onto the
 * quality attributes, the weight of every attribute, and the weights of the
 * flaw types:
 *
 * <pre>
 * name: default
 * description: the quality model of the tool
 * properties:
 *   SIZE_COMPLEXITY: [UNDERSTANDABILITY, MAINTAINABILITY]
 * attributes:
 *   UNDERSTANDABILITY: 0.20
 * flawWeights:
 *   GOD_CLASS: 1.5
 * </pre>
 *
 * <p>Every design property and every quality attribute has to be named. A
 * mapping that is not written down is a guess, and a guess in the quality
 * index is a number nobody can review - so a file that leaves one out is an
 * error rather than a silent zero.
 *
 * <p>The four quality attributes and the six design properties are the ones
 * the contract knows. The file can weigh them and re-map them, but it cannot
 * introduce a new attribute: the aggregation of the quality index is written
 * against the enum.
 */
public final class QualityModelLoader {

    /** The name of the model that ships with the tool. */
    public static final String BUNDLED = "bundled";

    /** Where the shipped model lives on the classpath. */
    private static final String BUNDLED_RESOURCE = "/quality/quality-model.yml";

    private QualityModelLoader() {
    }

    /**
     * The model that ships with the tool.
     *
     * <p>The file is part of the jar, so a missing one is a packaging error
     * rather than something the caller could do anything about.
     */
    public static QualityModel bundled() {
        try (InputStream in = QualityModelLoader.class.getResourceAsStream(BUNDLED_RESOURCE)) {
            if (in == null) {
                throw new IOException("quality model resource not found: " + BUNDLED_RESOURCE);
            }
            return load(new InputStreamReader(in, StandardCharsets.UTF_8),
                    "bundled:" + BUNDLED_RESOURCE);
        } catch (IOException ex) {
            throw new IllegalStateException(
                    "the quality model that ships with the tool is missing: " + BUNDLED_RESOURCE, ex);
        }
    }

    /** Reads a quality model from a file. */
    public static QualityModel load(Path file) throws IOException {
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            return load(reader, file.toString());
        }
    }

    /** Reads a quality model from the classpath. */
    public static QualityModel loadResource(String resourcePath) throws IOException {
        try (InputStream in = QualityModelLoader.class.getResourceAsStream(resourcePath)) {
            if (in == null) {
                throw new IOException("quality model resource not found: " + resourcePath);
            }
            return load(new InputStreamReader(in, StandardCharsets.UTF_8), resourcePath);
        }
    }

    /** Reads a quality model from a reader. */
    public static QualityModel load(Reader reader) {
        return load(reader, "");
    }

    /** Reads a quality model from a reader, naming where it came from. */
    @SuppressWarnings("unchecked")
    private static QualityModel load(Reader reader, String source) {
        Yaml yaml = new Yaml();
        Map<String, Object> root = yaml.load(reader);
        if (root == null) {
            throw new IllegalArgumentException("the quality model file is empty");
        }
        String name = text(root.get("name"), BUNDLED);
        String description = text(root.get("description"), "");
        QualityModel model = new QualityModel(name, description,
                source.isBlank() ? BUNDLED : source);

        Map<String, Object> properties = map(root.get("properties"));
        for (DesignProperty property : DesignProperty.values()) {
            Object raw = properties.get(property.name());
            if (raw == null) {
                throw new IllegalArgumentException("the quality model does not map the design property '"
                        + property.name() + "'");
            }
            List<QualityAttribute> attributes = new ArrayList<>();
            for (Object entry : list(raw)) {
                attributes.add(attribute(String.valueOf(entry)));
            }
            model.map(property, attributes.toArray(new QualityAttribute[0]));
        }

        Map<String, Object> attributes = map(root.get("attributes"));
        for (QualityAttribute attribute : QualityAttribute.values()) {
            Object raw = attributes.get(attribute.name());
            if (raw == null) {
                throw new IllegalArgumentException("the quality model does not weigh the quality attribute '"
                        + attribute.name() + "'");
            }
            model.weight(attribute, Double.parseDouble(String.valueOf(raw)));
        }

        for (Map.Entry<String, Object> entry : map(root.get("flawWeights")).entrySet()) {
            model.flawWeight(entry.getKey(), Double.parseDouble(String.valueOf(entry.getValue())));
        }
        return model;
    }

    /** The quality attribute of a name. */
    private static QualityAttribute attribute(String name) {
        try {
            return QualityAttribute.valueOf(name);
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("unknown quality attribute '" + name + "'", ex);
        }
    }

    /** A section of the file, read as a map. */
    @SuppressWarnings("unchecked")
    private static Map<String, Object> map(Object raw) {
        if (raw == null) {
            return new LinkedHashMap<>();
        }
        if (!(raw instanceof Map<?, ?>)) {
            throw new IllegalArgumentException("expected a mapping, found: " + raw);
        }
        Map<String, Object> map = new LinkedHashMap<>();
        for (Map.Entry<?, ?> entry : ((Map<?, ?>) raw).entrySet()) {
            map.put(String.valueOf(entry.getKey()), entry.getValue());
        }
        return map;
    }

    /** A section of the file, read as a list. */
    @SuppressWarnings("unchecked")
    private static List<Object> list(Object raw) {
        if (raw instanceof List<?> values) {
            return new ArrayList<>(values);
        }
        if (raw == null) {
            return List.of();
        }
        throw new IllegalArgumentException("expected a list, found: " + raw);
    }

    /** A value of the file, read as text. */
    private static String text(Object raw, String fallback) {
        return raw == null ? fallback : String.valueOf(raw);
    }
}
