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

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The quality model the command line runs with.
 *
 * <p>The model says how the design properties roll up into the quality
 * attributes, so it decides the quality index of a run. A run therefore has
 * to say which model it used, and a team has to be able to bring its own.
 */
class QualityModelOptionTest {

    @Test
    @DisplayName("the report names the quality model that was in effect")
    void theReportNamesTheQualityModel(@TempDir Path dir) throws IOException {
        Path model = CliFixture.writeModel(CliFixture.cyclicModel(), dir, "model.json");
        Path report = dir.resolve("report.json");

        CliFixture.CliRun run = CliFixture.analyze("analyze",
                "--model", model.toString(),
                "-o", report.toString());

        assertEquals(0, run.exitCode(), "the run itself did not fail: " + run.err());
        JsonNode root = new ObjectMapper().readTree(report.toFile());
        JsonNode qualityModel = root.get("qualityModel");
        assertTrue(qualityModel != null, "the report holds the quality model");
        assertEquals("default", qualityModel.get("name").asText());
        assertEquals(0.40, qualityModel.get("attributes").get("MAINTAINABILITY").asDouble());
        assertTrue(qualityModel.get("source").asText().contains("quality-model.yml"),
                "the report names the file: " + qualityModel.get("source").asText());
    }

    @Test
    @DisplayName("a team can run with its own quality model")
    void aTeamCanBringItsOwnModel(@TempDir Path dir) throws IOException {
        Path model = CliFixture.writeModel(CliFixture.cyclicModel(), dir, "model.json");
        Path qualityModel = dir.resolve("team-model.yml");
        Files.writeString(qualityModel, """
                name: team
                description: the weights of the team
                properties:
                  SIZE_COMPLEXITY: [MAINTAINABILITY]
                  ENCAPSULATION: [MAINTAINABILITY]
                  COUPLING: [MAINTAINABILITY]
                  COHESION: [MAINTAINABILITY]
                  HIERARCHIES: [MAINTAINABILITY]
                  TESTABILITY: [TESTABILITY]
                attributes:
                  UNDERSTANDABILITY: 0.10
                  MAINTAINABILITY: 0.30
                  REUSABILITY: 0.40
                  TESTABILITY: 0.20
                """, StandardCharsets.UTF_8);
        Path report = dir.resolve("report.json");

        CliFixture.CliRun run = CliFixture.analyze("analyze",
                "--model", model.toString(),
                "--quality-model", qualityModel.toString(),
                "-o", report.toString());

        assertEquals(0, run.exitCode(), "the run itself did not fail: " + run.err());
        JsonNode root = new ObjectMapper().readTree(report.toFile());
        assertEquals("team", root.get("qualityModel").get("name").asText());
        assertEquals(0.30, root.get("qualityModel").get("attributes").get("MAINTAINABILITY").asDouble());
        assertTrue(run.out().contains("Quality model: team"),
                "the console names the model: " + run.out());
    }

    @Test
    @DisplayName("a quality model file that is not there is an error")
    void aMissingFileIsAnError(@TempDir Path dir) throws IOException {
        Path model = CliFixture.writeModel(CliFixture.cyclicModel(), dir, "model.json");

        CliFixture.CliRun run = CliFixture.analyze("analyze",
                "--model", model.toString(),
                "--quality-model", dir.resolve("nothing-here.yml").toString());

        assertEquals(1, run.exitCode(), "the run failed: " + run.out());
        assertTrue(run.err().contains("no such quality model file"),
                "the error says what is wrong: " + run.err());
    }
}
