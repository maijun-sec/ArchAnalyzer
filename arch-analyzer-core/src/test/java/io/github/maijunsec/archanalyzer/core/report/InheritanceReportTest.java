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
import io.github.maijunsec.archanalyzer.core.inheritance.InheritanceFixture;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The inheritance in the report of the tool.
 *
 * <p>The inheritance is the fourth view of the same data, next to the
 * report, the dependency map and the city. The tests pin down that the page
 * holds the types with their numbers, that the report of the run points at
 * it, and that the page says when there is nothing to draw.
 */
class InheritanceReportTest {

    @Test
    @DisplayName("the page has the map")
    void thePageHasTheMap() {
        String page = page();

        assertTrue(page.contains("<h2>The inheritance map</h2>"), "the section is there");
        assertTrue(page.contains("id=\"map\""), "the section has a name of its own");
        assertTrue(page.contains("id=\"inheritance-svg\""), "the drawing is there");
        assertTrue(page.contains("<svg"), "the drawing is an svg");
    }

    @Test
    @DisplayName("the types carry their numbers")
    void theTypesCarryTheirNumbers() {
        String page = page();

        assertTrue(page.contains("data-id=\"com.example.core.Circle\""),
                "the circle is in the drawing");
        assertTrue(page.contains("data-depth=\"2\""),
                "the type carries the depth of the inheritance tree");
        assertTrue(page.contains("data-children=\"2\""),
                "the shape carries the number of the types that extend it");
        assertTrue(page.contains("data-promises=\"1\""),
                "the drawable carries the number of the types that keep its promise");
        assertTrue(page.contains("data-defects=\"2\""),
                "the shape carries the defects of its members");
    }

    @Test
    @DisplayName("the page tells an inheritance from a promise")
    void thePageTellsAnInheritanceFromAPromise() {
        String page = page();

        assertTrue(page.contains("class=\"edge extends\""), "the inheritance is drawn");
        assertTrue(page.contains("class=\"edge promise\""), "the promise is drawn");
        assertTrue(page.contains("a dashed line is a promise"),
                "the page says what the two kinds of line mean");
    }

    @Test
    @DisplayName("the page lists the types")
    void thePageListsTheTypes() {
        String page = page();

        assertTrue(page.contains("<h2>The types</h2>"), "the table is there");
        assertTrue(page.contains("com.example.core.Circle"), "the circle is listed");
        assertTrue(page.contains("com.example.core.Printable"), "the printable is listed");
        assertTrue(page.contains("<th class=\"num\">Promises</th>"),
                "the table names the promises of a contract");
    }

    @Test
    @DisplayName("the report of the run points at the inheritance")
    void theReportOfTheRunPointsAtTheInheritance() {
        String page = new HtmlReportWriter("", DependencyGraph.Level.PACKAGE,
                ReportFacts.empty(), "city.html", "inheritance.html")
                .toHtml(InheritanceFixture.clean());

        assertTrue(page.contains("Other views of this run"), "the report names the views");
        assertTrue(page.contains("href=\"inheritance.html\""), "the report links the map");
        assertTrue(page.contains(">the inheritance map</a>"), "the link is named");
    }

    @Test
    @DisplayName("the page says when there is nothing to draw")
    void thePageSaysWhenThereIsNothingToDraw() {
        String page = new InheritanceHtmlWriter().toHtml(
                new io.github.maijunsec.archanalyzer.core.analysis.Analyzer(List.of())
                        .analyze(new io.github.maijunsec.archanalyzer.core.model.SystemModel("empty")));

        assertTrue(page.contains("The model holds no inheritance to draw"),
                "the page says that there is nothing");
    }

    /** The page of the inheritance of the fixture. */
    private static String page() {
        return new InheritanceHtmlWriter().toHtml(InheritanceFixture.analysis());
    }
}
