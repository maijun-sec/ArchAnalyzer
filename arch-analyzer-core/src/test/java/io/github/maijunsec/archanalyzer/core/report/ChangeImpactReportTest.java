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

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.maijunsec.archanalyzer.core.analysis.AnalysisResult;
import io.github.maijunsec.archanalyzer.core.analysis.Analyzer;
import io.github.maijunsec.archanalyzer.core.architecture.DependencyGraph;
import io.github.maijunsec.archanalyzer.core.frontend.CommentStyle;
import io.github.maijunsec.archanalyzer.core.impact.ChangeImpact;
import io.github.maijunsec.archanalyzer.core.model.BehaviouralNode;
import io.github.maijunsec.archanalyzer.core.model.PackageNode;
import io.github.maijunsec.archanalyzer.core.model.Relation;
import io.github.maijunsec.archanalyzer.core.model.RelationKind;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeKind;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The reach of a change in the report of the tool.
 *
 * <p>The impact is what a team uses to choose the tests of a change, so it
 * has to be in the report with the distance of every entity it reaches. The
 * tests pin down that the report carries it, and that it says when the run
 * did not ask about a change.
 */
class ChangeImpactReportTest {

    @Test
    @DisplayName("the report has a section for the change impact")
    void theReportHasASectionForTheChangeImpact() {
        String page = page(impact());

        assertTrue(page.contains("<h2>Change impact</h2>"), "the section is there");
        assertTrue(page.contains("id=\"impact\""), "the section has a name of its own");
        assertTrue(page.contains("The change touched <strong>1</strong> files"),
                "the page says how many files the change touched");
        assertTrue(page.contains("com.example.beta.Beta"),
                "the entity the change reaches is named");
        assertTrue(page.contains("<td class=\"num\">1</td>"),
                "the distance of the entity is shown");
    }

    @Test
    @DisplayName("the report says when the run did not ask about a change")
    void theReportSaysWhenTheRunDidNotAsk() {
        AnalysisResult result = new Analyzer(List.of()).analyze(model());
        String page = new HtmlReportWriter("", DependencyGraph.Level.PACKAGE)
                .toHtml(result);

        assertTrue(page.contains("The run did not ask for the impact of a change"),
                "the report says that there was no question");
    }

    @Test
    @DisplayName("the JSON report carries the change impact")
    void theJsonReportCarriesTheChangeImpact() throws Exception {
        AnalysisResult result = new Analyzer(List.of()).analyze(model());
        String json = new ReportWriter().toJson(result,
                new ReportFacts(null, null, impact()));

        JsonNode root = new ObjectMapper().readTree(json);
        JsonNode impact = root.get("changeImpact");
        assertEquals("alpha/Alpha.java",
                impact.get("changedFiles").get(0).asText(), "the file is carried");
        assertEquals(1, impact.get("impacted").size(), "the reached entity is carried");
        assertEquals("com.example.beta.Beta",
                impact.get("impacted").get(0).get("entity").asText(),
                "the entity is carried");
        assertEquals(1, impact.get("impacted").get(0).get("distance").asInt(),
                "the distance is carried");
        assertEquals(2, impact.get("packages").asInt(), "the packages are counted");
    }

    // ---- the fixtures -------------------------------------------------------

    /** The page of the report of an impact. */
    private static String page(ChangeImpact impact) {
        AnalysisResult result = new Analyzer(List.of()).analyze(model());
        return new HtmlReportWriter("", DependencyGraph.Level.PACKAGE,
                new ReportFacts(null, null, impact)).toHtml(result);
    }

    /** The reach of a change of the file of the alpha type. */
    private static ChangeImpact impact() {
        return ChangeImpact.of(model(), List.of("alpha/Alpha.java"));
    }

    /** Two types: the beta type uses the alpha type. */
    private static SystemModel model() {
        SystemModel model = new SystemModel("impact-fixture", "java", CommentStyle.C_LIKE);
        TypeNode alpha = type(model, "com.example.alpha", "Alpha", "alpha/Alpha.java");
        TypeNode beta = type(model, "com.example.beta", "Beta", "beta/Beta.java");
        model.addRelation(new Relation(RelationKind.REFER, beta, alpha));
        return model;
    }

    /** A type in a package of its own, in the given file. */
    private static TypeNode type(SystemModel model, String fqn, String name, String file) {
        PackageNode pkg = new PackageNode(fqn, fqn.substring(fqn.lastIndexOf('.') + 1),
                PackageNode.Kind.PACKAGE, null, file, 1, 40);
        model.addPackage(pkg);
        TypeNode type = new TypeNode(fqn + "." + name, name, TypeKind.CLASS,
                false, pkg, file, 1, 40);
        type.addMember(new BehaviouralNode(fqn + "." + name + ".run", "run",
                type, pkg, file, 3, 5, 1, 3, 3, false, false, true));
        model.addType(type);
        pkg.addType(type);
        return type;
    }
}
