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

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Writes the answer of an insight query as JSON.
 *
 * <p>The answer of a question is often read by a program rather than by a
 * person: a build that has to fail when a service calls a database is a
 * program that reads the answer.
 */
public final class InsightJsonWriter {

    private final ObjectMapper mapper = new ObjectMapper()
            .enable(SerializationFeature.INDENT_OUTPUT);

    /** Writes the answer to a file. */
    public void write(InsightResult result, Path target) throws IOException {
        if (target.getParent() != null) {
            Files.createDirectories(target.getParent());
        }
        Files.writeString(target, toJson(result), StandardCharsets.UTF_8);
    }

    /** Renders the answer as JSON. */
    public String toJson(InsightResult result) {
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("query", result.query());
        root.put("subject", result.subject().label());
        root.put("count", result.count());
        root.put("columns", result.columns());
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Map<String, String> row : result.rows()) {
            rows.add(new LinkedHashMap<>(row));
        }
        root.put("rows", rows);
        try {
            return mapper.writeValueAsString(root);
        } catch (Exception failure) {
            throw new IllegalStateException("the answer could not be written: " + failure.getMessage(), failure);
        }
    }
}
