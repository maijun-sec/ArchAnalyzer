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

package io.github.maijunsec.archanalyzer.core.cli;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The languages of a run on the command line.
 *
 * <p>A run may cover several languages, and the ids of them are separated by
 * commas. A language nobody knows is a mistake of the command line, and a
 * mistake of the command line is found before the work is done.
 *
 * <p>The core has no frontend of its own, so the tests of the command line
 * cannot run a frontend. They read the answer of the command line to a
 * language that no frontend of the core knows, which is the same answer every
 * reader of the tool gets.
 */
class LanguageOptionTest {

    @Test
    @DisplayName("a language nobody knows is refused")
    void aLanguageNobodyKnowsIsRefused(@TempDir Path dir) {
        CliFixture.CliRun run = CliFixture.analyze("analyze",
                "-s", dir.toString(),
                "--lang", "java");

        assertEquals(2, run.exitCode(), "the run did not go on: " + run.out());
        assertTrue(run.err().contains("No frontend available"),
                "the console says why: " + run.err());
        assertTrue(run.err().contains("no frontend for the language: java"),
                "the console names the language nobody knows: " + run.err());
    }

    @Test
    @DisplayName("the languages of a run are separated by commas")
    void theLanguagesOfARunAreSeparatedByCommas(@TempDir Path dir) {
        CliFixture.CliRun run = CliFixture.analyze("analyze",
                "-s", dir.toString(),
                "--lang", "java,typescript");

        assertEquals(2, run.exitCode(), "the run did not go on: " + run.out());
        assertTrue(run.err().contains("no frontend for the language: java"),
                "the console names the first language of the list and not the list"
                        + " itself: " + run.err());
    }
}
