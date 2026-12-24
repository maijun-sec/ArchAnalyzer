/*
 * Copyright (c) 2026 maijun
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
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
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * A relative import names a module of the root package.
 *
 * <p>The path of a package is the path of the directory it lives in, and the
 * root package is the root of the analysis: its path is empty. The frontend
 * climbed one package for every dot of the import, and the root package has
 * no package above it, so the path came out as nothing and the import named
 * no module at all.
 *
 * <p>A project that is a package of its own - the modules of the shop stand
 * next to the "__init__.py" of the shop - is written that way, and the calls
 * on the modules of the project were not counted at all.
 */
class PythonRootImportTest {

    private static final Path ROOT = Path.of("src", "test", "resources", "rootimport");

    private SystemModel model() {
        return new PythonFrontend().parse(ParseRequest.ofSources(List.of(ROOT)));
    }

    /** The member of the model that has the given qualified name. */
    private BehaviouralNode member(SystemModel model, String fqn) {
        for (PackageNode pkg : model.packages()) {
            for (BehaviouralNode candidate : pkg.members()) {
                if (candidate.fqn().equals(fqn)) {
                    return candidate;
                }
            }
        }
        throw new AssertionError("the model holds no member " + fqn);
    }

    @Test
    @DisplayName("the module of the root package is bound by a relative import")
    void theModuleOfTheRootPackageIsBoundByARelativeImport() {
        SystemModel model = model();

        // "from . import helper" names the module "helper" of the root
        // package, and "helper.build()" calls the function of it.
        BehaviouralNode make = member(model, "app::make(0)");
        assertEquals(Set.of("helper::build(0)"), make.calledMethods());
    }
}