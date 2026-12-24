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

package io.github.maijunsec.archanalyzer.core.detection;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.maijunsec.archanalyzer.core.analysis.AnalysisResult;
import io.github.maijunsec.archanalyzer.core.analysis.Analyzer;
import io.github.maijunsec.archanalyzer.core.architecture.DependencyGraph;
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
 * Tests for the degree of a finding.
 *
 * <p>A severity band says how bad a defect of a kind is. It does not say how
 * much worse one instance of that kind is than another one, so two findings of
 * the same kind that pass their threshold by very different amounts used to
 * weigh the same. inFusion writes the impact of a defect as a number that
 * carries the degree of the violation, and the engine now does the same: the
 * score of the band is raised by the share of the threshold the deciding value
 * went past it by.
 *
 * <p>The numbers of this test are counted by hand from the definition: the
 * fixture holds members of ten, twelve, fifteen, twenty, hundred and eight
 * lines, and the thresholds of the rules are ten lines and eight effective
 * lines.
 */
class ImpactDegreeTest {

    private static final double DELTA = 0.0001;

    @Test
    @DisplayName("two findings of the same kind that pass their threshold by different amounts do not weigh the same")
    void twoFindingsOfTheSameKindDoNotWeighTheSame() {
        FlawInstance slight = finding("TEST_LONG", "aBitOver");
        FlawInstance half = finding("TEST_LONG", "halfOver");

        // The threshold is ten lines. The member of twelve lines went a fifth
        // past it and the member of fifteen lines went half past it.
        assertEquals(0.2, slight.degree(), DELTA, "the degree of the slight one");
        assertEquals(0.5, half.degree(), DELTA, "the degree of the half one");
        assertEquals(2.4, slight.score(), DELTA, "the impact of the slight one");
        assertEquals(3.0, half.score(), DELTA, "the impact of the half one");
        assertTrue(slight.score() < half.score(),
                "the one that passed the threshold by more weighs more: "
                        + slight.score() + " against " + half.score());
    }

    @Test
    @DisplayName("a finding that only just passes the threshold weighs the score of its band")
    void aFindingThatOnlyJustPassesWeighsTheBand() {
        FlawInstance finding = finding("TEST_LONG", "atThreshold");

        // The member holds exactly ten lines, so it did not go past the
        // threshold at all and the impact is the score of the band.
        assertEquals(0.0, finding.degree(), DELTA, "the degree of the one at the threshold");
        assertEquals(2.0, finding.score(), DELTA, "the impact of the one at the threshold");
    }

    @Test
    @DisplayName("the degree is capped, so one huge measure cannot carry the index of a system")
    void theDegreeIsCapped() {
        FlawInstance twice = finding("TEST_LONG", "twiceOver");
        FlawInstance far = finding("TEST_LONG", "farOver");

        // The member of twenty lines went a full threshold past it and the
        // member of a hundred lines went nine thresholds past it. Both weigh
        // the same, because the degree stops at one.
        assertEquals(1.0, twice.degree(), DELTA, "the degree of the member of twenty lines");
        assertEquals(1.0, far.degree(), DELTA, "the degree of the member of a hundred lines");
        assertEquals(4.0, twice.score(), DELTA, "the impact of the member of twenty lines");
        assertEquals(4.0, far.score(), DELTA, "the impact of the member of a hundred lines");
    }

    @Test
    @DisplayName("the band still decides the severity of the finding")
    void theBandStillDecidesTheSeverity() {
        FlawInstance slight = finding("TEST_BAND", "aBitOver");
        FlawInstance heavy = finding("TEST_BAND", "twiceOver");

        assertEquals(Severity.MEDIUM, slight.severity(), "the band of the slight one");
        assertEquals(Severity.HIGH, heavy.severity(), "the band of the heavy one");
        // The band of the heavy one is worth 3.0 and its member went a full
        // threshold past the threshold of the rule.
        assertEquals(2.4, slight.score(), DELTA, "the impact of the slight one");
        assertEquals(6.0, heavy.score(), DELTA, "the impact of the heavy one");
    }

    @Test
    @DisplayName("a criterion that fires on a measure that is too small is measured on that measure")
    void aCriterionOnAMeasureThatIsTooSmallIsMeasuredOnIt() {
        FlawInstance tiny = finding("TEST_SMALL", "tiny");
        FlawInstance half = finding("TEST_SMALL", "halfOver");

        // The threshold is eight effective lines. The member of two effective
        // lines went three quarters below it and the member of eight effective
        // lines did not go below it at all.
        assertEquals(0.75, tiny.degree(), DELTA, "the degree of the tiny one");
        assertEquals(0.0, half.degree(), DELTA, "the degree of the one at the threshold");
        assertEquals(3.5, tiny.score(), DELTA, "the impact of the tiny one");
        assertEquals(2.0, half.score(), DELTA, "the impact of the one at the threshold");
    }

    @Test
    @DisplayName("a criterion that fires on a measure that grew too much is measured on that measure")
    void aCriterionOnAMeasureThatGrewTooMuchIsMeasuredOnIt() {
        FlawInstance finding = finding("TEST_MIXED", "aBitOver");

        // The rule holds a measure that grew too much and one that is too
        // small. The one that grew too much is the one the criterion is read
        // on: the member of twelve lines went a fifth past ten, and the six
        // effective lines of the member went a quarter below eight.
        assertEquals(0.2, finding.degree(), DELTA, "the degree of the finding");
        assertEquals(2.4, finding.score(), DELTA, "the impact of the finding");
    }

    @Test
    @DisplayName("an equality carries no degree")
    void anEqualityCarriesNoDegree() {
        FlawInstance finding = finding("TEST_EQUAL", "com.example.Sample");

        // A value that equals the threshold it was compared with is not past
        // it, so the impact is the score of the band and nothing more.
        assertEquals(0.0, finding.degree(), DELTA, "the degree of the equality");
        assertEquals(2.0, finding.score(), DELTA, "the impact of the equality");
    }

    @Test
    @DisplayName("the report shows the degree of the finding")
    void theReportShowsTheDegree() throws Exception {
        AnalysisResult result = new Analyzer(rules()).analyze(model());

        String json = new ReportWriter().toJson(result, new ReportFacts(null, null, null));
        JsonNode flaw = new ObjectMapper().readTree(json).get("flaws").get(0);
        assertTrue(flaw.has("degree"),
                "the report does not carry the degree of the finding: " + flaw);

        String page = new HtmlReportWriter("", DependencyGraph.Level.PACKAGE).toHtml(result);
        assertTrue(page.contains("Degree:"),
                "the page does not show the degree of the finding");
        assertTrue(page.contains("past the threshold of the comparison that decided it"),
                "the page does not say what the degree means");
    }

    // ---- the fixtures -------------------------------------------------------

    /** The finding of one rule on one entity. */
    private static FlawInstance finding(String flawId, String entity) {
        for (FlawInstance flaw : new Analyzer(rules()).analyze(model()).flaws()) {
            if (flaw.flawId().equals(flawId) && flaw.entityFqn().endsWith(entity)) {
                return flaw;
            }
        }
        throw new AssertionError("no finding of " + flawId + " on " + entity);
    }

    /**
     * Five rules that read the measures of the fixture.
     *
     * <p>The first one fires on the length of a member, the second on the
     * number of its effective lines, the third on both at once, the fourth on
     * the number of members of the type and the fifth is the first one with a
     * severity band on it.
     */
    private static List<Rule> rules() {
        String yaml = """
                rules:
                  - id: TEST_LONG
                    name: Long member
                    scope: METHOD
                    condition: "loc >= 10"
                    severity: MEDIUM
                    weight: 1.0
                    designProperties: [SIZE_COMPLEXITY]
                    advice: make it smaller
                  - id: TEST_SMALL
                    name: Small member
                    scope: METHOD
                    condition: "nloc <= 8"
                    severity: MEDIUM
                    weight: 1.0
                    designProperties: [SIZE_COMPLEXITY]
                    advice: make it bigger
                  - id: TEST_MIXED
                    name: Mixed member
                    scope: METHOD
                    condition: "loc >= 10 and nloc <= 8"
                    severity: MEDIUM
                    weight: 1.0
                    designProperties: [SIZE_COMPLEXITY]
                    advice: make it smaller
                  - id: TEST_EQUAL
                    name: Equal member
                    scope: TYPE
                    condition: "nom == 6"
                    severity: MEDIUM
                    weight: 1.0
                    designProperties: [SIZE_COMPLEXITY]
                    advice: look at it
                  - id: TEST_BAND
                    name: Banded member
                    scope: METHOD
                    condition: "loc >= 10"
                    severity: MEDIUM
                    severityBands:
                      - when: "loc >= 20"
                        severity: HIGH
                        score: 3.0
                    weight: 1.0
                    designProperties: [SIZE_COMPLEXITY]
                    advice: make it smaller
                """;
        return RuleLoader.load(new StringReader(yaml), Baseline.empty());
    }

    /**
     * A type with six members of different lengths.
     *
     * <p>The members hold ten, twelve, fifteen, twenty, a hundred and eight
     * lines, of which five, six, eight, ten, fifty and two carry code.
     */
    private static SystemModel model() {
        SystemModel model = new SystemModel("degree-fixture", "java",
                io.github.maijunsec.archanalyzer.core.frontend.CommentStyle.C_LIKE);
        PackageNode pkg = new PackageNode("com.example", "example",
                PackageNode.Kind.PACKAGE, null, "Sample.java", 1, 200);
        model.addPackage(pkg);
        TypeNode type = new TypeNode("com.example.Sample", "Sample",
                TypeKind.CLASS, false, pkg, "Sample.java", 1, 200);
        model.addType(type);
        pkg.addType(type);
        type.addMember(member(type, pkg, "atThreshold", 3, 12, 10, 5));
        type.addMember(member(type, pkg, "aBitOver", 14, 25, 12, 6));
        type.addMember(member(type, pkg, "halfOver", 27, 41, 15, 8));
        type.addMember(member(type, pkg, "twiceOver", 43, 62, 20, 10));
        type.addMember(member(type, pkg, "farOver", 64, 163, 100, 50));
        type.addMember(member(type, pkg, "tiny", 165, 172, 8, 2));
        return model;
    }

    /** One member of the fixture. */
    private static BehaviouralNode member(TypeNode type, PackageNode pkg, String name,
                                          int startLine, int endLine, int loc, int nloc) {
        return new BehaviouralNode("com.example.Sample." + name, name,
                type, pkg, "Sample.java", startLine, endLine, 1, loc, nloc,
                false, false, true);
    }
}
