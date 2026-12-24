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
package io.github.maijunsec.archanalyzer.arkts;

import io.github.maijunsec.archanalyzer.core.frontend.ParseRequest;
import io.github.maijunsec.archanalyzer.core.model.BehaviouralNode;
import io.github.maijunsec.archanalyzer.core.model.PackageNode;
import io.github.maijunsec.archanalyzer.core.model.ReferenceKind;
import io.github.maijunsec.archanalyzer.core.model.RelationKind;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The builders of the user interface of ArkUI.
 *
 * <p>ArkUI writes the tree of an interface with the builders of the
 * framework: Column() { Text('x') } is a tree of two nodes. The framework
 * is not part of the project, so the compiler of ArkTS does not know the
 * names of the builders, and the frontend had no way of telling a builder
 * from a name that nobody declared: the calls of the builders were neither
 * edges of the model nor gaps of it, and the tree of the interface was
 * invisible.
 *
 * <p>The frontend knows the builders now. A call of a builder enters the
 * model as a call of a free function of the package that writes the tree,
 * for the package writes the tree and the tree is a part of its code. The
 * name of the project always wins over the name of the framework, and a
 * name that is not in the list of the builders is not a builder.
 */
class ArkTSBuilderTest {

    /** The sample that writes a tree with the builders. */
    private static final Path BUILDERS = Path.of("src", "test", "resources", "arkts-builders");

    /** The sample whose project declares the name of a builder itself. */
    private static final Path OWN = Path.of("src", "test", "resources", "arkts-builder-own");

    /** The sample whose own code carries the name of a builder. */
    private static final Path LOCAL = Path.of("src", "test", "resources", "arkts-builder-local");

    private SystemModel model(Path sample) {
        return new ArkTSFrontend().parse(ParseRequest.ofSources(List.of(sample)));
    }

    @Test
    @DisplayName("the builders of the tree enter the model")
    void theBuildersEnterTheModel() {
        SystemModel model = model(BUILDERS);

        // The tree is written by the package that holds it, so the builders
        // are free functions of that package. They have no lines of their
        // own: the framework writes them and not the project.
        assertEquals(List.of("ui.Button(1)", "ui.Column(0)", "ui.Row(0)", "ui.Text(1)"),
                packageMembers(model, "ui"));

        // The method that writes the tree calls the builders.
        assertEquals(4, member(model, "ui.Panel.build(0)").calledMethods().size(),
                "the calls of the build method");
        assertTrue(member(model, "ui.Panel.build(0)").calledMethods()
                .contains("ui.Column(0)"), "the column of the tree");
        assertTrue(member(model, "ui.Panel.build(0)").calledMethods()
                .contains("ui.Text(1)"), "the text of the tree");

        // And the edges of the model reach them.
        assertTrue(hasRelation(model, RelationKind.CALL, "ui.Panel.build(0)", "ui.Column(0)"),
                "the edge of the column");
        assertTrue(hasRelation(model, RelationKind.CALL, "ui.Panel.build(0)", "ui.Button(1)"),
                "the edge of the button");
    }

    @Test
    @DisplayName("the calls of the builders are counted and resolved")
    void theCallsOfTheBuildersAreCounted() {
        SystemModel model = model(BUILDERS);

        // The four calls of the tree are calls the model holds, so they
        // are counted and none of them is a gap.
        assertEquals(4, model.referenceCounts(ReferenceKind.CALL).total(),
                "the calls of the model");
        assertEquals(4, model.referenceCounts(ReferenceKind.CALL).resolved(),
                "the calls that were resolved");
        assertEquals(0, model.unresolvedReferences(), "the references that were not found");
        assertEquals(1.0, model.resolutionRatio(), 1e-9, "the share of the resolved references");
    }

    @Test
    @DisplayName("the name of the project wins over the name of the framework")
    void theProjectWinsOverTheFramework() {
        SystemModel model = model(OWN);

        // The project declares a function of that name itself, so the
        // call is a call of that function and the package holds no builder.
        assertEquals(List.of(), packageMembers(model, "ui"));
        assertEquals(List.of("domain.Text(1)"), packageMembers(model, "domain"));
        assertTrue(hasRelation(model, RelationKind.CALL, "ui.Panel.build(0)", "domain.Text(1)"),
                "the edge of the function of the project");
    }

    @Test
    @DisplayName("a name that the own code carries is not a builder")
    void aLocalNameIsNotABuilder() {
        SystemModel model = model(LOCAL);

        // The screen declares the name itself, so the call of it is a call
        // of the screen: only the column of the tree is a builder.
        assertEquals(List.of("ui.Column(0)"), packageMembers(model, "ui"));
        assertEquals(1, model.referenceCounts(ReferenceKind.CALL).total(),
                "the calls of the model");
        assertEquals(0, model.unresolvedReferences(), "the references that were not found");
    }

    // ---- helpers -------------------------------------------------------------

    /** The qualified names of the members of a package. */
    private static List<String> packageMembers(SystemModel model, String fqn) {
        PackageNode pkg = model.packageByFqn(fqn).orElseThrow();
        return pkg.members().stream().map(BehaviouralNode::fqn).sorted().toList();
    }

    /** The member of a type. */
    private static BehaviouralNode member(SystemModel model, String fqn) {
        for (var type : model.types()) {
            BehaviouralNode found = type.memberByFqn(fqn);
            if (found != null) {
                return found;
            }
        }
        throw new AssertionError("the model has no member " + fqn);
    }

    /** Whether the model holds an edge of a kind. */
    private static boolean hasRelation(SystemModel model, RelationKind kind,
                                       String source, String target) {
        for (var relation : model.relations()) {
            if (relation.kind() == kind
                    && relation.source().fqn().equals(source)
                    && relation.target().fqn().equals(target)) {
                return true;
            }
        }
        return false;
    }
}