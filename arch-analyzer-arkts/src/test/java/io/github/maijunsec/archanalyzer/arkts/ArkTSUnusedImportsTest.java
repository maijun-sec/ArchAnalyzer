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

import io.github.maijunsec.archanalyzer.core.analysis.AnalysisResult;
import io.github.maijunsec.archanalyzer.core.analysis.Analyzer;
import io.github.maijunsec.archanalyzer.core.frontend.ParseRequest;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The imports of a file that nothing in the file uses.
 *
 * <p>The sample carries a coupon that imports the customer it belongs to
 * and uses it, and the logger of the shop, which it imports and never
 * mentions. The frontend has to tell the two apart, and it has to put the
 * fact on the type that owns the file.
 */
class ArkTSUnusedImportsTest {

    private static final Path SAMPLE = Path.of("src", "test", "resources", "unused-imports");

    private SystemModel model() {
        return new ArkTSFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    @Test
    @DisplayName("the import that nothing uses is recorded on the type of the file")
    void recordsTheUnusedImport() {
        SystemModel model = model();

        // The logger of the shop is imported and never mentioned.
        TypeNode coupon = model.typeByFqn("shop.Coupon").orElseThrow();
        assertEquals(List.of("Logger"), coupon.unusedImports());

        // The customer is imported and used, so it is not reported.
        assertFalse(coupon.unusedImports().contains("Customer"));
    }

    @Test
    @DisplayName("a file without an unused import records nothing")
    void recordsNothingForTheOtherTypes() {
        SystemModel model = model();
        assertEquals(List.of(), model.typeByFqn("shop.Customer").orElseThrow().unusedImports());
        assertEquals(List.of(), model.typeByFqn("shop.Logger").orElseThrow().unusedImports());
    }

    @Test
    @DisplayName("the rule of the unnecessary coupling fires on the type")
    void theRuleFires() {
        ArkTSFrontend frontend = new ArkTSFrontend();
        AnalysisResult result = new Analyzer(frontend.defaultRules()).analyze(model());
        assertTrue(result.flaws().stream().anyMatch(flaw ->
                flaw.flawId().equals("UNNECESSARY_COUPLING")
                        && flaw.entityFqn().equals("shop.Coupon")),
                "the rule did not fire: " + result.flaws());
    }
}
