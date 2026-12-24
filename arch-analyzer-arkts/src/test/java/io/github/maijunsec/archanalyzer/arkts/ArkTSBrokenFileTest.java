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

import io.github.maijunsec.archanalyzer.core.frontend.ParseRequest;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A file with a syntax error in it.
 *
 * <p>The compiler of ArkTS says what is wrong with a file and where it is
 * wrong. The frontend has to pass that on and leave the broken file out of
 * the model, because a tree that is half broken holds facts the source does
 * not hold. The rest of the project has to be read all the same.
 */
class ArkTSBrokenFileTest {

    private static final Path SAMPLE = Path.of("src", "test", "resources", "arkts-broken");

    private SystemModel model() {
        return new ArkTSFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    @Test
    @DisplayName("the file that the compiler could read is in the model")
    void keepsTheGoodFile() {
        SystemModel model = model();
        assertTrue(model.typeByFqn("sample.Good").isPresent(),
                "the model holds no type sample.Good: " + model.types());
    }

    @Test
    @DisplayName("the file that the compiler could not read is not in the model")
    void leavesTheBrokenFileOut() {
        SystemModel model = model();
        assertTrue(model.typeByFqn("sample.Broken").isEmpty(),
                "the model holds the broken file: " + model.types());
    }

    @Test
    @DisplayName("the syntax error is reported with the file and the line it stands on")
    void reportsTheError() throws Exception {
        ArkTSExtractor.Run run = ArkTSExtractor.run(SAMPLE);
        // The run ends well: one broken file does not take the project down.
        assertEquals(0, run.exitCode(), run.errors());
        // The error names the file and the line it stands on.
        assertTrue(run.errors().contains("broken.ets:8:"),
                "the error does not name the file and the line: " + run.errors());
    }
}
