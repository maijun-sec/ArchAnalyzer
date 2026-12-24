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

package io.github.maijunsec.archanalyzer.core.quality;

/**
 * The design properties that group design flaws.
 *
 * <p>inFusion measures design quality along five properties; the six-property
 * variant that also covers testability appears in some sources. The enum keeps
 * both available and lets the mapping decide which are used.
 */
public enum DesignProperty {
    SIZE_COMPLEXITY("Size and complexity"),
    ENCAPSULATION("Encapsulation"),
    COUPLING("Coupling"),
    COHESION("Cohesion"),
    HIERARCHIES("Hierarchies"),
    TESTABILITY("Testability");

    private final String label;

    DesignProperty(String label) {
        this.label = label;
    }

    public String label() { return label; }
}
