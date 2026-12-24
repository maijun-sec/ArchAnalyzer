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

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * The files that a range of commits touched.
 *
 * <p>The change impact needs the diff of a commit range, and the diff lives
 * in the repository. This class asks git for it and hands the files over.
 * Nothing is guessed: if git cannot read the range, the reason is passed on.
 */
public final class GitDiff {

    /**
     * What a range of commits may look like.
     *
     * <p>The range is handed to git as one argument, and git reads an
     * argument that starts with a dash as an option. A range that starts
     * with a letter or a digit is a range, and nothing else is accepted.
     */
    private static final Pattern RANGE =
            Pattern.compile("[A-Za-z0-9][A-Za-z0-9_.\\-^~@{}/ ]*");

    private GitDiff() {
    }

    /**
     * The files that changed in the given range of commits.
     *
     * @param root  the directory the repository is read from
     * @param range the range of commits, for example {@code HEAD~3..HEAD}
     * @return the files the range touched
     * @throws IllegalArgumentException when the range cannot be read
     */
    public static List<String> changedFiles(Path root, String range) {
        if (range == null || range.isBlank()) {
            throw new IllegalArgumentException("the range of commits is empty");
        }
        String wanted = range.trim();
        if (!RANGE.matcher(wanted).matches()) {
            throw new IllegalArgumentException(
                    "the range of commits is not a range of commits: " + wanted);
        }
        List<String> command = List.of("git", "diff", "--name-only", wanted);
        ProcessBuilder builder = new ProcessBuilder(command);
        if (root != null) {
            builder.directory(root.toFile());
        }
        builder.redirectErrorStream(true);
        try {
            Process process = builder.start();
            String output;
            try (InputStream in = process.getInputStream()) {
                output = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            }
            int code = process.waitFor();
            if (code != 0) {
                throw new IllegalArgumentException("git could not read the range '"
                        + wanted + "': " + output.trim());
            }
            List<String> files = new ArrayList<>();
            for (String line : output.split("\n")) {
                String file = line.trim();
                if (!file.isEmpty()) {
                    files.add(file);
                }
            }
            return files;
        } catch (IOException ex) {
            throw new IllegalArgumentException("git could not be run: " + ex.getMessage(), ex);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalArgumentException("git was interrupted", ex);
        }
    }
}
