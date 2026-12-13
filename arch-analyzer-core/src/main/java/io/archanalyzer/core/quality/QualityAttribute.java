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

package io.archanalyzer.core.quality;

/**
 * The quality attributes that the design properties roll up into.
 *
 * <p>inFusion evaluates internal quality: the quality of the architecture and the
 * design, not external or process quality.
 */
public enum QualityAttribute {
    UNDERSTANDABILITY("可理解性", 0.20),
    MAINTAINABILITY("可维护性", 0.40),
    REUSABILITY("可重用性", 0.25),
    TESTABILITY("可测试性", 0.15);

    private final String label;
    private final double defaultWeight;

    QualityAttribute(String label, double defaultWeight) {
        this.label = label;
        this.defaultWeight = defaultWeight;
    }

    public String label() { return label; }

    /** The default share of the quality score this attribute carries. */
    public double defaultWeight() { return defaultWeight; }
}
