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
import io.github.maijunsec.archanalyzer.core.model.Relation;
import io.github.maijunsec.archanalyzer.core.model.RelationKind;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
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
 * A call to a function of the file is a call of the project.
 *
 * <p>A function of the file has no owner: the translation unit is the file,
 * and the name of the file is not the name of a type. The frontend took the
 * spelling of the translation unit for the owner of the call, and the
 * spelling of a translation unit is the path of the file. The call was
 * then looked for under a name that begins with a path, and no member
 * carries such a name: the call was neither a relation of the model nor a
 * reference that the frontend counted.
 *
 * <p>In a C project that is almost every call there is, and the call graph
 * of the project was empty.
 */
class CxxFreeFunctionCallTest {

    /** The header of the project. */
    private static final String HEADER = """
            #pragma once

            // A function of the project.
            int declared(int x);
            """;

    /** The source file that holds the function of the header. */
    private static final String LIBRARY_SOURCE = """
            #include "lib.h"

            int declared(int x) {
                return x * 3;
            }
            """;

    /** The source file that calls. */
    private static final String MAIN = """
            #include "lib.h"
            #include <thirdparty.h>

            static int helper(int x) {
                return x + 1;
            }

            int caller(int x) {
                return helper(x) + declared(x) + thirdparty(x);
            }

            int main(void) {
                return caller(2);
            }
            """;

    /** The header of a library that the project builds against. */
    private static final String EXTERNAL_HEADER = """
            #pragma once

            // A function of a library that the project builds against.
            int thirdparty(int x);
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

        write(project.resolve("include/lib.h"), HEADER);
        write(project.resolve("src/lib.c"), LIBRARY_SOURCE);
        write(project.resolve("src/main.c"), MAIN);
        write(library.resolve("thirdparty.h"), EXTERNAL_HEADER);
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
    @DisplayName("a call to a function of the file is a call of the project")
    void linksTheCallsToTheFunctionsOfTheFile() {
        assertTrue(called("caller(1)", "helper(1)"),
                "the call to the function of the file is a call of the model: "
                        + member(model, "caller(1)").calledMethods());
        assertTrue(called("caller(1)", "declared(1)"),
                "the call to the function of the header is a call of the model: "
                        + member(model, "caller(1)").calledMethods());
        assertTrue(called("main(0)", "caller(1)"),
                "the call to the function of the file is a call of the model: "
                        + member(model, "main(0)").calledMethods());
    }

    @Test
    @DisplayName("the frontend counts the calls to the functions of the file")
    void countsTheCallsToTheFunctionsOfTheFile() {
        SystemModel.ReferenceCounts calls = model.referenceCounts(ReferenceKind.CALL);
        assertEquals(3, calls.total(),
                "the calls of the project are counted: " + calls);
        assertEquals(3, calls.resolved(),
                "the calls of the project are found: " + calls);
        assertEquals(0, calls.unresolved(),
                "the call to the function of the library is not a gap in the model: "
                        + calls + " " + model.unresolvedSamples());
    }

    @Test
    @DisplayName("the call of a file to a function of the file is a relation")
    void recordsTheCallsAsRelations() {
        assertTrue(hasRelation("caller(1)", "helper(1)"),
                "the call to the function of the file is a relation of the model: "
                        + model.relations());
        assertTrue(hasRelation("main(0)", "caller(1)"),
                "the call to the function of the file is a relation of the model: "
                        + model.relations());
    }

    /** Whether the member calls the member that the name names. */
    private boolean called(String caller, String callee) {
        return member(model, caller).calledMethods().contains(callee);
    }

    /** Whether a relation of the kind CALL joins the two members. */
    private boolean hasRelation(String source, String target) {
        for (Relation relation : model.relations()) {
            if (relation.kind() != RelationKind.CALL) {
                continue;
            }
            if (relation.source().fqn().equals(source)
                    && relation.target().fqn().equals(target)) {
                return true;
            }
        }
        return false;
    }

    /** The member with the given qualified name, wherever it belongs to. */
    private static BehaviouralNode member(SystemModel model, String fqn) {
        for (io.github.maijunsec.archanalyzer.core.model.TypeNode type : model.types()) {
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
     * <p>The library is reached through the include path, which is how a
     * real project reaches the library that it builds against.
     */
    private void writeDatabase(Path file) throws IOException {
        ObjectMapper mapper = new ObjectMapper();
        ArrayNode entries = mapper.createArrayNode();
        for (String source : List.of("src/main.c", "src/lib.c")) {
            ObjectNode entry = mapper.createObjectNode();
            entry.put("directory", json(database));
            entry.put("file", relative(project.resolve(source)));
            ArrayNode arguments = mapper.createArrayNode();
            arguments.add("cc");
            arguments.add("-std=c11");
            arguments.add("-I");
            arguments.add(json(project.resolve("include")));
            arguments.add("-I");
            arguments.add(json(library));
            arguments.add("-c");
            arguments.add(relative(project.resolve(source)));
            entry.set("arguments", arguments);
            entries.add(entry);
        }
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
