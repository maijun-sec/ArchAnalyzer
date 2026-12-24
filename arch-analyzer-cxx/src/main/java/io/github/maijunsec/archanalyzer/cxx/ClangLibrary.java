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

import io.github.maijunsec.archanalyzer.core.frontend.FrontendException;

import java.lang.foreign.Arena;
import java.lang.foreign.Linker;
import java.lang.foreign.SymbolLookup;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Finds and loads the libclang shared library.
 *
 * <p>The library is looked up in this order:
 *
 * <ol>
 *   <li>the {@code archanalyzer.libclang} system property,</li>
 *   <li>the {@code ARCHANALYZER_LIBCLANG} environment variable,</li>
 *   <li>{@code tools/libclang/<library>} in the working directory or anywhere
 *       above it, which is where the vendored build lives,</li>
 *   <li>the plain library name, so that a system-wide LLVM is picked up without
 *       any configuration.</li>
 * </ol>
 */
public final class ClangLibrary {

    /** System property that overrides the library location. */
    public static final String PATH_PROPERTY = "archanalyzer.libclang";

    /** Environment variable that overrides the library location. */
    public static final String PATH_ENV = "ARCHANALYZER_LIBCLANG";

    /** The file name of the shared library on this platform. */
    private static final String FILE_NAME =
            System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT).contains("win")
                    ? "libclang.dll"
                    : "libclang.so";

    private ClangLibrary() {
    }

    /** Loads libclang, or throws when it cannot be found. */
    public static LibClang load() {
        List<String> candidates = candidates();
        Throwable last = null;
        for (String candidate : candidates) {
            if (candidate == null || candidate.isBlank()) {
                continue;
            }
            try {
                SymbolLookup lookup = SymbolLookup.libraryLookup(Path.of(candidate), Arena.global());
                if (lookup.find("clang_createIndex").isEmpty()) {
                    throw new IllegalArgumentException(candidate + " does not export clang_createIndex");
                }
                return LibClang.open(Arena.global(), lookup);
            } catch (IllegalArgumentException | IllegalStateException ex) {
                last = ex;
            }
        }
        throw new FrontendException(
                "libclang could not be loaded. Set " + PATH_PROPERTY + " or " + PATH_ENV
                + " to the full path of the shared library. Tried: " + candidates
                + (last == null ? "" : ". Last error: " + last.getMessage()));
    }

    /** Whether libclang can be loaded on this machine. */
    public static boolean isAvailable() {
        try {
            load();
            return true;
        } catch (RuntimeException ex) {
            return false;
        }
    }

    /** The candidate locations, in the order they are tried. */
    static List<String> candidates() {
        Set<String> candidates = new LinkedHashSet<>();
        candidates.add(System.getProperty(PATH_PROPERTY));
        candidates.add(System.getenv(PATH_ENV));

        for (Path root : roots()) {
            Path candidate = root.resolve("tools").resolve("libclang").resolve(FILE_NAME);
            if (Files.isRegularFile(candidate)) {
                candidates.add(candidate.toAbsolutePath().toString());
            }
        }
        candidates.add(FILE_NAME);
        candidates.remove(null);
        return new ArrayList<>(candidates);
    }

    /** The directories that may hold the vendored library, and their parents. */
    private static List<Path> roots() {
        Set<Path> roots = new LinkedHashSet<>();
        addWithParents(roots, Path.of(System.getProperty("user.dir", ".")).toAbsolutePath());
        try {
            Path location = Path.of(ClangLibrary.class.getProtectionDomain()
                    .getCodeSource().getLocation().toURI()).toAbsolutePath();
            addWithParents(roots, location);
        } catch (Exception ex) {
            // The code source is not available in every runtime; the working
            // directory is enough.
        }
        return new ArrayList<>(roots);
    }

    /** Adds a directory and each of its parents, so that a nested module finds
     * the vendored library of the project root. */
    private static void addWithParents(Set<Path> roots, Path start) {
        Path current = start;
        for (int i = 0; i < 8 && current != null; i++) {
            roots.add(current);
            current = current.getParent();
        }
    }
}