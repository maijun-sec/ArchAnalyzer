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

package io.archanalyzer.core.insight;

import io.archanalyzer.core.analysis.AnalysisResult;
import io.archanalyzer.core.architecture.DependencyGraph;
import io.archanalyzer.core.model.BehaviouralNode;
import io.archanalyzer.core.model.ModelEntity;
import io.archanalyzer.core.model.PackageNode;
import io.archanalyzer.core.model.Relation;
import io.archanalyzer.core.model.StructuralNode;
import io.archanalyzer.core.model.SystemModel;
import io.archanalyzer.core.model.TypeNode;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * Answers an insight query over the result of an analysis.
 *
 * <p>The engine reads the model and the measures of the run and answers the
 * question. A field that does not exist is refused with the list of the
 * fields that do: a question about a field nobody has is a mistake of the
 * question, and the tool says so instead of answering with nothing.
 */
public final class InsightQueryEngine {

    /** The fields a question about an edge can speak about. */
    private static final List<String> EDGE_FIELDS = List.of(
            "kind", "from", "to", "from_package", "to_package", "from_file", "to_file");

    /** The fields a question about an entity can speak about. */
    private static final List<String> ENTITY_FIELDS = List.of(
            "name", "package", "kind", "file", "location");

    private InsightQueryEngine() {
    }

    /** Runs a query over the result of an analysis. */
    public static InsightResult run(AnalysisResult result, InsightQuery query) {
        return query.subject() == InsightQuery.Subject.EDGE
                ? overEdges(result, query)
                : overEntities(result, query);
    }

    /** The fields a query of the given subject can speak about. */
    public static List<String> fieldsOf(AnalysisResult result, InsightQuery query) {
        if (query.subject() == InsightQuery.Subject.EDGE) {
            return EDGE_FIELDS;
        }
        List<String> fields = new ArrayList<>(ENTITY_FIELDS);
        fields.addAll(metricIds(result));
        return fields;
    }

    // ---- the edges ----------------------------------------------------------

    private static InsightResult overEdges(AnalysisResult result, InsightQuery query) {
        List<Map<String, String>> rows = new ArrayList<>();
        for (Relation relation : result.model().relations()) {
            Map<String, String> fields = edgeFields(relation);
            if (matches(query.conditions().get(0), fields, Set.copyOf(EDGE_FIELDS))) {
                rows.add(fields);
            }
        }
        return new InsightResult(query.source(), query.subject(),
                List.of("from", "to", "kind"), rows);
    }

    private static Map<String, String> edgeFields(Relation relation) {
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put("kind", relation.kind().name());
        fields.put("from", relation.source().fqn());
        fields.put("to", relation.target().fqn());
        fields.put("from_package", packageOf(relation.source()));
        fields.put("to_package", packageOf(relation.target()));
        fields.put("from_file", fileOf(relation.source()));
        fields.put("to_file", fileOf(relation.target()));
        return fields;
    }

    // ---- the entities -------------------------------------------------------

    private static InsightResult overEntities(AnalysisResult result, InsightQuery query) {
        Set<String> metricIds = metricIds(result);
        Set<String> known = new LinkedHashSet<>(ENTITY_FIELDS);
        known.addAll(metricIds);
        List<String> columns = new ArrayList<>(ENTITY_FIELDS);
        columns.addAll(metricFields(query, metricIds));

        List<Map<String, String>> rows = new ArrayList<>();
        for (ModelEntity entity : entities(result.model())) {
            Map<String, String> fields = entityFields(entity, result, metricIds);
            if (matches(query.conditions().get(0), fields, known)) {
                rows.add(fields);
            }
        }
        return new InsightResult(query.source(), query.subject(), columns, rows);
    }

    private static Map<String, String> entityFields(ModelEntity entity,
                                                    AnalysisResult result,
                                                    Set<String> metricIds) {
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put("name", entity.fqn());
        fields.put("package", packageOf(entity));
        fields.put("kind", kindOf(entity));
        fields.put("file", fileOf(entity));
        fields.put("location", locationOf(entity));
        Map<String, Double> measures = result.metrics().get(entity.fqn());
        if (measures != null) {
            for (Map.Entry<String, Double> measure : measures.entrySet()) {
                if (metricIds.contains(measure.getKey())) {
                    fields.put(measure.getKey(), number(measure.getValue()));
                }
            }
        }
        return fields;
    }

    /** Every entity the model holds. */
    private static List<ModelEntity> entities(SystemModel model) {
        List<ModelEntity> out = new ArrayList<>();
        for (TypeNode type : model.types()) {
            out.add(type);
            out.addAll(type.members());
            out.addAll(type.fields());
        }
        for (PackageNode pkg : model.packages()) {
            out.add(pkg);
            out.addAll(pkg.members());
            out.addAll(pkg.fields());
        }
        return out;
    }

    /** The measures this run computed, by their id. */
    private static Set<String> metricIds(AnalysisResult result) {
        Set<String> ids = new TreeSet<>();
        for (Map<String, Double> measures : result.metrics().values()) {
            ids.addAll(measures.keySet());
        }
        return ids;
    }

    /** The measures a query speaks about, so that they can be shown. */
    private static List<String> metricFields(InsightQuery query, Set<String> metricIds) {
        Set<String> found = new TreeSet<>();
        collectMetricFields(query.conditions().get(0), metricIds, found);
        return new ArrayList<>(found);
    }

    private static void collectMetricFields(InsightQuery.Condition condition,
                                             Set<String> metricIds,
                                             Set<String> found) {
        if (condition instanceof InsightQuery.Condition.Comparison comparison) {
            if (metricIds.contains(comparison.field())) {
                found.add(comparison.field());
            }
            return;
        }
        if (condition instanceof InsightQuery.Condition.Logical logical) {
            collectMetricFields(logical.left(), metricIds, found);
            collectMetricFields(logical.right(), metricIds, found);
            return;
        }
        if (condition instanceof InsightQuery.Condition.Negation negation) {
            collectMetricFields(negation.condition(), metricIds, found);
        }
    }

    // ---- the comparison -----------------------------------------------------

    private static boolean matches(InsightQuery.Condition condition,
                                   Map<String, String> fields,
                                   Set<String> known) {
        if (condition instanceof InsightQuery.Condition.Logical logical) {
            boolean left = matches(logical.left(), fields, known);
            if ("and".equals(logical.operator())) {
                return left && matches(logical.right(), fields, known);
            }
            return left || matches(logical.right(), fields, known);
        }
        if (condition instanceof InsightQuery.Condition.Negation negation) {
            return !matches(negation.condition(), fields, known);
        }
        InsightQuery.Condition.Comparison comparison =
                (InsightQuery.Condition.Comparison) condition;
        String field = comparison.field();
        if (!known.contains(field)) {
            throw new IllegalArgumentException("unknown field '" + field
                    + "'; the fields of this query are: " + String.join(", ", known));
        }
        String actual = fields.get(field);
        if (actual == null) {
            // The entity does not have this measure: it cannot match.
            return false;
        }
        InsightQuery.Value value = comparison.value();
        if (value instanceof InsightQuery.Value.Number number) {
            Double measured = parse(actual);
            if (measured == null) {
                return false;
            }
            return switch (comparison.operator()) {
                case EQUAL -> measured == number.value();
                case NOT_EQUAL -> measured != number.value();
                case GREATER -> measured > number.value();
                case GREATER_OR_EQUAL -> measured >= number.value();
                case LESS -> measured < number.value();
                case LESS_OR_EQUAL -> measured <= number.value();
                default -> throw new IllegalArgumentException("the operator '"
                        + comparison.operator().symbol() + "' cannot be used on the number '"
                        + actual + "' of the field '" + field + "'");
            };
        }
        if (value instanceof InsightQuery.Value.Flag flag) {
            boolean truth = Boolean.parseBoolean(actual);
            return comparison.operator() == InsightQuery.Operator.NOT_EQUAL
                    ? truth != flag.value()
                    : truth == flag.value();
        }
        String text = value instanceof InsightQuery.Value.Pattern pattern
                ? pattern.regex()
                : ((InsightQuery.Value.Text) value).value();
        boolean exact = "kind".equals(field);
        return switch (comparison.operator()) {
            case EQUAL -> exact ? actual.equalsIgnoreCase(text) : actual.equals(text);
            case NOT_EQUAL -> !(exact ? actual.equalsIgnoreCase(text) : actual.equals(text));
            case MATCHES -> java.util.regex.Pattern.compile(text).matcher(actual).find();
            case CONTAINS -> actual.toLowerCase(Locale.ROOT)
                    .contains(text.toLowerCase(Locale.ROOT));
            case STARTS_WITH -> actual.toLowerCase(Locale.ROOT)
                    .startsWith(text.toLowerCase(Locale.ROOT));
            default -> throw new IllegalArgumentException("the operator '"
                    + comparison.operator().symbol() + "' cannot be used on the text '"
                    + actual + "' of the field '" + field + "'");
        };
    }

    // ---- the fields of the model --------------------------------------------

    /** The package an entity belongs to. */
    private static String packageOf(ModelEntity entity) {
        String id = DependencyGraph.nodeIdOf(entity, DependencyGraph.Level.PACKAGE);
        return id == null ? "" : id;
    }

    /** The file an entity was declared in. */
    private static String fileOf(ModelEntity entity) {
        String file = entity.sourceFile();
        return file == null ? "" : file;
    }

    /** Where an entity stands in its file. */
    private static String locationOf(ModelEntity entity) {
        String file = fileOf(entity);
        int line = entity.startLine();
        return line < 0 ? file : file + ":" + line;
    }

    /** The kind of an entity, as the model names it. */
    private static String kindOf(ModelEntity entity) {
        if (entity instanceof TypeNode type) {
            return type.kind().name();
        }
        if (entity instanceof BehaviouralNode member) {
            return member.owner() == null ? "FUNCTION" : "METHOD";
        }
        if (entity instanceof StructuralNode) {
            return "FIELD";
        }
        if (entity instanceof PackageNode pkg) {
            return pkg.kind().name();
        }
        return "ENTITY";
    }

    /** A number as the report writes it. */
    private static String number(Double value) {
        if (value == null) {
            return "";
        }
        if (value == Math.rint(value) && !value.isInfinite()) {
            return String.valueOf((long) value.doubleValue());
        }
        return String.valueOf(value);
    }

    /** Reads a number out of a field, or null when it is not one. */
    private static Double parse(String value) {
        try {
            return Double.valueOf(value);
        } catch (NumberFormatException notANumber) {
            return null;
        }
    }
}
