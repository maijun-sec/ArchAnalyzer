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
 * A name that the compiler provides is not a name of the project.
 *
 * <p>The compiler builds a number of functions into the program, and it
 * gives them a name that begins with {@code __builtin_}. The type that
 * carries the arguments of a function that is written with a variable
 * number of them belongs to the compiler as well, and no file declares it.
 * Neither of them is a part of the model of a project, and a reference to
 * one of them is not a reference that went unresolved.
 */
class CxxCompilerBuiltinTest {

    /** The source file of the project. */
    private static final String MAIN = """
            int helper(int value) {
                return value;
            }

            __builtin_va_list forward() {
                __builtin_va_list args;
                return args;
            }

            int total(int count, ...) {
                int sum = 0;
                __builtin_va_list args;
                __builtin_va_start(args, count);
                if (__builtin_expect(sum > 0, 1)) {
                    sum += 1;
                }
                __builtin_va_end(args);
                return sum + helper(count);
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
    @DisplayName("a call to a function of the compiler is not a gap")
    void theFunctionsOfTheCompilerAreNotGaps() {
        SystemModel.ReferenceCounts calls = model.referenceCounts(ReferenceKind.CALL);
        assertEquals(0, calls.unresolved(),
                "the model does not look for the functions of the compiler: " + calls);
    }

    @Test
    @DisplayName("a type of the compiler is not a gap")
    void theTypesOfTheCompilerAreNotGaps() {
        SystemModel.ReferenceCounts types = model.referenceCounts(ReferenceKind.TYPE);
        assertEquals(0, types.unresolved(),
                "no file of the project declares the type of the compiler: " + types);
    }

    @Test
    @DisplayName("the functions of the project are in the model")
    void theFunctionsOfTheProjectAreKept() {
        assertTrue(hasMember("total"),
                "the function of the project is in the model");
        SystemModel.ReferenceCounts calls = model.referenceCounts(ReferenceKind.CALL);
        assertTrue(calls.resolved() > 0,
                "the call to the function of the project is resolved: " + calls);
    }

    /** Whether the model holds a member with the given name. */
    private boolean hasMember(String name) {
        for (PackageNode pkg : model.packages()) {
            for (BehaviouralNode member : pkg.members()) {
                if (member.simpleName().equals(name)) {
                    return true;
                }
            }
        }
        return false;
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
        // The target is the one of a C library of a system that has its own
        // type for the arguments of a function that is written with a
        // variable number of them: the type belongs to the compiler there,
        // and no file declares it.
        arguments.add("-target");
        arguments.add("x86_64-linux-musl");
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