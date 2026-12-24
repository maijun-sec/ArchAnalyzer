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
 * The compile database of a project may name its files by a relative path.
 *
 * <p>The paths of a compile database are relative to the directory that
 * holds it, and a build that writes them that way is common. The frontend
 * has to resolve them against that directory and not against the working
 * directory of the process, for the working directory of the process has
 * nothing to do with the build.
 *
 * <p>The source file has to be found among the arguments of the compiler as
 * well. libclang takes it for an argument when it is not taken out, and the
 * parse fails outright when that happens: no type and no reference at all.
 */
class CxxCompileDatabaseTest {

    /** The sample that the test copies into its own directory. */
    private static final Path SAMPLE = Path.of("src", "test", "resources", "multi");

    @TempDir
    Path workspace;

    @Test
    void readsAProjectWhoseSourcePathIsRelative() throws IOException {
        Path project = workspace.resolve("project");
        Path database = workspace.resolve("db");
        copySample(project);
        Files.createDirectories(database);
        writeDatabase(database.resolve("compile_commands.json"), project, database);

        SystemModel model = parse(project, database.resolve("compile_commands.json"));

        assertEquals(3, model.types().size(),
                "the types of the sample are in the model: " + model.types());
        assertTrue(model.typeByFqn("Shape").isPresent(),
                "the type that the header of the project declares is in the model");
        assertTrue(model.typeByFqn("Circle").isPresent(),
                "the derived type is in the model");

        SystemModel.ReferenceCounts types = model.referenceCounts(ReferenceKind.TYPE);
        assertTrue(types.total() > 0, "the frontend counts the type references it looked for");
        assertEquals(types.total(), types.resolved(),
                "every type reference of the project is found: " + types);
        assertEquals(0, model.unresolvedReferences(),
                "the project leaves no gap in the model");
    }

    /** Reads the project with the compile database that was written. */
    private SystemModel parse(Path project, Path database) {
        return new ClangFrontend().parse(new ParseRequest(
                List.of(project.toAbsolutePath()),
                List.of(),
                database.toAbsolutePath(),
                null,
                Set.of()));
    }

    /** Copies the sample of the module into the directory of the test. */
    private void copySample(Path project) throws IOException {
        Path source = SAMPLE.toAbsolutePath();
        copy(source.resolve("include"), project.resolve("include"));
        copy(source.resolve("src"), project.resolve("src"));
    }

    /** Copies a directory of the sample into the directory of the test. */
    private void copy(Path from, Path to) throws IOException {
        try (var stream = Files.walk(from)) {
            for (Path file : stream.toList()) {
                Path target = to.resolve(from.relativize(file).toString());
                if (Files.isDirectory(file)) {
                    Files.createDirectories(target);
                } else {
                    Files.createDirectories(target.getParent());
                    Files.copy(file, target);
                }
            }
        }
    }

    /**
     * Writes the compile database of the project.
     *
     * <p>The source file is named by a path that is relative to the
     * directory that holds the database, and it is written among the
     * arguments of the compiler in the same form. The frontend has to take
     * it out of the arguments, or libclang takes it for a file to compile
     * and the parse fails.
     */
    private void writeDatabase(Path file, Path project, Path database) throws IOException {
        ObjectMapper mapper = new ObjectMapper();
        ArrayNode entries = mapper.createArrayNode();
        for (String name : List.of("src/main.cpp", "src/shapes.cpp")) {
            ObjectNode entry = mapper.createObjectNode();
            entry.put("directory", json(database));
            entry.put("file", relative(database, project.resolve(name)));
            ArrayNode arguments = mapper.createArrayNode();
            arguments.add("c++");
            arguments.add("-std=c++17");
            arguments.add("-I");
            arguments.add(json(project.resolve("include")));
            arguments.add("-c");
            arguments.add(relative(database, project.resolve(name)));
            entry.set("arguments", arguments);
            entries.add(entry);
        }
        Files.writeString(file, mapper.writerWithDefaultPrettyPrinter()
                .writeValueAsString(entries), StandardCharsets.UTF_8);
    }

    /** The path of a file relative to the directory of the database. */
    private static String relative(Path base, Path file) {
        return base.toAbsolutePath().relativize(file.toAbsolutePath())
                .toString().replace('\\', '/');
    }

    /** The path of a file, as the database writes it. */
    private static String json(Path file) {
        return file.toAbsolutePath().toString().replace('\\', '/');
    }
}
