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

package io.github.maijunsec.archanalyzer.core.impact;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The diff of a range of commits.
 *
 * <p>The range is handed to git, and a range that git cannot read must be
 * refused with the reason, not answered with nothing.
 */
class GitDiffTest {

    @Test
    @DisplayName("an empty range is refused")
    void anEmptyRangeIsRefused() {
        IllegalArgumentException refused = assertThrows(IllegalArgumentException.class,
                () -> GitDiff.changedFiles(Path.of("."), "  "));

        assertTrue(refused.getMessage().contains("empty"),
                "the message says that the range is empty: " + refused.getMessage());
    }

    @Test
    @DisplayName("a range that is not a range is refused")
    void aRangeThatIsNotARangeIsRefused() {
        IllegalArgumentException refused = assertThrows(IllegalArgumentException.class,
                () -> GitDiff.changedFiles(Path.of("."), "--output=/tmp/evil"));

        assertTrue(refused.getMessage().contains("not a range"),
                "the message says that the range is not one: " + refused.getMessage());
    }

    @Test
    @DisplayName("a range that git cannot read is refused with the reason")
    void aRangeGitCannotReadIsRefused() {
        IllegalArgumentException refused = assertThrows(IllegalArgumentException.class,
                () -> GitDiff.changedFiles(Path.of("."), "nosuchrevision..nosuchrevision"));

        assertTrue(refused.getMessage().contains("git"),
                "the message names git: " + refused.getMessage());
    }
}
