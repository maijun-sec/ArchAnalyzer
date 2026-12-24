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

import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * The paths that an analysis does not look at.
 *
 * <p>A source tree holds more than the sources of a project: it holds the
 * output of its build, the caches of its tools and the metadata of its
 * version control. Those are copies of the sources, or files that are not
 * sources at all. Analyzing them says nothing about the design of the
 * project, and it says it twice: the same class is found in
 * {@code src/main/java} and in {@code target/classes}, so it is counted
 * twice, and the copies look like duplicated code.
 *
 * <p>These directories are therefore skipped by default:
 *
 * <pre>
 *   target build out dist obj node_modules __pycache__ .venv venv .tox
 *   .mypy_cache .pytest_cache .ruff_cache .cache .next .nuxt .gradle
 *   .idea .vscode .git .svn .hg cmake-build-debug cmake-build-release
 * </pre>
 *
 * <p>A project that keeps its sources somewhere else adds its own paths with
 * {@code --exclude}, which the command line takes as a fragment of the path.
 */
public final class SourceExclusions {

    /** The directories that hold build output, caches or version control data. */
    public static final Set<String> DEFAULT = Set.of(
            "/target/", "/build/", "/out/", "/dist/", "/obj/",
            "/node_modules/", "/__pycache__/", "/.venv/", "/venv/", "/.tox/",
            "/.mypy_cache/", "/.pytest_cache/", "/.ruff_cache/", "/.cache/",
            "/.next/", "/.nuxt/", "/.gradle/", "/.idea/", "/.vscode/",
            "/.git/", "/.svn/", "/.hg/",
            "/cmake-build-debug/", "/cmake-build-release/");

    private SourceExclusions() {
    }

    /**
     * The default exclusions together with the ones the caller adds.
     *
     * @param extra the fragments the caller wants to skip; may be null
     * @return every fragment to skip
     */
    public static Set<String> withDefaults(Set<String> extra) {
        Set<String> merged = new LinkedHashSet<>(DEFAULT);
        if (extra != null) {
            merged.addAll(extra);
        }
        return Set.copyOf(merged);
    }

    /**
     * Whether a path is skipped.
     *
     * <p>A fragment is matched against the path, with the separators of the
     * platform turned into slashes. The fragment of a directory name holds a
     * slash on both ends, so it matches the directory and everything under
     * it, and not a name that merely starts the same way.
     *
     * @param path     the path of a file
     * @param excludes the fragments to skip
     * @return true when the path is not to be analyzed
     */
    public static boolean isExcluded(Path path, Set<String> excludes) {
        if (path == null || excludes == null || excludes.isEmpty()) {
            return false;
        }
        String normalized = path.toString().replace('\\', '/');
        if (!normalized.startsWith("/")) {
            normalized = "/" + normalized;
        }
        for (String exclude : excludes) {
            if (exclude == null || exclude.isBlank()) {
                continue;
            }
            String fragment = exclude.replace('\\', '/');
            if (!fragment.startsWith("/")) {
                fragment = "/" + fragment;
            }
            if (normalized.contains(fragment)) {
                return true;
            }
        }
        return false;
    }
}
