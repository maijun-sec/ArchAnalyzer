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
 * The ArkTS frontend: reads the sources of an ArkTS project with the
 * official ArkTS compiler of OpenHarmony and projects them onto the
 * language-agnostic core model.
 *
 * <p>ArkTS is not a dialect of TypeScript that a reader of TypeScript can
 * make sense of: the language has a construct of its own, the component,
 * which is written with the keyword {@code struct}, and it has the
 * decorators of the language of the user interface, which say what a
 * declaration is for. The compiler of ArkTS knows both of them, and this
 * frontend uses that compiler rather than the compiler of TypeScript, so
 * that the model holds the components as the components they are.
 *
 * <p>The mapping onto the model is the following.
 *
 * <ul>
 *   <li>a directory becomes a package, the same way it does in C and C++;</li>
 *   <li>a component becomes a type of the kind {@code STRUCT}, a class
 *       becomes a class, an interface becomes an interface and an enum
 *       becomes an enum;</li>
 *   <li>a type alias that writes the type out becomes a type of the kind
 *       {@code STRUCT}, and one that names a type that is named elsewhere is
 *       expanded into that type, the way a typedef of C is expanded;</li>
 *   <li>a field of a component or of a class becomes an attribute, and so
 *       does a parameter of a constructor that declares a property;</li>
 *   <li>a method, a constructor and an accessor become members;</li>
 *   <li>a variable that stands at file scope becomes a field of its package,
 *       the global variable of that package, and a member that reads it
 *       becomes an edge of a global access;</li>
 *   <li>a base class becomes an inheritance edge;</li>
 *   <li>a call becomes a call edge and an attribute access becomes a data
 *       access.</li>
 * </ul>
 *
 * <p>The frontend does nothing but project the sources onto the model: it
 * computes no measure and judges nothing.
 */
public final class ArkTSFrontend implements SourceFrontend {

    /** The package that holds the files which are not in a directory. */
    static final String ROOT_PACKAGE = "_root";

    /** The reader of the excludes and of the model. */
    private static final ObjectMapper MAPPER = new ObjectMapper();

    /**
     * The files that are sources of the language.
     *
     * <p>A project of ArkTS may hold TypeScript files as well: the language
     * of OpenHarmony is a branch of TypeScript, and a mixed project writes
     * part of its code in ".ts".
     */
    private static final Set<String> SOURCE_EXTENSIONS = Set.of(".ets", ".ts");

    /** The file that holds the rules of the language. */
    private static final String RULE_RESOURCE = "/rules/arkts-flaws.yml";

    @Override
    public String languageId() {
        return "arkts";
    }

    @Override
    public String displayName() {
        return "ArkTS (ArkTS compiler)";
    }

    /** ArkTS is written with braces and with the comments of C. */
    @Override
    public CommentStyle commentStyle() {
        return CommentStyle.C_LIKE;
    }

    /**
     * The rules that fit the language.
     *
     * <p>They live in a file of their own, because the thresholds of a
     * criterion depend on the conventions of the language.
     */
    @Override
    public List<Rule> defaultRules() {
        return defaultRules(BaselineLoader.bundled());
    }

    /**
     * The rules of ArkTS, resolved against a baseline.
     *
     * @param baseline the thresholds the conditions refer to
     * @return the rules of this frontend
     */
    @Override
    public List<Rule> defaultRules(Baseline baseline) {
        try {
            return RuleLoader.loadResource(RULE_RESOURCE, baseline);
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

        String runtime = ArkTSInterpreter.locate();
        List<ModelJson.Document> documents = new ArrayList<>();
        Path workspace = null;
        try {
            workspace = ArkTSInterpreter.unpackCompiler();
            Path script = ArkTSInterpreter.extractScript(workspace);
            String excludes = excludesOf(request);
            for (Path root : roots) {
                Path output = Files.createTempFile("archanalyzer-arkts-", ".json");
                try {
                    ArkTSInterpreter.run(runtime, workspace, script, root, output, excludes);
                    documents.add(ModelJson.read(output));
                } finally {
                    Files.deleteIfExists(output);
                }
            }
        } catch (IOException ex) {
            throw new FrontendException("could not read the model of the " + displayName() + " project", ex);
        } finally {
            ArkTSInterpreter.cleanUp(workspace);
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
                    byKind.merge(count.kind(), count, ArkTSFrontend::mergeCounts);
                }
                unresolvedSamples.addAll(document.references().unresolvedSamples());
            }
        }

        List<ModelJson.PackageDto> ordered = new ArrayList<>(packages.values());
        ordered.sort(Comparator.comparingInt(ArkTSFrontend::depthOf));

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

    /**
     * Whether the file is a source of ArkTS.
     *
     * <p>A source of ArkTS is a file whose name ends with ".ets" or with
     * ".ts". A declaration file (".d.ts") states the shape of a type without
     * writing it, so it holds no code of the project and is not read.
     */
    private boolean isSourceFile(Path path) {
        String name = path.getFileName().toString().toLowerCase(Locale.ROOT);
        if (name.endsWith(".d.ts")) {
            return false;
        }
        return SOURCE_EXTENSIONS.stream().anyMatch(name::endsWith);
    }

    private boolean isExcluded(Path path, ParseRequest request) {
        return SourceExclusions.isExcluded(path, request.excludes());
    }
}
