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

package io.github.maijunsec.archanalyzer.cxx;

import io.github.maijunsec.archanalyzer.core.analysis.AnalysisResult;
import io.github.maijunsec.archanalyzer.core.analysis.Analyzer;
import io.github.maijunsec.archanalyzer.core.detection.FlawInstance;
import io.github.maijunsec.archanalyzer.core.detection.Rule;
import io.github.maijunsec.archanalyzer.core.detection.RuleLoader;
import io.github.maijunsec.archanalyzer.core.frontend.ParseRequest;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** End to end analysis of a C++ project. */
class CxxAnalysisTest {

    @Test
    void analysesTheProject() throws Exception {
        List<Rule> rules = RuleLoader.loadResource("/rules/cxx-flaws.yml");
        assertFalse(rules.isEmpty(), "the C++ rule set is not empty");

        ClangFrontend frontend = new ClangFrontend();
        SystemModel model = frontend.parse(ParseRequest.ofSources(
                List.of(Path.of("src", "test", "resources", "project"))));

        AnalysisResult result = new Analyzer(rules).analyze(model);

        System.out.println("RESULT types=" + model.types().size()
                + " packages=" + model.packages().size()
                + " metrics=" + result.metrics().size()
                + " flaws=" + result.flaws().size()
                + " qdi=" + result.qdi().total());
        for (FlawInstance flaw : result.flaws()) {
            System.out.println("  flaw " + flaw.flawId() + " " + flaw.severity()
                    + " score=" + String.format(java.util.Locale.ROOT, "%.1f", flaw.score())
                    + " at " + flaw.location()
                    + " evidence=" + flaw.evidence());
        }

        assertTrue(model.types().size() >= 4,
                "the sample declares four types but found " + model.types().size());
        assertFalse(result.flaws().isEmpty(), "the sample carries design flaws");
    }
}
