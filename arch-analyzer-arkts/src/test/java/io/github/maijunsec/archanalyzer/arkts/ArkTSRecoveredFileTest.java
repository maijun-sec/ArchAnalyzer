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
 * The tree of the user interface with the attributes in a chain.
 *
 * <p>The compiler of ArkTS that travels with this repository is older than
 * the declarative syntax of the interface of ArkUI: it reads the chain of
 * the attributes that follows the block of a node as a syntax error, and the
 * frontend used to leave the whole file out of the model - with every type,
 * every member and every reference of it.
 *
 * <p>A file whose diagnostics are all of that kind is read as far as the
 * compiler recovered it, and a file that holds a syntax error of another
 * kind is still left out of the model.
 */
class ArkTSRecoveredFileTest {

    private static final Path SAMPLE = Path.of("src", "test", "resources", "arkts-recovered");

    private SystemModel model() {
        return new ArkTSFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    @Test
    @DisplayName("the file with the chain of the attributes is in the model")
    void keepsTheRecoveredFile() {
        SystemModel model = model();

        // The panel of the tree is a type of the model, and so is the
        // widget that stands next to it.
        assertTrue(model.typeByFqn("ui.Panel").isPresent(),
                "the model holds no type ui.Panel: " + model.types());
        assertTrue(model.typeByFqn("ui.Widget").isPresent(),
                "the model holds no type ui.Widget: " + model.types());
        assertEquals(2, model.types().size(), "the types of the model");

        // The state of the panel is an attribute of it, and the method that
        // writes the tree is a member of it.
        var panel = model.typeByFqn("ui.Panel").orElseThrow();
        assertEquals(1, panel.fields().size(), "the attributes of the panel");
        assertTrue(panel.memberByFqn("ui.Panel.build(0)") != null,
                "the model holds no member ui.Panel.build(0)");
    }

    @Test
    @DisplayName("the tree of the interface is in the model")
    void keepsTheTree() {
        SystemModel model = model();

        // The builders of the tree are free functions of the package that
        // writes it, and the method of the panel calls them.
        PackageNode ui = model.packageByFqn("ui").orElseThrow();
        assertEquals(List.of("ui.Column(0)", "ui.Text(1)"),
                ui.members().stream().map(BehaviouralNode::fqn).sorted().toList());
        assertTrue(hasRelation(model, RelationKind.CALL, "ui.Panel.build(0)", "ui.Column(0)"),
                "the edge of the column of the tree");
        assertTrue(hasRelation(model, RelationKind.CALL, "ui.Panel.build(0)", "ui.Text(1)"),
                "the edge of the text of the tree");
    }

    @Test
    @DisplayName("a file with a syntax error of another kind is left out of the model")
    void leavesTheBrokenFileOut() {
        SystemModel model = model();

        // The error of the broken file is not the syntax of the interface,
        // so the compiler cannot recover that file.
        assertTrue(model.typeByFqn("ui.Broken").isEmpty(),
                "the model holds the broken file: " + model.types());
    }

    @Test
    @DisplayName("the references of the recovered file are resolved")
    void resolvesTheReferences() {
        SystemModel model = model();

        // The two calls of the tree and the one access of the widget are
        // references the model holds, and none of them is a gap.
        assertEquals(2, model.referenceCounts(ReferenceKind.CALL).total(),
                "the calls of the model");
        assertEquals(2, model.referenceCounts(ReferenceKind.CALL).resolved(),
                "the calls that were resolved");
        assertEquals(0, model.unresolvedReferences(), "the references that were not found");
        assertEquals(1.0, model.resolutionRatio(), 1e-9, "the share of the resolved references");
    }

    // ---- helpers -------------------------------------------------------------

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
