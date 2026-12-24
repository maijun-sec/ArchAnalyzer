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

package io.github.maijunsec.archanalyzer.core.report;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import io.github.maijunsec.archanalyzer.core.accuracy.AccuracyAudit;
import io.github.maijunsec.archanalyzer.core.model.ReferenceKind;
import io.github.maijunsec.archanalyzer.core.model.UnresolvedReference;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Writes the accuracy audit as JSON.
 *
 * <p>The audit is a separate artifact from the analysis report on purpose: it
 * is about the analysis and not about the code. A team that wants to know
 * whether the numbers of a run can be trusted reads this file; a tool that
 * wants to compare two runs reads the same file twice.
 */
public final class AccuracyReportWriter {

    private final ObjectMapper mapper = new ObjectMapper()
            .enable(SerializationFeature.INDENT_OUTPUT);

    /** Writes the audit to a file. */
    public void write(AccuracyAudit audit, Path target) throws IOException {
        if (target.getParent() != null) {
            Files.createDirectories(target.getParent());
        }
        Files.writeString(target, toJson(audit), StandardCharsets.UTF_8);
    }

    /** Renders the audit as a JSON string. */
    public String toJson(AccuracyAudit audit) {
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("system", audit.model().name());
        root.put("language", audit.model().language());

        Map<String, Object> verdict = new LinkedHashMap<>();
        verdict.put("state", audit.verdict().state());
        verdict.put("findings", audit.verdict().findings());
        root.put("verdict", verdict);

        root.put("resolution", resolutionMap(audit));
        root.put("unmeasured", unmeasuredMap(audit));
        root.put("unresolved", unresolvedMap(audit));
        root.put("metrics", metricsMap(audit));

        try {
            return mapper.writeValueAsString(root);
        } catch (IOException ex) {
            throw new IllegalStateException("failed to render the accuracy audit", ex);
        }
    }

    /** The resolution of every kind of reference. */
    private Map<String, Object> resolutionMap(AccuracyAudit audit) {
        Map<String, Object> map = new LinkedHashMap<>();
        int total = 0;
        int resolved = 0;
        int unresolved = 0;
        List<Map<String, Object>> byKind = new ArrayList<>();
        for (AccuracyAudit.ReferenceAccuracy accuracy : audit.referenceAccuracy()) {
            total += accuracy.total();
            resolved += accuracy.resolved();
            unresolved += accuracy.unresolved();
            Map<String, Object> one = new LinkedHashMap<>();
            one.put("kind", accuracy.kind().name());
            one.put("label", accuracy.kind().label());
            one.put("total", accuracy.total());
            one.put("resolved", accuracy.resolved());
            one.put("unresolved", accuracy.unresolved());
            one.put("ratio", round(accuracy.ratio(), 4));
            byKind.add(one);
        }
        map.put("total", total);
        map.put("resolved", resolved);
        map.put("unresolved", unresolved);
        map.put("ratio", total == 0 ? 1.0 : round((double) resolved / total, 4));
        map.put("byKind", byKind);
        return map;
    }

    /**
     * The kinds of reference that the measures rest on and that the frontend
     * never counted, so that nothing is known about their resolution.
     */
    private Map<String, Object> unmeasuredMap(AccuracyAudit audit) {
        Map<ReferenceKind, Integer> affected = new LinkedHashMap<>();
        for (AccuracyAudit.MetricAccuracy accuracy : audit.metricAccuracy()) {
            for (ReferenceKind kind : accuracy.unmeasuredDependencies()) {
                affected.merge(kind, 1, Integer::sum);
            }
        }
        Map<String, Object> map = new LinkedHashMap<>();
        List<Map<String, Object>> kinds = new ArrayList<>();
        for (Map.Entry<ReferenceKind, Integer> entry : affected.entrySet()) {
            Map<String, Object> one = new LinkedHashMap<>();
            one.put("kind", entry.getKey().name());
            one.put("label", entry.getKey().label());
            one.put("counted", 0);
            one.put("resolutionKnown", false);
            one.put("measures", entry.getValue());
            kinds.add(one);
        }
        map.put("kinds", kinds);
        return map;
    }

    /** The references that were looked for and not found. */
    private Map<String, Object> unresolvedMap(AccuracyAudit audit) {
        Map<String, Object> map = new LinkedHashMap<>();
        List<Map<String, Object>> samples = new ArrayList<>();
        for (UnresolvedReference sample : audit.unresolvedReferences()) {
            Map<String, Object> one = new LinkedHashMap<>();
            one.put("kind", sample.kind() == null ? null : sample.kind().name());
            one.put("label", sample.kind() == null ? null : sample.kind().label());
            one.put("file", sample.file());
            one.put("line", sample.line());
            one.put("location", sample.location());
            one.put("symbol", sample.symbol());
            one.put("reason", sample.reason());
            samples.add(one);
        }
        map.put("listed", samples.size());
        map.put("overflow", audit.model().unresolvedSampleOverflow());
        map.put("byFile", audit.unresolvedByFile());
        map.put("samples", samples);
        return map;
    }

    /** The accuracy of every measure. */
    private List<Map<String, Object>> metricsMap(AccuracyAudit audit) {
        List<Map<String, Object>> list = new ArrayList<>();
        for (AccuracyAudit.MetricAccuracy accuracy : audit.metricAccuracy()) {
            Map<String, Object> one = new LinkedHashMap<>();
            one.put("id", accuracy.id());
            one.put("scope", accuracy.scope());
            one.put("entities", accuracy.entities());
            one.put("computed", accuracy.computed());
            one.put("notApplicable", accuracy.notApplicable());
            one.put("zeros", accuracy.zeros());
            one.put("coverage", round(accuracy.coverage(), 4));
            one.put("min", number(accuracy.min()));
            one.put("median", number(accuracy.median()));
            one.put("max", number(accuracy.max()));
            List<String> kinds = new ArrayList<>();
            for (ReferenceKind kind : accuracy.dependsOn()) {
                kinds.add(kind.name());
            }
            one.put("dependsOn", kinds);
            List<String> unmeasured = new ArrayList<>();
            for (ReferenceKind kind : accuracy.unmeasuredDependencies()) {
                unmeasured.add(kind.name());
            }
            one.put("unmeasuredDependencies", unmeasured);
            Map<String, Object> resolution = new LinkedHashMap<>();
            for (Map.Entry<ReferenceKind, Double> entry : accuracy.resolution().entrySet()) {
                resolution.put(entry.getKey().name(), round(entry.getValue(), 4));
            }
            one.put("resolution", resolution);
            one.put("note", accuracy.note());
            list.add(one);
        }
        return list;
    }

    private static Object number(double value) {
        return Double.isNaN(value) ? null : round(value, 4);
    }

    private static double round(double value, int decimals) {
        double factor = Math.pow(10, decimals);
        return Math.round(value * factor) / factor;
    }
}
