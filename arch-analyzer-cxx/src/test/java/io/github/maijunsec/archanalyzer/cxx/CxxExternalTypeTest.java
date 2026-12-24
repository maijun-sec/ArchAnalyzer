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
import org.junit.jupiter.api.BeforeEach;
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
 * A type of a library is not a type of the project.
 *
 * <p>The frontend decides it by the file that declares the type, and not by
 * the name of the type: the implementation details of the standard library
 * and the headers of a third party library are declared in files outside
 * the project, and the types that they declare are not part of the model.
 *
 * <p>A reference to a type outside the project is neither a reference that
 * was resolved nor a gap in the model, which is the convention of the other
 * frontends. The types of the project itself are found and linked as they
 * were before.
 */
class CxxExternalTypeTest {

    /** The header of the project itself. */
    private static final String PROJECT_HEADER = """
            #pragma once

            // A type of the project.
            class Shape {
            public:
                Shape();
                virtual ~Shape() = default;
                virtual double area() const;
                double size() const { return size_; }
                double size_;
            };
            """;

    /** The header of a library that the project builds against. */
    private static final String EXTERNAL_HEADER = """
            #pragma once

            // A type of a library that the project builds against.
            namespace thirdparty {
            class Widget {
            public:
                int value() const;
            };
            }
            """;

    /** The source file of the project. */
    private static final String MAIN = """
            #include "shape.h"
            #include <thirdparty/widget.h>

            int main() {
                Shape shape;
                thirdparty::Widget widget;
                return static_cast<int>(shape.area() + shape.size_ + widget.value());
            }
            """;

    @TempDir
    Path workspace;

    /** The directory that holds the sources of the project. */
    private Path project;

    /** The directory that holds the headers of the library. */
    private Path library;

    /** The directory that holds the compile database. */
    private Path database;

    /** The model of the project. */
    private SystemModel model;

    @BeforeEach
    void writesTheProjectAndReadsIt() throws IOException {
        project = workspace.resolve("project");
        library = workspace.resolve("external/include");
        database = workspace.resolve("db");

        write(project.resolve("include/shape.h"), PROJECT_HEADER);
        write(project.resolve("src/main.cpp"), MAIN);
        write(library.resolve("thirdparty/widget.h"), EXTERNAL_HEADER);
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
    void keepsTheTypesOfALibraryOutOfTheModel() {
        assertTrue(model.typeByFqn("Shape").isPresent(),
                "the type that the header of the project declares is in the model");
        assertTrue(model.typeByFqn("thirdparty::Widget").isEmpty(),
                "the type that the header of the library declares is not in the model: "
                        + model.types());
        assertTrue(model.packages().stream().noneMatch(p -> p.fqn().equals("thirdparty")),
                "the namespace of the library is not a package of the project: "
                        + model.packages());
    }

    @Test
    void reportsNoGapForATypeOfALibrary() {
        assertEquals(0, model.unresolvedReferences(),
                "a reference to a type outside the project is not a gap in the model: "
                        + model.unresolvedSamples());
        SystemModel.ReferenceCounts types = model.referenceCounts(ReferenceKind.TYPE);
        assertEquals(types.total(), types.resolved(),
                "every type reference that the project counts is found: " + types);
        assertEquals(0, types.unresolved(),
                "the reference to the type of the library is not counted at all: " + types);
    }

    @Test
    void linksTheTypesOfTheProjectAsTheyWere() {
        SystemModel.ReferenceCounts fields = model.referenceCounts(ReferenceKind.FIELD);
        assertEquals(2, fields.total(),
                "the reads of the attribute of the project are counted: " + fields);
        assertEquals(2, fields.resolved(),
                "the reads of the attribute of the project are found: " + fields);

        SystemModel.ReferenceCounts calls = model.referenceCounts(ReferenceKind.CALL);
        assertEquals(2, calls.total(),
                "the calls of the members of the project are counted, and the calls of the "
                        + "members of the library are not: " + calls);
        assertEquals(2, calls.resolved(),
                "the calls of the members of the project are found: " + calls);
    }

    /** Writes a file. */
    private void write(Path file, String content) throws IOException {
        Files.createDirectories(file.getParent());
        Files.writeString(file, content, StandardCharsets.UTF_8);
    }

    /**
     * Writes the compile database of the project.
     *
     * <p>The library is reached through the include path, which is how a
     * real project reaches the library that it builds against. The source
     * file is named by a path that is relative to the directory that holds
     * the database.
     */
    private void writeDatabase(Path file) throws IOException {
        ObjectMapper mapper = new ObjectMapper();
        ArrayNode entries = mapper.createArrayNode();
        ObjectNode entry = mapper.createObjectNode();
        entry.put("directory", json(database));
        entry.put("file", relative(project.resolve("src/main.cpp")));
        ArrayNode arguments = mapper.createArrayNode();
        arguments.add("c++");
        arguments.add("-std=c++17");
        arguments.add("-I");
        arguments.add(json(project.resolve("include")));
        arguments.add("-I");
        arguments.add(json(library));
        arguments.add("-c");
        arguments.add(relative(project.resolve("src/main.cpp")));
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
