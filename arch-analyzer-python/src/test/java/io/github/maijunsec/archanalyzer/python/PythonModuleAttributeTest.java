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
package io.github.maijunsec.archanalyzer.python;

import io.github.maijunsec.archanalyzer.core.frontend.ParseRequest;
import io.github.maijunsec.archanalyzer.core.model.BehaviouralNode;
import io.github.maijunsec.archanalyzer.core.model.PackageNode;
import io.github.maijunsec.archanalyzer.core.model.ReferenceKind;
import io.github.maijunsec.archanalyzer.core.model.Relation;
import io.github.maijunsec.archanalyzer.core.model.RelationKind;
import io.github.maijunsec.archanalyzer.core.model.StructuralNode;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A read of a member of a module was a gap in the model.
 *
 * <p>The receiver of the read named a module of the project. The model holds
 * the global variables and the classes of that module, but the read was
 * looked up among the fields of a type, and the frontend knew no type: the
 * read was a gap in the model, and a gap that the model does not have.
 *
 * <p>A read of a global variable of a module is a read of global data, and a
 * read of a class of it is a reference to that type. The model holds both, so
 * neither is a gap any more.
 */
class PythonModuleAttributeTest {

    /** The sample: a module that holds a global and a class. */
    private static final Path SAMPLE = Path.of("src", "test", "resources", "moduleattr");

    private SystemModel model() {
        return new PythonFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    /** The global variable of the model that has the given qualified name. */
    private StructuralNode global(SystemModel model, String fqn) {
        for (PackageNode pkg : model.packages()) {
            for (StructuralNode candidate : pkg.fields()) {
                if (candidate.fqn().equals(fqn)) {
                    return candidate;
                }
            }
        }
        throw new AssertionError("the model holds no global " + fqn);
    }

    /** Whether the model holds the relation between the two members. */
    private boolean hasRelation(SystemModel model, RelationKind kind, String from, String to) {
        for (Relation relation : model.relations()) {
            if (relation.kind() == kind
                    && relation.source().fqn().equals(from)
                    && relation.target().fqn().equals(to)) {
                return true;
            }
        }
        return false;
    }

    @Test
    @DisplayName("the read of a member of a module is not a gap in the model")
    void theReadOfAMemberOfAModuleIsNotAGap() {
        SystemModel model = model();

        // "helper.LIMIT" and "helper.Widget" read a member of the module
        // "helper". The model holds the global variable and the class of it,
        // so neither read is a gap.
        assertEquals(0, model.referenceCounts(ReferenceKind.FIELD).unresolved(),
                "unresolved: " + model.unresolvedSamples());
        assertEquals(0, model.unresolvedReferences(),
                "unresolved: " + model.unresolvedSamples());
        assertEquals(1.0, model.resolutionRatio(), 1e-9);
    }

    @Test
    @DisplayName("the read of the global variable of a module is a read of global data")
    void theReadOfTheGlobalVariableOfAModuleIsAReadOfGlobalData() {
        SystemModel model = model();

        // "helper.LIMIT" reads the global variable of the module "helper".
        // The read is a read of global data, and the model draws the edge
        // that says so.
        assertTrue(hasRelation(model, RelationKind.GLOBAL_ACCESS,
                        "data.app::read_global(0)", "data.helper::LIMIT"),
                "the read did not reach the global of the module");
        assertEquals(1, model.referenceCounts(ReferenceKind.GLOBAL).resolved(),
                "the reads of global data");
        assertEquals(0, model.referenceCounts(ReferenceKind.GLOBAL).unresolved());
    }

    @Test
    @DisplayName("the read of the class of a module is a reference to that type")
    void theReadOfTheClassOfAModuleIsAReferenceToThatType() {
        SystemModel model = model();

        // "helper.Widget" reads the class of the module "helper". The read
        // is a dependency on that type, and the model draws the edge that
        // says so.
        assertTrue(hasRelation(model, RelationKind.REFER,
                        "data.app::read_class(1)", "data.Widget"),
                "the read did not reach the class of the module");
        assertEquals(1, model.referenceCounts(ReferenceKind.TYPE).resolved(),
                "the references to a type");
        assertEquals(0, model.referenceCounts(ReferenceKind.TYPE).unresolved());
    }

    @Test
    @DisplayName("the model holds the global variable and the class of the module")
    void theModelHoldsTheGlobalVariableAndTheClassOfTheModule() {
        SystemModel model = model();

        // The global variable of the module carries the path of the module
        // in its name, and the class of it carries the name of the package.
        global(model, "data.helper::LIMIT");
        assertTrue(model.typeByFqn("data.Widget").isPresent(),
                "the model holds no class data.Widget");
    }
}
