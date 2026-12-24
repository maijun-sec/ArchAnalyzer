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

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The questions on the command line.
 *
 * <p>The rules of the tool decide which defects are reported; a question is
 * for the questions nobody thought of in advance. The tests pin down that
 * the question is answered, that the answer can be written as JSON, and that
 * a question nobody understands is refused before it is answered.
 */
class InsightOptionTest {

    @Test
    @DisplayName("the command answers the question")
    void theCommandAnswersTheQuestion(@TempDir Path dir) throws IOException {
        Path model = CliFixture.writeModel(CliFixture.cyclicModel(), dir, "model.json");

        CliFixture.CliRun run = CliFixture.analyze("analyze",
                "--model", model.toString(),
                "--query", "edge kind == REFER");

        assertEquals(0, run.exitCode(), "the run itself did not fail: " + run.err());
        assertTrue(run.out().contains("Insight: edge kind == REFER"),
                "the console shows the question: " + run.out());
        assertTrue(run.out().contains("Matches: 2"),
                "the console shows the answer: " + run.out());
        assertTrue(run.out().contains("com.example.alpha.Alpha"),
                "the answer names the entities: " + run.out());
    }

    @Test
    @DisplayName("the answer is written as JSON")
    void theAnswerIsWrittenAsJson(@TempDir Path dir) throws IOException {
        Path model = CliFixture.writeModel(CliFixture.cyclicModel(), dir, "model.json");
        Path answer = dir.resolve("answer.json");

        CliFixture.CliRun run = CliFixture.analyze("analyze",
                "--model", model.toString(),
                "--query", "edge kind == REFER",
                "--query-output", answer.toString());

        assertEquals(0, run.exitCode(), "the run itself did not fail: " + run.err());
        assertTrue(Files.isRegularFile(answer), "the answer was written");
        String json = Files.readString(answer);
        assertTrue(json.contains("\"count\" : 2"), "the answer holds the number: " + json);
        assertTrue(json.contains("\"from\" : \"com.example.alpha.Alpha\""),
                "the answer holds the rows: " + json);
        assertTrue(run.out().contains("Insight written to"),
                "the console says where the answer went: " + run.out());
    }

    @Test
    @DisplayName("a question nobody understands is refused")
    void aQuestionNobodyUnderstandsIsRefused(@TempDir Path dir) throws IOException {
        Path model = CliFixture.writeModel(CliFixture.cyclicModel(), dir, "model.json");

        CliFixture.CliRun run = CliFixture.analyze("analyze",
                "--model", model.toString(),
                "--query", "edge colour == red");

        assertEquals(2, run.exitCode(), "the question is refused");
        assertTrue(run.err().contains("Invalid query"),
                "the console says what is wrong: " + run.err());
        assertFalse(run.out().contains("Matches:"),
                "nothing was answered");
    }
}
