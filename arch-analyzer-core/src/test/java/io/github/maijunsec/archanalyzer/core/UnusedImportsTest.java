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

package io.github.maijunsec.archanalyzer.core;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.github.maijunsec.archanalyzer.core.analysis.AnalysisResult;
import io.github.maijunsec.archanalyzer.core.analysis.Analyzer;
import io.github.maijunsec.archanalyzer.core.detection.Rule;
import io.github.maijunsec.archanalyzer.core.detection.RuleLoader;
import io.github.maijunsec.archanalyzer.core.metrics.MetricContext;
import io.github.maijunsec.archanalyzer.core.metrics.impl.ImportMetrics;
import io.github.maijunsec.archanalyzer.core.model.ModelExporter;
import io.github.maijunsec.archanalyzer.core.model.ModelImporter;
import io.github.maijunsec.archanalyzer.core.model.PackageNode;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeKind;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The imports that a file declares and never uses.
 *
 * <p>They are the "Unnecessary Coupling" of the inFusion catalogue: an import
 * claims a dependency that does not exist, it hides where a type comes from,
 * and it breaks when somebody moves the type.
 */
class UnusedImportsTest {

    private static final String FQN = "com.example.unused.Service";

    private SystemModel modelWithUnusedImports() {
        SystemModel model = new SystemModel("unused-imports");
        PackageNode pkg = new PackageNode("com.example.unused", "unused",
                PackageNode.Kind.PACKAGE, null, null, -1, -1);
        model.addPackage(pkg);
        TypeNode type = new TypeNode(FQN, "Service", TypeKind.CLASS, false, pkg,
                "Service.java", 1, 20);
        model.addType(type);
        type.addUnusedImport("Map");
        type.addUnusedImport("Set");
        return model;
    }

    @Test
    @DisplayName("the metric counts the imports that nothing uses")
    void theMetricCountsTheUnusedImports() {
        SystemModel model = modelWithUnusedImports();
        MetricContext context = new MetricContext(model);

        assertEquals(2, context.value(new ImportMetrics.UnusedImports(),
                model.typeByFqn(FQN).orElseThrow()));
    }

    @Test
    @DisplayName("a type without unused imports measures zero")
    void aTypeWithoutUnusedImportsMeasuresZero() {
        SystemModel model = modelWithUnusedImports();
        model.typeByFqn(FQN).orElseThrow().unusedImports().clear();

        assertEquals(0, new MetricContext(model).value(new ImportMetrics.UnusedImports(),
                model.typeByFqn(FQN).orElseThrow()));
    }

    @Test
    @DisplayName("the rule is fired for the type that has an unused import")
    void theRuleIsFired() throws IOException {
        List<Rule> rules = RuleLoader.loadResource("/rules/class-flaws.yml");
        AnalysisResult result = new Analyzer(rules).analyze(modelWithUnusedImports());

        assertTrue(result.flaws().stream()
                        .anyMatch(flaw -> flaw.flawId().equals("UNNECESSARY_COUPLING")),
                "the unused imports were not reported: "
                        + result.flaws().stream().map(f -> f.flawId()).toList());
    }

    @Test
    @DisplayName("the rule stays quiet when every import is used")
    void theRuleStaysQuietWhenEveryImportIsUsed() throws IOException {
        SystemModel model = modelWithUnusedImports();
        model.typeByFqn(FQN).orElseThrow().unusedImports().clear();

        List<Rule> rules = RuleLoader.loadResource("/rules/class-flaws.yml");
        AnalysisResult result = new Analyzer(rules).analyze(model);

        assertTrue(result.flaws().stream()
                        .noneMatch(flaw -> flaw.flawId().equals("UNNECESSARY_COUPLING")),
                "a type without unused imports must not be reported");
    }

    @Test
    @DisplayName("the contract carries the unused imports")
    void theContractCarriesTheUnusedImports(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("model.json");
        ModelExporter.write(modelWithUnusedImports(), file);

        SystemModel read = ModelImporter.read(file);

        assertEquals(List.of("Map", "Set"),
                read.typeByFqn(FQN).orElseThrow().unusedImports());
    }

    @Test
    @DisplayName("a model written before the imports were recorded is still read")
    void anOlderModelIsStillRead(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("model.json");
        ModelExporter.write(modelWithUnusedImports(), file);

        // A file of an earlier version does not state the imports at all.
        ObjectMapper mapper = new ObjectMapper();
        ObjectNode root = (ObjectNode) mapper.readTree(Files.readString(file));
        for (var type : root.withArray("types")) {
            ((ObjectNode) type).remove("unusedImports");
        }
        Path older = dir.resolve("older.json");
        mapper.writeValue(older.toFile(), root);

        SystemModel read = ModelImporter.read(older);

        assertEquals(List.of(),
                read.typeByFqn(FQN).orElseThrow().unusedImports(),
                "a model that says nothing about its imports has none");
    }
}
