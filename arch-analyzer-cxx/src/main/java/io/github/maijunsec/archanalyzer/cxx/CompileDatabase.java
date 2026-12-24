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

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.maijunsec.archanalyzer.core.frontend.FrontendException;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The compile database of a C or C++ project.
 *
 * <p>Clang projects describe how every file is compiled in a
 * {@code compile_commands.json} file. That file is the single source of truth
 * for include paths, language standard and target, so the frontend reads it
 * instead of guessing.
 *
 * <p>Two shapes of entry are understood: the modern one with an
 * {@code arguments} array and the older one with a single {@code command}
 * line. A file that the database does not mention is compiled with the
 * default flags of its extension.
 *
 * <p>A relative path in the database is relative to the directory that
 * holds the database, and not to the working directory of the process: the
 * process parses a project that it was pointed at, and it does not run the
 * build of that project. The working directory of an entry is itself
 * relative to the directory that holds the database when it is written in
 * relative form.
 */
public final class CompileDatabase {

    /** The flags that never influence the meaning of the parsed code. */
    private static final List<String> IGNORED_FLAGS = List.of(
            "-c", "-S", "-MD", "-MMD", "-M", "-MM", "-pipe", "-fsyntax-only");

    private final Map<Path, List<String>> flagsByFile = new LinkedHashMap<>();

    private CompileDatabase() {
    }

    /** Reads a compile database, or returns an empty one when there is none. */
    public static CompileDatabase load(Path file) {
        CompileDatabase database = new CompileDatabase();
        if (file == null) {
            return database;
        }
        if (!Files.isRegularFile(file)) {
            throw new FrontendException("the compile database does not exist: " + file);
        }
        try {
            JsonNode root = new ObjectMapper().readTree(file.toFile());
            if (!root.isArray()) {
                throw new FrontendException(
                        "the compile database must hold a list of entries: " + file);
            }
            for (JsonNode entry : root) {
                database.add(entry, file);
            }
        } catch (IOException ex) {
            throw new FrontendException("failed to read the compile database " + file, ex);
        }
        return database;
    }

    private void add(JsonNode entry, Path databaseFile) {
        String fileName = entry.path("file").asText(null);
        if (fileName == null || fileName.isBlank()) {
            return;
        }
        // The directory that holds the database: the base of every relative
        // path in it.
        Path base = baseOf(databaseFile);
        // The working directory of the compilation. A relative one is
        // relative to the directory that holds the database.
        String directoryText = entry.path("directory").asText(null);
        Path working = directoryText == null || directoryText.isBlank()
                ? base
                : Path.of(directoryText);
        if (!working.isAbsolute()) {
            working = base.resolve(working);
        }
        working = working.toAbsolutePath().normalize();
        // The source file. A relative path is relative to the directory that
        // holds the database, which is what the specification of the format
        // says. It is not resolved against the working directory of the
        // process, for that directory has nothing to do with the build.
        Path source = Path.of(fileName);
        if (source.isAbsolute()) {
            source = source.toAbsolutePath().normalize();
        } else {
            source = base.resolve(source).toAbsolutePath().normalize();
            // A build that writes the source relative to the directory that
            // it compiles in is common enough: the file is taken from there
            // when the database does not hold it.
            Path inWorkingDirectory = working.resolve(source).toAbsolutePath().normalize();
            if (!Files.exists(source) && Files.exists(inWorkingDirectory)) {
                source = inWorkingDirectory;
            }
        }

        List<String> arguments = new ArrayList<>();
        JsonNode argumentArray = entry.get("arguments");
        if (argumentArray != null && argumentArray.isArray()) {
            for (JsonNode argument : argumentArray) {
                arguments.add(argument.asText());
            }
        } else {
            String command = entry.path("command").asText(null);
            if (command != null) {
                arguments.addAll(splitCommand(command));
            }
        }
        flagsByFile.put(source, clean(arguments, source, base, working));
    }

    /**
     * The flags of one file.
     *
     * <p>The compiler itself, the output file and the source file are removed:
     * libclang parses the file that the caller names, and it never writes an
     * object file.
     */
    private List<String> clean(List<String> arguments, Path source,
                              Path base, Path working) {
        List<String> flags = new ArrayList<>();
        for (int i = 0; i < arguments.size(); i++) {
            String argument = arguments.get(i);
            if (i == 0) {
                continue;
            }
            if (IGNORED_FLAGS.contains(argument)) {
                continue;
            }
            if (argument.equals("-o") || argument.equals("-MF") || argument.equals("-MT")) {
                i++;
                continue;
            }
            if (argument.startsWith("-o") && argument.length() > 2) {
                continue;
            }
            if (namesTheSource(argument, source, base, working)) {
                continue;
            }
            flags.add(argument);
        }
        return flags;
    }

    /**
     * Whether an argument names the source file of the entry.
     *
     * <p>An argument that begins with a dash is a flag of the compiler and
     * never a path. The include path is often written together with its
     * flag, as in {@code -I/usr/include}, and the whole of it is not a path
     * that the file system knows: a build that writes it that way would
     * break the whole analysis.
     *
     * <p>A relative path is compared in both of the places that a
     * relative path may be written in: the working directory of the
     * compilation and the directory that holds the database. Neither of
     * them is the working directory of the process.
     */
    private boolean namesTheSource(String argument, Path source,
                                  Path base, Path working) {
        if (argument.isBlank() || argument.startsWith("-")) {
            return false;
        }
        try {
            Path given = Path.of(argument);
            if (given.isAbsolute()) {
                return given.normalize().equals(source);
            }
            // A relative path of the command line is relative to the
            // directory that the compilation runs in, and the paths of the
            // database are relative to the directory that holds it. Neither
            // of them is the working directory of the process.
            return working.resolve(given).normalize().equals(source)
                    || base.resolve(given).normalize().equals(source);
        } catch (InvalidPathException ex) {
            return false;
        }
    }

    /**
     * The directory that holds the compile database.
     *
     * <p>Every relative path of the database is relative to it.
     */
    private static Path baseOf(Path databaseFile) {
        Path parent = databaseFile.toAbsolutePath().normalize().getParent();
        return parent != null ? parent : Path.of(".").toAbsolutePath().normalize();
    }

    /** Splits a command line into its arguments, keeping quoted parts together. */
    static List<String> splitCommand(String command) {
        List<String> arguments = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean quoted = false;
        char quote = 0;
        for (int i = 0; i < command.length(); i++) {
            char c = command.charAt(i);
            if (quoted) {
                if (c == quote) {
                    quoted = false;
                } else {
                    current.append(c);
                }
            } else if (c == '"' || c == '\'') {
                quoted = true;
                quote = c;
            } else if (Character.isWhitespace(c)) {
                if (!current.isEmpty()) {
                    arguments.add(current.toString());
                    current.setLength(0);
                }
            } else {
                current.append(c);
            }
        }
        if (!current.isEmpty()) {
            arguments.add(current.toString());
        }
        return arguments;
    }

    /**
     * The flags used to parse one file.
     *
     * <p>A file that the database knows gets exactly the flags of its entry.
     * A file that it does not know gets the defaults of its extension, so that
     * a project without a compile database still analyses.
     */
    public List<String> flagsFor(Path source) {
        Path key = source.toAbsolutePath().normalize();
        List<String> flags = flagsByFile.get(key);
        if (flags != null) {
            return flags;
        }
        return defaultFlags(source);
    }

    /** Whether the database knows the given file. */
    public boolean knows(Path source) {
        return flagsByFile.containsKey(source.toAbsolutePath().normalize());
    }

    /** The number of entries. */
    public int size() {
        return flagsByFile.size();
    }

    /** The default flags of a file, based on its extension. */
    public static List<String> defaultFlags(Path source) {
        String name = source.getFileName().toString().toLowerCase(java.util.Locale.ROOT);
        if (name.endsWith(".c")) {
            return new ArrayList<>(List.of("-xc", "-std=c11"));
        }
        if (name.endsWith(".m") || name.endsWith(".mm")) {
            return new ArrayList<>(List.of("-xobjective-c"));
        }
        return new ArrayList<>(List.of("-xc++", "-std=c++17"));
    }
}
