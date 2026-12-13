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

package io.archanalyzer.core.detection;

import io.archanalyzer.core.metrics.MetricScope;

import java.util.List;
import java.util.Map;

/**
 * One detection strategy: a named condition over metrics, applied to entities of
 * one scope, with severity bands and refactoring advice.
 *
 * @param id             stable identifier
 * @param name           display name
 * @param scope          the entity scope this rule applies to
 * @param condition      the triggering condition
 * @param severityBands  ordered bands; the first whose condition holds decides the severity
 * @param defaultSeverity severity used when no band matches
 * @param weight         the flaw type's weight in the quality model
 * @param variables      named constants the condition may reference
 * @param designProperties design properties this flaw contributes to
 * @param advice         recommended refactoring
 * @param source         where the flaw itself comes from, in words a reader
 *                       can look up: a help document of a tool, a paper, a
 *                       catalog of smells. A rule without a source is a rule
 *                       nobody can review.
 * @param thresholdSource where the numbers of the condition come from: an
 *                       academic baseline, the documentation of a tool, or
 *                       the calibration of this project
 */
public record Rule(String id,
                   String name,
                   MetricScope scope,
                   Expression condition,
                   List<SeverityBand> severityBands,
                   Severity defaultSeverity,
                   double weight,
                   Map<String, Double> variables,
                   List<String> designProperties,
                   String advice,
                   String source,
                   String thresholdSource) {

    public Rule {
        severityBands = severityBands == null ? List.of() : List.copyOf(severityBands);
        variables = variables == null ? Map.of() : Map.copyOf(variables);
        designProperties = designProperties == null ? List.of() : List.copyOf(designProperties);
        source = source == null ? "" : source;
        thresholdSource = thresholdSource == null ? "" : thresholdSource;
    }

    /**
     * One severity band.
     *
     * @param condition the band condition; null means "always"
     * @param severity  the severity to assign
     * @param score     the continuous score contributed to QDI
     */
    public record SeverityBand(Expression condition, Severity severity, double score) {

        public boolean alwaysMatches() {
            return condition == null;
        }
    }
}
