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

package io.github.maijunsec.archanalyzer.core.insight;

import io.github.maijunsec.archanalyzer.core.analysis.AnalysisResult;
import io.github.maijunsec.archanalyzer.core.analysis.Analyzer;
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
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The questions a team can ask about the analysis.
 *
 * <p>The rules of the tool decide which defects are reported; a query is for
 * the questions nobody thought of in advance. The tests pin down that the
 * question is read, that it is answered over the edges and the entities, and
 * that a question about something that does not exist is refused instead of
 * answered with nothing.
 */
class InsightQueryTest {

    @Test
    @DisplayName("the query is read")
    void theQueryIsRead() {
        InsightQuery query = InsightQueryParser.parse("edge kind == CALL");

        assertEquals(InsightQuery.Subject.EDGE, query.subject(), "the subject is read");
        assertEquals(1, query.conditions().size(), "the query holds one condition");
        assertTrue(query.source().contains("kind == CALL"), "the question is kept");
    }

    @Test
    @DisplayName("the query reads the boolean operators")
    void theQueryReadsTheBooleanOperators() {
        InsightQuery query = InsightQueryParser.parse(
                "edge kind == CALL and not to_package == com.example.data or from_package =~ /app/");

        assertEquals(1, query.conditions().size(),
                "the question holds one tree of conditions");
        assertTrue(query.conditions().get(0) instanceof InsightQuery.Condition.Logical,
                "the conditions are joined");
        InsightQuery.Condition.Logical joined =
                (InsightQuery.Condition.Logical) query.conditions().get(0);
        assertEquals("or", joined.operator(),
                "and binds tighter than or: " + joined.operator());
    }

    @Test
    @DisplayName("a query without a subject is refused")
    void aQueryWithoutASubjectIsRefused() {
        IllegalArgumentException refused = assertThrows(IllegalArgumentException.class,
                () -> InsightQueryParser.parse("kind == CALL"));

        assertTrue(refused.getMessage().contains("edge"),
                "the message says what a query starts with: " + refused.getMessage());
    }

    @Test
    @DisplayName("a query with an illegal character is refused")
    void aQueryWithAnIllegalCharacterIsRefused() {
        IllegalArgumentException refused = assertThrows(IllegalArgumentException.class,
                () -> InsightQueryParser.parse("edge kind == CALL &"));

        assertTrue(refused.getMessage().contains("&"),
                "the message names the character: " + refused.getMessage());
    }

    @Test
    @DisplayName("the query answers which edges are of one kind")
    void theQueryAnswersWhichEdgesAreOfOneKind() {
        InsightResult answer = run("edge kind == CALL");

        assertEquals(1, answer.count(), "the model holds one call");
        assertEquals("com.example.domain.Domain", answer.rows().get(0).get("from"));
        assertEquals("com.example.app.App", answer.rows().get(0).get("to"));
        assertEquals("CALL", answer.rows().get(0).get("kind"));
    }

    @Test
    @DisplayName("the query answers which package an edge goes to")
    void theQueryAnswersWhichPackageAnEdgeGoesTo() {
        InsightResult answer = run("edge to_package == com.example.data");

        assertEquals(1, answer.count(), "one edge reaches the data package");
        assertEquals("com.example.data.Data", answer.rows().get(0).get("to"));
    }

    @Test
    @DisplayName("the query matches a pattern")
    void theQueryMatchesAPattern() {
        InsightResult answer = run("edge from_package =~ /domain/");

        assertEquals(2, answer.count(), "two edges leave the domain package");
    }

    @Test
    @DisplayName("the query answers which entities are of one kind")
    void theQueryAnswersWhichEntitiesAreOfOneKind() {
        InsightResult answer = run("entity kind == METHOD and CYCLO > 0");

        assertEquals(3, answer.count(), "the model holds three methods");
        for (var row : answer.rows()) {
            assertEquals("METHOD", row.get("kind"), "every row is a method");
            assertTrue(row.containsKey("CYCLO"), "the measure is shown: " + row);
        }
    }

    @Test
    @DisplayName("the query answers with nothing when nothing matches")
    void theQueryAnswersWithNothingWhenNothingMatches() {
        InsightResult answer = run("edge kind == INHERIT");

        assertEquals(0, answer.count(), "the model holds no inheritance");
    }

    @Test
    @DisplayName("a question about a field nobody has is refused")
    void aQuestionAboutAFieldNobodyHasIsRefused() {
        IllegalArgumentException refused = assertThrows(IllegalArgumentException.class,
                () -> run("edge colour == red"));

        assertTrue(refused.getMessage().contains("unknown field"),
                "the message says what is wrong: " + refused.getMessage());
        assertTrue(refused.getMessage().contains("kind"),
                "the message names the fields that do exist: " + refused.getMessage());
    }

    @Test
    @DisplayName("a question about a measure nobody computed is refused")
    void aQuestionAboutAMeasureNobodyComputedIsRefused() {
        IllegalArgumentException refused = assertThrows(IllegalArgumentException.class,
                () -> run("entity NOSUCHMEASURE > 1"));

        assertTrue(refused.getMessage().contains("unknown field"),
                "the message says what is wrong: " + refused.getMessage());
    }

    // ---- the fixtures -------------------------------------------------------

    /** The answer of a question about the fixture. */
    private static InsightResult run(String question) {
        AnalysisResult result = new Analyzer(List.of()).analyze(model());
        return InsightQueryEngine.run(result, InsightQueryParser.parse(question));
    }

    /** Three packages with three edges between them. */
    private static SystemModel model() {
        SystemModel model = new SystemModel("insight-fixture", "java", CommentStyle.C_LIKE);
        TypeNode app = type(model, "com.example.app", "App");
        TypeNode domain = type(model, "com.example.domain", "Domain");
        TypeNode data = type(model, "com.example.data", "Data");
        model.addRelation(new Relation(RelationKind.REFER, domain, app));
        model.addRelation(new Relation(RelationKind.CALL, domain, app));
        model.addRelation(new Relation(RelationKind.ACCESS, app, data));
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
