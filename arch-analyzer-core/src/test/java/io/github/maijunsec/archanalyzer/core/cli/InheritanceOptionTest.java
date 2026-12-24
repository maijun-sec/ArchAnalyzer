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

import io.github.maijunsec.archanalyzer.core.inheritance.InheritanceFixture;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The inheritance on the command line.
 *
 * <p>The inheritance is written as a page of its own, and the report of the
 * run points at it, so that the four views of a run can be read next to
 * each other.
 */
class InheritanceOptionTest {

    @Test
    @DisplayName("the run writes the inheritance")
    void theRunWritesTheInheritance(@TempDir Path dir) throws IOException {
        Path model = CliFixture.writeModel(InheritanceFixture.model(), dir, "model.json");
        Path inheritance = dir.resolve("inheritance.html");

        CliFixture.CliRun run = CliFixture.analyze("analyze",
                "--model", model.toString(),
                "--inheritance", inheritance.toString());

        assertEquals(0, run.exitCode(), "the run itself did not fail: " + run.err());
        assertTrue(run.out().contains("Inheritance written to"),
                "the console says it: " + run.out());
        assertTrue(Files.exists(inheritance), "the page is there");
        String page = Files.readString(inheritance);
        assertTrue(page.contains("<h2>The inheritance map</h2>"), "the page has the map");
        assertTrue(page.contains("com.example.core.Circle"),
                "the circle of the model is in the map");
    }

    @Test
    @DisplayName("the report of the run points at the inheritance")
    void theReportOfTheRunPointsAtTheInheritance(@TempDir Path dir) throws IOException {
        Path model = CliFixture.writeModel(InheritanceFixture.model(), dir, "model.json");
        Path inheritance = dir.resolve("inheritance.html");
        Path report = dir.resolve("report.html");

        CliFixture.CliRun run = CliFixture.analyze("analyze",
                "--model", model.toString(),
                "--inheritance", inheritance.toString(),
                "--html", report.toString());

        assertEquals(0, run.exitCode(), "the run itself did not fail: " + run.err());
        String page = Files.readString(report);
        assertTrue(page.contains("Other views of this run"), "the report names the views");
        assertTrue(page.contains(">the inheritance map</a>"), "the report links the map");
        assertTrue(page.contains("href=\"inheritance.html\""),
                "the link points at the page of the run");
    }

    @Test
    @DisplayName("a run without the option writes no page")
    void aRunWithoutTheOptionWritesNoPage(@TempDir Path dir) throws IOException {
        Path model = CliFixture.writeModel(InheritanceFixture.model(), dir, "model.json");

        CliFixture.CliRun run = CliFixture.analyze("analyze",
                "--model", model.toString());

        assertEquals(0, run.exitCode(), "the run itself did not fail: " + run.err());
        assertTrue(!run.out().contains("Inheritance written to"),
                "the console says nothing about an inheritance: " + run.out());
    }
}
