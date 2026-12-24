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

package io.github.maijunsec.archanalyzer.core.cli;

import io.github.maijunsec.archanalyzer.core.detection.FlawInstance;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The gate that decides the exit code of an analysis run.
 *
 * <p>The gate has two independent conditions, and a run fails as soon as one
 * of them is met:
 *
 * <ul>
 *   <li>a severity condition: a flaw of the named severity or worse was
 *       found. "HIGH" therefore covers CRITICAL as well, which is what
 *       {@code --fail-on-high} has always meant;</li>
 *   <li>a count condition: the run produced more findings than the gate
 *       allows. A limit of zero fails on every finding.</li>
 * </ul>
 *
 * <p>The severity names are the ones the tool uses everywhere else, plus
 * "ANY", which means that every finding counts. A name the gate does not know
 * is a usage error and is never ignored silently.
 */
final class FailGate {

    /** The severity names the gate accepts, in the order they are shown. */
    static final List<String> KNOWN_SEVERITIES =
            List.of("HIGH", "CRITICAL", "MEDIUM", "LOW", "ANY");

    /** The name of the severity condition, null when there is none. */
    private final String severityName;

    /** The rank a flaw has to reach to fail the gate, 0 when there is none. */
    private final int minimumRank;

    /** The number of findings the gate allows, null when there is none. */
    private final Integer maxFindings;

    private FailGate(String severityName, int minimumRank, Integer maxFindings) {
        this.severityName = severityName;
        this.minimumRank = minimumRank;
        this.maxFindings = maxFindings;
    }

    /**
     * Reads the gate out of the command line.
     *
     * @param severityOption    the value of {@code --fail-on}, or null
     * @param maxFindingsOption the value of {@code --max-findings}, or null
     * @return the gate the command line asked for
     * @throws IllegalArgumentException when a value is not one the gate knows
     */
    static FailGate of(String severityOption, String maxFindingsOption) {
        String severity = null;
        int rank = 0;
        if (severityOption != null) {
            String name = severityOption.trim().toUpperCase(Locale.ROOT);
            rank = switch (name) {
                case "ANY", "LOW" -> 1;
                case "MEDIUM" -> 2;
                case "HIGH" -> 3;
                case "CRITICAL" -> 4;
                default -> throw new IllegalArgumentException("unknown severity '"
                        + severityOption + "'; expected one of "
                        + String.join(", ", KNOWN_SEVERITIES));
            };
            severity = name;
        }

        Integer max = null;
        if (maxFindingsOption != null) {
            int value;
            try {
                value = Integer.parseInt(maxFindingsOption.trim());
            } catch (NumberFormatException ex) {
                throw new IllegalArgumentException("--max-findings expects a number, got '"
                        + maxFindingsOption + "'");
            }
            if (value < 0) {
                throw new IllegalArgumentException(
                        "--max-findings must not be negative, got " + value);
            }
            max = value;
        }
        return new FailGate(severity, rank, max);
    }

    /** Whether the gate has a condition at all. */
    boolean isActive() {
        return severityName != null || maxFindings != null;
    }

    /**
     * The conditions of the gate, in the words of the console.
     *
     * @return what has to be true for the run to fail
     */
    String conditions() {
        List<String> parts = new ArrayList<>();
        if (severityName != null) {
            parts.add("ANY".equals(severityName)
                    ? "any finding is produced"
                    : "a flaw of severity " + severityName + " or worse is found");
        }
        if (maxFindings != null) {
            parts.add("more than " + maxFindings + " findings are produced");
        }
        return String.join(", or ", parts);
    }

    /**
     * The reasons why the gate stops the run.
     *
     * @param flaws the findings the run produced
     * @return the reasons, empty when the gate lets the run pass
     */
    List<String> failures(List<FlawInstance> flaws) {
        List<String> reasons = new ArrayList<>();
        if (severityName != null) {
            long count = flaws.stream()
                    .filter(flaw -> flaw.severity().rank() >= minimumRank)
                    .count();
            if (count > 0) {
                reasons.add("ANY".equals(severityName)
                        ? count + (count == 1 ? " finding" : " findings") + " of any severity"
                        : count + (count == 1 ? " flaw" : " flaws") + " of severity "
                                + severityName + " or worse");
            }
        }
        if (maxFindings != null && flaws.size() > maxFindings) {
            reasons.add(flaws.size() + " findings, more than " + maxFindings + " allowed");
        }
        return reasons;
    }
}
