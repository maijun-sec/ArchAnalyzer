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

package io.github.maijunsec.archanalyzer.cxx;

import io.github.maijunsec.archanalyzer.core.frontend.ParseRequest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A diagnostic stands where it stands.
 *
 * <p>The parser reports the errors of the headers that a file includes when
 * it parses that file, and the error of a header stands in the header. A
 * report that names the file that was parsed instead of the file the error
 * stands in sends the reader to the wrong place: the line and the column
 * belong to the header, not to the file that includes it.
 */
class CxxDiagnosticTest {

    @TempDir
    Path workspace;

    @Test
    @DisplayName("the diagnostic of a header names the header and not the file that was parsed")
    void namesTheFileTheDiagnosticStandsIn() throws IOException {
        Path project = workspace.resolve("project");
        Files.createDirectories(project.resolve("include"));
        Files.createDirectories(project.resolve("src"));
        Files.writeString(project.resolve("include/broken.h"), """
                #pragma once

                int broken() { return name_that_does_not_exist; }
                """);
        Files.writeString(project.resolve("src/main.cpp"), """
                #include "broken.h"

                int main() { return broken(); }
                """);

        List<String> reported = stderrOf(() -> new ClangFrontend()
                .parse(ParseRequest.ofSources(List.of(project.toAbsolutePath()))));

        assertTrue(reported.stream().anyMatch(line ->
                        line.contains("broken.h") && line.contains("name_that_does_not_exist")),
                "the error of the header names the header: " + reported);
        assertTrue(reported.stream().noneMatch(line ->
                        line.contains("main.cpp") && line.contains("name_that_does_not_exist")),
                "the error of the header is not reported against the file that was parsed: "
                        + reported);
    }

    /**
     * The lines that the given work writes to the error stream.
     *
     * <p>The frontend reports the errors of the parser on the error stream,
     * for they are not a part of the model. A test reads them there.
     */
    private List<String> stderrOf(Runnable work) {
        PrintStream original = System.err;
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        try {
            System.setErr(new PrintStream(buffer, true, StandardCharsets.UTF_8));
            work.run();
        } finally {
            System.setErr(original);
        }
        return new String(buffer.toByteArray(), StandardCharsets.UTF_8).lines().toList();
    }
}
