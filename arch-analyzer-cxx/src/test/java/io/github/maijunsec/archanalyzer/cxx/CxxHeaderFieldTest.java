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
 * A reference that is read before the declaration it names is a gap.
 *
 * <p>The model of a C project is built while the files are read, and the
 * files are read in the order of their names. A file that reads an attribute
 * of a structure that a header later in the walk declares found nothing: the
 * attribute was not in the model yet, and the read of it was a gap in the
 * model. The model does not depend on the order of the files: every
 * reference is linked when every type of the project is known.
 */
class CxxHeaderFieldTest {

    /** The header of the project. It is read after the file that uses it. */
    private static final String HEADER = """
            #pragma once

            struct shape {
                int width;
                int height;
            };
            """;

    /** The source file of the project. It is read before the header. */
    private static final String MAIN = """
            #include "z_shape.h"

            int area(struct shape s) {
                return s.width * s.height;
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

        write(project.resolve("src/a_user.c"), MAIN);
        write(project.resolve("src/z_shape.h"), HEADER);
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
    @DisplayName("the structure of a header is in the model")
    void keepsTheTypeOfTheHeader() {
        assertTrue(model.typeByFqn("shape").isPresent(),
                "the structure that the header declares is in the model: " + model.types());
    }

    @Test
    @DisplayName("a read of an attribute that a header declares is found")
    void findsEveryAttributeAccess() {
        SystemModel.ReferenceCounts fields = model.referenceCounts(ReferenceKind.FIELD);
        assertEquals(fields.total(), fields.resolved(),
                "every attribute access that the project counts is found: " + fields);
        assertEquals(0, fields.unresolved(),
                "the model does not depend on the order of the files: "
                        + model.unresolvedSamples());
    }

    @Test
    @DisplayName("the attribute of the structure is in the model")
    void keepsTheAttributeOfTheStructure() {
        TypeNode shape = model.typeByFqn("shape").orElseThrow();
        assertEquals(2, shape.fields().size(),
                "the structure holds the two attributes that the header declares");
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