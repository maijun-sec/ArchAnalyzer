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

import io.github.maijunsec.archanalyzer.core.analysis.AnalysisResult;
import io.github.maijunsec.archanalyzer.core.analysis.Analyzer;
import io.github.maijunsec.archanalyzer.core.detection.FlawInstance;
import io.github.maijunsec.archanalyzer.core.frontend.ParseRequest;
import io.github.maijunsec.archanalyzer.core.model.PackageNode;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The imports of the modules are the dependencies of the packages.
 *
 * <p>The other frontends build the graph of the packages from the imports
 * of the files. The Python frontend built it from the calls that resolve to
 * a type of the project, so that a module that imports another module and
 * calls a free function of it, or that names one of its types in a
 * signature, stated no dependency at all.
 */
class PythonImportDependenciesTest {

    private static final Path IMPORTS = Path.of("src", "test", "resources", "imports_graph");

    /** Two packages that import each other. */
    private static final Path CYCLE = Path.of("src", "test", "resources", "imports_cycle");

    private SystemModel model() {
        return new PythonFrontend().parse(ParseRequest.ofSources(List.of(IMPORTS)));
    }

    @Test
    @DisplayName("the import of a free function is a dependency of the package on the package of the module")
    void theImportOfAFunctionIsADependency() {
        SystemModel model = model();

        // "billing/invoice.py" imports the function "total" of
        // "shop/helpers.py" and calls it. The function belongs to no class,
        // so the call states no relation between two types: the import is
        // what states the dependency of the package.
        PackageNode billing = model.packageByFqn("billing").orElseThrow();
        assertEquals(Set.of("shop"), billing.outgoingTargets());
    }

    @Test
    @DisplayName("the import of a type that a signature names is a dependency of the package")
    void theImportOfATypeIsADependency() {
        SystemModel model = model();

        // "reports/summary.py" imports the type "Product" of
        // "shop/models.py" and names it in the signature of its function. It
        // calls nothing at all.
        PackageNode reports = model.packageByFqn("reports").orElseThrow();
        assertEquals(Set.of("shop"), reports.outgoingTargets());
    }

    @Test
    @DisplayName("the module of the root depends on the package it imports")
    void theRootDependsOnWhatItImports() {
        SystemModel model = model();

        // "app.py" imports the helper of the shop, and it imports the
        // standard library as well: only the first states a dependency.
        PackageNode root = model.packageByFqn("_root").orElseThrow();
        assertEquals(Set.of("shop"), root.outgoingTargets());
    }

    @Test
    @DisplayName("an import inside a package states no dependency of the package on itself")
    void anImportInsideAPackageStatesNoDependency() {
        SystemModel model = model();

        // "shop/pricing.py" imports the model of the shop with a relative
        // import: the package depends on nothing.
        PackageNode shop = model.packageByFqn("shop").orElseThrow();
        assertEquals(Set.of(), shop.outgoingTargets());
        assertEquals(Set.of("billing", "reports", "_root"), shop.incomingSources());
    }

    @Test
    @DisplayName("two packages that import each other make a cycle")
    void theImportsOfTwoPackagesMakeACycle() {
        PythonFrontend frontend = new PythonFrontend();
        SystemModel model = frontend.parse(ParseRequest.ofSources(List.of(CYCLE)));
        AnalysisResult result = new Analyzer(frontend.defaultRules()).analyze(model);

        // The service of the alpha imports the gateway of the beta and the
        // gateway of the beta imports the service of the alpha. The cycle of
        // the packages is an architecture defect, and it can only be seen
        // when the imports state the dependencies of the packages.
        FlawInstance cycle = result.flaws().stream()
                .filter(candidate -> candidate.flawId().equals("CYCLIC_DEPENDENCIES"))
                .findFirst().orElseThrow(() -> new AssertionError(
                        "the cycle between the two packages was not reported"));
        assertEquals(2, ((Number) cycle.evidence().get("cycleSize")).intValue());
    }
}
