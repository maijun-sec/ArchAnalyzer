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
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The city on the command line.
 *
 * <p>The city is written as a page of its own, and the level it is drawn on
 * is read before the work starts: a level nobody knows must cost nothing.
 */
class CityOptionTest {

    @Test
    @DisplayName("the run writes the city")
    void theRunWritesTheCity(@TempDir Path dir) throws IOException {
        Path model = CliFixture.writeModel(CliFixture.cyclicModel(), dir, "model.json");
        Path city = dir.resolve("city.html");

        CliFixture.CliRun run = CliFixture.analyze("analyze",
                "--model", model.toString(),
                "--city", city.toString());

        assertEquals(0, run.exitCode(), "the run itself did not fail: " + run.err());
        assertTrue(run.out().contains("City written to"), "the console says it: " + run.out());
        assertTrue(Files.exists(city), "the page is there");
        String page = Files.readString(city);
        assertTrue(page.contains("<h2>The city</h2>"), "the page has the city");
    }

    @Test
    @DisplayName("the level of the city is honoured")
    void theLevelOfTheCityIsHonoured(@TempDir Path dir) throws IOException {
        Path model = CliFixture.writeModel(CliFixture.cyclicModel(), dir, "model.json");
        Path city = dir.resolve("city.html");

        CliFixture.CliRun run = CliFixture.analyze("analyze",
                "--model", model.toString(),
                "--city", city.toString(),
                "--city-level", "type");

        assertEquals(0, run.exitCode(), "the run itself did not fail: " + run.err());
        assertTrue(Files.readString(city).contains("drawn on the type level"),
                "the page names the level it was drawn on");
    }

    @Test
    @DisplayName("a level nobody knows is refused")
    void aLevelNobodyKnowsIsRefused(@TempDir Path dir) throws IOException {
        Path model = CliFixture.writeModel(CliFixture.cyclicModel(), dir, "model.json");

        CliFixture.CliRun run = CliFixture.analyze("analyze",
                "--model", model.toString(),
                "--city-level", "city");

        assertEquals(2, run.exitCode(), "the run did not go on: " + run.out());
        assertTrue(run.err().contains("Invalid city level"),
                "the console says why: " + run.err());
    }

    @Test
    @DisplayName("the measures of the channels are honoured")
    void theMeasuresOfTheChannelsAreHonoured(@TempDir Path dir) throws IOException {
        Path model = CliFixture.writeModel(CliFixture.cyclicModel(), dir, "model.json");
        Path city = dir.resolve("city.html");

        CliFixture.CliRun run = CliFixture.analyze("analyze",
                "--model", model.toString(),
                "--city", city.toString(),
                "--city-height", "CYCLO");

        assertEquals(0, run.exitCode(), "the run itself did not fail: " + run.err());
        String page = Files.readString(city);
        assertTrue(page.contains("data-height-measure=\"CYCLO\""),
                "the page names the measure of the height");
        // The type of the fixture holds one method of a complexity of one,
        // so the height of its building is one and not the three lines of
        // code it would be by default.
        assertTrue(page.contains("data-kind=\"CLASS\" data-height=\"1\""),
                "the height of the building is the complexity of the type");
    }

    @Test
    @DisplayName("an option without a value is refused")
    void anOptionWithoutAValueIsRefused(@TempDir Path dir) throws IOException {
        Path model = CliFixture.writeModel(CliFixture.cyclicModel(), dir, "model.json");

        CliFixture.CliRun run = CliFixture.analyze("analyze",
                "--model", model.toString(),
                "--city-height");

        assertEquals(2, run.exitCode(), "the run did not go on: " + run.out());
        assertTrue(run.err().contains("Missing value for --city-height"),
                "the console says why: " + run.err());
    }

    @Test
    @DisplayName("a measure nobody knows is refused")
    void aMeasureNobodyKnowsIsRefused(@TempDir Path dir) throws IOException {
        Path model = CliFixture.writeModel(CliFixture.cyclicModel(), dir, "model.json");

        CliFixture.CliRun run = CliFixture.analyze("analyze",
                "--model", model.toString(),
                "--city-color", "NOT_A_MEASURE");

        assertEquals(2, run.exitCode(), "the run did not go on: " + run.out());
        assertTrue(run.err().contains("Invalid city measure"),
                "the console says why: " + run.err());
    }
}
