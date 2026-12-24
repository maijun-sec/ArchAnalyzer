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
import io.github.maijunsec.archanalyzer.core.detection.Rule;
import io.github.maijunsec.archanalyzer.core.detection.RuleLoader;
import io.github.maijunsec.archanalyzer.core.frontend.ParseRequest;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The imports a file declares and never uses.
 *
 * <p>They are the "Unnecessary Coupling" of the inFusion catalogue: an import
 * says a dependency that does not exist, it hides where a type comes from,
 * and it breaks when somebody moves the type.
 */
class JavaUnusedImportTest {

    private static final Path ROOT = Path.of("src", "test", "resources", "unused");

    private SystemModel model() {
        if (!Files.isDirectory(ROOT)) {
            throw new IllegalStateException("the sample is missing: " + ROOT);
        }
        return new JavaParserFrontend().parse(ParseRequest.ofSources(List.of(ROOT)));
    }

    @Test
    @DisplayName("the import that is used is not reported")
    void theImportThatIsUsedIsNotReported() {
        TypeNode service = model().typeByFqn("com.example.unused.Service").orElseThrow();
        assertEquals(List.of("Map"), service.unusedImports(),
                "the imports that are used must not be reported");
    }

    @Test
    @DisplayName("an import that nothing uses is reported as a flaw")
    void anImportThatNothingUsesIsReported() throws java.io.IOException {
        SystemModel model = model();
        List<Rule> rules = RuleLoader.loadResource("/rules/class-flaws.yml");
        AnalysisResult result = new Analyzer(rules).analyze(model);

        assertTrue(result.flaws().stream()
                        .anyMatch(flaw -> flaw.flawId().equals("UNNECESSARY_COUPLING")),
                "the unused import was not reported: "
                        + result.flaws().stream().map(f -> f.flawId()).toList());
    }
}
