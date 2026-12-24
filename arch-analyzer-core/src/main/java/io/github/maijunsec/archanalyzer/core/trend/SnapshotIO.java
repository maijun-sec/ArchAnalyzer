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

package io.github.maijunsec.archanalyzer.core.trend;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Reads and writes a snapshot file.
 *
 * <p>The file is JSON, because a team keeps it next to its code and reads it
 * with other tools as well. It holds what the comparison needs and nothing
 * that would rot: the findings, the thresholds they were compared against,
 * the quality deficit and the size of the project.
 */
public final class SnapshotIO {

    /** The version of the file format. */
    public static final int VERSION = 1;

    private SnapshotIO() {
    }

    /** Writes a snapshot to a file. */
    public static void write(Snapshot snapshot, Path file) throws IOException {
        ObjectMapper mapper = new ObjectMapper();
        mapper.enable(SerializationFeature.INDENT_OUTPUT);
        mapper.writeValue(file.toFile(), toMap(snapshot));
    }

    /** Reads a snapshot from a file. */
    public static Snapshot read(Path file) throws IOException {
        ObjectMapper mapper = new ObjectMapper();
        Map<String, Object> root = mapper.readValue(
                file.toFile(), new TypeReference<Map<String, Object>>() {
                });
        return fromMap(root);
    }

    /** The file as a map, so that the format is visible in one place. */
    static Map<String, Object> toMap(Snapshot snapshot) {
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("version", VERSION);
        root.put("system", snapshot.system());
        root.put("language", snapshot.language());
        root.put("timestamp", snapshot.timestamp());

        Map<String, Object> baseline = new LinkedHashMap<>();
        baseline.put("name", snapshot.baselineName());
        baseline.put("constants", snapshot.thresholds());
        root.put("baseline", baseline);

        Map<String, Object> qdi = new LinkedHashMap<>();
        qdi.put("total", snapshot.qdiTotal());
        qdi.put("normalizedPerKloc", snapshot.qdiNormalized());
        root.put("qdi", qdi);

        Map<String, Object> shape = new LinkedHashMap<>();
        shape.put("packages", snapshot.shape().packages());
        shape.put("types", snapshot.shape().types());
        shape.put("methods", snapshot.shape().methods());
        shape.put("linesOfCode", snapshot.shape().linesOfCode());
        root.put("shape", shape);

        root.put("flawCounts", snapshot.flawCounts());

        List<Map<String, Object>> findings = new ArrayList<>();
        for (Snapshot.Finding finding : snapshot.findings()) {
            Map<String, Object> one = new LinkedHashMap<>();
            one.put("flawId", finding.flawId());
            one.put("entity", finding.entity());
            one.put("severity", finding.severity());
            findings.add(one);
        }
        root.put("findings", findings);
        return root;
    }

    /** A snapshot from a map. */
    static Snapshot fromMap(Map<String, Object> root) {
        String system = text(root.get("system"));
        String language = text(root.get("language"));
        String timestamp = text(root.get("timestamp"));

        Map<String, Object> baseline = map(root.get("baseline"));
        String baselineName = text(baseline.get("name"));
        Map<String, Double> thresholds = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : map(baseline.get("constants")).entrySet()) {
            thresholds.put(entry.getKey(), number(entry.getValue()));
        }

        Map<String, Object> qdi = map(root.get("qdi"));
        double total = number(qdi.get("total"));
        double normalized = number(qdi.get("normalizedPerKloc"));

        Map<String, Object> shape = map(root.get("shape"));
        Snapshot.Shape size = new Snapshot.Shape(
                integer(shape.get("packages")),
                integer(shape.get("types")),
                integer(shape.get("methods")),
                integer(shape.get("linesOfCode")));

        Map<String, Integer> flawCounts = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : map(root.get("flawCounts")).entrySet()) {
            flawCounts.put(entry.getKey(), (int) number(entry.getValue()));
        }

        List<Snapshot.Finding> findings = new ArrayList<>();
        Object rawFindings = root.get("findings");
        if (rawFindings instanceof List<?> list) {
            for (Object entry : list) {
                if (entry instanceof Map<?, ?> finding) {
                    findings.add(new Snapshot.Finding(
                            text(finding.get("flawId")),
                            text(finding.get("entity")),
                            text(finding.get("severity"))));
                }
            }
        }

        return new Snapshot(system, language, timestamp, baselineName, thresholds,
                total, normalized, flawCounts, findings, size);
    }

    /** A section of the file, read as a map. */
    private static Map<String, Object> map(Object raw) {
        Map<String, Object> map = new LinkedHashMap<>();
        if (raw instanceof Map<?, ?> source) {
            for (Map.Entry<?, ?> entry : source.entrySet()) {
                map.put(String.valueOf(entry.getKey()), entry.getValue());
            }
        }
        return map;
    }

    /** A value of the file, read as text. */
    private static String text(Object raw) {
        return raw == null ? "" : String.valueOf(raw);
    }

    /** A value of the file, read as a number. */
    private static double number(Object raw) {
        if (raw instanceof Number value) {
            return value.doubleValue();
        }
        return raw == null ? 0.0 : Double.parseDouble(String.valueOf(raw));
    }

    /** A value of the file, read as a whole number. */
    private static long integer(Object raw) {
        return (long) number(raw);
    }
}
