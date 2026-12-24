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

import io.github.maijunsec.archanalyzer.core.metrics.MetricScope;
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
import java.util.Locale;
import java.util.Map;

/**
 * Loads detection strategies from YAML.
 *
 * <p>Rules live outside the code so that a team can tune thresholds, review the
 * change in a pull request and version it alongside the project.
 *
 * <pre>
 * rules:
 *   - id: GOD_CLASS
 *     name: God Class
 *     scope: TYPE
 *     condition: "wmc >= ${VERY_HIGH} and afd > ${FEW} and tcc < ${TIGHT_COHESION}"
 *     severity: MEDIUM
 *     weight: 1.0
 *     advice: Extract Class
 * </pre>
 *
 * <p>The numbers of a condition come from a baseline, not from the rule file.
 * A reference such as <code>${VERY_HIGH}</code> is resolved while the file is
 * read, so the engine only ever sees plain numbers and the report can name
 * the threshold that was used.
 */
public final class RuleLoader {

    private RuleLoader() {
    }

    /** Loads rules from a YAML file, against the baseline that ships with the tool. */
    public static List<Rule> load(Path file) throws IOException {
        return load(file, BaselineLoader.bundled());
    }

    /** Loads rules from a YAML file, against the given baseline. */
    public static List<Rule> load(Path file, Baseline baseline) throws IOException {
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            return load(reader, baseline);
        }
    }

    /** Loads rules from a classpath resource, against the baseline that ships with the tool. */
    public static List<Rule> loadResource(String resourcePath) throws IOException {
        return loadResource(resourcePath, BaselineLoader.bundled());
    }

    /** Loads rules from a classpath resource, against the given baseline. */
    public static List<Rule> loadResource(String resourcePath, Baseline baseline) throws IOException {
        try (InputStream in = RuleLoader.class.getResourceAsStream(resourcePath)) {
            if (in == null) {
                throw new IOException("rule resource not found: " + resourcePath);
            }
            return load(new InputStreamReader(in, StandardCharsets.UTF_8), baseline);
        }
    }

    /** Loads rules from a reader, against the baseline that ships with the tool. */
    public static List<Rule> load(Reader reader) {
        return load(reader, BaselineLoader.bundled());
    }

    /** Loads rules from a reader, against the given baseline. */
    @SuppressWarnings("unchecked")
    public static List<Rule> load(Reader reader, Baseline baseline) {
        Yaml yaml = new Yaml();
        Map<String, Object> root = yaml.load(reader);
        if (root == null) {
            return List.of();
        }
        Object rawRules = root.get("rules");
        if (!(rawRules instanceof List<?> list)) {
            return List.of();
        }
        List<Rule> rules = new ArrayList<>();
        for (Object element : list) {
            if (element instanceof Map<?, ?> map) {
                rules.add(toRule((Map<String, Object>) map, baseline));
            }
        }
        return rules;
    }

    @SuppressWarnings("unchecked")
    private static Rule toRule(Map<String, Object> map, Baseline baseline) {
        String id = requireString(map, "id");
        String name = map.containsKey("name") ? String.valueOf(map.get("name")) : id;
        MetricScope scope = MetricScope.valueOf(requireString(map, "scope").toUpperCase(Locale.ROOT));

        Expression condition = ExpressionParser.parse(
                baseline.resolve(requireString(map, "condition")));

        List<Rule.SeverityBand> bands = new ArrayList<>();
        Object rawBands = map.get("severityBands");
        if (rawBands instanceof List<?> bandList) {
            for (Object bandElement : bandList) {
                if (bandElement instanceof Map<?, ?> bandMap) {
                    Map<String, Object> band = (Map<String, Object>) bandMap;
                    Expression bandCondition = null;
                    Object when = band.get("when");
                    if (when != null) {
                        bandCondition = ExpressionParser.parse(
                                baseline.resolve(String.valueOf(when)));
                    }
                    Severity severity = Severity.valueOf(String.valueOf(band.get("severity")));
                    double score = band.get("score") == null
                            ? severity.rank()
                            : Double.parseDouble(String.valueOf(band.get("score")));
                    bands.add(new Rule.SeverityBand(bandCondition, severity, score));
                }
            }
        }

        Severity defaultSeverity = map.containsKey("severity")
                ? Severity.valueOf(String.valueOf(map.get("severity")))
                : Severity.MEDIUM;
        double weight = map.get("weight") == null
                ? 1.0
                : Double.parseDouble(String.valueOf(map.get("weight")));

        // The constants of the baseline are available to the condition as well,
        // so that a rule may write a name instead of a number. A rule of its
        // own wins over the baseline.
        Map<String, Double> variables = new LinkedHashMap<>(baseline.constants());
        Object rawVariables = map.get("variables");
        if (rawVariables instanceof Map<?, ?> variableMap) {
            for (Map.Entry<?, ?> entry : variableMap.entrySet()) {
                variables.put(String.valueOf(entry.getKey()),
                        Double.parseDouble(String.valueOf(entry.getValue())));
            }
        }

        List<String> designProperties = new ArrayList<>();
        Object rawProperties = map.get("designProperties");
        if (rawProperties instanceof List<?> propertyList) {
            for (Object property : propertyList) {
                designProperties.add(String.valueOf(property));
            }
        }

        String advice = map.get("advice") == null ? "" : String.valueOf(map.get("advice"));

        String source = map.get("source") == null ? "" : String.valueOf(map.get("source"));
        String thresholdSource = map.get("thresholdSource") == null
                ? ""
                : String.valueOf(map.get("thresholdSource"));

        return new Rule(id, name, scope, condition, bands, defaultSeverity, weight,
                variables, designProperties, advice, source, thresholdSource);
    }

    private static String requireString(Map<String, Object> map, String key) {
        Object value = map.get(key);
        if (value == null) {
            throw new IllegalArgumentException("rule is missing required key: " + key);
        }
        return String.valueOf(value);
    }
}
