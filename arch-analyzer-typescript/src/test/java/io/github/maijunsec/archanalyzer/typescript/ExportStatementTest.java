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
 * The above copyright notice and this permission notice shall be included in
 * all copies or substantial portions of the Software.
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

import io.github.maijunsec.archanalyzer.core.frontend.ParseRequest;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The export statement is a fact of the model.
 *
 * <p>A type carries the export modifier when it is written as
 * {@code export class X}. A type that the file hands out at the bottom
 * with {@code export { X }} carries no modifier at all, and the statement
 * is the only place where the exposure shows. The criterion of
 * JavaScript reads the fact, so the statement has to be read as well.
 */
class ExportStatementTest {

    private static final Path TS_SAMPLE = Path.of("src", "test", "resources", "exports");

    private static final Path JS_SAMPLE = Path.of("src", "test", "resources", "jexports");

    @Test
    @DisplayName("a type that is handed out with an export statement is exported")
    void aTypeHandedOutWithAnExportStatementIsExported() {
        SystemModel model = new TypeScriptFrontend().parse(ParseRequest.ofSources(List.of(TS_SAMPLE)));

        assertTrue(model.typeByFqn("sample.Handed").orElseThrow().isExported(),
                "the file hands the type out with an export statement");
        assertTrue(model.typeByFqn("sample.Defaulted").orElseThrow().isExported(),
                "the file hands the type out as its default");
        assertFalse(model.typeByFqn("sample.Kept").orElseThrow().isExported(),
                "the type stays inside its own module");
    }

    @Test
    @DisplayName("JavaScript reads the export statement as well")
    void javaScriptReadsTheExportStatementAsWell() {
        SystemModel model = new JavaScriptFrontend().parse(ParseRequest.ofSources(List.of(JS_SAMPLE)));

        assertTrue(model.typeByFqn("sample.Handed").orElseThrow().isExported(),
                "the file hands the type out with an export statement");
        assertTrue(model.typeByFqn("sample.Defaulted").orElseThrow().isExported(),
                "the file hands the type out as its default");
        assertFalse(model.typeByFqn("sample.Kept").orElseThrow().isExported(),
                "the type stays inside its own module");
    }
}
