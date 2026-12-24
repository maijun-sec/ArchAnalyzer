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

package io.github.maijunsec.archanalyzer.core.cli;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The reach of a change on the command line.
 *
 * <p>The change is asked for with a range of commits. A range that cannot be
 * read must be refused with the reason and with the exit code of a mistake,
 * not answered with nothing.
 */
class ImpactOptionTest {

    @Test
    @DisplayName("a range that git cannot read is refused")
    void aRangeGitCannotReadIsRefused(@TempDir Path dir) throws IOException {
        Path model = CliFixture.writeModel(CliFixture.cyclicModel(), dir, "model.json");

        CliFixture.CliRun run = CliFixture.analyze("analyze",
                "--model", model.toString(),
                "--impact", "nosuchrevision..nosuchrevision");

        assertEquals(2, run.exitCode(), "the run did not go on: " + run.out());
        assertTrue(run.err().contains("Could not read the changes"),
                "the console says why: " + run.err());
    }

    @Test
    @DisplayName("a range that is not a range is refused")
    void aRangeThatIsNotARangeIsRefused(@TempDir Path dir) throws IOException {
        Path model = CliFixture.writeModel(CliFixture.cyclicModel(), dir, "model.json");

        CliFixture.CliRun run = CliFixture.analyze("analyze",
                "--model", model.toString(),
                "--impact", "--output=/tmp/evil");

        assertEquals(2, run.exitCode(), "the run did not go on: " + run.out());
        assertTrue(run.err().contains("not a range"),
                "the console says why: " + run.err());
    }

    @Test
    @DisplayName("the run reports the reach of a change")
    void theRunReportsTheReachOfAChange(@TempDir Path dir) throws IOException {
        Assumptions.assumeTrue(inRepository(),
                "the tests run outside a git repository");

        Path model = CliFixture.writeModel(CliFixture.cyclicModel(), dir, "model.json");
        Path html = dir.resolve("report.html");

        CliFixture.CliRun run = CliFixture.analyze("analyze",
                "--model", model.toString(),
                "--impact", "HEAD",
                "--html", html.toString());

        assertEquals(0, run.exitCode(), "the run itself did not fail: " + run.err());
        assertTrue(run.out().contains("Impact of the change:"),
                "the console says what the change reaches: " + run.out());
        String page = Files.readString(html);
        assertTrue(page.contains("<h2>Change impact</h2>"),
                "the report has the section");
    }

    /** Whether the tests run inside a git repository. */
    private static boolean inRepository() {
        try {
            io.github.maijunsec.archanalyzer.core.impact.GitDiff.changedFiles(Path.of("."), "HEAD");
            return true;
        } catch (IllegalArgumentException notARepository) {
            return false;
        }
    }
}
