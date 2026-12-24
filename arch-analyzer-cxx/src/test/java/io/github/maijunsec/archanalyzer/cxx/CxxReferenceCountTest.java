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

import io.github.maijunsec.archanalyzer.core.frontend.ParseRequest;
import io.github.maijunsec.archanalyzer.core.model.ReferenceKind;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The frontend counts the references it looks for.
 *
 * <p>The audit of a project says how many of the references the frontend
 * looked for were found. A kind of reference that the frontend does not count
 * leaves the measures that rest on it without a figure, so the frontend has
 * to count every kind it resolves: the types it names, the attributes it
 * reads, the members it calls and the base classes it derives from.
 *
 * <p>The figures are the ones the bundled sample gives. They are a net
 * against a change that would quietly stop counting a kind of reference.
 */
class CxxReferenceCountTest {

    private static final Path SAMPLE = Path.of("src", "test", "resources", "sample");

    private static SystemModel model;

    @BeforeAll
    static void analyzeTheSample() {
        model = new ClangFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    @Test
    @DisplayName("the frontend counts the attributes it read")
    void countsTheAttributes() {
        SystemModel.ReferenceCounts fields = model.referenceCounts(ReferenceKind.FIELD);
        assertEquals(3, fields.total(), "the attribute references of the sample");
        assertEquals(3, fields.resolved(), "the attribute references that were found");
        assertEquals(0, fields.unresolved(), "the attribute references that were not found");
    }

    @Test
    @DisplayName("the frontend counts the members it called")
    void countsTheCalls() {
        SystemModel.ReferenceCounts calls = model.referenceCounts(ReferenceKind.CALL);
        assertEquals(1, calls.total(), "the call references of the sample");
        assertEquals(1, calls.resolved(), "the call references that were found");
        assertEquals(0, calls.unresolved(), "the call references that were not found");
    }

    @Test
    @DisplayName("the frontend counts the accesses to the global data")
    void countsTheGlobalAccesses() {
        assertTrue(model.countsReferenceKind(ReferenceKind.GLOBAL),
                "the frontend looks for the accesses to the global data");
        SystemModel.ReferenceCounts globals = model.referenceCounts(ReferenceKind.GLOBAL);
        assertEquals(0, globals.total(), "the sample holds no variable of file scope");
        assertEquals(0, globals.unresolved(), "the sample holds no variable of file scope");
    }

    @Test
    @DisplayName("every reference of the sample was found")
    void findsEveryReferenceOfTheSample() {
        assertEquals(0, model.unresolvedReferences(),
                "every reference of the sample was found");
        assertEquals(7, model.referenceCounts(ReferenceKind.TYPE).total(),
                "the type references of the sample");
    }
}
