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
import io.github.maijunsec.archanalyzer.core.model.PackageNode;
import io.github.maijunsec.archanalyzer.core.model.ReferenceKind;
import io.github.maijunsec.archanalyzer.core.model.Relation;
import io.github.maijunsec.archanalyzer.core.model.RelationKind;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A read of a name that the module level binds by an import was a gap.
 *
 * <p>The module level of Python binds a name by an assignment and by an
 * import. The model holds the assignments - the global variables of the
 * package - and the classes of the module, but not the bindings that the
 * imports make: {@code from . import inner as tool} binds the name
 * {@code tool}, and what it binds may be a module, a class, a name of the
 * standard library, or a compiled extension. The read of such a name was
 * counted as a gap in the model, and the model does not miss it: it holds
 * no member of the module under that name, because there is none.
 */
class PythonModuleImportTest {

    /** The sample: a module that binds a name by an import. */
    private static final Path SAMPLE = Path.of("src", "test", "resources", "modulealias");

    private SystemModel model() {
        return new PythonFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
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
    @DisplayName("the read of a name the module binds by an import is not a gap")
    void theReadOfANameTheModuleBindsByAnImportIsNotAGap() {
        SystemModel model = model();

        // "helper.tool" reads the name that the module binds by an import.
        // The model cannot say what the import binds, so the read is not
        // counted at all: it is not a gap in the model. The only name that
        // the model does not hold is the one that is absent.
        assertEquals(Set.of("absent"),
                model.unresolvedSamples().stream()
                        .filter(sample -> sample.kind() == ReferenceKind.FIELD)
                        .map(sample -> sample.symbol())
                        .collect(Collectors.toSet()),
                "unresolved: " + model.unresolvedSamples());
        assertEquals(1, model.referenceCounts(ReferenceKind.FIELD).total(),
                "the reads of an attribute: the name that is absent");
    }

    @Test
    @DisplayName("the read of a name the module does not hold is a gap")
    void theReadOfANameTheModuleDoesNotHoldIsAGap() {
        SystemModel model = model();

        // "helper.absent" reads a name that the module binds by nothing.
        // The model does not hold it, and that is a gap in the model.
        assertEquals(1, model.referenceCounts(ReferenceKind.FIELD).unresolved(),
                "unresolved: " + model.unresolvedSamples());
        assertEquals("absent", model.unresolvedSamples().get(0).symbol(),
                "the name that is missing");
    }

    @Test
    @DisplayName("the read of the global variable of the module is a read of global data")
    void theReadOfTheGlobalVariableOfTheModuleIsAReadOfGlobalData() {
        SystemModel model = model();

        // "helper.LIMIT" reads the global variable of the module, and the
        // name is bound by an assignment and not by an import: the read is
        // a read of global data.
        assertTrue(hasRelation(model, RelationKind.GLOBAL_ACCESS,
                        "data.app::read_global(0)", "data.helper::LIMIT"),
                "the read did not reach the global of the module");
        assertEquals(1, model.referenceCounts(ReferenceKind.GLOBAL).resolved(),
                "the reads of global data");
    }

    @Test
    @DisplayName("the package holds the members of every module of it")
    void thePackageHoldsTheMembersOfEveryModuleOfIt() {
        SystemModel model = model();

        // The package is the directory the modules live in, and it holds the
        // free functions and the globals of all of them: four functions and
        // one global.
        PackageNode data = model.packageByFqn("data").orElseThrow();
        assertEquals(4, data.members().size(),
                "the free functions of the package: " + data.members());
        assertEquals(1, data.fields().size(),
                "the globals of the package: " + data.fields());
    }
}
