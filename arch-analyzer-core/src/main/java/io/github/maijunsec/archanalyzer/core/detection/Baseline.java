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

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A named set of thresholds that the detection strategies refer to.
 *
 * <p>The mechanism analysis asks for the thresholds to live outside the rule
 * files, in a baseline of their own, so that a team can change a number
 * without changing a criterion. A baseline carries two things: the numbers,
 * and where each of them comes from. The second half is what makes the first
 * half reviewable - a threshold nobody can trace is a guess.
 *
 * <p>A rule refers to a constant with <code>${NAME}</code>. The reference is
 * resolved while the rule file is read, so the engine never sees a reference
 * and never has to guess what a number was meant to be.
 *
 * @param name        the name of the baseline, for instance "academic"
 * @param description what the baseline is and where it comes from
 * @param constants   the named thresholds, in the order they were declared
 * @param sources     where each threshold comes from, keyed by the same names
 * @param minSamples  how many values a distribution needs before it is used
 *                    instead of the academic baseline
 */
public record Baseline(String name,
                       String description,
                       Map<String, Double> constants,
                       Map<String, String> sources,
                       int minSamples) {

    /** The shape of a reference to a constant: a dollar sign and a name in braces. */
    private static final Pattern REFERENCE =
            Pattern.compile("\\$\\{([A-Za-z_][A-Za-z0-9_]*)}");

    public Baseline {
        constants = Collections.unmodifiableMap(
                new LinkedHashMap<>(constants == null ? Map.of() : constants));
        sources = Collections.unmodifiableMap(
                new LinkedHashMap<>(sources == null ? Map.of() : sources));
        name = name == null ? "" : name;
        description = description == null ? "" : description;
    }

    /** A baseline with nothing in it, for the runs that do not use one. */
    public static Baseline empty() {
        return new Baseline("", "", Map.of(), Map.of(), 0);
    }

    /** The value of one constant. */
    public double constant(String key) {
        Double value = constants.get(key);
        if (value == null) {
            throw new IllegalArgumentException(
                    "unknown constant '" + key + "' in the baseline '" + name + "'");
        }
        return value;
    }

    /**
     * Replaces every reference to a constant with its value.
     *
     * <p>A reference to a constant that the baseline does not have is an
     * error, not a zero: a rule that asks for a threshold nobody can name
     * would silently change what it reports.
     */
    public String resolve(String text) {
        if (text == null || text.indexOf('$') < 0) {
            return text;
        }
        Matcher matcher = REFERENCE.matcher(text);
        StringBuilder out = new StringBuilder();
        while (matcher.find()) {
            matcher.appendReplacement(out,
                    Matcher.quoteReplacement(format(constant(matcher.group(1)))));
        }
        matcher.appendTail(out);
        return out.toString();
    }

    /** Whether the text refers to a constant at all. */
    public boolean references(String text) {
        return text != null && REFERENCE.matcher(text).find();
    }

    /**
     * A number as it is written in a condition.
     *
     * <p>An integral value is written without a decimal part, so that the
     * condition that ends up in the report reads the way the rule file did.
     */
    public static String format(double value) {
        if (Double.isFinite(value) && value == Math.rint(value) && Math.abs(value) < 1e15) {
            return Long.toString((long) value);
        }
        return Double.toString(value);
    }

    /** A copy of this baseline with other constants. */
    public Baseline withConstants(Map<String, Double> extra, Map<String, String> extraSources) {
        Map<String, Double> merged = new LinkedHashMap<>(constants);
        merged.putAll(extra);
        Map<String, String> mergedSources = new LinkedHashMap<>(sources);
        mergedSources.putAll(extraSources);
        return new Baseline(name, description, merged, mergedSources, minSamples);
    }
}
