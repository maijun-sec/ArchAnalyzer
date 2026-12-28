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
import io.github.maijunsec.archanalyzer.core.model.PackageNode;
import io.github.maijunsec.archanalyzer.core.model.ReferenceKind;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The name that a type of C is written under may be another name for a type.
 *
 * <p>C writes {@code wint_t} for {@code unsigned int} and {@code Point} for
 * {@code struct point}. The name that stands in front of a type is not a type
 * of its own: the type behind it is the one that the model knows. The
 * frontend looked the type up under the name that was written, so every name
 * that stands for another type was a gap in the model.
 */
class CxxTypedefTest {

    /** The header of the project. */
    private static final String HEADER = """
            #pragma once

            // A structure of the project.
            struct point {
                int x;
                int y;
            };

            // The name that the project gives to the structure.
            typedef struct point Point;

            // The name that the project gives to a whole number.
            typedef unsigned int count_t;
            """;

    /** The source file of the project. */
    private static final String MAIN = """
            #include "shape.h"

            Point make(int x);
            count_t count(Point p);

            int main(void) {
                Point p = make(1);
                return (int)count(p);
            }
            """;

    @TempDir
    Path workspace;

    /** The directory that holds the sources of the project. */
    private Path project;

    /** The directory that holds the compile database. */
    private Path database;

    /** The model of the project. */
    private SystemModel model;

    @BeforeEach
    void writesTheProjectAndReadsIt() throws IOException {
        project = workspace.resolve("project");
        database = workspace.resolve("db");

        write(project.resolve("include/shape.h"), HEADER);
        write(project.resolve("src/main.c"), MAIN);
        Files.createDirectories(database);
        writeDatabase(database.resolve("compile_commands.json"));

        model = new ClangFrontend().parse(new ParseRequest(
                List.of(project.toAbsolutePath()),
                List.of(),
                database.resolve("compile_commands.json").toAbsolutePath(),
                null,
                Set.of()));
    }

    @Test
    @DisplayName("a reference to a type that is written under another name is found")
    void findsEveryTypeReference() {
        SystemModel.ReferenceCounts types = model.referenceCounts(ReferenceKind.TYPE);
        assertEquals(types.total(), types.resolved(),
                "every type reference that the project counts is found: " + types);
        assertEquals(0, types.unresolved(),
                "the name that a type is written under stands for the type itself: "
                        + model.unresolvedSamples());
    }

    @Test
    @DisplayName("a member that returns a type under another name returns that type")
    void statesTheTypeThatAMemberReturns() {
        assertEquals("point", member(model, "make(1)").returnTypeFqn(),
                "a member that returns the name of a type returns the type itself");
    }

    /** The member of the model that the name names. */
    private static BehaviouralNode member(SystemModel model, String fqn) {
        for (TypeNode type : model.types()) {
            BehaviouralNode member = type.memberByFqn(fqn);
            if (member != null) {
                return member;
            }
        }
        for (PackageNode pkg : model.packages()) {
            for (BehaviouralNode member : pkg.members()) {
                if (member.fqn().equals(fqn)) {
                    return member;
                }
            }
        }
        throw new AssertionError("the model has no member " + fqn);
    }

    /** Writes a file. */
    private void write(Path file, String content) throws IOException {
        Files.createDirectories(file.getParent());
        Files.writeString(file, content, StandardCharsets.UTF_8);
    }

    /**
     * Writes the compile database of the project.
     *
     * <p>The project is C, and the database says so.
     */
    private void writeDatabase(Path file) throws IOException {
        ObjectMapper mapper = new ObjectMapper();
        ArrayNode entries = mapper.createArrayNode();
        ObjectNode entry = mapper.createObjectNode();
        entry.put("directory", json(database));
        entry.put("file", relative(project.resolve("src/main.c")));
        ArrayNode arguments = mapper.createArrayNode();
        arguments.add("cc");
        arguments.add("-std=c11");
        arguments.add("-I");
        arguments.add(json(project.resolve("include")));
        arguments.add("-c");
        arguments.add(relative(project.resolve("src/main.c")));
        entry.set("arguments", arguments);
        entries.add(entry);
        Files.writeString(file, mapper.writerWithDefaultPrettyPrinter()
                .writeValueAsString(entries), StandardCharsets.UTF_8);
    }

    /** The path of a file relative to the directory of the database. */
    private String relative(Path file) {
        return database.toAbsolutePath().relativize(file.toAbsolutePath())
                .toString().replace('\\', '/');
    }

    /** The path of a file, as the database writes it. */
    private static String json(Path file) {
        return file.toAbsolutePath().toString().replace('\\', '/');
    }
}