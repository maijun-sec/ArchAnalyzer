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
import io.github.maijunsec.archanalyzer.core.architecture.ArchitectureConfig;
import io.github.maijunsec.archanalyzer.core.architecture.DependencyGraph;
import io.github.maijunsec.archanalyzer.core.architecture.DesignTopology;
import io.github.maijunsec.archanalyzer.core.detection.Severity;
import io.github.maijunsec.archanalyzer.core.frontend.CommentStyle;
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
 * The design of the project in the report of the tool.
 *
 * <p>The design is the target architecture; the report is where the target
 * and the implementation are put side by side. The tests pin down that the
 * report carries the layers, that it says which dependency the design does
 * not allow, and that it says when the project declares nothing.
 */
class DesignReportTest {

    private static final String DOMAIN = "domain";
    private static final String INFRA = "infrastructure";

    @Test
    @DisplayName("the report has a section for the design")
    void theReportHasASectionForTheDesign() {
        String page = page();

        assertTrue(page.contains("<h2>Design</h2>"), "the section is there");
        assertTrue(page.contains("id=\"design\""), "the section has a name of its own");
        assertTrue(page.contains(DOMAIN), "the layer is named");
    }

    @Test
    @DisplayName("the report says which dependency the design does not allow")
    void theReportSaysWhichDependencyIsNotAllowed() {
        String page = page();

        assertTrue(page.contains("Dependencies between the layers"),
                "the dependencies of the layers are in a table of their own");
        assertTrue(page.contains("<td>no</td>"),
                "the dependency the design does not allow is marked");
        assertTrue(page.contains("<td>yes</td>"),
                "the dependency the design allows is marked as well");
    }

    @Test
    @DisplayName("the report says when the project declares no design")
    void theReportSaysWhenTheProjectDeclaresNoDesign() {
        AnalysisResult result = new Analyzer(List.of()).analyze(model());
        String page = new HtmlReportWriter("", DependencyGraph.Level.PACKAGE)
                .toHtml(result);

        assertTrue(page.contains("The project declares no design"),
                "the report says that there is no design to compare with");
    }

    @Test
    @DisplayName("the report says what the design does not cover")
    void theReportSaysWhatTheDesignDoesNotCover() {
        String page = page();

        assertTrue(page.contains("belong to no layer of the design"),
                "the packages that belong to no layer are counted");
    }

    @Test
    @DisplayName("the JSON report carries the design")
    void theJsonReportCarriesTheDesign() throws Exception {
        AnalysisResult result = new Analyzer(List.of()).analyze(model());
        String json = new ReportWriter().toJson(result, null, design());

        JsonNode root = new ObjectMapper().readTree(json);
        JsonNode design = root.get("design");
        assertEquals(2, design.get("layers").size(), "both layers are in the report");
        assertEquals(DOMAIN, design.get("layers").get(0).get("name").asText(),
                "the layer is named");
        assertEquals(2, design.get("dependencies").size(),
                "the dependencies between the layers are carried");
        assertTrue(design.get("dependencies").get(0).get("allowed").asBoolean(),
                "the dependency the design allows is carried as allowed");
        assertEquals(1, design.get("violations").size(),
                "the dependency the design does not allow is carried as a violation");
        assertEquals("com.example.shared",
                design.get("outsidePackages").get(0).asText(),
                "the package that belongs to no layer is carried");
    }

    // ---- the fixtures -------------------------------------------------------

    /** The page of the report of the declared design. */
    private static String page() {
        AnalysisResult result = new Analyzer(List.of()).analyze(model());
        return new HtmlReportWriter("", DependencyGraph.Level.PACKAGE, null, design())
                .toHtml(result);
    }

    /** The design of the two layers. */
    private static DesignTopology design() {
        return DesignTopology.of(model(), new ArchitectureConfig.Design(true,
                Severity.HIGH, 3.0,
                List.of(
                        new ArchitectureConfig.Layer(DOMAIN, List.of("com.example.domain")),
                        new ArchitectureConfig.Layer(INFRA, List.of("com.example.infra"))),
                List.of(new ArchitectureConfig.Allowed(INFRA, DOMAIN))));
    }

    /** Three packages, of which two are layers of the design. */
    private static SystemModel model() {
        SystemModel model = new SystemModel("design-fixture", "java", CommentStyle.C_LIKE);
        TypeNode domain = type(model, "com.example.domain", "Domain");
        TypeNode infra = type(model, "com.example.infra", "Infra");
        type(model, "com.example.shared", "Shared");
        model.addRelation(new Relation(RelationKind.CALL, infra, domain));
        model.addRelation(new Relation(RelationKind.REFER, domain, infra));
        return model;
    }

    /** A type in a package of its own. */
    private static TypeNode type(SystemModel model, String fqn, String name) {
        PackageNode pkg = new PackageNode(fqn, fqn.substring(fqn.lastIndexOf('.') + 1),
                PackageNode.Kind.PACKAGE, null, fqn + "/" + name + ".java", 1, 40);
        model.addPackage(pkg);
        TypeNode type = new TypeNode(fqn + "." + name, name, TypeKind.CLASS,
                false, pkg, pkg.sourceFile(), 1, 40);
        type.addMember(new BehaviouralNode(fqn + "." + name + ".run", "run",
                type, pkg, pkg.sourceFile(), 3, 5, 1, 3, 3, false, false, true));
        model.addType(type);
        pkg.addType(type);
        return type;
    }
}
