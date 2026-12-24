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

import io.github.maijunsec.archanalyzer.core.model.ModelEntity;

import java.util.List;
import java.util.Map;

/**
 * A single design flaw detected in the model.
 *
 * <p>The {@code trace} is what makes a finding reviewable: it records the value of
 * every metric the rule looked at, so a developer can answer "why was this
 * reported" without reading the rule source.
 *
 * @param flawId       stable identifier, for example "GOD_CLASS"
 * @param name         display name
 * @param entity       the entity the flaw was found in
 * @param location     human readable location, "File.java:42"
 * @param severity     severity band the instance fell into
 * @param score        continuous severity used for QDI aggregation
 * @param degree       how far the value that decided the finding went past the
 *                     threshold it was compared with, as a share of that
 *                     threshold; the score of the finding is the score of its
 *                     band raised by this share
 * @param evidence     the metric values that triggered the rule
 * @param trace        step-by-step evaluation record
 * @param advice       recommended refactoring
 * @param source       where the flaw comes from, carried over from the rule
 * @param thresholdSource where the numbers of the condition come from
 */
public record FlawInstance(String flawId,
                           String name,
                           ModelEntity entity,
                           String location,
                           Severity severity,
                           double score,
                           double degree,
                           Map<String, Object> evidence,
                           List<RuleDecision> trace,
                           String advice,
                           String source,
                           String thresholdSource) {

    public FlawInstance {
        evidence = evidence == null ? Map.of() : Map.copyOf(evidence);
        trace = trace == null ? List.of() : List.copyOf(trace);
    }

    /** The FQN of the affected entity. */
    public String entityFqn() {
        return entity == null ? "" : entity.fqn();
    }
}
