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

package io.github.maijunsec.archanalyzer.core.report;

import io.github.maijunsec.archanalyzer.core.architecture.DependencyGraph;
import io.github.maijunsec.archanalyzer.core.city.City;
import io.github.maijunsec.archanalyzer.core.city.CityFixture;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The city in the report of the tool.
 *
 * <p>The city is the third view of the same data, next to the report and the
 * dependency map. The tests pin down that the page holds the districts and
 * the buildings with their numbers, that the report of the run points at it,
 * and that the page says when there is nothing to draw.
 */
class CityReportTest {

    @Test
    @DisplayName("the page has the city")
    void thePageHasTheCity() {
        String page = page(City.Level.PACKAGE);

        assertTrue(page.contains("<h2>The city</h2>"), "the section is there");
        assertTrue(page.contains("id=\"city\""), "the section has a name of its own");
        assertTrue(page.contains("id=\"city-svg\""), "the drawing is there");
        assertTrue(page.contains("<svg"), "the drawing is an svg");
    }

    @Test
    @DisplayName("the buildings carry their numbers")
    void theBuildingsCarryTheirNumbers() {
        String page = page(City.Level.PACKAGE);

        assertTrue(page.contains("data-id=\"com.example.alpha.Alpha\""),
                "the building of the alpha type is there");
        assertTrue(page.contains("data-height=\"10\""),
                "the building carries the height of its type");
        assertTrue(page.contains("data-defects=\"2\""),
                "the building carries the defects of its type");
        assertTrue(page.contains("data-district=\"alpha\""),
                "the building knows its district");
    }

    @Test
    @DisplayName("the page lists the districts")
    void thePageListsTheDistricts() {
        String page = page(City.Level.PACKAGE);

        assertTrue(page.contains("<h2>The districts</h2>"), "the table is there");
        assertTrue(page.contains("com.example.alpha"), "the alpha package is listed");
        assertTrue(page.contains("com.example.beta"), "the beta package is listed");
    }

    @Test
    @DisplayName("the report of the run points at the city")
    void theReportOfTheRunPointsAtTheCity() {
        String page = new HtmlReportWriter("", DependencyGraph.Level.PACKAGE,
                ReportFacts.empty(), "city.html").toHtml(CityFixture.clean());

        assertTrue(page.contains("Other views of this run"), "the report names the views");
        assertTrue(page.contains("href=\"city.html\""), "the report links the city");
        assertTrue(page.contains(">the city</a>"), "the link is named");
    }

    @Test
    @DisplayName("the page names the level it is drawn on")
    void thePageNamesTheLevelItIsDrawnOn() {
        assertTrue(page(City.Level.PACKAGE).contains("drawn on the package level"),
                "the package level is named");
        assertTrue(page(City.Level.TYPE).contains("drawn on the type level"),
                "the type level is named");
    }

    @Test
    @DisplayName("the page does not capture the pointer")
    void thePageDoesNotCaptureThePointer() {
        String page = page(City.Level.PACKAGE);

        // A captured pointer sends the click to the element that captured
        // it, and the click of a building would never arrive: the page would
        // show a picture that cannot be read.
        assertTrue(!page.contains("setPointerCapture"),
                "the page does not capture the pointer");
    }

    @Test
    @DisplayName("the page says when there is nothing to draw")
    void thePageSaysWhenThereIsNothingToDraw() {
        String page = new CityHtmlWriter().toHtml(
                new io.github.maijunsec.archanalyzer.core.analysis.Analyzer(java.util.List.of())
                        .analyze(new io.github.maijunsec.archanalyzer.core.model.SystemModel("empty")),
                City.Level.PACKAGE);

        assertTrue(page.contains("The model holds nothing to draw"),
                "the page says that there is nothing");
    }

    @Test
    @DisplayName("the page names the measures the channels are bound to")
    void thePageNamesTheMeasuresTheChannelsAreBoundTo() {
        String page = page(City.Level.PACKAGE);

        assertTrue(page.contains("<h2>The measures</h2>"), "the section is there");
        assertTrue(page.contains("data-height-measure=\"LOC\""),
                "the page names the measure of the height");
        assertTrue(page.contains("data-width-measure=\"members\""),
                "the page names the measure of the width");
        assertTrue(page.contains("data-colour-measure=\"defects\""),
                "the page names the measure of the colour");
        assertTrue(page.contains("<code>CYCLO</code>"),
                "the measures of the run are offered to the reader");
    }

    @Test
    @DisplayName("the buildings carry the numbers of the measures they are bound to")
    void theBuildingsCarryTheNumbersOfTheMeasuresTheyAreBoundTo() {
        String page = new CityHtmlWriter().toHtml(CityFixture.analysis(), City.Level.PACKAGE,
                new City.Channels("CYCLO", "members", "LOC", "LOC"));

        // The alpha type holds two methods of a complexity of one each, so
        // its building is two high, and its width is the two members it
        // holds.
        assertTrue(page.contains("data-kind=\"CLASS\" data-height=\"2\""),
                "the height of the building is the complexity of the type");
        assertTrue(page.contains("data-width=\"2\""),
                "the width of the building is the number of the members");
        assertTrue(page.contains("data-colour=\"10\""),
                "the colour of the building is the lines of code of the type");
    }

    @Test
    @DisplayName("the legend follows the measure of the colour")
    void theLegendFollowsTheMeasureOfTheColour() {
        assertTrue(page(City.Level.PACKAGE).contains("no defect"),
                "the legend counts the defects by default");

        String page = new CityHtmlWriter().toHtml(CityFixture.analysis(), City.Level.PACKAGE,
                new City.Channels("LOC", "members", "LOC", "LOC"));
        assertTrue(page.contains("the lowest quarter"),
                "the legend reads another measure in quarters");
        assertTrue(!page.contains("no defect"),
                "the legend does not count defects any more");
    }

    /** The page of the city of the fixture. */
    private static String page(City.Level level) {
        return new CityHtmlWriter().toHtml(CityFixture.analysis(), level);
    }
}
