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

package io.github.maijunsec.archanalyzer.typescript;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.maijunsec.archanalyzer.core.detection.Baseline;
import io.github.maijunsec.archanalyzer.core.detection.BaselineLoader;
import io.github.maijunsec.archanalyzer.core.detection.Rule;
import io.github.maijunsec.archanalyzer.core.detection.RuleLoader;
import io.github.maijunsec.archanalyzer.core.frontend.CommentStyle;
import io.github.maijunsec.archanalyzer.core.frontend.FrontendException;
import io.github.maijunsec.archanalyzer.core.frontend.ParseRequest;
import io.github.maijunsec.archanalyzer.core.frontend.SourceExclusions;
import io.github.maijunsec.archanalyzer.core.frontend.SourceFrontend;
import io.github.maijunsec.archanalyzer.core.model.ModelImporter;
import io.github.maijunsec.archanalyzer.core.model.ModelJson;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * The skeleton that the dialects of TypeScript share.
 *
 * <p>TypeScript and JavaScript are one language with two spellings, and
 * the compiler of TypeScript reads both of them. The frontends of the
 * dialects therefore share everything: the compiler is unpacked once,
 * the extractor is run over every root of the request, the documents of the
 * roots are put together and the model of the core is read from them.
 *
 * <p>What a dialect brings of its own is small and is written by the
 * frontend itself:
 *
 * <ul>
 *   <li>the files that are sources of the dialect,</li>
 *   <li>the mode the extractor reads the dialect in,</li>
 *   <li>the rules that fit the dialect, which live in a file of their own,
 *       so that a threshold can be tuned without touching code.</li>
 * </ul>
 *
 * <p>The frontend does nothing but project the sources onto the model: it
 * computes no measure and judges nothing.
 */
public abstract class TypeScriptDialectFrontend implements SourceFrontend {

    /** The package that holds the files which are not in a directory. */
    static final String ROOT_PACKAGE = "_root";

    /** The reader of the excludes and of the model. */
    private static final ObjectMapper MAPPER = new ObjectMapper();

    /** The mode the extractor reads the dialect in. */
    protected abstract String mode();

    /** The files that are sources of the dialect. */
    protected abstract Set<String> sourceExtensions();

    /** The file that holds the rules of the dialect. */
    protected abstract String ruleResource();

    /** TypeScript and its dialects write their comments the way C does. */
    @Override
    public CommentStyle commentStyle() {
        return CommentStyle.C_LIKE;
    }

    /**
     * The rules that fit the dialect.
     *
     * <p>They live in a file of their own, because the thresholds of a
     * criterion depend on the conventions of the language.
     */
    @Override
    public List<Rule> defaultRules() {
        return defaultRules(BaselineLoader.bundled());
    }

    /**
     * The rules of the dialect, resolved against a baseline.
     *
     * @param baseline the thresholds the conditions refer to
     * @return the rules of this frontend
     */
    @Override
    public List<Rule> defaultRules(Baseline baseline) {
        try {
            return RuleLoader.loadResource(ruleResource(), baseline);
        } catch (IOException ex) {
            throw new FrontendException("could not read the rules of the " + displayName() + " frontend", ex);
        }
    }

    @Override
    public SystemModel parse(ParseRequest request) {
        List<Path> roots = request.sourceRoots();
        if (sourcesOf(roots, request).isEmpty()) {
            throw new FrontendException("no " + displayName() + " source files found under " + roots);
        }

        String runtime = TypeScriptInterpreter.locate();
        List<ModelJson.Document> documents = new ArrayList<>();
        Path workspace = null;
        try {
            workspace = TypeScriptInterpreter.unpackCompiler();
            Path script = TypeScriptInterpreter.extractScript(workspace);
            String excludes = excludesOf(request);
            for (Path root : roots) {
                Path output = Files.createTempFile("archanalyzer-typescript-", ".json");
                try {
                    TypeScriptInterpreter.run(runtime, workspace, script, root, output, excludes, mode());
                    documents.add(ModelJson.read(output));
                } finally {
                    Files.deleteIfExists(output);
                }
            }
        } catch (IOException ex) {
            throw new FrontendException("could not read the model of the " + displayName() + " project", ex);
        } finally {
            TypeScriptInterpreter.cleanUp(workspace);
        }

        SystemModel model = ModelImporter.importModel(merge(documents));
        // The frontend looks for all four kinds of reference, so that the
        // accuracy audit can tell "nothing was found" from "nothing was
        // looked for".
        model.declareAllReferenceKinds();
        // The dependencies between the packages are derived from the relations
        // of the model, so that the package metrics and the architecture
        // analysis work on the same edges as the coupling metrics.
        model.derivePackageDependencies();
        return model;
    }

    // ---- the documents of the roots -----------------------------------------

    /**
     * The model of every root, as one model.
     *
     * <p>A request may name several roots. Each of them is read on its own,
     * because the extractor walks one directory at a time, and the documents
     * are put together here. The packages come first, a parent before its
     * children, because the core reads them in that order.
     */
    ModelJson.Document merge(List<ModelJson.Document> documents) {
        Map<String, ModelJson.PackageDto> packages = new LinkedHashMap<>();
        Map<String, ModelJson.TypeDto> types = new LinkedHashMap<>();
        Set<String> relationKeys = new LinkedHashSet<>();
        List<ModelJson.RelationDto> relations = new ArrayList<>();
        Map<String, ModelJson.ReferenceCountDto> byKind = new LinkedHashMap<>();
        List<ModelJson.UnresolvedReferenceDto> unresolvedSamples = new ArrayList<>();
        int total = 0;
        int unresolved = 0;

        for (ModelJson.Document document : documents) {
            for (ModelJson.PackageDto pkg : document.packages()) {
                packages.putIfAbsent(pkg.fqn(), pkg);
            }
            for (ModelJson.TypeDto type : document.types()) {
                types.putIfAbsent(type.fqn(), type);
            }
            for (ModelJson.RelationDto relation : document.relations()) {
                String key = relation.kind() + "|" + relation.from() + "|" + relation.to();
                if (relationKeys.add(key)) {
                    relations.add(relation);
                }
            }
            if (document.references() != null) {
                total += document.references().total();
                unresolved += document.references().unresolved();
                // The kinds are kept apart, because they are resolved in
                // different ways and they fail in different ways.
                for (ModelJson.ReferenceCountDto count : document.references().byKind()) {
                    if (count.kind() == null) {
                        continue;
                    }
                    byKind.merge(count.kind(), count, TypeScriptDialectFrontend::mergeCounts);
                }
                unresolvedSamples.addAll(document.references().unresolvedSamples());
            }
        }

        List<ModelJson.PackageDto> ordered = new ArrayList<>(packages.values());
        ordered.sort(Comparator.comparingInt(TypeScriptDialectFrontend::depthOf));

        return new ModelJson.Document(ModelJson.VERSION,
                languageId() + "-analysis",
                languageId(),
                CommentStyle.C_LIKE,
                ordered,
                new ArrayList<>(types.values()),
                relations,
                new ModelJson.ReferencesDto(total, unresolved,
                        new ArrayList<>(byKind.values()), unresolvedSamples));
    }

    /**
     * The counts of one kind of reference, of two roots of a request.
     *
     * <p>The counts of the roots are added, because a root holds a part of
     * the project and the model of the project is the sum of the parts.
     */
    private static ModelJson.ReferenceCountDto mergeCounts(ModelJson.ReferenceCountDto first,
                                                           ModelJson.ReferenceCountDto second) {
        return new ModelJson.ReferenceCountDto(first.kind(),
                first.total() + second.total(),
                first.resolved() + second.resolved(),
                first.unresolved() + second.unresolved());
    }

    /** How deep a package sits in the tree of the directories. */
    private static int depthOf(ModelJson.PackageDto pkg) {
        if (ROOT_PACKAGE.equals(pkg.fqn())) {
            return 0;
        }
        return pkg.fqn().split("\\.").length;
    }

    /** The excludes of the request, as the JSON array the extractor reads. */
    private static String excludesOf(ParseRequest request) throws IOException {
        return MAPPER.writeValueAsString(new ArrayList<>(request.excludes()));
    }

    // ---- the files ------------------------------------------------------------

    /** The source files under the roots of the request. */
    private List<Path> sourcesOf(List<Path> roots, ParseRequest request) {
        List<Path> files = new ArrayList<>();
        for (Path root : roots) {
            if (Files.isDirectory(root)) {
                try (var stream = Files.walk(root)) {
                    stream.filter(Files::isRegularFile)
                           .filter(this::isSourceFile)
                           .filter(path -> !isExcluded(path, request))
                           .sorted(Comparator.comparing(Path::toString))
                           .forEach(files::add);
                } catch (IOException ex) {
                    throw new FrontendException("failed to scan " + root, ex);
                }
            } else if (Files.isRegularFile(root) && isSourceFile(root)) {
                files.add(root);
            }
        }
        return files;
    }

    private boolean isSourceFile(Path path) {
        String name = path.getFileName().toString().toLowerCase(Locale.ROOT);
        if (name.endsWith(".d.ts")) {
            return false;
        }
        return sourceExtensions().stream().anyMatch(name::endsWith);
    }

    private boolean isExcluded(Path path, ParseRequest request) {
        return SourceExclusions.isExcluded(path, request.excludes());
    }
}
