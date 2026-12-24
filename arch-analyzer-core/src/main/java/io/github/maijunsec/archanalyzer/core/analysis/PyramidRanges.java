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

package io.github.maijunsec.archanalyzer.core.analysis;

import io.github.maijunsec.archanalyzer.core.detection.Baseline;

import java.util.ArrayList;
import java.util.List;

/**
 * The industry ranges of the ratios of the metrics pyramid.
 *
 * <p>inFusion draws the pyramid with a colour per ratio: red when the ratio
 * is above the upper bound of its industry range, blue when it is below the
 * lower bound and green when it is inside. Both ends carry meaning - an
 * inheritance that is too wide is as wrong as one that is too narrow - and a
 * view that only marks "the higher the worse" cannot say that.
 *
 * <p>The ranges live in the baseline, so that a team can replace them with
 * the numbers of its own domain. A baseline that does not name them leaves
 * the ratios without a range, and the report draws them as it always did.
 */
public final class PyramidRanges {

    private PyramidRanges() {
    }

    /** Where a ratio stands against its industry range. */
    public enum Status {
        /** Below the lower bound: too little of what the ratio measures. */
        TOO_LOW("low"),
        /** Inside the range: the industry standard. */
        IN_RANGE("in"),
        /** Above the upper bound: too much of what the ratio measures. */
        TOO_HIGH("high");

        private final String cssClass;

        Status(String cssClass) {
            this.cssClass = cssClass;
        }

        /** The name the style of the page carries this status under. */
        public String cssClass() {
            return cssClass;
        }
    }

    /**
     * One ratio of the pyramid, with the range it is read against.
     *
     * @param name   the name of the ratio
     * @param label  the name the report shows
     * @param value  the value of the ratio
     * @param low    the lower bound of the industry range
     * @param high   the upper bound of the industry range
     * @param status where the value stands against the range
     */
    public record Ratio(String name,
                        String label,
                        double value,
                        double low,
                        double high,
                        Status status) {
    }

    /**
     * The ratios of the pyramid that have an industry range.
     *
     * <p>Only the two inheritance ratios have one: the industry statistics
     * cover the width and the depth of the inheritance and nothing else.
     *
     * @param pyramid  the ratios of the system
     * @param baseline the thresholds that were in effect
     * @return the ranges of the ratios
     */
    public static List<Ratio> of(AnalysisResult.PyramidMetrics pyramid, Baseline baseline) {
        List<Ratio> ranges = new ArrayList<>();
        add(ranges, baseline, "averageInheritanceWidth", "Average Inheritance Width",
                pyramid.averageInheritanceWidth(), "ND_RANGE_LOW", "ND_RANGE_HIGH");
        add(ranges, baseline, "averageInheritanceHeight", "Average Inheritance Height",
                pyramid.averageInheritanceHeight(), "HIT_RANGE_LOW", "HIT_RANGE_HIGH");
        return ranges;
    }

    /**
     * The range of one ratio, when the baseline names both of its ends.
     *
     * @param ranges  the ranges collected so far
     * @param baseline the thresholds that were in effect
     * @param name     the name of the ratio
     * @param label    the name the report shows
     * @param value    the value of the ratio
     * @param lowKey   the name of the constant of the lower bound
     * @param highKey  the name of the constant of the upper bound
     */
    private static void add(List<Ratio> ranges,
                            Baseline baseline,
                            String name,
                            String label,
                            double value,
                            String lowKey,
                            String highKey) {
        Double low = constant(baseline, lowKey);
        Double high = constant(baseline, highKey);
        if (low == null || high == null) {
            return;
        }
        ranges.add(new Ratio(name, label, value, low, high, status(value, low, high)));
    }

    /**
     * Where a value stands against a range.
     *
     * <p>The bounds are part of the range: a value that is exactly the lower
     * bound is inside it.
     *
     * @param value the value of the ratio
     * @param low   the lower bound of the range
     * @param high  the upper bound of the range
     * @return the status of the value
     */
    public static Status status(double value, double low, double high) {
        if (value < low) {
            return Status.TOO_LOW;
        }
        if (value > high) {
            return Status.TOO_HIGH;
        }
        return Status.IN_RANGE;
    }

    /**
     * One constant of the baseline, or null when the baseline does not name
     * it.
     *
     * @param baseline the thresholds that were in effect
     * @param key      the name of the constant
     * @return the value of the constant
     */
    private static Double constant(Baseline baseline, String key) {
        if (baseline == null) {
            return null;
        }
        return baseline.constants().get(key);
    }
}
