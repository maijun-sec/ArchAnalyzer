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

package io.github.maijunsec.archanalyzer.core.analysis;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.maijunsec.archanalyzer.core.architecture.ArchitectureConfig;
import io.github.maijunsec.archanalyzer.core.architecture.DependencyGraph;
import io.github.maijunsec.archanalyzer.core.detection.Baseline;
import io.github.maijunsec.archanalyzer.core.detection.BaselineLoader;
import io.github.maijunsec.archanalyzer.core.frontend.CommentStyle;
import io.github.maijunsec.archanalyzer.core.model.PackageNode;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeKind;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import io.github.maijunsec.archanalyzer.core.quality.QualityModel;
import io.github.maijunsec.archanalyzer.core.report.HtmlReportWriter;
import io.github.maijunsec.archanalyzer.core.report.ReportFacts;
import io.github.maijunsec.archanalyzer.core.report.ReportWriter;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests for the industry ranges of the metrics pyramid.
 *
 * <p>inFusion draws the pyramid with a colour per ratio: red above the upper
 * bound of the industry range, blue below the lower bound and green inside.
 * Both ends carry a meaning, so a view that only marks "the higher the
 * worse" cannot say that.
 */
class PyramidRangeTest {

    private static final double DELTA = 0.001;

    @Test
    @DisplayName("a ratio below the range is too low")
    void aRatioBelowTheRangeIsTooLow() {
        assertEquals(PyramidRanges.Status.TOO_LOW, PyramidRanges.status(0.1, 0.2, 0.6));
    }

    @Test
    @DisplayName("a ratio inside the range is in range")
    void aRatioInsideTheRangeIsInRange() {
        assertEquals(PyramidRanges.Status.IN_RANGE, PyramidRanges.status(0.4, 0.2, 0.6));
    }

    @Test
    @DisplayName("a ratio above the range is too high")
    void aRatioAboveTheRangeIsTooHigh() {
        assertEquals(PyramidRanges.Status.TOO_HIGH, PyramidRanges.status(0.9, 0.2, 0.6));
    }

    @Test
    @DisplayName("the ends of the range are inside it")
    void theEndsOfTheRangeAreInsideIt() {
        assertEquals(PyramidRanges.Status.IN_RANGE, PyramidRanges.status(0.2, 0.2, 0.6));
        assertEquals(PyramidRanges.Status.IN_RANGE, PyramidRanges.status(0.6, 0.2, 0.6));
    }

    @Test
    @DisplayName("the ranges of the pyramid come from the baseline")
    void theRangesOfThePyramidComeFromTheBaseline() {
        AnalysisResult result = analyze(2);

        List<PyramidRanges.Ratio> ranges = PyramidRanges.of(result.pyramid(), result.baseline());

        assertEquals(2, ranges.size(), "the two inheritance ratios have a range: " + ranges);
        PyramidRanges.Ratio width = ranges.get(0);
        assertEquals("averageInheritanceWidth", width.name());
        assertEquals(0.2, width.low(), DELTA);
        assertEquals(0.6, width.high(), DELTA);
        PyramidRanges.Ratio height = ranges.get(1);
        assertEquals("averageInheritanceHeight", height.name());
        assertEquals(0.1, height.low(), DELTA);
        assertEquals(0.3, height.high(), DELTA);
    }

    @Test
    @DisplayName("a baseline without the ranges leaves the pyramid without them")
    void aBaselineWithoutTheRangesLeavesThePyramidWithoutThem() {
        AnalysisResult result = new Analyzer(List.of(), QualityModel.defaults(),
                Analyzer.defaultMetrics(), ArchitectureConfig.defaults(),
                Baseline.empty()).analyze(model(2));

        assertTrue(PyramidRanges.of(result.pyramid(), result.baseline()).isEmpty(),
                "a baseline that names no range has none to show");
    }

    @Test
    @DisplayName("a wide inheritance is above the range and a narrow one is below it")
    void aWideInheritanceIsAboveTheRangeAndANarrowOneIsBelowIt() {
        // Two children of one base and nothing else: the average width is
        // 2/3, which is above the upper bound of 0.6.
        assertEquals(PyramidRanges.Status.TOO_HIGH,
                width(analyze(2)).status());
        // One child of one base and one type that extends nothing: the
        // average width is 1/2, which is inside the range.
        assertEquals(PyramidRanges.Status.IN_RANGE,
                width(analyze(1)).status());
        // Two types that extend nothing: the average width is zero, which is
        // below the lower bound of 0.2.
        assertEquals(PyramidRanges.Status.TOO_LOW,
                width(analyze(0)).status());
    }

    @Test
    @DisplayName("the page colours the ratios against their range")
    void thePageColoursTheRatiosAgainstTheirRange() {
        // The colour is on the bar itself and not only in the style sheet:
        // two children make the width two thirds, which is above the range.
        assertTrue(page(analyze(2)).contains("bar-fill range-high"),
                "the page does not colour the ratio that is above the range");
        // One child and one type that extends nothing make the width a half,
        // which is inside the range.
        assertTrue(page(analyze(1)).contains("bar-fill range-in"),
                "the page does not colour the ratio that is inside the range");
        // Two types that extend nothing make the width zero, which is below
        // the range.
        assertTrue(page(analyze(0)).contains("bar-fill range-low"),
                "the page does not colour the ratio that is below the range");

        String page = page(analyze(2));
        assertTrue(page.contains("industry range"),
                "the page does not say the range the ratio is read against");
        assertTrue(page.contains("below the industry range")
                        && page.contains("inside the industry range")
                        && page.contains("above the industry range"),
                "the page does not name the three states of a range");
    }

    @Test
    @DisplayName("the page says what the two inheritance ratios are")
    void thePageSaysWhatTheTwoInheritanceRatiosAre() {
        String page = page(analyze(2));

        assertTrue(page.contains("Average number of direct descendants per type"),
                "the page does not say what the inheritance width is");
        assertTrue(page.contains("Mean depth of the inheritance trees of the package"),
                "the page does not say what the inheritance height is");
    }

    @Test
    @DisplayName("the JSON report carries the ranges and the status of every ratio")
    void theJsonReportCarriesTheRangesAndTheStatusOfEveryRatio() throws Exception {
        String json = new ReportWriter().toJson(analyze(2), new ReportFacts(null, null, null));
        JsonNode ranges = new ObjectMapper().readTree(json).get("pyramid").get("ranges");

        assertNotNull(ranges, "the report has no ranges of the pyramid");
        assertEquals(2, ranges.size(), "the report carries both ranges: " + ranges);
        assertEquals("averageInheritanceWidth", ranges.get(0).get("name").asText());
        assertEquals(0.2, ranges.get(0).get("low").asDouble(), DELTA);
        assertEquals(0.6, ranges.get(0).get("high").asDouble(), DELTA);
        assertEquals("TOO_HIGH", ranges.get(0).get("status").asText());
    }

    // ---- the fixtures -------------------------------------------------------

    /** The range of the inheritance width of a run. */
    private static PyramidRanges.Ratio width(AnalysisResult result) {
        return PyramidRanges.of(result.pyramid(), result.baseline()).get(0);
    }

    /** The page of the report of a run. */
    private static String page(AnalysisResult result) {
        return new HtmlReportWriter("", DependencyGraph.Level.PACKAGE).toHtml(result);
    }

    /** The analysis of a model with the given number of children. */
    private static AnalysisResult analyze(int children) {
        return new Analyzer(List.of(), QualityModel.defaults(),
                Analyzer.defaultMetrics(), ArchitectureConfig.defaults(),
                BaselineLoader.bundled()).analyze(model(children));
    }

    /**
     * A package with one base type and the given number of children.
     *
     * <p>The base type has the children, so the average width of the
     * inheritance is the number of the children over the number of the
     * types. With no child at all the width is zero, with one child and one
     * type that extends nothing it is a half, and with two children it is
     * two thirds.
     */
    private static SystemModel model(int children) {
        SystemModel model = new SystemModel("pyramid-fixture", "java", CommentStyle.C_LIKE);
        PackageNode pkg = new PackageNode("com.example", "example",
                PackageNode.Kind.PACKAGE, null, "Base.java", 1, 20);
        model.addPackage(pkg);
        TypeNode base = new TypeNode("com.example.Base", "Base",
                TypeKind.CLASS, false, pkg, "Base.java", 1, 10);
        model.addType(base);
        pkg.addType(base);
        for (int i = 0; i < children; i++) {
            String name = "com.example.Child" + i;
            TypeNode child = new TypeNode(name, "Child" + i,
                    TypeKind.CLASS, false, pkg, "Child" + i + ".java", 1, 10);
            model.addType(child);
            pkg.addType(child);
            base.addSubType(child);
            child.addSuperType(base);
        }
        if (children == 0) {
            TypeNode lonely = new TypeNode("com.example.Lonely", "Lonely",
                    TypeKind.CLASS, false, pkg, "Lonely.java", 1, 10);
            model.addType(lonely);
            pkg.addType(lonely);
        }
        return model;
    }
}
