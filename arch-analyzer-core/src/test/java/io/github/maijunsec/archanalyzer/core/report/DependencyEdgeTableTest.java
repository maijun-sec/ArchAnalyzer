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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The table of the dependencies in the report of the tool.
 *
 * <p>The model holds an edge for every pair of entities that knows about
 * each other, and a list of those edges is not a view of the architecture:
 * it runs into thousands of rows. The report therefore shows one row per
 * pair of packages, and every row points at the dependency map, where the
 * pair can be seen. The tests pin down that the table is the architecture
 * and not the model, that it says where every edge of the model is, and
 * that the links into the map are made.
 */
class DependencyEdgeTableTest {

    @Test
    @DisplayName("the table holds one row for every pair of packages")
    void theTableHoldsOneRowForEveryPairOfPackages() {
        String page = page(twoPackages(), "deps.html", DependencyGraph.Level.PACKAGE);

        assertEquals(1, count(page, "class=\"edge-row\""),
                "the three edges of the model are one pair of packages");
        assertTrue(page.contains("The model holds <strong>3</strong> dependency edges"),
                "the page says how many edges the model holds");
    }

    @Test
    @DisplayName("the table does not list every edge of the model")
    void theTableDoesNotListEveryEdgeOfTheModel() {
        String page = page(twoPackages(), "deps.html", DependencyGraph.Level.PACKAGE);

        assertFalse(page.contains("<th>Type</th><th>Source</th><th>Target</th>"),
                "the table of the model is gone");
        assertFalse(page.contains("<th>Source</th>"),
                "the table of the model is gone");
    }

    @Test
    @DisplayName("the page says where every edge of the model is")
    void thePageSaysWhereEveryEdgeIs() {
        String page = page(twoPackages(), "deps.html", DependencyGraph.Level.PACKAGE);

        assertTrue(page.contains("The JSON report carries every edge"),
                "the page says that the JSON report holds the edges");
        assertTrue(page.contains("Edges between packages"),
                "the table says what it holds");
    }

    @Test
    @DisplayName("every edge of the table points at the dependency map")
    void everyEdgePointsAtTheDependencyMap() {
        String page = page(twoPackages(), "deps.html", DependencyGraph.Level.PACKAGE);

        assertTrue(page.contains("href=\"deps.html#focus=com.example.domain~com.example.app\""),
                "the row points at the map, on the pair it names");
    }

    @Test
    @DisplayName("the row is not linked when the map is on another level")
    void theRowIsNotLinkedOnAnotherLevel() {
        String page = page(twoPackages(), "deps.html", DependencyGraph.Level.TYPE);

        assertFalse(page.contains("#focus="),
                "a package is not a node of a map of the types");
        assertTrue(page.contains("Edges between packages"),
                "the table is still there");
    }

    @Test
    @DisplayName("the table can be searched and filtered")
    void theTableCanBeSearchedAndFiltered() {
        String page = page(twoPackages(), "deps.html", DependencyGraph.Level.PACKAGE);

        assertTrue(page.contains("id=\"edge-search\""), "the table can be searched");
        assertTrue(page.contains("id=\"edge-kind-chips\""), "the table can be filtered");
        assertTrue(page.contains("id=\"edge-cycles\""), "the cycles can be left out");
        assertTrue(page.contains("data-kinds=\"ACCESS,CALL,REFER\""),
                "the row says which kinds it holds");
        assertTrue(page.contains("data-cycle=\"false\""),
                "the row says whether it closes a cycle");
        assertTrue(page.contains("id=\"edge-table\""), "the table has a name of its own");
        assertTrue(page.contains("data-kind=\"REFER\""),
                "the marks of a row say which kind they are");
        assertTrue(page.contains("kind-off"),
                "a kind that is filtered out is marked as such");
    }

    @Test
    @DisplayName("the kinds of the edge are named in the row")
    void theKindsOfTheEdgeAreNamed() {
        String page = page(twoPackages(), "deps.html", DependencyGraph.Level.PACKAGE);

        assertTrue(page.contains("kind-refer"), "the kinds of the edge are named");
        assertTrue(page.contains("REFER x1"), "the kinds say how many edges they hold");
    }

    @Test
    @DisplayName("the edges are sorted by the number of edges behind them")
    void theEdgesAreSortedByTheirWeight() {
        String page = page(twoPairs(), "deps.html", DependencyGraph.Level.PACKAGE);

        int heavy = page.indexOf("data-from=\"com.example.heavy\"");
        int light = page.indexOf("data-from=\"com.example.light\"");
        assertTrue(heavy >= 0 && light >= 0, "both pairs are in the table");
        assertTrue(heavy < light,
                "the pair that carries more edges of the model comes first");
    }

    @Test
    @DisplayName("the edge that closes a cycle is marked")
    void theEdgeThatClosesACycleIsMarked() {
        String page = page(cycle(), "deps.html", DependencyGraph.Level.PACKAGE);

        assertTrue(page.contains("data-cycle=\"true\""),
                "the edge that closes the cycle is marked");
        assertTrue(page.contains("<td>yes</td>"), "the reader sees the mark");
    }

    @Test
    @DisplayName("the edge that does not close a cycle is not marked")
    void theEdgeThatDoesNotCloseACycleIsNotMarked() {
        String page = page(twoPackages(), "deps.html", DependencyGraph.Level.PACKAGE);

        assertFalse(page.contains("data-cycle=\"true\""),
                "the edge of two packages that do not depend back does not close a cycle");
    }

    // ---- the fixtures -------------------------------------------------------

    /** The page of a model, with the link to a dependency map. */
    private static String page(SystemModel model,
                               String graphHref,
                               DependencyGraph.Level level) {
        AnalysisResult result = new Analyzer(List.of()).analyze(model);
        return new HtmlReportWriter(graphHref, level).toHtml(result);
    }

    /** How often a piece of text stands in the page. */
    private static int count(String page, String needle) {
        int found = 0;
        int at = page.indexOf(needle);
        while (at >= 0) {
            found++;
            at = page.indexOf(needle, at + needle.length());
        }
        return found;
    }

    /** Two packages, with three edges of the model between them. */
    private static SystemModel twoPackages() {
        SystemModel model = new SystemModel("edge-fixture", "java", CommentStyle.C_LIKE);
        TypeNode app = type(model, "com.example.app", "App");
        TypeNode domain = type(model, "com.example.domain", "Domain");
        model.addRelation(new Relation(RelationKind.REFER, domain, app));
        model.addRelation(new Relation(RelationKind.CALL, domain, app));
        model.addRelation(new Relation(RelationKind.ACCESS, domain, app));
        return model;
    }

    /** Two pairs of packages, one of them carrying three edges of the model. */
    private static SystemModel twoPairs() {
        SystemModel model = new SystemModel("edge-fixture", "java", CommentStyle.C_LIKE);
        TypeNode target = type(model, "com.example.target", "Target");
        TypeNode light = type(model, "com.example.light", "Light");
        TypeNode heavy = type(model, "com.example.heavy", "Heavy");
        model.addRelation(new Relation(RelationKind.REFER, light, target));
        model.addRelation(new Relation(RelationKind.REFER, heavy, target));
        model.addRelation(new Relation(RelationKind.CALL, heavy, target));
        model.addRelation(new Relation(RelationKind.ACCESS, heavy, target));
        return model;
    }

    /** Three packages that depend on each other, so they close a cycle. */
    private static SystemModel cycle() {
        SystemModel model = new SystemModel("edge-fixture", "java", CommentStyle.C_LIKE);
        TypeNode app = type(model, "com.example.app", "App");
        TypeNode domain = type(model, "com.example.domain", "Domain");
        TypeNode infra = type(model, "com.example.infra", "Infra");
        model.addRelation(new Relation(RelationKind.REFER, domain, app));
        model.addRelation(new Relation(RelationKind.CALL, infra, domain));
        model.addRelation(new Relation(RelationKind.REFER, app, infra));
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
