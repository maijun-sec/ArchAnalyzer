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

package io.github.maijunsec.archanalyzer.java;

import io.github.maijunsec.archanalyzer.core.analysis.AnalysisResult;
import io.github.maijunsec.archanalyzer.core.analysis.Analyzer;
import io.github.maijunsec.archanalyzer.core.architecture.ArchitectureConfig;
import io.github.maijunsec.archanalyzer.core.detection.FlawInstance;
import io.github.maijunsec.archanalyzer.core.detection.Rule;
import io.github.maijunsec.archanalyzer.core.detection.RuleLoader;
import io.github.maijunsec.archanalyzer.core.frontend.ParseRequest;
import io.github.maijunsec.archanalyzer.core.model.ModelExporter;
import io.github.maijunsec.archanalyzer.core.model.BehaviouralNode;
import io.github.maijunsec.archanalyzer.core.model.ModelImporter;
import io.github.maijunsec.archanalyzer.core.model.ModelJson;
import io.github.maijunsec.archanalyzer.core.model.StructuralNode;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import io.github.maijunsec.archanalyzer.core.quality.QualityModel;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/**
 * The model of a real project has to survive the language-neutral form.
 *
 * <p>This is the test that holds the contract honest: the model that the
 * Java frontend builds is written out, read back, and every metric of every
 * entity has to come out the same. A frontend written in another language is
 * held to exactly this standard.
 */
class ModelJsonRoundTripTest {

    private static AnalysisResult analyse(SystemModel model) throws Exception {
        List<Rule> rules = new ArrayList<>();
        rules.addAll(RuleLoader.loadResource("/rules/class-flaws.yml"));
        rules.addAll(RuleLoader.loadResource("/rules/method-flaws.yml"));
        rules.addAll(RuleLoader.loadResource("/rules/package-flaws.yml"));
        return new Analyzer(rules, QualityModel.defaults(),
                Analyzer.defaultMetrics(), ArchitectureConfig.defaults()).analyze(model);
    }

    private static List<String> flawIds(AnalysisResult result) {
        return result.flaws().stream().map(FlawInstance::flawId).sorted().toList();
    }

    @Test
    @DisplayName("the model of the sample project survives the round trip")
    void theModelSurvivesTheRoundTrip() throws Exception {
        Path sampleRoot = Path.of("src", "test", "resources", "sample");
        SystemModel original = new JavaParserFrontend()
                .parse(ParseRequest.ofSources(List.of(sampleRoot)));
        assertFalse(original.types().isEmpty(), "the sample project is empty");

        AnalysisResult before = analyse(original);

        ModelJson.Document document = ModelExporter.export(original);
        SystemModel reloaded = ModelImporter.importModel(document);

        AnalysisResult after = analyse(reloaded);

        assertEquals(before.metrics(), after.metrics(),
                "the metrics of the reloaded model are not the metrics of the original");
        assertEquals(flawIds(before), flawIds(after),
                "the flaws of the reloaded model are not the flaws of the original");
        assertEquals(original.relations().size(), reloaded.relations().size());
    }

    @Test
    @DisplayName("the visibility and the returned type survive the round trip")
    void theVisibilityAndTheReturnedTypeSurvive() throws Exception {
        Path sampleRoot = Path.of("src", "test", "resources", "sample");
        SystemModel original = new JavaParserFrontend()
                .parse(ParseRequest.ofSources(List.of(sampleRoot)));
        SystemModel reloaded = ModelImporter.importModel(ModelExporter.export(original));

        for (TypeNode type : original.types()) {
            TypeNode twin = reloaded.typeByFqn(type.fqn()).orElseThrow();
            for (BehaviouralNode member : type.members()) {
                BehaviouralNode other = twin.memberByFqn(member.fqn());
                assertEquals(member.visibility(), other.visibility(),
                        "the visibility of " + member.fqn());
                assertEquals(member.returnTypeFqn(), other.returnTypeFqn(),
                        "the returned type of " + member.fqn());
            }
            for (StructuralNode field : type.fields()) {
                StructuralNode other = twin.fields().stream()
                        .filter(candidate -> candidate.fqn().equals(field.fqn()))
                        .findFirst().orElseThrow();
                assertEquals(field.visibility(), other.visibility(),
                        "the visibility of " + field.fqn());
            }
        }
    }
}
