/*
 * Copyright (c) 2026 maijun
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without restriction the rights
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

package io.github.maijunsec.archanalyzer.rust;

import io.github.maijunsec.archanalyzer.core.detection.Baseline;
import io.github.maijunsec.archanalyzer.core.detection.BaselineLoader;
import io.github.maijunsec.archanalyzer.core.detection.Rule;
import io.github.maijunsec.archanalyzer.core.detection.RuleLoader;
import io.github.maijunsec.archanalyzer.core.frontend.CommentStyle;
import io.github.maijunsec.archanalyzer.core.frontend.FrontendException;
import io.github.maijunsec.archanalyzer.core.frontend.LineSignature;
import io.github.maijunsec.archanalyzer.core.frontend.ParseRequest;
import io.github.maijunsec.archanalyzer.core.frontend.SourceExclusions;
import io.github.maijunsec.archanalyzer.core.frontend.SourceFrontend;
import io.github.maijunsec.archanalyzer.core.frontend.SourceLines;
import io.github.maijunsec.archanalyzer.core.model.BehaviouralNode;
import io.github.maijunsec.archanalyzer.core.model.ModelEntity;
import io.github.maijunsec.archanalyzer.core.model.PackageNode;
import io.github.maijunsec.archanalyzer.core.model.ReferenceKind;
import io.github.maijunsec.archanalyzer.core.model.StructuralNode;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeKind;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import io.github.maijunsec.archanalyzer.core.model.Visibility;
import io.github.maijunsec.archanalyzer.rust.antlr.RustLexer;
import io.github.maijunsec.archanalyzer.rust.antlr.RustParser;
import org.antlr.v4.runtime.BaseErrorListener;
import org.antlr.v4.runtime.CharStreams;
import org.antlr.v4.runtime.CommonToken;
import org.antlr.v4.runtime.CommonTokenStream;
import org.antlr.v4.runtime.ListTokenSource;
import org.antlr.v4.runtime.RecognitionException;
import org.antlr.v4.runtime.Recognizer;
import org.antlr.v4.runtime.Token;
import org.antlr.v4.runtime.tree.ParseTree;
import org.antlr.v4.runtime.tree.TerminalNode;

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
import java.util.stream.Stream;

/**
 * The Rust frontend: reads the sources of a Rust project with a pure Java
 * grammar of the Rust language and projects them onto the language-agnostic
 * core model.
 *
 * <p>The mapping onto the model is the following.
 *
 * <ul>
 *   <li>a module becomes a package, and the packages nest the way the
 *       modules nest;</li>
 *   <li>{@code struct S {...}} becomes a type, and so do {@code enum E},
 *       {@code union U} and {@code trait T};</li>
 *   <li>the fields of a structure become the attributes of its type, and so
 *       do the constants of an implementation;</li>
 *   <li>{@code fn} at the scope of a module becomes a free function of the
 *       package, {@code fn} inside an {@code impl} becomes a member of the
 *       type the implementation is of, and {@code fn} inside a
 *       {@code trait} becomes a member of the trait;</li>
 *   <li>an implementation does not create a type: {@code impl S {...}} and
 *       {@code impl T for S {...}} both add their members to S;</li>
 *   <li>the implementation of a trait is an inheritance edge, because that
 *       is where the core keeps the relation between a type and the promise
 *       it keeps;</li>
 *   <li>a {@code static} or a {@code const} at the scope of a module is a
 *       global variable of the package, and a member that reads one becomes
 *       an access of global data;</li>
 *   <li>a {@code use} declaration is a dependency between the packages,
 *       because a module may well use another one and name none of its
 *       types;</li>
 *   <li>a call becomes a call edge, a field read becomes a data access and
 *       a type that is named becomes a reference;</li>
 *   <li>a call that is made on the result of another call is a link of a
 *       chain of calls, and the chain of a member is kept on the member
 *       that walks it.</li>
 * </ul>
 *
 * <p>The model is built in three steps. The first one registers the packages
 * and the types, the second one the members, and the third one the edges
 * between them. The order matters: an edge may point at a type or at a
 * member that lives in another file of the project, so every type and every
 * member has to be known before any edge is drawn.
 *
 * <p>A trait is a promise and not an ancestor: the core keeps the promises
 * out of the tree of the classes, so the implementation of a trait does not
 * make a hierarchy of the types. Rust has no class inheritance at all, and
 * the measures of the family of the hierarchies are read accordingly.
 */
public final class RustFrontend implements SourceFrontend {

    /** The file extensions that are parsed. */
    private static final Set<String> SOURCE_EXTENSIONS = Set.of(".rs");

    /** Where the rules of the Rust frontend live. */
    private static final String RULES = "/rules/rust-flaws.yml";

    /** The names of the files that hold the root of a module. */
    private static final Set<String> MODULE_ROOTS = Set.of("mod", "lib", "main");

    @Override
    public String languageId() {
        return "rust";
    }

    @Override
    public String displayName() {
        return "Rust";
    }

    /** Rust writes its comments like C does. */
    @Override
    public CommentStyle commentStyle() {
        return CommentStyle.C_LIKE;
    }

    /**
     * The rules that fit Rust.
     *
     * <p>They are the rules of the other frontends, changed where Rust is
     * different: Rust has no class inheritance, so the criteria that look at
     * a hierarchy look at the traits, and the criterion for the refused
     * bequest does not exist at all: a trait brings no state, so there is no
     * parent state to refuse.
     */
    @Override
    public List<Rule> defaultRules() {
        return defaultRules(BaselineLoader.bundled());
    }

    /**
     * The rules of Rust, resolved against a baseline.
     *
     * @param baseline the thresholds the conditions refer to
     * @return the rules of this frontend
     */
    @Override
    public List<Rule> defaultRules(Baseline baseline) {
        try {
            return RuleLoader.loadResource(RULES, baseline);
        } catch (IOException ex) {
            throw new FrontendException("could not read the rules of the Rust frontend", ex);
        }
    }

    @Override
    public SystemModel parse(ParseRequest request) {
        SystemModel model = new SystemModel("rust-analysis");
        // The frontend looks for all five kinds of reference, so that the
        // accuracy audit can tell "nothing was found" from "nothing was
        // looked for".
        model.declareAllReferenceKinds();
        RustModelBuilder builder = new RustModelBuilder(model);

        List<RustFile> files = new ArrayList<>();
        for (Rooted source : sourceFiles(request, builder)) {
            files.add(read(source, builder));
        }
        if (files.isEmpty()) {
            throw new FrontendException("no Rust source files found under " + request.sourceRoots());
        }

        // The packages and the types. Every type of the project is known
        // before any member is registered, because an edge may point at a
        // type of another file.
        Deferred deferred = new Deferred();
        for (RustFile file : files) {
            try {
                registerTypes(file, file.packageNode(), file.tree().item(), builder, deferred);
            } catch (RuntimeException ex) {
                // A file that cannot be read does not stop the analysis: the
                // other files are still read, and the file is named.
                reportUnreadable(file, ex);
            }
        }

        // The names that the glob imports of the project hand out. A glob
        // import hands out the names of a whole module, and the module it
        // names may be one that hands out names itself: the names are read
        // once every module of the project is known.
        recordGlobs(deferred, builder);

        // The types that the aliases of the project stand for.
        for (AliasType alias : deferred.aliases) {
            recordAliasTarget(alias, builder);
        }

        // The imports that nothing of the file uses.
        recordUnusedImports(files, builder, deferred);

        // The dependencies between the packages.
        for (Use use : deferred.uses) {
            recordUse(use, builder);
        }

        // The members: the free functions, the methods, the traits and the
        // implementations.
        RustResolver resolver = new RustResolver(builder, builder.typesByFqn());
        List<MemberContext> contexts = new ArrayList<>();
        for (RustFile file : files) {
            try {
                registerMembers(file, file.packageNode(), file.tree().item(),
                        builder, resolver, deferred, contexts);
            } catch (RuntimeException ex) {
                // A file that cannot be read does not stop the analysis: the
                // other files are still read, and the file is named.
                reportUnreadable(file, ex);
            }
        }

        // The types the fields name. The step is made once every member is
        // registered, because a constant of an implementation is a field of
        // a type, and it is found with the other fields.
        for (FieldType field : deferred.fields) {
            recordFieldType(field, builder);
        }

        // The edges between the members.
        List<StructuralNode> globals = globalsOf(model);
        for (MemberContext context : contexts) {
            try {
                analyse(context, builder, resolver, globals);
            } catch (RuntimeException ex) {
                // A member whose body cannot be read does not stop the
                // analysis: the other members are still read, and the file
                // that holds it is named.
                reportUnreadable(context.file(), ex);
            }
        }

        // The last member of the sources has no follower, so the decision
        // on it is made here.
        resolver.finishAll();

        model.derivePackageDependencies();
        return model;
    }

    // ---- the files ----------------------------------------------------------

    /** One Rust source file, with the facts that were read from it. */
    private record RustFile(Path path,
                            PackageNode packageNode,
                            List<String> lines,
                            RustParser.CrateContext tree) {
    }

    /** One source file, with the root it was found under. */
    private record Rooted(Path root, String rootFqn, Path path, List<String> segments) {
    }

    /** A member that is registered and whose body still has to be read. */
    private record MemberContext(RustFile file,
                                 PackageNode packageNode,
                                 TypeNode owner,
                                 BehaviouralNode member,
                                 RustParser.Function_Context function) {
    }

    /** The declarations that are read once every type of the project is known. */
    private static final class Deferred {
        final List<FieldType> fields = new ArrayList<>();
        final List<Use> uses = new ArrayList<>();
        final List<Binding> bindings = new ArrayList<>();
        final List<AliasType> aliases = new ArrayList<>();
        final List<Glob> globs = new ArrayList<>();
    }

    /** A field, and the type it was written with. */
    private record FieldType(StructuralNode field,
                              ModelEntity source,
                              PackageNode packageNode,
                              String name,
                              String qualifier,
                              String file,
                              int line) {
    }

    /** A use declaration, and the path it names. */
    private record Use(PackageNode source, String path) {
    }

    /** A name that a use declaration binds, and the file that declares it. */
    private record Binding(RustFile file, String name) {
    }

    /** An alias of a type, and the type it was written for. */
    private record AliasType(TypeNode type,
                              PackageNode packageNode,
                              String name,
                              String qualifier,
                              String file,
                              int line) {
    }

    /** A glob import, and the module it takes its names from. */
    private record Glob(PackageNode packageNode, String path) {
    }

    /** The source files under the roots of the request. */
    private List<Rooted> sourceFiles(ParseRequest request, RustModelBuilder builder) {
        List<Rooted> files = new ArrayList<>();
        for (Path root : request.sourceRoots()) {
            if (Files.isDirectory(root)) {
                List<Path> found = new ArrayList<>();
                try (Stream<Path> stream = Files.walk(root)) {
                    stream.filter(Files::isRegularFile)
                           .filter(this::isSourceFile)
                           .filter(path -> !isExcluded(path, request))
                           .sorted(Comparator.comparing(Path::toString))
                           .forEach(found::add);
                } catch (IOException ex) {
                    throw new FrontendException("failed to scan " + root, ex);
                }
                if (found.isEmpty()) {
                    continue;
                }
                String rootFqn = rootPackage(root, builder);
                for (Path file : found) {
                    files.add(new Rooted(root, rootFqn, file, segmentsOf(root, file)));
                }
            } else if (Files.isRegularFile(root) && isSourceFile(root)
                    && !isExcluded(root, request)) {
                String rootFqn = rootPackage(parentOf(root), builder);
                files.add(new Rooted(root, rootFqn, root, List.of()));
            }
        }
        return files;
    }

    /**
     * The package of the root of a crate.
     *
     * <p>The crate root is a module like any other, and its name is the name
     * of the directory it lives in. Two roots that carry the same name are
     * told apart by a counter.
     */
    private String rootPackage(Path directory, RustModelBuilder builder) {
        Path name = directory == null ? null : directory.toAbsolutePath().getFileName();
        String label = name == null ? "crate" : name.toString();
        String fqn = label;
        int counter = 2;
        while (builder.packageByFqn(fqn) != null) {
            fqn = label + "." + counter++;
        }
        builder.packageFor(fqn, label, null, directory == null ? null : directory.toString());
        return fqn;
    }

    /**
     * The module a file holds.
     *
     * <p>The module of a file is the path of the file under the root of the
     * crate: {@code src/helpers.rs} is the module {@code helpers} and
     * {@code src/sub/mod.rs} is the module {@code sub}. The files that hold
     * the root of a module - {@code mod.rs}, {@code lib.rs} and
     * {@code main.rs} - are the module of the directory they live in.
     */
    private static List<String> segmentsOf(Path root, Path file) {
        List<String> segments = new ArrayList<>();
        Path relative;
        try {
            relative = root.toAbsolutePath().relativize(file.toAbsolutePath());
        } catch (IllegalArgumentException ex) {
            return segments;
        }
        Path parent = relative.getParent();
        if (parent != null) {
            for (Path part : parent) {
                segments.add(part.toString());
            }
        }
        String name = relative.getFileName().toString();
        String stem = name.endsWith(".rs") ? name.substring(0, name.length() - 3) : name;
        if (!MODULE_ROOTS.contains(stem)) {
            segments.add(stem);
        }
        return segments;
    }

    private static Path parentOf(Path path) {
        Path parent = path.toAbsolutePath().getParent();
        return parent;
    }

    private boolean isSourceFile(Path path) {
        String name = path.getFileName().toString().toLowerCase(Locale.ROOT);
        return SOURCE_EXTENSIONS.stream().anyMatch(name::endsWith);
    }

    private boolean isExcluded(Path path, ParseRequest request) {
        return SourceExclusions.isExcluded(path, request.excludes());
    }

    /** Parses one file, and reports the syntax errors it holds. */
    private RustFile read(Rooted source, RustModelBuilder builder) {
        Path path = source.path();
        String code;
        List<String> lines;
        try {
            code = Files.readString(path);
            lines = Files.readAllLines(path);
        } catch (IOException ex) {
            throw new FrontendException("could not read the Rust file " + path, ex);
        }

        // The grammar reads the body of a macro definition: the patches of
        // the grammar give it the repetition operator of the macros and the
        // tilde of their patterns, so the body is read as it is written.
        CollectingErrorListener errors = new CollectingErrorListener();
        RustLexer lexer = new RustLexer(CharStreams.fromString(code));
        lexer.removeErrorListeners();
        lexer.addErrorListener(errors);
        RustParser parser = new RustParser(new CommonTokenStream(lexer));
        parser.removeErrorListeners();
        parser.addErrorListener(errors);
        RustParser.CrateContext tree = parser.crate();
        for (String error : errors.errors) {
            System.err.println("[rust error] " + path + ":" + error);
        }

        PackageNode pkg = packageOfFile(source, builder);
        return new RustFile(path, pkg, lines, tree);
    }

    /**
     * Names a file that could not be read.
     *
     * <p>A file that the grammar could not read is a gap in the analysis and
     * not the end of it: the file is named, and the rest of the project is
     * still measured.
     *
     * @param file the file that could not be read
     * @param ex   the failure that stopped the reading
     */
    private static void reportUnreadable(RustFile file, RuntimeException ex) {
        String message = ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage();
        System.err.println("[rust error] " + file.path() + ": the file could not be read: " + message);
    }

    /** The package a file belongs to. */
    private PackageNode packageOfFile(Rooted source, RustModelBuilder builder) {
        PackageNode current = builder.packageByFqn(source.rootFqn());
        if (current == null) {
            current = builder.packageFor(source.rootFqn(), source.rootFqn(), null,
                    source.path().toString());
        }
        for (String segment : source.segments()) {
            String fqn = current.fqn() + "." + segment;
            current = builder.packageFor(fqn, segment, current, source.path().toString());
        }
        if (isCrateRoot(source.path())) {
            // The file a crate is built from holds the root of the crate,
            // and the keyword "crate" names that module.
            builder.declareCrateRoot(current);
        }
        return current;
    }

    /**
     * Whether a file holds the root of a crate.
     *
     * <p>The root of a crate is the file the crate is built from: the
     * library of the crate or the program of the crate.
     *
     * @param path the file
     * @return whether the file holds the root of a crate
     */
    private static boolean isCrateRoot(Path path) {
        String name = path.getFileName().toString();
        String stem = name.endsWith(".rs") ? name.substring(0, name.length() - 3) : name;
        return stem.equals("lib") || stem.equals("main");
    }

    // ---- the types ----------------------------------------------------------

    /** Registers the types of a module and the packages of its modules. */
    private void registerTypes(RustFile file,
                               PackageNode pkg,
                               List<RustParser.ItemContext> items,
                               RustModelBuilder builder,
                               Deferred deferred) {
        if (items == null) {
            return;
        }
        for (RustParser.ItemContext item : items) {
            RustParser.VisItemContext vis = item.visItem();
            if (vis == null) {
                // The item is a macro invocation, and the body of an
                // invocation may hold the declarations of the module.
                RustParser.MacroItemContext macro = item.macroItem();
                if (macro != null && macro.macroInvocationSemi() != null) {
                    registerMacroItems(file, pkg, macro.macroInvocationSemi(),
                            builder, deferred);
                }
                continue;
            }
            RustParser.ModuleContext module = vis.module();
            if (module != null) {
                // A module is a package, and a module that is written in
                // another file is a package that holds no type: the file it
                // names is read on its own.
                String name = nameOf(module.identifier());
                PackageNode child = builder.packageFor(pkg.fqn() + "." + name, name, pkg,
                        file.path().toString());
                registerTypes(file, child, module.item(), builder, deferred);
                continue;
            }
            RustParser.TypeAliasContext alias = vis.typeAlias();
            if (alias != null) {
                registerTypeAlias(file, pkg, alias, vis.visibility(), builder, deferred);
                continue;
            }
            RustParser.Struct_Context struct = vis.struct_();
            if (struct != null) {
                registerStruct(file, pkg, struct, vis.visibility(), builder, deferred);
                continue;
            }
            RustParser.Union_Context union = vis.union_();
            if (union != null) {
                registerUnion(file, pkg, union, vis.visibility(), builder, deferred);
                continue;
            }
            RustParser.EnumerationContext enumeration = vis.enumeration();
            if (enumeration != null) {
                registerEnum(file, pkg, enumeration, vis.visibility(), builder, deferred);
                continue;
            }
            RustParser.Trait_Context trait = vis.trait_();
            if (trait != null) {
                registerTrait(file, pkg, trait, vis.visibility(), builder, deferred);
                continue;
            }
            RustParser.Function_Context function = vis.function_();
            if (function != null) {
                // A declaration that stands inside the body of a function is
                // a declaration of the module that holds the function.
                registerLocalTypes(file, pkg, List.of(function), builder, deferred);
                continue;
            }
            RustParser.UseDeclarationContext use = vis.useDeclaration();
            if (use != null) {
                for (String path : pathsOf(use.useTree(), "")) {
                    deferred.uses.add(new Use(pkg, path));
                }
                // The declaration also binds the names it names. The ones
                // that nothing of the file mentions are the imports that
                // nothing uses.
                List<String> bound = boundNames(use.useTree(), "");
                for (String name : bound) {
                    deferred.bindings.add(new Binding(file, name));
                }
                // The names the declaration binds stand for the types of
                // the module it names, and the model follows them there: a
                // name of a module of the project is a type of the
                // project, and a name of another crate is a type that the
                // model of the project does not miss.
                for (RustModelBuilder.Bound binding : boundPaths(use.useTree(), "")) {
                    builder.declareBinding(pkg, binding.local(), binding.path());
                }
                // A star takes every name of a module: the names it takes
                // are read once every module of the project is known.
                for (String path : globPaths(use.useTree(), "")) {
                    deferred.globs.add(new Glob(pkg, path));
                }
            }
        }
    }

    /**
     * Registers the declarations that stand in the body of a function.
     *
     * <p>A function body may hold declarations of its own: a structure, an
     * enumeration, or a name that a use declaration binds. The declaration
     * belongs to the module that holds the function, and the model holds it
     * there.
     *
     * @param file      the file the functions stand in
     * @param pkg       the module the functions stand in
     * @param functions the functions whose bodies are read
     * @param builder   the builder the model is written with
     * @param deferred  the declarations that are read later
     */
    private void registerLocalTypes(RustFile file,
                                    PackageNode pkg,
                                    List<RustParser.Function_Context> functions,
                                    RustModelBuilder builder,
                                    Deferred deferred) {
        for (RustParser.Function_Context function : functions) {
            List<RustParser.ItemContext> local = new ArrayList<>();
            collectItems(function.blockExpression(), local);
            if (!local.isEmpty()) {
                registerTypes(file, pkg, local, builder, deferred);
            }
        }
    }

    /** Registers a structure and its fields. */
    private void registerStruct(RustFile file,
                                PackageNode pkg,
                                RustParser.Struct_Context struct,
                                RustParser.VisibilityContext visibility,
                                RustModelBuilder builder,
                                Deferred deferred) {
        RustParser.StructStructContext named = struct.structStruct();
        RustParser.TupleStructContext tuple = struct.tupleStruct();
        String name;
        RustParser.GenericParamsContext generics;
        if (named != null) {
            name = nameOf(named.identifier());
            generics = named.genericParams();
        } else if (tuple != null) {
            name = nameOf(tuple.identifier());
            generics = tuple.genericParams();
        } else {
            // The structure has two shapes and neither of them was read:
            // the declaration itself could not be parsed. There is no name
            // to give, so the structure is left out of the model.
            return;
        }
        if (name == null) {
            return;
        }
        TypeNode type = builder.addType(pkg.fqn() + "." + name, name, TypeKind.STRUCT, false, pkg,
                file.path().toString(), struct.getStart().getLine(), struct.getStop().getLine());
        // A type of Rust is exposed to the other crates when it is written
        // with the `pub` keyword. A `pub(crate)` is visible to the crate it
        // belongs to and to nobody else.
        type.setExported(isPublic(visibility));
        builder.declareTypeParameters(pkg, typeParameterNames(generics));
        if (named != null && named.SEMI() != null) {
            // The structure has no body at all: it is a unit structure, and
            // its name is a value of its own type.
            builder.markUnitStruct(type);
        }

        if (named != null && named.structFields() != null) {
            for (RustParser.StructFieldContext field : named.structFields().structField()) {
                addField(file, pkg, type, nameOf(field.identifier()), field.type_(),
                        visibilityOf(field.visibility()), field.getStart().getLine(),
                        builder, deferred);
            }
        }
        if (tuple != null && tuple.tupleFields() != null) {
            int index = 0;
            for (RustParser.TupleFieldContext field : tuple.tupleFields().tupleField()) {
                // The fields of a tuple structure have no name: they are
                // told apart by the place they stand in.
                addField(file, pkg, type, String.valueOf(index++), field.type_(),
                        visibilityOf(field.visibility()), field.getStart().getLine(),
                        builder, deferred);
            }
        }
    }

    /**
     * Registers an alias of a type.
     *
     * <p>An alias is a name of the project that stands for another type:
     * a declaration of the form {@code type Count = i32;} declares a name,
     * and the name is a type of the model. The type it stands for is
     * resolved once every type of the project is known.
     *
     * @param file       the file the declaration stands in
     * @param pkg        the module the declaration stands in
     * @param alias      the declaration
     * @param visibility the visibility of the declaration
     * @param builder    the builder the model is written with
     * @param deferred   the declarations that are read later
     */
    private void registerTypeAlias(RustFile file,
                                   PackageNode pkg,
                                   RustParser.TypeAliasContext alias,
                                   RustParser.VisibilityContext visibility,
                                   RustModelBuilder builder,
                                   Deferred deferred) {
        String name = nameOf(alias.identifier());
        if (name == null) {
            return;
        }
        TypeNode type = builder.addType(pkg.fqn() + "." + name, name, TypeKind.ALIAS,
                false, pkg, file.path().toString(),
                alias.getStart().getLine(), alias.getStop().getLine());
        type.setExported(isPublic(visibility));
        builder.declareTypeParameters(pkg, typeParameterNames(alias.genericParams()));
        RustParser.Type_Context target = alias.type_();
        if (target != null) {
            deferred.aliases.add(new AliasType(type, pkg, RustTypeReader.read(target),
                    RustTypeReader.qualifier(target), file.path().toString(),
                    target.getStart().getLine()));
        }
    }

    /**
     * Records the type that an alias stands for.
     *
     * <p>An alias is a name of the project, and the type it stands for is
     * the type that the name reaches in the code: the edge between the two
     * is the dependency of the alias on the type.
     *
     * @param alias   the alias
     * @param builder the builder the model is written with
     */
    private void recordAliasTarget(AliasType alias, RustModelBuilder builder) {
        if (alias.name() == null || RustTypeReader.isPredeclared(alias.name())) {
            // A type of the language is not a type of the project.
            return;
        }
        TypeNode target = resolveType(alias.name(), alias.qualifier(),
                alias.packageNode(), builder);
        if (target == null || target == alias.type()) {
            return;
        }
        builder.countReference(ReferenceKind.TYPE, true);
        builder.recordReference(alias.type(), target);
        builder.declareAliasTarget(alias.type().fqn(), target.fqn());
    }

    /** Registers a union and its fields. */
    private void registerUnion(RustFile file,
                               PackageNode pkg,
                               RustParser.Union_Context union,
                               RustParser.VisibilityContext visibility,
                               RustModelBuilder builder,
                               Deferred deferred) {
        String name = nameOf(union.identifier());
        if (name == null) {
            // The declaration could not be read: there is no name to give.
            return;
        }
        TypeNode type = builder.addType(pkg.fqn() + "." + name, name, TypeKind.UNION, false, pkg,
                file.path().toString(), union.getStart().getLine(), union.getStop().getLine());
        type.setExported(isPublic(visibility));
        builder.declareTypeParameters(pkg, typeParameterNames(union.genericParams()));
        if (union.structFields() == null) {
            return;
        }
        for (RustParser.StructFieldContext field : union.structFields().structField()) {
            addField(file, pkg, type, nameOf(field.identifier()), field.type_(),
                    visibilityOf(field.visibility()), field.getStart().getLine(),
                    builder, deferred);
        }
    }

    /** Registers an enumeration. */
    private void registerEnum(RustFile file,
                              PackageNode pkg,
                              RustParser.EnumerationContext enumeration,
                              RustParser.VisibilityContext visibility,
                              RustModelBuilder builder,
                              Deferred deferred) {
        String name = nameOf(enumeration.identifier());
        if (name == null) {
            // The declaration could not be read: there is no name to give.
            return;
        }
        TypeNode type = builder.addType(pkg.fqn() + "." + name, name, TypeKind.ENUM, false, pkg,
                file.path().toString(), enumeration.getStart().getLine(),
                enumeration.getStop().getLine());
        type.setExported(isPublic(visibility));
        builder.declareTypeParameters(pkg, typeParameterNames(enumeration.genericParams()));
    }

    /** Registers a trait. A trait is a promise, and not an implementation. */
    private void registerTrait(RustFile file,
                               PackageNode pkg,
                               RustParser.Trait_Context trait,
                               RustParser.VisibilityContext visibility,
                               RustModelBuilder builder,
                               Deferred deferred) {
        String name = nameOf(trait.identifier());
        if (name == null) {
            // The declaration could not be read: there is no name to give.
            return;
        }
        TypeNode type = builder.addType(pkg.fqn() + "." + name, name, TypeKind.INTERFACE, true, pkg,
                file.path().toString(), trait.getStart().getLine(), trait.getStop().getLine());
        type.setExported(isPublic(visibility));
        builder.declareTypeParameters(pkg, typeParameterNames(trait.genericParams()));
    }

    /**
     * Records the promises that a trait extends.
     *
     * <p>A trait that extends another trait keeps every promise of the one it
     * extends, so the edge between the two promises is the edge of the
     * inheritance of the traits. It is not an edge of the tree of the classes:
     * the core keeps the promises out of that tree, because a promise is not an
     * ancestor.
     *
     * <p>A bound that is a lifetime is not a promise and is left out.
     */
    private void recordSupertraits(RustFile file,
                                   PackageNode pkg,
                                   RustParser.Trait_Context trait,
                                   RustModelBuilder builder) {
        RustParser.TypeParamBoundsContext bounds = trait.typeParamBounds();
        if (bounds == null) {
            return;
        }
        TypeNode self = builder.typeByFqn(pkg.fqn() + "." + nameOf(trait.identifier()));
        if (self == null) {
            return;
        }
        for (RustParser.TypeParamBoundContext bound : bounds.typeParamBound()) {
            RustParser.TraitBoundContext promise = bound.traitBound();
            if (promise == null) {
                // A lifetime names the time of a borrow and not a type.
                continue;
            }
            RustParser.TypePathContext path = promise.typePath();
            String name = RustTypeReader.read(path);
            if (name == null) {
                continue;
            }
            String qualifier = qualifierOfPath(path);
            TypeNode superTrait = resolveType(name, qualifier, pkg, builder);
            if (superTrait == null) {
                if (isProjectPath(qualifier, pkg, builder)) {
                    // The promise is one of the project, and the model does
                    // not hold it: the sample says where the name stands.
                    builder.countUnresolved(ReferenceKind.INHERIT, file.path().toString(),
                            promise.getStart().getLine(), name);
                }
                continue;
            }
            builder.countReference(ReferenceKind.INHERIT, true);
            builder.recordInheritance(self, superTrait);
        }
    }
    /** Adds a field of a type and remembers the type it was written with. */
    private void addField(RustFile file,
                          PackageNode pkg,
                          TypeNode owner,
                          String name,
                          RustParser.Type_Context written,
                          Visibility visibility,
                          int line,
                          RustModelBuilder builder,
                          Deferred deferred) {
        if (name == null) {
            // The declaration could not be read: there is no name to give.
            return;
        }
        StructuralNode field = builder.addField(owner.fqn() + "." + name, name, owner, pkg,
                file.path().toString(), line, line, false);
        field.setVisibility(visibility);
        deferred.fields.add(new FieldType(field, owner, pkg, RustTypeReader.read(written),
                RustTypeReader.qualifier(written), file.path().toString(), line));
    }

    /**
     * Records that a field names a type.
     *
     * <p>The step is made after every type of the project is known: a field
     * may name a type that is declared further down in the same file.
     */
    private void recordFieldType(FieldType field, RustModelBuilder builder) {
        if (field.name() == null) {
            return;
        }
        TypeNode target = recordTypeReference(field.source(), field.name(), field.qualifier(),
                field.packageNode(), field.file(), field.line(), builder);
        if (target != null) {
            field.field().setTypeFqn(target.fqn());
        }
    }

    /**
     * Records that a type is named, and finds the type it names.
     *
     * <p>A type of the language itself and a type parameter are not counted:
     * the model was never meant to hold them, and their absence is not a gap
     * in it. Every other type is looked for in the project, and a type that
     * is not found is a gap: Rust writes its types down, and a type the
     * project names but the model does not hold is a type the model is
     * missing.
     */
    private TypeNode recordTypeReference(ModelEntity source,
                                         String name,
                                         String qualifier,
                                         PackageNode pkg,
                                         String file,
                                         int line,
                                         RustModelBuilder builder) {
        if (name == null || name.isBlank()) {
            return null;
        }
        if (RustTypeReader.isPredeclared(name) || builder.isTypeParameter(pkg, name)) {
            return null;
        }
        TypeNode target = resolveType(name, qualifier, pkg, builder);
        if (target == null) {
            if (comesFromElsewhere(name, qualifier, pkg, builder)) {
                // The name stands for a type that the file brings in from
                // another module: it is of another crate or of the standard
                // library, and the model of the project does not miss it.
                return null;
            }
            builder.countUnresolved(ReferenceKind.TYPE, file, line, name);
            return null;
        }
        builder.countReference(ReferenceKind.TYPE, true);
        if (source instanceof BehaviouralNode member) {
            member.addReferencedType(target.fqn());
        }
        builder.recordReference(source, target);
        return target;
    }

    /**
     * Whether a type that the model does not hold comes from another module.
     *
     * <p>A name that is written with a module that the project does not
     * hold stands for a type of another crate or of the standard library:
     * the modules of the standard library and the modules of the other
     * crates are not modules of the project. A name that is written on its
     * own and that a use declaration binds stands for such a type as well
     * when the module the declaration names is not one of the project.
     *
     * @param name      the name of the type
     * @param qualifier the module the type is written in
     * @param pkg       the module the type is used in
     * @param builder   the builder the model is written with
     * @return whether the type comes from another module
     */
    private static boolean comesFromElsewhere(String name,
                                              String qualifier,
                                              PackageNode pkg,
                                              RustModelBuilder builder) {
        if (qualifier != null && !qualifier.isBlank()) {
            List<String> segments = segmentsOfPath(qualifier);
            if (segments.isEmpty()) {
                return false;
            }
            PackageNode owner = moduleOfSegments(segments, pkg, builder, 0);
            if (owner == null) {
                // The path names a module that is not one of the project:
                // the name is of another crate or of the standard library.
                // The three words that name the project itself are a path
                // of the project, and the name is one of the project.
                return !isSelfPath(segments.get(0));
            }
            // The module is one of the project: the name may be bound in it
            // to a name of another crate.
            RustModelBuilder.Bound bound = builder.bindingOf(owner, name);
            if (bound == null) {
                return false;
            }
            return comesFromElsewhere(bound, owner, builder, 0);
        }
        RustModelBuilder.Bound bound = bindingIn(pkg, name, builder);
        if (bound == null) {
            return false;
        }
        // The name is bound by a use declaration: it stands for a type of
        // another crate or of the standard library when the module the
        // declaration names is not one of the project, and when the name
        // it is bound to in that module comes from elsewhere in turn.
        return comesFromElsewhere(bound, pkg, builder, 0);
    }

    /**
     * Whether a name that a use declaration binds comes from another crate.
     *
     * <p>The name a use declaration binds stands for the name of the module
     * it names, and that module may bind the name in turn: the name then
     * stands for the name the module binds, and the chain of the bindings
     * is followed until it ends. A name whose chain ends in a module that
     * is not one of the project is a name of another crate or of the
     * standard library.
     *
     * @param bound   the binding of the name
     * @param pkg     the module the name is used in
     * @param builder the builder the model is written with
     * @param depth   the depth of the chain
     * @return whether the name comes from another crate
     */
    private static boolean comesFromElsewhere(RustModelBuilder.Bound bound,
                                              PackageNode pkg,
                                              RustModelBuilder builder,
                                              int depth) {
        if (depth > 32) {
            return false;
        }
        List<String> path = segmentsOfPath(bound.path());
        if (path.size() < 2) {
            // The name stands for the thing itself.
            return false;
        }
        String last = path.get(path.size() - 1);
        List<String> module = new ArrayList<>(path.subList(0, path.size() - 1));
        PackageNode owner = moduleOfSegments(module, pkg, builder, 0);
        if (owner == null) {
            // The module the name comes from is not one of the project.
            return true;
        }
        // The module is one of the project: the name may be bound in it in
        // turn, and the name it is bound to may come from elsewhere.
        RustModelBuilder.Bound again = builder.bindingOf(owner, last);
        if (again == null) {
            // The module declares the name itself.
            return false;
        }
        return comesFromElsewhere(again, owner, builder, depth + 1);
    }

    /**
     * The binding a name stands for, in a module or in one of the modules
     * that hold it.
     *
     * <p>The names of the outer modules are in scope in the inner ones, and
     * a use declaration binds a name in the module it stands in: the name
     * is therefore bound by the nearest module that binds it.
     *
     * @param pkg     the module the name is used in
     * @param name    the name
     * @param builder the builder the model is written with
     * @return the binding, or null when no module binds the name
     */
    private static RustModelBuilder.Bound bindingIn(PackageNode pkg,
                                                    String name,
                                                    RustModelBuilder builder) {
        PackageNode current = pkg;
        int depth = 0;
        while (current != null && depth < 32) {
            RustModelBuilder.Bound bound = builder.bindingOf(current, name);
            if (bound != null) {
                return bound;
            }
            current = current.parent();
            depth++;
        }
        return null;
    }

    /**
     * The type a written name stands for, or null when it names none.
     *
     * <p>A name that is written with the module it belongs to is looked for
     * in that module, and a name that is written on its own is looked for in
     * the module it is used in, and then in the whole project when it is
     * carried by one type only.
     *
     * <p>The three words that name the project itself are a path of their
     * own: {@code crate} names the root of the crate, {@code self} names
     * the module the name is used in, and {@code super} names the module
     * above it. The rest of the path walks down the tree of the modules
     * from there, and the type is the one that module holds.
     */
    private TypeNode resolveType(String name,
                                 String qualifier,
                                 PackageNode pkg,
                                 RustModelBuilder builder) {
        if (name == null || name.isBlank()) {
            return null;
        }
        if (builder.isTypeParameter(pkg, name)) {
            return null;
        }
        if (qualifier != null && !qualifier.isBlank()) {
            List<String> segments = segmentsOfPath(qualifier);
            if (segments.isEmpty()) {
                return null;
            }
            // The path names a module: the crate, the module the name
            // is used in, the module above it, or a module that the file
            // brings in from elsewhere.
            PackageNode named = moduleOfSegments(segments, pkg, builder, 0);
            if (named != null) {
                TypeNode found = resolveNameIn(named, name, 0, builder);
                if (found != null) {
                    return found;
                }
            }
            if (bindingIn(pkg, segments.get(0), builder) != null) {
                // The name is bound by a use declaration, and the path
                // stands for what the declaration names.
                return null;
            }
            for (TypeNode candidate : builder.typesBySimpleName(name)) {
                if (pathNames(candidate.owningPackage(), segments)) {
                    return candidate;
                }
            }
            return null;
        }
        // A name that is written on its own stands for a type of the module
        // it is used in, and for the one the whole project carries when
        // only one type carries it.
        TypeNode found = resolveNameIn(pkg, name, 0, builder);
        if (found != null) {
            return found;
        }
        List<TypeNode> candidates = builder.typesBySimpleName(name);
        String only = null;
        for (TypeNode candidate : candidates) {
            if (only == null) {
                only = candidate.fqn();
            } else if (!only.equals(candidate.fqn())) {
                // Two types of the same name: the name does not tell them
                // apart.
                return null;
            }
        }
        return only == null ? null : candidates.get(0);
    }

    /**
     * The type a name stands for in a module.
     *
     * <p>The module may declare the type itself, or a use declaration may
     * bind the name to a type of another module of the project. A name
     * that the module binds is followed as far as the module it comes
     * from, and a name that the module does not bind stands for no type.
     *
     * @param pkg     the module the name is used in
     * @param name    the name
     * @param depth   the depth of the search
     * @param builder the builder the model is written with
     * @return the type the name stands for, or null when it names none
     */
    private TypeNode resolveNameIn(PackageNode pkg,
                                   String name,
                                   int depth,
                                   RustModelBuilder builder) {
        if (pkg == null || name == null || depth > 32) {
            return null;
        }
        TypeNode found = null;
        for (TypeNode candidate : builder.typesBySimpleName(name)) {
            if (candidate.owningPackage() != pkg) {
                continue;
            }
            if (found == null) {
                // A type that is declared twice - once for each of the
                // features that change its shape - is one type of the
                // model, and the first declaration is the one it keeps.
                found = candidate;
            }
        }
        if (found != null) {
            return found;
        }
        RustModelBuilder.Bound bound = builder.bindingOf(pkg, name);
        if (bound == null) {
            // The name is not bound by this module: the names of the outer
            // modules are in scope in it, and the one that is the nearest
            // is the one the name stands for.
            PackageNode outer = pkg.parent();
            if (outer == null) {
                return null;
            }
            return resolveNameIn(outer, name, depth + 1, builder);
        }
        List<String> path = segmentsOfPath(bound.path());
        if (path.size() < 2) {
            // The name stands for the thing itself: it is the name of the
            // module it is used in, or the name of one of the modules
            // above it.
            PackageNode outer = pkg.parent();
            if (outer == null) {
                return null;
            }
            return resolveNameIn(outer, name, depth + 1, builder);
        }
        List<String> module = new ArrayList<>(path.subList(0, path.size() - 1));
        PackageNode owner = moduleOfSegments(module, pkg, builder, depth + 1);
        if (owner == null) {
            return null;
        }
        return resolveNameIn(owner, path.get(path.size() - 1), depth + 1, builder);
    }

    /**
     * The module a path names.
     *
     * <p>The path starts with the crate itself, with {@code self} or with
     * {@code super}: those three words are not modules of the project, and
     * the rest of the path names the module the names come from. A path
     * that starts with another word is written in the module it stands in,
     * and in the crate itself when that module holds no such name.
     *
     * @param path    the path as it was written
     * @param current the module the path stands in
     * @param builder the builder the model is written with
     * @return the module the path names, or null when it names none
     */
    private static PackageNode moduleOfSegments(List<String> segments,
                                                 PackageNode current,
                                                 RustModelBuilder builder,
                                                 int depth) {
        if (segments.isEmpty()) {
            return current;
        }
        if (depth > 32) {
            return null;
        }
        String first = segments.get(0);
        // A name that a use declaration binds stands for what the
        // declaration names, and the path continues from there.
        RustModelBuilder.Bound bound = bindingIn(current, first, builder);
        if (bound != null) {
            List<String> tail = new ArrayList<>(segmentsOfPath(bound.path()));
            tail.addAll(segments.subList(1, segments.size()));
            return moduleOfSegments(tail, current, builder, depth + 1);
        }
        if (first.equals("crate")) {
            return moduleOfSegments(segments.subList(1, segments.size()),
                    builder.crateRootOf(current), builder, depth + 1);
        }
        if (first.equals("self")) {
            return moduleOfSegments(segments.subList(1, segments.size()),
                    current, builder, depth + 1);
        }
        if (first.equals("super")) {
            return moduleOfSegments(segments.subList(1, segments.size()),
                    current == null ? null : current.parent(), builder, depth + 1);
        }
        // A module of the module the path stands in, of the outer modules,
        // and of the crate itself.
        PackageNode found = childNamed(current, first);
        PackageNode outer = current == null ? null : current.parent();
        int depthUp = 0;
        while (found == null && outer != null && depthUp < 32) {
            found = childNamed(outer, first);
            outer = outer.parent();
            depthUp++;
        }
        if (found == null && current != null) {
            PackageNode root = builder.crateRootOf(current);
            if (root != current) {
                found = childNamed(root, first);
            }
        }
        if (found == null) {
            return null;
        }
        return moduleOfSegments(segments.subList(1, segments.size()),
                found, builder, depth + 1);
    }

    /**
     * Whether a path names a module of the project.
     *
     * <p>The three words that name the project itself always do, and a
     * path that names a module of the project does as well - a module
     * that the file brings in from another crate does not.
     *
     * @param qualifier the path as it was written
     * @param pkg       the module the path stands in
     * @param builder   the builder the model is written with
     * @return whether the path names a module of the project
     */
    private static boolean isProjectPath(String qualifier,
                                         PackageNode pkg,
                                         RustModelBuilder builder) {
        if (qualifier == null || qualifier.isBlank()) {
            return false;
        }
        List<String> segments = segmentsOfPath(qualifier);
        if (segments.isEmpty()) {
            return false;
        }
        if (isSelfPath(segments.get(0))) {
            return true;
        }
        return moduleOfSegments(segments, pkg, builder, 0) != null;
    }

    /** The segments of a path. */
    private static List<String> segmentsOfPath(String path) {
        if (path == null || path.isBlank()) {
            return List.of();
        }
        List<String> out = new ArrayList<>();
        for (String segment : path.split("::")) {
            if (!segment.isBlank()) {
                out.add(segment.trim());
            }
        }
        return out;
    }

    /** Whether the first segment of a path names the project itself. */
    private static boolean isSelfPath(String first) {
        return first.equals("crate") || first.equals("self") || first.equals("super");
    }

    /** The child of a module that carries a name, or null when it has none. */
    private static PackageNode childNamed(PackageNode parent, String name) {
        if (parent == null) {
            return null;
        }
        for (PackageNode child : parent.children()) {
            if (name.equals(child.simpleName())) {
                return child;
            }
        }
        return null;
    }

    /**
     * Whether a path names the module that holds a type.
     *
     * <p>The first segment of the path names an ancestor of the module that
     * holds the type, and the rest of the path walks down the tree of the
     * modules from there.
     *
     * @param owner    the module that holds the type
     * @param segments the segments of the path
     * @return whether the path names that module
     */
    private static boolean pathNames(PackageNode owner, List<String> segments) {
        if (owner == null) {
            return false;
        }
        PackageNode current = owner;
        while (current != null && !segments.get(0).equals(current.simpleName())) {
            current = current.parent();
        }
        if (current == null) {
            return false;
        }
        for (int i = 1; i < segments.size(); i++) {
            PackageNode next = childNamed(current, segments.get(i));
            if (next == null) {
                return false;
            }
            current = next;
        }
        return current == owner;
    }

    /**
     * Registers the declarations that a macro invocation holds.
     *
     * <p>A macro invocation may hold the declarations of the module that
     * holds it: the body of the invocation is a list of items, and the
     * items are the declarations of the module. The body is read with the
     * grammar of the language, and the items it holds are registered like
     * the items that are written outside of a macro.
     *
     * <p>The body of an invocation that is written for another language -
     * the body of a macro that expands into tokens, or the body of a
     * macro that takes a shape of its own - holds no item the grammar
     * can read, and the declarations of the module are the ones that are
     * written outside of the macro.
     *
     * @param file       the file the invocation stands in
     * @param pkg        the module the invocation stands in
     * @param invocation the invocation
     * @param builder    the builder the model is written with
     * @param deferred   the declarations that are read later
     */
    private void registerMacroItems(RustFile file,
                                    PackageNode pkg,
                                    RustParser.MacroInvocationSemiContext invocation,
                                    RustModelBuilder builder,
                                    Deferred deferred) {
        TerminalNode openNode = invocation.LCURLYBRACE();
        TerminalNode closeNode = invocation.RCURLYBRACE();
        if (openNode == null || closeNode == null) {
            // The body of the invocation is written with another pair of
            // delimiters, and it holds no declaration of the module.
            return;
        }
        Token open = openNode.getSymbol();
        Token close = closeNode.getSymbol();
        List<Token> body = new ArrayList<>();
        body.add(open);
        for (RustParser.TokenTreeContext tree : invocation.tokenTree()) {
            collectTokens(tree, body);
        }
        body.add(close);
        List<RustParser.ItemContext> items = itemsOf(body);
        if (items.isEmpty()) {
            return;
        }
        registerTypes(file, pkg, items, builder, deferred);
    }

    /**
     * The items that the body of a macro invocation holds.
     *
     * <p>The body is read with the grammar of the language: the items it
     * holds are the declarations of the module that holds the invocation.
     * The tokens of the body keep the place they were written in, so that
     * a declaration of a body is found at the line it stands on.
     *
     * <p>A macro may write a marker of its own in the body of the
     * invocation: a name that stands behind a hash, as the *syn* crate
     * writes <code>#full</code> behind the name of every type of its
     * syntax tree. The grammar of the language knows no such marker, and
     * the body is read without the markers it holds.
     *
     * <p>The body of a macro that takes a shape of its own - the body of
     * a block that holds a block for every platform - is not a shape the
     * grammar can read, and the blocks it holds are read one by one.
     *
     * @param tokens the tokens of the body
     * @return the items the body holds
     */
    private static List<RustParser.ItemContext> itemsOf(List<Token> tokens) {
        List<Token> body = holdsMarker(tokens) ? withoutMarkers(tokens) : tokens;
        List<RustParser.ItemContext> items = parseBlock(body);
        if (!items.isEmpty()) {
            return items;
        }
        List<RustParser.ItemContext> nested = new ArrayList<>();
        for (List<Token> block : blocksOf(body)) {
            nested.addAll(itemsOf(block));
        }
        return nested;
    }

    /**
     * Whether a body holds a marker of its own.
     *
     * <p>A marker is a name that stands behind a hash. The grammar of the
     * language writes a hash in front of an attribute and in front of a
     * name of the standard library - the hash of <code>Token![#]</code> -
     * and a hash that stands in front of a name is a marker of the macro
     * that holds the body.
     *
     * @param tokens the tokens of the body
     * @return whether the body holds a marker
     */
    private static boolean holdsMarker(List<Token> tokens) {
        for (int index = 0; index < tokens.size() - 1; index++) {
            if (tokens.get(index).getType() == RustParser.POUND
                    && isName(tokens.get(index + 1))) {
                return true;
            }
        }
        return false;
    }

    /**
     * Whether a token is the name of something.
     *
     * <p>The grammar of the language writes a name in two shapes, and both
     * of them name something.
     *
     * @param token the token
     * @return whether the token is a name
     */
    private static boolean isName(Token token) {
        int type = token.getType();
        return type == RustParser.NON_KEYWORD_IDENTIFIER
                || type == RustParser.RAW_IDENTIFIER;
    }

    /**
     * The body of a macro without the markers it holds.
     *
     * <p>A marker and the name behind it tell the model nothing, and the
     * grammar of the language cannot read them.
     *
     * @param tokens the tokens of the body
     * @return the tokens of the body without its markers
     */
    private static List<Token> withoutMarkers(List<Token> tokens) {
        List<Token> out = new ArrayList<>();
        for (int index = 0; index < tokens.size(); index++) {
            Token token = tokens.get(index);
            if (token.getType() == RustParser.POUND && index + 1 < tokens.size()
                    && isName(tokens.get(index + 1))) {
                index++;
                continue;
            }
            out.add(token);
        }
        return out;
    }

    /** The items that a block holds. */
    private static List<RustParser.ItemContext> parseBlock(List<Token> tokens) {
        List<Token> body = new ArrayList<>();
        for (Token token : tokens) {
            CommonToken one = new CommonToken(token.getType(), token.getText());
            one.setLine(token.getLine());
            one.setCharPositionInLine(token.getCharPositionInLine());
            body.add(one);
        }
        RustParser parser = new RustParser(new CommonTokenStream(new ListTokenSource(body)));
        // The body of a macro that is written for another language holds no
        // item the grammar can read, and the errors of the reading are not
        // the errors of the file.
        parser.removeErrorListeners();
        RustParser.BlockExpressionContext block = parser.blockExpression();
        List<RustParser.ItemContext> items = new ArrayList<>();
        collectItems(block, items);
        return items;
    }

    /**
     * The blocks that a body holds.
     *
     * <p>The blocks are the pairs of braces that stand at the level of the
     * body: the body of the macro holds the blocks, and the blocks hold
     * the declarations.
     *
     * @param tokens the tokens of the body
     * @return the blocks the body holds
     */
    private static List<List<Token>> blocksOf(List<Token> tokens) {
        List<List<Token>> blocks = new ArrayList<>();
        List<Integer> open = new ArrayList<>();
        for (int index = 0; index < tokens.size(); index++) {
            int type = tokens.get(index).getType();
            if (type == RustParser.LCURLYBRACE) {
                open.add(index);
            } else if (type == RustParser.RCURLYBRACE && !open.isEmpty()) {
                int start = open.remove(open.size() - 1);
                if (open.size() == 1) {
                    // The block stands at the level of the body.
                    blocks.add(new ArrayList<>(tokens.subList(start, index + 1)));
                }
            }
        }
        return blocks;
    }

    /** The tokens of a tree, in the order they were written in. */
    private static void collectTokens(ParseTree node, List<Token> out) {
        if (node == null) {
            return;
        }
        if (node instanceof TerminalNode terminal) {
            out.add(terminal.getSymbol());
            return;
        }
        for (int i = 0; i < node.getChildCount(); i++) {
            collectTokens(node.getChild(i), out);
        }
    }

    /**
     * The items that a tree holds.
     *
     * <p>The items of a body are the declarations of the module that
     * holds the macro invocation, and the items of an item are read when
     * the item itself is registered: the walk stops at the items it
     * finds. The body of a function is not the body of the module, and
     * the walk stops there as well.
     *
     * @param node  the tree
     * @param items the items that are found
     */
    private static void collectItems(ParseTree node, List<RustParser.ItemContext> items) {
        if (node == null) {
            return;
        }
        if (node instanceof RustParser.ItemContext item) {
            items.add(item);
            return;
        }
        if (node instanceof RustParser.Function_Context) {
            // The body of a function is not the body of the module.
            return;
        }
        for (int i = 0; i < node.getChildCount(); i++) {
            collectItems(node.getChild(i), items);
        }
    }

    // ---- the members --------------------------------------------------------

    /** Registers the members of a module. */
    private void registerMembers(RustFile file,
                                 PackageNode pkg,
                                 List<RustParser.ItemContext> items,
                                 RustModelBuilder builder,
                                 RustResolver resolver,
                                 Deferred deferred,
                                 List<MemberContext> contexts) {
        if (items == null) {
            return;
        }
        for (RustParser.ItemContext item : items) {
            RustParser.VisItemContext vis = item.visItem();
            if (vis == null) {
                RustParser.MacroItemContext macro = item.macroItem();
                if (macro != null && macro.macroRulesDefinition() != null) {
                    // A macro is a function of the module: it is called like
                    // one and it belongs to no type.
                    registerMacro(file, pkg, macro.macroRulesDefinition(), builder, contexts);
                }
                continue;
            }
            RustParser.ModuleContext module = vis.module();
            if (module != null) {
                String name = nameOf(module.identifier());
                PackageNode child = builder.packageFor(pkg.fqn() + "." + name, name, pkg,
                        file.path().toString());
                registerMembers(file, child, module.item(), builder, resolver, deferred, contexts);
                continue;
            }
            RustParser.Function_Context function = vis.function_();
            if (function != null) {
                addContext(contexts, registerFunction(file, pkg, null, function, vis.visibility(),
                        builder, resolver));
                continue;
            }
            RustParser.StaticItemContext constant = vis.staticItem();
            if (constant != null) {
                registerGlobal(file, pkg, nameOf(constant.identifier()), constant.type_(),
                        vis.visibility(), constant.getStart().getLine(), true, builder, deferred);
                continue;
            }
            RustParser.ConstantItemContext item2 = vis.constantItem();
            if (item2 != null) {
                registerGlobal(file, pkg, nameOf(item2.identifier()), item2.type_(),
                        vis.visibility(), item2.getStart().getLine(), false, builder, deferred);
                continue;
            }
            RustParser.Trait_Context trait = vis.trait_();
            if (trait != null) {
                registerTraitMembers(file, pkg, trait, builder, resolver, contexts);
                recordSupertraits(file, pkg, trait, builder);
                continue;
            }
            RustParser.ImplementationContext implementation = vis.implementation();
            if (implementation != null) {
                registerImplementation(file, pkg, implementation, builder, resolver,
                        deferred, contexts);
            }
        }
    }

    /** Registers the methods a trait promises. */
    private void registerTraitMembers(RustFile file,
                                      PackageNode pkg,
                                      RustParser.Trait_Context trait,
                                      RustModelBuilder builder,
                                      RustResolver resolver,
                                      List<MemberContext> contexts) {
        TypeNode type = builder.typeByFqn(pkg.fqn() + "." + nameOf(trait.identifier()));
        if (type == null) {
            return;
        }
        for (RustParser.AssociatedItemContext associated : trait.associatedItem()) {
            RustParser.Function_Context function = associated.function_();
            if (function != null) {
                addContext(contexts, registerFunction(file, pkg, type, function, associated.visibility(),
                        builder, resolver));
            }
        }
    }

    /**
     * Registers the members of an implementation.
     *
     * <p>An implementation does not create a type: the members it holds are
     * the members of the type it is of. The implementation of a trait adds
     * the edge between the type and the trait.
     */
    private void registerImplementation(RustFile file,
                                        PackageNode pkg,
                                        RustParser.ImplementationContext implementation,
                                        RustModelBuilder builder,
                                        RustResolver resolver,
                                        Deferred deferred,
                                        List<MemberContext> contexts) {
        RustParser.InherentImplContext inherent = implementation.inherentImpl();
        RustParser.TraitImplContext traitImpl = implementation.traitImpl();
        if (inherent == null && traitImpl == null) {
            return;
        }
        List<RustParser.AssociatedItemContext> associated = inherent != null
                ? inherent.associatedItem()
                : traitImpl.associatedItem();
        // A declaration that stands inside the body of a method is a
        // declaration of the module that holds the method.
        List<RustParser.Function_Context> methods = new ArrayList<>();
        for (RustParser.AssociatedItemContext item : associated) {
            if (item.function_() != null) {
                methods.add(item.function_());
            }
        }
        registerLocalTypes(file, pkg, methods, builder, deferred);
        // The type parameters of the implementation are declared by the
        // implementation itself, and a name of one of them stands for a type
        // that the source declares and not for a type the project is missing.
        builder.declareTypeParameters(pkg, typeParameterNames(
                inherent != null ? inherent.genericParams() : traitImpl.genericParams()));
        RustParser.Type_Context ownerType = inherent != null ? inherent.type_() : traitImpl.type_();
        TypeNode owner = resolveType(RustTypeReader.read(ownerType),
                RustTypeReader.qualifier(ownerType), pkg, builder);
        // An implementation of a type parameter is an implementation for
        // every type: its members belong to no type of the model, and they
        // are the functions of the module that implements them.
        boolean blanket = owner == null
                && builder.isTypeParameter(pkg, RustTypeReader.read(ownerType));
        if (owner == null && !blanket) {
            // The implementation is of a type the model does not hold, so
            // its members belong to no type of the model.
            return;
        }
        if (traitImpl != null && owner != null) {
            recordTraitImplementation(file, pkg, owner, traitImpl, builder);
        }
        for (RustParser.AssociatedItemContext item : associated) {
            RustParser.Function_Context function = item.function_();
            if (function != null) {
                addContext(contexts, registerFunction(file, pkg, owner, function, item.visibility(),
                        builder, resolver));
                continue;
            }
            RustParser.ConstantItemContext constant = item.constantItem();
            if (constant != null) {
                if (owner == null) {
                    // The implementation is for every type, so the constant
                    // belongs to the module that holds it.
                    registerGlobal(file, pkg, nameOf(constant.identifier()), constant.type_(),
                            item.visibility(), constant.getStart().getLine(),
                            true, builder, deferred);
                    continue;
                }
                // A constant of an implementation belongs to the type it is
                // of, and not to the module.
                addField(file, pkg, owner, nameOf(constant.identifier()), constant.type_(),
                        visibilityOf(item.visibility()), constant.getStart().getLine(),
                        builder, deferred);
            }
        }
    }

    /** Records that a type keeps a promise. */
    private void recordTraitImplementation(RustFile file,
                                          PackageNode pkg,
                                          TypeNode owner,
                                          RustParser.TraitImplContext traitImpl,
                                          RustModelBuilder builder) {
        String name = RustTypeReader.read(traitImpl.typePath());
        if (name == null) {
            return;
        }
        TypeNode trait = resolveType(name, qualifierOfPath(traitImpl.typePath()), pkg, builder);
        if (trait != null) {
            builder.countReference(ReferenceKind.INHERIT, true);
            builder.recordInheritance(owner, trait);
            return;
        }
        if (isProjectPath(qualifierOfPath(traitImpl.typePath()), pkg, builder)) {
            // The promise is one of the project, and the model does not
            // hold it: the sample says where the name stands.
            builder.countUnresolved(ReferenceKind.INHERIT, file.path().toString(),
                    traitImpl.getStart().getLine(), name);
        }
    }

    /**
     * Adds a member to the list of the members that are still to be read.
     *
     * <p>A member whose name could not be read is not a member of the model,
     * so it is not added.
     *
     * @param contexts the members that are still to be read
     * @param context  the member that was read
     */
    private static void addContext(List<MemberContext> contexts, MemberContext context) {
        if (context != null) {
            contexts.add(context);
        }
    }

    /** Registers a function of a module. */
    private void registerMacro(RustFile file,
                               PackageNode pkg,
                               RustParser.MacroRulesDefinitionContext macro,
                               RustModelBuilder builder,
                               List<MemberContext> contexts) {
        String name = nameOf(macro.identifier());
        if (name == null) {
            // The definition could not be read: there is no name to give.
            return;
        }
        int start = macro.getStart().getLine();
        int end = macro.getStop().getLine();
        BehaviouralNode member = builder.addMethod(pkg.fqn() + "." + name + "(0)", name, null, pkg,
                file.path().toString(), start, end, 1, Math.max(end - start + 1, 0),
                SourceLines.countCodeLines(file.lines(), start, end, CommentStyle.C_LIKE),
                false, true, false);
        member.setVisibility(Visibility.PRIVATE);
        addLineHashes(member, file.lines(), start, end);
        contexts.add(new MemberContext(file, pkg, null, member, null));
    }

    /** Registers a function, and the member it becomes. */
    private MemberContext registerFunction(RustFile file,
                                           PackageNode pkg,
                                           TypeNode owner,
                                           RustParser.Function_Context function,
                                           RustParser.VisibilityContext visibility,
                                           RustModelBuilder builder,
                                           RustResolver resolver) {
        String name = nameOf(function.identifier());
        if (name == null) {
            // The function could not be read: there is no name to give.
            return null;
        }
        // The type parameters of the function are declared by the function
        // itself, and a name of one of them stands for a type that the
        // source declares and not for a type the project is missing.
        builder.declareTypeParameters(pkg, typeParameterNames(function.genericParams()));
        int arity = arity(function.functionParameters());
        int start = function.getStart().getLine();
        int end = function.getStop().getLine();
        String fqn = (owner != null ? owner.fqn() : pkg.fqn()) + "." + name + "(" + arity + ")";
        int complexity = new RustComplexity().of(function.blockExpression());
        BehaviouralNode member = builder.addMethod(fqn, name, owner, pkg,
                file.path().toString(), start, end, complexity,
                Math.max(end - start + 1, 0),
                SourceLines.countCodeLines(file.lines(), start, end, CommentStyle.C_LIKE),
                isConstructor(name, owner), owner == null, isPublic(visibility));
        member.setVisibility(visibilityOf(visibility));
        member.setMaxNestingDepth(nestingOf(function.blockExpression()));
        member.setParameterTypes(parameterTypes(function, pkg, builder, resolver));
        addLineHashes(member, file.lines(), start, end);

        // The types the signature names.
        RustParser.FunctionParametersContext parameters = function.functionParameters();
        if (parameters != null) {
            for (RustParser.FunctionParamContext parameter : parameters.functionParam()) {
                String written = RustTypeReader.read(parameter);
                String qualifier = qualifierOfParameter(parameter);
                if (written == null) {
                    // A promise names the trait whose members the value
                    // carries, and the trait is a type of the model. The
                    // promise is written with the module it belongs to,
                    // and the module tells where the trait comes from.
                    written = RustTypeReader.readPromise(parameter);
                }
                recordTypeReference(member, written, qualifier, pkg, file.path().toString(),
                        parameter.getStart().getLine(), builder);
            }
        }
        RustParser.FunctionReturnTypeContext returned = function.functionReturnType();
        if (returned != null) {
            TypeNode target = recordTypeReference(member, RustTypeReader.read(returned.type_()),
                    RustTypeReader.qualifier(returned.type_()), pkg, file.path().toString(),
                    returned.getStart().getLine(), builder);
            if (target != null) {
                member.setReturnTypeFqn(target.fqn());
            }
        }
        return new MemberContext(file, pkg, owner, member, function);
    }

    /** Registers a global variable of a module. */
    private void registerGlobal(RustFile file,
                                PackageNode pkg,
                                String name,
                                RustParser.Type_Context written,
                                RustParser.VisibilityContext visibility,
                                int line,
                                boolean isStatic,
                                RustModelBuilder builder,
                                Deferred deferred) {
        if (name == null) {
            // The declaration could not be read: there is no name to give.
            return;
        }
        StructuralNode variable = builder.addGlobal(pkg.fqn() + "." + name, name, pkg,
                file.path().toString(), line, line, isStatic);
        variable.setVisibility(visibilityOf(visibility));
        deferred.fields.add(new FieldType(variable, pkg, pkg, RustTypeReader.read(written),
                RustTypeReader.qualifier(written), file.path().toString(), line));
    }

    /**
     * The types of the parameters of a signature.
     *
     * <p>The resolver reads them, and the frontend tells them apart: a type
     * the project holds is named by its qualified name, and a type the
     * project does not hold is named the way the source writes it.
     */
    private List<String> parameterTypes(RustParser.Function_Context function,
                                        PackageNode pkg,
                                        RustModelBuilder builder,
                                        RustResolver resolver) {
        List<String> written = resolver.parameterTypes(function.functionParameters());
        if (written == null || written.isEmpty()) {
            written = new ArrayList<>();
            RustParser.FunctionParametersContext parameters = function.functionParameters();
            if (parameters != null) {
                for (RustParser.FunctionParamContext parameter : parameters.functionParam()) {
                    String name = RustTypeReader.read(parameter);
                    if (name != null) {
                        written.add(name);
                    }
                }
            }
        }
        List<String> out = new ArrayList<>();
        for (String name : written) {
            if (name == null) {
                continue;
            }
            TypeNode target = resolveType(name, null, pkg, builder);
            out.add(target == null ? name : target.fqn());
        }
        return out;
    }

    // ---- the bodies ---------------------------------------------------------

    /** Reads the body of a member and draws the edges it holds. */
    private void analyse(MemberContext context,
                         RustModelBuilder builder,
                         RustResolver resolver,
                         List<StructuralNode> globals) {
        BehaviouralNode member = context.member();
        RustParser.Function_Context function = context.function();
        if (function == null) {
            return;
        }
        RustParser.BlockExpressionContext body = function.blockExpression();
        if (body == null) {
            return;
        }
        Scope scope = new Scope();
        RustParser.FunctionParametersContext parameters = function.functionParameters();
        if (parameters != null) {
            for (RustParser.FunctionParamContext parameter : parameters.functionParam()) {
                String name = nameOf(parameter);
                if (name == null) {
                    continue;
                }
                String written = RustTypeReader.read(parameter);
                String qualifier = qualifierOfParameter(parameter);
                if (written == null) {
                    // A value of a promise carries the members of the trait
                    // it promises, so the trait is the type of the value.
                    written = RustTypeReader.readPromise(parameter);
                }
                TypeNode type = resolveType(written, qualifier, context.packageNode(), builder);
                scope.declare(name, type);
                resolver.rememberVariable(member, name, type == null ? written : type.fqn());
            }
        }
        visit(body, context, scope, builder, resolver);
        recordGlobalAccesses(member, body, scope, globals, builder);
    }

    /** Reads the tree of a body. */
    private void visit(ParseTree node,
                       MemberContext context,
                       Scope scope,
                       RustModelBuilder builder,
                       RustResolver resolver) {
        if (node == null) {
            return;
        }
        if (node instanceof RustParser.FieldExpressionContext access) {
            recordFieldAccess(access, context, scope, builder, resolver);
        } else if (node instanceof RustParser.MethodCallExpressionContext call) {
            recordMethodCall(call, context, scope, builder, resolver);
        } else if (node instanceof RustParser.CallExpressionContext call) {
            recordPlainCall(call, context, scope, builder, resolver);
        } else if (node instanceof RustParser.MacroInvocationAsExpressionContext macro) {
            recordMacroCall(macro, context, builder, resolver);
        } else if (node instanceof RustParser.LetStatementContext statement) {
            recordLet(statement, context, scope, builder, resolver);
        } else if (node instanceof RustParser.StructExpression_Context expression) {
            recordStructExpression(expression, context, builder);
        } else if (node instanceof RustParser.AssignmentExpressionContext assignment) {
            recordOwnWrite(assignment.expression(0), context, scope, builder, resolver);
        } else if (node instanceof RustParser.CompoundAssignmentExpressionContext assignment) {
            recordOwnWrite(assignment.expression(0), context, scope, builder, resolver);
        }
        for (int i = 0; i < node.getChildCount(); i++) {
            visit(node.getChild(i), context, scope, builder, resolver);
        }
    }

    /**
     * Records that a member writes the data of its own type.
     *
     * <p>The accessor of Rust is decided on the body of the member, and a
     * body that writes the state of its own type is not the body of a
     * reader. The write is noted here, so that the resolver can tell a
     * reader from a writer.
     */
    private void recordOwnWrite(RustParser.ExpressionContext target,
                                MemberContext context,
                                Scope scope,
                                RustModelBuilder builder,
                                RustResolver resolver) {
        if (!(target instanceof RustParser.FieldExpressionContext access)) {
            return;
        }
        String name = nameOf(access.identifier());
        if (name == null) {
            return;
        }
        TypeNode receiver = typeOf(access.expression(), context, scope, builder, resolver);
        if (receiver == null || context.owner() == null) {
            return;
        }
        StructuralNode field = builder.fieldOf(receiver, name);
        if (field == null || field.owner() != context.owner()) {
            return;
        }
        resolver.markOwnWrite(context.member());
    }

    /** Records that a member reads a field. */
    private void recordFieldAccess(RustParser.FieldExpressionContext access,
                                   MemberContext context,
                                   Scope scope,
                                   RustModelBuilder builder,
                                   RustResolver resolver) {
        String name = nameOf(access.identifier());
        TypeNode receiver = typeOf(access.expression(), context, scope, builder, resolver);
        if (receiver == null) {
            // The type of the value is not one of the project, so the
            // frontend did not look for the attribute in the model.
            return;
        }
        StructuralNode field = builder.fieldOf(receiver, name);
        if (field == null) {
            // The value is a type of the project, so the attribute belongs
            // to the project and the model does not hold it.
            builder.countUnresolved(ReferenceKind.FIELD, context.file().path().toString(),
                    access.getStart().getLine(), name);
            return;
        }
        builder.countReference(ReferenceKind.FIELD, true);
        builder.recordAccess(context.member(), field, context.owner());
    }

    /** Records a call that is made on a value. */
    private void recordMethodCall(RustParser.MethodCallExpressionContext call,
                                  MemberContext context,
                                  Scope scope,
                                  RustModelBuilder builder,
                                  RustResolver resolver) {
        String name = RustTypeReader.simpleName(call.pathExprSegment().getText());
        if (name == null) {
            return;
        }
        List<String> arguments = argumentTypes(call.callParams(), context, scope, builder);
        TypeNode receiver = typeOf(call.expression(), context, scope, builder, resolver);
        // The type of the receiver is known, so the call reaches the member
        // of that type and of the promises it keeps, and nothing else.
        BehaviouralNode target = resolver.resolveOn(context.member(),
                receiver == null ? null : receiver.fqn(), name, arguments);
        if (target != null) {
            builder.countReference(ReferenceKind.CALL, true);
            builder.recordCall(context.member(), target, target.owner());
        } else {
            builder.recordUnresolvedCall(context.member(), guessFqn(context, name, arguments.size()),
                    receiver);
        }
        recordCallChain(call, context, scope, builder, resolver);
    }

    /** Records a call whose name is written on its own. */
    private void recordPlainCall(RustParser.CallExpressionContext call,
                                 MemberContext context,
                                 Scope scope,
                                 RustModelBuilder builder,
                                 RustResolver resolver) {
        String name = nameOf(call.expression());
        if (name == null) {
            return;
        }
        List<String> arguments = argumentTypes(call.callParams(), context, scope, builder);
        // A call that is made by its path reaches a free function of the
        // module or an associated function of a type.
        BehaviouralNode target = resolver.resolveByPath(context.member(), name, arguments);
        if (target != null) {
            builder.countReference(ReferenceKind.CALL, true);
            builder.recordCall(context.member(), target, target.owner());
        } else {
            // The name may be a function of the standard library, or one of
            // another module of the project: the frontend cannot tell.
            builder.recordUnresolvedCall(context.member(), guessFqn(context, name, arguments.size()), null);
        }
        recordCallChain(call, context, scope, builder, resolver);
    }

    /** Records a call of a macro. */
    private void recordMacroCall(RustParser.MacroInvocationAsExpressionContext macro,
                                 MemberContext context,
                                 RustModelBuilder builder,
                                 RustResolver resolver) {
        RustParser.MacroInvocationContext invocation = macro.macroInvocation();
        if (invocation == null) {
            return;
        }
        String name = nameOf(invocation.simplePath());
        if (name == null) {
            return;
        }
        BehaviouralNode target = resolver.resolveByPath(context.member(), name, List.of());
        if (target != null) {
            builder.countReference(ReferenceKind.CALL, true);
            builder.recordCall(context.member(), target, target.owner());
            return;
        }
        builder.recordUnresolvedCall(context.member(), context.packageNode().fqn() + "." + name + "(0)",
                null);
    }

    /** Records that a body declares a variable. */
    private void recordLet(RustParser.LetStatementContext statement,
                           MemberContext context,
                           Scope scope,
                           RustModelBuilder builder,
                           RustResolver resolver) {
        String name = patternName(statement.patternNoTopAlt());
        if (name == null) {
            return;
        }
        TypeNode type = null;
        if (statement.type_() != null) {
            type = recordTypeReference(context.member(), RustTypeReader.read(statement.type_()),
                    RustTypeReader.qualifier(statement.type_()), context.packageNode(),
                    context.file().path().toString(), statement.getStart().getLine(), builder);
        }
        if (type == null) {
            type = unitStructType(statement.expression(), context, scope, builder);
        }
        scope.declare(name, type);
        resolver.rememberVariable(context.member(), name,
                type == null ? null : type.fqn());
    }

    /**
     * The type of a binding that names a unit structure.
     *
     * <p>A unit structure is written {@code struct Empty;} and has no
     * field, so its name is a value of its own type: a body that binds the
     * name to a variable holds a value of that type, and the calls on that
     * variable reach the members of that type. Nothing else is guessed: a
     * binding whose value is built, called or read keeps the type the
     * source writes down.
     *
     * @param expression the value the binding is given
     * @param context    the member the binding stands in
     * @param scope      the variables of the body
     * @param builder    the model the builder writes
     * @return the type of the binding, or null when it is not known
     */
    private TypeNode unitStructType(RustParser.ExpressionContext expression,
                                    MemberContext context,
                                    Scope scope,
                                    RustModelBuilder builder) {
        if (!(expression instanceof RustParser.PathExpression_Context path)) {
            return null;
        }
        RustParser.PathInExpressionContext in = path.pathExpression().pathInExpression();
        String name = nameOf(in);
        if (name == null || scope.typeOf(name) != null) {
            return null;
        }
        TypeNode type = resolveType(name, qualifierOfPath(in), context.packageNode(), builder);
        if (type == null || !builder.isUnitStruct(type)) {
            return null;
        }
        recordTypeReference(context.member(), name, qualifierOfPath(in),
                context.packageNode(), context.file().path().toString(),
                expression.getStart().getLine(), builder);
        return type;
    }

    /** Records that a body builds a value of a type. */
    private void recordStructExpression(RustParser.StructExpression_Context expression,
                                        MemberContext context,
                                        RustModelBuilder builder) {
        RustParser.StructExpressionContext struct = expression.structExpression();
        if (struct == null) {
            return;
        }
        RustParser.PathInExpressionContext path = null;
        if (struct.structExprStruct() != null) {
            path = struct.structExprStruct().pathInExpression();
        } else if (struct.structExprTuple() != null) {
            path = struct.structExprTuple().pathInExpression();
        } else if (struct.structExprUnit() != null) {
            path = struct.structExprUnit().pathInExpression();
        }
        if (path == null) {
            return;
        }
        recordTypeReference(context.member(), nameOf(path), qualifierOfPath(path),
                context.packageNode(), context.file().path().toString(),
                expression.getStart().getLine(), builder);
    }

    /**
     * The type of the value an expression stands for.
     *
     * <p>The receiver of a member is the type of the enclosing type when it
     * is {@code self}, and the type of a local variable otherwise. The
     * result of a call is the type the called member returns, when the call
     * reaches a member and the type it returns is one of the project. A
     * value whose type is not written down is not known, and the frontend
     * does not guess it.
     */
    private TypeNode typeOf(RustParser.ExpressionContext expression,
                            MemberContext context,
                            Scope scope,
                            RustModelBuilder builder,
                            RustResolver resolver) {
        if (expression == null) {
            return null;
        }
        if (expression instanceof RustParser.FieldExpressionContext access) {
            TypeNode receiver = typeOf(access.expression(), context, scope, builder, resolver);
            if (receiver == null) {
                return null;
            }
            StructuralNode field = builder.fieldOf(receiver, nameOf(access.identifier()));
            if (field == null || field.typeFqn() == null) {
                return null;
            }
            return builder.typeByFqn(field.typeFqn());
        }
        if (isCall(expression)) {
            // The value a call returns is the value the called member
            // returns.
            BehaviouralNode target = resolveCall(expression, context, scope, builder, resolver);
            if (target == null || target.returnTypeFqn() == null) {
                return null;
            }
            return builder.typeByFqn(target.returnTypeFqn());
        }
        if (expression instanceof RustParser.PathExpression_Context path) {
            String name = nameOf(path.pathExpression());
            if (name == null) {
                return null;
            }
            if ("self".equals(name)) {
                return context.owner();
            }
            return scope.typeOf(name);
        }
        return null;
    }

    /**
     * The member that a call reaches, or null when the call reaches none.
     *
     * <p>The call is resolved the way it is recorded: a call that is made
     * on a value reaches a member of the type of the value and of the
     * promises it keeps, and a call that is made by its path reaches a free
     * function of the module or an associated function of a type.
     */
    private BehaviouralNode resolveCall(RustParser.ExpressionContext call,
                                        MemberContext context,
                                        Scope scope,
                                        RustModelBuilder builder,
                                        RustResolver resolver) {
        if (call instanceof RustParser.MethodCallExpressionContext method) {
            String name = RustTypeReader.simpleName(method.pathExprSegment().getText());
            if (name == null) {
                return null;
            }
            List<String> arguments = argumentTypes(method.callParams(), context, scope, builder);
            TypeNode receiver = typeOf(method.expression(), context, scope, builder, resolver);
            return resolver.resolveOn(context.member(),
                    receiver == null ? null : receiver.fqn(), name, arguments);
        }
        if (call instanceof RustParser.CallExpressionContext plain) {
            String name = nameOf(plain.expression());
            if (name == null) {
                return null;
            }
            List<String> arguments = argumentTypes(plain.callParams(), context, scope, builder);
            return resolver.resolveByPath(context.member(), name, arguments);
        }
        return null;
    }

    /**
     * Records the chain of calls that ends at the given call.
     *
     * <p>A chain is a call that is made on the result of another call, as
     * in {@code a.b().c()}. It spreads one request over several objects,
     * which is what the core counts as a message chain.
     *
     * <p>The chain is the list of the qualified names of the calls that
     * form it, the receiver of the chain first: the names come out in the
     * order in which the calls are written. A chain whose calls cannot all
     * be resolved is left out, because an unresolved call has no qualified
     * name.
     *
     * <p>Only the outermost call of a chain records it: the inner calls are
     * part of a longer chain and are skipped.
     */
    private void recordCallChain(RustParser.ExpressionContext call,
                                 MemberContext context,
                                 Scope scope,
                                 RustModelBuilder builder,
                                 RustResolver resolver) {
        if (isPartOfLongerChain(call)) {
            return;
        }
        List<String> chain = new ArrayList<>();
        RustParser.ExpressionContext current = call;
        while (true) {
            BehaviouralNode target = resolveCall(current, context, scope, builder, resolver);
            if (target == null) {
                // One unresolved call leaves the whole chain unknown.
                return;
            }
            chain.add(0, target.fqn());
            RustParser.ExpressionContext receiver = receiverOf(current);
            if (!isCall(receiver)) {
                break;
            }
            current = receiver;
        }
        if (chain.size() > 1) {
            context.member().addCallChain(chain);
        }
    }

    /** Whether the given call is only part of a chain that starts further out. */
    private static boolean isPartOfLongerChain(RustParser.ExpressionContext call) {
        ParseTree parent = call.getParent();
        if (parent instanceof RustParser.MethodCallExpressionContext outer) {
            return outer.expression() == call;
        }
        if (parent instanceof RustParser.CallExpressionContext outer) {
            return outer.expression() == call;
        }
        return false;
    }

    /** The expression that stands for the receiver of the given call. */
    private static RustParser.ExpressionContext receiverOf(RustParser.ExpressionContext call) {
        if (call instanceof RustParser.MethodCallExpressionContext method) {
            return method.expression();
        }
        if (call instanceof RustParser.CallExpressionContext plain) {
            return plain.expression();
        }
        return null;
    }

    /** Whether the given expression is a call. */
    private static boolean isCall(RustParser.ExpressionContext expression) {
        return expression instanceof RustParser.MethodCallExpressionContext
                || expression instanceof RustParser.CallExpressionContext;
    }

    /** The types of the arguments of a call. */
    private List<String> argumentTypes(RustParser.CallParamsContext params,
                                       MemberContext context,
                                       Scope scope,
                                       RustModelBuilder builder) {
        List<String> out = new ArrayList<>();
        if (params == null) {
            return out;
        }
        for (RustParser.ExpressionContext argument : params.expression()) {
            String type = argumentType(argument, context, scope, builder);
            out.add(type == null ? "" : type);
        }
        return out;
    }

    /** The type of the value an argument stands for. */
    private String argumentType(RustParser.ExpressionContext argument,
                                MemberContext context,
                                Scope scope,
                                RustModelBuilder builder) {
        if (argument instanceof RustParser.LiteralExpression_Context literal) {
            return literalType(literal.literalExpression());
        }
        if (argument instanceof RustParser.PathExpression_Context path) {
            String name = nameOf(path.pathExpression());
            if (name == null) {
                return "";
            }
            TypeNode type = scope.typeOf(name);
            return type == null ? name : type.fqn();
        }
        return "";
    }

    /** The type of a literal. */
    private static String literalType(RustParser.LiteralExpressionContext literal) {
        if (literal == null) {
            return "";
        }
        if (literal.INTEGER_LITERAL() != null) {
            return "i32";
        }
        if (literal.FLOAT_LITERAL() != null) {
            return "f64";
        }
        if (literal.STRING_LITERAL() != null || literal.RAW_STRING_LITERAL() != null) {
            return "str";
        }
        if (literal.CHAR_LITERAL() != null) {
            return "char";
        }
        if (literal.KW_TRUE() != null || literal.KW_FALSE() != null) {
            return "bool";
        }
        return "";
    }

    /**
     * Records that a member reads a global variable.
     *
     * <p>The globals of the whole project are looked at, not only the ones
     * of the package of the member: a member may well read a global of
     * another module, and that is exactly the dependency the criterion of
     * the global data access is about.
     *
     * <p>A local variable of the same name hides the global: the name stands
     * for the local one, and the global is not read at all.
     */
    private void recordGlobalAccesses(BehaviouralNode member,
                                      ParseTree body,
                                      Scope scope,
                                      List<StructuralNode> globals,
                                      RustModelBuilder builder) {
        if (globals.isEmpty()) {
            return;
        }
        Set<String> identifiers = new LinkedHashSet<>();
        collectIdentifiers(body, identifiers);
        Map<String, List<StructuralNode>> byName = new LinkedHashMap<>();
        for (StructuralNode global : globals) {
            byName.computeIfAbsent(global.simpleName(), k -> new ArrayList<>()).add(global);
        }
        for (Map.Entry<String, List<StructuralNode>> entry : byName.entrySet()) {
            if (entry.getValue().size() > 1) {
                // Two globals of the same name cannot be told apart.
                continue;
            }
            if (!identifiers.contains(entry.getKey())) {
                continue;
            }
            if (scope.names().contains(entry.getKey())) {
                continue;
            }
            builder.recordGlobalAccess(member, entry.getValue().get(0));
        }
    }

    /** The global variables of the project: the fields that belong to no type. */
    private static List<StructuralNode> globalsOf(SystemModel model) {
        List<StructuralNode> globals = new ArrayList<>();
        for (PackageNode pkg : model.packages()) {
            for (StructuralNode field : pkg.fields()) {
                if (field.owner() == null) {
                    globals.add(field);
                }
            }
        }
        return globals;
    }

    /** The names that the body of a member stands on. */
    private static void collectIdentifiers(ParseTree node, Set<String> out) {
        if (node == null) {
            return;
        }
        if (node instanceof RustParser.LiteralExpression_Context literal) {
            if (literal.literalExpression() != null) {
                // A literal holds a value, not a name.
                return;
            }
        }
        if (node instanceof TerminalNode terminal) {
            String text = terminal.getText();
            if (isName(text)) {
                out.add(text);
            }
            return;
        }
        for (int i = 0; i < node.getChildCount(); i++) {
            collectIdentifiers(node.getChild(i), out);
        }
    }

    /** Whether a token of the program is a name. */
    private static boolean isName(String text) {
        if (text == null || text.isEmpty()) {
            return false;
        }
        char first = text.charAt(0);
        if (!Character.isLetter(first) && first != '_') {
            return false;
        }
        for (int i = 1; i < text.length(); i++) {
            char c = text.charAt(i);
            if (!Character.isLetterOrDigit(c) && c != '_') {
                return false;
            }
        }
        return true;
    }

    // ---- the use declarations ------------------------------------------------

    /**
     * Records that a module depends on another one.
     *
     * <p>A use declaration is a dependency of the module that reads it, and
     * it is often the only one: a module may well use another one and name
     * none of its types.
     */
    private void recordUse(Use use, RustModelBuilder builder) {
        if (use.path() == null || use.path().isBlank()) {
            return;
        }
        PackageNode target = moduleOf(use.path(), builder);
        if (target == null || target == use.source()) {
            return;
        }
        builder.recordPackageDependency(use.source(), target);
    }

    /**
     * The module a path of a use declaration names.
     *
     * <p>The path starts with the crate itself, with {@code self} or with
     * {@code super}: those three words are not modules of the project, and
     * the rest of the path is the module the names come from. The module is
     * the package of the project whose name ends with the path.
     *
     * @param path    the path as it was written
     * @param builder the builder the model is written with
     * @return the module, or null when the path names none of the project
     */
    private PackageNode moduleOf(String path, RustModelBuilder builder) {
        List<String> segments = new ArrayList<>();
        for (String segment : path.split("::")) {
            if (!segment.isBlank()) {
                segments.add(segment);
            }
        }
        while (!segments.isEmpty()) {
            String first = segments.get(0);
            if (first.equals("crate") || first.equals("self") || first.equals("super")) {
                segments.remove(0);
                continue;
            }
            break;
        }
        if (segments.isEmpty()) {
            return null;
        }
        String suffix = String.join(".", segments);
        PackageNode found = null;
        for (PackageNode candidate : builder.packages().values()) {
            String fqn = candidate.fqn();
            if (!fqn.equals(suffix) && !fqn.endsWith("." + suffix)) {
                continue;
            }
            if (found == null || fqn.length() > found.fqn().length()) {
                found = candidate;
            }
        }
        return found;
    }

    /**
     * The modules a use declaration takes its names from.
     *
     * <p>A use declaration names a module and the names it takes from it.
     * The names may be written one by one, in a group, or with a star that
     * takes every name of the module. The module of a name that is written
     * on its own is the path without the name, and the module of a group
     * is the path of the group.
     *
     * @param tree   the tree of the declaration
     * @param prefix the path the declaration stands in
     * @return the path of every module the declaration names
     */
    private static List<String> pathsOf(RustParser.UseTreeContext tree, String prefix) {
        List<String> out = new ArrayList<>();
        if (tree == null) {
            return out;
        }
        String here = prefix;
        if (tree.simplePath() != null) {
            here = prefix.isEmpty()
                    ? tree.simplePath().getText()
                    : prefix + "::" + tree.simplePath().getText();
        }
        if (tree.STAR() != null) {
            // A star takes every name of the module.
            out.add(here);
            return out;
        }
        if (!tree.useTree().isEmpty()) {
            // A group takes names of the module of the group.
            out.add(here);
            for (RustParser.UseTreeContext nested : tree.useTree()) {
                if (!nested.useTree().isEmpty()) {
                    // A group inside a group names a module of its own.
                    out.addAll(pathsOf(nested, here));
                }
            }
            return out;
        }
        // A name that is written on its own comes from the module of the
        // path without the name.
        int last = here.lastIndexOf("::");
        if (last > 0) {
            out.add(here.substring(0, last));
        }
        return out;
    }

    /**
     * The names that a use declaration binds.
     *
     * <p>A declaration binds the last segment of the path it names, or the
     * name it is renamed to. A group binds the names it holds, and a star
     * binds every name of the module - and there is no name then that could
     * be told apart from the others.
     *
     * @param tree   the tree of the declaration
     * @param prefix the path the declaration stands in
     * @return the names the declaration binds
     */
    private static List<String> boundNames(RustParser.UseTreeContext tree, String prefix) {
        List<String> out = new ArrayList<>();
        if (tree == null) {
            return out;
        }
        String here = prefix;
        if (tree.simplePath() != null) {
            here = prefix.isEmpty()
                    ? tree.simplePath().getText()
                    : prefix + "::" + tree.simplePath().getText();
        }
        if (tree.STAR() != null) {
            // A star binds every name of the module: there is no name that
            // could be told apart from the others.
            return out;
        }
        if (!tree.useTree().isEmpty()) {
            // A group binds the names it holds.
            for (RustParser.UseTreeContext nested : tree.useTree()) {
                out.addAll(boundNames(nested, here));
            }
            return out;
        }
        String alias = aliasOf(tree);
        if (alias != null) {
            out.add(alias);
            return out;
        }
        String name = lastSegment(here);
        if ("self".equals(name)) {
            // The name "self" stands for the module of the path: the name it
            // binds is the last segment of the path of the module.
            name = lastSegment(here.substring(0, Math.max(0, here.length() - 6)));
        }
        if (!name.isEmpty()) {
            out.add(name);
        }
        return out;
    }

    /**
     * The names that a use declaration binds, and where they come from.
     *
     * <p>A declaration binds the last segment of the path it names, or
     * the name it is renamed to, and the name stands for the name that
     * the module of the path carries. A group binds the names it holds,
     * and they come from the module the group stands in. A star binds
     * every name of the module, and there is no name then that could be
     * told apart from the others.
     *
     * @param tree   the tree of the declaration
     * @param prefix the path the declaration stands in
     * @return the bindings of the declaration
     */
    private static List<RustModelBuilder.Bound> boundPaths(RustParser.UseTreeContext tree,
                                                           String prefix) {
        List<RustModelBuilder.Bound> out = new ArrayList<>();
        if (tree == null) {
            return out;
        }
        String here = prefix;
        if (tree.simplePath() != null) {
            here = prefix.isEmpty()
                    ? tree.simplePath().getText()
                    : prefix + "::" + tree.simplePath().getText();
        }
        if (tree.STAR() != null) {
            return out;
        }
        if (!tree.useTree().isEmpty()) {
            // A group binds the names it holds, and they come from the
            // module the group stands in.
            for (RustParser.UseTreeContext nested : tree.useTree()) {
                out.addAll(boundPaths(nested, here));
            }
            return out;
        }
        String alias = aliasOf(tree);
        if (here.endsWith("::self") || here.equals("self")) {
            // The name "self" stands for the module of the path: the
            // declaration binds that module under the name it carries.
            String module = here.equals("self")
                    ? prefix
                    : here.substring(0, here.length() - 6);
            String name = lastSegment(module);
            if (name == null || name.isEmpty()) {
                return out;
            }
            out.add(new RustModelBuilder.Bound(alias == null ? name : alias, module));
            return out;
        }
        String name = lastSegment(here);
        if (name == null || name.isEmpty()) {
            return out;
        }
        out.add(new RustModelBuilder.Bound(alias == null ? name : alias, here));
        return out;
    }

    /**
     * The modules a glob import takes its names from.
     *
     * <p>A use declaration may take the names of a whole module: the star
     * of the declaration names every name of the module the path of the
     * declaration names. The path is read as it was written, and the
     * module it names is looked for once every module of the project is
     * known.
     *
     * @param tree   the tree of the declaration
     * @param prefix the path the declaration stands in
     * @return the path of every module the declaration takes its names from
     */
    private static List<String> globPaths(RustParser.UseTreeContext tree, String prefix) {
        List<String> out = new ArrayList<>();
        if (tree == null) {
            return out;
        }
        String here = prefix;
        if (tree.simplePath() != null) {
            here = prefix.isEmpty()
                    ? tree.simplePath().getText()
                    : prefix + "::" + tree.simplePath().getText();
        }
        if (tree.STAR() != null) {
            // A star takes every name of the module the path names.
            out.add(here);
            return out;
        }
        if (!tree.useTree().isEmpty()) {
            // A group holds the paths of its own.
            for (RustParser.UseTreeContext nested : tree.useTree()) {
                out.addAll(globPaths(nested, here));
            }
        }
        return out;
    }

    /**
     * Records the names that the glob imports of the project hand out.
     *
     * <p>A glob import hands out every name of a module: the names of the
     * types the module declares and the names the module brings in
     * itself. The names are bound in the module that holds the import,
     * and every name stands for the thing it stands for in the module
     * that declares it.
     *
     * <p>The names of a module that is handed out may be the names of
     * another module that is handed out as well, so the names are read
     * again and again until they stop changing. A crate that hands out the
     * names of a module that hands out the names of another one is a chain
     * of a few links, and sixteen rounds walk it.
     *
     * @param deferred the declarations that were read
     * @param builder  the builder the model is written with
     */
    private void recordGlobs(Deferred deferred, RustModelBuilder builder) {
        boolean changed = true;
        int round = 0;
        while (changed && round < 16) {
            changed = false;
            round++;
            for (Glob glob : deferred.globs) {
                if (recordGlob(glob, builder)) {
                    changed = true;
                }
            }
        }
    }

    /**
     * Records the names that one glob import hands out.
     *
     * @param glob    the import
     * @param builder the builder the model is written with
     * @return whether a name was bound that was not bound before
     */
    private boolean recordGlob(Glob glob, RustModelBuilder builder) {
        List<String> segments = segmentsOfPath(glob.path());
        if (segments.isEmpty()) {
            return false;
        }
        PackageNode target = moduleOfSegments(segments, glob.packageNode(), builder, 0);
        if (target == null || target == glob.packageNode()) {
            // The module is not one of the project: the names it holds are
            // the names of another crate or of the standard library.
            return false;
        }
        if (builder.crateRootOf(target) != builder.crateRootOf(glob.packageNode())) {
            // The module belongs to another crate: the path of a name is
            // written in the crate that holds it.
            return false;
        }
        String prefix = pathOf(target, builder);
        boolean changed = false;
        for (TypeNode type : builder.typesOf(target)) {
            String name = type.simpleName();
            if (bindGlob(glob.packageNode(), name, prefix + "::" + name, builder)) {
                changed = true;
            }
        }
        for (Map.Entry<String, RustModelBuilder.Bound> entry
                : builder.bindingsOf(target).entrySet()) {
            String path = absoluteOf(entry.getValue().path(), target, builder);
            if (path == null) {
                // The name stands for a thing of another crate.
                continue;
            }
            if (bindGlob(glob.packageNode(), entry.getKey(), path, builder)) {
                changed = true;
            }
        }
        return changed;
    }

    /**
     * Binds a name that a glob import hands out.
     *
     * <p>A name that a use declaration binds is bound already, and a use
     * declaration that names a name is stronger than a glob that hands the
     * name out. Two modules that hand out the same name cannot be told
     * apart, and the one that was found first is the one that is kept.
     *
     * @param pkg     the module the name is bound in
     * @param name    the name
     * @param path    the path the name stands for
     * @param builder the builder the model is written with
     * @return whether a name was bound that was not bound before
     */
    private static boolean bindGlob(PackageNode pkg,
                                    String name,
                                    String path,
                                    RustModelBuilder builder) {
        if (pkg == null || name == null || name.isBlank()
                || path == null || path.isBlank()) {
            return false;
        }
        if (builder.bindingOf(pkg, name) != null) {
            // The name is bound already.
            return false;
        }
        return builder.declareBinding(pkg, name, path);
    }

    /**
     * The path of a thing a name stands for, written from the root of the
     * crate that holds it.
     *
     * <p>The path of a name is written in the module that holds it, and a
     * name that travels from a module to another one is written in the
     * module it came from. The path of the thing it stands for is written
     * from the root of the crate, so that it stands for the same thing
     * wherever it is read.
     *
     * <p>A path that names a module of another crate keeps the module it
     * names, and the name it stands for then comes from that crate: the
     * name is not a name of the project.
     *
     * @param path    the path as it was written
     * @param context the module the path stands in
     * @param builder the builder the model is written with
     * @return the path of the thing the name stands for
     */
    private static String absoluteOf(String path,
                                     PackageNode context,
                                     RustModelBuilder builder) {
        List<String> segments = segmentsOfPath(path);
        if (segments.isEmpty()) {
            return null;
        }
        if (segments.size() == 1) {
            // The name stands for the thing itself: it is the name of the
            // scope it is used in.
            return path;
        }
        String prefix = pathOf(context, builder);
        if (segments.get(0).equals("self")) {
            // The path stands in the module that holds it.
            return prefix + "::" + String.join("::", segments.subList(1, segments.size()));
        }
        if (segments.get(0).equals("crate")) {
            // The path is already written from the root of the crate.
            return path;
        }
        if (segments.get(0).equals("super")) {
            PackageNode outer = context == null ? null : context.parent();
            if (outer == null) {
                return path;
            }
            return pathOf(outer, builder) + "::"
                    + String.join("::", segments.subList(1, segments.size()));
        }
        return prefix + "::" + path;
    }

    /**
     * The path of a module, written from the root of the crate that holds it.
     *
     * <p>The word {@code crate} names the root of the crate, and the rest
     * of the path walks down the tree of the modules. The path does not
     * depend on the module it is read in, so a name that travels from a
     * module to another one keeps standing for the same thing.
     *
     * @param pkg     the module
     * @param builder the builder the model is written with
     * @return the path of the module
     */
    private static String pathOf(PackageNode pkg, RustModelBuilder builder) {
        PackageNode root = builder.crateRootOf(pkg);
        if (root == null || pkg.fqn().length() <= root.fqn().length()) {
            return "crate";
        }
        String relative = pkg.fqn().substring(root.fqn().length() + 1).replace(".", "::");
        return "crate::" + relative;
    }

    /** The name a use declaration renames a name to, or null when it renames none. */
    private static String aliasOf(RustParser.UseTreeContext tree) {
        if (tree.KW_AS() == null || tree.identifier() == null) {
            // The underscore renames the name to nothing: it binds nothing.
            return null;
        }
        return nameOf(tree.identifier());
    }

    /** The last segment of a path. */
    private static String lastSegment(String path) {
        if (path == null || path.isEmpty()) {
            return "";
        }
        int last = path.lastIndexOf("::");
        return last < 0 ? path : path.substring(last + 2);
    }

    /**
     * Records the imports of the files that nothing uses.
     *
     * <p>A use declaration is the import of Rust. The names it binds belong
     * to the file that declares them, and the file belongs to the first type
     * it declares - a file of a language that has no type has no place to
     * keep them.
     *
     * <p>A name is used when the file mentions it outside of the use
     * declarations. The names are read from the parse tree and not from the
     * text of the file, so a name that only stands in a comment or in a
     * string is not a use.
     *
     * @param files    the files of the project
     * @param builder  the builder the model is written with
     * @param deferred the declarations that were read
     */
    private void recordUnusedImports(List<RustFile> files,
                                     RustModelBuilder builder,
                                     Deferred deferred) {
        if (deferred.bindings.isEmpty()) {
            return;
        }
        Map<String, TypeNode> ownerOfFile = new LinkedHashMap<>();
        for (TypeNode type : builder.typesByFqn().values()) {
            String file = type.sourceFile();
            TypeNode known = ownerOfFile.get(file);
            if (known == null || type.startLine() < known.startLine()) {
                ownerOfFile.put(file, type);
            }
        }
        Map<String, Set<String>> usedByFile = new LinkedHashMap<>();
        for (RustFile file : files) {
            usedByFile.put(file.path().toString(), identifiersOf(file));
        }
        for (Binding binding : deferred.bindings) {
            String path = binding.file().path().toString();
            TypeNode owner = ownerOfFile.get(path);
            if (owner == null) {
                // The file declares no type: there is no place to keep the
                // import.
                continue;
            }
            Set<String> used = usedByFile.get(path);
            if (used != null && used.contains(binding.name())) {
                continue;
            }
            owner.addUnusedImport(binding.name());
        }
    }

    /**
     * The names that a file mentions outside of its use declarations.
     *
     * @param file the file
     * @return the names the file stands on
     */
    private static Set<String> identifiersOf(RustFile file) {
        Set<String> out = new LinkedHashSet<>();
        collectFileIdentifiers(file.tree(), out);
        return out;
    }

    /** Collects the names that a file stands on, without its use declarations. */
    private static void collectFileIdentifiers(ParseTree node, Set<String> out) {
        if (node == null) {
            return;
        }
        if (node instanceof RustParser.UseDeclarationContext) {
            // A use declaration binds the names it names: they are the
            // imports of the file and not the uses of it.
            return;
        }
        if (node instanceof RustParser.LiteralExpression_Context literal) {
            if (literal.literalExpression() != null) {
                // A literal holds a value, not a name.
                return;
            }
        }
        if (node instanceof TerminalNode terminal) {
            String text = terminal.getText();
            if (isName(text)) {
                out.add(text);
            }
            return;
        }
        for (int index = 0; index < node.getChildCount(); index++) {
            collectFileIdentifiers(node.getChild(index), out);
        }
    }

    // ---- the helpers ---------------------------------------------------------

    /** The names a body declares. */
    private static final class Scope {
        private final Map<String, TypeNode> variables = new LinkedHashMap<>();
        private final Set<String> names = new LinkedHashSet<>();

        void declare(String name, TypeNode type) {
            if (name == null || name.isBlank()) {
                return;
            }
            names.add(name);
            if (type != null) {
                variables.put(name, type);
            }
        }

        TypeNode typeOf(String name) {
            return variables.get(name);
        }

        Set<String> names() {
            return names;
        }
    }

    /** The number of parameters of a signature. The receiver is not one. */
    private static int arity(RustParser.FunctionParametersContext parameters) {
        if (parameters == null) {
            return 0;
        }
        return parameters.functionParam().size();
    }

    /** The name of a parameter. */
    private static String nameOf(RustParser.FunctionParamContext parameter) {
        if (parameter == null) {
            return null;
        }
        RustParser.FunctionParamPatternContext pattern = parameter.functionParamPattern();
        if (pattern == null) {
            return null;
        }
        return patternName(pattern.pattern());
    }

    /** The name a pattern binds. */
    private static String patternName(RustParser.PatternContext pattern) {
        if (pattern == null) {
            return null;
        }
        for (RustParser.PatternNoTopAltContext noTop : pattern.patternNoTopAlt()) {
            String name = patternName(noTop);
            if (name != null) {
                return name;
            }
        }
        return null;
    }

    /** The name a pattern binds. */
    private static String patternName(RustParser.PatternNoTopAltContext pattern) {
        if (pattern == null) {
            return null;
        }
        RustParser.PatternWithoutRangeContext without = pattern.patternWithoutRange();
        if (without == null) {
            return null;
        }
        RustParser.IdentifierPatternContext identifier = without.identifierPattern();
        if (identifier == null || identifier.identifier() == null) {
            return null;
        }
        return nameOf(identifier.identifier());
    }

    /**
     * The name of an identifier, without the raw marker.
     *
     * <p>Rust writes a name that is a keyword of the language with a raw
     * marker in front of it: {@code r#use} is the name {@code use}. The
     * marker is not part of the name, and the model holds the name itself.
     *
     * @param identifier the identifier as it was written
     * @return the name the identifier carries
     */
    private static String nameOf(RustParser.IdentifierContext identifier) {
        if (identifier == null) {
            return null;
        }
        String text = identifier.getText();
        return text.startsWith("r#") ? text.substring(2) : text;
    }

    /** The module a parameter type is written in. */
    private static String qualifierOfParameter(RustParser.FunctionParamContext parameter) {
        if (parameter == null) {
            return null;
        }
        RustParser.FunctionParamPatternContext pattern = parameter.functionParamPattern();
        if (pattern == null) {
            return null;
        }
        return RustTypeReader.qualifier(pattern.type_());
    }

    /** The module a path is written in. */
    private static String qualifierOfPath(RustParser.TypePathContext path) {
        if (path == null) {
            return null;
        }
        List<RustParser.TypePathSegmentContext> segments = path.typePathSegment();
        if (segments.size() < 2) {
            return null;
        }
        StringBuilder qualifier = new StringBuilder();
        for (int i = 0; i < segments.size() - 1; i++) {
            if (i > 0) {
                qualifier.append("::");
            }
            qualifier.append(RustTypeReader.simpleName(segments.get(i).getText()));
        }
        return qualifier.toString();
    }

    /** The module a path is written in. */
    private static String qualifierOfPath(RustParser.PathInExpressionContext path) {
        if (path == null) {
            return null;
        }
        List<RustParser.PathExprSegmentContext> segments = path.pathExprSegment();
        if (segments.size() < 2) {
            return null;
        }
        StringBuilder qualifier = new StringBuilder();
        for (int i = 0; i < segments.size() - 1; i++) {
            if (i > 0) {
                qualifier.append("::");
            }
            qualifier.append(RustTypeReader.simpleName(segments.get(i).getText()));
        }
        return qualifier.toString();
    }

    /** The name a path stands for. */
    private static String nameOf(RustParser.PathInExpressionContext path) {
        if (path == null) {
            return null;
        }
        List<RustParser.PathExprSegmentContext> segments = path.pathExprSegment();
        if (segments.isEmpty()) {
            return null;
        }
        RustParser.PathIdentSegmentContext last = segments.get(segments.size() - 1).pathIdentSegment();
        return last == null ? null : RustTypeReader.simpleName(last.getText());
    }

    /** The name a path stands for. */
    private static String nameOf(RustParser.PathExpressionContext path) {
        if (path == null) {
            return null;
        }
        RustParser.PathInExpressionContext in = path.pathInExpression();
        if (in != null) {
            return nameOf(in);
        }
        return null;
    }

    /** The name a path stands for. */
    private static String nameOf(RustParser.SimplePathContext path) {
        if (path == null) {
            return null;
        }
        List<RustParser.SimplePathSegmentContext> segments = path.simplePathSegment();
        if (segments.isEmpty()) {
            return null;
        }
        return RustTypeReader.simpleName(segments.get(segments.size() - 1).getText());
    }

    /** The name an expression stands for, when it is a name on its own. */
    private static String nameOf(RustParser.ExpressionContext expression) {
        if (expression instanceof RustParser.PathExpression_Context path) {
            return nameOf(path.pathExpression());
        }
        return null;
    }

    /** The names of the type parameters a generic declaration carries. */
    private static List<String> typeParameterNames(RustParser.GenericParamsContext parameters) {
        List<String> out = new ArrayList<>();
        if (parameters == null) {
            return out;
        }
        for (RustParser.GenericParamContext parameter : parameters.genericParam()) {
            RustParser.TypeParamContext type = parameter.typeParam();
            if (type != null && type.identifier() != null) {
                out.add(nameOf(type.identifier()));
            }
        }
        return out;
    }

    /**
     * The visibility of a declaration.
     *
     * <p>Rust has three levels. A declaration that is written {@code pub} is
     * visible to everyone, a declaration that is written {@code pub(crate)},
     * {@code pub(super)} or {@code pub(in path)} is visible to the crate, and
     * a declaration that says nothing is visible to the module that holds
     * it.
     */
    private static Visibility visibilityOf(RustParser.VisibilityContext visibility) {
        if (visibility == null) {
            return Visibility.PRIVATE;
        }
        if (visibility.LPAREN() == null) {
            return Visibility.PUBLIC;
        }
        return Visibility.PACKAGE;
    }

    /** Whether a declaration is visible to everyone. */
    private static boolean isPublic(RustParser.VisibilityContext visibility) {
        return visibility != null && visibility.LPAREN() == null;
    }

    /**
     * Whether a member builds a type.
     *
     * <p>Rust has no keyword for a constructor, but the convention of naming
     * it {@code new} is followed everywhere, and the core treats a
     * constructor apart from an ordinary member.
     */
    private static boolean isConstructor(String name, TypeNode owner) {
        return owner != null && "new".equals(name);
    }

    /** The qualified name a call that was not resolved is given. */
    private static String guessFqn(MemberContext context, String name, int arity) {
        return context.packageNode().fqn() + "." + name + "(" + arity + ")";
    }

    /** Adds the normalised hashes of the lines of a body. */
    private static void addLineHashes(BehaviouralNode member, List<String> lines, int start, int end) {
        if (lines.isEmpty() || start < 1 || end > lines.size() || end < start) {
            return;
        }
        for (String signature : LineSignature.ofBody(lines.subList(start - 1, end))) {
            member.addSourceLineHash(signature);
        }
    }

    /**
     * The deepest nesting of the control structures of a body.
     *
     * <p>A body without any control structure has a depth of zero, and a
     * control structure that stands on its own has a depth of one.
     */
    private static int nestingOf(ParseTree node) {
        Nesting counter = new Nesting();
        counter.visit(node, 0);
        return counter.maxNesting;
    }

    /** The counter of the nesting of one body. */
    private static final class Nesting {
        private int maxNesting;

        void visit(ParseTree node, int depth) {
            if (node == null) {
                return;
            }
            int here = depth;
            if (node instanceof RustParser.IfExpressionContext
                    || node instanceof RustParser.IfLetExpressionContext
                    || node instanceof RustParser.MatchExpressionContext
                    || node instanceof RustParser.InfiniteLoopExpressionContext
                    || node instanceof RustParser.PredicateLoopExpressionContext
                    || node instanceof RustParser.PredicatePatternLoopExpressionContext
                    || node instanceof RustParser.IteratorLoopExpressionContext) {
                here = depth + 1;
            }
            if (here > maxNesting) {
                maxNesting = here;
            }
            for (int i = 0; i < node.getChildCount(); i++) {
                visit(node.getChild(i), here);
            }
        }
    }

    // ---- the errors ----------------------------------------------------------

    /** Collects the syntax errors of a file. */
    private static final class CollectingErrorListener extends BaseErrorListener {
        private final List<String> errors = new ArrayList<>();

        @Override
        public void syntaxError(Recognizer<?, ?> recognizer,
                                Object offendingSymbol,
                                int line,
                                int charPositionInLine,
                                String msg,
                                RecognitionException e) {
            errors.add(line + ":" + charPositionInLine + " " + msg);
        }
    }
}
