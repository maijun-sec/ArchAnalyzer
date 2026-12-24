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

package io.github.maijunsec.archanalyzer.core.model;

/**
 * The kinds of edges in the intermediate model.
 *
 * <p>Keeping these four strictly distinct is the single most important modelling
 * decision in the tool. Every coupling and cohesion metric depends on telling them
 * apart:
 *
 * <ul>
 *   <li>{@link #ACCESS} - a behavioural entity reads or writes a variable.
 *       This is what ATFD, FDP and LAA are computed from.</li>
 *   <li>{@link #CALL} - a behavioural entity invokes a method.
 *       This is what fan-in, fan-out and WOC are computed from.</li>
 *   <li>{@link #REFER} - a type is named in a signature, a field type or a local
 *       variable type. This is what the type-level coupling (CBO) is computed from.</li>
 *   <li>{@link #INHERIT} - a type extends or implements another type.
 *       This is what DIT, NDD and HIT are computed from.</li>
 * </ul>
 */
public enum RelationKind {
    ACCESS,
    CALL,
    REFER,
    INHERIT,

    /**
     * A behavioural entity reads or writes a global variable, one that belongs
     * to no type.
     *
     * <p>It is kept apart from {@link #ACCESS} because the key of a data
     * access is "provider type # attribute", and the provider of a global is a
     * package. A package that was counted as if it were a type would pollute
     * FDP and the other coupling measures.
     */
    GLOBAL_ACCESS
}
