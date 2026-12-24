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

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.maijunsec.archanalyzer.core.analysis.AnalysisResult;
import io.github.maijunsec.archanalyzer.core.analysis.Analyzer;
import io.github.maijunsec.archanalyzer.core.architecture.DependencyGraph;
import io.github.maijunsec.archanalyzer.core.detection.Baseline;
import io.github.maijunsec.archanalyzer.core.detection.Rule;
import io.github.maijunsec.archanalyzer.core.detection.RuleLoader;
import io.github.maijunsec.archanalyzer.core.model.BehaviouralNode;
import io.github.maijunsec.archanalyzer.core.model.PackageNode;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeKind;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import io.github.maijunsec.archanalyzer.core.report.HtmlReportWriter;
import io.github.maijunsec.archanalyzer.core.report.ReportFacts;
import io.github.maijunsec.archanalyzer.core.report.ReportWriter;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.StringReader;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests for the two denominators of the quality index and for the impact of
 * one defect.
 *
 * <p>inFusion divides the quality index by the lines of code, and its line
 * count includes the comments and the blank lines. The effective line count
 * does not, so the two answers differ by the amount of the commentary. The
 * index is written out with both of them, and the report says which one a
 * figure belongs to.
 *
 * <p>The impact of one defect is the third column of the table of inFusion:
 * the number of the defects of a kind, what one of them is worth and what
 * they are worth together.
 */
class QdiDenominatorsTest {

    private static final double DELTA = 0.01;

    @Test
    @DisplayName("the quality index is normalised by the lines and by the effective lines")
    void theQualityIndexIsNormalisedByBothLineCounts() {
        AnalysisResult result = analyze();

        // The two methods hold 10 + 6 lines and 4 + 2 effective lines. The
        // defects are worth 3.75 and 4.0 + 2.4: the score of a band is
        // raised by the degree of the violation. The method of ten lines
        // went a quarter past the threshold of eight of the first rule and
        // a full threshold past the threshold of five of the second one, and
        // the method of six lines went a fifth past it. The index is 10.15.
        assertEquals(10.15, result.qdi().total(), DELTA);
        assertEquals(16, result.qdi().totalLoc());
        assertEquals(6, result.qdi().effectiveLoc());
        assertEquals(1000.0 * 10.15 / 16.0, result.qdi().normalized(), DELTA);
        assertEquals(1000.0 * 10.15 / 6.0, result.qdi().normalizedEffective(), DELTA);
    }

    @Test
    @DisplayName("the effective lines are the lines that carry code")
    void theEffectiveLinesAreTheLinesThatCarryCode() {
        AnalysisResult result = analyze();

        assertTrue(result.qdi().effectiveLoc() < result.qdi().totalLoc(),
                "the effective lines cannot be more than the lines: "
                        + result.qdi().effectiveLoc() + " against "
                        + result.qdi().totalLoc());
        assertTrue(result.qdi().normalizedEffective() > result.qdi().normalized(),
                "the index over the effective lines must be the larger one");
    }

    @Test
    @DisplayName("the report of a run without defects has no index")
    void theReportOfARunWithoutDefectsHasNoIndex() {
        AnalysisResult result = new Analyzer(List.of()).analyze(model());

        assertEquals(0.0, result.qdi().normalized(), DELTA);
        assertEquals(0.0, result.qdi().normalizedEffective(), DELTA);
        assertTrue(result.qdi().flawImpacts().isEmpty(),
                "a run without defects has no impact to report");
    }

    @Test
    @DisplayName("the impact of one defect is the mean of the instances of its kind")
    void theImpactOfOneDefectIsTheMeanOfTheInstances() {
        AnalysisResult result = analyze();
        List<QdiCalculator.QdiResult.FlawImpact> impacts = result.qdi().flawImpacts();

        assertEquals(2, impacts.size(), "the run found two kinds of defect: " + impacts);

        // The biggest contribution comes first.
        QdiCalculator.QdiResult.FlawImpact first = impacts.get(0);
        assertEquals("TEST_SMALL", first.flawId());
        assertEquals(2, first.count());
        assertEquals(3.2, first.impactPerFlaw(), DELTA);
        assertEquals(6.4, first.totalImpact(), DELTA);

        QdiCalculator.QdiResult.FlawImpact second = impacts.get(1);
        assertEquals("TEST_BIG", second.flawId());
        assertEquals(1, second.count());
        assertEquals(3.75, second.impactPerFlaw(), DELTA);
        assertEquals(3.75, second.totalImpact(), DELTA);
    }

    @Test
    @DisplayName("the JSON report carries both denominators and the impact of one defect")
    void theJsonReportCarriesBothDenominatorsAndTheImpact() throws Exception {
        String json = new ReportWriter().toJson(result(), new ReportFacts(null, null, null));
        JsonNode qdi = new ObjectMapper().readTree(json).get("qdi");

        assertEquals(1000.0 * 10.15 / 16.0, qdi.get("normalizedPerKloc").asDouble(), DELTA);
        assertEquals(1000.0 * 10.15 / 6.0, qdi.get("normalizedPerKlocEffective").asDouble(), DELTA);
        assertEquals(16, qdi.get("totalLoc").asInt());
        assertEquals(6, qdi.get("totalEffectiveLoc").asInt());

        JsonNode impacts = qdi.get("byFlawImpact");
        assertEquals(2, impacts.size(), "the report carries the impact of every kind: " + impacts);
        JsonNode first = impacts.get(0);
        assertEquals("TEST_SMALL", first.get("flawId").asText());
        assertEquals(2, first.get("count").asInt());
        assertEquals(3.2, first.get("impactPerFlaw").asDouble(), DELTA);
        assertEquals(6.4, first.get("totalImpact").asDouble(), DELTA);
    }

    @Test
    @DisplayName("the page of the report shows both quality indices and the impact of one defect")
    void thePageOfTheReportShowsBothQualityIndicesAndTheImpact() {
        String page = new HtmlReportWriter("", DependencyGraph.Level.PACKAGE).toHtml(result());

        assertTrue(page.contains("QDI per thousand effective lines"),
                "the page does not show the index over the effective lines");
        assertTrue(page.contains("Impact by bad smell"),
                "the page does not show the impact of the defects");
        assertTrue(page.contains("Impact of one"),
                "the page does not show the impact of one defect");
        assertTrue(page.contains("Total impact"),
                "the page does not show the impact of all the defects of a kind");
        assertTrue(page.contains("TEST_SMALL"),
                "the page does not name the kinds of defect");
    }

    // ---- the fixtures -------------------------------------------------------

    /** The analysis of the fixture. */
    private static AnalysisResult result() {
        return analyze();
    }

    /** The analysis of the fixture, with the two rules of the test. */
    private static AnalysisResult analyze() {
        return new Analyzer(rules()).analyze(model());
    }

    /**
     * Two rules that fire on the members of the fixture.
     *
     * <p>The first fires on the big method only and is worth 3.0. The second
     * fires on both methods and is worth 2.0 each, so the total is 7.0.
     */
    private static List<Rule> rules() {
        String yaml = """
                rules:
                  - id: TEST_BIG
                    name: Big member
                    scope: METHOD
                    condition: "loc >= 8"
                    severity: HIGH
                    severityBands:
                      - when: "loc >= 8"
                        severity: HIGH
                        score: 3.0
                    weight: 1.0
                    designProperties: [SIZE_COMPLEXITY]
                    advice: make it smaller
                  - id: TEST_SMALL
                    name: Long member
                    scope: METHOD
                    condition: "loc >= 5"
                    severity: LOW
                    severityBands:
                      - when: "loc >= 5"
                        severity: LOW
                        score: 1.0
                    weight: 2.0
                    designProperties: [SIZE_COMPLEXITY]
                    advice: make it smaller
                """;
        return RuleLoader.load(new StringReader(yaml), Baseline.empty());
    }

    /**
     * A type with two members.
     *
     * <p>The members hold ten and six lines, of which four and two carry
     * code. The difference is the commentary and the blank lines, which is
     * what the two denominators of the quality index disagree about.
     */
    private static SystemModel model() {
        SystemModel model = new SystemModel("qdi-fixture", "java",
                io.github.maijunsec.archanalyzer.core.frontend.CommentStyle.C_LIKE);
        PackageNode pkg = new PackageNode("com.example", "example",
                PackageNode.Kind.PACKAGE, null, "Sample.java", 1, 20);
        model.addPackage(pkg);
        TypeNode type = new TypeNode("com.example.Sample", "Sample",
                TypeKind.CLASS, false, pkg, "Sample.java", 1, 20);
        model.addType(type);
        pkg.addType(type);
        type.addMember(new BehaviouralNode("com.example.Sample.big", "big",
                type, pkg, "Sample.java", 3, 12, 1, 10, 4, false, false, true));
        type.addMember(new BehaviouralNode("com.example.Sample.small", "small",
                type, pkg, "Sample.java", 14, 19, 1, 6, 2, false, false, true));
        return model;
    }
}
