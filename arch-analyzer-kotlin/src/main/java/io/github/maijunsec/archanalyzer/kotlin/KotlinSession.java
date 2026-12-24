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

package io.github.maijunsec.archanalyzer.kotlin;

import org.jetbrains.kotlin.analyzer.AnalysisResult;
import org.jetbrains.kotlin.cli.FrontendConfigurationKeysKt;
import org.jetbrains.kotlin.cli.jvm.compiler.CliBindingTrace;
import org.jetbrains.kotlin.cli.jvm.compiler.EnvironmentConfigFiles;
import org.jetbrains.kotlin.cli.jvm.compiler.JvmPackagePartProvider;
import org.jetbrains.kotlin.cli.jvm.compiler.KotlinCoreEnvironment;
import org.jetbrains.kotlin.cli.jvm.compiler.TopDownAnalyzerFacadeForJVM;
import org.jetbrains.kotlin.com.intellij.openapi.Disposable;
import org.jetbrains.kotlin.com.intellij.openapi.util.Disposer;
import org.jetbrains.kotlin.com.intellij.psi.search.GlobalSearchScope;
import org.jetbrains.kotlin.config.CommonConfigurationKeys;
import org.jetbrains.kotlin.config.CompilerConfiguration;
import org.jetbrains.kotlin.config.LanguageVersionSettingsImpl;
import org.jetbrains.kotlin.compiler.plugin.CompilerPluginRegistrar;
import org.jetbrains.kotlin.diagnostics.KtRegisteredDiagnosticFactoriesStorage;
import org.jetbrains.kotlin.load.kotlin.PackagePartProvider;
import org.jetbrains.kotlin.psi.KtFile;
import org.jetbrains.kotlin.psi.KtPsiFactory;
import org.jetbrains.kotlin.resolve.BindingContext;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The Kotlin compiler, held open for the length of one analysis.
 *
 * <p>The frontend does not parse Kotlin itself: it asks the compiler of Kotlin
 * to do it. The compiler brings its own parser, its own type checker and its
 * own view of what a name means, and the frontend only projects what the
 * compiler says onto the model of the core.
 *
 * <p>The compiler is asked for two things. The first is the syntax tree of
 * every source file, which the frontend walks. The second is the result of the
 * analysis, which is the answer of the type checker: which type a name has,
 * which member a call reaches, which type a receiver has. The analysis is
 * the authority on types, and the frontend falls back on what the source
 * writes only when the compiler could not answer.
 *
 * <p>The analysis is optional. A project that does not compile still has a
 * syntax tree, and the frontend still projects what that tree says.
 */
public final class KotlinSession implements AutoCloseable {

    /** The name the analysis gives to the module of the analyzed sources. */
    private static final String MODULE_NAME = "archanalyzer";

    private final Disposable disposable;
    private final KotlinCoreEnvironment environment;
    private final CompilerConfiguration configuration;
    private final KtPsiFactory psiFactory;

    /** The parsed files, in the order they were read. */
    private final List<KtFile> files = new ArrayList<>();
    /** The file every parsed source came from. */
    private final Map<KtFile, Path> paths = new LinkedHashMap<>();
    /** The lines of every parsed source, read once per file. */
    private final Map<KtFile, List<String>> lines = new LinkedHashMap<>();
    /** The offset every line of a source starts at. */
    private final Map<KtFile, int[]> lineStarts = new LinkedHashMap<>();

    /** The answer of the type checker; null when the analysis could not run. */
    private BindingContext bindingContext;

    private KotlinSession(Disposable disposable,
                          KotlinCoreEnvironment environment,
                          CompilerConfiguration configuration,
                          KtPsiFactory psiFactory) {
        this.disposable = disposable;
        this.environment = environment;
        this.configuration = configuration;
        this.psiFactory = psiFactory;
    }

    /**
     * Opens the compiler and reads the given sources.
     *
     * @param sources the source files to read
     * @return the session
     */
    public static KotlinSession open(List<Path> sources) {
        Disposable disposable = Disposer.newDisposable();
        try {
            CompilerConfiguration configuration = new CompilerConfiguration();
            configuration.put(CommonConfigurationKeys.MODULE_NAME, MODULE_NAME);
            // The embeddable compiler expects the extension storage and the
            // diagnostics storage to be handed to it: it is the host that
            // decides which extensions take part in the analysis.
            FrontendConfigurationKeysKt.setExtensionsStorage(configuration,
                    new CompilerPluginRegistrar.ExtensionStorage());
            FrontendConfigurationKeysKt.setDiagnosticFactoriesStorage(configuration,
                    new KtRegisteredDiagnosticFactoriesStorage());

            KotlinCoreEnvironment environment = KotlinCoreEnvironment.createForProduction(
                    disposable, configuration, EnvironmentConfigFiles.JVM_CONFIG_FILES);
            KotlinSession session = new KotlinSession(disposable, environment, configuration,
                    new KtPsiFactory(environment.getProject()));
            session.read(sources);
            return session;
        } catch (RuntimeException ex) {
            Disposer.dispose(disposable);
            throw ex;
        }
    }

    /** Parses every source and asks the compiler to analyse them. */
    private void read(List<Path> sources) {
        for (Path source : sources) {
            String text;
            try {
                text = Files.readString(source, StandardCharsets.UTF_8);
            } catch (IOException ex) {
                throw new UncheckedIOException("could not read " + source, ex);
            }
            KtFile file = psiFactory.createFile(source.getFileName().toString(), text);
            files.add(file);
            paths.put(file, source);
            lines.put(file, readLines(source, text));
            lineStarts.put(file, lineStartsOf(text));
        }
        analyse();
    }

    private static List<String> readLines(Path source, String text) {
        List<String> out = new ArrayList<>();
        for (String line : text.split("\r\n|\r|\n", -1)) {
            out.add(line);
        }
        return out;
    }

    /**
     * Asks the compiler to type check the sources.
     *
     * <p>A failure here is not a failure of the analysis: the syntax tree is
     * already there, and the frontend falls back on the types that the source
     * writes. The reason is remembered so that the report can say which of
     * the two ways of finding a type was used.
     */
    private void analyse() {
        try {
            GlobalSearchScope scope = null;
            kotlin.jvm.functions.Function1<GlobalSearchScope, PackagePartProvider> packageParts =
                    searchScope -> new JvmPackagePartProvider(
                            LanguageVersionSettingsImpl.DEFAULT, searchScope);
            AnalysisResult result = TopDownAnalyzerFacadeForJVM.analyzeFilesWithJavaIntegration(
                    environment.getProject(),
                    files,
                    new CliBindingTrace(environment.getProject()),
                    configuration,
                    packageParts);
            if (result != null) {
                bindingContext = result.getBindingContext();
            }
        } catch (RuntimeException | LinkageError ex) {
            // The analysis is a bonus, not a requirement: the frontend works
            // on the syntax tree alone when the compiler refuses to analyse.
            bindingContext = null;
        }
    }

    /** The answer of the type checker, or null when there is none. */
    public BindingContext bindingContext() {
        return bindingContext;
    }

    /** Whether the compiler was able to type check the sources. */
    public boolean hasAnalysis() {
        return bindingContext != null;
    }

    /** The parsed files. */
    public List<KtFile> files() {
        return files;
    }

    /** The file a parsed source came from. */
    public Path pathOf(KtFile file) {
        return paths.get(file);
    }

    /** The lines of a parsed source. */
    public List<String> linesOf(KtFile file) {
        return lines.getOrDefault(file, List.of());
    }

    /**
     * The line an offset of a parsed source falls on.
     *
     * <p>The line of an offset is counted from the text of the source rather
     * than read from the document of the compiler, because a file that the
     * compiler parsed from a string has no document of its own.
     *
     * @param file   the parsed source
     * @param offset the offset in the text of the source
     * @return the line, counted from one, or -1 when it is unknown
     */
    public int lineOf(KtFile file, int offset) {
        int[] starts = lineStarts.get(file);
        if (starts == null || starts.length == 0 || offset < 0) {
            return -1;
        }
        int index = Arrays.binarySearch(starts, offset);
        if (index < 0) {
            index = -index - 2;
        }
        return index + 1;
    }

    /** The offset every line of a text starts at. */
    private static int[] lineStartsOf(String text) {
        List<Integer> starts = new ArrayList<>();
        starts.add(0);
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\n') {
                starts.add(i + 1);
            } else if (c == '\r') {
                if (i + 1 < text.length() && text.charAt(i + 1) == '\n') {
                    i++;
                }
                starts.add(i + 1);
            }
        }
        int[] out = new int[starts.size()];
        for (int i = 0; i < out.length; i++) {
            out[i] = starts.get(i);
        }
        return out;
    }

    @Override
    public void close() {
        Disposer.dispose(disposable);
    }
}
