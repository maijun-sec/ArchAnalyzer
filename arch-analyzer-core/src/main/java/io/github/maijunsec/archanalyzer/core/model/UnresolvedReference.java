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
 * A reference that a frontend looked for and did not find.
 *
 * <p>The figure of how many references were not resolved says that the model
 * is incomplete; this record says where it is incomplete and what was looked
 * for. It is the difference between a number that has to be trusted and a
 * list that can be looked at.
 *
 * @param kind   the kind of the reference
 * @param file   the file the reference stands in, null when it is not known
 * @param line   the line the reference stands on, 0 when it is not known
 * @param symbol the name that was looked for
 * @param reason why the frontend gave it up
 */
public record UnresolvedReference(ReferenceKind kind,
                                   String file,
                                   int line,
                                   String symbol,
                                   String reason) {

    /** Where the reference stands, for a report. */
    public String location() {
        if (file == null || file.isBlank()) {
            return line > 0 ? "line " + line : "unknown location";
        }
        return line > 0 ? file + ":" + line : file;
    }
}
