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
import java.util.List;
import java.util.Set;

/**
 * Everything a frontend needs in order to build a {@link io.github.maijunsec.archanalyzer.core.model.SystemModel}.
 *
 * @param sourceRoots   root directories to scan for sources
 * @param classpath     resolution classpath (Java: jars and class dirs; C/C++: compile commands)
 * @param compileDatabase path to a compile_commands.json (C/C++ frontends); null otherwise
 * @param moduleDescriptor path to the build descriptor used for module-level grouping
 * @param excludes      path fragments to skip
 */
public record ParseRequest(List<Path> sourceRoots,
                           List<Path> classpath,
                           Path compileDatabase,
                           Path moduleDescriptor,
                           Set<String> excludes) {

    public ParseRequest {
        sourceRoots = sourceRoots == null ? List.of() : List.copyOf(sourceRoots);
        classpath = classpath == null ? List.of() : List.copyOf(classpath);
        excludes = excludes == null ? Set.of() : Set.copyOf(excludes);
    }

    /**
     * A request for the given roots, with the default exclusions.
     *
     * <p>The output of a build and the caches of the tools are skipped: they
     * are copies of the sources, and they are not the design of the project.
     *
     * @param sourceRoots the roots to scan
     * @return the request
     */
    public static ParseRequest ofSources(List<Path> sourceRoots) {
        return new ParseRequest(sourceRoots, List.of(), null, null,
                SourceExclusions.withDefaults(Set.of()));
    }

    /**
     * The request with more paths to skip, on top of the ones it already has.
     *
     * @param extra the fragments to skip; may be null
     * @return the request
     */
    public ParseRequest withExcludes(Set<String> extra) {
        Set<String> merged = new LinkedHashSet<>(excludes);
        if (extra != null) {
            merged.addAll(extra);
        }
        return new ParseRequest(sourceRoots, classpath, compileDatabase,
                moduleDescriptor, Set.copyOf(merged));
    }
}
