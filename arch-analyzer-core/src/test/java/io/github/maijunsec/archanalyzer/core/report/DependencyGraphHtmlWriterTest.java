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

import io.github.maijunsec.archanalyzer.core.analysis.AnalysisResult;
import io.github.maijunsec.archanalyzer.core.analysis.Analyzer;
import io.github.maijunsec.archanalyzer.core.architecture.DependencyGraph;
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

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The dependency map of the tool.
 *
 * <p>The page is the answer to the question the list of edges cannot answer:
 * what does the dependency graph of this system look like. The tests pin
 * down that the drawing is there, that the nodes and the edges of the model
 * are in it, and that the page needs nothing from the network.
 */
class DependencyGraphHtmlWriterTest {

    @Test
    @DisplayName("the page holds the drawing of the graph")
    void thePageHoldsTheDrawing() {
        String page = page(model(), DependencyGraph.Level.PACKAGE);

        assertTrue(page.contains("<svg id=\"graph\""), "the page holds the drawing");
        assertTrue(page.contains("data-id=\"com.example.app\""),
                "the packages of the model are nodes of the drawing");
        assertTrue(page.contains("data-id=\"com.example.domain\""),
                "the packages of the model are nodes of the drawing");
        assertTrue(page.contains("data-from=\"com.example.domain\""),
                "the dependencies of the model are edges of the drawing");
        assertTrue(page.contains("data-to=\"com.example.app\""),
                "the dependencies of the model are edges of the drawing");
        assertTrue(page.contains("data-kinds=\"REFER\""),
                "the edge says which kind of dependency it is");
    }

    @Test
    @DisplayName("the page needs nothing from the network")
    void thePageNeedsNothingFromTheNetwork() {
        String page = page(model(), DependencyGraph.Level.PACKAGE);

        assertFalse(page.contains("<script src"), "no script is loaded");
        assertFalse(page.contains("<link "), "no style sheet is loaded");
        assertFalse(page.contains("<img "), "no picture is loaded");
        assertFalse(page.contains("cdn."), "nothing is loaded from a content network");
        assertTrue(page.contains("<style>"), "the style is in the page");
        assertTrue(page.contains("<script>"), "the script is in the page");
    }

    @Test
    @DisplayName("the page draws the nodes of a cycle apart")
    void thePageDrawsTheCyclesApart() {
        String page = page(cyclicModel(), DependencyGraph.Level.PACKAGE);

        assertTrue(page.contains("node-cycle"), "the nodes of a cycle are marked");
        assertTrue(page.contains("com.example.app → com.example.domain → com.example.infra"),
                "the cycle is listed as it was found: " + page.length());
        assertTrue(page.contains("The dependency graph has no cycle") == false,
                "the page does not say that there is no cycle");
    }

    @Test
    @DisplayName("the page says when there is no cycle")
    void thePageSaysWhenThereIsNoCycle() {
        String page = page(model(), DependencyGraph.Level.PACKAGE);

        assertTrue(page.contains("The dependency graph has no cycle"),
                "the page says that the dependency order is acyclic");
    }

    @Test
    @DisplayName("the page writes the graph out as a Mermaid diagram")
    void thePageWritesTheMermaidDiagram() {
        String page = page(model(), DependencyGraph.Level.PACKAGE);

        assertTrue(page.contains("graph LR"), "the export is a Mermaid diagram");
        assertTrue(page.contains("-->"), "the export holds the edges");
        assertTrue(page.contains("id=\"mermaid\""), "the export is on the page");
    }

    @Test
    @DisplayName("the page holds the hubs of the graph")
    void thePageHoldsTheHubs() {
        String page = page(model(), DependencyGraph.Level.PACKAGE);

        assertTrue(page.contains("<h2>Hubs</h2>"), "the page has a section for the hubs");
        assertTrue(page.contains("com.example.domain"), "the most coupled package is listed");
    }

    @Test
    @DisplayName("the map can be opened on one pair of packages")
    void theMapCanBeOpenedOnOnePair() {
        String page = page(model(), DependencyGraph.Level.PACKAGE);

        assertTrue(page.contains("id=\"focus\""),
                "the page has a place for the focus");
        assertTrue(page.contains("readFocus"),
                "the page reads the address it was opened with");
        assertTrue(page.contains("focusPair(focus)"),
                "the page focuses the pair it was opened for");
    }

    @Test
    @DisplayName("an empty model gives a page and not a crash")
    void anEmptyModelGivesAPage() {
        String page = page(new SystemModel("empty"), DependencyGraph.Level.PACKAGE);

        assertTrue(page.contains("<html"), "the page is a page");
        assertTrue(page.contains("</html>"), "the page is finished");
        assertTrue(page.contains("The graph has no nodes"), "the page says that it is empty");
    }

    /** The page of a model, at the given level. */
    private static String page(SystemModel model, DependencyGraph.Level level) {
        AnalysisResult result = new Analyzer(List.of()).analyze(model);
        return new DependencyGraphHtmlWriter().toHtml(result, level);
    }

    /** Two packages, one of them depending on the other. */
    private static SystemModel model() {
        SystemModel model = new SystemModel("map-fixture", "java", CommentStyle.C_LIKE);
        TypeNode app = type(model, "com.example.app", "App");
        TypeNode domain = type(model, "com.example.domain", "Domain");
        model.addRelation(new Relation(RelationKind.REFER, domain, app));
        return model;
    }

    /** The same two packages, but the dependency goes back as well. */
    private static SystemModel cyclicModel() {
        SystemModel model = new SystemModel("map-fixture", "java", CommentStyle.C_LIKE);
        TypeNode app = type(model, "com.example.app", "App");
        TypeNode domain = type(model, "com.example.domain", "Domain");
        TypeNode infra = type(model, "com.example.infra", "Infra");
        model.addRelation(new Relation(RelationKind.REFER, domain, app));
        model.addRelation(new Relation(RelationKind.CALL, infra, domain));
        model.addRelation(new Relation(RelationKind.REFER, app, infra));
        return model;
    }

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
