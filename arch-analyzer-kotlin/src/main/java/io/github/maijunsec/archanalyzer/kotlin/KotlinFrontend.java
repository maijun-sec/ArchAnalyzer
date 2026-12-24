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

import io.github.maijunsec.archanalyzer.core.detection.Baseline;
import io.github.maijunsec.archanalyzer.core.detection.BaselineLoader;
import io.github.maijunsec.archanalyzer.core.detection.Rule;
import io.github.maijunsec.archanalyzer.core.detection.RuleLoader;
import io.github.maijunsec.archanalyzer.core.frontend.CommentStyle;
import io.github.maijunsec.archanalyzer.core.frontend.FrontendException;
import io.github.maijunsec.archanalyzer.core.frontend.GlobalAccessScanner;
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
import org.jetbrains.kotlin.com.intellij.psi.PsiElement;
import org.jetbrains.kotlin.lexer.KtTokens;
import org.jetbrains.kotlin.name.FqName;
import org.jetbrains.kotlin.name.Name;
import org.jetbrains.kotlin.psi.KtAnonymousInitializer;
import org.jetbrains.kotlin.psi.KtBinaryExpression;
import org.jetbrains.kotlin.psi.KtCallExpression;
import org.jetbrains.kotlin.psi.KtClass;
import org.jetbrains.kotlin.psi.KtClassOrObject;
import org.jetbrains.kotlin.psi.KtDeclaration;
import org.jetbrains.kotlin.psi.KtDestructuringDeclarationEntry;
import org.jetbrains.kotlin.psi.KtDotQualifiedExpression;
import org.jetbrains.kotlin.psi.KtEnumEntry;
import org.jetbrains.kotlin.psi.KtExpression;
import org.jetbrains.kotlin.psi.KtElement;
import org.jetbrains.kotlin.psi.KtFile;
import org.jetbrains.kotlin.psi.KtFunction;
import org.jetbrains.kotlin.psi.KtImportDirective;
import org.jetbrains.kotlin.psi.KtModifierListOwner;
import org.jetbrains.kotlin.psi.KtNameReferenceExpression;
import org.jetbrains.kotlin.psi.KtNamedFunction;
import org.jetbrains.kotlin.psi.KtObjectDeclaration;
import org.jetbrains.kotlin.psi.KtParameter;
import org.jetbrains.kotlin.psi.KtPrimaryConstructor;
import org.jetbrains.kotlin.psi.KtProperty;
import org.jetbrains.kotlin.psi.KtPropertyAccessor;
import org.jetbrains.kotlin.psi.KtSecondaryConstructor;
import org.jetbrains.kotlin.psi.KtSuperTypeListEntry;
import org.jetbrains.kotlin.psi.KtTypeAlias;
import org.jetbrains.kotlin.psi.KtTypeReference;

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
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * The Kotlin frontend: reads the sources of a Kotlin project with the compiler
 * of Kotlin and projects them onto the language-agnostic core model.
 *
 * <p>Parsing happens in three passes. The first registers every type, the
 * second registers every member, and the third resolves the references. The
 * order matters: by the time a reference is resolved, every declaration is
 * already known.
 *
 * <p>The mapping onto the model is the following.
 *
 * <ul>
 *   <li>a directory becomes a package, the same way it does in C and C++;</li>
 *   <li>a class becomes a type, an interface becomes an interface, an object
 *       becomes a class and a data class becomes a record;</li>
 *   <li>a property becomes an attribute, and the accessors the compiler
 *       writes for it become members;</li>
 *   <li>a function, a constructor and a top level function become members;</li>
 *   <li>a supertype becomes an inheritance edge;</li>
 *   <li>a call becomes a call edge and a property access becomes a data
 *       access.</li>
 * </ul>
 */
public final class KotlinFrontend implements SourceFrontend {

    /** The package that holds the files that are not in a directory. */
    static final String ROOT_PACKAGE = "_root";

    /** The file extensions that are parsed. */
    private static final Set<String> SOURCE_EXTENSIONS = Set.of(".kt", ".kts");

    @Override
    public String languageId() {
        return "kotlin";
    }

    @Override
    public String displayName() {
        return "Kotlin (Kotlin compiler)";
    }

    /** Kotlin writes its comments the way C does. */
    @Override
    public CommentStyle commentStyle() {
        return CommentStyle.C_LIKE;
    }

    /**
     * The rules that fit Kotlin.
     *
     * <p>They follow the rules of the other languages, and they differ where
     * the language differs: Kotlin writes its types down, so a property is
     * known to be a {@code val} or a {@code var}, and the accessor of a
     * property is a real member of its class.
     */
    @Override
    public List<Rule> defaultRules() {
        return defaultRules(BaselineLoader.bundled());
    }

    /**
     * The rules of Kotlin, resolved against a baseline.
     *
     * @param baseline the thresholds the conditions refer to
     * @return the rules of this frontend
     */
    @Override
    public List<Rule> defaultRules(Baseline baseline) {
        try {
            return RuleLoader.loadResource("/rules/kotlin-flaws.yml", baseline);
        } catch (IOException ex) {
            throw new FrontendException("could not read the rules of the Kotlin frontend", ex);
        }
    }

    @Override
    public SystemModel parse(ParseRequest request) {
        List<Path> sources = collectSourceFiles(request);
        if (sources.isEmpty()) {
            throw new FrontendException("no Kotlin source files found under " + request.sourceRoots());
        }

        SystemModel model = new SystemModel("kotlin-analysis");
        // The frontend looks for all four kinds of reference, so that the
        // accuracy audit can tell "nothing was found" from "nothing was
        // looked for".
        model.declareAllReferenceKinds();
        KotlinModelBuilder builder = new KotlinModelBuilder(model);

        try (KotlinSession session = KotlinSession.open(sources)) {
            KotlinProject project = new KotlinProject(session, builder, request);
            project.build();
        }
        // The dependencies between the packages are derived from the relations
        // of the model, so that the package metrics and the architecture
        // analysis work on the same edges as the coupling metrics.
        model.derivePackageDependencies();
        return model;
    }

    /** The source files under the roots of the request. */
    private List<Path> collectSourceFiles(ParseRequest request) {
        List<Path> files = new ArrayList<>();
        for (Path root : request.sourceRoots()) {
            if (!Files.isDirectory(root)) {
                continue;
            }
            try (Stream<Path> stream = Files.walk(root)) {
                stream.filter(Files::isRegularFile)
                       .filter(this::isSourceFile)
                       .filter(path -> !SourceExclusions.isExcluded(path, request.excludes()))
                       .sorted(Comparator.comparing(Path::toString))
                       .forEach(files::add);
            } catch (IOException ex) {
                throw new FrontendException("failed to scan " + root, ex);
            }
        }
        return files;
    }

    private boolean isSourceFile(Path path) {
        String name = path.getFileName().toString().toLowerCase(Locale.ROOT);
        return SOURCE_EXTENSIONS.stream().anyMatch(name::endsWith);
    }

    /**
     * The reading of one project: the types, the members and the references
     * of a set of Kotlin sources.
     */
    private static final class KotlinProject {

        private final KotlinSession session;
        private final KotlinModelBuilder builder;
        private final ParseRequest request;
        private final KotlinResolver resolver;

        /** The scope of every file: the names it may use. */
        private final Map<KtFile, KotlinResolver.FileScope> scopes = new LinkedHashMap<>();
        /** The package of every file, by its path. */
        private final Map<KtFile, PackageNode> packages = new LinkedHashMap<>();
        /** The type of every declaration of the project. */
        private final Map<KtDeclaration, TypeNode> typeByDeclaration = new LinkedHashMap<>();
        /** The member of the model that every declaration produced. */
        private final Map<KtElement, BehaviouralNode> memberByDeclaration = new LinkedHashMap<>();

        KotlinProject(KotlinSession session, KotlinModelBuilder builder, ParseRequest request) {
            this.session = session;
            this.builder = builder;
            this.request = request;
            this.resolver = new KotlinResolver(builder, session.bindingContext());
        }

        /** Reads the whole project. */
        void build() {
            buildPackages();
            registerTypes();
            recordUnusedImports();
            registerMembers();
            resolveReferences();
            resolveGlobalAccesses();
        }

        // ---- the packages ----------------------------------------------------

        /**
         * The packages of the model.
         *
         * <p>A directory is a package, the same way it is in C and in C++. The
         * source root itself is a package as well, and it carries the files
         * that are not in a directory of their own.
         */
        private void buildPackages() {
            PackageNode root = builder.packageFor(ROOT_PACKAGE, ROOT_PACKAGE,
                    PackageNode.Kind.DIRECTORY, null, null);
            for (KtFile file : session.files()) {
                Path path = session.pathOf(file);
                PackageNode parent = root;
                for (String segment : directoryOf(path)) {
                    String fqn = parent.fqn().equals(ROOT_PACKAGE)
                            ? segment
                            : parent.fqn() + "." + segment;
                    parent = builder.packageFor(fqn, segment, PackageNode.Kind.DIRECTORY,
                            parent, path.toString());
                }
                packages.put(file, parent);
            }
        }

        /**
         * The directories a file sits in, relative to the root it belongs to.
         */
        private List<String> directoryOf(Path file) {
            Path base = null;
            for (Path root : request.sourceRoots()) {
                if (!Files.isDirectory(root)) {
                    continue;
                }
                Path absoluteRoot = root.toAbsolutePath().normalize();
                Path absoluteFile = file.toAbsolutePath().normalize();
                if (absoluteFile.startsWith(absoluteRoot)
                        && (base == null || absoluteRoot.getNameCount() > base.getNameCount())) {
                    base = absoluteRoot;
                }
            }
            if (base == null) {
                return List.of();
            }
            Path parent = file.toAbsolutePath().normalize().getParent();
            if (parent == null) {
                return List.of();
            }
            List<String> segments = new ArrayList<>();
            for (Path segment : base.relativize(parent)) {
                String name = segment.toString();
                // A file that sits in the root itself has no directory at
                // all: the relative path of the root is empty, and it holds
                // one empty name on some file systems.
                if (!name.isEmpty()) {
                    segments.add(name);
                }
            }
            return segments;
        }

        // ---- the types --------------------------------------------------------

        /** Registers every type of the project. */
        private void registerTypes() {
            for (KtFile file : session.files()) {
                PackageNode pkg = packages.get(file);
                String kotlinPackage = kotlinPackageOf(file);
                resolver.registerPackage(kotlinPackage, pkg);
                Map<String, TypeNode> fileTypes = new LinkedHashMap<>();
                for (KtDeclaration declaration : file.getDeclarations()) {
                    if (declaration instanceof KtClassOrObject classOrObject) {
                        registerType(classOrObject, pkg, file, kotlinPackage, fileTypes);
                    } else if (declaration instanceof KtTypeAlias alias) {
                        registerTypeAlias(alias, pkg, file, kotlinPackage, fileTypes);
                    }
                }
                scopes.put(file, scopeOf(file, kotlinPackage, pkg, fileTypes));
            }
        }

        // ---- the imports ------------------------------------------------------

        /**
         * Records the imports that the files of the project never use.
         *
         * <p>The pass comes after the types are registered, because the
         * imports of a file are read against the names of the whole
         * project.
         */
        private void recordUnusedImports() {
            for (KtFile file : session.files()) {
                recordUnusedImports(file);
            }
        }

        /**
         * Records the imports of the file that nothing in the file uses.
         *
         * <p>An import binds a name; the file uses it when the name is
         * mentioned somewhere outside the import statements. The text of the
         * file is read rather than its syntax tree, because a name that is
         * only mentioned in a comment still counts as used - that is what a
         * reader of the file expects, and what the compiler of the language
         * says.
         *
         * <p>A wildcard import binds names the frontend cannot enumerate, and
         * an import of a member binds a member whose use is not decidable
         * here, so neither is reported.
         *
         * <p>The imports belong to the type that owns the file: the one whose
         * name is the name of the file, or the first one the file declares.
         * A file that declares no type at all - a file of top level
         * functions only - has nowhere to keep them, so nothing is
         * reported.
         */
        private void recordUnusedImports(KtFile file) {
            TypeNode owner = ownerOfFile(file);
            if (owner == null) {
                return;
            }
            String body = bodyWithoutImports(file);
            for (KtImportDirective directive : file.getImportDirectives()) {
                if (directive.isAllUnder() || isMemberImport(directive)) {
                    continue;
                }
                String name = boundName(directive);
                if (name == null || name.isEmpty() || mentions(body, name)) {
                    continue;
                }
                owner.addUnusedImport(name);
            }
        }

        /** The type that owns the imports of the file. */
        private TypeNode ownerOfFile(KtFile file) {
            List<KtClassOrObject> declarations = new ArrayList<>();
            for (KtDeclaration declaration : file.getDeclarations()) {
                if (declaration instanceof KtClassOrObject classOrObject) {
                    declarations.add(classOrObject);
                }
            }
            if (declarations.isEmpty()) {
                return null;
            }
            String fileName = fileNameOf(file);
            for (KtClassOrObject declaration : declarations) {
                if (fileName.equals(declaration.getName())) {
                    return typeByDeclaration.get(declaration);
                }
            }
            return typeByDeclaration.get(declarations.get(0));
        }

        /** The name of the file the code was read from, without its extension. */
        private String fileNameOf(KtFile file) {
            Path path = session.pathOf(file);
            if (path == null) {
                return "";
            }
            String name = path.getFileName().toString();
            int dot = name.lastIndexOf('.');
            return dot < 0 ? name : name.substring(0, dot);
        }

        /** The text of the file without its import statements. */
        private String bodyWithoutImports(KtFile file) {
            StringBuilder body = new StringBuilder();
            for (String line : session.linesOf(file)) {
                if (line.stripLeading().startsWith("import ")) {
                    continue;
                }
                body.append(line).append('\n');
            }
            return body.toString();
        }

        /** Whether the text mentions the name as a whole word. */
        private boolean mentions(String body, String name) {
            return Pattern.compile("\\b" + Pattern.quote(name) + "\\b").matcher(body).find();
        }

        /**
         * The name that an import binds.
         *
         * <p>An import with an alias binds the alias: "import a.b.C as D"
         * binds "D".
         */
        private String boundName(KtImportDirective directive) {
            String alias = directive.getAliasName();
            if (alias != null && !alias.isEmpty()) {
                return alias;
            }
            Name imported = directive.getImportedName();
            return imported == null ? null : imported.asString();
        }

        /**
         * Whether the import names a member of a class rather than a class.
         *
         * <p>Kotlin has no static import: "import a.b.C.member" imports the
         * member "member" of the class "a.b.C". The file may reach that
         * member through the class as well, so its use is not decidable
         * here, and such an import is never reported. An import of a
         * nested class is a class of its own, and it is reported.
         */
        private boolean isMemberImport(KtImportDirective directive) {
            FqName imported = directive.getImportedFqName();
            if (imported == null || imported.isRoot()) {
                return false;
            }
            if (isClassName(imported)) {
                return false;
            }
            return isClassName(imported.parent());
        }

        /**
         * Whether the name stands for a class.
         *
         * <p>The compiler is the authority: the types of the project are known
         * to it. A name that the compiler does not know is read the way the
         * language names its classes: a name that begins with an upper case
         * letter is the name of a class, and a name that begins with a
         * lower case letter is the name of a package.
         */
        private boolean isClassName(FqName name) {
            if (name == null || name.isRoot()) {
                return false;
            }
            if (resolver.compilerNameIndex().containsKey(name.asString())) {
                return true;
            }
            String simple = name.shortName().asString();
            return !simple.isEmpty() && Character.isUpperCase(simple.charAt(0));
        }

        /**
         * Registers a type and the types it holds.
         */
        private void registerType(KtClassOrObject declaration,
                                  PackageNode pkg,
                                  KtFile file,
                                  String kotlinPackage,
                                  Map<String, TypeNode> fileTypes) {
            String name = declaration.getName();
            if (name == null) {
                return;
            }
            String modelFqn = pkg.fqn() + "." + name;
            String compilerName = kotlinPackage.isEmpty() ? name : kotlinPackage + "." + name;
            TypeNode type = builder.addType(modelFqn, name, kindOf(declaration),
                    isAbstract(declaration), pkg, session.pathOf(file).toString(),
                    lineOf(file, declaration), lineOf(file, declaration, true));
            typeByDeclaration.put(declaration, type);
            resolver.register(type, compilerName, kotlinPackage, name);
            fileTypes.put(name, type);

            for (KtDeclaration nested : declaration.getDeclarations()) {
                // An entry of an enum is a constant of the enum and not a type
                // of its own: the language has no class behind it.
                if (nested instanceof KtClassOrObject nestedClass
                        && !(nested instanceof KtEnumEntry)) {
                    registerNestedType(nestedClass, type, pkg, file, compilerName, fileTypes);
                }
            }
        }

        /**
         * Registers a type that is declared inside another one.
         */
        private void registerNestedType(KtClassOrObject declaration,
                                        TypeNode outer,
                                        PackageNode pkg,
                                        KtFile file,
                                        String outerCompilerName,
                                        Map<String, TypeNode> fileTypes) {
            String name = declaration.getName();
            if (name == null) {
                return;
            }
            String modelFqn = outer.fqn() + "." + name;
            String compilerName = outerCompilerName + "." + name;
            TypeNode type = builder.addType(modelFqn, name, kindOf(declaration),
                    isAbstract(declaration), pkg, session.pathOf(file).toString(),
                    lineOf(file, declaration), lineOf(file, declaration, true));
            typeByDeclaration.put(declaration, type);
            resolver.register(type, compilerName, compilerName, name);
            fileTypes.put(name, type);

            for (KtDeclaration nested : declaration.getDeclarations()) {
                // An entry of an enum is a constant of the enum and not a type
                // of its own: the language has no class behind it.
                if (nested instanceof KtClassOrObject nestedClass
                        && !(nested instanceof KtEnumEntry)) {
                    registerNestedType(nestedClass, type, pkg, file, compilerName, fileTypes);
                }
            }
        }

        /**
         * Registers a type alias.
         *
         * <p>An alias is not a class of its own: the language gives a second
         * name to a type that already exists. It is registered as a type of
         * the model, so that the name the code wrote is not lost, and the
         * edge from the alias to the type it names is recorded, so that the
         * dependency of the code on that type is still there.
         *
         * @param alias          the alias, as it was written
         * @param pkg            the package the alias stands in
         * @param file           the file the alias stands in
         * @param kotlinPackage  the package of the compiler
         * @param fileTypes      the types of the file, by name
         */
        private void registerTypeAlias(KtTypeAlias alias,
                                       PackageNode pkg,
                                       KtFile file,
                                       String kotlinPackage,
                                       Map<String, TypeNode> fileTypes) {
            String name = alias.getName();
            if (name == null) {
                return;
            }
            String modelFqn = pkg.fqn() + "." + name;
            String compilerName = kotlinPackage.isEmpty() ? name : kotlinPackage + "." + name;
            TypeNode type = builder.addType(modelFqn, name, TypeKind.ALIAS,
                    false, pkg, session.pathOf(file).toString(),
                    lineOf(file, alias), lineOf(file, alias, true));
            typeByDeclaration.put(alias, type);
            resolver.register(type, compilerName, kotlinPackage, name);
            fileTypes.put(name, type);
        }

        /** The kind of a type in the model. */
        private TypeKind kindOf(KtClassOrObject declaration) {
            if (declaration instanceof KtObjectDeclaration) {
                return TypeKind.CLASS;
            }
            if (declaration instanceof KtClass klass) {
                if (klass.isInterface()) {
                    return TypeKind.INTERFACE;
                }
                if (klass.isEnum()) {
                    return TypeKind.ENUM;
                }
                if (klass.isAnnotation()) {
                    return TypeKind.ANNOTATION;
                }
                if (klass.isData()) {
                    // A data class carries its state in the components of its
                    // primary constructor and hands it out again; it is the
                    // record of the language.
                    return TypeKind.RECORD;
                }
            }
            return TypeKind.CLASS;
        }

        /** Whether the type cannot be instantiated as it is. */
        private boolean isAbstract(KtClassOrObject declaration) {
            if (kindOf(declaration) == TypeKind.INTERFACE) {
                return true;
            }
            if (declaration instanceof KtClass klass && klass.isSealed()) {
                // A sealed class cannot be created: only the classes that
                // extend it in the same file can, and they are the ones the
                // language names.
                return true;
            }
            if (declaration instanceof KtObjectDeclaration object
                    && object.isCompanion()) {
                return false;
            }
            return declaration.getModifierList() != null
                    && declaration.getModifierList().hasModifier(KtTokens.ABSTRACT_KEYWORD);
        }

        /** The package a file declares. */
        private String kotlinPackageOf(KtFile file) {
            return file.getPackageDirective() == null
                    ? ""
                    : file.getPackageDirective().getQualifiedName();
        }

        /**
         * The names a file may use.
         */
        private KotlinResolver.FileScope scopeOf(KtFile file,
                                                String kotlinPackage,
                                                PackageNode pkg,
                                                Map<String, TypeNode> fileTypes) {
            Map<String, String> imports = new LinkedHashMap<>();
            List<String> starImports = new ArrayList<>();
            for (KtImportDirective directive : file.getImportDirectives()) {
                String imported = directive.getImportedFqName() == null
                        ? null
                        : directive.getImportedFqName().asString();
                if (imported == null) {
                    continue;
                }
                if (directive.isAllUnder()) {
                    starImports.add(imported);
                } else {
                    int dot = imported.lastIndexOf('.');
                    String simple = dot < 0 ? imported : imported.substring(dot + 1);
                    imports.put(simple, imported);
                }
            }
            Set<String> expected = new LinkedHashSet<>(fileTypes.keySet());
            expected.addAll(imports.keySet());
            for (String starImport : starImports) {
                for (var entry : resolver.compilerNameIndex().entrySet()) {
                    if (entry.getKey().startsWith(starImport + ".")
                            && entry.getKey().indexOf('.', starImport.length() + 1) < 0) {
                        expected.add(entry.getKey().substring(starImport.length() + 1));
                    }
                }
            }
            return new KotlinResolver.FileScope(file, kotlinPackage, pkg, imports,
                    starImports, expected, fileTypes);
        }

        // ---- the members ------------------------------------------------------

        /** Registers every member of the project. */
        private void registerMembers() {
            for (KtFile file : session.files()) {
                PackageNode pkg = packages.get(file);
                for (KtDeclaration declaration : file.getDeclarations()) {
                    if (declaration instanceof KtClassOrObject classOrObject) {
                        registerMembersOf(classOrObject, pkg, file);
                    } else if (declaration instanceof KtNamedFunction function) {
                        registerTopLevelFunction(function, pkg, file);
                    } else if (declaration instanceof KtProperty property) {
                        registerTopLevelProperty(property, pkg, file);
                    }
                }
            }
        }

        private void registerMembersOf(KtClassOrObject declaration,
                                       PackageNode pkg,
                                       KtFile file) {
            TypeNode type = typeByDeclaration.get(declaration);
            if (type == null) {
                return;
            }
            boolean isCompanion = declaration instanceof KtObjectDeclaration object
                    && object.isCompanion();

            // The constants of an enum are attributes of the enum.
            for (KtDeclaration member : declaration.getDeclarations()) {
                if (member instanceof KtEnumEntry entry) {
                    StructuralNode constant = builder.addField(
                            type.fqn() + "." + entry.getName(), entry.getName(),
                            type, pkg, session.pathOf(file).toString(),
                            lineOf(file, entry), lineOf(file, entry, true), true);
                    // An entry of an enum is visible to everyone.
                    constant.setVisibility(Visibility.PUBLIC);
                }
            }

            // The primary constructor holds the components of a data class.
            KtPrimaryConstructor constructor = declaration.getPrimaryConstructor();
            List<KtAnonymousInitializer> initializers = declaration.getAnonymousInitializers();
            if (constructor != null || !initializers.isEmpty()) {
                registerConstructor(declaration, constructor, initializers, type, pkg, file,
                        isCompanion);
            } else if (writesTheImplicitConstructor(declaration)) {
                registerImplicitConstructor(declaration, type, pkg, file, isCompanion);
            }

            for (KtDeclaration member : declaration.getDeclarations()) {
                if (member instanceof KtProperty property) {
                    registerProperty(property, type, pkg, file, isCompanion);
                } else if (member instanceof KtNamedFunction function) {
                    registerFunction(function, type, pkg, file, isCompanion);
                } else if (member instanceof KtSecondaryConstructor secondary) {
                    registerSecondaryConstructor(secondary, type, pkg, file, isCompanion);
                } else if (member instanceof KtClassOrObject nested
                        && !(member instanceof KtEnumEntry)) {
                    // An entry of an enum holds no member: it is a constant.
                    registerMembersOf(nested, pkg, file);
                }
            }
        }

        /**
         * Registers the primary constructor of a type and the components it
         * holds.
         */
        private void registerConstructor(KtClassOrObject declaration,
                                         KtPrimaryConstructor constructor,
                                         List<KtAnonymousInitializer> initializers,
                                         TypeNode type,
                                         PackageNode pkg,
                                         KtFile file,
                                         boolean isCompanion) {
            int parameterCount = constructor == null ? 0 : constructor.getValueParameters().size();
            int complexity = 1;
            int beginLine;
            int endLine;
            if (constructor != null) {
                beginLine = lineOf(file, constructor);
                endLine = lineOf(file, constructor, true);
            } else {
                // A class that declares no constructor has no lines of its
                // own: the body of the constructor is the initialiser blocks
                // of the class, and only they belong to it. The lines of the
                // class are the lines of its members as well, and counting
                // them again would misreport the size of the class.
                beginLine = Integer.MAX_VALUE;
                endLine = Integer.MIN_VALUE;
            }
            for (KtAnonymousInitializer initializer : initializers) {
                complexity += KotlinMetrics.complexity(initializer.getBody()) - 1;
                beginLine = Math.min(beginLine, lineOf(file, initializer));
                endLine = Math.max(endLine, lineOf(file, initializer, true));
            }
            String fqn = type.fqn() + "." + type.simpleName() + "(" + parameterCount + ")";
            BehaviouralNode node = builder.addMethod(fqn, type.simpleName(), type, pkg,
                    session.pathOf(file).toString(), beginLine, endLine, complexity,
                    Math.max(endLine - beginLine + 1, 0),
                    SourceLines.countCodeLines(session.linesOf(file), beginLine, endLine,
                            CommentStyle.C_LIKE),
                    true, isCompanion,
                    isPublic(constructor == null ? declaration : constructor));
            node.setVisibility(visibilityOf(constructor == null ? declaration : constructor));
            // The body of the constructor is the initialiser blocks of the type.
            memberByDeclaration.put(declaration, node);
            if (constructor != null) {
                for (KtParameter parameter : constructor.getValueParameters()) {
                    node.addParameterType(parameterType(parameter, scopeOfFile(file)));
                    if (parameter.hasValOrVar()) {
                        registerComponent(parameter, type, pkg, file, isCompanion);
                    }
                }
            }
        }

        /**
         * Whether the compiler writes a constructor for a type that declares
         * none.
         *
         * <p>A class that declares no constructor at all - no primary one and
         * no secondary one - is created by the public constructor without
         * parameters that the compiler writes for it. A class that declares
         * one does not get a second one, not even when all the parameters of
         * its primary constructor have a default value: the call that leaves
         * them out reaches the constructor that is written down.
         *
         * <p>An interface cannot be created, an object declaration is the one
         * instance of itself and an enum is created through its entries, so
         * none of them is created by a call of the form {@code Foo()}.
         *
         * @param declaration the type, as it was written
         * @return whether the compiler writes a constructor for it
         */
        private boolean writesTheImplicitConstructor(KtClassOrObject declaration) {
            if (!(declaration instanceof KtClass klass) || klass.isInterface()
                    || klass.isEnum() || klass.isAnnotation() || klass.isSealed()) {
                // A sealed class cannot be created, so the compiler writes no
                // constructor for it.
                return false;
            }
            for (KtDeclaration member : declaration.getDeclarations()) {
                if (member instanceof KtSecondaryConstructor) {
                    return false;
                }
            }
            return true;
        }

        /**
         * Registers the constructor that the compiler writes for a class that
         * declares none.
         *
         * <p>The constructor is not written down anywhere, so it has no lines
         * of its own: the lines of the class are the lines of the class, and
         * counting them again would misreport the size of the class. The
         * member is named after the type and takes no parameter, the way the
         * model names the constructor of a class that is written down.
         *
         * @param declaration the class, as it was written
         * @param type        the type of the model
         * @param pkg         the package the class belongs to
         * @param file        the file the class stands in
         * @param isCompanion whether the class is a companion object
         */
        private void registerImplicitConstructor(KtClassOrObject declaration,
                                                 TypeNode type,
                                                 PackageNode pkg,
                                                 KtFile file,
                                                 boolean isCompanion) {
            int line = lineOf(file, declaration);
            String fqn = type.fqn() + "." + type.simpleName() + "(0)";
            BehaviouralNode node = builder.addMethod(fqn, type.simpleName(), type, pkg,
                    session.pathOf(file).toString(), line, line, 1, 0, 0,
                    true, isCompanion, isPublic(declaration));
            node.setVisibility(visibilityOf(declaration));
            memberByDeclaration.put(declaration, node);
        }

        /**
         * Registers a component of the primary constructor: the attribute it
         * holds and the accessors the compiler writes for it.
         */
        private void registerComponent(KtParameter parameter,
                                       TypeNode type,
                                       PackageNode pkg,
                                       KtFile file,
                                       boolean isCompanion) {
            String name = parameter.getName();
            if (name == null) {
                return;
            }
            int line = lineOf(file, parameter);
            StructuralNode field = builder.addField(type.fqn() + "." + name, name, type, pkg,
                    session.pathOf(file).toString(), line, line, isCompanion);
            field.setVisibility(visibilityOf(parameter));
            TypeNode fieldType = resolveTypeOf(parameter.getTypeReference(), scopeOfFile(file));
            if (fieldType != null) {
                field.setTypeFqn(fieldType.fqn());
            }
            registerImplicitAccessors(parameter, parameter.isMutable(), type, pkg, file, line,
                    isCompanion);
        }

        /**
         * Registers a property of a type: the attribute it holds and the
         * accessors the compiler writes for it.
         */
        private void registerProperty(KtProperty property,
                                      TypeNode type,
                                      PackageNode pkg,
                                      KtFile file,
                                      boolean isCompanion) {
            String name = property.getName();
            if (name == null) {
                return;
            }
            int begin = lineOf(file, property);
            int end = lineOf(file, property, true);
            StructuralNode field = builder.addField(type.fqn() + "." + name, name, type, pkg,
                    session.pathOf(file).toString(), begin, end, isCompanion);
            field.setVisibility(visibilityOf(property));
            TypeNode fieldType = resolveTypeOf(property.getTypeReference(), scopeOfFile(file));
            if (fieldType != null) {
                field.setTypeFqn(fieldType.fqn());
            }
            KtPropertyAccessor getter = property.getGetter();
            KtPropertyAccessor setter = property.getSetter();
            if (getter != null) {
                // The accessor is written down, so it is an ordinary function
                // of the class rather than one the compiler writes.
                registerAccessor(getter, "get" + capitalize(name), type, pkg, file,
                        isCompanion);
            } else {
                // The compiler writes a getter for every property, whether it
                // is written down or not.
                registerAccessorMember("get" + capitalize(name), 0, null, name,
                        type, pkg, file, begin, isCompanion);
            }
            if (setter != null) {
                registerAccessor(setter, "set" + capitalize(name), type, pkg, file,
                        isCompanion);
            } else if (property.isVar()) {
                // The compiler writes a setter for every mutable property.
                registerAccessorMember("set" + capitalize(name), 1,
                        typeNameOf(property.getTypeReference(), scopeOfFile(file)), name,
                        type, pkg, file, begin, isCompanion);
            }
        }

        /**
         * Registers the accessors that the compiler writes for a component.
         *
         * <p>A {@code val} gets a getter and a {@code var} gets a getter and a
         * setter. They are members of the class like any other, and they are
         * the accessors of the data of the class.
         *
         * <p>Only the components of the primary constructor get them, because
         * only they are part of the contract of the class: a data class hands
         * its state out again and again, and the class that holds a property
         * in its body keeps it to itself. This is the same treatment the Java
         * frontend gives to the components of a record.
         */
        private void registerImplicitAccessors(KtParameter parameter,
                                               boolean mutable,
                                               TypeNode type,
                                               PackageNode pkg,
                                               KtFile file,
                                               int line,
                                               boolean isCompanion) {
            String name = parameter.getName();
            registerAccessorMember("get" + capitalize(name), 0, null, name, type, pkg, file, line,
                    isCompanion);
            if (mutable) {
                // The setter takes the new value of the property, and it takes
                // it with the type of the property.
                registerAccessorMember("set" + capitalize(name), 1,
                        parameterType(parameter, scopeOfFile(file)), name, type, pkg, file, line,
                        isCompanion);
            }
        }

        /**
         * Registers an accessor that is written down in the source.
         */
        private void registerAccessor(KtPropertyAccessor accessor,
                                      String name,
                                      TypeNode type,
                                      PackageNode pkg,
                                      KtFile file,
                                      boolean isCompanion) {
            int begin = lineOf(file, accessor);
            int end = lineOf(file, accessor, true);
            String written = accessor.getName();
            int parameterCount = written == null || written.equals("get")
                    ? 0
                    : written.equals("set") ? 1 : 0;
            BehaviouralNode node = builder.addMethod(type.fqn() + "." + name + "("
                            + parameterCount + ")", name, type, pkg,
                    session.pathOf(file).toString(), begin, end,
                    KotlinMetrics.complexity(accessor.getBodyExpression()),
                    Math.max(end - begin + 1, 0),
                    SourceLines.countCodeLines(session.linesOf(file), begin, end,
                            CommentStyle.C_LIKE),
                    false, isCompanion, isPublic(accessor));
            node.setVisibility(visibilityOf(accessor));
            memberByDeclaration.put(accessor, node);
            node.markAccessor();
            describeBody(node, accessor.getBodyExpression(), file, begin, end);
        }

        /**
         * Registers a member that only hands out the data of its class.
         */
        private void registerAccessorMember(String name,
                                            int parameterCount,
                                            String parameterType,
                                            String propertyName,
                                            TypeNode type,
                                            PackageNode pkg,
                                            KtFile file,
                                            int line,
                                            boolean isCompanion) {
            BehaviouralNode node = builder.addMethod(type.fqn() + "." + name + "("
                            + parameterCount + ")", name, type, pkg,
                    session.pathOf(file).toString(), line, line, 1, 1, 1,
                    false, isCompanion, true);
            // An accessor the compiler writes for a property is public.
            node.setVisibility(Visibility.PUBLIC);
            if (parameterType != null) {
                node.addParameterType(parameterType);
            }
            node.markAccessor();
            // The accessor that the compiler writes for a property reads the
            // property it serves, so it reaches the data of its own class. A
            // getter that is written down is read the same way, and the two
            // have to be counted the same: without this the cohesion of a
            // class with properties would be computed from fewer relations
            // than the cohesion of the same class in a language whose getters
            // are written down.
            node.addDataAccess(type.fqn(), propertyName, true, false);
        }

        /**
         * Registers a function of a type.
         */
        private void registerFunction(KtNamedFunction function,
                                      TypeNode type,
                                      PackageNode pkg,
                                      KtFile file,
                                      boolean isCompanion) {
            String name = function.getName();
            if (name == null) {
                return;
            }
            int parameterCount = function.getValueParameters().size();
            int begin = lineOf(file, function);
            int end = lineOf(file, function, true);
            BehaviouralNode node = builder.addMethod(type.fqn() + "." + name + "("
                            + parameterCount + ")", name, type, pkg,
                    session.pathOf(file).toString(), begin, end,
                    KotlinMetrics.complexity(function.getBodyExpression()),
                    Math.max(end - begin + 1, 0),
                    SourceLines.countCodeLines(session.linesOf(file), begin, end,
                            CommentStyle.C_LIKE),
                    false, isCompanion, isPublic(function));
            node.setVisibility(visibilityOf(function));
            memberByDeclaration.put(function, node);
            for (KtParameter parameter : function.getValueParameters()) {
                node.addParameterType(parameterType(parameter, scopeOfFile(file)));
            }
            describeBody(node, function.getBodyExpression(), file, begin, end);
        }

        /**
         * Registers a secondary constructor of a type.
         */
        private void registerSecondaryConstructor(KtSecondaryConstructor constructor,
                                                  TypeNode type,
                                                  PackageNode pkg,
                                                  KtFile file,
                                                  boolean isCompanion) {
            int parameterCount = constructor.getValueParameters().size();
            int begin = lineOf(file, constructor);
            int end = lineOf(file, constructor, true);
            BehaviouralNode node = builder.addMethod(type.fqn() + "." + type.simpleName()
                            + "(" + parameterCount + ")", type.simpleName(), type, pkg,
                    session.pathOf(file).toString(), begin, end,
                    KotlinMetrics.complexity(constructor.getBodyExpression()),
                    Math.max(end - begin + 1, 0),
                    SourceLines.countCodeLines(session.linesOf(file), begin, end,
                            CommentStyle.C_LIKE),
                    true, isCompanion, isPublic(constructor));
            node.setVisibility(visibilityOf(constructor));
            memberByDeclaration.put(constructor, node);
            for (KtParameter parameter : constructor.getValueParameters()) {
                node.addParameterType(parameterType(parameter, scopeOfFile(file)));
            }
            describeBody(node, constructor.getBodyExpression(), file, begin, end);
        }

        /**
         * Registers a function that is not a member of a type.
         */
        private void registerTopLevelFunction(KtNamedFunction function,
                                              PackageNode pkg,
                                              KtFile file) {
            String name = function.getName();
            if (name == null) {
                return;
            }
            int parameterCount = function.getValueParameters().size();
            int begin = lineOf(file, function);
            int end = lineOf(file, function, true);
            BehaviouralNode node = builder.addMethod(pkg.fqn() + "." + name + "("
                            + parameterCount + ")", name, null, pkg,
                    session.pathOf(file).toString(), begin, end,
                    KotlinMetrics.complexity(function.getBodyExpression()),
                    Math.max(end - begin + 1, 0),
                    SourceLines.countCodeLines(session.linesOf(file), begin, end,
                            CommentStyle.C_LIKE),
                    false, true, isPublic(function));
            node.setVisibility(visibilityOf(function));
            for (KtParameter parameter : function.getValueParameters()) {
                node.addParameterType(parameterType(parameter, scopeOfFile(file)));
            }
            describeBody(node, function.getBodyExpression(), file, begin, end);
        }

        /**
         * Registers a variable that is not a member of a type.
         */
        private void registerTopLevelProperty(KtProperty property,
                                              PackageNode pkg,
                                              KtFile file) {
            String name = property.getName();
            if (name == null) {
                return;
            }
            int begin = lineOf(file, property);
            int end = lineOf(file, property, true);
            StructuralNode field = builder.addField(pkg.fqn() + "." + name, name, null, pkg,
                    session.pathOf(file).toString(), begin, end, true);
            TypeNode fieldType = resolveTypeOf(property.getTypeReference(), scopeOfFile(file));
            if (fieldType != null) {
                field.setTypeFqn(fieldType.fqn());
            }
        }

        // ---- the references ---------------------------------------------------

        /** Resolves every reference of the project. */
        private void resolveReferences() {
            for (KtFile file : session.files()) {
                PackageNode pkg = packages.get(file);
                KotlinResolver.FileScope scope = scopeOfFile(file);
                for (KtDeclaration declaration : file.getDeclarations()) {
                    if (declaration instanceof KtClassOrObject classOrObject) {
                        resolveTypeReferences(classOrObject, pkg, file, scope);
                    } else if (declaration instanceof KtTypeAlias alias) {
                        resolveAliasTarget(alias, file, scope);
                    } else if (declaration instanceof KtNamedFunction function) {
                        resolveSignature(function, null, pkg, file, scope);
                    } else if (declaration instanceof KtProperty property) {
                        resolvePropertySignature(property, null, pkg, file, scope);
                    }
                }
            }
        }

        private void resolveTypeReferences(KtClassOrObject declaration,
                                           PackageNode pkg,
                                           KtFile file,
                                           KotlinResolver.FileScope scope) {
            TypeNode type = typeByDeclaration.get(declaration);
            if (type == null) {
                return;
            }
            for (KtSuperTypeListEntry entry : declaration.getSuperTypeListEntries()) {
                KtTypeReference reference = entry.getTypeReference();
                KotlinResolver.Resolution resolution = resolver.resolve(reference, scope);
                if (resolution.type() != null) {
                    builder.countReference(ReferenceKind.INHERIT, true);
                    builder.recordInheritance(type, resolution.type());
                } else {
                    countUnresolved(ReferenceKind.INHERIT, reference, resolution, scope);
                }
            }
            for (KtDeclaration member : declaration.getDeclarations()) {
                if (member instanceof KtProperty property) {
                    resolvePropertySignature(property, type, pkg, file, scope);
                } else if (member instanceof KtNamedFunction function) {
                    resolveSignature(function, type, pkg, file, scope);
                } else if (member instanceof KtSecondaryConstructor secondary) {
                    resolveSignature(secondary, type, pkg, file, scope);
                } else if (member instanceof KtClassOrObject nested) {
                    resolveTypeReferences(nested, pkg, file, scope);
                }
            }
            resolveConstructionTime(declaration, type, file, scope);
        }

        /**
         * Records the type that an alias names.
         *
         * <p>The target of the alias is a type of the project or a type of
         * the library; only the first one is an edge of the model, and the
         * second one is not a gap: the code depends on the library and not on
         * the project.
         *
         * @param alias  the alias, as it was written
         * @param file   the file the alias stands in
         * @param scope  the scope of the file
         */
        private void resolveAliasTarget(KtTypeAlias alias,
                                        KtFile file,
                                        KotlinResolver.FileScope scope) {
            TypeNode type = typeByDeclaration.get(alias);
            if (type == null) {
                return;
            }
            KtTypeReference reference = alias.getTypeReference();
            KotlinResolver.Resolution resolution = resolver.resolve(reference, scope);
            if (resolution.type() != null) {
                builder.countReference(ReferenceKind.TYPE, true);
                builder.recordReference(type, resolution.type());
            }
        }

        /**
         * Records the calls and the accesses that happen while the object is
         * built.
         *
         * <p>The body of a constructor is the initialiser blocks of the type
         * and the initialisers of its properties: they run when the object is
         * built, and what they reach is part of what the type depends on.
         * The code of a delegate runs when the property is read, so it hangs
         * on the accessor of the property.
         *
         * @param declaration the type, as it was written
         * @param type        the type of the model
         * @param file        the file the type stands in
         * @param scope       the scope of the file
         */
        private void resolveConstructionTime(KtClassOrObject declaration,
                                             TypeNode type,
                                             KtFile file,
                                             KotlinResolver.FileScope scope) {
            BehaviouralNode constructor = constructionMember(declaration);
            for (KtAnonymousInitializer initializer : declaration.getAnonymousInitializers()) {
                if (constructor != null) {
                    resolveBody(constructor, initializer.getBody(), type, file, scope);
                }
            }
            for (KtDeclaration member : declaration.getDeclarations()) {
                if (!(member instanceof KtProperty property)) {
                    continue;
                }
                if (constructor != null && property.getInitializer() != null) {
                    resolveBody(constructor, property.getInitializer(), type, file, scope);
                }
                KtExpression delegate = property.getDelegateExpression();
                if (delegate == null) {
                    continue;
                }
                BehaviouralNode accessor = memberOf(type, null, property);
                if (accessor != null) {
                    resolveBody(accessor, delegate, type, file, scope);
                }
            }
        }

        /**
         * The member of the model that carries the code of the construction
         * of a type.
         *
         * @param declaration the type, as it was written
         * @return the constructor of the type, or null when it has none
         */
        private BehaviouralNode constructionMember(KtClassOrObject declaration) {
            BehaviouralNode constructor = memberByDeclaration.get(declaration);
            if (constructor != null) {
                return constructor;
            }
            // A class that declares only secondary constructors has no
            // primary one, and the object is built in the constructor that
            // the class writes down.
            for (KtDeclaration member : declaration.getDeclarations()) {
                if (member instanceof KtSecondaryConstructor secondary) {
                    return memberByDeclaration.get(secondary);
                }
            }
            return null;
        }

        /**
         * Records the types that the signature of a function names.
         */
        private void resolveSignature(KtNamedFunction function,
                                      TypeNode owner,
                                      PackageNode pkg,
                                      KtFile file,
                                      KotlinResolver.FileScope scope) {
            BehaviouralNode node = memberOf(owner, pkg, function);
            if (node == null) {
                return;
            }
            for (KtParameter parameter : function.getValueParameters()) {
                KotlinResolver.Resolution resolution =
                        resolver.resolve(parameter.getTypeReference(), scope);
                recordTypeReference(node, resolution, parameter.getTypeReference(), scope);
            }
            KtTypeReference receiver = function.getReceiverTypeReference();
            if (receiver != null) {
                // The receiver of an extension function is a type the function
                // depends on.
                KotlinResolver.Resolution resolution = resolver.resolve(receiver, scope);
                recordTypeReference(node, resolution, receiver, scope);
            }
            KtTypeReference result = function.getTypeReference();
            if (result != null) {
                KotlinResolver.Resolution resolution = resolver.resolve(result, scope);
                recordTypeReference(node, resolution, result, scope);
                // The type a function returns is a dependency of the member on
                // it, and the model keeps it as a fact of its own.
                if (resolution.type() != null) {
                    node.setReturnTypeFqn(resolution.type().fqn());
                }
            }
            resolveBody(node, function.getBodyExpression(), owner, file, scope);
        }

        /**
         * Records the types that the signature of a constructor names.
         */
        private void resolveSignature(KtSecondaryConstructor constructor,
                                      TypeNode owner,
                                      PackageNode pkg,
                                      KtFile file,
                                      KotlinResolver.FileScope scope) {
            BehaviouralNode node = memberOf(owner, pkg, constructor);
            if (node == null) {
                return;
            }
            for (KtParameter parameter : constructor.getValueParameters()) {
                KotlinResolver.Resolution resolution =
                        resolver.resolve(parameter.getTypeReference(), scope);
                recordTypeReference(node, resolution, parameter.getTypeReference(), scope);
            }
            resolveBody(node, constructor.getBodyExpression(), owner, file, scope);
        }

        /**
         * Records the type of a property and the access it performs.
         */
        private void resolvePropertySignature(KtProperty property,
                                              TypeNode owner,
                                              PackageNode pkg,
                                              KtFile file,
                                              KotlinResolver.FileScope scope) {
            KtTypeReference reference = property.getTypeReference();
            KotlinResolver.Resolution resolution = resolver.resolve(reference, scope);
            TypeNode fieldType = resolution.type();
            if (fieldType != null && owner != null) {
                StructuralNode field = builder.fieldByFqn(owner.fqn() + "." + property.getName());
                if (field != null) {
                    field.setTypeFqn(fieldType.fqn());
                }
                builder.countReference(ReferenceKind.TYPE, true);
                builder.recordReference(owner, fieldType);
            } else if (owner == null) {
                StructuralNode field = builder.fieldByFqn(pkg.fqn() + "." + property.getName());
                if (field != null && fieldType != null) {
                    field.setTypeFqn(fieldType.fqn());
                    builder.countReference(ReferenceKind.TYPE, true);
                    builder.recordReference(pkg, fieldType);
                } else {
                    countUnresolved(ReferenceKind.TYPE, reference, resolution, scope);
                }
            } else {
                countUnresolved(ReferenceKind.TYPE, reference, resolution, scope);
            }
        }

        /**
         * Records the accesses and the calls that a body performs.
         */
        private void resolveBody(BehaviouralNode node,
                                 KtExpression body,
                                 TypeNode owner,
                                 KtFile file,
                                 KotlinResolver.FileScope scope) {
            if (body == null) {
                return;
            }
            for (KtNameReferenceExpression name : namesOf(body)) {
                KotlinResolver.PropertyAccess access = resolver.resolveProperty(name);
                if (access == null) {
                    // The name is not the property of a type of the project:
                    // it is a function, a type or a name of another library.
                    // The frontend never looked for it in the model.
                    continue;
                }
                countFieldAccess(access, name, file);
                builder.recordAccess(node, access.owner(), access.name(), owner, true);
                node.addReferencedType(access.owner().fqn());
                if (access.owner() != owner) {
                    builder.recordReference(node, access.owner());
                }
            }
            for (KtCallExpression call : callsOf(body)) {
                recordCallOf(node, resolver.resolveCall(call), owner, file, call);
            }
            for (KtBinaryExpression binary : binariesOf(body)) {
                // An operator call is a binary expression and not a call
                // expression: it reaches the function that carries the
                // operator, and it is a call like any other.
                recordCallOf(node, resolver.resolveOperator(binary), owner, file, binary);
            }
        }

        /**
         * Records a call that a body makes.
         *
         * @param node    the member that makes the call
         * @param info    what the call reaches, null when the compiler does
         *                not know
         * @param owner   the type the member belongs to
         * @param file    the file the call stands in
         * @param element the expression the call was written as
         */
        private void recordCallOf(BehaviouralNode node,
                                  KotlinResolver.CallInfo info,
                                  TypeNode owner,
                                  KtFile file,
                                  KtElement element) {
            if (info == null) {
                return;
            }
            String targetFqn = info.declaringFqn() == null
                    ? null
                    : info.declaringFqn() + "." + info.name() + "(" + info.parameterCount() + ")";
            if (targetFqn == null) {
                // The call reaches a function of another library. The
                // frontend never looked for it in the model, so it is
                // not a reference of the project.
                return;
            }
            countCall(info, targetFqn, file, element);
            builder.recordCall(node, targetFqn, info.declaringFqn());
            if (info.declaringType() != null) {
                node.addReferencedType(info.declaringFqn());
                if (info.declaringType() != owner) {
                    builder.recordReference(node, info.declaringType());
                }
            }
        }

        /**
         * Counts an access to an attribute.
         *
         * <p>The name was bound to a property of a type of the project, so
         * the frontend looked for that property in the model. It is found
         * when the model holds the attribute, and it is a gap in the model
         * when the model does not hold it.
         *
         * @param access the property the name was bound to
         * @param name   the name as it was written
         * @param file   the file the name stands in
         */
        private void countFieldAccess(KotlinResolver.PropertyAccess access,
                                      KtNameReferenceExpression name,
                                      KtFile file) {
            String fqn = access.owner().fqn() + "." + access.name();
            if (builder.fieldByFqn(fqn) != null) {
                builder.countReference(ReferenceKind.FIELD, true);
                return;
            }
            builder.countUnresolved(ReferenceKind.FIELD,
                    pathOf(file),
                    lineOf(file, name),
                    access.name());
        }

        /**
         * Counts a call to a member.
         *
         * <p>The call was bound to a member of the project, so the frontend
         * looked for that member in the model. It is found when the model
         * holds it, and it is a gap in the model when the model does not
         * hold it.
         *
         * @param info      what the call reaches
         * @param targetFqn the qualified name of the member in the model
         * @param call      the call as it was written
         * @param file      the file the call stands in
         */
        private void countCall(KotlinResolver.CallInfo info,
                               String targetFqn,
                               KtFile file,
                               KtElement element) {
            if (builder.holdsMember(targetFqn)) {
                builder.countReference(ReferenceKind.CALL, true);
                return;
            }
            builder.countUnresolved(ReferenceKind.CALL,
                    pathOf(file),
                    lineOf(file, element),
                    info.name());
        }
        /**
         * Records that an entity names a type.
         */
        private void recordTypeReference(BehaviouralNode node,
                                         KotlinResolver.Resolution resolution,
                                         KtTypeReference reference,
                                         KotlinResolver.FileScope scope) {
            if (resolution.type() != null) {
                builder.countReference(ReferenceKind.TYPE, true);
                node.addReferencedType(resolution.type().fqn());
                if (node.owner() != resolution.type()) {
                    builder.recordReference(node, resolution.type());
                }
                return;
            }
            countUnresolved(ReferenceKind.TYPE, reference, resolution, scope);
        }

        /**
         * Counts a reference that was not resolved, when it is a gap.
         *
         * <p>A name that belongs to the standard library or to another library
         * is not a gap: the model of the project does not hold it and never
         * did. A name that the project declares and that the reference does
         * not reach is a gap, and it is counted as one.
         *
         * @param kind       the kind of the reference
         * @param reference  the reference as the source wrote it
         * @param resolution what the reference resolved to
         * @param scope      the scope the reference stands in
         */
        private void countUnresolved(ReferenceKind kind,
                                     KtTypeReference reference,
                                     KotlinResolver.Resolution resolution,
                                     KotlinResolver.FileScope scope) {
            if (resolution.known()) {
                // The compiler knows the type and it is not one of the project.
                return;
            }
            String simple = KotlinResolver.simpleNameOf(reference);
            if (simple == null || KotlinResolver.isAmbient(simple)) {
                return;
            }
            if (!scope.expectedTypes().contains(simple)) {
                return;
            }
            builder.countUnresolved(kind,
                    fileOf(scope),
                    lineOf(scope, reference),
                    simple);
        }

        /** The file a reference stands in, null when it is not known. */
        private String fileOf(KotlinResolver.FileScope scope) {
            if (scope == null) {
                return null;
            }
            return pathOf(scope.file());
        }

        /** The path of a file, null when it is not known. */
        private String pathOf(KtFile file) {
            if (file == null) {
                return null;
            }
            Path path = session.pathOf(file);
            return path == null ? null : path.toString();
        }

        /** The line a reference stands on, 0 when it is not known. */
        private int lineOf(KotlinResolver.FileScope scope, KtElement element) {
            if (scope == null || element == null) {
                return 0;
            }
            int line = lineOf(scope.file(), element);
            return line > 0 ? line : 0;
        }

        // ---- the global variables ----------------------------------------------

        /**
         * Records the global variables that the members of the types read.
         *
         * <p>A global variable is one that belongs to no type: it stands at
         * file scope in a package. A member may read the global of its own
         * package and the global of another package, so every global of the
         * project is looked at.
         *
         * <p>The pass comes after the members are registered, because a
         * global is only known when the file that declares it has been read,
         * and a file of another package may be read after the file of the
         * member that reads it.
         */
        private void resolveGlobalAccesses() {
            List<StructuralNode> globals = builder.globals();
            if (globals.isEmpty()) {
                return;
            }
            for (KtFile file : session.files()) {
                for (KtDeclaration declaration : file.getDeclarations()) {
                    if (declaration instanceof KtClassOrObject classOrObject) {
                        resolveGlobalAccessesOf(classOrObject, globals);
                    }
                }
            }
        }

        /**
         * Records the global variables that the members of a type read.
         *
         * @param declaration the type, as it was written
         * @param globals     the global variables of the project
         */
        private void resolveGlobalAccessesOf(KtClassOrObject declaration,
                                             List<StructuralNode> globals) {
            // The body of a constructor is the initialiser blocks of its type.
            BehaviouralNode constructor = memberByDeclaration.get(declaration);
            if (constructor != null) {
                for (KtAnonymousInitializer initializer : declaration.getAnonymousInitializers()) {
                    recordGlobalAccesses(constructor, initializer, initializer.getBody(), globals);
                }
            }
            for (KtDeclaration member : declaration.getDeclarations()) {
                if (member instanceof KtNamedFunction function) {
                    recordGlobalAccesses(memberByDeclaration.get(function), function,
                            function.getBodyExpression(), globals);
                } else if (member instanceof KtSecondaryConstructor secondary) {
                    recordGlobalAccesses(memberByDeclaration.get(secondary), secondary,
                            secondary.getBodyExpression(), globals);
                } else if (member instanceof KtProperty property) {
                    KtPropertyAccessor getter = property.getGetter();
                    if (getter != null) {
                        recordGlobalAccesses(memberByDeclaration.get(getter), getter,
                                getter.getBodyExpression(), globals);
                    }
                    KtPropertyAccessor setter = property.getSetter();
                    if (setter != null) {
                        recordGlobalAccesses(memberByDeclaration.get(setter), setter,
                                setter.getBodyExpression(), globals);
                    }
                } else if (member instanceof KtClassOrObject nested) {
                    resolveGlobalAccessesOf(nested, globals);
                }
            }
        }

        /**
         * Records the global variables that one body reads.
         *
         * <p>Only the body of the member is read: the name of a parameter or
         * the name of a type is not a read of a global.
         *
         * @param member      the member the body belongs to
         * @param declaration the declaration the body belongs to
         * @param body        the body of the member
         * @param globals     the global variables of the project
         */
        private void recordGlobalAccesses(BehaviouralNode member,
                                          KtElement declaration,
                                          KtExpression body,
                                          List<StructuralNode> globals) {
            if (member == null || body == null) {
                return;
            }
            if (member.owner() == null) {
                // A function of a package belongs to no type: it is not a
                // member of a type, and the measures of a type do not count it.
                return;
            }
            String text = body.getText();
            if (text == null || text.isEmpty()) {
                return;
            }
            Set<StructuralNode> mentioned = GlobalAccessScanner.mentioned(globals, text);
            if (mentioned.isEmpty()) {
                return;
            }
            Set<String> locals = localNamesOf(declaration, body);
            for (StructuralNode global : mentioned) {
                if (locals.contains(global.simpleName())) {
                    // A local variable of the member hides the global that has
                    // the same name: the body reads the local one.
                    continue;
                }
                builder.recordGlobalAccess(member, global);
            }
        }

        /**
         * The names that a member declares, the ones that hide a global.
         *
         * <p>The parameters of the member and everything that its body
         * declares are the names that the body reads instead of the globals
         * of the project.
         *
         * @param declaration the declaration the body belongs to
         * @param body        the body of the member
         * @return the names that the body declares
         */
        private Set<String> localNamesOf(KtElement declaration, KtExpression body) {
            Set<String> names = new LinkedHashSet<>();
            if (declaration instanceof KtFunction function) {
                for (KtParameter parameter : function.getValueParameters()) {
                    addName(names, parameter.getName());
                }
            } else if (declaration instanceof KtPropertyAccessor accessor) {
                for (KtParameter parameter : accessor.getValueParameters()) {
                    addName(names, parameter.getName());
                }
                if (accessor.isSetter()) {
                    // The compiler gives the setter a parameter that is called
                    // value, whether it is written down or not.
                    names.add("value");
                }
            }
            collectLocalNames(body, names);
            return names;
        }

        /**
         * Collects the names that a body declares.
         *
         * @param element the element to walk
         * @param names   the names that were found so far
         */
        private void collectLocalNames(PsiElement element, Set<String> names) {
            if (element == null) {
                return;
            }
            if (element instanceof KtProperty property && property.isLocal()) {
                addName(names, property.getName());
            } else if (element instanceof KtParameter parameter) {
                addName(names, parameter.getName());
            } else if (element instanceof KtDestructuringDeclarationEntry entry) {
                addName(names, entry.getName());
            } else if (element instanceof KtNamedFunction function && function.isLocal()) {
                addName(names, function.getName());
            } else if (element instanceof KtClassOrObject object && object.isLocal()) {
                addName(names, object.getName());
            }
            for (PsiElement child = element.getFirstChild(); child != null;
                    child = child.getNextSibling()) {
                collectLocalNames(child, names);
            }
        }

        private void addName(Set<String> names, String name) {
            if (name != null && !name.isEmpty()) {
                names.add(name);
            }
        }

        // ---- the members of the model -----------------------------------------

        /**
         * The member of the model that a declaration produced.
         */
        private BehaviouralNode memberOf(TypeNode owner, PackageNode pkg, KtDeclaration declaration) {
            if (declaration instanceof KtNamedFunction function) {
                String fqn = (owner == null ? pkg.fqn() : owner.fqn()) + "." + function.getName()
                        + "(" + function.getValueParameters().size() + ")";
                return builder.methodByFqn(fqn);
            }
            if (declaration instanceof KtSecondaryConstructor constructor) {
                String fqn = owner.fqn() + "." + owner.simpleName()
                        + "(" + constructor.getValueParameters().size() + ")";
                return builder.methodByFqn(fqn);
            }
            if (declaration instanceof KtProperty property) {
                // A property is not a member of the model: the member that
                // carries its code is the accessor the compiler writes for
                // it.
                return owner == null ? null : accessorOf(owner, property);
            }
            return null;
        }

        /**
         * The accessor that the compiler writes for a property.
         *
         * @param owner    the type that holds the property
         * @param property the property
         * @return the member of the model, or null when there is none
         */
        private BehaviouralNode accessorOf(TypeNode owner, KtProperty property) {
            String name = property.getName();
            if (owner == null || name == null) {
                return null;
            }
            return builder.methodByFqn(owner.fqn() + ".get" + capitalize(name) + "(0)");
        }

        /**
         * The type of a written type reference.
         */
        private TypeNode resolveTypeOf(KtTypeReference reference,
                                       KotlinResolver.FileScope scope) {
            return resolver.resolve(reference, scope).type();
        }

        /**
         * The type of a parameter, as it is written when it is not one of the
         * project.
         */
        private String parameterType(KtParameter parameter, KotlinResolver.FileScope scope) {
            return typeNameOf(parameter.getTypeReference(), scope);
        }

        /**
         * The name of a written type, as it is written when it is not one of
         * the project.
         *
         * @param reference the type as it was written
         * @param scope     the file the type was written in
         * @return the name of the type, or null when there is no type
         */
        private String typeNameOf(KtTypeReference reference, KotlinResolver.FileScope scope) {
            if (reference == null) {
                return null;
            }
            TypeNode type = resolveTypeOf(reference, scope);
            if (type != null) {
                return type.fqn();
            }
            String simple = KotlinResolver.simpleNameOf(reference);
            return simple != null ? simple : reference.getText();
        }

        // ---- the shape of a member --------------------------------------------

        /**
         * Records the syntactic shape of a member: the depth of its nesting,
         * the chains of calls it performs and the signatures of its lines.
         */
        private void describeBody(BehaviouralNode node,
                                  KtExpression body,
                                  KtFile file,
                                  int beginLine,
                                  int endLine) {
            node.setMaxNestingDepth(KotlinMetrics.nesting(body));
            for (List<String> chain : callChainsOf(body)) {
                node.addCallChain(chain);
            }
            recordSourceLines(node, file, beginLine, endLine);
        }

        /**
         * The chains of calls that a body performs.
         *
         * <p>A chain is a call that is made on the result of another call, as
         * in {@code a.b().c()}. Such a chain spreads one request over several
         * objects, which is what the core counts as a message chain.
         */
        private List<List<String>> callChainsOf(KtExpression body) {
            List<List<String>> chains = new ArrayList<>();
            if (body == null) {
                return chains;
            }
            for (KtDotQualifiedExpression qualified : qualifiedsOf(body)) {
                if (!(qualified.getSelectorExpression() instanceof KtCallExpression)) {
                    continue;
                }
                if (isPartOfLongerChain(qualified)) {
                    continue;
                }
                List<String> chain = chainOf(qualified);
                if (chain != null && chain.size() > 1) {
                    chains.add(chain);
                }
            }
            return chains;
        }

        /**
         * The qualified names of the calls of the chain that ends in the given
         * qualified expression.
         *
         * <p>Kotlin writes a call on a receiver as a qualified expression whose
         * selector is the call, so the chain is a nest of qualified
         * expressions: the outermost one holds the last call of the chain and
         * the one before it as its receiver.
         */
        private List<String> chainOf(KtDotQualifiedExpression qualified) {
            List<String> chain = new ArrayList<>();
            KtExpression current = qualified;
            while (current instanceof KtDotQualifiedExpression link
                    && link.getSelectorExpression() instanceof KtCallExpression call) {
                String name = qualifiedNameOf(call);
                if (name == null) {
                    // One unresolved call leaves the whole chain unknown.
                    return null;
                }
                chain.add(0, name);
                KtExpression receiver = link.getReceiverExpression();
                if (receiver instanceof KtCallExpression last) {
                    String lastName = qualifiedNameOf(last);
                    if (lastName == null) {
                        return null;
                    }
                    chain.add(0, lastName);
                    return chain;
                }
                current = receiver;
            }
            return chain;
        }

        /**
         * The qualified name of a called member.
         */
        private String qualifiedNameOf(KtCallExpression call) {
            KotlinResolver.CallInfo info = resolver.resolveCall(call);
            if (info == null) {
                return null;
            }
            return info.declaringFqn() == null
                    ? info.name()
                    : info.declaringFqn() + "." + info.name();
        }

        /**
         * Whether the given qualified expression is only part of a chain that
         * starts further out.
         */
        private boolean isPartOfLongerChain(KtDotQualifiedExpression qualified) {
            PsiElement parent = qualified.getParent();
            return parent instanceof KtDotQualifiedExpression outer
                    && outer.getSelectorExpression() instanceof KtCallExpression;
        }

        /**
         * Records the signatures of the lines of a member.
         */
        private void recordSourceLines(BehaviouralNode node, KtFile file, int beginLine, int endLine) {
            List<String> lines = session.linesOf(file);
            if (lines.isEmpty() || beginLine < 1) {
                return;
            }
            int from = Math.min(beginLine - 1, lines.size());
            int to = Math.min(endLine, lines.size());
            if (to <= from) {
                return;
            }
            for (String signature : LineSignature.ofBody(lines.subList(from, to),
                    CommentStyle.C_LIKE)) {
                node.addSourceLineHash(signature);
            }
        }

        // ---- the lines --------------------------------------------------------

        /** The line a declaration starts on. */
        private int lineOf(KtFile file, KtElement element) {
            return element == null ? -1 : lineOf(file, element.getTextOffset());
        }

        /** The last line a declaration reaches. */
        private int lineOf(KtFile file, KtElement element, boolean last) {
            if (element == null) {
                return -1;
            }
            int offset = last ? element.getTextRange().getEndOffset() - 1 : element.getTextOffset();
            return lineOf(file, offset);
        }

        /** The line an offset falls on. */
        private int lineOf(KtFile file, int offset) {
            return session.lineOf(file, offset);
        }

        private KotlinResolver.FileScope scopeOfFile(KtFile file) {
            return scopes.get(file);
        }

        // ---- the tree ---------------------------------------------------------

        /** Every name that a body mentions. */
        private List<KtNameReferenceExpression> namesOf(KtExpression body) {
            List<KtNameReferenceExpression> names = new ArrayList<>();
            collect(body, names, null);
            return names;
        }

        /** Every call that a body performs. */
        private List<KtCallExpression> callsOf(KtExpression body) {
            List<KtCallExpression> calls = new ArrayList<>();
            collect(body, null, calls);
            return calls;
        }

        /** Every operator expression of a body. */
        private List<KtBinaryExpression> binariesOf(KtExpression body) {
            List<KtBinaryExpression> binaries = new ArrayList<>();
            for (PsiElement element : elementsOf(body)) {
                if (element instanceof KtBinaryExpression binary) {
                    binaries.add(binary);
                }
            }
            return binaries;
        }

        /** Every qualified expression of a body. */
        private List<KtDotQualifiedExpression> qualifiedsOf(KtExpression body) {
            List<KtDotQualifiedExpression> qualifieds = new ArrayList<>();
            for (PsiElement element : elementsOf(body)) {
                if (element instanceof KtDotQualifiedExpression qualified) {
                    qualifieds.add(qualified);
                }
            }
            return qualifieds;
        }

        /** Every element of a body. */
        private List<PsiElement> elementsOf(KtExpression body) {
            List<PsiElement> elements = new ArrayList<>();
            collectElements(body, elements);
            return elements;
        }

        private void collectElements(PsiElement element, List<PsiElement> elements) {
            if (element == null) {
                return;
            }
            elements.add(element);
            for (PsiElement child = element.getFirstChild(); child != null;
                    child = child.getNextSibling()) {
                collectElements(child, elements);
            }
        }

        private void collect(PsiElement element,
                             List<KtNameReferenceExpression> names,
                             List<KtCallExpression> calls) {
            if (element == null) {
                return;
            }
            if (names != null && element instanceof KtNameReferenceExpression name) {
                names.add(name);
            }
            if (calls != null && element instanceof KtCallExpression call) {
                calls.add(call);
            }
            for (PsiElement child = element.getFirstChild(); child != null;
                    child = child.getNextSibling()) {
                collect(child, names, calls);
            }
        }

        // ---- the visibility ----------------------------------------------------

        /**
         * Whether a member is visible outside of its class.
         *
         * <p>Kotlin is public unless it says otherwise, so only the three
         * modifiers that narrow the visibility make a member private.
         */
        private boolean isPublic(KtModifierListOwner owner) {
            if (owner.getModifierList() == null) {
                return true;
            }
            return !owner.getModifierList().hasModifier(KtTokens.PRIVATE_KEYWORD)
                    && !owner.getModifierList().hasModifier(KtTokens.INTERNAL_KEYWORD)
                    && !owner.getModifierList().hasModifier(KtTokens.PROTECTED_KEYWORD);
        }

        /**
         * The visibility of a declaration in Kotlin.
         *
         * <p>Kotlin has four levels. A declaration that states no modifier is
         * public, an internal one is visible inside its module, a protected
         * one inside the subclasses of its owner, and a private one inside
         * its owner alone.
         *
         * @param owner the declaration as it was written
         * @return the level of the declaration
         */
        private Visibility visibilityOf(KtModifierListOwner owner) {
            if (owner.getModifierList() == null) {
                return Visibility.PUBLIC;
            }
            if (owner.getModifierList().hasModifier(KtTokens.PRIVATE_KEYWORD)) {
                return Visibility.PRIVATE;
            }
            if (owner.getModifierList().hasModifier(KtTokens.PROTECTED_KEYWORD)) {
                return Visibility.PROTECTED;
            }
            if (owner.getModifierList().hasModifier(KtTokens.INTERNAL_KEYWORD)) {
                return Visibility.PACKAGE;
            }
            return Visibility.PUBLIC;
        }
    }

    /** Uppercases the first character of an identifier. */
    private static String capitalize(String name) {
        if (name == null || name.isEmpty()) {
            return name;
        }
        return Character.toUpperCase(name.charAt(0)) + name.substring(1);
    }
}
