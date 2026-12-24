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

package io.github.maijunsec.archanalyzer.python;

import io.github.maijunsec.archanalyzer.core.frontend.FrontendException;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Finds the Python interpreter and runs the fact extractor with it.
 *
 * <p>Python has an authoritative parser already: the one that runs the code.
 * The frontend therefore does not parse Python itself, it asks CPython to do
 * it. That means a real interpreter has to be found, and this class is where
 * that happens.
 *
 * <p>The interpreter is looked up in this order:
 *
 * <ol>
 *   <li>the {@code archanalyzer.python} system property,</li>
 *   <li>the {@code ARCHANALYZER_PYTHON} environment variable,</li>
 *   <li>{@code python} on the path,</li>
 *   <li>{@code python3} on the path.</li>
 * </ol>
 *
 * <p>Every candidate is asked for its version, so that the Windows
 * application alias of {@code python3} - which exists but is not an
 * interpreter - is passed over instead of failing the run.
 */
public final class PythonInterpreter {

    /** System property that overrides the interpreter location. */
    public static final String PATH_PROPERTY = "archanalyzer.python";

    /** Environment variable that overrides the interpreter location. */
    public static final String PATH_ENV = "ARCHANALYZER_PYTHON";

    /** Where the fact extractor lives on the classpath. */
    static final String SCRIPT_RESOURCE = "/io/github/maijunsec/archanalyzer/python/ast_dump.py";

    /** The names that are tried when nothing is configured. */
    private static final List<String> COMMANDS = List.of("python", "python3");

    /** How long an interpreter gets to answer a question. */
    private static final long PROBE_TIMEOUT_SECONDS = 20;

    private PythonInterpreter() {
    }

    /** The interpreter to use, or a failure that says how to configure one. */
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
        throw new FrontendException("no usable Python interpreter was found. Set the system property "
                + PATH_PROPERTY + " or the environment variable " + PATH_ENV
                + " to the full path of a Python 3 interpreter, or put 'python' on the path. Tried: "
                + tried + (lastError == null ? "" : ". Last error: " + lastError));
    }

    /** Whether an interpreter can be used on this machine. */
    public static boolean isAvailable() {
        try {
            locate();
            return true;
        } catch (RuntimeException ex) {
            return false;
        }
    }

    /** The candidate interpreters, in the order they are tried. */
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
     * @return null when the candidate is an interpreter, otherwise why it is not
     */
    private static String probe(String candidate) {
        try {
            ProcessBuilder builder = new ProcessBuilder(candidate, "--version");
            builder.redirectOutput(ProcessBuilder.Redirect.DISCARD);
            builder.redirectError(ProcessBuilder.Redirect.DISCARD);
            Process process = builder.start();
            if (!process.waitFor(PROBE_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                return "the interpreter did not answer";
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
     * Copies the fact extractor out of the classpath.
     *
     * <p>The script is read from the classpath rather than from the source tree,
     * so that the frontend works from a jar and does not depend on where the
     * sources happen to live.
     */
    static Path extractScript() {
        InputStream in = PythonInterpreter.class.getResourceAsStream(SCRIPT_RESOURCE);
        if (in == null) {
            throw new FrontendException("the Python fact extractor is missing from the classpath: "
                    + SCRIPT_RESOURCE);
        }
        try (in) {
            Path script = Files.createTempFile("archanalyzer-ast-dump-", ".py");
            Files.copy(in, script, StandardCopyOption.REPLACE_EXISTING);
            return script;
        } catch (IOException ex) {
            throw new FrontendException("could not unpack the Python fact extractor", ex);
        }
    }

    /**
     * Runs the fact extractor over one source root.
     *
     * @param interpreter the interpreter to run
     * @param script      the unpacked fact extractor
     * @param root        the directory to walk
     * @param output      the file the facts are written to
     * @throws FrontendException when the extractor fails
     */
    static void run(String interpreter, Path script, Path root, Path output) {
        ProcessBuilder builder = new ProcessBuilder(
                interpreter, script.toString(), root.toString(), output.toString());
        builder.redirectOutput(ProcessBuilder.Redirect.DISCARD);
        Process process;
        try {
            process = builder.start();
        } catch (IOException ex) {
            throw new FrontendException("could not run " + interpreter
                    + " to extract the facts of " + root, ex);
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
            throw new FrontendException("the extraction of " + root + " was interrupted", ex);
        }
        if (exit != 0) {
            throw new FrontendException("the Python fact extractor failed for " + root
                    + " with exit code " + exit
                    + (stderr.isBlank() ? "" : ": " + stderr.strip()));
        }
    }
}
