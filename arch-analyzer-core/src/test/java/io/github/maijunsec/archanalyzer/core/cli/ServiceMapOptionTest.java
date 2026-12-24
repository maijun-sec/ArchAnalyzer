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
 * The service map and the database map on the command line.
 *
 * <p>A project declares its services in the architecture file that sits next
 * to its rule file, and the command line draws the map of what it declared.
 * The tests pin down that the map is written on the level of the services,
 * that the report of the run carries the same map, and that the JSON report
 * holds it as well.
 */
class ServiceMapOptionTest {

    @Test
    @DisplayName("the map can be drawn on the level of the services")
    void theMapCanBeDrawnOnTheServices(@TempDir Path dir) throws IOException {
        Path model = CliFixture.writeModel(CliFixture.cyclicModel(), dir, "model.json");
        Path rules = CliFixture.writeRules(dir, "HIGH");
        writeArchitecture(dir);
        Path map = dir.resolve("services.html");

        CliFixture.CliRun run = CliFixture.analyze("analyze",
                "--model", model.toString(),
                "--rules", rules.toString(),
                "--deps-html", map.toString(),
                "--deps-level", "service");

        assertEquals(0, run.exitCode(), "the run itself did not fail: " + run.err());
        String page = Files.readString(map);
        assertTrue(page.contains("Service level"), "the map says which level it is on");
        assertTrue(page.contains("alpha-service"), "the declared services are drawn");
        assertTrue(page.contains("beta-service"), "the other service is drawn as well");
    }

    @Test
    @DisplayName("the map of the containers holds the databases")
    void theMapOfTheContainersHoldsTheDatabases(@TempDir Path dir) throws IOException {
        Path model = CliFixture.writeModel(CliFixture.cyclicModel(), dir, "model.json");
        Path rules = CliFixture.writeRules(dir, "HIGH");
        writeArchitecture(dir);
        Path map = dir.resolve("containers.html");

        CliFixture.CliRun run = CliFixture.analyze("analyze",
                "--model", model.toString(),
                "--rules", rules.toString(),
                "--deps-html", map.toString(),
                "--deps-level", "container");

        assertEquals(0, run.exitCode(), "the run itself did not fail: " + run.err());
        String page = Files.readString(map);
        assertTrue(page.contains("Container level"), "the map says which level it is on");
        assertTrue(page.contains("alpha-db"), "the declared database is drawn");
    }

    @Test
    @DisplayName("the report of the run carries the service map")
    void theReportCarriesTheServiceMap(@TempDir Path dir) throws IOException {
        Path model = CliFixture.writeModel(CliFixture.cyclicModel(), dir, "model.json");
        Path rules = CliFixture.writeRules(dir, "HIGH");
        writeArchitecture(dir);
        Path html = dir.resolve("report.html");

        CliFixture.CliRun run = CliFixture.analyze("analyze",
                "--model", model.toString(),
                "--rules", rules.toString(),
                "--html", html.toString());

        assertEquals(0, run.exitCode(), "the run itself did not fail: " + run.err());
        String page = Files.readString(html);
        assertTrue(page.contains("<h2>Service map</h2>"), "the report has the section");
        assertTrue(page.contains("alpha-service"), "the declared services are in the report");
        assertTrue(page.contains("<h2>Database map</h2>"), "the report has the database map");
        assertTrue(page.contains("alpha-db"), "the declared database is in the report");
    }

    @Test
    @DisplayName("the JSON report of the run carries the declared architecture")
    void theJsonReportCarriesTheDeclaredArchitecture(@TempDir Path dir) throws IOException {
        Path model = CliFixture.writeModel(CliFixture.cyclicModel(), dir, "model.json");
        Path rules = CliFixture.writeRules(dir, "HIGH");
        writeArchitecture(dir);
        Path report = dir.resolve("report.json");

        CliFixture.CliRun run = CliFixture.analyze("analyze",
                "--model", model.toString(),
                "--rules", rules.toString(),
                "-o", report.toString());

        assertEquals(0, run.exitCode(), "the run itself did not fail: " + run.err());
        JsonNode root = new ObjectMapper().readTree(report.toFile());
        JsonNode services = root.get("services");
        assertEquals(2, services.get("declared").size(), "both services are in the report");
        assertEquals("alpha-service", services.get("declared").get(0).get("name").asText(),
                "the service is named");
        assertEquals(2, services.get("edges").size(),
                "the two services depend on each other, so there are two edges");
        assertEquals("alpha-db", root.get("databases").get("declared").get(0).get("name").asText(),
                "the database is in the report");
    }

    @Test
    @DisplayName("a run without a declaration has no service map")
    void aRunWithoutADeclarationHasNoServiceMap(@TempDir Path dir) throws IOException {
        Path model = CliFixture.writeModel(CliFixture.cyclicModel(), dir, "model.json");
        Path rules = CliFixture.writeRules(dir, "HIGH");
        Path html = dir.resolve("report.html");

        CliFixture.CliRun run = CliFixture.analyze("analyze",
                "--model", model.toString(),
                "--rules", rules.toString(),
                "--html", html.toString());

        assertEquals(0, run.exitCode(), "the run itself did not fail: " + run.err());
        String page = Files.readString(html);
        assertTrue(page.contains("The project declares no service"),
                "the report says that there is no map");
    }

    /**
     * Writes the architecture file that sits next to the rule file.
     *
     * <p>The file declares the two packages of the fixture as two services
     * that depend on each other, and one of them as a database.
     */
    private static void writeArchitecture(Path dir) throws IOException {
        String yaml = """
                architecture:
                  cyclicDependencies:
                    enabled: true
                    minCycleSize: 2
                    severity: HIGH
                    score: 3.0
                  services:
                    - name: alpha-service
                      packages:
                        - com.example.alpha
                      exposes:
                        - GET /alpha
                    - name: beta-service
                      packages:
                        - com.example.beta
                  databases:
                    - name: alpha-db
                      kind: postgres
                      packages:
                        - com.example.alpha
                """;
        Files.writeString(dir.resolve("architecture.yml"), yaml, StandardCharsets.UTF_8);
    }
}
