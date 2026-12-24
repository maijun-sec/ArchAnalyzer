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

import io.github.maijunsec.archanalyzer.core.frontend.ParseRequest;
import io.github.maijunsec.archanalyzer.core.model.ReferenceKind;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The frontend counts the references it looks for.
 *
 * <p>The audit of a project says how many of the references the frontend
 * looked for were found. A kind of reference that the frontend does not count
 * leaves the measures that rest on it without a figure, so the frontend has
 * to count every kind it resolves: the types it names, the attributes it
 * reads, the members it calls and the base classes it derives from.
 *
 * <p>The figures are the ones the bundled samples give. They are a net
 * against a change that would quietly stop counting a kind of reference.
 *
 * <p>The bodies of the constructors, the objects that are created and the
 * types of the local variables are counted as well: a type that is only
 * ever built and never named again is a dependency of the member that
 * builds it, and the coupling of the project says nothing about it
 * otherwise.
 */
class JavaReferenceCountTest {

    private static final Path SAMPLE = Path.of("src", "test", "resources", "sample");

    private static final Path CLEAN = Path.of("src", "test", "resources", "clean");

    @Test
    @DisplayName("the frontend counts the types it named")
    void countsTheTypeReferences() {
        if (!Files.isDirectory(SAMPLE)) {
            return;
        }
        SystemModel model = new JavaParserFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));

        SystemModel.ReferenceCounts types = model.referenceCounts(ReferenceKind.TYPE);
        assertEquals(111, types.total(), "the type references of the sample");
        assertEquals(111, types.resolved(), "the type references that were found");
        assertEquals(0, types.unresolved(), "the type references that were not found");
    }

    @Test
    @DisplayName("the frontend counts the attributes it read and the members it called")
    void countsTheAccessesAndTheCalls() {
        if (!Files.isDirectory(SAMPLE)) {
            return;
        }
        SystemModel model = new JavaParserFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));

        assertEquals(72, model.referenceCounts(ReferenceKind.FIELD).total(),
                "the attribute references of the sample");
        assertEquals(83, model.referenceCounts(ReferenceKind.CALL).total(),
                "the call references of the sample");
        assertEquals(0, model.unresolvedReferences(),
                "every reference of the sample was found");
    }

    @Test
    @DisplayName("the frontend counts the base classes it derived from")
    void countsTheInheritance() {
        if (!Files.isDirectory(CLEAN)) {
            return;
        }
        SystemModel model = new JavaParserFrontend().parse(ParseRequest.ofSources(List.of(CLEAN)));

        SystemModel.ReferenceCounts inheritance = model.referenceCounts(ReferenceKind.INHERIT);
        assertEquals(1, inheritance.total(), "the inheritance references of the clean sample");
        assertEquals(1, inheritance.resolved(), "the inheritance references that were found");
        assertEquals(0, inheritance.unresolved(), "the inheritance references that were not found");
    }
}
