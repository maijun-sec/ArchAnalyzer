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
package io.github.maijunsec.archanalyzer.typescript;

import io.github.maijunsec.archanalyzer.core.frontend.ParseRequest;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;
/**
 * The package graph of the script dialects follows the imports.
 *
 * <p>An import is a dependency of the module that writes it on the module
 * it names, whether the body of the module calls a member of it or not. A
 * barrel that nobody uses holds no member of its own, so it states no
 * relation, and a package graph that follows the relations alone does not
 * see it: the imports are facts of their own, and the package graph
 * follows them.
 */
class TypeScriptPackageImportTest {

    private static final Path BARREL = Path.of("src", "test", "resources", "barrelimport");
    private static final Path BARREL_JS = Path.of("src", "test", "resources", "barrelimportjs");

    @Test
    @DisplayName("the package of a barrel depends on the package behind it")
    void thePackageOfABarrelDependsOnThePackageBehindIt() {
        SystemModel model = new TypeScriptFrontend().parse(ParseRequest.ofSources(List.of(BARREL)));

        assertTrue(model.packageByFqn("src.ui").orElseThrow()
                        .outgoingTargets().contains("src.domain"),
                "the package graph does not follow the import of the barrel");
    }

    @Test
    @DisplayName("the package of a CommonJS barrel depends on the package behind it")
    void thePackageOfACommonJsBarrelDependsOnThePackageBehindIt() {
        SystemModel model = new JavaScriptFrontend().parse(ParseRequest.ofSources(List.of(BARREL_JS)));

        assertTrue(model.packageByFqn("src.ui").orElseThrow()
                        .outgoingTargets().contains("src.domain"),
                "the package graph does not follow the require of the barrel");
    }
}