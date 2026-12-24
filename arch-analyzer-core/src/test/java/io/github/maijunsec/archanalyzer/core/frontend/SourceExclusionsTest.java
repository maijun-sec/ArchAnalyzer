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

package io.github.maijunsec.archanalyzer.core.frontend;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests for the paths that an analysis skips.
 *
 * <p>The output of a build holds copies of the sources. Analyzing them counts
 * the same class twice and makes the copies look like duplicated code.
 */
class SourceExclusionsTest {

    @Test
    @DisplayName("the output of a build is not analyzed")
    void theBuildOutputIsSkipped() {
        Set<String> excludes = SourceExclusions.withDefaults(Set.of());

        assertTrue(SourceExclusions.isExcluded(
                Path.of("D:/repo/target/classes/com/example/Foo.java"), excludes));
        assertTrue(SourceExclusions.isExcluded(
                Path.of("D:/repo/app/build/Main.java"), excludes));
        assertTrue(SourceExclusions.isExcluded(
                Path.of("D:/repo/.git/config"), excludes));
        assertTrue(SourceExclusions.isExcluded(
                Path.of("D:/repo/pkg/__pycache__/module.pyc"), excludes));
        assertTrue(SourceExclusions.isExcluded(
                Path.of("target/classes/com/example/Foo.java"), excludes));
    }

    @Test
    @DisplayName("the sources of a project are analyzed")
    void theSourcesAreAnalyzed() {
        Set<String> excludes = SourceExclusions.withDefaults(Set.of());

        assertFalse(SourceExclusions.isExcluded(
                Path.of("D:/repo/src/main/java/com/example/Foo.java"), excludes));
        assertFalse(SourceExclusions.isExcluded(
                Path.of("D:/repo/src/main/java/com/example/Targets.java"), excludes));
        assertFalse(SourceExclusions.isExcluded(
                Path.of("D:/repo/core/src/main/java/io/Build.java"), excludes));
    }

    @Test
    @DisplayName("a path that is added is skipped too")
    void anAddedPathIsSkipped() {
        Set<String> excludes = SourceExclusions.withDefaults(Set.of("generated"));

        assertTrue(SourceExclusions.isExcluded(
                Path.of("D:/repo/src/generated/Api.java"), excludes));
        assertFalse(SourceExclusions.isExcluded(
                Path.of("D:/repo/src/main/java/Api.java"), excludes));
    }
}
