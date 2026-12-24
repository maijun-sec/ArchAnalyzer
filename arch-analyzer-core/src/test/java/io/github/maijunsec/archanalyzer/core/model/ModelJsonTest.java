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

package io.github.maijunsec.archanalyzer.core.model;

import io.github.maijunsec.archanalyzer.core.analysis.AnalysisResult;
import io.github.maijunsec.archanalyzer.core.analysis.Analyzer;
import io.github.maijunsec.archanalyzer.core.architecture.ArchitectureConfig;
import io.github.maijunsec.archanalyzer.core.detection.FlawInstance;
import io.github.maijunsec.archanalyzer.core.detection.Rule;
import io.github.maijunsec.archanalyzer.core.detection.RuleLoader;
import io.github.maijunsec.archanalyzer.core.frontend.CommentStyle;
import io.github.maijunsec.archanalyzer.core.quality.QualityModel;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests for the language-neutral form of the model.
 *
 * <p>The contract is what lets a frontend be written in any language: it
 * writes the model as JSON, the core reads it, and every layer above works
 * the same. These tests hold the two ends of it together.
 */
class ModelJsonTest {

    private static final String MODEL = """
            {
              "version": 1,
              "name": "sample",
              "language": "sample",
              "commentStyle": "C_LIKE",
              "packages": [
                {"fqn": "com.example.app", "simpleName": "app", "kind": "PACKAGE",
                 "parent": null, "sourceFile": "", "startLine": 0, "endLine": 0},
                {"fqn": "com.example.data", "simpleName": "data", "kind": "PACKAGE",
                 "parent": null, "sourceFile": "", "startLine": 0, "endLine": 0}
              ],
              "types": [
                {
                  "fqn": "com.example.app.Processor",
                  "simpleName": "Processor",
                  "kind": "CLASS",
                  "isAbstract": false,
                  "packageFqn": "com.example.app",
                  "sourceFile": "Processor.java",
                  "startLine": 1,
                  "endLine": 200,
                  "supertypes": [],
                  "attributes": [
                    {"fqn": "com.example.app.Processor.state", "simpleName": "state",
                     "ownerFqn": "com.example.app.Processor", "packageFqn": "com.example.app",
                     "sourceFile": "Processor.java", "startLine": 10, "endLine": 10,
                     "isStatic": false, "typeFqn": "java.lang.String", "accessors": []}
                  ],
                  "members": [
                    {
                      "fqn": "com.example.app.Processor.run(6)",
                      "simpleName": "run",
                      "ownerFqn": "com.example.app.Processor",
                      "packageFqn": "com.example.app",
                      "sourceFile": "Processor.java",
                      "startLine": 20, "endLine": 160,
                      "complexity": 3, "loc": 120, "nloc": 90, "maxNesting": 2,
                      "isConstructor": false, "isStatic": false, "isPublic": true,
                      "isAccessor": false,
                      "parameterTypes": ["int", "int", "int", "int", "int", "int"],
                      "dataAccesses": [
                        {"provider": "com.example.data.Order", "attribute": "total", "viaAccessor": false},
                        {"provider": "com.example.app.Processor", "attribute": "state", "viaAccessor": false}
                      ],
                      "calledMethods": ["com.example.app.Processor.help(0)"],
                      "calledTypes": ["com.example.app.Processor"],
                      "referencedTypes": ["com.example.data.Order"],
                      "callChains": [],
                      "sourceLineHashes": ["h1", "h2"]
                    },
                    {
                      "fqn": "com.example.app.Processor.help(0)",
                      "simpleName": "help",
                      "ownerFqn": "com.example.app.Processor",
                      "packageFqn": "com.example.app",
                      "sourceFile": "Processor.java",
                      "startLine": 170, "endLine": 180,
                      "complexity": 1, "loc": 8, "nloc": 6, "maxNesting": 0,
                      "isConstructor": false, "isStatic": false, "isPublic": true,
                      "isAccessor": false,
                      "parameterTypes": [],
                      "dataAccesses": [],
                      "calledMethods": [],
                      "calledTypes": [],
                      "referencedTypes": [],
                      "callChains": [],
                      "sourceLineHashes": ["h3"]
                    }
                  ]
                },
                {
                  "fqn": "com.example.data.Order",
                  "simpleName": "Order",
                  "kind": "CLASS",
                  "isAbstract": false,
                  "packageFqn": "com.example.data",
                  "sourceFile": "Order.java",
                  "startLine": 1,
                  "endLine": 60,
                  "supertypes": [],
                  "attributes": [
                    {"fqn": "com.example.data.Order.total", "simpleName": "total",
                     "ownerFqn": "com.example.data.Order", "packageFqn": "com.example.data",
                     "sourceFile": "Order.java", "startLine": 5, "endLine": 5,
                     "isStatic": false, "typeFqn": "double", "accessors": []}
                  ],
                  "members": []
                }
              ],
              "relations": [
                {"kind": "ACCESS", "from": "com.example.app.Processor.run(6)", "to": "com.example.data.Order.total"},
                {"kind": "CALL", "from": "com.example.app.Processor.run(6)", "to": "com.example.app.Processor.help(0)"},
                {"kind": "REFER", "from": "com.example.app.Processor.run(6)", "to": "com.example.data.Order"}
              ],
              "references": {"total": 12, "unresolved": 1}
            }
            """;

    private static SystemModel model() throws IOException {
        Path file = Files.createTempFile("archanalyzer-model-", ".json");
        Files.writeString(file, MODEL, StandardCharsets.UTF_8);
        return ModelImporter.read(file);
    }

    private static AnalysisResult analyse(SystemModel model) throws IOException {
        List<Rule> rules = new ArrayList<>();
        rules.addAll(RuleLoader.loadResource("/rules/class-flaws.yml"));
        rules.addAll(RuleLoader.loadResource("/rules/method-flaws.yml"));
        rules.addAll(RuleLoader.loadResource("/rules/package-flaws.yml"));
        return new Analyzer(rules, QualityModel.defaults(),
                Analyzer.defaultMetrics(), ArchitectureConfig.defaults()).analyze(model);
    }

    @Test
    @DisplayName("a model written in the language-neutral form is read")
    void theModelIsRead() throws IOException {
        SystemModel model = model();

        assertEquals(2, model.types().size());
        assertEquals(2, model.packages().size());
        assertEquals(3, model.relations().size());
        assertEquals(12, model.totalReferences());
        assertEquals(1, model.unresolvedReferences());

        TypeNode processor = model.typeByFqn("com.example.app.Processor").orElseThrow();
        assertEquals(TypeKind.CLASS, processor.kind());
        assertEquals(2, processor.members().size());
        assertEquals(1, processor.fields().size());

        BehaviouralNode run = processor.memberByFqn("com.example.app.Processor.run(6)");
        assertEquals(6, run.parameterTypes().size());
        assertEquals(120, run.loc());
        assertEquals(2, run.maxNestingDepth());
        assertTrue(run.accessesOwnData().contains("com.example.app.Processor#state"));
        assertTrue(run.accessesForeignData().contains("com.example.data.Order#total"));
        assertTrue(run.calledMethods().contains("com.example.app.Processor.help(0)"));
        assertTrue(run.calledTypes().contains("com.example.app.Processor"));
        assertTrue(run.referencedTypes().contains("com.example.data.Order"));
    }

    @Test
    @DisplayName("the rules run on a model that was read")
    void theRulesRunOnIt() throws IOException {
        AnalysisResult result = analyse(model());

        List<String> flawIds = result.flaws().stream().map(FlawInstance::flawId).toList();
        assertTrue(flawIds.contains("LONG_PARAMETER_LIST"), "flaws: " + flawIds);
        assertTrue(flawIds.contains("LONG_METHOD"), "flaws: " + flawIds);
    }

    @Test
    @DisplayName("a model survives the round trip through its language-neutral form")
    void theModelSurvivesTheRoundTrip() throws IOException {
        SystemModel original = model();
        AnalysisResult before = analyse(original);

        ModelJson.Document document = ModelExporter.export(original);
        SystemModel reloaded = ModelImporter.importModel(document);
        AnalysisResult after = analyse(reloaded);

        // The language survives the round trip as well: a model that does not
        // say which language it is cannot be analyzed again, because the
        // rules of a criterion depend on the language.
        assertEquals("sample", document.language());
        assertEquals(CommentStyle.C_LIKE, document.commentStyle());
        assertEquals("sample", reloaded.language());
        assertEquals(CommentStyle.C_LIKE, reloaded.commentStyle());

        assertEquals(before.metrics(), after.metrics());
        assertEquals(before.flaws().stream().map(FlawInstance::flawId).sorted().toList(),
                after.flaws().stream().map(FlawInstance::flawId).sorted().toList());
        assertEquals(original.relations().size(), reloaded.relations().size());
    }
}
