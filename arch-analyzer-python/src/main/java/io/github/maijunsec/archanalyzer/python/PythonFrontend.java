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

import com.fasterxml.jackson.databind.ObjectMapper;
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
import io.github.maijunsec.archanalyzer.core.model.StructuralNode;
import io.github.maijunsec.archanalyzer.core.model.PackageNode;
import io.github.maijunsec.archanalyzer.core.model.ReferenceKind;
import io.github.maijunsec.archanalyzer.core.model.StructuralNode;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeKind;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import io.github.maijunsec.archanalyzer.core.model.Visibility;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * The Python frontend: extracts the facts of a Python project with the parser
 * of CPython and projects them onto the language-agnostic core model.
 *
 * <p>Python is not read by this frontend. The parser of CPython reads it, and
 * the frontend asks the parser what it found. That keeps the facts of the
 * model as close to the language as possible: what CPython sees is what the
 * model holds.
 *
 * <p>The mapping onto the model is the following.
 *
 * <ul>
 *   <li>a directory becomes a package, the same way it does in C and C++;</li>
 *   <li>a class becomes a type;</li>
 *   <li>a method of a class becomes a behavioural node of that class, a
 *       function of a module becomes a behavioural node of the package;</li>
 *   <li>an attribute of a class and a variable of a module become structural
 *       nodes;</li>
 *   <li>a base class becomes an inheritance edge;</li>
 *   <li>a call becomes a call edge and an attribute access becomes a data
 *       access;</li>
 *   <li>a variable of a module belongs to no type, so the member that reads
 *       it gets an edge of its own.</li>
 * </ul>
 *
 * <p>The model is built in two steps. The first one registers the packages
 * and the classes, the second one the members and the edges between them. The
 * order matters: an edge may point at a class that lives in another module of
 * the project, so every class has to be known before any edge is drawn.
 */
public final class PythonFrontend implements SourceFrontend {

    /** The package that holds the modules which are not in a directory. */
    static final String ROOT_PACKAGE = "_root";

    /** The file extensions that are parsed. */
    private static final Set<String> SOURCE_EXTENSIONS = Set.of(".py");

    /** The reader of the facts the extractor writes. */
    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Override
    public String languageId() {
        return "python";
    }

    @Override
    public String displayName() {
        return "Python (CPython ast)";
    }

    /** Python writes its comments with a hash. */
    @Override
    public CommentStyle commentStyle() {
        return CommentStyle.HASH;
    }

    /**
     * The rules that fit Python.
     *
     * <p>They differ from the rules of the core where the language makes a
     * difference: Python has no interfaces, so the unused abstraction
     * criterion looks at the abstract classes, and Python has no convention
     * of getters, so the data class criterion looks at the state and at the
     * behaviour instead.
     */
    @Override
    public List<Rule> defaultRules() {
        return defaultRules(BaselineLoader.bundled());
    }

    /**
     * The rules of Python, resolved against a baseline.
     *
     * @param baseline the thresholds the conditions refer to
     * @return the rules of this frontend
     */
    @Override
    public List<Rule> defaultRules(Baseline baseline) {
        try {
            return RuleLoader.loadResource("/rules/python-flaws.yml", baseline);
        } catch (IOException ex) {
            throw new FrontendException("could not read the rules of the Python frontend", ex);
        }
    }

    @Override
    public SystemModel parse(ParseRequest request) {
        List<Path> roots = request.sourceRoots();
        if (sourcesOf(roots, request).isEmpty()) {
            throw new FrontendException("no Python source files found under " + roots);
        }

        String interpreter = PythonInterpreter.locate();
        List<Sourced> sourced = extract(interpreter, roots, request);

        SystemModel model = new SystemModel("python-analysis");
        // The frontend looks for all four kinds of reference, so that the
        // accuracy audit can tell "nothing was found" from "nothing was
        // looked for".
        model.declareAllReferenceKinds();
        PythonModelBuilder builder = new PythonModelBuilder(model);
        PythonResolver resolver = new PythonResolver(builder);

        // The packages and the classes. Every class of the project is known
        // before any member is registered, because an edge may point at a
        // class of another module.
        Map<String, PackageNode> packages = new LinkedHashMap<>();
        for (Sourced file : sourced) {
            PackageNode pkg = packageFor(file, builder);
            packages.put(file.file().path(), pkg);
        }
        // Two modules of a package may declare classes of the same name, and
        // the name of the package does not tell them apart: the name of the
        // module does.
        resolver.addAmbiguousTypes(ambiguousTypes(sourced, packages));
        for (Sourced file : sourced) {
            PackageNode pkg = packages.get(file.file().path());
            String modulePath = modulePathOf(file);
            for (PythonFacts.ClassDef definition : file.file().classes()) {
                builder.addType(classFqn(pkg, definition, modulePath, resolver),
                        definition.name(),
                        TypeKind.CLASS, isAbstract(definition), pkg, file.file().path(),
                        definition.line(), definition.end());
            }
            recordUnusedImports(file, pkg, builder, resolver);
        }
        // The classes that a body declares: the name of one of them is
        // looked for in the body that declares it before it is looked for
        // among the classes of the project.
        resolver.addLocalClasses(localClasses(sourced, packages, resolver));

        // The members: the methods, the functions of the modules, the
        // attributes and the variables.
        List<PythonResolver.MethodContext> contexts = new ArrayList<>();
        Map<String, Integer> copiedMembers = new LinkedHashMap<>();
        for (Sourced file : sourced) {
            PackageNode pkg = packages.get(file.file().path());
            List<String> lines = readLines(Path.of(file.file().path()));
            registerMembers(file, pkg, builder, lines, contexts, copiedMembers, resolver);
        }

        // The names that the bodies bind: a name that a body binds is a
        // local variable of that body, and it is not looked for among the
        // classes of the project.
        resolver.addBodyNames(bodyNames(contexts));

        // The imports that the bodies hold: a body may import a name, and
        // a class that the body declares may take the class of that name
        // as its base.
        resolver.addBodyImports(bodyImports(contexts));

        // The values that the names of the files are bound to. A name of a
        // module may stand for a module of the project, and the value that
        // the name is bound to says which one.
        resolver.addNameBindings(nameBindings(contexts));

        // The modules of the project: the file every module lives in, by
        // the path it is imported under. A call may be made on a module,
        // and the frontend has to know which module a name stands for.
        Map<String, PythonResolver.Module> modules = modulesOf(sourced, packages);
        resolver.addModules(modules);

        // The edges between the members.
        resolver.index();
        // The names that the modules bind to a type of the project. They
        // are known before the edges are linked, because a class may derive
        // from one of them.
        collectAliases(sourced, packages, resolver);
        linkEdges(sourced, packages, modules, builder, resolver, contexts, copiedMembers);

        // The global variables the members read. They are looked for last,
        // because the globals of the whole project have to be known before
        // a single body is read.
        linkGlobalAccesses(model, builder, resolver, contexts);

        // The dependencies that the imports of the modules state.
        linkImportDependencies(sourced, packages, builder, resolver);

        linkPackageDependencies(model, builder);
        return model;
    }

    // ---- the facts -----------------------------------------------------------

    /** One module of the project, with the root it was found under. */
    private record Sourced(Path root, PythonFacts.SourceFile file) {
    }

    /**
     * Runs the fact extractor over every root and reads what it found.
     *
     * <p>The extractor runs again for every parse: its facts belong to the
     * state of the project at the moment of the analysis, and a cached copy
     * would be a copy of a project that no longer exists.
     */
    private List<Sourced> extract(String interpreter, List<Path> roots, ParseRequest request) {
        Path script = PythonInterpreter.extractScript();
        List<Sourced> out = new ArrayList<>();
        try {
            for (Path root : roots) {
                Path output = Files.createTempFile("archanalyzer-python-", ".json");
                try {
                    PythonInterpreter.run(interpreter, script, root, output);
                    PythonFacts.Dump dump = read(output);
                    for (PythonFacts.SourceFile file : dump.files()) {
                        if (isExcluded(Path.of(file.path()), request)) {
                            continue;
                        }
                        out.add(new Sourced(root, file));
                    }
                    for (PythonFacts.SyntaxError error : dump.errors()) {
                        System.err.println("[python error] " + error.path() + ":"
                                + error.line() + ": " + error.message());
                    }
                } finally {
                    Files.deleteIfExists(output);
                }
            }
        } catch (IOException ex) {
            throw new FrontendException("could not read the facts of the Python project", ex);
        } finally {
            try {
                Files.deleteIfExists(script);
            } catch (IOException ex) {
                // The temporary file is left behind; it is in the temporary
                // directory of the system and it does not hold anything.
            }
        }
        return out;
    }

    private PythonFacts.Dump read(Path output) throws IOException {
        if (!Files.isRegularFile(output)) {
            return new PythonFacts.Dump(List.of(), List.of());
        }
        return MAPPER.readValue(output.toFile(), PythonFacts.Dump.class);
    }

    // ---- the packages and the types -----------------------------------------

    /**
     * The package of a module.
     *
     * <p>A package is the directory the module lives in, relative to the root
     * it was found under. The modules of the root itself belong to the root
     * package, which carries a fixed name so that it is never empty.
     */
    private PackageNode packageFor(Sourced file, PythonModelBuilder builder) {
        String relative = relativeDirectory(file.root(), Path.of(file.file().path()));
        String fqn = relative.isEmpty()
                ? ROOT_PACKAGE
                : relative.replace('/', '.');
        String simple = relative.isEmpty()
                ? ROOT_PACKAGE
                : relative.substring(relative.lastIndexOf('/') + 1);
        return builder.packageFor(fqn, simple, PackageNode.Kind.DIRECTORY, null,
                file.file().path());
    }

    /**
     * The path of the module the file holds.
     *
     * <p>A module of Python is a file, and the path of the module is the
     * path of the file without its extension: "shop/orders.py" is the module
     * "shop.orders". The module of a package is the package itself: it
     * lives in the file of its "__init__.py".
     *
     * @param file the module
     * @return the path of the module
     */
    private static String modulePathOf(Sourced file) {
        String directory = relativeDirectory(file.root(), Path.of(file.file().path()));
        String packageFqn = directory.isEmpty()
                ? ROOT_PACKAGE
                : directory.replace('/', '.');
        String name = fileNameOf(file.file().path());
        if ("__init__".equals(name)) {
            // The module of a package is the package itself.
            return packageFqn;
        }
        return directory.isEmpty()
                ? name
                : packageFqn + "." + name;
    }

    /**
     * The qualified name of a member.
     *
     * <p>A method of a class carries the name of the class and the number of
     * its parameters, because a class may have several methods of the same
     * name. A function of a module belongs to no class, so it carries the
     * path of the module it lives in: two modules may hold a function of the
     * same name and the same number of parameters, and the path tells them
     * apart.
     *
     * @param callable   the member
     * @param owner      the class the member belongs to, null for a function
     *                   of a module
     * @param modulePath the path of the module the member lives in
     * @return the qualified name of the member
     */
    static String methodFqn(PythonFacts.Callable callable, TypeNode owner, String modulePath) {
        String name = owner == null
                ? modulePath + "::" + callable.name()
                : owner.fqn() + "." + callable.name();
        return name + "(" + callable.arity() + ")";
    }

    /** Whether a class is abstract. */
    private static boolean isAbstract(PythonFacts.ClassDef definition) {
        for (PythonFacts.Callable method : definition.methods()) {
            for (String decorator : method.decorators()) {
                if (decorator != null && decorator.toLowerCase(Locale.ROOT).contains("abstract")) {
                    return true;
                }
            }
        }
        return false;
    }

    // ---- the classes of a body ------------------------------------------------

    /**
     * The qualified name of a class of a module.
     *
     * <p>A class that a body declares is a type of the project, and the
     * name of it carries the name of the member that holds it: the class
     * "Inner" that the body of "make" declares is the type "make.Inner".
     * The path of the module keeps two members of the same name apart.
     *
     * @param pkg        the package the class lives in
     * @param definition the facts of the class
     * @param modulePath the path of the module the class is declared in
     * @param resolver   the resolver that knows the names of the project
     * @return the qualified name of the class
     */
    private static String classFqn(PackageNode pkg,
                                   PythonFacts.ClassDef definition,
                                   String modulePath,
                                   PythonResolver resolver) {
        if (definition.local()) {
            return modulePath + "." + definition.name();
        }
        return resolver.typeFqn(pkg, definition.name(), modulePath);
    }

    /**
     * The classes that the bodies of the members declare.
     *
     * <p>The classes are held by the file they live in, by the member that
     * holds them and by their own name: the body of a member declares a
     * class under a plain name, and the name is looked for in that body
     * before it is looked for among the classes of the project.
     *
     * @param sourced   the files of the project
     * @param packages  the packages the files live in
     * @param resolver  the resolver that knows the names of the project
     * @return the classes of the bodies, by file, by member and by name
     */
    private static Map<String, Map<String, Map<String, TypeNode>>> localClasses(
            List<Sourced> sourced,
            Map<String, PackageNode> packages,
            PythonResolver resolver) {
        Map<String, Map<String, Map<String, TypeNode>>> out = new LinkedHashMap<>();
        for (Sourced file : sourced) {
            PackageNode pkg = packages.get(file.file().path());
            String modulePath = modulePathOf(file);
            for (PythonFacts.ClassDef definition : file.file().classes()) {
                if (!definition.local() || definition.holder() == null) {
                    continue;
                }
                TypeNode type = resolver.typeByFqn(classFqn(pkg, definition, modulePath, resolver));
                if (type == null) {
                    continue;
                }
                String qualified = definition.name();
                int dot = qualified.lastIndexOf('.');
                String simple = dot < 0 ? qualified : qualified.substring(dot + 1);
                out.computeIfAbsent(file.file().path(), k -> new LinkedHashMap<>())
                        .computeIfAbsent(definition.holder(), k -> new LinkedHashMap<>())
                        .put(simple, type);
            }
        }
        return out;
    }

    /**
     * The names that the bodies bind, by the file they live in and by
     * the member that holds them.
     *
     * <p>A body binds the names it uses: a parameter, a variable, a
     * class that it declares and a definition that it declares. Such a
     * name is a local variable of the body, and it is not looked for
     * among the classes of the project.
     *
     * @param contexts the members of the project, with the bodies they
     *                hold
     * @return the names, by file and by the path of the member
     */
    private static Map<String, Map<String, Set<String>>> bodyNames(
            List<PythonResolver.MethodContext> contexts) {
        Map<String, Map<String, Set<String>>> out = new LinkedHashMap<>();
        for (PythonResolver.MethodContext context : contexts) {
            String file = context.method().sourceFile();
            String holder = PythonResolver.holderPath(context);
            out.computeIfAbsent(file, k -> new LinkedHashMap<>())
                    .computeIfAbsent(holder, k -> new LinkedHashSet<>())
                    .addAll(context.variables().keySet());
        }
        return out;
    }

    /**
     * The imports that the bodies hold, by the file they live in and
     * by the member that holds them.
     *
     * <p>A body may import a name: "from typing import Protocol" inside
     * the body of a member binds the name "Protocol" to the class
     * "Protocol" of the module "typing". A class that the body declares
     * may take that class as its base, and the model has to know the
     * import to tell the class from a name of the project that carries
     * the same simple name.
     *
     * @param contexts the members of the project, with the bodies they hold
     * @return the imports, by file and by the path of the member
     */
    private static Map<String, Map<String, List<PythonFacts.Import>>> bodyImports(
            List<PythonResolver.MethodContext> contexts) {
        Map<String, Map<String, List<PythonFacts.Import>>> out = new LinkedHashMap<>();
        for (PythonResolver.MethodContext context : contexts) {
            if (context.method() == null || context.callable() == null) {
                continue;
            }
            List<PythonFacts.Import> imports = context.callable().imports();
            if (imports == null || imports.isEmpty()) {
                continue;
            }
            String file = context.method().sourceFile();
            String holder = PythonResolver.holderPath(context);
            out.computeIfAbsent(file, k -> new LinkedHashMap<>())
                    .computeIfAbsent(holder, k -> new ArrayList<>())
                    .addAll(imports);
        }
        return out;
    }

    /**
     * The values that the names of the files are bound to.
     *
     * <p>A name of a module may stand for a module of the project, and the
     * value that the name is bound to says which one: "ET =
     * import_fresh_module('xml.etree.ElementTree')" binds the name "ET" to
     * the module "xml.etree.ElementTree". The frontend tells the resolver
     * every value that the names of a file are bound to, and the resolver
     * follows the values until it reaches one that names a module.
     *
     * @param contexts the members of the project, with the bodies they hold
     * @return the values, by file and by name
     */
    private static Map<String, Map<String, List<PythonResolver.NameBinding>>> nameBindings(
            List<PythonResolver.MethodContext> contexts) {
        Map<String, Map<String, List<PythonResolver.NameBinding>>> out = new LinkedHashMap<>();
        for (PythonResolver.MethodContext context : contexts) {
            String file = context.method().sourceFile();
            Map<String, List<PythonResolver.NameBinding>> byName =
                    out.computeIfAbsent(file, k -> new LinkedHashMap<>());
            for (PythonFacts.Var variable : context.variables().values()) {
                byName.computeIfAbsent(variable.name(), k -> new ArrayList<>())
                        .add(new PythonResolver.NameBinding(variable.value(),
                                variable.module()));
            }
            for (PythonFacts.GlobalWrite write : context.callable().globalWrites()) {
                byName.computeIfAbsent(write.name(), k -> new ArrayList<>())
                        .add(new PythonResolver.NameBinding(write.value(),
                                write.module()));
            }
        }
        return out;
    }

    // ---- the members ---------------------------------------------------------

    private void registerMembers(Sourced file,
                                 PackageNode pkg,
                                 PythonModelBuilder builder,
                                 List<String> lines,
                                 List<PythonResolver.MethodContext> contexts,
                                 Map<String, Integer> copiedMembers,
                                 PythonResolver resolver) {
        PythonFacts.SourceFile source = file.file();
        String modulePath = modulePathOf(file);

        for (PythonFacts.ClassDef definition : source.classes()) {
            String classFqn = classFqn(pkg, definition, modulePath, resolver);
            TypeNode type = builder.typeByFqn(classFqn);
            for (PythonFacts.Field field : definition.fields()) {
                StructuralNode attribute = builder.addField(classFqn + "." + field.name(),
                        field.name(), type, pkg,
                        source.path(), field.line(), field.end(), field.staticMember());
                attribute.setVisibility(visibilityOf(field.name()));
            }
            for (PythonFacts.Callable callable : definition.methods()) {
                BehaviouralNode method = registerMethod(callable, type, pkg, source, builder, lines,
                        modulePath);
                recordCopiedMembers(method, callable, copiedMembers);
                PythonResolver.MethodContext context = new PythonResolver.MethodContext(
                        method, callable, type, pkg, variablesOf(callable));
                contexts.add(context);
                resolver.addMember(method.fqn(), context);
            }
        }
        for (PythonFacts.Callable callable : source.functions()) {
            if (builder.methodByFqn(methodFqn(callable, null, modulePath)) != null) {
                // The module declares the function twice, the body of a
                // function declares a definition of the same name twice, or
                // another root of the analysis holds a module of the same
                // path. The qualified name of a function of a module carries
                // the path of the module and the name of the function, and
                // the name of a definition carries the name of the member
                // that holds it, so the two cannot be told apart; the one
                // that was registered first is kept.
                System.err.println("[python warning] " + source.path() + ":"
                        + callable.line() + ": the function " + callable.name()
                        + " is already known and was not registered again");
                continue;
            }
            BehaviouralNode method = registerMethod(callable, null, pkg, source, builder, lines,
                    modulePath);
            recordCopiedMembers(method, callable, copiedMembers);
            PythonResolver.MethodContext context = new PythonResolver.MethodContext(
                    method, callable, null, pkg, variablesOf(callable));
            contexts.add(context);
            resolver.addMember(method.fqn(), context);
        }

        for (PythonFacts.Global global : source.globals()) {
            StructuralNode variable = builder.addField(modulePath + "::" + global.name(),
                    global.name(), null, pkg,
                    source.path(), global.line(), global.end(), true);
            variable.setVisibility(visibilityOf(global.name()));
        }
    }

    /**
     * The name of a member without the name of the member that holds it.
     *
     * <p>A definition that a body declares is a member whose name carries
     * the name of the member that holds it: "run.helper" is the
     * definition "helper" of the body of "run". The level of the member
     * is the level of the definition and not the level of the name that
     * carries it.
     *
     * @param name the name as it was written
     * @return the name of the definition itself
     */
    private static String simpleNameOf(String name) {
        if (name == null) {
            return null;
        }
        int dot = name.lastIndexOf('.');
        return dot < 0 ? name : name.substring(dot + 1);
    }

    /**
     * The visibility of a name in Python.
     *
     * <p>Python has no access levels, but it has a convention that every
     * project follows: a name that starts with two underscores is private to
     * the class that declares it, a name that starts with one underscore is
     * internal to the module, and a name that starts with neither is public.
     *
     * @param name the name as it was written
     * @return the level of the name
     */
    private static Visibility visibilityOf(String name) {
        if (name == null || name.isEmpty()) {
            return Visibility.PUBLIC;
        }
        // A name that starts with two underscores is mangled, and it is
        // private to the class that declares it. A name that starts with one
        // underscore is internal to the module. A name that starts and ends
        // with two underscores is a special name of the language, such as
        // __init__, and it is public like any other.
        if (name.startsWith("__") && !name.endsWith("__")) {
            return Visibility.PRIVATE;
        }
        if (name.startsWith("_") && !name.startsWith("__")) {
            return Visibility.PROTECTED;
        }
        return Visibility.PUBLIC;
    }

    private BehaviouralNode registerMethod(PythonFacts.Callable callable,
                                           TypeNode owner,
                                           PackageNode pkg,
                                           PythonFacts.SourceFile source,
                                           PythonModelBuilder builder,
                                           List<String> lines,
                                           String modulePath) {
        int loc = Math.max(callable.end() - callable.line() + 1, 0);
        int nloc = SourceLines.countCodeLines(lines, callable.line(), callable.end(),
                CommentStyle.HASH);
        // The lines of a definition that the body declares belong to the
        // nested member and not to the member that holds it: every line of
        // the file is counted once.
        for (PythonFacts.Nested nested : callable.nested()) {
            loc -= Math.max(nested.end() - nested.line() + 1, 0);
            nloc -= SourceLines.countCodeLines(lines, nested.line(), nested.end(),
                    CommentStyle.HASH);
        }
        loc = Math.max(loc, 0);
        nloc = Math.max(nloc, 0);
        // A member of a class that takes no receiver touches no instance, so
        // it behaves like a static member. A function of a module is static
        // as well.
        boolean isStatic = owner == null || callable.receiver() == null;
        BehaviouralNode method = builder.addMethod(methodFqn(callable, owner, modulePath),
                callable.name(), owner, pkg, source.path(), callable.line(), callable.end(),
                complexityOf(callable), loc, nloc,
                callable.constructorMethod(), isStatic, true);
        method.setVisibility(visibilityOf(simpleNameOf(callable.name())));
        method.setMaxNestingDepth(Math.max(method.maxNestingDepth(), nestingOf(callable)));
        method.setParameterTypes(parameterTypesOf(callable));
        if (callable.accessorMethod()) {
            method.markAccessor();
        }
        method.mergeSourceLineHashes(lineSignatures(lines, callable.line(), callable.end()));
        return method;
    }

    /**
     * The variables of a body, by name.
     *
     * <p>The parameters are variables too, and they are the ones a body reads
     * most: an annotation on a parameter is the only place where the type of
     * an object often is written down. An assignment that carries no
     * annotation does not take the type of the parameter away.
     */
    private static Map<String, PythonFacts.Var> variablesOf(PythonFacts.Callable callable) {
        Map<String, PythonFacts.Var> out = new LinkedHashMap<>();
        for (PythonFacts.Param parameter : callable.params()) {
            out.put(parameter.name(), new PythonFacts.Var(
                    parameter.name(), parameter.type(), null, null, null, null,
                    callable.line()));
        }
        for (PythonFacts.Var variable : callable.vars()) {
            PythonFacts.Var known = out.get(variable.name());
            if (known != null && known.type() != null && variable.type() == null) {
                out.put(variable.name(), new PythonFacts.Var(
                        variable.name(), known.type(), variable.value(), variable.builtin(),
                        variable.constructed(), variable.module(), variable.line()));
            } else {
                out.put(variable.name(), variable);
            }
        }
        return out;
    }

    /**
     * The types of the parameters, in the order of the signature.
     *
     * <p>The list keeps the arity of the signature, so a parameter that
     * carries no annotation is a null entry: the name of a parameter is not
     * a type, and a type that is not written down must not be counted as
     * one. The pairs of the list are what the data clump measure reads, so
     * a name there would report a clump of data where no type is known at
     * all.
     */
    private static List<String> parameterTypesOf(PythonFacts.Callable callable) {
        List<String> out = new ArrayList<>();
        for (PythonFacts.Param parameter : callable.params()) {
            out.add(parameter.type());
        }
        return out;
    }

    /**
     * The cyclomatic complexity of a body.
     *
     * <p>One plus the number of decision points. A short circuit operator
     * counts once per operator, because {@code a and b and c} holds two of
     * them.
     */
    static int complexityOf(PythonFacts.Callable callable) {
        int complexity = 1;
        for (PythonFacts.Decision decision : callable.decisions()) {
            if ("short_circuit".equals(decision.kind())) {
                complexity += decision.count() == null ? 0 : decision.count();
                continue;
            }
            if ("await".equals(decision.kind()) && !callable.asyncFunction()) {
                // An "await" is a decision point of a coroutine, and the
                // facts say which members are coroutines. A member that is
                // not one may not await anything, and the decision of a
                // body that does is not counted: the facts are taken as
                // they are, and a contradiction is not settled by a guess.
                continue;
            }
            complexity++;
        }
        return complexity;
    }

    /**
     * The depth of the deepest block of a body.
     *
     * <p>The blocks are sorted by their start and walked with a stack, so that
     * the depth of a block is the number of blocks that contain it. A clause
     * that is an alternative to another one - the except of a try, the elif of
     * an if - is not a block of its own and does not deepen the body.
     */
    static int nestingOf(PythonFacts.Callable callable) {
        List<PythonFacts.Block> blocks = callable.blocks();
        if (blocks.isEmpty()) {
            return 0;
        }
        List<PythonFacts.Block> sorted = new ArrayList<>(blocks);
        sorted.sort(Comparator.comparingInt(PythonFacts.Block::line)
                .thenComparing(Comparator.comparingInt(PythonFacts.Block::end).reversed()));
        List<PythonFacts.Block> stack = new ArrayList<>();
        int max = 0;
        for (PythonFacts.Block block : sorted) {
            while (!stack.isEmpty()
                    && stack.get(stack.size() - 1).end() < block.line()) {
                stack.remove(stack.size() - 1);
            }
            max = Math.max(max, stack.size() + 1);
            stack.add(block);
        }
        return max;
    }

    // ---- the unused imports ---------------------------------------------------

    /**
     * Records the imports of a module that nothing in the module uses.
     *
     * <p>An import binds a name; the module uses it when the name is
     * mentioned somewhere outside the import statements. The text of the
     * file is read rather than its syntax tree, because a name that is only
     * mentioned in a comment still counts as used - that is what a reader of
     * the file expects, and it keeps the frontend from reporting a name
     * that the author wrote down on purpose.
     *
     * <p>A wildcard import binds names the frontend cannot enumerate, and a
     * future statement binds a name that the body of a module never has to
     * mention, so neither of them is reported.
     *
     * <p>The imports belong to the type that owns the file: the one whose
     * name is the name of the file, or the first one the file declares. A
     * module that declares no type has nowhere to keep them, and reports
     * nothing.
     *
     * @param file    the module the imports belong to
     * @param pkg     the package of the module
     * @param builder the model of the project
     */
    private void recordUnusedImports(Sourced file,
                                      PackageNode pkg,
                                      PythonModelBuilder builder,
                                      PythonResolver resolver) {
        TypeNode owner = ownerOfFile(file, pkg, builder, resolver);
        if (owner == null) {
            return;
        }
        List<String> lines = readLines(Path.of(file.file().path()));
        if (lines.isEmpty()) {
            return;
        }
        String body = bodyWithoutImports(lines, file.file().imports());
        for (PythonFacts.Import imported : file.file().imports()) {
            if (bindsNothing(imported)) {
                continue;
            }
            for (String name : imported.names()) {
                if (name.isEmpty() || mentions(body, name)) {
                    continue;
                }
                owner.addUnusedImport(name);
            }
        }
    }

    /**
     * Whether an import binds no name that the frontend can name.
     *
     * <p>A wildcard import binds names the frontend cannot enumerate, and a
     * future statement binds a name that the body of a module never has to
     * mention: neither of them is reported.
     */
    private static boolean bindsNothing(PythonFacts.Import imported) {
        if ("__future__".equals(imported.module())) {
            return true;
        }
        return imported.names().contains("*");
    }

    /**
     * The type that owns the imports of a module.
     *
     * <p>The owner is the type whose name is the name of the file, or the
     * first type the file declares when there is no such a type.
     *
     * @param file    the module the imports belong to
     * @param pkg     the package of the module
     * @param builder the model of the project
     * @return the type, or null when the module declares none
     */
    private TypeNode ownerOfFile(Sourced file,
                                 PackageNode pkg,
                                 PythonModelBuilder builder,
                                 PythonResolver resolver) {
        List<PythonFacts.ClassDef> classes = file.file().classes();
        if (classes.isEmpty()) {
            // A module of functions has no type of its own, and the imports
            // of a module have nowhere to go.
            return null;
        }
        String fileName = fileNameOf(file.file().path());
        String modulePath = modulePathOf(file);
        for (PythonFacts.ClassDef definition : classes) {
            if (definition.local()) {
                // A class that a body declares is not the type of the
                // module: it belongs to the member that holds it.
                continue;
            }
            if (definition.name().equals(fileName)) {
                return builder.typeByFqn(classFqn(pkg, definition, modulePath, resolver));
            }
        }
        for (PythonFacts.ClassDef definition : classes) {
            if (definition.local()) {
                continue;
            }
            return builder.typeByFqn(classFqn(pkg, definition, modulePath, resolver));
        }
        return null;
    }

    /** The name of the file a module was read from, without its extension. */
    private static String fileNameOf(String path) {
        Path file = Path.of(path).getFileName();
        if (file == null) {
            return "";
        }
        String name = file.toString();
        int dot = name.lastIndexOf('.');
        return dot < 0 ? name : name.substring(0, dot);
    }

    /**
     * The text of a module without its import statements.
     *
     * <p>The lines of the imports are left out, so that the name an import
     * binds is not seen as a use of itself. The extractor knows which lines
     * those are, and the frontend does not have to guess them.
     */
    private static String bodyWithoutImports(List<String> lines,
                                              List<PythonFacts.Import> imports) {
        Set<Integer> importLines = new HashSet<>();
        for (PythonFacts.Import imported : imports) {
            importLines.add(imported.line());
        }
        StringBuilder body = new StringBuilder();
        for (int index = 0; index < lines.size(); index++) {
            if (importLines.contains(index + 1)) {
                continue;
            }
            body.append(lines.get(index)).append('\n');
        }
        return body.toString();
    }

    /** Whether the text mentions the name as a whole word. */
    private static boolean mentions(String body, String name) {
        return Pattern.compile("\\b" + Pattern.quote(name) + "\\b").matcher(body).find();
    }

    // ---- the edges -----------------------------------------------------------

    /**
     * The names that the modules bind to something.
     *
     * <p>A module may bind a name to a type of the project, as
     * {@code Alias = Base} does. The frontend follows such a name when it
     * looks for a type, so that a class that derives from the alias
     * derives from the type behind it.
     *
     * @param sourced  the modules of the project
     * @param packages the package every module belongs to
     * @param resolver the resolver the names are given to
     */
    private void collectAliases(List<Sourced> sourced,
                                Map<String, PackageNode> packages,
                                PythonResolver resolver) {
        for (Sourced file : sourced) {
            PackageNode pkg = packages.get(file.file().path());
            for (PythonFacts.Global global : file.file().globals()) {
                resolver.addAlias(global.name(), global.value(), pkg,
                        file.file().path());
            }
            // The objects whose members the module hands on to itself.
            resolver.addReexports(file.file().path(), file.file().reexports());
        }
    }

    private void linkEdges(List<Sourced> sourced,
                           Map<String, PackageNode> packages,
                           Map<String, PythonResolver.Module> modules,
                           PythonModelBuilder builder,
                           PythonResolver resolver,
                           List<PythonResolver.MethodContext> contexts,
                           Map<String, Integer> copiedMembers) {
        linkInheritance(sourced, modules, builder, resolver);
        linkMachineryTypes(sourced, modules, builder, resolver);
        linkFieldTypes(sourced, packages, modules, builder, resolver);
        linkMembers(sourced, packages, modules, contexts, builder, resolver, copiedMembers);
    }

    /**
     * The classes that the machinery of the standard library writes
     * metadata on.
     *
     * <p>The decorator of the data classes, the factory of the typed
     * dictionaries and the marker of typing build the class at run time
     * and write what they built on it. The project does not write it
     * down, so the model holds no attribute for it, and its absence from
     * the model is not a gap in it.
     *
     * <p>A class that derives from a class of that kind holds the metadata
     * of it as well: the lookup of an attribute walks the classes that
     * the class derives from. The base class may name the class it is
     * built from - "class B(A[int])" derives from the class "A" - and
     * the model may not hold the edge that the name stands for, so the
     * names are followed here as well.
     *
     * @param sourced  the modules of the project
     * @param modules  the modules of the project, by the file they live in
     * @param builder  the builder the model is written with
     * @param resolver the resolver that knows the types of the project
     */
    private void linkMachineryTypes(List<Sourced> sourced,
                                    Map<String, PythonResolver.Module> modules,
                                    PythonModelBuilder builder,
                                    PythonResolver resolver) {
        boolean changed = true;
        while (changed) {
            // A class may derive from a class that is declared after it,
            // and the metadata of the class it derives from is what tells
            // the two apart. The classes are read again and again until
            // nothing new is marked.
            changed = false;
            for (Sourced file : sourced) {
                PythonResolver.Module module = modules.get(file.file().path());
                if (module == null) {
                    continue;
                }
                PackageNode pkg = module.context();
                for (PythonFacts.ClassDef definition : file.file().classes()) {
                    TypeNode type = builder.typeByFqn(classFqn(pkg, definition,
                            module.path(), resolver));
                    if (type == null) {
                        continue;
                    }
                    if (definition.dataClass()) {
                        changed |= resolver.markDataClassType(type);
                    }
                    if (definition.matchArgs()) {
                        changed |= resolver.markMatchArgType(type);
                    }
                    if (definition.typedDict()) {
                        changed |= resolver.markTypedDictType(type);
                    }
                    if (definition.noTypeCheck()) {
                        changed |= resolver.markNoTypeCheckType(type);
                    }
                    for (String base : definition.bases()) {
                        TypeNode baseType = baseTypeOf(file, definition, base,
                                module, resolver);
                        if (baseType == null) {
                            continue;
                        }
                        if (resolver.isDataClassType(baseType)) {
                            changed |= resolver.markDataClassType(type);
                        }
                        if (resolver.isMatchArgType(baseType)) {
                            changed |= resolver.markMatchArgType(type);
                        }
                        if (resolver.isTypedDictType(baseType)) {
                            changed |= resolver.markTypedDictType(type);
                        }
                        if (resolver.isNoTypeCheckType(baseType)) {
                            changed |= resolver.markNoTypeCheckType(type);
                        }
                    }
                }
            }
        }
    }

    /**
     * The class that a base class names, when it names one of the project.
     *
     * <p>The base class of a class that a body declares is a name of that
     * body, and the name may carry the type arguments of the class:
     * "class B(A[int])" derives from the class "A". The name of a class
     * of the module is looked for among the classes of the project.
     *
     * @param file       the module the class lives in
     * @param definition the class, as the facts hold it
     * @param base       the name of the base class as it was written
     * @param module     the module the class lives in
     * @param resolver   the resolver that knows the types of the project
     * @return the type the base class names, or null when it names none
     */
    private TypeNode baseTypeOf(Sourced file,
                                PythonFacts.ClassDef definition,
                                String base,
                                PythonResolver.Module module,
                                PythonResolver resolver) {
        String simple = PythonResolver.baseName(base);
        if (simple == null) {
            return null;
        }
        if (definition.local() && definition.holder() != null
                && simple.indexOf('.') < 0) {
            TypeNode local = resolver.localClassIn(file.file().path(),
                    definition.holder(), simple);
            if (local != null) {
                return local;
            }
        }
        return resolver.resolveBaseType(base, module);
    }

    /**
     * The classes that more than one class of their package carries.
     *
     * <p>Two modules of a package may declare classes of the same name, and
     * the name of the package does not tell them apart: the name of the
     * module does. The class of such a name carries the module it is
     * declared in.
     *
     * @param sourced  the modules of the project
     * @param packages the package every module belongs to
     * @return the qualified names of the classes that are not alone in
     *         their package
     */
    private static Set<String> ambiguousTypes(List<Sourced> sourced,
                                               Map<String, PackageNode> packages) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (Sourced file : sourced) {
            PackageNode pkg = packages.get(file.file().path());
            if (pkg == null) {
                continue;
            }
            for (PythonFacts.ClassDef definition : file.file().classes()) {
                counts.merge(pkg.fqn() + "." + definition.name(), 1, Integer::sum);
            }
        }
        Set<String> out = new LinkedHashSet<>();
        for (Map.Entry<String, Integer> entry : counts.entrySet()) {
            if (entry.getValue() > 1) {
                out.add(entry.getKey());
            }
        }
        return out;
    }

    // ---- the global variables -----------------------------------------------

    /**
     * Records the global variables that the members of the project read.
     *
     * <p>A global variable belongs to no type: it stands at file scope in a
     * package. Which variables those are is a fact only the frontend has,
     * because it is the one that reads the files and sees the assignments
     * that stand at the top level of a module.
     *
     * <p>Which of them a member reads is a fact of the parser as well: the
     * extractor applies the scope rules of the language and writes down the
     * names that the body reads and that no local name hides. A name that
     * only stands in a comment or in a string is not a read, an attribute of
     * the own type is not a read of a global of the same name, and a name
     * that a {@code global} declaration names is a read of the global.
     *
     * <p>The globals of the whole project are looked at, not only the ones
     * of the package of the member: a member may well read a global of
     * another package, and that is exactly the dependency the criterion of
     * the global data access is about.
     *
     * @param model    the model of the project
     * @param builder  the builder the model is written with
     * @param contexts the members of the project and the facts they were built from
     */
    private void linkGlobalAccesses(SystemModel model,
                                    PythonModelBuilder builder,
                                    PythonResolver resolver,
                                    List<PythonResolver.MethodContext> contexts) {
        List<StructuralNode> globals = globalsOf(model);
        if (globals.isEmpty()) {
            return;
        }
        Map<String, List<StructuralNode>> byName = new LinkedHashMap<>();
        Map<String, List<StructuralNode>> byFile = new LinkedHashMap<>();
        for (StructuralNode global : globals) {
            byName.computeIfAbsent(global.simpleName(), k -> new ArrayList<>()).add(global);
            byFile.computeIfAbsent(global.sourceFile(), k -> new ArrayList<>()).add(global);
        }
        for (PythonResolver.MethodContext context : contexts) {
            BehaviouralNode method = context.method();
            PythonFacts.Callable callable = context.callable();
            if (callable == null) {
                continue;
            }
            List<StructuralNode> own = byFile.getOrDefault(method.sourceFile(), List.of());
            for (String name : callable.globalReads()) {
                // The module the body stands in binds the name first: that
                // is what the language says. Two modules may hold a global
                // of the same name, and the module of the body tells them
                // apart.
                List<StructuralNode> mine = globalsNamed(own, name);
                if (mine.size() == 1) {
                    builder.recordGlobalAccess(method, mine.get(0));
                    continue;
                }
                List<StructuralNode> candidates = byName.get(name);
                if (candidates == null) {
                    continue;
                }
                if (candidates.size() > 1) {
                    // Two globals of the same name cannot be told apart: the
                    // tool never guesses which one the body reads.
                    continue;
                }
                if (resolver.isBuiltinName(name)
                        && !resolver.bindsByImport(method.sourceFile(), name)) {
                    // The name is one of the builtins of the language, and
                    // the module of the body does not bind it by an import:
                    // the body reads the builtin and not the global variable
                    // of another module.
                    continue;
                }
                if (resolver.bindsNameOfModule(method.sourceFile(), name)) {
                    // The module of the body binds the name itself: a
                    // function, a class or an import of the module. The
                    // read reaches what the module binds, and not the
                    // global variable of another module that carries the
                    // same name. A wrong edge is worse than no edge.
                    continue;
                }
                builder.recordGlobalAccess(method, candidates.get(0));
            }
        }
    }

    /** The globals that carry a name. */
    private static List<StructuralNode> globalsNamed(List<StructuralNode> globals, String name) {
        List<StructuralNode> found = new ArrayList<>();
        for (StructuralNode global : globals) {
            if (global.simpleName().equals(name)) {
                found.add(global);
            }
        }
        return found;
    }

    /**
     * The global variables of the project: the fields that belong to no type.
     *
     * <p>A field of a package is a variable of a module: it stands at file
     * scope and belongs to no class.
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

    /** The base classes of the classes of the project. */
    private void linkInheritance(List<Sourced> sourced,
                                 Map<String, PythonResolver.Module> modules,
                                 PythonModelBuilder builder,
                                 PythonResolver resolver) {
        // The modules of the project say which module an import names, and
        // the base class of a module may be written with that module in
        // front of it.
        for (Sourced file : sourced) {
            PythonResolver.Module module = modules.get(file.file().path());
            if (module == null) {
                continue;
            }
            PackageNode pkg = module.context();
            for (PythonFacts.ClassDef definition : file.file().classes()) {
                TypeNode type = builder.typeByFqn(classFqn(pkg, definition,
                            module.path(), resolver));
                if (definition.enumClass()) {
                    // An enum of the standard library gets the
                    // attributes of an enum from the machinery of the
                    // module, and the frontend has to know that to read
                    // them.
                    resolver.markEnumType(type);
                }
                for (String base : definition.bases()) {
                    if (base == null || base.isBlank()) {
                        continue;
                    }
                    String builtin = resolver.builtinBase(base, module);
                    if (builtin != null) {
                        // A base class of Python itself is not part of the
                        // model of the project, and the frontend did not
                        // look for it in the project: it is neither counted
                        // nor recorded. The base class may name a class of
                        // the language through a name that the module binds
                        // to one, as "UnpackValueError = ValueError" does.
                        if (PythonResolver.BUILTIN_EXCEPTIONS.contains(builtin)) {
                            // The class is an exception of the project, and
                            // it holds the attributes that every exception
                            // holds. The frontend has to know that to tell
                            // "self.args" from an attribute the project
                            // forgot.
                            resolver.markExceptionType(type);
                        }
                        // The members of the base class are not part of the
                        // model, and their absence from it is not a gap.
                        resolver.markUnheldAncestor(type);
                        continue;
                    }
                    // The base class of a class that a body declares is a
                    // name of that body: the body may declare the class
                    // itself, and the name may be a local variable of the
                    // body. A name that the body binds is not looked for
                    // among the classes of the project.
                    TypeNode superType = null;
                    boolean nameOfBody = false;
                    if (definition.local() && definition.holder() != null
                            && PythonResolver.isPlainBase(base)
                            && base.indexOf('.') < 0) {
                        superType = resolver.localClassIn(file.file().path(),
                                definition.holder(), base);
                        nameOfBody = resolver.bindsName(file.file().path(),
                                definition.holder(), base);
                        if (superType == null && !nameOfBody) {
                            // The body may bind the name by an import:
                            // "from typing import Protocol" inside the body
                            // binds the name "Protocol" to the class
                            // "Protocol" of the module "typing", and the
                            // class that the body declares may take that
                            // class as its base.
                            superType = resolver.bodyImportedType(
                                    file.file().path(), definition.holder(),
                                    PythonResolver.baseName(base), module);
                        }
                    }
                    if (superType == null && !nameOfBody) {
                        superType = resolver.resolveBaseType(base, module);
                    }
                    if (superType == null && !nameOfBody) {
                        // The base class may name a class that the body of
                        // the class declares: "class Outer: class Inner: ...;
                        // class Other(Inner): ...".
                        superType = resolver.resolveNestedBase(type, base);
                    }
                    if (superType == null) {
                        if (nameOfBody) {
                            // The name is a local variable of the body: the
                            // model holds no class for it, and the absence
                            // of the base class is not a gap in the model.
                            // The class has an ancestor the model does not
                            // hold all the same: the members of that
                            // ancestor are not part of the model, and their
                            // absence from it is not a gap in it.
                            resolver.markUnheldAncestor(type);
                            continue;
                        }
                        if (!PythonResolver.isPlainBase(base)) {
                            // The base class is written as an expression:
                            // "type(Structure)" or "A if flag else B". The
                            // model holds no name for it, and the absence of
                            // the class from the model is not a gap in it.
                            // The class has an ancestor the model does not
                            // hold all the same: the members of that
                            // ancestor are not part of the model, and their
                            // absence from it is not a gap in it.
                            resolver.markUnheldAncestor(type);
                            continue;
                        }
                        if (resolver.isImportedBase(base, module)) {
                            // The name comes from another module. A module
                            // outside the project is not part of the model,
                            // and the absence of the base class is not a gap
                            // in it.
                            resolver.markUnheldAncestor(type);
                            continue;
                        }
                        if (resolver.bindsValueOfModule(module, base)) {
                            // The name is a global of the module: the class it
                            // stands for is built at run time, as
                            // "BaseListProxy = MakeProxyType(...)" builds one,
                            // and the model holds no name for it. Its absence
                            // from the model is not a gap in it.
                            resolver.markUnheldAncestor(type);
                            continue;
                        }
                        // The name of a base class that the model does not
                        // hold and that the module does not import belongs
                        // to a class that the model is missing. The sample
                        // says where the name stands; it does not say that
                        // anything is wrong.
                        // The class has an ancestor the model does not hold
                        // all the same: the members of that ancestor are
                        // not part of the model, and their absence from it
                        // is not a gap in it.
                        resolver.markUnheldAncestor(type);
                        builder.countUnresolved(ReferenceKind.INHERIT,
                                file.file().path(),
                                definition.line(),
                                base);
                        continue;
                    }
                    builder.countReference(ReferenceKind.INHERIT, true);
                    if (superType != type) {
                        builder.recordInheritance(type, superType);
                    }
                }
                linkMetaclass(definition, type, module, builder, resolver);
            }
        }
    }

    /**
     * The metaclass of a class is a base of the class.
     *
     * <p>A class may name the metaclass that builds it: "class Foo(Base,
     * metaclass=Meta):". The metaclass is a base of the class in the type
     * system of Python - "issubclass(Foo, Meta)" is true - and the
     * attributes that the methods of the metaclass write on the class are
     * the attributes of the class.
     *
     * @param definition the class, as the facts hold it
     * @param type       the class in the model
     * @param module     the module the class lives in
     * @param builder    the builder the model is written with
     * @param resolver   the resolver that knows the types of the project
     */
    private void linkMetaclass(PythonFacts.ClassDef definition,
                               TypeNode type,
                               PythonResolver.Module module,
                               PythonModelBuilder builder,
                               PythonResolver resolver) {
        String metaclass = definition.metaclass();
        if (metaclass == null || metaclass.isBlank()) {
            return;
        }
        TypeNode meta = resolver.resolveBaseType(metaclass, module);
        if (meta == null) {
            // The metaclass is outside the project: the members it gives
            // the class are not part of the model. The metaclass holds
            // the members of the class object and not the members of its
            // instances, so the frontend does not hold the instances of
            // the class to be unknown because of it.
            return;
        }
        builder.countReference(ReferenceKind.INHERIT, true);
        if (meta != type) {
            builder.recordInheritance(type, meta);
        }
    }

    /**
     * The type of the attributes of the classes and of the variables of the
     * modules.
     *
     * <p>The facts of a class attribute do not carry its type, but the
     * constructor of the class does: an attribute that the constructor gives
     * a parameter of the constructor holds what that parameter holds.
     *
     * <p>The constructor gives the attribute the parameter only when the
     * value it writes may be the parameter: an attribute that the
     * constructor gives something else - a call, a read of an attribute, a
     * literal - holds something else, and the type of the parameter says
     * nothing about it.
     */
    private void linkFieldTypes(List<Sourced> sourced,
                                Map<String, PackageNode> packages,
                                Map<String, PythonResolver.Module> modules,
                                PythonModelBuilder builder,
                                PythonResolver resolver) {
        for (Sourced file : sourced) {
            PackageNode pkg = packages.get(file.file().path());
            PythonResolver.Module module = modules.get(file.file().path());
            String modulePath = modulePathOf(file);
            for (PythonFacts.ClassDef definition : file.file().classes()) {
                TypeNode type = builder.typeByFqn(classFqn(pkg, definition,
                        modulePath, resolver));
                if (type == null) {
                    continue;
                }
                // The type an attribute was declared with is the truth
                // about it.
                for (PythonFacts.Field attribute : definition.fields()) {
                    if (attribute.type() == null) {
                        continue;
                    }
                    TypeNode attributeType = resolver.resolveProjectType(
                            attribute.type(), pkg, module, type);
                    if (attributeType != null && attributeType != type) {
                        StructuralNode node = resolver.findField(type, attribute.name());
                        if (node != null) {
                            node.setTypeFqn(attributeType.fqn());
                            resolver.setFieldType(type, attribute.name(), attributeType);
                            builder.countReference(ReferenceKind.TYPE, true);
                            builder.recordReference(type, attributeType);
                        }
                    }
                    // Every type that the annotation names is a dependency of
                    // the class, whether the annotation describes one of them
                    // or several of them.
                    recordAdditionalTypeReferences(type, attribute.type(), pkg,
                            module, builder, resolver);
                }
                for (PythonFacts.Callable callable : definition.methods()) {
                    if (!callable.constructorMethod()) {
                        continue;
                    }
                    // A guard says what the value that is written is, and
                    // the attribute holds what the value holds: the guard
                    // is more precise than the parameter of the constructor.
                    for (String name : narrowedAttributes(definition, callable)) {
                        StructuralNode guarded = resolver.findField(type, name);
                        if (guarded == null || guarded.typeFqn() != null) {
                            // The attribute already knows its type, and the
                            // declaration is worth more than the guard.
                            continue;
                        }
                        TypeNode narrowed = narrowedType(definition, callable,
                                name, pkg, module, resolver);
                        if (narrowed == null) {
                            continue;
                        }
                        guarded.setTypeFqn(narrowed.fqn());
                        resolver.setFieldType(type, name, narrowed);
                        if (narrowed != type) {
                            builder.countReference(ReferenceKind.TYPE, true);
                            builder.recordReference(type, narrowed);
                        }
                    }
                    for (PythonFacts.Param parameter : callable.params()) {
                        Map<String, Boolean> written =
                                attributesHeld(definition, callable, parameter);
                        for (String name : heldNames(written, parameter)) {
                            TypeNode parameterType = resolver.resolveProjectType(
                                    parameter.type(), pkg, module, type);
                            boolean built = false;
                            if (parameterType == null && Boolean.TRUE.equals(written.get(name))) {
                                // The source names no type for the parameter, and
                                // the constructor may build an object of the
                                // project for it: "if policy is None: policy =
                                // DefaultCookiePolicy()" gives the parameter an
                                // object of the class "DefaultCookiePolicy". The
                                // attribute that the constructor gives the
                                // parameter holds it, and a write through that
                                // attribute lands on the type of the receiver.
                                parameterType = builtType(callable, parameter,
                                        module, resolver);
                                built = parameterType != null;
                            }
                            if (parameterType == null) {
                                // The source names no type for the parameter,
                                // and the default of the parameter says what
                                // it holds: "def parse(self, _class=Message)"
                                // holds the class "Message" when the call
                                // site says nothing.
                                parameterType = resolver.resolveProjectType(
                                        parameter.defaultValue(), pkg, module, type);
                            }
                            if (parameterType == null) {
                                // The parameter may hold an object of the
                                // standard library, as "orders: list" does. Such
                                // an object is not part of the model, and its
                                // absence is not a gap in it.
                                String builtin = PythonResolver.builtinAnnotation(parameter.type());
                                StructuralNode builtinField = builtin == null
                                        ? null
                                        : resolver.findField(type, name);
                                if (builtinField != null && builtinField.typeFqn() == null) {
                                    TypeNode element = resolver.resolveContainerElement(
                                            parameter.type(), pkg);
                                    resolver.setBuiltinFieldType(type, name,
                                            builtin, element);
                                }
                                continue;
                            }
                            StructuralNode field = resolver.findField(type, name);
                            if (field == null || field.typeFqn() != null) {
                                // The attribute already knows its type, and the
                                // declaration is worth more than the guess of
                                // the constructor.
                                continue;
                            }
                            field.setTypeFqn(parameterType.fqn());
                            resolver.setFieldType(type, name, parameterType);
                            if (built) {
                                // The type is the one the constructor builds, and
                                // the caller may hand another object to the
                                // constructor: a member that the class does not
                                // hold may be a member of that other object, and
                                // the model does not miss it.
                                resolver.setBuiltFieldType(type, name, parameterType);
                            }
                            if (parameterType != type) {
                                builder.countReference(ReferenceKind.TYPE, true);
                                builder.recordReference(type, parameterType);
                            }
                        }
                        // Every type that the annotation names is a dependency
                        // of the class, whether the annotation describes one of
                        // them or several of them.
                        recordAdditionalTypeReferences(type, parameter.type(),
                                pkg, module, builder, resolver);
                    }
                }
                // An attribute that holds an object of the standard library,
                // as a list holds, is not a type of the project. Such an
                // object is not part of the model, and its absence from the
                // model is not a gap in it.
                for (PythonFacts.Field attribute : definition.fields()) {
                    String builtin = attribute.builtin();
                    if (builtin == null) {
                        // The attribute may be declared with the annotation
                        // of a container of the standard library, as
                        // "items: list[Order]" is. The container is not a
                        // type of the project, and the object the
                        // attribute holds is not one either.
                        builtin = PythonResolver.builtinAnnotation(attribute.type());
                    }
                    if (builtin == null) {
                        continue;
                    }
                    if (resolver.fieldType(type, attribute.name()) != null) {
                        // The attribute already knows a type of the project,
                        // and that type is worth more than the guess.
                        continue;
                    }
                    TypeNode element = resolver.resolveContainerElement(attribute.type(), pkg);
                    resolver.setBuiltinFieldType(type, attribute.name(), builtin, element);
                }
            }
            for (PythonFacts.Global global : file.file().globals()) {
                TypeNode globalType = resolver.resolveProjectType(global.type(), pkg, module);
                if (globalType == null) {
                    continue;
                }
                StructuralNode field = builder.fieldByFqn(modulePath + "::" + global.name());
                if (field != null) {
                    field.setTypeFqn(globalType.fqn());
                    builder.countReference(ReferenceKind.TYPE, true);
                }
                for (TypeNode named : resolver.resolveAdditionalTypes(global.type(),
                        pkg, module)) {
                    builder.countReference(ReferenceKind.TYPE, true);
                }
            }
        }
    }

    /**
     * The names of the attributes whose value a guard says what it is.
     *
     * @param definition  the class the constructor belongs to
     * @param constructor the constructor of the class
     * @return the names of the attributes
     */
    private static List<String> narrowedAttributes(PythonFacts.ClassDef definition,
                                                   PythonFacts.Callable constructor) {
        List<String> names = new ArrayList<>();
        for (PythonFacts.Field attribute : definition.fields()) {
            if (attribute.narrowed() == null) {
                continue;
            }
            if (attribute.line() < constructor.line()
                    || attribute.line() > constructor.end()) {
                // Another method writes the attribute, and the constructor
                // says nothing about it.
                continue;
            }
            if (!names.contains(attribute.name())) {
                names.add(attribute.name());
            }
        }
        return names;
    }

    /**
     * The type that a guard gives the value that is written to an
     * attribute.
     *
     * <p>A guard says what the object it tests is: "isinstance(image, Dib)"
     * says that the image is a dib, and the attribute that the image is
     * written to holds a dib. Two writes that say different things say
     * nothing about the type, and the type of the language is no type of
     * the project.
     *
     * @param definition  the class the attribute belongs to
     * @param constructor the constructor that writes the attribute
     * @param name        the name of the attribute
     * @param pkg         the package of the class
     * @param module      the module that writes the attribute
     * @param resolver    the resolver of the project
     * @return the type of the value, or null when no guard says what it is
     */
    private static TypeNode narrowedType(PythonFacts.ClassDef definition,
                                          PythonFacts.Callable constructor,
                                          String name, PackageNode pkg,
                                          PythonResolver.Module module,
                                          PythonResolver resolver) {
        String narrowed = null;
        for (PythonFacts.Field attribute : definition.fields()) {
            if (!attribute.name().equals(name) || attribute.narrowed() == null) {
                continue;
            }
            if (attribute.line() < constructor.line()
                    || attribute.line() > constructor.end()) {
                // Another method writes the attribute, and the constructor
                // says nothing about it.
                continue;
            }
            if (narrowed != null && !narrowed.equals(attribute.narrowed())) {
                // Two writes that disagree say nothing about the type.
                return null;
            }
            narrowed = attribute.narrowed();
        }
        if (narrowed == null) {
            return null;
        }
        return resolver.resolveProjectType(narrowed, pkg, module);
    }

    /**
     * The names of the attributes that the parameter of the constructor
     * describes.
     *
     * <p>An attribute that the constructor gives the parameter holds what
     * the parameter holds, and the type of the parameter is the type of the
     * attribute. An attribute that the constructor gives something else holds
     * something else: the parameter says nothing about it, and the guess of
     * the constructor would be wrong.
     *
     * <p>Two writes of the same attribute that do not agree leave it
     * without a type: nothing says which one of them it holds, and a wrong
     * type is worse than no type.
     *
     * <p>The facts do not always say what an attribute is given: an
     * attribute that is written by its name at run time carries no value.
     * The parameter that carries the name of the attribute is then the only
     * clue about it, and it describes it.
     *
     * <p>The member that writes the attribute is not necessarily the
     * constructor: a member that is not the constructor says as much about
     * the attributes of the class as the constructor does.
     *
     * @param definition the class the member belongs to
     * @param member     the member of the class that writes the attributes
     * @param parameter  the parameter of the member
     * @return the names of the attributes the parameter describes
     */
    private static Map<String, Boolean> attributesHeld(PythonFacts.ClassDef definition,
                                                       PythonFacts.Callable member,
                                                       PythonFacts.Param parameter) {
        Map<String, Boolean> written = new LinkedHashMap<>();
        for (PythonFacts.Field attribute : definition.fields()) {
            if (attribute.staticMember()) {
                continue;
            }
            if (attribute.line() < member.line()
                    || attribute.line() > member.end()) {
                // Another member writes the attribute, and this one says
                // nothing about it.
                continue;
            }
            List<String> values = attribute.values();
            if (values == null) {
                // The facts do not say what this write gives.
                continue;
            }
            written.merge(attribute.name(),
                    gives(member, parameter, values),
                    (first, second) -> first && second);
        }
        return written;
    }

    /**
     * The names of the attributes that the constructor gives the parameter.
     *
     * <p>An attribute that the constructor gives the parameter holds what
     * the parameter holds, and the type of the parameter is the type of the
     * attribute. An attribute that the constructor gives something else holds
     * something else: the parameter says nothing about it, and the guess of
     * the constructor would be wrong.
     *
     * <p>An attribute that carries the name of the parameter and that the
     * constructor does not give it is the one exception: the parameter is
     * then the only clue about the attribute, and the name of the attribute
     * is the name of the parameter.
     *
     * @param written   the attributes the constructor writes, and what it
     *                  gives them
     * @param parameter the parameter of the constructor
     * @return the names of the attributes
     */
    private static List<String> heldNames(Map<String, Boolean> written,
                                          PythonFacts.Param parameter) {
        List<String> held = new ArrayList<>();
        for (Map.Entry<String, Boolean> entry : written.entrySet()) {
            if (entry.getValue()) {
                held.add(entry.getKey());
            }
        }
        if (!written.containsKey(parameter.name())) {
            // The constructor says nothing about the attribute that carries
            // the name of the parameter: the parameter is then the only clue
            // about it.
            held.add(parameter.name());
        }
        return held;
    }

    /**
     * The type of the object that the constructor builds for a parameter.
     *
     * <p>A constructor may build an object of the project and give it to a
     * parameter: "if policy is None: policy = DefaultCookiePolicy()" gives
     * the parameter "policy" an object of the class "DefaultCookiePolicy" when
     * the caller gives none. The source names no other type for the parameter,
     * and the object that the constructor builds is the only one of the
     * project that it names.
     *
     * <p>Two constructions that disagree say nothing about the type, and a
     * name that no class of the project carries says nothing either.
     *
     * @param constructor the constructor of the class
     * @param parameter   the parameter of the constructor
     * @param module      the module that declares the class
     * @param resolver    the resolver of the project
     * @return the type of the object, or null when the source names none
     */
    private static TypeNode builtType(PythonFacts.Callable constructor,
                                      PythonFacts.Param parameter,
                                      PythonResolver.Module module,
                                      PythonResolver resolver) {
        String built = null;
        for (PythonFacts.Var variable : constructor.vars()) {
            if (!variable.name().equals(parameter.name())) {
                continue;
            }
            String name = variable.constructed();
            if (name == null || name.isBlank()) {
                continue;
            }
            if (built != null && !built.equals(name)) {
                // Two constructions that disagree say nothing about the type.
                return null;
            }
            built = name;
        }
        if (built == null) {
            return null;
        }
        return resolver.resolveBuiltClass(built, module);
    }

    /**
     * Whether the value that the attribute is given may be the parameter.
     *
     * @param constructor the constructor of the class
     * @param parameter   the parameter of the constructor
     * @param values      the names that the value may be one of
     * @return whether the value may be the parameter
     */
    private static boolean gives(PythonFacts.Callable constructor,
                                 PythonFacts.Param parameter,
                                 List<String> values) {
        boolean found = false;
        for (String value : values) {
            if (value.equals(parameter.name())) {
                found = true;
                break;
            }
        }
        if (!found) {
            return false;
        }
        for (String value : values) {
            if (value.equals(parameter.name())) {
                continue;
            }
            if (parameterNamed(constructor, value) != null) {
                // The value may be another parameter as well: nothing says
                // which one of them the attribute holds.
                return false;
            }
        }
        return true;
    }

    /**
     * The parameter of the constructor that carries that name.
     *
     * @param constructor the constructor of the class
     * @param name        the name of the parameter
     * @return the parameter, or null when the constructor takes none of
     *         that name
     */
    private static PythonFacts.Param parameterNamed(PythonFacts.Callable constructor,
                                                    String name) {
        for (PythonFacts.Param parameter : constructor.params()) {
            if (name.equals(parameter.name())) {
                return parameter;
            }
        }
        return null;
    }

    /** The types, the accesses and the calls of the members. */
    private void linkMembers(List<Sourced> sourced,
                             Map<String, PackageNode> packages,
                             Map<String, PythonResolver.Module> modules,
                             List<PythonResolver.MethodContext> contexts,
                             PythonModelBuilder builder,
                             PythonResolver resolver,
                             Map<String, Integer> copiedMembers) {
        // The classes that rely on an ancestor the model does not hold are
        // known before the bodies are read: the members of such an ancestor
        // are not part of the model, and their absence from it is not a gap.
        markUnheldAncestors(contexts, resolver);
        // The classes that a decorator gives attributes to are known before
        // the bodies are read as well.
        markDynamicClasses(contexts, resolver);
        // The classes that are put together at run time are known before
        // the bodies are read as well: a class that a body builds at run
        // time has, at run time, the members of the classes it is put
        // together with.
        linkRuntimeClasses(sourced, contexts, resolver);
        // The classes that a decorator puts together at run time are known
        // before the bodies are read as well: a decorator may copy the
        // members of a class onto the class it decorates, and the body of a
        // member that is copied reaches the members of that class.
        linkCopiedClasses(sourced, packages, copiedMembers, resolver);
        // The signature of every member is linked first. A body may read
        // what a function that is written further down returns, so the
        // return types of the whole project have to be known before the
        // first body is read.
        for (PythonResolver.MethodContext context : contexts) {
            PythonFacts.Callable callable = context.callable();
            if (callable == null) {
                continue;
            }
            linkTypes(context, callable, builder, resolver);
        }
        // The calls come next: a call site says what the parameter it fills
        // holds, and the body of the callee needs to know that.
        Map<String, Map<Integer, Set<String>>> given = new LinkedHashMap<>();
        List<GivenSite> sites = new ArrayList<>();
        for (PythonResolver.MethodContext context : contexts) {
            PythonFacts.Callable callable = context.callable();
            if (callable == null) {
                continue;
            }
            linkCalls(context, callable, builder, resolver, given, sites);
        }
        applyGivenTypes(contexts, given, resolver);
        // A parameter may hold what another parameter holds: the call site
        // of the second one gives it what the first one holds, and the
        // first one knows it only once the types of the call sites are
        // applied. The types are gathered and applied again until they do
        // not grow.
        for (int round = 0; round < 4; round++) {
            int before = givenSize(given);
            for (GivenSite site : sites) {
                recordGivenTypes(site.context(), site.call(), site.target(),
                        resolver, given, null);
            }
            if (givenSize(given) == before) {
                break;
            }
            applyGivenTypes(contexts, given, resolver);
        }
        // The attributes that the members of a class give to their
        // parameters. The types of the parameters are known now, and an
        // attribute has to know its type before the bodies are read: a
        // write that reaches through the attribute lands on the type that
        // the attribute holds.
        linkHeldAttributes(sourced, packages, modules, contexts, builder, resolver);
        for (PythonResolver.MethodContext context : contexts) {
            PythonFacts.Callable callable = context.callable();
            if (callable == null) {
                continue;
            }
            linkCallChains(context, callable);
        }
        // The attributes that the members read and write. The writes come
        // first: an attribute that the project writes on an object belongs
        // to the type of that object, and the read of it is looked up after
        // the write has created it.
        linkAccesses(contexts, builder, resolver);
    }

    /**
     * The attributes that the members of a class give to their parameters.
     *
     * <p>A member that writes a parameter to an attribute of the receiver
     * gives the attribute what the parameter holds: "self.parent = parent"
     * says that the attribute "parent" holds what the parameter holds, and
     * the type of the attribute is the type of the parameter.
     *
     * <p>The constructor is only one of the members of a class, and a member
     * that is not the constructor says as much about the attributes of the
     * class as the constructor does. The type of the parameter may be the
     * one that the call sites give it, and the attribute then holds that
     * type.
     *
     * <p>Two members that give the same attribute different types say
     * nothing about it: nothing says which one of them the attribute
     * holds, and a wrong type is worse than no type.
     *
     * @param sourced  the modules of the project
     * @param packages the package of every module
     * @param modules  the modules of the project, by the file they live in
     * @param contexts the members of the project
     * @param builder  the builder the model is written with
     * @param resolver the resolver that knows the types of the project
     */
    private void linkHeldAttributes(List<Sourced> sourced,
                                    Map<String, PackageNode> packages,
                                    Map<String, PythonResolver.Module> modules,
                                    List<PythonResolver.MethodContext> contexts,
                                    PythonModelBuilder builder,
                                    PythonResolver resolver) {
        Map<String, PythonFacts.ClassDef> definitions = new LinkedHashMap<>();
        for (Sourced file : sourced) {
            PackageNode pkg = packages.get(file.file().path());
            PythonResolver.Module module = modules.get(file.file().path());
            String modulePath = modulePathOf(file);
            for (PythonFacts.ClassDef definition : file.file().classes()) {
                definitions.put(classFqn(pkg, definition, modulePath, resolver),
                        definition);
            }
        }
        // The types that the members of a class give to an attribute.
        Map<String, Map<String, Set<String>>> held = new LinkedHashMap<>();
        for (PythonResolver.MethodContext context : contexts) {
            PythonFacts.Callable callable = context.callable();
            TypeNode enclosing = context.enclosingType();
            if (callable == null || enclosing == null) {
                // The member is a function of a module: it holds no
                // attribute of a class.
                continue;
            }
            PythonFacts.ClassDef definition = definitions.get(enclosing.fqn());
            if (definition == null) {
                continue;
            }
            List<String> types = context.method().parameterTypes();
            List<PythonFacts.Param> params = callable.params();
            for (int index = 0; index < params.size() && index < types.size(); index++) {
                String text = types.get(index);
                if (text == null || text.isBlank()) {
                    // Nothing says what the parameter holds.
                    continue;
                }
                TypeNode parameterType = builder.typeByFqn(text);
                if (parameterType == null) {
                    parameterType = resolver.resolveProjectType(text, context);
                }
                if (parameterType == null || parameterType == enclosing) {
                    // The parameter holds an object of the standard
                    // library, or an object of the class itself: neither
                    // says what the attribute of the class holds.
                    continue;
                }
                for (Map.Entry<String, Boolean> entry : attributesHeld(definition,
                        callable, params.get(index)).entrySet()) {
                    if (!Boolean.TRUE.equals(entry.getValue())) {
                        // The member gives the attribute something else.
                        continue;
                    }
                    held.computeIfAbsent(enclosing.fqn(),
                                    k -> new LinkedHashMap<>())
                            .computeIfAbsent(entry.getKey(),
                                    k -> new LinkedHashSet<>())
                            .add(parameterType.fqn());
                }
            }
        }
        for (Map.Entry<String, Map<String, Set<String>>> entry : held.entrySet()) {
            TypeNode enclosing = builder.typeByFqn(entry.getKey());
            if (enclosing == null) {
                continue;
            }
            for (Map.Entry<String, Set<String>> attribute : entry.getValue().entrySet()) {
                if (attribute.getValue().size() != 1) {
                    // The members of the class disagree about the
                    // attribute, and nothing says which one of them it
                    // holds.
                    continue;
                }
                String name = attribute.getKey();
                StructuralNode field = resolver.findField(enclosing, name);
                if (field == null || field.typeFqn() != null) {
                    // The attribute already knows its type, and the
                    // declaration is worth more than the guess of a
                    // member.
                    continue;
                }
                TypeNode attributeType = builder.typeByFqn(
                        attribute.getValue().iterator().next());
                if (attributeType == null) {
                    continue;
                }
                field.setTypeFqn(attributeType.fqn());
                resolver.setFieldType(enclosing, name, attributeType);
                builder.countReference(ReferenceKind.TYPE, true);
                builder.recordReference(enclosing, attributeType);
            }
        }
    }

    /**
     * The place a name is written in: the body of a member of the project
     * or the body of a module.
     *
     * @param file    the file the name is written in
     * @param context the member the name stands in, null when the name is
     *                written in the body of the module
     * @param globals the variables of the module, null when the name is
     *                written in the body of a member
     */
    private record RuntimeScope(String file,
                                PythonResolver.MethodContext context,
                                List<PythonFacts.Global> globals) {
    }

    /** A call of the project, with the place it stands in. */
    private record RuntimeCall(RuntimeScope scope, PythonFacts.Call call) {
    }

    /**
     * The bases of a class that is built at run time.
     *
     * <p>The bases are a tuple, and the class that is built has all of
     * them. The tuple may be put together in several ways: a member that is
     * called with several values gives its parameter several ones, and each
     * of them is a way the bases may be put together. The classes of two
     * ways are not put together with each other: they are the bases of
     * two classes that are built one after the other.
     *
     * @param classes the classes of the tuple, one after the other
     */
    private record RuntimeBases(List<TypeNode> classes) {
    }

    /**
     * The classes that rely on an ancestor the model does not hold.
     *
     * <p>A class may call a method of its ancestor: "super().init(...)"
     * calls the method of the base class. When the base class is one the
     * model holds, the call reaches it. When the source names no base class
     * at all, or when the base classes it names declare no method of that
     * name, the call reaches an ancestor that the model does not hold: the
     * class is a mixin that is put together with another class at run time,
     * and the members of that class are the ones the call reaches.
     *
     * <p>The members of an ancestor the model does not hold are not part of
     * the model, and their absence from it is not a gap in it.
     *
     * @param contexts the members of the project
     * @param resolver the resolver that holds the classes
     */

    /**
     * The classes that are put together at run time.
     *
     * <p>A body may build a class at run time: "type(name, bases, ns)" and
     * "types.new_class(name, bases)" build one. The bases of that class are
     * put together at run time, and every one of them has, at run time, the
     * members of the other ones.
     *
     * <p>A test of the standard library is often written as a mixin: a class
     * that holds the tests and names no base class at all. The mixin is put
     * together with the class of the tests at run time, and the member it
     * calls is the one of that class.
     *
     * @param contexts the members of the project
     * @param resolver the resolver that holds the classes
     */
    /**
     * Records that a member copies the members of a parameter.
     *
     * <p>A decorator may copy the members of a class onto the class it
     * decorates: the body writes the members of the class the parameter
     * names onto the object the decorator is given. The frontend has to
     * know it to find the members behind the names the bodies call.
     *
     * @param method        the member in the model
     * @param callable      the facts of the member
     * @param copiedMembers the members that copy, by their qualified name
     */
    private static void recordCopiedMembers(BehaviouralNode method,
                                            PythonFacts.Callable callable,
                                            Map<String, Integer> copiedMembers) {
        if (method == null || callable.copiesMembers() == null) {
            return;
        }
        copiedMembers.put(method.fqn(), callable.copiesMembers());
    }

    /**
     * The classes that a decorator puts together at run time.
     *
     * <p>A decorator may copy the members of a class onto the class it
     * decorates: "add_configure_tests(StandardOptionsTests)" writes the
     * members of the class it names onto the class it decorates. The class
     * that is decorated holds those members at run time, and the body of a
     * member that is copied runs on the class that is decorated: the
     * member it calls is the one of that class.
     *
     * <p>The two classes are put together with each other, and the
     * ancestors of the copied class with them as well: the body of an
     * ancestor of the copied class reaches the members of the class that
     * is decorated.
     *
     * @param sourced       the modules of the project
     * @param packages      the package every module belongs to
     * @param copiedMembers the members that copy, by their qualified name
     * @param resolver      the resolver that holds the classes
     */
    private void linkCopiedClasses(List<Sourced> sourced,
                                   Map<String, PackageNode> packages,
                                   Map<String, Integer> copiedMembers,
                                   PythonResolver resolver) {
        if (copiedMembers.isEmpty()) {
            return;
        }
        for (Sourced file : sourced) {
            PackageNode pkg = packages.get(file.file().path());
            String modulePath = modulePathOf(file);
            PythonResolver.Module module =
                    resolver.moduleByFile(file.file().path());
            for (PythonFacts.ClassDef definition : file.file().classes()) {
                if (definition.decorators().isEmpty()) {
                    continue;
                }
                TypeNode type = resolver.typeByFqn(
                        classFqn(pkg, definition, modulePath, resolver));
                if (type == null) {
                    continue;
                }
                for (PythonFacts.Decorator decorator : definition.decorators()) {
                    linkCopiedClass(decorator, type, module, resolver,
                            copiedMembers);
                }
            }
        }
    }

    /**
     * Puts the class that a decorator names together with the class the
     * decorator decorates.
     *
     * @param decorator     the decorator, as the facts hold it
     * @param type          the class the decorator decorates
     * @param module        the module the class lives in
     * @param resolver      the resolver that holds the classes
     * @param copiedMembers the members that copy, by their qualified name
     */
    private void linkCopiedClass(PythonFacts.Decorator decorator,
                                 TypeNode type,
                                 PythonResolver.Module module,
                                 PythonResolver resolver,
                                 Map<String, Integer> copiedMembers) {
        BehaviouralNode function = resolver.decoratorFunction(module,
                decorator.name(), decorator.arguments().size());
        if (function == null) {
            // The decorator is a function of another project, or of the
            // language: the members it copies are not part of the model.
            return;
        }
        Integer index = copiedMembers.get(function.fqn());
        if (index == null || index >= decorator.arguments().size()) {
            // The decorator copies no member, or it copies the members of
            // a parameter that the call site does not fill.
            return;
        }
        TypeNode copied = resolver.resolveBaseType(
                decorator.arguments().get(index), module);
        if (copied == null || copied == type) {
            return;
        }
        resolver.addRuntimeSibling(copied.fqn(), type.fqn());
        resolver.addRuntimeSibling(type.fqn(), copied.fqn());
    }

    private void linkRuntimeClasses(List<Sourced> sourced,
                                    List<PythonResolver.MethodContext> contexts,
                                    PythonResolver resolver) {
        // The calls are held by the name of the member they reach, so that
        // the call sites of a member are found without looking at every
        // call of the project.
        Map<String, List<RuntimeCall>> byName = new LinkedHashMap<>();
        for (Sourced file : sourced) {
            RuntimeScope scope = new RuntimeScope(file.file().path(), null,
                    globalsOf(file));
            for (PythonFacts.Call call : file.file().calls()) {
                String name = call.name();
                if (name == null || name.isBlank()) {
                    continue;
                }
                byName.computeIfAbsent(name, k -> new ArrayList<>())
                        .add(new RuntimeCall(scope, call));
            }
        }
        for (PythonResolver.MethodContext context : contexts) {
            PythonFacts.Callable callable = context.callable();
            if (callable == null || context.method() == null) {
                continue;
            }
            RuntimeScope scope = new RuntimeScope(context.method().sourceFile(),
                    context, null);
            for (PythonFacts.Call call : callable.calls()) {
                String name = call.name();
                if (name == null || name.isBlank()) {
                    continue;
                }
                byName.computeIfAbsent(name, k -> new ArrayList<>())
                        .add(new RuntimeCall(scope, call));
            }
        }
        for (List<RuntimeCall> sites : byName.values()) {
            for (RuntimeCall site : sites) {
                if (!isClassCreation(site.call())) {
                    continue;
                }
                List<String> arguments = site.call().arguments();
                if (arguments.size() < 2) {
                    continue;
                }
                List<RuntimeBases> ways = runtimeBases(arguments.get(1),
                        site.scope(), byName, resolver, new LinkedHashSet<>(), 0);
                Set<String> attributes = runtimeAttributes(site, byName, resolver);
                for (RuntimeBases way : ways) {
                    List<TypeNode> bases = way.classes();
                    for (TypeNode base : bases) {
                        // The class that is built at run time holds the
                        // attributes that the call sites name, and the
                        // classes it is built from reach them.
                        resolver.addRuntimeAttributes(base.fqn(), attributes);
                    }
                    for (int i = 0; i < bases.size(); i++) {
                        for (int j = i + 1; j < bases.size(); j++) {
                            resolver.addRuntimeSibling(bases.get(i).fqn(),
                                    bases.get(j).fqn());
                            resolver.addRuntimeSibling(bases.get(j).fqn(),
                                    bases.get(i).fqn());
                        }
                    }
                }
            }
        }
    }

    /**
     * The variables of the body of a module.
     *
     * @param file the module
     * @return the variables, by name, never null
     */
    private static List<PythonFacts.Global> globalsOf(Sourced file) {
        return file.file().globals();
    }

    /**
     * Whether a call builds a class at run time.
     *
     * <p>The builtin "type" builds a class when it is given three
     * arguments: "type(name, bases, namespace)". The function
     * "types.new_class" builds one when it is given a name and the bases.
     *
     * @param call the call
     * @return whether the call builds a class
     */
    private static boolean isClassCreation(PythonFacts.Call call) {
        String name = call.name();
        if (name == null) {
            return false;
        }
        String owner = call.owner();
        boolean plain = owner == null || owner.isBlank();
        if ("type".equals(name) && plain && call.args() == 3) {
            return true;
        }
        if ("new_class".equals(name) && call.args() >= 2
                && (plain || "types".equals(owner))) {
            return true;
        }
        return false;
    }

    /**
     * The names of the attributes that the class a body builds at run time
     * holds.
     *
     * <p>A body may give the class it builds attributes: "setattr(cls, name,
     * value)" does that. The names of the attributes are the names of the
     * keyword arguments that reach the body: "factory(cls, __import__=f)"
     * gives the class the attribute "__import__". The keyword arguments
     * reach the body through the dictionary of keyword arguments that the
     * parameter of the body takes, and the call sites of the member say
     * what that dictionary holds.
     *
     * @param site     the call that builds the class
     * @param calls    the calls of the project, by the name of the member
     *                 they reach
     * @param resolver the resolver that holds the members
     * @return the names of the attributes, never null
     */
    private Set<String> runtimeAttributes(RuntimeCall site,
                                          Map<String, List<RuntimeCall>> calls,
                                          PythonResolver resolver) {
        Set<String> out = new LinkedHashSet<>();
        RuntimeScope scope = site.scope();
        if (scope.context() == null || scope.context().callable() == null) {
            // The class is built in the body of a module, and a module has
            // no parameter that holds a dictionary of keyword arguments.
            return out;
        }
        PythonFacts.Callable callable = scope.context().callable();
        if (keywordDictionary(callable) == null) {
            // The body takes no dictionary of keyword arguments: the call
            // sites name no attribute of the class it builds.
            return out;
        }
        if (!givesAttributes(callable)) {
            // The body gives no attribute to the class it builds.
            return out;
        }
        keywordNames(scope.context(), calls, resolver, out,
                new LinkedHashSet<>(), 0);
        return out;
    }

    /**
     * Whether a body gives attributes to the class it builds at run time.
     *
     * <p>The body sets an attribute with "setattr(cls, name, value)", and
     * the class it builds is the one that the variable of that call holds.
     *
     * @param callable the member
     * @return whether the member gives attributes to the class it builds
     */
    private static boolean givesAttributes(PythonFacts.Callable callable) {
        for (PythonFacts.Call call : callable.calls()) {
            if (!"setattr".equals(call.name()) || call.owner() != null) {
                continue;
            }
            List<String> arguments = call.arguments();
            if (arguments.isEmpty()) {
                continue;
            }
            String target = arguments.get(0).trim();
            if (!target.matches("[A-Za-z_][A-Za-z0-9_]*")) {
                continue;
            }
            if (buildsClass(variableValue(callable, target))) {
                return true;
            }
        }
        return false;
    }

    /**
     * The value that a body writes a name down with.
     *
     * @param callable the member
     * @param name     the name of the variable
     * @return the value, or null when the body writes the name down with
     *         no value
     */
    private static String variableValue(PythonFacts.Callable callable,
                                        String name) {
        for (PythonFacts.Var variable : callable.vars()) {
            if (name.equals(variable.name())) {
                return variable.value();
            }
        }
        return null;
    }

    /**
     * Whether a value builds a class at run time.
     *
     * <p>The builtin "type" builds a class when it is given three
     * arguments, and the function "types.new_class" builds one when it is
     * given a name and the bases.
     *
     * @param value the value, as it was written
     * @return whether the value builds a class
     */
    private static boolean buildsClass(String value) {
        if (value == null) {
            return false;
        }
        String text = value.trim();
        int paren = text.indexOf('(');
        if (paren < 0) {
            return false;
        }
        String head = text.substring(0, paren).trim();
        return "type".equals(head) || "new_class".equals(head)
                || "types.new_class".equals(head);
    }

    /**
     * The parameter of a member that takes a dictionary of keyword
     * arguments.
     *
     * @param callable the member
     * @return the parameter, or null when the member takes none
     */
    private static PythonFacts.Param keywordDictionary(
            PythonFacts.Callable callable) {
        for (PythonFacts.Param parameter : callable.params()) {
            if (parameter.keywordDictionary()) {
                return parameter;
            }
        }
        return null;
    }

    /**
     * The names of the keyword arguments that reach a member.
     *
     * <p>A member that takes a dictionary of keyword arguments holds every
     * key that the call sites name: "def build(cls, **options)" holds the
     * keys of the "options" of every call site. A call site that names a
     * keyword argument gives the key to the member, unless the member
     * takes a parameter of that name. A call site that unpacks a dictionary
     * passes every key of it: "build(cls, **options)" passes the keys of
     * the "options" of the member it stands in, and the call sites of that
     * member say what they are.
     *
     * @param context  the member the dictionary belongs to
     * @param calls    the calls of the project, by the name of the member
     *                 they reach
     * @param resolver the resolver that holds the members
     * @param out      the names that were found
     * @param visiting the members that are already on the way
     * @param depth    how deep the walk is
     */
    private void keywordNames(PythonResolver.MethodContext context,
                              Map<String, List<RuntimeCall>> calls,
                              PythonResolver resolver,
                              Set<String> out,
                              Set<String> visiting,
                              int depth) {
        if (context == null || context.callable() == null
                || context.method() == null || depth > 6) {
            return;
        }
        BehaviouralNode member = context.method();
        if (!visiting.add(member.fqn())) {
            // The member reaches itself: the walk ends here.
            return;
        }
        Set<String> named = new LinkedHashSet<>();
        for (PythonFacts.Param parameter : context.callable().params()) {
            if (!parameter.keywordDictionary()
                    && !parameter.positionalList()) {
                named.add(parameter.name());
            }
        }
        String receiver = context.callable().receiver();
        if (receiver != null && !receiver.isBlank()) {
            // The first parameter of a function of a module is the receiver
            // of its body when it names it "self" or "cls", and the
            // signature holds no parameter of that name.
            named.add(receiver);
        }
        for (RuntimeCall site : calls.getOrDefault(member.simpleName(),
                List.of())) {
            BehaviouralNode callee = calleeOf(site, resolver);
            if (callee == null || !callee.fqn().equals(member.fqn())) {
                continue;
            }
            for (String keyword : site.call().keywords()) {
                if (!named.contains(keyword)) {
                    // The call site names the keyword and the member takes
                    // no parameter of that name: the keyword reaches the
                    // dictionary of keyword arguments.
                    out.add(keyword);
                }
            }
            for (String unpacked : site.call().unpacked()) {
                PythonResolver.MethodContext caller = site.scope().context();
                if (caller == null || caller.callable() == null) {
                    continue;
                }
                PythonFacts.Param dictionary =
                        keywordDictionary(caller.callable());
                if (dictionary == null
                        || !dictionary.name().equals(unpacked)) {
                    // The call unpacks a dictionary that the member does
                    // not hold: the keys of it are not known.
                    continue;
                }
                keywordNames(caller, calls, resolver, out, visiting,
                        depth + 1);
            }
        }
    }

    /**
     * The ways the classes that an expression names as the bases of a
     * class may be put together.
     *
     * <p>The bases are written as a tuple: "(Mixin, TestCase)". The tuple
     * may be put together out of several ones: "(Mixin,) + (TestCase,)". A
     * name of the tuple may hold it: "bases = (Mixin, TestCase)". Each
     * part of the tuple may be put together in several ways, and every way
     * of every part is a way the whole is put together.
     *
     * @param expression the expression, as it was written
     * @param scope      the place the expression stands in
     * @param calls      the calls of the project, by the name of the member
     *                   they reach
     * @param resolver   the resolver that holds the classes
     * @param visiting   the members that are already on the way
     * @param depth      how deep the walk is
     * @return the ways the bases may be put together, never null
     */
    private List<RuntimeBases> runtimeBases(String expression,
                                            RuntimeScope scope,
                                            Map<String, List<RuntimeCall>> calls,
                                            PythonResolver resolver,
                                            Set<String> visiting,
                                            int depth) {
        if (expression == null || expression.isBlank() || depth > 6) {
            return List.of();
        }
        String text = expression.trim();
        List<String> parts = splitTopLevel(text, '+');
        if (parts.size() > 1) {
            // The tuple is put together out of several ones.
            List<List<RuntimeBases>> ways = new ArrayList<>();
            for (String part : parts) {
                ways.add(runtimeBases(part, scope, calls, resolver,
                        visiting, depth + 1));
            }
            return combine(ways);
        }
        List<String> elements = tupleElements(text);
        if (elements != null) {
            List<List<RuntimeBases>> ways = new ArrayList<>();
            for (String element : elements) {
                ways.add(runtimeBases(element, scope, calls, resolver,
                        visiting, depth + 1));
            }
            return combine(ways);
        }
        return runtimeBase(text, scope, calls, resolver, visiting, depth);
    }

    /**
     * The ways the parts of a tuple of bases may be put together.
     *
     * <p>The parts stand one after the other in the tuple, and every way
     * of every part is a way the whole is put together. A part that names
     * no class is left out: the classes of the other parts stand one after
     * the other all the same.
     *
     * @param parts the ways of every part, one after the other
     * @return the ways the whole may be put together, never null
     */
    private static List<RuntimeBases> combine(
            List<List<RuntimeBases>> parts) {
        List<RuntimeBases> out = new ArrayList<>();
        out.add(new RuntimeBases(List.of()));
        for (List<RuntimeBases> part : parts) {
            if (part.isEmpty()) {
                // The part names no class: the tuple holds nothing for it.
                continue;
            }
            List<RuntimeBases> next = new ArrayList<>();
            for (RuntimeBases prefix : out) {
                for (RuntimeBases way : part) {
                    List<TypeNode> classes =
                            new ArrayList<>(prefix.classes());
                    classes.addAll(way.classes());
                    next.add(new RuntimeBases(classes));
                }
            }
            out = next;
        }
        return out;
    }

    /**
     * The ways the classes that a name names as the bases of a class may
     * be put together.
     *
     * <p>The name may be a variable of the body, and the variable holds the
     * tuple of the bases. It may be a parameter of the member, and the
     * parameter holds the tuple of the bases when the call site gives one,
     * or when the parameter has a default that says so. It may be the name
     * of a class of the project.
     *
     * <p>The body may write a name down more than once, and each of the
     * values it writes down is a value the name may hold: the body of the
     * helper that builds the class of the tests writes "base =
     * unittest.TestCase" down, and that is the base the helper gives to
     * the class it builds.
     *
     * @param name      the name, as it was written
     * @param scope     the place the name stands in
     * @param calls     the calls of the project, by the name of the member
     *                  they reach
     * @param resolver  the resolver that holds the classes
     * @param visiting  the members that are already on the way
     * @param depth     how deep the walk is
     * @return the ways the bases may be put together, never null
     */
    private List<RuntimeBases> runtimeBase(String name,
                                           RuntimeScope scope,
                                           Map<String, List<RuntimeCall>> calls,
                                           PythonResolver resolver,
                                           Set<String> visiting,
                                           int depth) {
        if (!isPlainName(name)) {
            // The expression is not a name, and the model holds no name
            // for it.
            return List.of();
        }
        List<RuntimeBases> written = writtenValues(name, scope, calls,
                resolver, visiting, depth);
        if (!written.isEmpty()) {
            // The body writes the name down, and the values it writes down
            // are what the name may hold.
            return written;
        }
        if (scope.context() != null) {
            PythonFacts.Param parameter =
                    parameterNamed(scope.context().callable(), name);
            if (parameter != null) {
                if (parameter.defaultValue() != null
                        && !parameter.defaultValue().isBlank()) {
                    return runtimeBases(parameter.defaultValue(), scope, calls,
                            resolver, visiting, depth + 1);
                }
                // The call sites of the member say what the parameter holds.
                return parameterValues(scope, name, calls, resolver, visiting,
                        depth, parameterIndex(scope.context().callable(),
                                name));
            }
            String receiver = scope.context().callable().receiver();
            if (name.equals(receiver) && scope.context().enclosingType() == null) {
                // The first parameter of a function of a module is the
                // receiver of the body when the function names it "self"
                // or "cls": "def specialize_class(cls, ...)" holds the
                // class it is given in the parameter "cls". The member
                // holds no parameter of that name, and the call sites say
                // what the name holds.
                return parameterValues(scope, name, calls, resolver, visiting,
                        depth, 0);
            }
        }
        PythonResolver.Module module = resolver.moduleByFile(scope.file());
        TypeNode type = module == null
                ? null
                : resolver.resolveBaseType(name, module);
        return type == null
                ? List.of()
                : List.of(new RuntimeBases(List.of(type)));
    }

    /**
     * The ways the values that the body writes a name down may be put
     * together.
     *
     * <p>The body may write a name down more than once, and each of the
     * values it writes down is a value the name may hold: the body of the
     * helper that builds the class of the tests writes the class of the
     * tests down, and the base of the class it builds is that class. The
     * values are the ways the bases may be put together, and the ones that
     * name no class say nothing.
     *
     * @param name      the name, as it was written
     * @param scope     the place the name stands in
     * @param calls     the calls of the project, by the name of the member
     *                  they reach
     * @param resolver  the resolver that holds the classes
     * @param visiting  the members that are already on the way
     * @param depth     how deep the walk is
     * @return the ways the values may be put together, never null
     */
    private List<RuntimeBases> writtenValues(
            String name,
            RuntimeScope scope,
            Map<String, List<RuntimeCall>> calls,
            PythonResolver resolver,
            Set<String> visiting,
            int depth) {
        List<RuntimeBases> out = new ArrayList<>();
        if (scope.context() != null) {
            for (PythonFacts.Var variable : scope.context().callable().vars()) {
                if (name.equals(variable.name()) && variable.value() != null
                        && !variable.value().isBlank()) {
                    out.addAll(runtimeBases(variable.value(), scope, calls,
                            resolver, visiting, depth + 1));
                }
            }
            return out;
        }
        if (scope.globals() != null) {
            for (PythonFacts.Global global : scope.globals()) {
                if (name.equals(global.name()) && global.value() != null
                        && !global.value().isBlank()) {
                    out.addAll(runtimeBases(global.value(), scope, calls,
                            resolver, visiting, depth + 1));
                }
            }
        }
        return out;
    }

    /**
     * The ways the call sites of a member give the parameter of it.
     *
     * <p>A parameter of a member holds what the call sites give it: a
     * helper that builds a class with the class it is given holds that
     * class, and the classes that are put together with it at run time are
     * the ones the call sites name. Every call site gives the parameter
     * its own value, and each of them is a way the bases may be put
     * together.
     *
     * @param scope    the member the parameter belongs to
     * @param name     the name of the parameter
     * @param calls    the calls of the project, by the name of the member
     *                 they reach
     * @param resolver the resolver that holds the classes
     * @param visiting the members that are already on the way
     * @param depth    how deep the walk is
     * @return the ways the bases may be put together, never null
     */
    private List<RuntimeBases> parameterValues(
            RuntimeScope scope,
            String name,
            Map<String, List<RuntimeCall>> calls,
            PythonResolver resolver,
            Set<String> visiting,
            int depth,
            int index) {
        List<RuntimeBases> out = new ArrayList<>();
        if (scope.context() == null || scope.context().method() == null) {
            return out;
        }
        BehaviouralNode member = scope.context().method();
        if (index < 0) {
            return out;
        }
        if (!visiting.add(member.fqn() + "#" + index)) {
            // The member calls itself: the walk ends here.
            return out;
        }
        for (RuntimeCall site : calls.getOrDefault(member.simpleName(),
                List.of())) {
            BehaviouralNode callee = calleeOf(site, resolver);
            if (callee == null || !callee.fqn().equals(member.fqn())) {
                continue;
            }
            List<String> arguments = site.call().arguments();
            if (index >= arguments.size()) {
                // The call site gives the parameter nothing: the parameter
                // holds the value of its default.
                continue;
            }
            out.addAll(runtimeBases(arguments.get(index), site.scope(), calls,
                    resolver, visiting, depth + 1));
        }
        return out;
    }

    /**
     * The member that a call reaches.
     *
     * @param site     the call and the place it stands in
     * @param resolver the resolver that holds the members
     * @return the member the call reaches, or null when it reaches none
     */
    private static BehaviouralNode calleeOf(RuntimeCall site,
                                            PythonResolver resolver) {
        if (site.scope().context() != null) {
            return resolver.calleeOf(site.scope().context(), site.call());
        }
        return resolver.calleeOfModule(site.scope().file(), site.call());
    }

    /**
     * The place of a parameter in the signature of a member.
     *
     * @param callable the member
     * @param name     the name of the parameter
     * @return the place of the parameter, or -1 when the member has no
     *         parameter of that name
     */
    private static int parameterIndex(PythonFacts.Callable callable,
                                      String name) {
        if (callable == null || name == null) {
            return -1;
        }
        List<PythonFacts.Param> params = callable.params();
        for (int index = 0; index < params.size(); index++) {
            if (name.equals(params.get(index).name())) {
                return index;
            }
        }
        return -1;
    }

    /**
     * Splits an expression at the signs that are not inside a bracket.
     *
     * @param expression the expression
     * @param sign       the sign to split at
     * @return the parts of the expression, never null
     */
    private static List<String> splitTopLevel(String expression, char sign) {
        List<String> parts = new ArrayList<>();
        int depth = 0;
        char quote = 0;
        int start = 0;
        for (int index = 0; index < expression.length(); index++) {
            char current = expression.charAt(index);
            if (quote != 0) {
                if (current == quote) {
                    quote = 0;
                }
                continue;
            }
            if (current == '\'' || current == '"') {
                quote = current;
                continue;
            }
            if (current == '(' || current == '[' || current == '{') {
                depth++;
            } else if (current == ')' || current == ']' || current == '}') {
                depth--;
            } else if (current == sign && depth == 0) {
                parts.add(expression.substring(start, index));
                start = index + 1;
            }
        }
        parts.add(expression.substring(start));
        return parts;
    }

    /**
     * The elements of a tuple, when the expression is one.
     *
     * @param expression the expression
     * @return the elements of the tuple, or null when the expression is not
     *         a tuple
     */
    private static List<String> tupleElements(String expression) {
        String text = expression.trim();
        if (!text.startsWith("(") || !text.endsWith(")")) {
            return null;
        }
        String inner = text.substring(1, text.length() - 1).trim();
        if (inner.isEmpty()) {
            return List.of();
        }
        if (inner.startsWith("(") && inner.endsWith(")")) {
            // The tuple is written in brackets: "((Mixin, TestCase),)".
            return tupleElements(inner);
        }
        List<String> out = new ArrayList<>();
        for (String part : splitTopLevel(inner, ',')) {
            String element = part.trim();
            if (!element.isEmpty()) {
                out.add(element);
            }
        }
        return out;
    }

    /**
     * Whether an expression is the name of something.
     *
     * @param expression the expression
     * @return whether the expression is a name
     */
    private static boolean isPlainName(String expression) {
        return expression != null
                && expression.matches("[A-Za-z_][A-Za-z0-9_]*"
                        + "(\\.[A-Za-z_][A-Za-z0-9_]*)*");
    }

    private void markUnheldAncestors(List<PythonResolver.MethodContext> contexts,
                                     PythonResolver resolver) {
        for (PythonResolver.MethodContext context : contexts) {
            PythonFacts.Callable callable = context.callable();
            if (callable == null) {
                continue;
            }
            TypeNode owner = context.method().owner();
            if (owner == null) {
                continue;
            }
            for (PythonFacts.Call call : callable.calls()) {
                if (!"super()".equals(call.owner())) {
                    continue;
                }
                String name = call.name();
                if (name == null || name.isBlank()
                        || PythonResolver.isBuiltinAttribute(name)) {
                    // The method is one of the language: "super().__init__()"
                    // calls the constructor that every class has.
                    continue;
                }
                if (!resolver.inheritsMember(owner, name)) {
                    resolver.markUnheldAncestor(owner);
                }
            }
        }
    }

    /**
     * The classes that a decorator gives attributes to at run time.
     *
     * <p>A decorator of the project may give the object attributes whose
     * names the source does not write down: "setattr(self, name, value)"
     * writes an attribute whose name is computed. The model holds no field
     * for such an attribute, and its absence from the model is not a gap in
     * it.
     *
     * @param contexts the members of the project
     * @param resolver the resolver that holds the classes
     */
    private void markDynamicClasses(List<PythonResolver.MethodContext> contexts,
                                    PythonResolver resolver) {
        Set<String> creators = new LinkedHashSet<>();
        for (PythonResolver.MethodContext context : contexts) {
            PythonFacts.Callable callable = context.callable();
            if (callable != null && callable.dynamicAttributes()) {
                creators.add(callable.name());
            }
        }
        if (creators.isEmpty()) {
            return;
        }
        for (PythonResolver.MethodContext context : contexts) {
            PythonFacts.Callable callable = context.callable();
            if (callable == null) {
                continue;
            }
            TypeNode owner = context.method().owner();
            if (owner == null) {
                continue;
            }
            for (String decorator : callable.decorators()) {
                if (creators.contains(decorator)) {
                    resolver.markDynamicAttributes(owner);
                }
            }
        }
    }

    /**
     * The parameter types the call sites agree on.
     *
     * <p>A parameter that carries no annotation is typed by the arguments
     * the call sites pass for it: a caller that hands over an object of a
     * type says what the parameter holds. The types of every call site are
     * gathered, and a parameter whose call sites disagree keeps no type -
     * nothing says which one of them it is, and a wrong type is worse than
     * no type.
     *
     * @param contexts the members of the project
     * @param given    the types the call sites give, by member and by the
     *                 number of the parameter
     */
    private void applyGivenTypes(List<PythonResolver.MethodContext> contexts,
                                 Map<String, Map<Integer, Set<String>>> given,
                                 PythonResolver resolver) {
        for (PythonResolver.MethodContext context : contexts) {
            Map<Integer, Set<String>> byIndex = given.get(context.method().fqn());
            if (byIndex == null) {
                continue;
            }
            List<String> types = new ArrayList<>(context.method().parameterTypes());
            List<PythonFacts.Param> params = context.callable().params();
            boolean changed = false;
            for (Map.Entry<Integer, Set<String>> entry : byIndex.entrySet()) {
                int index = entry.getKey();
                if (index >= types.size() || types.get(index) != null) {
                    // The declaration of the parameter says more than the
                    // call sites do.
                    continue;
                }
                Set<String> candidates = entry.getValue();
                if (candidates.size() != 1) {
                    // The call sites disagree: the parameter holds more than
                    // one type, and nothing says which one it is.
                    continue;
                }
                String fqn = candidates.iterator().next();
                types.set(index, fqn);
                changed = true;
                if (index < params.size()) {
                    // The body of the member sees the parameter as a
                    // variable of that type.
                    String name = params.get(index).name();
                    PythonFacts.Var variable = context.variables().get(name);
                    if (variable != null) {
                        context.variables().put(name, new PythonFacts.Var(
                                variable.name(), fqn, variable.value(),
                                variable.builtin(), variable.constructed(),
                                variable.module(), variable.line()));
                        // The type is a guess: a call site that says
                        // nothing about the type of the argument may
                        // hand another object, and the model does not
                        // know which one it is.
                        resolver.markGuessedParameter(
                                context.method().fqn(), name);
                    }
                }
            }
            if (changed) {
                context.method().setParameterTypes(types);
            }
        }
    }

    /**
     * The types that a member names in its signature and in its body.
     */
    private void linkTypes(PythonResolver.MethodContext context,
                           PythonFacts.Callable callable,
                           PythonModelBuilder builder,
                           PythonResolver resolver) {
        BehaviouralNode method = context.method();
        // The types of the parameters, as the source writes them. A type of
        // the project is named by its qualified name, so that the types of
        // the parameters of the whole project are written the same way and
        // the pairs of them can be compared.
        List<String> parameterTypes = new ArrayList<>();
        for (PythonFacts.Param parameter : callable.params()) {
            TypeNode target = resolver.resolveProjectType(parameter.type(), context);
            recordTypeReference(context, target, builder);
            recordAdditionalTypeReferences(context, parameter.type(), builder,
                    resolver);
            parameterTypes.add(target != null ? target.fqn() : parameter.type());
        }
        method.setParameterTypes(parameterTypes);
        TypeNode returned = resolver.resolveProjectType(callable.returns(), context);
        recordTypeReference(context, returned, builder);
        recordAdditionalTypeReferences(context, callable.returns(), builder,
                resolver);
        if (returned == null) {
            // The source does not annotate the return, and the value that
            // the body returns says what the call returns.
            returned = resolver.resolveReturnValue(callable.returnsValue(), context);
            if (returned != null) {
                recordTypeReference(context, returned, builder);
            }
        }
        if (returned != null) {
            // The type a function returns is a dependency of the member on
            // it, and the model keeps it as a fact of its own.
            context.method().setReturnTypeFqn(returned.fqn());
        }

        for (PythonFacts.Var variable : callable.vars()) {
            TypeNode target = resolver.resolveProjectType(variable.type(), context);
            recordTypeReference(context, target, builder);
            recordAdditionalTypeReferences(context, variable.type(), builder,
                    resolver);
        }
    }

    /**
     * Records the types that an annotation names besides the type it
     * describes.
     *
     * <p>An annotation may name several types: "Union[Order, Customer]" says
     * that the member holds an order or a customer, and the member depends
     * on both of them.
     *
     * @param context    the member the annotation stands in
     * @param annotation the annotation as it was written
     * @param builder    the builder of the model
     * @param resolver   the resolver of the project
     */
    private void recordAdditionalTypeReferences(PythonResolver.MethodContext context,
                                                String annotation,
                                                PythonModelBuilder builder,
                                                PythonResolver resolver) {
        for (TypeNode target : resolver.resolveAdditionalTypes(annotation, context)) {
            recordTypeReference(context, target, builder);
        }
    }

    /**
     * Records the types that an annotation names besides the type it
     * describes.
     *
     * <p>An annotation may name several types: "Union[Order, Customer]" says
     * that the attribute holds an order or a customer, and the class depends
     * on both of them.
     *
     * @param owner      the class that holds the attribute
     * @param annotation the annotation as it was written
     * @param pkg        the package the annotation stands in
     * @param module     the module the annotation stands in
     * @param builder    the builder of the model
     * @param resolver   the resolver of the project
     */
    private void recordAdditionalTypeReferences(TypeNode owner,
                                                String annotation,
                                                PackageNode pkg,
                                                PythonResolver.Module module,
                                                PythonModelBuilder builder,
                                                PythonResolver resolver) {
        for (TypeNode target : resolver.resolveAdditionalTypes(annotation, pkg,
                module, owner)) {
            if (target == owner) {
                // The class does not depend on itself.
                continue;
            }
            builder.countReference(ReferenceKind.TYPE, true);
            builder.recordReference(owner, target);
        }
    }

    private void recordTypeReference(PythonResolver.MethodContext context,
                                     TypeNode target,
                                     PythonModelBuilder builder) {
        if (target == null) {
            return;
        }
        BehaviouralNode method = context.method();
        builder.countReference(ReferenceKind.TYPE, true);
        if (target != method.owner()) {
            builder.recordReference(method, target);
            method.addReferencedType(target.fqn());
        }
    }

    /**
     * The attributes that a member reads and writes.
     */
    private void linkAccesses(List<PythonResolver.MethodContext> contexts,
                              PythonModelBuilder builder,
                              PythonResolver resolver) {
        // The writes come first. An attribute that the project writes on an
        // object belongs to the type of that object, and the read of it is
        // looked up after the write has created it.
        for (PythonResolver.MethodContext context : contexts) {
            PythonFacts.Callable callable = context.callable();
            if (callable == null) {
                continue;
            }
            for (PythonFacts.Access access : callable.writes()) {
                recordAccess(context, access, true, builder, resolver);
            }
        }
        for (PythonResolver.MethodContext context : contexts) {
            PythonFacts.Callable callable = context.callable();
            if (callable == null) {
                continue;
            }
            for (PythonFacts.Access access : callable.reads()) {
                recordAccess(context, access, false, builder, resolver);
            }
        }
    }

    private void recordAccess(PythonResolver.MethodContext context,
                              PythonFacts.Access access,
                              boolean write,
                              PythonModelBuilder builder,
                              PythonResolver resolver) {
        if (access.throughSuper()) {
            recordSuperAccess(context, access, builder, resolver);
            return;
        }
        String owner = access.owner();
        if (owner == null || owner.isBlank()) {
            // There is no owner to resolve: the attribute belongs to
            // something that the facts do not name.
            return;
        }
        String name = access.name();
        if (name == null || name.isBlank()) {
            // There is no name to look for.
            return;
        }
        // The receiver may name a module of the project: the import binds
        // the name to it, and the module wins over a class of the same
        // name. The members of a module are its global variables and its
        // classes, and the model holds both.
        PythonResolver.ModuleOwner moduleOwner = resolver.resolveModuleOwner(owner, context);
        if (moduleOwner != null && moduleOwner.type() == null) {
            if (recordModuleAccess(context, builder, resolver, moduleOwner, name)) {
                return;
            }
            if (resolver.bindsByImport(moduleOwner.file(), name)) {
                // The module binds the name by an import: the read reaches
                // what the import binds - a module, a class, a name of the
                // standard library, a compiled extension - and the model
                // holds none of them as a member of the module. The read is
                // not counted: the model cannot say what it reaches, and
                // its absence from the model is not a gap in it.
                return;
            }
        }
        PythonResolver.Owner resolved =
                resolver.resolveOwnerOf(owner, context, access.ownerType());
        TypeNode ownerType = resolved.type();
        if (ownerType == null && resolved.isBuiltin()) {
            if (access.throughSubscript() && resolved.hasElement()) {
                // The access reaches into an element of a container of the
                // standard library, as "products[0].sku" does. The element
                // is of the type the annotation gives the container, so
                // the attribute belongs to that type.
                ownerType = resolved.element();
            } else {
                // The object belongs to the standard library. It is not
                // part of the model, and its absence from the model is not
                // a gap in it.
                return;
            }
        }
        if (ownerType == null) {
            // Nothing is known about the owner of the access. Python does
            // not say what the type of an object is unless the source
            // annotates it, and an annotation that names a type of a third
            // party package looks exactly like an annotation that names a
            // type of the project that the model does not hold. The
            // frontend cannot tell the two apart, so it counts neither:
            // an unknown owner is a limit of the language, not a gap in
            // the model. Counting it as a gap would report every
            // unannotated parameter of every method as a missing type and
            // drive the completeness of the model to zero.
            return;
        }
        StructuralNode field = resolver.findField(ownerType, name);
        if (field == null) {
            TypeNode nested = resolver.nestedTypeOf(ownerType, name);
            if (nested != null) {
                // The name is a class that the owner declares inside it:
                // "Order.Line" is the class "Line" of the class
                // "Order". The model holds the class, and the read reaches
                // it.
                builder.countReference(ReferenceKind.FIELD, true);
                builder.recordReference(context.method(), nested);
                context.method().addReferencedType(nested.fqn());
                return;
            }
            if (access.throughSubscript() || access.dynamicAttribute()
                    || access.guardedByHasattr()
                    || resolver.isBuiltinAttributeOf(ownerType, name)) {
                // The access reaches into the data that the owner holds, as
                // a subscript does: "cfg['key']" reads a key of the data
                // that the object of "cfg" holds. A dynamic attribute is
                // the same kind of reach: "setattr(order, 'total', 3)"
                // writes an attribute that is created at run time, so the
                // model holds no field for it and its absence is not a gap
                // in the model. An attribute that every object has
                // ("__class__") is the same: the language writes it, not the
                // project. The dependency on the type that holds the
                // data is real all the same, so it is recorded as one.
                builder.countReference(ReferenceKind.FIELD, true);
                builder.recordDataAccess(context.method(), ownerType, name,
                        context.method().owner());
                return;
            }
            if (resolver.hasMember(ownerType, name)) {
                // The name is a method of the class: "self.callback" reads
                // the bound method and hands it on. The model holds no
                // attribute for it, and the class holds the name all the
                // same, so its absence is not a gap in the model. The
                // reference is counted and resolved, and it is not an
                // access of data: a method is not data.
                builder.countReference(ReferenceKind.FIELD, true);
                return;
            }
            if (resolver.hasDynamicAttributes(ownerType)) {
                // The class answers every attribute name: the attribute is
                // held at run time, and the model holds no field for it.
                // Its absence is not a gap in the model, and the dependency
                // on the type that holds the data is real all the same, so
                // it is recorded as one.
                builder.countReference(ReferenceKind.FIELD, true);
                builder.recordDataAccess(context.method(), ownerType, name,
                        context.method().owner());
                return;
            }
            if (resolver.hasMemberInSubtype(ownerType, name)) {
                // The class leaves the member to the classes that derive
                // from it: "self._selector" is written in a base class and
                // the class that derives from it is the one that holds the
                // attribute. The model holds the member, so its absence
                // from the class that was written is not a gap in the
                // model. The reference is counted and resolved, and no edge
                // is drawn: the frontend cannot say which of the classes
                // that derive from it holds the member, and a wrong edge is
                // worse than no edge.
                builder.countReference(ReferenceKind.FIELD, true);
                return;
            }
            if (resolver.hasMemberInReplacedAttribute(ownerType, name)) {
                // The attribute of the base class is the one of the derived
                // class: "self._constants._private_networks_exceptions"
                // reads a member of the class that the derived classes put
                // in the attribute. The model holds the member, so its
                // absence from the class that was written is not a gap in
                // the model. The reference is counted and resolved, and no
                // edge is drawn: the frontend cannot say which of the
                // classes that derive from it holds the member, and a wrong
                // edge is worse than no edge.
                builder.countReference(ReferenceKind.FIELD, true);
                return;
            }
            if (!resolver.runtimeFields(ownerType, name).isEmpty()) {
                // The class is put together with another class at run time:
                // the mixin holds the attribute, and the class that is put
                // together with the mixin reads it. The model holds the
                // attribute, and its absence from the class that was
                // written is not a gap in the model. The reference is
                // counted and resolved, and the edge is drawn only when
                // one class holds the attribute: several classes may hold
                // it, and the frontend cannot say which one the read
                // reaches.
                Map<String, StructuralNode> attribute =
                        resolver.runtimeFields(ownerType, name);
                builder.countReference(ReferenceKind.FIELD, true);
                if (attribute.size() == 1) {
                    builder.recordAccess(context.method(),
                            attribute.values().iterator().next(),
                            context.method().owner());
                }
                return;
            }
            if (resolver.hasRuntimeAttribute(ownerType, name)) {
                // The class is put together at run time with a class that
                // holds the attribute: the class that is built from it
                // holds the attribute at run time, and the body of the
                // class reads it. The model holds the attribute, and its
                // absence from the class that was written is not a gap in
                // the model. The reference is counted and resolved, and no
                // edge is drawn: the model holds no member the read could
                // point at.
                builder.countReference(ReferenceKind.FIELD, true);
                return;
            }
            if (resolver.hasUnheldAncestor(ownerType)) {
                // The class has an ancestor the model does not hold: the
                // attribute may be the ancestor's, and the model does not
                // miss it. The access is not counted.
                return;
            }
            if (resolver.hasUnheldAncestorInSubtype(ownerType)) {
                // The class is a mixin: the classes that derive from it
                // name another base class as well, and the attribute may
                // be the ancestor's. The model does not hold the ancestor,
                // so it does not miss the attribute. The access is not
                // counted.
                return;
            }
            if (write) {
                // The project writes the attribute on an object of the type:
                // "sess.cache_controller = adapter.controller" gives the
                // class of the session the attribute at run time. The model
                // holds the class, and the class holds the attribute all the
                // same, so the model has to hold it too.
                StructuralNode created = builder.addField(
                        ownerType.fqn() + "." + name,
                        name,
                        ownerType,
                        ownerType.owningPackage(),
                        context.method().sourceFile(),
                        access.line(),
                        access.line(),
                        false);
                created.setVisibility(visibilityOf(name));
                builder.countReference(ReferenceKind.FIELD, true);
                builder.recordAccess(context.method(), created,
                        context.method().owner());
                return;
            }
            if (readsOwnAttribute(context, owner, ownerType)) {
                // The class reads an attribute that it never writes: the
                // machinery of a framework, a helper that builds the class,
                // or a base class that the model does not hold writes it at
                // run time. The class holds the attribute all the same, and
                // the model has to hold it too: its absence from the model
                // is not a gap in the model.
                StructuralNode created = builder.addField(
                        ownerType.fqn() + "." + name,
                        name,
                        ownerType,
                        ownerType.owningPackage(),
                        context.method().sourceFile(),
                        access.line(),
                        access.line(),
                        false);
                created.setVisibility(visibilityOf(name));
                builder.countReference(ReferenceKind.FIELD, true);
                builder.recordAccess(context.method(), created,
                        context.method().owner());
                return;
            }
            if (resolved.isBuilt() || resolved.isGuessed()) {
                // The owner is the object that the constructor builds, and the
                // caller may hand another object to the constructor: the
                // attribute may be a member of that other object. The model
                // holds no attribute for it, and its absence is not a gap in
                // the model. The reference is counted and resolved, and no
                // edge is drawn.
                builder.countReference(ReferenceKind.FIELD, true);
                return;
            }
            // The owner is a type of the project, so the attribute belongs
            // to the project and the model does not hold it. The attribute
            // may be one that a library adds to the class at run time, so
            // the sample says where the name stands and nothing more.
            builder.countUnresolved(ReferenceKind.FIELD,
                    context.method().sourceFile(),
                    access.line(),
                    name);
            return;
        }
        builder.countReference(ReferenceKind.FIELD, true);
        builder.recordAccess(context.method(), field, context.method().owner());
    }

    /**
     * Whether the read is of an attribute of the class that holds it.
     *
     * <p>A class may read an attribute that it never writes: the machinery
     * of a framework, a helper that builds the class, or a base class that
     * the model does not hold writes it at run time. The class holds the
     * attribute all the same, and the model has to hold it too.
     *
     * <p>The read of an attribute of another object is another thing: the
     * model holds no such attribute, and its absence is a gap in the model.
     *
     * @param context   the member the read belongs to
     * @param owner     the receiver of the read, as it was written
     * @param ownerType the type of the receiver
     * @return whether the read is of an attribute of the own type
     */
    private static boolean readsOwnAttribute(PythonResolver.MethodContext context,
                                             String owner,
                                             TypeNode ownerType) {
        return "self".equals(owner)
                && ownerType != null
                && ownerType == context.enclosingType();
    }

    /**
     * Records a read that reaches a member of a module of the project.
     *
     * <p>The members of a module are its global variables and its classes.
     * The model holds both: a read of a global variable is a read of global
     * data, and a read of a class is a reference to that type.
     *
     * @param context  the member the read belongs to
     * @param builder  the builder the model is written with
     * @param resolver the resolver that knows the members of the modules
     * @param owner    the module the read is made on
     * @param name     the name of the member
     * @return whether the read was recorded
     */
    private boolean recordModuleAccess(PythonResolver.MethodContext context,
                                       PythonModelBuilder builder,
                                       PythonResolver resolver,
                                       PythonResolver.ModuleOwner owner,
                                       String name) {
        StructuralNode global = resolver.globalOfModule(owner.file(), name);
        if (global != null) {
            // The read reaches a global variable of the module: it is a
            // read of global data, and the model holds the variable.
            builder.recordGlobalAccess(context.method(), global);
            return true;
        }
        TypeNode type = resolver.typeOfModule(owner.file(), name);
        if (type != null) {
            // The read reaches a class of the module: the model holds the
            // class, and the reader depends on it.
            recordTypeReference(context, type, builder);
            return true;
        }
        // The name may be a function of the module: "shlex.quote" reads
        // the function "quote" of the module "shlex", and the model holds
        // it. A function is not data, so no access is recorded: the
        // reference is counted and resolved all the same.
        BehaviouralNode function = resolver.functionOfModule(owner.file(), name, -1);
        if (function != null) {
            builder.countReference(ReferenceKind.FIELD, true);
            return true;
        }
        return false;
    }

    /**
     * Records the read of an attribute of an ancestor.
     *
     * <p>{@code super().total} reads the attribute that an ancestor of the
     * class holds. The source does not name the ancestor, so the frontend
     * looks the name up in the ancestors of the class, and the access is
     * recorded against the ancestor that holds it: the data of an ancestor
     * is the data of the own type as well, and the measure of the refused
     * bequest counts it.
     *
     * @param context  the member the access belongs to
     * @param access   the access the facts hold
     * @param builder  the builder the model is written with
     * @param resolver the resolver that knows the types of the project
     */
    private void recordSuperAccess(PythonResolver.MethodContext context,
                                   PythonFacts.Access access,
                                   PythonModelBuilder builder,
                                   PythonResolver resolver) {
        TypeNode type = context.enclosingType();
        String name = access.name();
        if (type == null || name == null || name.isBlank()) {
            return;
        }
        for (TypeNode ancestor : builder.superTypesOf(type)) {
            StructuralNode field = resolver.findField(ancestor, name);
            if (field == null) {
                if (resolver.hasMember(ancestor, name)) {
                    // The name is a member of the ancestor and not an
                    // attribute of it: "super().label" reads a property
                    // of the ancestor, and a property is a member of the
                    // class. The model holds the member, so the name is
                    // not missing from it, and the reference is counted
                    // and resolved. A method is not data, so no access
                    // is recorded.
                    builder.countReference(ReferenceKind.FIELD, true);
                    return;
                }
                continue;
            }
            builder.countReference(ReferenceKind.FIELD, true);
            builder.recordAccess(context.method(), field, context.method().owner());
            return;
        }
        if (resolver.hasUnheldAncestor(type)) {
            // The class has an ancestor the model does not hold: the name
            // may be the ancestor's, and the model does not miss it. The
            // access is not counted.
            return;
        }
        // No ancestor of the class holds the name. The name belongs to the
        // project and the model does not hold it, so the sample says where
        // the name stands.
        builder.countUnresolved(ReferenceKind.FIELD,
                context.method().sourceFile(), access.line(), name);
    }

    /**
     * The methods that a member calls.
     */
    private void linkCalls(PythonResolver.MethodContext context,
                           PythonFacts.Callable callable,
                           PythonModelBuilder builder,
                           PythonResolver resolver,
                           Map<String, Map<Integer, Set<String>>> given,
                           List<GivenSite> sites) {
        for (PythonFacts.Call call : callable.calls()) {
            recordCall(context, call, builder, resolver, given, sites);
        }
    }

    private void recordCall(PythonResolver.MethodContext context,
                            PythonFacts.Call call,
                            PythonModelBuilder builder,
                            PythonResolver resolver,
                            Map<String, Map<Integer, Set<String>>> given,
                            List<GivenSite> sites) {
        String owner = call.owner();
        TypeNode ownerType = null;
        boolean builtOwner = false;
        if (owner != null && !owner.isBlank()) {
            PythonResolver.ModuleOwner moduleOwner =
                    resolver.resolveModuleOwner(owner, context);
            if (moduleOwner != null) {
                // The call is made on a module of the project:
                // "Image.new(...)" calls the function "new" of the
                // module "Image". The model holds the members of the
                // module, so the call is linked to the member it names.
                recordModuleCall(context, call, builder, resolver, moduleOwner, given,
                        sites);
                return;
            }
            PythonResolver.Owner resolved =
                    resolver.resolveOwnerOf(owner, context, call.ownerType());
            if (resolved.isBuiltin()) {
                // The object the call is made on belongs to the standard
                // library. The call is not a call of the model, and its
                // absence from the model is not a gap in the model.
                return;
            }
            ownerType = resolved.type();
            builtOwner = resolved.isBuilt() || resolved.isGuessed();
            if (ownerType == null) {
                // Nothing is known about the owner of the call, so the call
                // cannot be linked. That is a limit of the language and not
                // a gap in the model; see the access above.
                return;
            }
        }
        if (call.throughSubscript()) {
            // The call is made on an element of a container, as
            // "self['menu'].delete(0, 'end')" is. The member belongs to the
            // element that the subscript reaches, and the model holds no type
            // for that element: its absence is not a gap in the model. The
            // dependency on the type that holds the data is real all the
            // same, so it is recorded as one.
            builder.countReference(ReferenceKind.CALL, true);
            if (ownerType != null) {
                builder.recordDataAccess(context.method(), ownerType,
                        call.name(), context.method().owner());
            }
            return;
        }
        BehaviouralNode target = ownerType == null
                // The call has no receiver: the name reaches the module
                // level of Python, and the module of the caller comes
                // first.
                ? resolver.findModuleFunction(context, call.name(), call.args())
                : resolver.findMethod(ownerType, call.name(), call.args());
        if (target == null) {
            if (ownerType == null) {
                // The call has no receiver: the name may be a function of
                // the standard library, as "len" is, or a class of the
                // project that the call builds, as "Order(...)" is.
                recordBuiltClass(context, call, builder, resolver, given, sites);
                return;
            }
            StructuralNode callable = resolver.findField(ownerType, call.name());
            if (callable == null) {
                TypeNode nested = resolver.nestedTypeOf(ownerType, call.name());
                if (nested != null) {
                    // The call builds an object of a class that the owner
                    // declares inside it: "self.Line(...)" builds a line.
                    // The model holds the class, and the call reaches it.
                    builder.countReference(ReferenceKind.CALL, true);
                    BehaviouralNode constructor = resolver.constructorOf(nested);
                    if (constructor != null) {
                        builder.recordCall(context.method(), constructor.fqn(),
                                nested.fqn());
                    }
                    builder.recordReference(context.method(), nested);
                    context.method().addReferencedType(nested.fqn());
                    return;
                }
            }
            if (callable != null) {
                // The call is made on an attribute that holds a callable:
                // "self.callback()" is one of the commonest shapes of
                // Python. The model holds the attribute, so the name is not
                // missing from it, and the reference is counted and
                // resolved. There is no method to point at, but the
                // attribute is read all the same, and the read is recorded.
                builder.countReference(ReferenceKind.CALL, true);
                builder.recordAccess(context.method(), callable,
                        context.method().owner());
                return;
            }
            if (resolver.hasDynamicAttributes(ownerType)) {
                // The class answers every name at run time: the member may
                // be the one of another object that the class holds, and
                // the model holds no member of it. The reference is counted
                // and resolved, and no edge is drawn: the frontend cannot
                // say which member the class answers with, and a wrong edge
                // is worse than no edge.
                builder.countReference(ReferenceKind.CALL, true);
                return;
            }
            if (resolver.hasMemberInSubtype(ownerType, call.name())) {
                // The class leaves the member to the classes that derive
                // from it: a mixin calls "self.acquire()" and the class
                // that uses the mixin is the one that holds the method.
                // The model holds the member, so its absence from the class
                // that was written is not a gap in the model. The reference
                // is counted and resolved, and no edge is drawn: the
                // frontend cannot say which of the classes that derive
                // from it holds the member, and a wrong edge is worse than
                // no edge.
                builder.countReference(ReferenceKind.CALL, true);
                return;
            }
            if (!resolver.hasMember(ownerType, call.name())) {
                // The class is put together with another class at run time:
                // a mixin calls "self.assertEqual()" and the class that is
                // put together with the mixin at run time holds the
                // method. The model holds the member, and its absence from
                // the class that was written is not a gap in the model.
                // The reference is counted and resolved, and the edge is
                // drawn only when one class holds the member: several
                // classes may hold it, and the frontend cannot say which
                // one the call reaches.
                Map<String, BehaviouralNode> runtime =
                        resolver.runtimeMembers(ownerType, call.name());
                if (!runtime.isEmpty()) {
                    builder.countReference(ReferenceKind.CALL, true);
                    if (runtime.size() == 1) {
                        BehaviouralNode member = runtime.values().iterator().next();
                        builder.recordCall(context.method(), member.fqn(),
                                member.owner() == null
                                        ? null
                                        : member.owner().fqn());
                        TypeNode declaring = member.owner();
                        if (declaring != null
                                && !declaring.equals(context.method().owner())) {
                            builder.recordReference(context.method(), declaring);
                            context.method().addReferencedType(declaring.fqn());
                        }
                    }
                    return;
                }
                // The class that is put together with the class at run time
                // may hold the attribute: "self.executor_type" reads the
                // attribute that the mixin holds. The model holds the
                // attribute, and its absence from the class that was
                // written is not a gap in the model. The reference is
                // counted and resolved, and the edge is drawn only when
                // one class holds the attribute: several classes may hold
                // it, and the frontend cannot say which one the call
                // reaches.
                Map<String, StructuralNode> attribute =
                        resolver.runtimeFields(ownerType, call.name());
                if (!attribute.isEmpty()) {
                    builder.countReference(ReferenceKind.CALL, true);
                    if (attribute.size() == 1) {
                        builder.recordAccess(context.method(),
                                attribute.values().iterator().next(),
                                context.method().owner());
                    }
                    return;
                }
                if (resolver.hasRuntimeAttribute(ownerType, call.name())) {
                    // The class is put together at run time with a class
                    // that holds the attribute: a mixin calls
                    // "self.__import__()" and the class that is built from
                    // it holds the attribute at run time. The model holds
                    // the attribute, and its absence from the class that
                    // was written is not a gap in the model. The reference
                    // is counted and resolved, and no edge is drawn: the
                    // model holds no member the call could point at.
                    builder.countReference(ReferenceKind.CALL, true);
                    return;
                }
            }
            if (resolver.hasUnheldAncestor(ownerType)) {
                // The class has an ancestor the model does not hold: the
                // member may be the ancestor's, and the model does not miss
                // it. The call is not counted.
                return;
            }
            if (resolver.hasUnheldAncestorInSubtype(ownerType)) {
                // The class is a mixin: the classes that derive from it
                // name another base class as well, and the member may be
                // the ancestor's. The model does not hold the ancestor, so
                // it does not miss the member. The call is not counted.
                return;
            }
            if ("__new__".equals(call.name())) {
                // "__new__" is the constructor of the class in the language:
                // "cls.__new__(cls)" builds an object of the class, and the
                // model holds the class. The model holds the constructor
                // under the name "__init__", and the call reaches that one.
                builder.countReference(ReferenceKind.CALL, true);
                BehaviouralNode constructor = resolver.constructorOf(ownerType);
                if (constructor != null) {
                    builder.recordCall(context.method(), constructor.fqn(),
                            ownerType.fqn());
                    recordGivenTypes(context, call, constructor, resolver, given, sites);
                }
                builder.recordReference(context.method(), ownerType);
                context.method().addReferencedType(ownerType.fqn());
                return;
            }
            if ("__class__".equals(call.name())) {
                // "__class__" is the class of the receiver in the
                // language: "self.__class__(...)" builds an object of the
                // class of the receiver, and the model holds that class.
                // The model holds the constructor under the name
                // "__init__", and the call reaches that one.
                builder.countReference(ReferenceKind.CALL, true);
                BehaviouralNode constructor = resolver.constructorOf(ownerType);
                if (constructor != null) {
                    builder.recordCall(context.method(), constructor.fqn(),
                            ownerType.fqn());
                    recordGivenTypes(context, call, constructor, resolver, given, sites);
                }
                builder.recordReference(context.method(), ownerType);
                context.method().addReferencedType(ownerType.fqn());
                return;
            }
            if (resolver.isBuiltinAttribute(call.name())) {
                // The name is an attribute that the language writes on
                // every object: "self.__getattribute__(\"name\")" reads an
                // attribute the way the language does it. The project does
                // not write it, so the model does not miss it, and the
                // call is not counted.
                return;
            }
            if (call.guardedByHasattr()) {
                // A guard of the builtin hasattr says that the object has
                // the member at run time: "hasattr(order, 'total')" says
                // that the order has the member "total", whatever the type
                // of the order is. The model holds no member for an
                // attribute that the source creates at run time, and its
                // absence is not a gap in the model. The reference is
                // counted and resolved, and no edge is drawn: the frontend
                // cannot say which member the object answers with, and a
                // wrong edge is worse than no edge.
                builder.countReference(ReferenceKind.CALL, true);
                return;
            }
            if (builtOwner) {
                // The owner is the object that the constructor builds, and the
                // caller may hand another object to the constructor: the
                // member may be a member of that other object. The model holds
                // no member for it, and its absence is not a gap in the
                // model. The reference is counted and resolved, and no edge
                // is drawn.
                builder.countReference(ReferenceKind.CALL, true);
                return;
            }
            // The owner is a type of the project, so the method belongs to
            // the project and the model does not hold it. The method may be
            // one that a library adds to the class at run time, so the
            // sample says where the name stands and nothing more.
            builder.countUnresolved(ReferenceKind.CALL,
                    context.method().sourceFile(),
                    call.line(),
                    call.name());
            return;
        }
        builder.countReference(ReferenceKind.CALL, true);
        TypeNode declaring = target.owner();
        builder.recordCall(context.method(), target.fqn(),
                declaring == null ? null : declaring.fqn());
        if (declaring != null && declaring != context.method().owner()) {
            builder.recordReference(context.method(), declaring);
            context.method().addReferencedType(declaring.fqn());
        }
        recordGivenTypes(context, call, target, resolver, given, sites);
    }

    /**
     * The call that builds a class of the project without a receiver.
     *
     * <p>A name without a receiver reaches the module level in Python: it is
     * a function of the module, or a class of the project that the call
     * builds. The name of a class is the name of its constructor in the
     * language, and the model holds the constructor, so the call is linked
     * to it.
     *
     * <p>A name that a member of the project carries is not the name of a
     * class: the call was looked for among the members first, and the name
     * was found there.
     *
     * @param context  the member the call stands in
     * @param call     the call
     * @param builder  the builder the model is written with
     * @param resolver the resolver the names are given to
     * @param given    the types the call sites give to the parameters
     */
    private void recordBuiltClass(PythonResolver.MethodContext context,
                                  PythonFacts.Call call,
                                  PythonModelBuilder builder,
                                  PythonResolver resolver,
                                  Map<String, Map<Integer, Set<String>>> given,
                            List<GivenSite> sites) {
        TypeNode local = resolver.localClassOf(context, call.name());
        if (local == null && resolver.hasMemberNamed(call.name())) {
            // A member of the project carries the name: the call was not
            // resolved because the name says nothing, and a class of the
            // same name would be a guess.
            return;
        }
        TypeNode built = local != null
                ? local
                : resolver.builtClass(call.name(), context);
        if (built == null) {
            // The name may be a function of the standard library, as "len"
            // is: the frontend cannot tell, and the call is not counted.
            return;
        }
        builder.countReference(ReferenceKind.CALL, true);
        BehaviouralNode constructor = resolver.constructorOf(built);
        if (constructor != null) {
            builder.recordCall(context.method(), constructor.fqn(), built.fqn());
            recordGivenTypes(context, call, constructor, resolver, given, sites);
        }
        builder.recordReference(context.method(), built);
        context.method().addReferencedType(built.fqn());
    }

    /**
     * The call that is made on a module of the project.
     *
     * <p>The receiver of the call is a module of the project, or a class of
     * one. The model holds the functions and the classes of a module, so the
     * call is linked to the member it names.
     *
     * <p>A class that the call builds and that declares no constructor of
     * its own is held by the model all the same: the reference to it is
     * counted, and the class is one of the types the caller depends on.
     *
     * @param context the member the call stands in
     * @param call    the call
     * @param builder the builder the model is written with
     * @param resolver the resolver the names are given to
     * @param owner   the module the call is made on
     * @param given   the types the call sites give to the parameters
     */
    private void recordModuleCall(PythonResolver.MethodContext context,
                                  PythonFacts.Call call,
                                  PythonModelBuilder builder,
                                  PythonResolver resolver,
                                  PythonResolver.ModuleOwner owner,
                                  Map<String, Map<Integer, Set<String>>> given,
                            List<GivenSite> sites) {
        PythonResolver.ModuleMember member = resolver.findModuleMember(owner,
                call.name(), call.args());
        if (member.member() == null && member.type() == null) {
            if (member.value()) {
                // The call is made on a value that the module binds, and
                // the value may hold a callable: the model holds the value,
                // so the name is not missing from it. There is no member to
                // point at, and the reference is counted all the same.
                builder.countReference(ReferenceKind.CALL, true);
                return;
            }
            if (owner.type() != null && resolver.hasUnheldAncestor(owner.type())) {
                // The call is made on a class that has an ancestor the model
                // does not hold: the member may be the ancestor's, and the
                // model does not miss it. The call is not counted.
                return;
            }
            if (owner.type() != null && "__new__".equals(call.name())) {
                // "__new__" is the constructor of the class in the language:
                // "Marker.__new__(Marker)" builds an object of the class, and
                // the model holds the class. The model holds the constructor
                // under the name "__init__", and the call reaches that one.
                builder.countReference(ReferenceKind.CALL, true);
                BehaviouralNode constructor = resolver.constructorOf(owner.type());
                if (constructor != null) {
                    builder.recordCall(context.method(), constructor.fqn(),
                            owner.type().fqn());
                    recordGivenTypes(context, call, constructor, resolver, given, sites);
                }
                builder.recordReference(context.method(), owner.type());
                context.method().addReferencedType(owner.type().fqn());
                return;
            }
            // The module of the project may bind the name by an import: the
            // name stands for what the import binds, and the module the
            // import names may be a module of the project.
            PythonResolver.ImportedMember imported = resolver.importedMember(
                    owner, call.name(), call.args());
            if (imported.foreign()) {
                // The name stands for something outside the project: the
                // call is not a call of the model, and its absence from the
                // model is not a gap in it.
                return;
            }
            if (imported.member() != null || imported.type() != null) {
                member = new PythonResolver.ModuleMember(imported.member(),
                        imported.type(), false);
            } else if (imported.value()) {
                // The module hands the name on, and the name ends on a value
                // of the project: the model holds the value, so the name is
                // not missing from it. There is no member to point at, and
                // the reference is counted all the same.
                builder.countReference(ReferenceKind.CALL, true);
                return;
            } else {
                // The module may hand the members of an object on to its own
                // namespace: the call of such a name reaches the member of
                // that object.
                PythonResolver.ModuleMember reexported = resolver.findReexportedMember(
                        owner, call.name(), call.args());
                if (reexported.member() != null || reexported.type() != null) {
                    member = reexported;
                } else {
                    // The module of the project holds no member of that name: the
                    // model is missing it, and the sample says where the name
                    // stands.
                    builder.countUnresolved(ReferenceKind.CALL,
                            context.method().sourceFile(),
                            call.line(),
                            call.name());
                    return;
                }
            }
        }
        builder.countReference(ReferenceKind.CALL, true);
        if (member.member() != null) {
            BehaviouralNode target = member.member();
            TypeNode declaring = target.owner();
            builder.recordCall(context.method(), target.fqn(),
                    declaring == null ? null : declaring.fqn());
            if (declaring != null && declaring != context.method().owner()) {
                builder.recordReference(context.method(), declaring);
                context.method().addReferencedType(declaring.fqn());
            }
            recordGivenTypes(context, call, target, resolver, given, sites);
            return;
        }
        // The call builds a class of the project that declares no
        // constructor: the model holds the class, and the caller depends
        // on it all the same.
        builder.recordReference(context.method(), member.type());
        context.method().addReferencedType(member.type().fqn());
    }

    /**
     * A call site and the member it calls.
     *
     * <p>The site is kept so that the types the call sites give to the
     * parameters of the callee may be gathered again: a parameter may hold
     * what another parameter holds, and the second one knows it only once
     * the first one has a type of its own.
     */
    private record GivenSite(PythonResolver.MethodContext context,
                             PythonFacts.Call call,
                             BehaviouralNode target) {
    }

    /**
     * The number of types the call sites give to the parameters.
     *
     * @param given the types the call sites give
     * @return the number of them
     */
    private static int givenSize(Map<String, Map<Integer, Set<String>>> given) {
        int size = 0;
        for (Map<Integer, Set<String>> byIndex : given.values()) {
            for (Set<String> types : byIndex.values()) {
                size += types.size();
            }
        }
        return size;
    }

    /**
     * The types the call site gives to the parameters of the callee.
     *
     * <p>An argument that the caller knows the type of says what the
     * parameter it stands for holds. The types of every call site are
     * gathered, and the ones that disagree leave the parameter without a
     * type.
     */
    private void recordGivenTypes(PythonResolver.MethodContext context,
                                  PythonFacts.Call call,
                                  BehaviouralNode target,
                                  PythonResolver resolver,
                                  Map<String, Map<Integer, Set<String>>> given,
                                  List<GivenSite> sites) {
        if (sites != null) {
            // The site is kept so that the types may be gathered again: a
            // parameter may hold what another parameter holds, and the
            // second one knows it only once the first one has a type.
            sites.add(new GivenSite(context, call, target));
        }
        List<String> arguments = call.arguments();
        if (arguments.isEmpty()) {
            return;
        }
        Map<Integer, Set<String>> byIndex = given.computeIfAbsent(target.fqn(),
                k -> new LinkedHashMap<>());
        for (int index = 0; index < arguments.size(); index++) {
            TypeNode type = resolver.typeOfExpression(arguments.get(index), context);
            if (type == null) {
                continue;
            }
            byIndex.computeIfAbsent(index, k -> new LinkedHashSet<>()).add(type.fqn());
        }
    }

    /**
     * The chains of calls that a member performs.
     *
     * <p>A chain is a call on the result of another call, as in
     * {@code a().b().c()}. Two sources are used.
     *
     * <p>The first one is the value of a local variable: it holds the source
     * text of the expression, so the chain can be read from it.
     *
     * <p>The second one is the order of the calls themselves. A call that
     * holds another call is found before the call it holds, so a call that is
     * written before the one that was found first is inside it. Only a call
     * that is written on an earlier line is used for this, because two calls
     * that share a line could be two statements.
     */
    private void linkCallChains(PythonResolver.MethodContext context,
                                PythonFacts.Callable callable) {
        // The chains are found in the syntax tree: a call that is made on
        // the result of another call is a chain, and the tree says which
        // call is made on which one. The text of the body would not say it,
        // and two calls that stand next to each other are no chain.
        for (PythonFacts.Chain chain : callable.chains()) {
            if (chain.names().size() > 1) {
                context.method().addCallChain(chain.names());
            }
        }
    }

    // ---- package dependencies -------------------------------------------------

    /**
     * The package dependencies that the imports of the modules state.
     *
     * <p>An import is a dependency of the module that writes it on the
     * module it names, whether the body of the module calls a member of it
     * or not: a module that imports a function and calls it, or that names a
     * type of it in a signature, depends on the package the module lives
     * in. The other frontends build their package graph the same way.
     *
     * <p>The module that is imported is looked up among the modules of the
     * project. The import of a module of the standard library, or of a third
     * party package, names nothing the project holds, and it states no
     * dependency of the project.
     *
     * @param sourced  the modules of the project
     * @param packages the package of every module
     * @param builder  the model of the project
     */
    private void linkImportDependencies(List<Sourced> sourced,
                                         Map<String, PackageNode> packages,
                                         PythonModelBuilder builder,
                                         PythonResolver resolver) {
        Map<Path, Map<String, String>> modules = modulePackages(sourced);
        for (Sourced file : sourced) {
            PackageNode from = packages.get(file.file().path());
            if (from == null) {
                continue;
            }
            Map<String, String> known = modules.get(file.root());
            if (known == null) {
                continue;
            }
            for (PythonFacts.Import imported : file.file().imports()) {
                String targetFqn = packageOfImport(imported, from, known);
                if (targetFqn == null || targetFqn.equals(from.fqn())) {
                    continue;
                }
                PackageNode to = builder.packageByFqn(targetFqn);
                if (to == null) {
                    continue;
                }
                TypeNode origin = ownerOfFile(file, from, builder, resolver);
                from.addImport(to.fqn());
                from.addOutgoing(to.fqn(), origin == null ? null : origin.fqn());
                to.addIncoming(from.fqn());
            }
        }
    }

    /**
     * The modules of the project.
     *
     * <p>The path of a module is the path of the file it lives in, relative
     * to the root the file was found under, without its extension: the
     * module "shop/models.py" is imported as "shop.models". The module of
     * a package is the package itself, and it lives in the file of its
     * "__init__.py".
     *
     * @param sourced  the modules of the project
     * @param packages the package every module belongs to
     * @return the modules of the project, by the file they live in
     */
    private Map<String, PythonResolver.Module> modulesOf(
            List<Sourced> sourced,
            Map<String, PackageNode> packages) {
        Map<Path, Map<String, String>> paths = modulePackages(sourced);
        Map<Path, Map<String, String>> files = moduleFiles(sourced);
        Map<String, PythonResolver.Module> out = new LinkedHashMap<>();
        for (Sourced file : sourced) {
            out.put(file.file().path(), new PythonResolver.Module(file.file(),
                    modulePathOf(file),
                    packages.get(file.file().path()),
                    paths.get(file.root()),
                    files.get(file.root())));
        }
        return out;
    }

    /**
     * The files the modules of the project live in, by the path they are
     * imported under.
     *
     * <p>The path of a module is the path of the file it lives in, relative
     * to the root the file was found under, without its extension: the
     * module "shop/models.py" is imported as "shop.models". The module of
     * a package is the package itself, and it lives in the file of its
     * "__init__.py".
     *
     * <p>A directory that holds no "__init__.py" is a namespace of the
     * language and no module of its own, and it is no path here.
     *
     * @param sourced the modules of the project
     * @return the files of the modules, by root and by path
     */
    private Map<Path, Map<String, String>> moduleFiles(List<Sourced> sourced) {
        Map<Path, Map<String, String>> out = new LinkedHashMap<>();
        for (Sourced file : sourced) {
            Map<String, String> modules = out.computeIfAbsent(file.root(),
                    key -> new LinkedHashMap<>());
            String directory = relativeDirectory(file.root(), Path.of(file.file().path()));
            String packageFqn = directory.isEmpty()
                    ? ROOT_PACKAGE
                    : directory.replace('/', '.');
            String name = fileNameOf(file.file().path());
            if ("__init__".equals(name)) {
                // The module of a package is the package itself.
                modules.put(packageFqn, file.file().path());
                continue;
            }
            modules.put(directory.isEmpty()
                    ? name
                    : packageFqn + "." + name, file.file().path());
        }
        return out;
    }

    /**
     * The modules of the project, by the path they are imported under.
     *
     * <p>The path of a module is the path of the file it lives in, relative
     * to the root the file was found under, without its extension: the
     * module "shop/models.py" is imported as "shop.models". The package of a
     * module is the directory it lives in, so the module "shop.models"
     * belongs to the package "shop".
     *
     * <p>The directories are paths as well, so that the import of a package
     * finds it: "import shop" names the package "shop" itself.
     *
     * @param sourced the modules of the project
     * @return the packages of the modules, by root and by path
     */
    private Map<Path, Map<String, String>> modulePackages(List<Sourced> sourced) {
        Map<Path, Map<String, String>> out = new LinkedHashMap<>();
        for (Sourced file : sourced) {
            Path root = file.root();
            Map<String, String> modules = out.computeIfAbsent(root,
                    key -> new LinkedHashMap<>());
            String directory = relativeDirectory(root, Path.of(file.file().path()));
            String packageFqn = directory.isEmpty()
                    ? ROOT_PACKAGE
                    : directory.replace('/', '.');
            String name = fileNameOf(file.file().path());
            if ("__init__".equals(name)) {
                // The module of a package is the package itself.
                if (!directory.isEmpty()) {
                    modules.put(packageFqn, packageFqn);
                }
                continue;
            }
            modules.put(packageFqn, packageFqn);
            modules.put(directory.isEmpty()
                    ? name
                    : packageFqn + "." + name, packageFqn);
        }
        return out;
    }

    /**
     * The package that an imported module belongs to.
     *
     * <p>The longest path of the project that is a prefix of the name of the
     * import is the module the import names: the import of "shop.models"
     * names the module "shop.models", and the import of
     * "shop.models.orders" names the module "shop.models" as well.
     *
     * @param imported the import of the module
     * @param from     the package of the module that writes the import
     * @param modules  the modules of the project, by path
     * @return the package of the imported module, or null when the import
     *         names nothing the project holds
     */
    private String packageOfImport(PythonFacts.Import imported,
                                   PackageNode from,
                                   Map<String, String> modules) {
        String path = pathOfImport(imported, from);
        if (path == null || path.isEmpty()) {
            return null;
        }
        String best = null;
        for (String known : modules.keySet()) {
            if (!path.equals(known) && !path.startsWith(known + ".")) {
                continue;
            }
            if (best == null || known.length() > best.length()) {
                best = known;
            }
        }
        return best == null ? null : modules.get(best);
    }

    /**
     * The path of the module that an import names.
     *
     * <p>A relative import names a module of the package the importing
     * module lives in, or of one of the packages above it: a level of one is
     * the package itself, and every level above that climbs one package.
     *
     * @param imported the import of the module
     * @param from     the package of the module that writes the import
     * @return the path of the imported module, or null when the import
     *         climbs above the root of the project
     */
    private static String pathOfImport(PythonFacts.Import imported, PackageNode from) {
        if (imported.level() <= 0) {
            return imported.module();
        }
        String base = ROOT_PACKAGE.equals(from.fqn()) ? "" : from.fqn();
        String[] segments = base.isEmpty() ? new String[0] : base.split("\\.");
        int climb = imported.level() - 1;
        if (climb >= segments.length) {
            return null;
        }
        StringBuilder path = new StringBuilder();
        for (int index = 0; index < segments.length - climb; index++) {
            if (path.length() > 0) {
                path.append('.');
            }
            path.append(segments[index]);
        }
        String module = imported.module();
        if (module == null || module.isEmpty()) {
            return path.toString();
        }
        if (path.length() > 0) {
            path.append('.');
        }
        path.append(module);
        return path.toString();
    }

    /**
     * Derives the package level dependencies from the type level relations, so
     * that the architecture analysis works on the same edges the metrics use.
     */
    private void linkPackageDependencies(SystemModel model, PythonModelBuilder builder) {
        for (TypeNode type : model.types()) {
            PackageNode from = type.owningPackage();
            if (from == null) {
                continue;
            }
            for (BehaviouralNode member : type.members()) {
                for (String calledTypeFqn : member.calledTypes()) {
                    TypeNode called = builder.typeByFqn(calledTypeFqn);
                    if (called == null || called.owningPackage() == null) {
                        continue;
                    }
                    PackageNode to = called.owningPackage();
                    if (to == from) {
                        continue;
                    }
                    from.addOutgoing(to.fqn(), type.fqn());
                    to.addIncoming(from.fqn());
                }
            }
        }
    }

    // ---- files ----------------------------------------------------------------

    /** The source files under the roots of the request. */
    private List<Path> sourcesOf(List<Path> roots, ParseRequest request) {
        List<Path> files = new ArrayList<>();
        for (Path root : roots) {
            if (Files.isDirectory(root)) {
                try (Stream<Path> stream = Files.walk(root)) {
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
        return SOURCE_EXTENSIONS.stream().anyMatch(name::endsWith);
    }

    private boolean isExcluded(Path path, ParseRequest request) {
        return SourceExclusions.isExcluded(path, request.excludes());
    }

    /** The directory of a file, relative to the root it was found under. */
    private static String relativeDirectory(Path root, Path file) {
        Path parent = file.toAbsolutePath().getParent();
        Path base = root.toAbsolutePath();
        if (parent == null) {
            return "";
        }
        try {
            Path relative = base.relativize(parent);
            String name = relative.toString().replace('\\', '/');
            return name.isEmpty() ? "" : name;
        } catch (IllegalArgumentException ex) {
            return "";
        }
    }

    private List<String> readLines(Path file) {
        try {
            return Files.readAllLines(file);
        } catch (IOException ex) {
            return List.of();
        }
    }

    /** The signatures of the code lines of a range. */
    private static List<String> lineSignatures(List<String> lines, int startLine, int endLine) {
        if (lines.isEmpty() || startLine < 1 || endLine > lines.size()) {
            return List.of();
        }
        return LineSignature.of(lines.subList(startLine - 1, endLine), CommentStyle.HASH);
    }

}
