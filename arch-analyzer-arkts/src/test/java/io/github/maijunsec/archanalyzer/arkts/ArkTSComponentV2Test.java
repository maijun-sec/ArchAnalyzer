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
import io.github.maijunsec.archanalyzer.core.model.TypeKind;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A component that is written the modern way.
 *
 * <p>The second version of a component carries its own decorator, and the
 * decorator is one of the language of the user interface. The frontend that
 * does not know it says that the source is wrong, and the source is not.
 */
class ArkTSComponentV2Test {

    private static final Path SAMPLE = Path.of("src", "test", "resources", "arkts-component-v2");

    private SystemModel model() {
        return new ArkTSFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    @Test
    @DisplayName("the decorator of the second version of a component is not reported")
    void doesNotReportTheDecorator() throws Exception {
        ArkTSExtractor.Run run = ArkTSExtractor.run(SAMPLE);
        assertEquals(0, run.exitCode(), run.errors());
        assertFalse(run.errors().contains("is not one of the decorators"),
                "the decorator of the component is reported: " + run.errors());
    }

    @Test
    @DisplayName("the state, the event and the monitor of the second version are not reported")
    void doesNotReportTheDecoratorsOfTheSecondVersion() throws Exception {
        ArkTSExtractor.Run run = ArkTSExtractor.run(SAMPLE);
        assertEquals(0, run.exitCode(), run.errors());
        for (String decorator : List.of("Local", "Event", "Monitor")) {
            assertFalse(run.errors().contains("the decorator " + decorator),
                    "the decorator " + decorator + " is reported: " + run.errors());
        }
    }

    @Test
    @DisplayName("the component of the second version is a type of the model")
    void buildsTheComponent() {
        SystemModel model = model();
        TypeNode panel = model.typeByFqn("sample.Panel").orElseThrow();
        assertEquals(TypeKind.STRUCT, panel.kind());
        assertTrue(model.typeByFqn("sample.Panel").isPresent());
    }
}
