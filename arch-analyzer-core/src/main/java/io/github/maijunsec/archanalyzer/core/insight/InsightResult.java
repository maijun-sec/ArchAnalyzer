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

package io.github.maijunsec.archanalyzer.core.insight;

import java.util.List;
import java.util.Map;

/**
 * What a query found.
 *
 * <p>The rows carry the fields the query can speak about, so that the answer
 * can be printed and can be read by a program without knowing the query.
 *
 * @param query   the question that was asked
 * @param subject what the question was about
 * @param columns the names of the fields, in the order they are printed
 * @param rows    the matches, one per row
 */
public record InsightResult(String query,
                            InsightQuery.Subject subject,
                            List<String> columns,
                            List<Map<String, String>> rows) {

    public InsightResult {
        columns = List.copyOf(columns);
        rows = List.copyOf(rows);
    }

    /** How many matches the query found. */
    public int count() {
        return rows.size();
    }
}
