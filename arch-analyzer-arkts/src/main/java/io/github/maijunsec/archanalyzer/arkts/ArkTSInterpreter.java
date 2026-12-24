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

package io.github.maijunsec.archanalyzer.arkts;

import io.github.maijunsec.archanalyzer.core.frontend.FrontendException;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;

/**
 * Finds Node and runs the model extractor with it.
 *
 * <p>ArkTS has an authoritative parser already: the compiler of
 * OpenHarmony, which is a fork of the compiler of TypeScript that knows the
 * ETS paradigm. The frontend therefore does not parse ArkTS itself, it asks
 * the compiler to do it. The compiler is vendored in the tree of the
 * repository and it is shipped inside the jar of the frontend, so no
 * installation of node modules is needed, but a runtime of Node is.
 *
 * <p>The runtime is looked up in this order:
 *
 * <ol>
 *   <li>the {@code archanalyzer.node} system property,</li>
 *   <li>the {@code ARCHANALYZER_NODE} environment variable,</li>
 *   <li>{@code node} on the path,</li>
 *   <li>{@code nodejs} on the path.</li>
 * </ol>
 *
 * <p>The compiler and the script are unpacked into a temporary directory
 * before the run: the script is read from the classpath, so that the frontend
 * works from a jar and does not depend on where the sources happen to live.
 */
public final class ArkTSInterpreter {

    /** System property that overrides the location of the runtime. */
    public static final String PATH_PROPERTY = "archanalyzer.node";

    /** Environment variable that overrides the location of the runtime. */
    public static final String PATH_ENV = "ARCHANALYZER_NODE";

    /** Where the model extractor lives on the classpath. */
    static final String SCRIPT_RESOURCE = "/io/github/maijunsec/archanalyzer/arkts/arkts_model.js";

    /** Where the script that asks the compiler for its version lives. */
    static final String VERSION_RESOURCE = "/io/github/maijunsec/archanalyzer/arkts/compiler_version.js";

    /** Where the compiler lives inside the jar of the frontend. */
    static final String COMPILER_ROOT = "io/github/maijunsec/archanalyzer/arkts/compiler/";

    /** The file that shows that the compiler is on the classpath. */
    static final String COMPILER_MARKER = "/" + COMPILER_ROOT + "lib/typescript.js";

    /** The name the compiler is required under, as a node module. */
    static final String MODULE_NAME = "@ohos/typescript";

    /**
     * The files of the compiler that the extractor needs.
     *
     * <p>The bundle of the compiler is self contained: it carries the parser,
     * the printer and the services, and it needs nothing else to read a
     * source file.
     */
    private static final List<String> COMPILER_FILES = List.of("package.json", "lib/typescript.js");

    /** The names of the libraries of the language all start with this. */
    private static final String LIBRARY_PREFIX = "lib/lib.";

    /** The names of the libraries of the language all end with this. */
    private static final String LIBRARY_SUFFIX = ".d.ts";

    /** The names that are tried when nothing is configured. */
    private static final List<String> COMMANDS = List.of("node", "nodejs");

    /** How long a runtime gets to answer a question. */
    private static final long PROBE_TIMEOUT_SECONDS = 20;

    private ArkTSInterpreter() {
    }

    /** The runtime to use, or a failure that says how to configure one. */
    public static String locate() {
        List<String> candidates = candidates();
        List<String> tried = new ArrayList<>();
        String lastError = null;
        for (String candidate : candidates) {
            tried.add(candidate);
            String error = probe(candidate);
            if (error == null) {
                return candidate;
            }
            lastError = error;
        }
        throw new FrontendException("no usable Node runtime was found. Set the system property "
                + PATH_PROPERTY + " or the environment variable " + PATH_ENV
                + " to the full path of a Node runtime, or put 'node' on the path. Tried: "
                + tried + (lastError == null ? "" : ". Last error: " + lastError));
    }

    /** Whether a runtime can be used on this machine. */
    public static boolean isAvailable() {
        try {
            locate();
            return true;
        } catch (RuntimeException ex) {
            return false;
        }
    }

    /** The candidate runtimes, in the order they are tried. */
    static List<String> candidates() {
        List<String> out = new ArrayList<>();
        add(out, System.getProperty(PATH_PROPERTY));
        add(out, System.getenv(PATH_ENV));
        out.addAll(COMMANDS);
        return out;
    }

    private static void add(List<String> candidates, String value) {
        if (value == null || value.isBlank()) {
            return;
        }
        String trimmed = value.trim();
        if (!candidates.contains(trimmed)) {
            candidates.add(trimmed);
        }
    }

    /**
     * Asks the candidate for its version.
     *
     * @return null when the candidate is a runtime, otherwise why it is not
     */
    private static String probe(String candidate) {
        try {
            ProcessBuilder builder = new ProcessBuilder(candidate, "--version");
            builder.redirectOutput(ProcessBuilder.Redirect.DISCARD);
            builder.redirectError(ProcessBuilder.Redirect.DISCARD);
            Process process = builder.start();
            if (!process.waitFor(PROBE_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                return "the runtime did not answer";
            }
            if (process.exitValue() != 0) {
                return "the command failed with exit code " + process.exitValue();
            }
            return null;
        } catch (IOException ex) {
            return ex.getMessage();
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return "the wait was interrupted";
        }
    }

    /**
     * Unpacks the compiler into a temporary directory.
     *
     * <p>The compiler is laid out as a node module, so that the extractor can
     * require it the way it requires any other module.
     *
     * @return the temporary directory that holds the workspace
     */
    static Path unpackCompiler() {
        try {
            Path workspace = Files.createTempDirectory("archanalyzer-arkts-");
            Path packageDir = workspace.resolve("node_modules")
                    .resolve(MODULE_NAME.substring(0, MODULE_NAME.indexOf('/')))
                    .resolve(MODULE_NAME.substring(MODULE_NAME.indexOf('/') + 1));
            Files.createDirectories(packageDir);
            URL marker = ArkTSInterpreter.class.getResource(COMPILER_MARKER);
            if (marker == null) {
                throw new FrontendException("the ArkTS compiler is missing from the classpath: "
                        + COMPILER_MARKER);
            }
            if ("file".equals(marker.getProtocol())) {
                unpackFromDirectory(marker, packageDir);
            } else if ("jar".equals(marker.getProtocol())) {
                unpackFromJar(marker, packageDir);
            } else {
                throw new FrontendException("the ArkTS compiler cannot be read from a "
                        + marker.getProtocol() + " resource");
            }
            return workspace;
        } catch (IOException | URISyntaxException ex) {
            throw new FrontendException("could not unpack the ArkTS compiler", ex);
        }
    }

    /** Copies the compiler out of a directory, which is the case of a build. */
    private static void unpackFromDirectory(URL marker, Path packageDir) throws IOException, URISyntaxException {
        Path base = Paths.get(marker.toURI()).getParent().getParent();
        for (String relative : COMPILER_FILES) {
            copyIfPresent(base, packageDir, relative);
        }
        // The libraries of the language are copied as well: the checker needs
        // to know the types of the language, or every type of the project
        // falls back to "any".
        Path libDirectory = base.resolve("lib");
        if (Files.isDirectory(libDirectory)) {
            try (DirectoryStream<Path> stream =
                         Files.newDirectoryStream(libDirectory, "lib.*.d.ts")) {
                for (Path source : stream) {
                    copyIfPresent(base, packageDir, "lib/" + source.getFileName());
                }
            }
        }
    }

    /** Copies one file of the compiler, when it is there. */
    private static void copyIfPresent(Path base, Path packageDir, String relative) throws IOException {
        Path source = base.resolve(relative.replace('/', File.separatorChar));
        if (!Files.isRegularFile(source)) {
            return;
        }
        Path destination = packageDir.resolve(relative.replace('/', File.separatorChar));
        Files.createDirectories(destination.getParent());
        Files.copy(source, destination, StandardCopyOption.REPLACE_EXISTING);
    }

    /** Copies the compiler out of a jar, which is the case of a dependency. */
    private static void unpackFromJar(URL marker, Path packageDir) throws IOException {
        String specification = marker.toString();
        int separator = specification.indexOf("!/");
        if (separator < 0) {
            throw new FrontendException("the ArkTS compiler is packed in an unreadable jar: "
                    + specification);
        }
        Path jar = Paths.get(URI.create(specification.substring("jar:".length(), separator)));
        try (JarFile file = new JarFile(jar.toFile())) {
            Enumeration<JarEntry> entries = file.entries();
            while (entries.hasMoreElements()) {
                JarEntry entry = entries.nextElement();
                String name = entry.getName();
                if (entry.isDirectory() || !name.startsWith(COMPILER_ROOT)) {
                    continue;
                }
                String relative = name.substring(COMPILER_ROOT.length());
                if (!COMPILER_FILES.contains(relative) && !isLibrary(relative)) {
                    continue;
                }
                Path destination = packageDir.resolve(relative.replace('/', File.separatorChar));
                Files.createDirectories(destination.getParent());
                try (InputStream in = file.getInputStream(entry)) {
                    Files.copy(in, destination, StandardCopyOption.REPLACE_EXISTING);
                }
            }
        }
    }

    /**
     * Whether the file is a library of the language.
     *
     * <p>The libraries of the language are the declarations of the types that
     * the language itself offers. The checker needs them, because a type of
     * the language that is unknown is a type that is wrong.
     */
    private static boolean isLibrary(String relative) {
        return relative.startsWith(LIBRARY_PREFIX) && relative.endsWith(LIBRARY_SUFFIX);
    }

    /**
     * Copies the model extractor out of the classpath.
     *
     * @param workspace the temporary directory of the run
     * @return the script that has to be run
     */
    static Path extractScript(Path workspace) {
        return extractResource(workspace, SCRIPT_RESOURCE, "arkts_model.js");
    }

    /**
     * Copies a script of the classpath into the workspace.
     *
     * @param workspace the temporary directory of the run
     * @param resource  the script on the classpath
     * @param name      the name the script takes in the workspace
     * @return the script that has to be run
     */
    private static Path extractResource(Path workspace, String resource, String name) {
        InputStream in = ArkTSInterpreter.class.getResourceAsStream(resource);
        if (in == null) {
            throw new FrontendException("the ArkTS model extractor is missing from the classpath: "
                    + resource);
        }
        try (in) {
            Path script = workspace.resolve(name);
            Files.copy(in, script, StandardCopyOption.REPLACE_EXISTING);
            return script;
        } catch (IOException ex) {
            throw new FrontendException("could not unpack " + resource, ex);
        }
    }

    /**
     * Runs the model extractor over one source root.
     *
     * @param runtime  the runtime that runs the script
     * @param workspace the temporary directory that holds the compiler
     * @param script    the unpacked model extractor
     * @param root      the directory to walk
     * @param output    the file the model is written to
     * @param excludes  the JSON array of the path fragments to skip
     * @throws FrontendException when the extractor fails
     */
    static void run(String runtime,
                    Path workspace,
                    Path script,
                    Path root,
                    Path output,
                    String excludes) {
        ProcessBuilder builder = new ProcessBuilder(
                runtime, script.toString(), root.toString(), output.toString());
        // The extractor requires the compiler as a node module. The path is
        // set as well, so that the module is found even when the runtime
        // resolves the modules differently.
        builder.environment().put("NODE_PATH", workspace.resolve("node_modules").toString());
        // The fragments to skip travel through the environment and not
        // through the command line: the command line of Windows does not
        // carry a JSON array from one program to another, because the quotes
        // of the array are lost on the way.
        builder.environment().put("ARCHANALYZER_EXCLUDES", excludes);
        builder.redirectOutput(ProcessBuilder.Redirect.DISCARD);
        Process process;
        try {
            process = builder.start();
        } catch (IOException ex) {
            throw new FrontendException("could not run " + runtime
                    + " to read the ArkTS project " + root, ex);
        }
        String stderr;
        try (InputStream errors = process.getErrorStream()) {
            stderr = new String(errors.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException ex) {
            stderr = "";
        }
        int exit;
        try {
            exit = process.waitFor();
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new FrontendException("the reading of " + root + " was interrupted", ex);
        }
        if (exit != 0) {
            throw new FrontendException("the ArkTS model extractor failed for " + root
                    + " with exit code " + exit
                    + (stderr.isBlank() ? "" : ": " + stderr.strip()));
        }
    }

    /**
     * The version of the compiler of ArkTS that travels with the frontend.
     *
     * <p>The compiler is asked itself, in the very layout the extractor
     * requires it in, so that the answer comes from the compiler the model
     * is read with and not from a file that lies about it.
     *
     * @return the version the compiler reports
     */
    public static String compilerVersion() {
        String runtime = locate();
        Path workspace = unpackCompiler();
        try {
            Path script = extractResource(workspace, VERSION_RESOURCE, "compiler_version.js");
            ProcessBuilder builder = new ProcessBuilder(runtime, script.toString());
            builder.environment().put("NODE_PATH", workspace.resolve("node_modules").toString());
            Process process;
            try {
                process = builder.start();
            } catch (IOException ex) {
                throw new FrontendException("could not run " + runtime
                        + " to ask the ArkTS compiler for its version", ex);
            }
            String output;
            try (InputStream stream = process.getInputStream()) {
                output = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
            } catch (IOException ex) {
                output = "";
            }
            int exit;
            try {
                exit = process.waitFor();
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                throw new FrontendException("the reading of the version of the compiler was interrupted", ex);
            }
            if (exit != 0) {
                throw new FrontendException("the ArkTS compiler did not report its version"
                        + " (exit code " + exit + ")");
            }
            return output.trim();
        } finally {
            cleanUp(workspace);
        }
    }

    /**
     * Removes the temporary directory of a run.
     *
     * <p>The directory holds a copy of the compiler and of the script. It is
     * in the temporary directory of the system and it holds nothing, so a
     * failure to remove it is not worth a report.
     */
    static void cleanUp(Path workspace) {
        if (workspace == null) {
            return;
        }
        try {
            deleteTree(workspace);
        } catch (IOException ex) {
            // The temporary file is left behind; it is in the temporary
            // directory of the system and it does not hold anything.
        }
    }

    private static void deleteTree(Path path) throws IOException {
        if (!Files.exists(path)) {
            return;
        }
        try (var walk = Files.walk(path)) {
            for (Path entry : walk.sorted(java.util.Comparator.reverseOrder()).toList()) {
                Files.deleteIfExists(entry);
            }
        }
    }
}
