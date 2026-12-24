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

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.github.maijunsec.archanalyzer.core.frontend.ParseRequest;
import io.github.maijunsec.archanalyzer.core.model.BehaviouralNode;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A header of a project is parsed with the flags of the build that
 * includes it.
 *
 * <p>A compile database names the translation units of a build, and a header
 * is not one of them: it is included by them. The flags of a translation
 * unit that includes a header are the ones the header was written for, and
 * they hold the include paths of the build, the language of the build and
 * the macros that the build defines. A header that is parsed with the
 * default flags alone is a different program, and what it declares is not
 * what the build compiles.
 *
 * <p>The macro of the build is what this test measures. The header holds a
 * different body when the macro is there, and the body of a member is what
 * the model holds of it.
 */
class CxxHeaderFlagsTest {

    @TempDir
    Path workspace;

    @Test
    @DisplayName("a header is parsed with the flags of the translation unit that includes it")
    void parsesAHeaderWithTheFlagsOfItsTranslationUnit() throws IOException {
        Path project = workspace.resolve("project");
        Files.createDirectories(project.resolve("include"));
        Files.createDirectories(project.resolve("src"));
        Files.writeString(project.resolve("include/helper.h"), """
                #pragma once

                namespace helper {
                inline int twice(int value) { return value * 2; }
                }
                """);
        Files.writeString(project.resolve("include/thing.h"), """
                #pragma once

                #include <helper.h>

                namespace thing {

                struct Holder {
                #if defined(PROJECT_BRANCH)
                    int value(int amount) const {
                        if (amount > 0) {
                            return helper::twice(amount);
                        }
                        return 0;
                    }
                #else
                    int value(int amount) const { return 0; }
                #endif
                };

                }
                """);
        Files.writeString(project.resolve("src/main.cpp"), """
                #include "thing.h"

                int main() {
                    thing::Holder holder;
                    return holder.value(2);
                }
                """);
        Path database = workspace.resolve("compile_commands.json");
        writeDatabase(database, project);

        SystemModel model = new ClangFrontend().parse(new ParseRequest(
                List.of(project.toAbsolutePath()),
                List.of(),
                database.toAbsolutePath(),
                null,
                Set.of()));

        TypeNode holder = model.typeByFqn("thing::Holder").orElseThrow(
                () -> new AssertionError("the type of the header is not in the model"));
        BehaviouralNode value = holder.members().stream()
                .filter(member -> member.fqn().startsWith("thing::Holder::value"))
                .findFirst()
                .orElseThrow(() -> new AssertionError(
                        "the member of the header is not in the model: " + holder.members()));

        assertTrue(value.cyclomaticComplexity() > 1,
                "the body of the header is the one that the build compiles: "
                        + value.fqn() + " has the complexity "
                        + value.cyclomaticComplexity());
        assertTrue(value.loc() > 1,
                "the body of the header holds more than the line of its declaration");
        assertTrue(value.calledMethods().stream()
                        .anyMatch(name -> name.contains("helper::twice")),
                "the call of the body of the header is a call of the member: "
                        + value.calledMethods());
    }

    /**
     * Writes the compile database of the project.
     *
     * <p>It names one translation unit, the one that includes the header,
     * and it gives it the include path of the project and the macro of the
     * build.
     */
    private void writeDatabase(Path file, Path project) throws IOException {
        ObjectMapper mapper = new ObjectMapper();
        ArrayNode entries = mapper.createArrayNode();
        ObjectNode entry = mapper.createObjectNode();
        Path source = project.resolve("src/main.cpp").toAbsolutePath();
        entry.put("directory", project.toAbsolutePath().toString());
        entry.put("file", source.toString());
        ArrayNode arguments = mapper.createArrayNode();
        arguments.add("c++");
        arguments.add("-std=c++17");
        arguments.add("-DPROJECT_BRANCH");
        arguments.add("-I");
        arguments.add(project.resolve("include").toAbsolutePath().toString());
        arguments.add(source.toString());
        entry.set("arguments", arguments);
        entries.add(entry);
        mapper.writeValue(file.toFile(), entries);
    }
}
