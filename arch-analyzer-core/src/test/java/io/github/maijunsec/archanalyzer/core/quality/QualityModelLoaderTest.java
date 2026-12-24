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

package io.github.maijunsec.archanalyzer.core.quality;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests for the quality model file.
 *
 * <p>The quality model says how the design properties roll up into the
 * quality attributes and how much each attribute counts. The numbers decide
 * the quality index of a project, so these tests are about the numbers: that
 * the shipped file holds the ones the tool has always used, that a team can
 * weigh them the way its own process does, and that a file which leaves
 * something out is an error rather than a silent zero.
 */
class QualityModelLoaderTest {

    /** A model that names everything and weighs the attributes differently. */
    private static final String TEAM_MODEL = """
            name: team
            description: the weights of the team
            properties:
              SIZE_COMPLEXITY: [MAINTAINABILITY]
              ENCAPSULATION: [REUSABILITY]
              COUPLING: [REUSABILITY]
              COHESION: [MAINTAINABILITY]
              HIERARCHIES: [REUSABILITY]
              TESTABILITY: [TESTABILITY]
            attributes:
              UNDERSTANDABILITY: 0.10
              MAINTAINABILITY: 0.30
              REUSABILITY: 0.40
              TESTABILITY: 0.20
            flawWeights:
              GOD_CLASS: 2.0
            """;

    @Test
    @DisplayName("the shipped model holds the weights the tool has always used")
    void theShippedModelHoldsTheWeightsOfTheTool() {
        QualityModel model = QualityModel.defaults();
        assertEquals("default", model.name());
        assertEquals(0.20, model.weightOf(QualityAttribute.UNDERSTANDABILITY));
        assertEquals(0.40, model.weightOf(QualityAttribute.MAINTAINABILITY));
        assertEquals(0.25, model.weightOf(QualityAttribute.REUSABILITY));
        assertEquals(0.15, model.weightOf(QualityAttribute.TESTABILITY));
    }

    @Test
    @DisplayName("the shipped model maps every design property")
    void theShippedModelMapsEveryDesignProperty() {
        QualityModel model = QualityModel.defaults();
        for (DesignProperty property : DesignProperty.values()) {
            assertTrue(!model.attributesOf(property).isEmpty(),
                    "the design property " + property.name() + " is mapped nowhere");
        }
        assertEquals(List.of(QualityAttribute.UNDERSTANDABILITY, QualityAttribute.MAINTAINABILITY),
                model.attributesOf(DesignProperty.SIZE_COMPLEXITY));
    }

    @Test
    @DisplayName("the weights of the shipped model add up to one")
    void theWeightsAddUpToOne() {
        double sum = 0.0;
        for (Double weight : QualityModel.defaults().attributeWeights().values()) {
            sum += weight;
        }
        assertEquals(1.0, sum, 1e-9);
    }

    @Test
    @DisplayName("the model says where it came from")
    void theModelSaysWhereItCameFrom() {
        QualityModel model = QualityModel.defaults();
        assertTrue(model.source().contains("quality-model.yml"),
                "the source names the file: " + model.source());
        assertTrue(!model.description().isBlank(),
                "the model says what it is");
    }

    @Test
    @DisplayName("a team can weigh the attributes the way its own process does")
    void aTeamCanBringItsOwnModel(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("team-model.yml");
        Files.writeString(file, TEAM_MODEL, StandardCharsets.UTF_8);

        QualityModel model = QualityModelLoader.load(file);
        assertEquals("team", model.name());
        assertEquals(0.40, model.weightOf(QualityAttribute.REUSABILITY));
        assertEquals(List.of(QualityAttribute.REUSABILITY),
                model.attributesOf(DesignProperty.COUPLING));
        assertEquals(2.0, model.flawWeightOf("GOD_CLASS"));
        assertEquals(1.0, model.flawWeightOf("ANY_OTHER_FLAW"));
        assertEquals(file.toString(), model.source());
    }

    @Test
    @DisplayName("a design property that is not mapped is an error")
    void anUnmappedDesignPropertyIsAnError() {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> QualityModelLoader.load(new StringReader("""
                        name: broken
                        properties:
                          SIZE_COMPLEXITY: [MAINTAINABILITY]
                        attributes:
                          UNDERSTANDABILITY: 1.0
                          MAINTAINABILITY: 1.0
                          REUSABILITY: 1.0
                          TESTABILITY: 1.0
                        """)));
        assertTrue(error.getMessage().contains("ENCAPSULATION"),
                "the error names the property that is missing: " + error.getMessage());
    }

    @Test
    @DisplayName("a quality attribute that is not weighed is an error")
    void anUnweighedAttributeIsAnError() {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> QualityModelLoader.load(new StringReader("""
                        name: broken
                        properties:
                          SIZE_COMPLEXITY: [MAINTAINABILITY]
                          ENCAPSULATION: [MAINTAINABILITY]
                          COUPLING: [MAINTAINABILITY]
                          COHESION: [MAINTAINABILITY]
                          HIERARCHIES: [MAINTAINABILITY]
                          TESTABILITY: [TESTABILITY]
                        attributes:
                          UNDERSTANDABILITY: 0.5
                          MAINTAINABILITY: 0.5
                          REUSABILITY: 0.0
                        """)));
        assertTrue(error.getMessage().contains("TESTABILITY"),
                "the error names the attribute that is missing: " + error.getMessage());
    }

    @Test
    @DisplayName("an attribute nobody knows is an error")
    void anUnknownAttributeIsAnError() {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> QualityModelLoader.load(new StringReader("""
                        name: broken
                        properties:
                          SIZE_COMPLEXITY: [NOT_AN_ATTRIBUTE]
                          ENCAPSULATION: [MAINTAINABILITY]
                          COUPLING: [MAINTAINABILITY]
                          COHESION: [MAINTAINABILITY]
                          HIERARCHIES: [MAINTAINABILITY]
                          TESTABILITY: [TESTABILITY]
                        attributes:
                          UNDERSTANDABILITY: 0.25
                          MAINTAINABILITY: 0.25
                          REUSABILITY: 0.25
                          TESTABILITY: 0.25
                        """)));
        assertTrue(error.getMessage().contains("NOT_AN_ATTRIBUTE"),
                "the error names the attribute: " + error.getMessage());
    }
}
