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

package io.github.maijunsec.archanalyzer.kotlin;

import io.github.maijunsec.archanalyzer.core.analysis.AnalysisResult;
import io.github.maijunsec.archanalyzer.core.analysis.Analyzer;
import io.github.maijunsec.archanalyzer.core.detection.FlawInstance;
import io.github.maijunsec.archanalyzer.core.frontend.ParseRequest;
import io.github.maijunsec.archanalyzer.core.model.BehaviouralNode;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests for the accessors that the compiler writes for a property.
 *
 * <p>The compiler writes a getter for every property and a setter for every
 * mutable one, whether they are written down or not. The frontend writes the
 * same ones for the properties of the body of a class as it does for the
 * components of a constructor, so that a class is scored the same way in
 * both styles.
 *
 * <p>The file stands in the root of the sample, so its types belong to the
 * root package of the model.
 */
class KotlinPropertyAccessorTest {

    private static final Path SAMPLE = Path.of("src", "test", "resources", "properties");

    /** The model of the sample. Reading it again and again is expensive. */
    private static SystemModel model;

    private static synchronized SystemModel model() {
        if (model == null) {
            model = new KotlinFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
        }
        return model;
    }

    @Test
    @DisplayName("the compiler writes the accessors of the properties of the body")
    void writesTheAccessorsOfTheBody() {
        SystemModel model = model();
        for (String name : List.of("getFirst", "getSecond", "getThird")) {
            BehaviouralNode accessor = model.typeByFqn("_root.WithBody").orElseThrow()
                    .memberByFqn("_root.WithBody." + name + "(0)");
            assertNotNull(accessor, "the accessor " + name + " is not in the model");
            assertTrue(accessor.isAccessor(), "the accessor " + name + " is not an accessor");
        }
    }

    @Test
    @DisplayName("a class with three properties of the body is a data class")
    void recognisesTheClassOfTheBody() {
        SystemModel model = model();
        // The class of the body and the class of the constructor carry the
        // same shape, so the criterion that reports one reports the other.
        assertNotNull(dataClassOf(model, "_root.WithBody"), "the class of the body is not reported");
        assertNotNull(dataClassOf(model, "_root.WithConstructor"),
                "the class of the constructor is not reported");
    }

    private static FlawInstance dataClassOf(SystemModel model, String fqn) {
        AnalysisResult result = new Analyzer(new KotlinFrontend().defaultRules()).analyze(model);
        for (FlawInstance flaw : result.flaws()) {
            if (flaw.flawId().equals("DATA_CLASS") && flaw.entityFqn().equals(fqn)) {
                return flaw;
            }
        }
        return null;
    }
}
