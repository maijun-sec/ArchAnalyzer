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
 * A call through a pointer is not a call to a member of the project.
 *
 * <p>The parser reports the name that a call names, and the name of a call
 * through a pointer is the name of a variable, of a parameter or of a member
 * that holds the pointer. None of them is a member of the project, and the
 * frontend looked for them among the members of the project and found
 * nothing.
 *
 * <p>A call through a pointer names no member of the project: it is neither
 * a reference that was resolved nor a gap in the model.
 */
class CxxFunctionPointerCallTest {

    /** The source file of the project. */
    private static final String MAIN = """
            typedef int (*comparator)(const void *, const void *);

            struct holder {
                int (*callback)(int);
            };

            static int compare(const void *left, const void *right) {
                return *(const int *)left - *(const int *)right;
            }

            static int apply(comparator cmp, int left, int right) {
                return cmp(&left, &right);
            }

            static int call(struct holder *item, int value) {
                return item->callback(value);
            }

            int sorted(int left, int right) {
                return compare(&left, &right);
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
    @DisplayName("a call through a pointer is not a gap")
    void theCallsThroughAPointerAreNotGaps() {
        SystemModel.ReferenceCounts calls = model.referenceCounts(ReferenceKind.CALL);
        assertEquals(0, calls.unresolved(),
                "a call through a pointer names no member of the project: " + calls);
    }

    @Test
    @DisplayName("the calls to the functions of the project are resolved")
    void theCallsToTheFunctionsAreResolved() {
        SystemModel.ReferenceCounts calls = model.referenceCounts(ReferenceKind.CALL);
        assertTrue(calls.resolved() > 0,
                "the functions of the project are in the model: " + calls);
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
