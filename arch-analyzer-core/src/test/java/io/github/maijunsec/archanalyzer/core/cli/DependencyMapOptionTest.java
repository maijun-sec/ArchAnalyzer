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
 * The dependency map on the command line.
 *
 * <p>The map is a page of its own, and the report of the run points at it.
 * The tests pin down that the page is written, that the link works and that
 * a level nobody knows is refused before the work is done.
 */
class DependencyMapOptionTest {

    @Test
    @DisplayName("the command writes the dependency map")
    void theCommandWritesTheDependencyMap(@TempDir Path dir) throws IOException {
        Path model = CliFixture.writeModel(CliFixture.cyclicModel(), dir, "model.json");
        Path map = dir.resolve("deps.html");

        CliFixture.CliRun run = CliFixture.analyze("analyze",
                "--model", model.toString(),
                "--deps-html", map.toString());

        assertEquals(0, run.exitCode(), "the run itself did not fail: " + run.err());
        assertTrue(Files.isRegularFile(map), "the map was written");
        String page = Files.readString(map);
        assertTrue(page.contains("<svg id=\"graph\""), "the map holds the drawing");
        assertTrue(page.contains("com.example.alpha"), "the packages of the model are drawn");
        assertTrue(run.out().contains("Dependency map written to"),
                "the console says where the map went: " + run.out());
    }

    @Test
    @DisplayName("the report of the run points at the dependency map")
    void theReportPointsAtTheMap(@TempDir Path dir) throws IOException {
        Path model = CliFixture.writeModel(CliFixture.cyclicModel(), dir, "model.json");
        Path map = dir.resolve("deps.html");
        Path html = dir.resolve("report.html");

        CliFixture.CliRun run = CliFixture.analyze("analyze",
                "--model", model.toString(),
                "--html", html.toString(),
                "--deps-html", map.toString());

        assertEquals(0, run.exitCode(), "the run itself did not fail: " + run.err());
        String page = Files.readString(html);
        assertTrue(page.contains("open the dependency map"),
                "the report offers the map: " + page.length());
        assertTrue(page.contains("href=\"deps.html\""),
                "the link of the report is relative and points at the map");
        assertTrue(page.contains("Most coupled packages"),
                "the report names the packages that are coupled the most");
    }

    @Test
    @DisplayName("the map can be drawn on the level of the types")
    void theMapCanBeDrawnOnTheTypes(@TempDir Path dir) throws IOException {
        Path model = CliFixture.writeModel(CliFixture.cyclicModel(), dir, "model.json");
        Path map = dir.resolve("types.html");

        CliFixture.CliRun run = CliFixture.analyze("analyze",
                "--model", model.toString(),
                "--deps-html", map.toString(),
                "--deps-level", "type");

        assertEquals(0, run.exitCode(), "the run itself did not fail: " + run.err());
        String page = Files.readString(map);
        assertTrue(page.contains("Type level"), "the map says which level it is on");
        assertTrue(page.contains("com.example.alpha.Alpha"), "the types are drawn");
    }

    @Test
    @DisplayName("the report links every edge of the table to the map")
    void theReportLinksEveryEdgeToTheMap(@TempDir Path dir) throws IOException {
        Path model = CliFixture.writeModel(CliFixture.cyclicModel(), dir, "model.json");
        Path map = dir.resolve("deps.html");
        Path html = dir.resolve("report.html");

        CliFixture.CliRun run = CliFixture.analyze("analyze",
                "--model", model.toString(),
                "--html", html.toString(),
                "--deps-html", map.toString());

        assertEquals(0, run.exitCode(), "the run itself did not fail: " + run.err());
        String page = Files.readString(html);
        assertTrue(page.contains("#focus=com.example.alpha~com.example.beta"),
                "the row of the edge points at that pair in the map");
        assertTrue(page.contains("#focus=com.example.beta~com.example.alpha"),
                "the row of the other edge points at that pair in the map");
    }

    @Test
    @DisplayName("a level nobody knows is refused before the work is done")
    void anUnknownLevelIsRefused(@TempDir Path dir) throws IOException {
        Path model = CliFixture.writeModel(CliFixture.cyclicModel(), dir, "model.json");
        Path map = dir.resolve("deps.html");

        CliFixture.CliRun run = CliFixture.analyze("analyze",
                "--model", model.toString(),
                "--deps-html", map.toString(),
                "--deps-level", "module");

        assertEquals(2, run.exitCode(), "the command line is refused");
        assertTrue(run.err().contains("Invalid dependency level"),
                "the console says what is wrong: " + run.err());
        assertFalse(Files.exists(map), "no map was written");
    }

    @Test
    @DisplayName("a run without the option writes no map")
    void aRunWithoutTheOptionWritesNoMap(@TempDir Path dir) throws IOException {
        Path model = CliFixture.writeModel(CliFixture.cyclicModel(), dir, "model.json");
        Path html = dir.resolve("report.html");

        CliFixture.CliRun run = CliFixture.analyze("analyze",
                "--model", model.toString(),
                "--html", html.toString());

        assertEquals(0, run.exitCode(), "the run itself did not fail: " + run.err());
        String page = Files.readString(html);
        assertFalse(page.contains("open the dependency map"),
                "the report offers nothing that is not there");
    }
}
