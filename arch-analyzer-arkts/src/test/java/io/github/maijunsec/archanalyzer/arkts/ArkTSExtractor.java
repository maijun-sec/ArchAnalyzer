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

package io.github.maijunsec.archanalyzer.arkts;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Runs the model extractor of the frontend and reads what it says.
 *
 * <p>The frontend throws the output of the extractor away, because it only
 * needs the model the extractor writes. A test that wants to know what the
 * extractor reported about a file runs it itself and reads its standard
 * error.
 */
final class ArkTSExtractor {

    private ArkTSExtractor() {
    }

    /**
     * One run of the extractor.
     *
     * @param exitCode the code the extractor ended with
     * @param errors   what it wrote on the standard error
     */
    record Run(int exitCode, String errors) {
    }

    /**
     * Runs the extractor over a source root.
     *
     * @param root the directory of the sources
     * @return what the extractor said
     */
    static Run run(Path root) throws IOException, InterruptedException {
        String runtime = ArkTSInterpreter.locate();
        Path workspace = ArkTSInterpreter.unpackCompiler();
        try {
            Path script = ArkTSInterpreter.extractScript(workspace);
            Path output = Files.createTempFile("archanalyzer-arkts-test-", ".json");
            try {
                ProcessBuilder builder = new ProcessBuilder(
                        runtime, script.toString(), root.toString(), output.toString());
                builder.environment().put("NODE_PATH",
                        workspace.resolve("node_modules").toString());
                builder.redirectOutput(ProcessBuilder.Redirect.DISCARD);
                Process process = builder.start();
                String errors;
                try (InputStream stream = process.getErrorStream()) {
                    errors = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
                }
                return new Run(process.waitFor(), errors);
            } finally {
                Files.deleteIfExists(output);
            }
        } finally {
            ArkTSInterpreter.cleanUp(workspace);
        }
    }
}
