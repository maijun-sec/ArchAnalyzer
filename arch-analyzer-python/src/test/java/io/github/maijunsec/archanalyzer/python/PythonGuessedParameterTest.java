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
package io.github.maijunsec.archanalyzer.python;

import io.github.maijunsec.archanalyzer.core.frontend.ParseRequest;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The type that the call sites give to a parameter is a guess
 *
 * <p>The call sites of a member say what its parameters hold, and a
 * parameter whose call sites agree on one type is given that type. The
 * type is a guess all the same: a call site that says nothing about the
 * type of the argument may hand another object, and the model does not
 * know which one it is.
 *
 * <p>The model believed the guess, and a read of an attribute that the
 * guessed type does not hold was counted as a gap of the model - while
 * the caller may hand an object that holds the attribute all the same.
 *
 */
class PythonGuessedParameterTest {

    /** The sample: a member whose parameter the call sites type. */
    private static final Path SAMPLE = Path.of("src", "test", "resources",
            "r82guess");

    @Test
    @DisplayName("the read of an attribute that the guessed type does not hold is no gap")
    void theReadOfAnAttributeThatTheGuessedTypeDoesNotHoldIsNoGap() {
        SystemModel model = new PythonFrontend()
                .parse(ParseRequest.ofSources(List.of(SAMPLE)));

        assertEquals(List.of(), model.unresolvedSamples().stream()
                .map(gap -> gap.kind() + ":" + gap.symbol()).toList(),
                "gaps: " + model.unresolvedSamples());
    }
}
