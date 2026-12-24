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

package io.github.maijunsec.archanalyzer.go;

import io.github.maijunsec.archanalyzer.core.frontend.ParseRequest;
import io.github.maijunsec.archanalyzer.core.metrics.MetricCalculator;
import io.github.maijunsec.archanalyzer.core.metrics.MetricContext;
import io.github.maijunsec.archanalyzer.core.metrics.MetricRegistry;
import io.github.maijunsec.archanalyzer.core.model.ModelEntity;
import io.github.maijunsec.archanalyzer.core.model.PackageNode;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The imports of a file.
 *
 * <p>An import is a dependency between two packages, and it is often the
 * only one: a package may well import another one and name none of its
 * types. The package graph of a Go project is built from the imports.
 */
class GoImportTest {

    private static final Path IMPORTS = Path.of("src", "test", "resources", "imports");

    /** The measures of the model. */
    private static final MetricRegistry REGISTRY = io.github.maijunsec.archanalyzer.core.analysis.Analyzer.defaultMetrics();

    private SystemModel model() {
        return new GoFrontend().parse(ParseRequest.ofSources(List.of(IMPORTS)));
    }

    @Test
    @DisplayName("an import is a dependency between the two packages")
    void anImportIsAPackageDependency() {
        SystemModel model = model();
        PackageNode driver = model.packageByFqn("driver").orElseThrow();
        PackageNode config = model.packageByFqn("config").orElseThrow();
        // The driver names no type of the configuration, so the import is
        // the only trace of the dependency there is.
        assertTrue(driver.outgoingTargets().contains("config"),
                "the driver does not depend on the config it imports");
        assertTrue(config.incomingSources().contains("driver"),
                "the config does not know the driver that imports it");
    }

    @Test
    @DisplayName("the measures of the packages count the import")
    void theMeasuresCountTheImport() {
        SystemModel model = model();
        MetricContext context = new MetricContext(model);
        PackageNode driver = model.packageByFqn("driver").orElseThrow();
        PackageNode config = model.packageByFqn("config").orElseThrow();
        assertEquals(1, measure(context, "CE", driver), "the efferent coupling of the driver");
        // The shop reads the limit of the config and the driver imports it:
        // the config has two clients.
        assertEquals(2, measure(context, "CA", config), "the afferent coupling of the config");
    }

    /** The value of a measure of the model. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private int measure(MetricContext context, String id, ModelEntity entity) {
        MetricCalculator calculator = REGISTRY.find(id, entity);
        assertNotNull(calculator, "the measure " + id + " is not registered for this entity");
        Object value = context.value(calculator, entity);
        return value instanceof Number number ? number.intValue() : -1;
    }
}
