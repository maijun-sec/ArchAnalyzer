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

package io.github.maijunsec.archanalyzer.typescript;

import io.github.maijunsec.archanalyzer.core.model.ModelJson;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The projection script declares the version of the contract it writes.
 *
 * <p>The script writes the model in the language-neutral form of the core,
 * and the version it declares says which facts the file carries. A script
 * that writes the facts of a newer version than it declares is a file that
 * lies about itself: a reader that believes the version would read the
 * facts of the newer version as if they were not there.
 */
class ContractVersionTest {

    @Test
    @DisplayName("the projection script declares the version of the core")
    void theScriptDeclaresTheVersionOfTheCore() throws IOException {
        assertDeclares(ModelJson.VERSION);
    }

    private void assertDeclares(int version) throws IOException {
        String script;
        try (InputStream stream = getClass().getResourceAsStream(
                "/io/github/maijunsec/archanalyzer/typescript/ts_model.js")) {
            assertNotNull(stream, "the projection script is not on the classpath");
            script = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }
        assertTrue(script.contains("version: " + version),
                "the projection script does not declare version " + version);
    }
}
