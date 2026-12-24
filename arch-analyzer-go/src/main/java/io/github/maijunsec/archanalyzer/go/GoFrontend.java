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

package io.github.maijunsec.archanalyzer.go;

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
import io.github.maijunsec.archanalyzer.core.model.PackageNode;
import io.github.maijunsec.archanalyzer.core.model.ReferenceKind;
import io.github.maijunsec.archanalyzer.core.model.StructuralNode;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeKind;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import io.github.maijunsec.archanalyzer.core.model.Visibility;
import io.github.maijunsec.archanalyzer.go.antlr.GoLexer;
import io.github.maijunsec.archanalyzer.go.antlr.GoParser;
import org.antlr.v4.runtime.BaseErrorListener;
import org.antlr.v4.runtime.CharStreams;
import org.antlr.v4.runtime.CommonTokenStream;
import org.antlr.v4.runtime.RecognitionException;
import org.antlr.v4.runtime.Recognizer;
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
 * The Go frontend: reads the sources of a Go project with a pure Java grammar
 * of the Go language and projects them onto the language-agnostic core model.
 *
 * <p>The mapping onto the model is the following.
 *
 * <ul>
 *   <li>a directory of Go files becomes a package, and the package is named
 *       after the {@code package} clause of its files;</li>
 *   <li>{@code type X struct {...}} becomes a type, and so does
 *       {@code type I interface {...}};</li>
 *   <li>the fields of a structure become the attributes of its type;</li>
 *   <li>{@code func (r *X) M(...)} becomes a member of X, and a function
 *       without a receiver becomes a member of the package;</li>
 *   <li>an interface that embeds another interface becomes an inheritance
 *       edge, because that is the only shape Go has that carries the state
 *       and the behaviour of another type;</li>
 *   <li>the methods of an embedded type are part of the method set of the
 *       type that embeds it, so a call that reaches one of them is a call
 *       of the embedded type;</li>
 *   <li>a type whose method set holds the methods of an interface satisfies
 *       that interface, and the relation is an inheritance edge, because Go
 *       has no {@code implements} keyword;</li>
 *   <li>an import becomes an edge between the two packages, because a
 *       package may well import another one and name none of its types;</li>
 *   <li>a call becomes a call edge, a field read becomes a data access and a
 *       type that is named becomes a reference;</li>
 *   <li>a variable that stands at file scope is a global variable of its
 *       package, and a member that reads one becomes an access of global
 *       data.</li>
 * </ul>
 *
 * <p>The model is built in three steps. The first one registers the packages
 * and the types, the second one the members, and the third one the edges
 * between them. The order matters: an edge may point at a type or at a
 * member that lives in another file of the project, so every type and every
 * member has to be known before any edge is drawn.
 *
 * <p>The types of Go are written down in the source, and the frontend reads
 * them where they are written: in the fields, in the signatures, in the type
 * assertions, in the composite literals, in the address of a literal and in
 * the conversion {@code new(T)}. A type that can only be inferred - the type
 * of a local variable that was given the value of a call - is left out, and
 * the report says so.
 */
public final class GoFrontend implements SourceFrontend {

    /** The file extensions that are parsed. */
    private static final Set<String> SOURCE_EXTENSIONS = Set.of(".go");

    /** Where the rules of the Go frontend live. */
    private static final String RULES = "/rules/go-flaws.yml";

    @Override
    public String languageId() {
        return "go";
    }

    @Override
    public String displayName() {
        return "Go (ANTLR grammar)";
    }

    /** Go writes its comments like C does. */
    @Override
    public CommentStyle commentStyle() {
        return CommentStyle.C_LIKE;
    }

    /**
     * The rules that fit Go.
     *
     * <p>They are the rules of the other frontends, changed where Go is
     * different: Go has no class inheritance, so the criteria that look at a
     * hierarchy look at the interfaces that embed other interfaces, and the
     * criterion for the refused bequest does not exist at all.
     */
    @Override
    public List<Rule> defaultRules() {
        return defaultRules(BaselineLoader.bundled());
    }

    /**
     * The rules of Go, resolved against a baseline.
     *
     * @param baseline the thresholds the conditions refer to
     * @return the rules of this frontend
     */
    @Override
    public List<Rule> defaultRules(Baseline baseline) {
        try {
            return RuleLoader.loadResource(RULES, baseline);
        } catch (IOException ex) {
            throw new FrontendException("could not read the rules of the Go frontend", ex);
        }
    }

    @Override
    public SystemModel parse(ParseRequest request) {
        List<Rooted> rooted = sourcesOf(request.sourceRoots(), request);
        if (rooted.isEmpty()) {
            throw new FrontendException("no Go source files found under " + request.sourceRoots());
        }

        List<GoFile> files = new ArrayList<>();
        for (Rooted source : rooted) {
            GoFile file = read(source.root(), source.path());
            if (file != null) {
                files.add(file);
            }
        }

        SystemModel model = new SystemModel("go-analysis");
        // The frontend looks for all four kinds of reference, so that the
        // accuracy audit can tell "nothing was found" from "nothing was
        // looked for".
        model.declareAllReferenceKinds();
        GoModelBuilder builder = new GoModelBuilder(model);

        // The packages. A directory of Go files is one package, and the name
        // of the package is the one its files declare.
        Map<Path, PackageNode> packageOf = registerPackages(files, builder);

        // The imports are the dependencies between the packages of the
        // project. A package may well import another one and name none of
        // its types, so the imports are a dependency of their own.
        recordImportEdges(files, packageOf, builder);

        Map<Path, GoResolver> resolvers = new LinkedHashMap<>();
        Map<String, Map<String, GoTypeRef>> packageVariables = new LinkedHashMap<>();
        for (GoFile file : files) {
            PackageNode pkg = packageOf.get(file.path());
            resolvers.put(file.path(),
                    new GoResolver(builder, pkg, packageVariables.computeIfAbsent(
                            pkg.fqn(), k -> new LinkedHashMap<>())));
        }

        // The types, their fields and the interfaces that embed other
        // interfaces. Every type of the project is known before any member is
        // registered, because an edge may point at a type of another file.
        List<Embedding> embeddings = new ArrayList<>();
        List<Embedding> structEmbeddings = new ArrayList<>();
        List<FieldType> fieldTypes = new ArrayList<>();
        for (GoFile file : files) {
            registerTypes(file, packageOf.get(file.path()), builder, embeddings,
                    structEmbeddings, fieldTypes, resolvers.get(file.path()));
        }
        for (FieldType fieldType : fieldTypes) {
            recordFieldType(fieldType, builder);
        }
        for (Embedding embedding : embeddings) {
            registerEmbedding(embedding, builder);
        }

        // The members: the functions, the methods and the variables of the
        // packages.
        List<MemberContext> contexts = new ArrayList<>();
        for (GoFile file : files) {
            registerMembers(file, packageOf.get(file.path()), builder, resolvers, contexts);
        }

        // The methods that a type offers because it embeds another one, and
        // the interfaces that the concrete types satisfy. Both are known
        // only now: a type may embed a type that another file declares, and
        // a type may satisfy an interface that another file declares.
        promoteMethods(embeddings, structEmbeddings, builder);
        recordSatisfactions(builder);

        // The edges between the members.
        //
        // The global variables of the whole project are collected first: a
        // member may read the global of another package, and that is
        // exactly the dependency the criterion of the global data access
        // is about.
        List<StructuralNode> globals = globalsOf(model);
        for (MemberContext context : contexts) {
            Set<String> locals = context.resolver().analyse(context.member(), context.owner(),
                    context.receiver(), context.signature(), context.body());
            recordGlobalAccesses(context.member(), locals, identifiersOf(context.body()),
                    globals, builder);
        }

        model.derivePackageDependencies();
        return model;
    }

    // ---- the global variables -----------------------------------------------

    /**
     * Records the global variables that the members of the project read.
     *
     * <p>A global variable belongs to no type: it stands at file scope in a
     * package. Which variables those are is a fact only the frontend has,
     * because it is the one that reads the files and sees the variables
     * that stand at the top level of a file. The way a body is matched
     * against the names of the globals is the same for every language, so
     * that the answer does not depend on the frontend that produced it.
     *
     * <p>The globals of the whole project are looked at, not only the ones
     * of the package of the member: a member may well read a global of
     * another package, and that is exactly the dependency the criterion of
     * the global data access is about.
     *
     * <p>A local variable of the same name hides the global: the name stands
     * for the local one, and the global is not read at all. Such a name is
     * left out, because a report that says a member reads a global that it
     * does not read is worse than a report that says nothing.
     *
     * @param member      the member whose body is read
     * @param locals      the names that the body of the member declares
     * @param identifiers the names that the body of the member stands on
     * @param globals     the global variables of the project
     * @param builder     the builder the model is written with
     */
    private void recordGlobalAccesses(BehaviouralNode member,
                                      Set<String> locals,
                                      Set<String> identifiers,
                                      List<StructuralNode> globals,
                                      GoModelBuilder builder) {
        if (globals.isEmpty() || identifiers.isEmpty()) {
            return;
        }
        Map<String, List<StructuralNode>> byName = new LinkedHashMap<>();
        for (StructuralNode global : globals) {
            byName.computeIfAbsent(global.simpleName(), k -> new ArrayList<>()).add(global);
        }
        for (Map.Entry<String, List<StructuralNode>> entry : byName.entrySet()) {
            if (entry.getValue().size() > 1) {
                // Two globals of the same name cannot be told apart: the
                // tool never guesses which one the body reads.
                continue;
            }
            if (!identifiers.contains(entry.getKey())) {
                continue;
            }
            if (locals.contains(entry.getKey())) {
                // A local variable of the same name hides the global, so
                // the global is not read at all.
                continue;
            }
            builder.recordGlobalAccess(member, entry.getValue().get(0));
        }
    }

    /**
     * The names that the body of a member stands on.
     *
     * <p>The names are read from the parse tree of the body and not from the
     * text of the file: a name that only stands in a comment or in a string
     * is not a name of the program, and a global variable that is only
     * named there is not read.
     *
     * @param body the body of the member
     * @return the names the body stands on, empty when it holds none
     */
    private static Set<String> identifiersOf(GoParser.BlockContext body) {
        Set<String> out = new LinkedHashSet<>();
        collectIdentifiers(body, out);
        return out;
    }

    /** Collects the names that a tree stands on. */
    private static void collectIdentifiers(ParseTree node, Set<String> out) {
        if (node == null) {
            return;
        }
        if (node instanceof GoParser.String_Context) {
            // A string holds text, not names.
            return;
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

    /**
     * The global variables of the project: the fields that belong to no type.
     *
     * <p>A variable that stands at file scope in a package belongs to that
     * package and to no type.
     *
     * @param model the model of the project
     * @return the global variables of the project
     */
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

    // ---- the files ----------------------------------------------------------

    /** One Go source file, with the facts that were read from it. */
    private record GoFile(Path path,
                          Path root,
                          String packageName,
                          String directory,
                          List<String> lines,
                          List<GoImport> imports,
                          GoParser.SourceFileContext tree) {

        /** The key of the directory the file lives in. */
        String group() {
            return directory + "|" + root.toString();
        }
    }

    /** One source file, with the root it was found under. */
    private record Rooted(Path root, Path path) {
    }

    /**
     * One import of a file: the path it comes from and the package it names.
     *
     * <p>The last element of the path is the name of the package, unless
     * the import binds another name to it.
     */
    private record GoImport(String path, String packageName) {
    }

    /** The source files under the roots of the request. */
    private List<Rooted> sourcesOf(List<Path> roots, ParseRequest request) {
        List<Rooted> files = new ArrayList<>();
        for (Path root : roots) {
            if (Files.isDirectory(root)) {
                try (Stream<Path> stream = Files.walk(root)) {
                    stream.filter(Files::isRegularFile)
                           .filter(this::isSourceFile)
                           .filter(path -> !isExcluded(path, request))
                           .sorted(Comparator.comparing(Path::toString))
                           .forEach(path -> files.add(new Rooted(root, path)));
                } catch (IOException ex) {
                    throw new FrontendException("failed to scan " + root, ex);
                }
            } else if (Files.isRegularFile(root) && isSourceFile(root)
                    && !isExcluded(root, request)) {
                files.add(new Rooted(root, root));
            }
        }
        return files;
    }

    private boolean isSourceFile(Path path) {
        String name = path.getFileName().toString().toLowerCase(Locale.ROOT);
        return SOURCE_EXTENSIONS.stream().anyMatch(name::endsWith);
    }

    private boolean isExcluded(Path path, ParseRequest request) {
        return SourceExclusions.isExcluded(path, request.excludes());
    }

    /** Parses one file, and reports the syntax errors it holds. */
    private GoFile read(Path root, Path path) {
        String code;
        List<String> lines;
        try {
            code = Files.readString(path);
            lines = Files.readAllLines(path);
        } catch (IOException ex) {
            throw new FrontendException("could not read the Go file " + path, ex);
        }

        CollectingErrorListener errors = new CollectingErrorListener();
        GoLexer lexer = new GoLexer(CharStreams.fromString(code));
        lexer.removeErrorListeners();
        lexer.addErrorListener(errors);
        GoParser parser = new GoParser(new CommonTokenStream(lexer));
        parser.removeErrorListeners();
        parser.addErrorListener(errors);
        GoParser.SourceFileContext tree = parser.sourceFile();
        for (String error : errors.errors) {
            System.err.println("[go error] " + path + ":" + error);
        }

        String packageName = packageNameOf(tree);
        String directory = relativeDirectory(root, path);
        return new GoFile(path, root, packageName, directory, lines, importsOf(tree), tree);
    }

    /**
     * The imports of a file.
     *
     * <p>The path of an import names the package it comes from: the last
     * element of the path is the name of that package, unless the import
     * binds another name to it.
     *
     * @param tree the tree of the file
     * @return the imports of the file, empty when it holds none
     */
    private static List<GoImport> importsOf(GoParser.SourceFileContext tree) {
        List<GoImport> out = new ArrayList<>();
        for (GoParser.ImportDeclContext declaration : tree.importDecl()) {
            for (GoParser.ImportSpecContext spec : declaration.importSpec()) {
                GoParser.ImportPathContext path = spec.importPath();
                if (path == null || path.string_() == null) {
                    continue;
                }
                String value = unquote(path.string_().getText());
                if (value.isEmpty()) {
                    continue;
                }
                out.add(new GoImport(value, lastSegmentOf(value)));
            }
        }
        return out;
    }

    /** The text of a literal without the quotes that hold it. */
    private static String unquote(String text) {
        String value = text.trim();
        if (value.length() >= 2) {
            char first = value.charAt(0);
            char last = value.charAt(value.length() - 1);
            if ((first == '"' && last == '"') || (first == '`' && last == '`')) {
                return value.substring(1, value.length() - 1);
            }
        }
        return value;
    }

    /** The last element of an import path, which names the package. */
    private static String lastSegmentOf(String path) {
        int slash = path.lastIndexOf('/');
        return slash < 0 ? path : path.substring(slash + 1);
    }

    /**
     * Records the dependencies between the packages that the imports stand
     * for.
     *
     * <p>An import is a dependency of the package that reads it, and it is
     * often the only one: a package may well import another one and name
     * none of its types. The dependency is therefore drawn from the imports
     * and not from the types that are named.
     *
     * @param files     the files of the project
     * @param packageOf the package of every file
     * @param builder   the builder the model is written with
     */
    private void recordImportEdges(List<GoFile> files,
                                   Map<Path, PackageNode> packageOf,
                                   GoModelBuilder builder) {
        for (GoFile file : files) {
            PackageNode pkg = packageOf.get(file.path());
            for (GoImport imported : file.imports()) {
                PackageNode target = builder.uniquePackageNamed(imported.packageName());
                if (target == null || target == pkg) {
                    continue;
                }
                pkg.addImport(target.fqn());
                pkg.addOutgoing(target.fqn(), null);
                target.addIncoming(pkg.fqn());
            }
        }
    }

    /** The name of the package a file declares. */
    private static String packageNameOf(GoParser.SourceFileContext tree) {
        GoParser.PackageClauseContext clause = tree.packageClause();
        if (clause == null || clause.packageName() == null) {
            return "main";
        }
        String name = clause.packageName().getText();
        return name == null || name.isBlank() ? "main" : name;
    }

    /** The directory of a file, relative to the root it was found under. */
    private static String relativeDirectory(Path root, Path file) {
        Path parent = file.toAbsolutePath().getParent();
        Path base = root.toAbsolutePath();
        if (parent == null) {
            return "";
        }
        try {
            String name = base.relativize(parent).toString().replace('\\', '/');
            return name.isEmpty() ? "" : name;
        } catch (IllegalArgumentException ex) {
            return "";
        }
    }

    // ---- the packages -------------------------------------------------------

    /**
     * The package a file belongs to.
     *
     * <p>The package of a Go file is its directory, and its name is the one
     * the {@code package} clause declares. Two directories that declare the
     * same package name are two different packages, and the model keeps them
     * apart: the qualified name of a package then carries the directory it
     * lives in.
     */
    private Map<Path, PackageNode> registerPackages(List<GoFile> files, GoModelBuilder builder) {
        Map<String, Set<String>> directoriesByName = new LinkedHashMap<>();
        for (GoFile file : files) {
            directoriesByName.computeIfAbsent(file.packageName(), k -> new LinkedHashSet<>())
                    .add(file.group());
        }

        Map<String, PackageNode> byGroup = new LinkedHashMap<>();
        Map<Path, PackageNode> packageOf = new LinkedHashMap<>();
        for (GoFile file : files) {
            String group = file.group();
            PackageNode pkg = byGroup.get(group);
            if (pkg == null) {
                String label = file.directory();
                if (label.isEmpty()) {
                    Path name = file.root().getFileName();
                    label = name == null ? "" : name.toString();
                }
                String fqn = file.packageName();
                if (directoriesByName.get(file.packageName()).size() > 1) {
                    fqn = label.replace('/', '.') + "." + file.packageName();
                }
                // Two packages that would end up with the same qualified name
                // are told apart by a counter.
                String candidate = fqn;
                int counter = 2;
                while (builder.packageByFqn(candidate) != null) {
                    candidate = fqn + "." + counter++;
                }
                pkg = builder.packageFor(candidate, file.packageName(), file.path().toString());
                byGroup.put(group, pkg);
            }
            packageOf.put(file.path(), pkg);
        }
        return packageOf;
    }

    // ---- the types ----------------------------------------------------------

    /** The written type of a field, and the type that declares it. */
    private record FieldType(StructuralNode field, GoTypeRef type, TypeNode owner) {
    }

    /** An interface that embeds another one. */
    private record Embedding(TypeNode subType,
                              GoTypeRef embedded,
                              GoResolver resolver,
                              int line) {
    }

    /** Registers the types of a file, their fields and their interface members. */
    private void registerTypes(GoFile file,
                               PackageNode pkg,
                               GoModelBuilder builder,
                               List<Embedding> embeddings,
                               List<Embedding> structEmbeddings,
                               List<FieldType> fieldTypes,
                               GoResolver resolver) {
        for (GoParser.DeclarationContext declaration : file.tree().declaration()) {
            GoParser.TypeDeclContext typeDecl = declaration.typeDecl();
            if (typeDecl == null) {
                continue;
            }
            for (GoParser.TypeSpecContext spec : typeDecl.typeSpec()) {
                GoParser.AliasDeclContext alias = spec.aliasDecl();
                if (alias != null) {
                    // An alias is not a type of its own: it is another name
                    // for a type that is declared somewhere else.
                    builder.addAlias(pkg, alias.IDENTIFIER().getText(),
                            GoTypeReader.read(alias.type_()));
                    builder.declareTypeParameters(pkg,
                            typeParameterNames(alias.typeParameters()));
                    continue;
                }
                GoParser.TypeDefContext definition = spec.typeDef();
                if (definition == null) {
                    continue;
                }
                // A generic type is an ordinary type of the model: the
                // parameters it declares are not types of their own, and the
                // type keeps the name it is written with.
                String name = definition.IDENTIFIER().getText();
                GoParser.Type_Context written = definition.type_();
                GoTypeRef type = GoTypeReader.read(written);
                boolean isInterface = type != null && type.kind() == GoTypeRef.Kind.INTERFACE;
                // A structure is a structure and not a class. Go writes the
                // keyword that tells the two apart, and the measure of the
                // structure has to fire in Go as well.
                boolean isStruct = type != null && type.kind() == GoTypeRef.Kind.STRUCT;
                int start = spec.getStart().getLine();
                int end = spec.getStop().getLine();
                TypeNode node = builder.addType(pkg.fqn() + "." + name, name,
                        isInterface ? TypeKind.INTERFACE
                                : (isStruct ? TypeKind.STRUCT : TypeKind.CLASS),
                        isInterface, pkg, file.path().toString(), start, end);
                // A type of Go is exposed to the other packages when its name
                // starts with a capital letter: that is the export rule of
                // the language, and it is the same rule that gives the
                // visibility of a member.
                node.setExported(isPublic(name));
                builder.declareTypeParameters(pkg,
                        typeParameterNames(definition.typeParameters()));
                GoParser.TypeLitContext literal = written == null
                        ? null : written.typeLit();
                if (isInterface) {
                    registerInterfaceMembers(file, node, pkg, builder, embeddings,
                            resolver, literal == null ? null : literal.interfaceType());
                } else {
                    registerFields(file, node, pkg, builder, fieldTypes,
                            structEmbeddings, resolver,
                            literal == null ? null : literal.structType());
                }
            }
        }
    }

    /** Registers the fields of a structure. */
    private void registerFields(GoFile file,
                                TypeNode type,
                                PackageNode pkg,
                                GoModelBuilder builder,
                                List<FieldType> fieldTypes,
                                List<Embedding> structEmbeddings,
                                GoResolver resolver,
                                GoParser.StructTypeContext struct) {
        if (struct == null) {
            return;
        }
        for (GoParser.FieldDeclContext declaration : struct.fieldDecl()) {
            GoTypeRef type_ = GoTypeReader.read(declaration.type_());
            List<String> names;
            if (declaration.identifierList() != null) {
                names = names(declaration.identifierList());
            } else if (declaration.embeddedField() != null) {
                type_ = GoTypeReader.readAnonymousField(declaration.embeddedField());
                names = type_ == null ? List.of() : List.of(lastSegment(type_.text()));
                if (type_ != null) {
                    // The field embeds another type. The type stays an
                    // attribute of this one, and the methods of the embedded
                    // type become part of the method set of this one.
                    structEmbeddings.add(new Embedding(type, type_, resolver,
                            declaration.getStart().getLine()));
                }
            } else {
                names = List.of();
            }
            for (String name : names) {
                int line = declaration.getStart().getLine();
                StructuralNode field = builder.addField(type.fqn() + "." + name, name,
                        type, pkg, file.path().toString(), line, line, false, type_);
                field.setVisibility(visibilityOf(name));
                fieldTypes.add(new FieldType(field, type_, type));
            }
        }
    }

    /** Registers the members of an interface, and the interfaces it embeds. */
    private void registerInterfaceMembers(GoFile file,
                                          TypeNode type,
                                          PackageNode pkg,
                                          GoModelBuilder builder,
                                          List<Embedding> embeddings,
                                          GoResolver resolver,
                                          GoParser.InterfaceTypeContext iface) {
        if (iface == null) {
            return;
        }
        for (GoParser.MethodSpecContext spec : iface.methodSpec()) {
            String name = spec.IDENTIFIER().getText();
            int arity = arity(spec.parameters());
            int line = spec.getStart().getLine();
            BehaviouralNode member = builder.addMethod(
                    type.fqn() + "." + name + "(" + arity + ")", name,
                    type, pkg, file.path().toString(), line, line, 1, 0, 0,
                    false, false, isPublic(name));
            member.setVisibility(visibilityOf(name));
            member.setParameterTypes(resolver.parameterTypes(spec.parameters()));
        }
        // An embedded interface is not written as a member of the interface:
        // it is one of the elements of the type of the interface. It is the
        // one shape of Go that carries the behaviour of another type.
        for (GoParser.TypeElementContext element : iface.typeElement()) {
            for (GoParser.TypeTermContext term : element.typeTerm()) {
                GoTypeRef embedded = GoTypeReader.read(term.type_());
                if (embedded == null || !embedded.mentionsNamedType()
                        || GoTypeReader.isPredeclared(embedded.mentionedName())) {
                    // A constraint of a generic interface is not an interface
                    // the project holds.
                    continue;
                }
                embeddings.add(new Embedding(type, embedded, resolver,
                        element.getStart().getLine()));
            }
        }
    }

    /** Draws the edge of an interface that embeds another interface. */
    private void registerEmbedding(Embedding embedding, GoModelBuilder builder) {
        TypeNode superType = embedding.resolver().resolve(embedding.embedded());
        if (superType == null) {
            // An embedded interface that the project does not hold belongs to
            // another package; it is not a gap of the model.
            if (builder.isProjectQualifier(embedding.embedded().qualifier())) {
                builder.model().countUnresolved(ReferenceKind.INHERIT,
                        embedding.subType().sourceFile(),
                        embedding.line(),
                        embedding.embedded().mentionedName());
            }
            return;
        }
        builder.model().countReference(ReferenceKind.INHERIT, true);
        builder.recordInheritance(embedding.subType(), superType);
    }

    // ---- the embedding -------------------------------------------------------

    /**
     * Records the methods that the types of the project offer because they
     * embed another type.
     *
     * <p>Go promotes the methods of an embedded type into the method set of
     * the outer type: a call that is made on the outer type reaches the
     * method of the embedded one. The promoted methods are not copied into
     * the members of the outer type, because a type declares the members it
     * declares, and the measures of a type count what it declares. The
     * embedding itself stays what it was: an attribute of the outer type,
     * and an inheritance edge only between two interfaces.
     *
     * @param interfaceEmbeddings the interfaces that embed other interfaces
     * @param structEmbeddings    the structures that embed other structures
     * @param builder             the builder the model is written with
     */
    private void promoteMethods(List<Embedding> interfaceEmbeddings,
                                List<Embedding> structEmbeddings,
                                GoModelBuilder builder) {
        List<Embedding> embeddings = new ArrayList<>(structEmbeddings);
        embeddings.addAll(interfaceEmbeddings);
        // The relations come first, so that the method set of a type can be
        // computed whatever the order the types were declared in.
        for (Embedding embedding : embeddings) {
            TypeNode embedded = embedding.resolver().resolve(embedding.embedded());
            if (embedding.subType() == null || embedded == null
                    || embedded == embedding.subType()) {
                continue;
            }
            builder.embed(embedding.subType(), embedded);
        }
        for (Embedding embedding : embeddings) {
            TypeNode outer = embedding.subType();
            TypeNode embedded = embedding.resolver().resolve(embedding.embedded());
            if (outer == null || embedded == null || outer == embedded) {
                continue;
            }
            for (BehaviouralNode member : methodSetOf(embedded, builder, new LinkedHashSet<>())) {
                builder.promote(outer, member);
            }
        }
    }

    /**
     * Every method a type offers: the ones it declares and the ones it
     * promotes from the types it embeds.
     *
     * @param type    the type
     * @param builder the builder the model is written with
     * @param seen    the types that were already visited
     * @return the methods of the type
     */
    private List<BehaviouralNode> methodSetOf(TypeNode type,
                                               GoModelBuilder builder,
                                               Set<TypeNode> seen) {
        List<BehaviouralNode> out = new ArrayList<>(type.members());
        if (!seen.add(type)) {
            return out;
        }
        for (TypeNode embedded : builder.embeddedTypesOf(type)) {
            out.addAll(methodSetOf(embedded, builder, seen));
        }
        return out;
    }

    /**
     * Records the interfaces that the concrete types of the project satisfy.
     *
     * <p>Go has no implements keyword: the relation between a type and an
     * interface is a comparison of their method sets, and the frontend makes
     * that comparison. The relation is recorded as an inheritance edge, the
     * same edge the Java frontend draws for an implements clause, because
     * that is where the core keeps such a relation.
     *
     * @param builder the builder the model is written with
     */
    private void recordSatisfactions(GoModelBuilder builder) {
        List<TypeNode> interfaces = new ArrayList<>();
        List<TypeNode> concretes = new ArrayList<>();
        Map<TypeNode, Set<String>> signatures = new LinkedHashMap<>();
        for (TypeNode type : builder.types()) {
            if (type.kind() == TypeKind.INTERFACE) {
                interfaces.add(type);
            } else {
                concretes.add(type);
            }
            signatures.put(type, signaturesOf(builder.methodSet(type)));
        }
        for (TypeNode iface : interfaces) {
            Set<String> required = signatures.get(iface);
            if (required.isEmpty()) {
                // An interface without methods is satisfied by everything,
                // and that is not a relation the model can carry.
                continue;
            }
            for (TypeNode concrete : concretes) {
                if (!signatures.get(concrete).containsAll(required)) {
                    continue;
                }
                builder.model().countReference(ReferenceKind.INHERIT, true);
                builder.recordInheritance(concrete, iface);
            }
        }
    }

    /** The signatures of the methods of a list of members. */
    private static Set<String> signaturesOf(List<BehaviouralNode> members) {
        Set<String> out = new LinkedHashSet<>();
        for (BehaviouralNode member : members) {
            if (member.isConstructor()) {
                continue;
            }
            out.add(member.signature());
        }
        return out;
    }

    /**
     * Records that a field names a type.
     *
     * <p>The step is made after every type of the project is known: a field
     * may name a type that is declared further down in the same file.
     */
    private void recordFieldType(FieldType fieldType, GoModelBuilder builder) {
        StructuralNode field = fieldType.field();
        GoTypeRef type = fieldType.type();
        TypeNode owner = fieldType.owner();
        if (type == null || !type.mentionsNamedType()
                || GoTypeReader.isPredeclared(type.mentionedName())) {
            return;
        }
        TypeNode target = null;
        for (TypeNode candidate : builder.typesBySimpleName(type.mentionedName())) {
            if (candidate.owningPackage() == owner.owningPackage()
                    && (type.qualifier() == null
                        || type.qualifier().equals(candidate.owningPackage().simpleName()))) {
                target = candidate;
                break;
            }
        }
        if (target == null) {
            // The type of a field that the project does not hold belongs to
            // the standard library or to a third party; it is not a gap.
            if (builder.isProjectQualifier(type.qualifier())) {
                builder.model().countUnresolved(ReferenceKind.TYPE,
                        field.sourceFile(),
                        field.startLine(),
                        type.mentionedName());
            }
            return;
        }
        builder.model().countReference(ReferenceKind.TYPE, true);
        field.setTypeFqn(target.fqn());
        builder.recordReference(owner, target);
    }

    // ---- the members --------------------------------------------------------

    /** A member that is registered and whose body still has to be read. */
    private record MemberContext(BehaviouralNode member,
                                 TypeNode owner,
                                 GoParser.ReceiverContext receiver,
                                 GoParser.SignatureContext signature,
                                 GoParser.BlockContext body,
                                 GoResolver resolver) {
    }

    /** Registers the functions, the methods and the variables of a file. */
    private void registerMembers(GoFile file,
                                 PackageNode pkg,
                                 GoModelBuilder builder,
                                 Map<Path, GoResolver> resolvers,
                                 List<MemberContext> contexts) {
        GoResolver resolver = resolvers.get(file.path());

        for (GoParser.FunctionDeclContext declaration : file.tree().functionDecl()) {
            String name = declaration.IDENTIFIER().getText();
            // A generic function is an ordinary function of the package: the
            // parameters it declares are not types of their own.
            builder.declareTypeParameters(pkg,
                    typeParameterNames(declaration.typeParameters()));
            GoParser.SignatureContext signature = declaration.signature();
            int arity = arity(signature == null ? null : signature.parameters());
            int start = declaration.getStart().getLine();
            int end = declaration.getStop().getLine();
            GoComplexity.Counts counts = GoComplexity.of(declaration.block());
            BehaviouralNode member = builder.addMethod(
                    pkg.fqn() + "." + name + "(" + arity + ")", name,
                    null, pkg, file.path().toString(), start, end,
                    counts.complexity(),
                    Math.max(end - start + 1, 0),
                    SourceLines.countCodeLines(file.lines(), start, end, CommentStyle.C_LIKE),
                    isConstructor(name, pkg, builder), true, isPublic(name));
            member.setVisibility(visibilityOf(name));
            member.setParameterTypes(resolver.parameterTypes(signature));
            member.setMaxNestingDepth(counts.maxNesting());
            addLineHashes(member, file.lines(), start, end);
            contexts.add(new MemberContext(member, null, null, signature,
                    declaration.block(), resolver));
        }

        for (GoParser.MethodDeclContext declaration : file.tree().methodDecl()) {
            GoParser.ReceiverContext receiver = declaration.receiver();
            TypeNode owner = ownerOf(receiver, pkg, resolver);
            if (owner == null) {
                // The receiver names a type that the model does not hold, so
                // the method belongs to no type of the model.
                continue;
            }
            String name = declaration.IDENTIFIER().getText();
            GoParser.SignatureContext signature = declaration.signature();
            int arity = arity(signature == null ? null : signature.parameters());
            int start = declaration.getStart().getLine();
            int end = declaration.getStop().getLine();
            GoComplexity.Counts counts = GoComplexity.of(declaration.block());
            BehaviouralNode member = builder.addMethod(
                    owner.fqn() + "." + name + "(" + arity + ")", name,
                    owner, pkg, file.path().toString(), start, end,
                    counts.complexity(), Math.max(end - start + 1, 0),
                    SourceLines.countCodeLines(file.lines(), start, end, CommentStyle.C_LIKE),
                    false, false, isPublic(name));
            member.setVisibility(visibilityOf(name));
            member.setParameterTypes(resolver.parameterTypes(signature));
            member.setMaxNestingDepth(counts.maxNesting());
            addLineHashes(member, file.lines(), start, end);
            contexts.add(new MemberContext(member, owner, receiver, signature,
                    declaration.block(), resolver));
        }

        for (GoParser.DeclarationContext declaration : file.tree().declaration()) {
            GoParser.VarDeclContext variables = declaration.varDecl();
            if (variables != null) {
                for (GoParser.VarSpecContext spec : variables.varSpec()) {
                    GoTypeRef type = GoTypeReader.read(spec.type_());
                    int line = spec.getStart().getLine();
                    for (String name : names(spec.identifierList())) {
                        registerPackageVariable(name, type, pkg, builder, resolver, file, line);
                    }
                }
                continue;
            }
            GoParser.ConstDeclContext constants = declaration.constDecl();
            if (constants != null) {
                for (GoParser.ConstSpecContext spec : constants.constSpec()) {
                    GoTypeRef type = GoTypeReader.read(spec.type_());
                    int line = spec.getStart().getLine();
                    for (String name : names(spec.identifierList())) {
                        registerPackageVariable(name, type, pkg, builder, resolver, file, line);
                    }
                }
            }
        }
    }

    /** Registers a variable or a constant of a package. */
    private void registerPackageVariable(String name,
                                         GoTypeRef type,
                                         PackageNode pkg,
                                         GoModelBuilder builder,
                                         GoResolver resolver,
                                         GoFile file,
                                         int line) {
        StructuralNode variable = builder.addField(pkg.fqn() + "." + name, name,
                null, pkg, file.path().toString(), line, line, true, type);
        variable.setVisibility(visibilityOf(name));
        pkg.addField(variable);
        resolver.rememberVariable(name, type);
    }

    /** The type that declares a method, read from its receiver. */
    private TypeNode ownerOf(GoParser.ReceiverContext receiver, PackageNode pkg, GoResolver resolver) {
        if (receiver == null || receiver.parameters() == null
                || receiver.parameters().parameterDecl().isEmpty()) {
            return null;
        }
        GoTypeRef type = GoTypeReader.read(
                receiver.parameters().parameterDecl().get(0).type_());
        return resolver.resolve(type);
    }

    // ---- the helpers --------------------------------------------------------

    /** Adds the normalised hashes of the lines of a body. */
    private static void addLineHashes(BehaviouralNode member, List<String> lines, int start, int end) {
        if (lines.isEmpty() || start < 1 || end > lines.size() || end < start) {
            return;
        }
        for (String signature : LineSignature.ofBody(lines.subList(start - 1, end))) {
            member.addSourceLineHash(signature);
        }
    }

    /** Whether a name is exported, which is what Go calls a public name. */
    private static boolean isPublic(String name) {
        return name != null && !name.isEmpty() && Character.isUpperCase(name.charAt(0));
    }

    /**
     * The visibility of a name in Go.
     *
     * <p>Go has two levels. A name that starts with a capital letter is
     * exported, and everything in the program can reach it; a name that does
     * not can only be reached from the package that declares it.
     *
     * @param name the name as it was written
     * @return the level of the name
     */
    private static Visibility visibilityOf(String name) {
        return isPublic(name) ? Visibility.PUBLIC : Visibility.PRIVATE;
    }

    /**
     * Whether a free function builds a type of its package.
     *
     * <p>Go has no constructors, but the convention of naming them
     * {@code NewXxx} is followed everywhere, and the core treats a
     * constructor apart from an ordinary member.
     */
    private static boolean isConstructor(String name, PackageNode pkg, GoModelBuilder builder) {
        if (name == null || !name.startsWith("New") || name.length() <= 3) {
            return false;
        }
        String typeName = name.substring(3);
        for (TypeNode candidate : builder.typesBySimpleName(typeName)) {
            if (candidate.owningPackage() == pkg) {
                return true;
            }
        }
        return false;
    }

    /** The number of parameters of a signature. */
    private static int arity(GoParser.ParametersContext parameters) {
        if (parameters == null) {
            return 0;
        }
        int count = 0;
        for (GoParser.ParameterDeclContext declaration : parameters.parameterDecl()) {
            count += declaration.identifierList() == null
                    ? 1 : declaration.identifierList().IDENTIFIER().size();
        }
        return count;
    }

    private static List<String> names(GoParser.IdentifierListContext list) {
        List<String> out = new ArrayList<>();
        if (list == null) {
            return out;
        }
        for (org.antlr.v4.runtime.tree.TerminalNode node : list.IDENTIFIER()) {
            out.add(node.getText());
        }
        return out;
    }

    /**
     * The names of the type parameters a generic declaration carries.
     *
     * <p>A generic type and a generic function declare the parameters they
     * are written with. A generic method declares none: the parameters come
     * from the type of its receiver, and the type declares them.
     *
     * @param parameters the parameters of the declaration, null when it has none
     * @return the names of the parameters, empty when there are none
     */
    private static List<String> typeParameterNames(GoParser.TypeParametersContext parameters) {
        List<String> out = new ArrayList<>();
        if (parameters == null) {
            return out;
        }
        for (GoParser.TypeParameterDeclContext declaration : parameters.typeParameterDecl()) {
            out.addAll(names(declaration.identifierList()));
        }
        return out;
    }

    /**
     * The last segment of a name, which is the name without its package.
     *
     * <p>The pointer and the type arguments are dropped as well: the field
     * that embeds {@code *Stack[int]} is named {@code Stack}, and not
     * {@code Stack[int]}.
     */
    private static String lastSegment(String name) {
        if (name == null) {
            return null;
        }
        int dot = name.lastIndexOf('.');
        String tail = dot < 0 ? name : name.substring(dot + 1);
        int star = tail.indexOf('*');
        if (star >= 0) {
            tail = tail.substring(star + 1);
        }
        int bracket = tail.indexOf('[');
        if (bracket >= 0) {
            tail = tail.substring(0, bracket);
        }
        return tail;
    }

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
