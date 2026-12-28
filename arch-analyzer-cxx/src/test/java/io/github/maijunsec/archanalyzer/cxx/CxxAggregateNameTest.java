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
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * An aggregate without a name is named by the path the build reached the
 * file by.
 *
 * <p>The parser calls an aggregate that has no name of its own after the
 * file it stands in and the line it stands on, and the path it writes is
 * the path the build reached the file by. A header that the build reaches
 * through a wrapper is reached by one path, and it is read on its own by
 * another one, and the same aggregate is then two types in the model: the
 * one that holds the members, and the one that the references find.
 */
class CxxAggregateNameTest {

    /** The header of the project. It holds an aggregate without a name. */
    private static final String HEADER = """
            #pragma once

            struct shape {
                union {
                    int width;
                    int height;
                } __size;
                int depth;
            };
            """;

    /** The wrapper of the header, the way a C library writes one. */
    private static final String WRAPPER = """
            #include "../../include/z_shape.h"
            """;

    /** The source file of the project. */
    private static final String MAIN = """
            #include "include/z_shape.h"

            int area(struct shape s) {
                return s.__size.width * s.depth;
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

        write(project.resolve("include/z_shape.h"), HEADER);
        write(project.resolve("src/include/z_shape.h"), WRAPPER);
        write(project.resolve("src/a_user.c"), MAIN);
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
    @DisplayName("the aggregate without a name is one type")
    void theAggregateIsOneType() {
        long unnamed = model.types().stream()
                .filter(type -> type.fqn().contains("(unnamed"))
                .count();
        assertEquals(1, unnamed,
                "the aggregate that has no name of its own is one type: "
                        + model.types());
    }

    @Test
    @DisplayName("the members of the aggregate are in the model")
    void theMembersOfTheAggregateAreKept() {
        TypeNode shape = model.typeByFqn("shape").orElseThrow();
        assertTrue(shape.fields().stream()
                        .anyMatch(field -> field.simpleName().equals("__size")),
                "the aggregate is an attribute of the structure: " + shape.fields());
        assertTrue(model.types().stream()
                        .flatMap(type -> type.fields().stream())
                        .anyMatch(field -> field.simpleName().equals("width")),
                "the members of the aggregate are in the model");
    }

    @Test
    @DisplayName("a read of a member of the aggregate is found")
    void findsEveryAttributeAccess() {
        SystemModel.ReferenceCounts fields = model.referenceCounts(ReferenceKind.FIELD);
        assertEquals(fields.total(), fields.resolved(),
                "every attribute access that the project counts is found: " + fields);
        assertEquals(0, fields.unresolved(),
                "the aggregate is found under the name that the model gives it: "
                        + model.unresolvedSamples());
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
        entry.put("file", relative(project.resolve("src/a_user.c")));
        ArrayNode arguments = mapper.createArrayNode();
        arguments.add("cc");
        arguments.add("-std=c11");
        arguments.add("-I");
        arguments.add(json(project.resolve("src")));
        arguments.add("-c");
        arguments.add(relative(project.resolve("src/a_user.c")));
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