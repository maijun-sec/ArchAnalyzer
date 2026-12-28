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

/**
 * The owner of an attribute is the type that declares it.
 *
 * <p>The name of a declaration may change with the macros of the build: a
 * header that is read on its own does not have the macros that the file
 * that includes it defines, and the type it declares is then another type in
 * the model. The members of the type are in the reading that has the
 * declaration of the file, and the references find the reading that has the
 * name.
 *
 * <p>The place where a declaration stands does not change with the macros of
 * the build, and it is what tells one declaration from another. The file
 * that holds the declaration is named in one way as well: the build reaches
 * a header through an include path of its own, and the parser hands out the
 * path in the spelling of that path, while the same header read on its own
 * carries the spelling of the file system.
 */
class CxxRenamedDeclarationTest {

    /** The header that declares the type. */
    private static final String INNER = """
            struct inner {
                int value;
            };
            """;

    /** The header that renames the type before it declares it. */
    private static final String OUTER = """
            #define inner renamed
            #include <inner.h>
            """;

    /** The source file of the project. */
    private static final String MAIN = """
            #include <outer.h>

            int read(struct renamed *item) {
                return item->value;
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

        write(project.resolve("include/inner.h"), INNER);
        write(project.resolve("include/outer.h"), OUTER);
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
    @DisplayName("the attribute of a renamed declaration is resolved")
    void theAttributeOfARenamedDeclarationIsResolved() {
        SystemModel.ReferenceCounts fields = model.referenceCounts(ReferenceKind.FIELD);
        assertEquals(0, fields.unresolved(),
                "the type that declares the attribute is the one that holds it: " + fields);
    }

    @Test
    @DisplayName("the read of the attribute is looked for")
    void theReadOfTheAttributeIsLookedFor() {
        SystemModel.ReferenceCounts fields = model.referenceCounts(ReferenceKind.FIELD);
        assertEquals(1, fields.total(),
                "the read of the attribute is a reference of the model: " + fields);
    }

    /** Writes a file. */
    private void write(Path file, String content) throws IOException {
        Files.createDirectories(file.getParent());
        Files.writeString(file, content, StandardCharsets.UTF_8);
    }

    /**
     * Writes the compile database of the project.
     *
     * <p>The project is C, and the database says so. The header that holds
     * the type is reached through an include path of the build, the way a
     * build reaches it.
     */
    private void writeDatabase(Path file) throws IOException {
        ObjectMapper mapper = new ObjectMapper();
        ArrayNode entries = mapper.createArrayNode();
        ObjectNode entry = mapper.createObjectNode();
        entry.put("directory", json(workspace));
        entry.put("file", json(project.resolve("src/a_user.c")));
        ArrayNode arguments = mapper.createArrayNode();
        arguments.add("cc");
        arguments.add("-std=c11");
        arguments.add("-c");
        arguments.add(json(project.resolve("src/a_user.c")));
        arguments.add("-I" + json(project.resolve("include")));
        entry.set("arguments", arguments);
        entries.add(entry);
        Files.writeString(file, mapper.writerWithDefaultPrettyPrinter()
                .writeValueAsString(entries), StandardCharsets.UTF_8);
    }

    /** The path of a file, as the database writes it. */
    private static String json(Path file) {
        return file.toAbsolutePath().toString().replace('\\', '/');
    }
}