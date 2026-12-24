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

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The compiler that reads an ArkTS project is the compiler of ArkTS.
 *
 * <p>The compiler of ArkTS is a fork of the compiler of TypeScript that
 * knows the ETS paradigm, and the two report different versions. The
 * frontend carries the compiler of ArkTS inside its own jar, and the
 * extractor requires it under the name of its package.
 */
class ArkTSCompilerTest {

    @Test
    @DisplayName("the compiler that travels with the frontend is the compiler of ArkTS")
    void carriesTheArkTSCompiler() {
        String version = ArkTSInterpreter.compilerVersion();
        // The compiler of TypeScript reports another version. The compiler
        // of ArkTS is the one that knows the keyword "struct".
        assertEquals("4.2.3", version);
    }

    @Test
    @DisplayName("the extractor requires the compiler of ArkTS")
    void theExtractorRequiresTheArkTSCompiler() throws IOException {
        String extractor = readResource("/io/github/maijunsec/archanalyzer/arkts/arkts_model.js");
        assertTrue(extractor.contains("require('@ohos/typescript')"),
                "the extractor does not require the compiler of ArkTS");
        assertFalse(extractor.contains("require('typescript')"),
                "the extractor requires the compiler of TypeScript");
    }

    @Test
    @DisplayName("the compiler of ArkTS travels inside the jar of the frontend")
    void theCompilerIsOnTheClasspath() {
        assertTrue(ArkTSInterpreter.class.getResource(ArkTSInterpreter.COMPILER_MARKER) != null,
                "the compiler of ArkTS is missing from the classpath: "
                        + ArkTSInterpreter.COMPILER_MARKER);
    }

    private static String readResource(String resource) throws IOException {
        try (InputStream in = ArkTSInterpreter.class.getResourceAsStream(resource)) {
            if (in == null) {
                throw new IOException("the resource is missing: " + resource);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
