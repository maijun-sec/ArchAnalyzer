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
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The name of a type of C carries the keyword that stands in front of it.
 *
 * <p>C writes the name of a structure as {@code struct point}, and the name
 * of a union as {@code union shape_value}. The keyword tells which kind of
 * type a name is, and not which type it is, and the model knows a type by
 * its name alone. A reference that names a type with its keyword finds the
 * type that it names, and the model links the two.
 *
 * <p>Without the keyword taken off, the name of every structure of a C
 * project is looked for under a name that no type carries, and every
 * reference to it becomes a gap in the model.
 */
class CxxStructTypeTest {

    /** The header of the project. */
    private static final String HEADER = """
            #pragma once

            // A structure of the project.
            struct point {
                int x;
                int y;
            };

            // A union of the project.
            union shape_value {
                int whole;
                double part;
            };

            // An enumeration of the project.
            enum shape_kind {
                SHAPE_POINT,
                SHAPE_LINE
            };
            """;

    /** The source file of the project. */
    private static final String MAIN = """
            #include "shape.h"

            static int distance2(struct point a, struct point b) {
                int dx = a.x - b.x;
                int dy = a.y - b.y;
                return dx * dx + dy * dy;
            }

            struct point origin(void) {
                struct point zero;
                zero.x = 0;
                zero.y = 0;
                return zero;
            }

            int main(void) {
                struct point a = origin();
                struct point *pointer = &a;
                union shape_value value;
                enum shape_kind kind = SHAPE_POINT;
                value.whole = distance2(a, origin());
                return pointer->x + value.whole + (int)kind;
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
    @DisplayName("a type that C names with its keyword is in the model")
    void keepsTheTypesThatTheKeywordNames() {
        assertTrue(model.typeByFqn("point").isPresent(),
                "the structure of the project is in the model: " + model.types());
        assertTrue(model.typeByFqn("shape_value").isPresent(),
                "the union of the project is in the model: " + model.types());
        assertTrue(model.typeByFqn("shape_kind").isPresent(),
                "the enumeration of the project is in the model: " + model.types());
    }

    @Test
    @DisplayName("a reference to a type that C names with its keyword is found")
    void findsEveryTypeReference() {
        SystemModel.ReferenceCounts types = model.referenceCounts(ReferenceKind.TYPE);
        assertEquals(types.total(), types.resolved(),
                "every type reference that the project counts is found: " + types);
        assertEquals(0, types.unresolved(),
                "the name of a type of C carries its keyword, and the type is found "
                        + "all the same: " + model.unresolvedSamples());
    }

    @Test
    @DisplayName("a member that returns a type of C returns that type")
    void statesTheTypeThatAMemberReturns() {
        assertEquals("point", member(model, "origin(0)").returnTypeFqn(),
                "a member that returns a structure of the project returns that type");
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
     * <p>The project is C, and the database says so: a file that the build
     * compiles as C is read as C, and the header that it includes is read
     * with the flags of the translation unit that holds it.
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
