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

package io.github.maijunsec.archanalyzer.java;

import com.github.javaparser.JavaParser;
import com.github.javaparser.ParseResult;
import com.github.javaparser.ParserConfiguration;
import com.github.javaparser.Problem;
import com.github.javaparser.ast.CompilationUnit;
import com.github.javaparser.ast.ImportDeclaration;
import com.github.javaparser.ast.Modifier;
import com.github.javaparser.ast.Node;
import com.github.javaparser.ast.NodeList;
import com.github.javaparser.ast.PackageDeclaration;
import com.github.javaparser.ast.nodeTypes.NodeWithArguments;
import com.github.javaparser.ast.nodeTypes.NodeWithModifiers;
import com.github.javaparser.ast.body.AnnotationDeclaration;
import com.github.javaparser.ast.body.BodyDeclaration;
import com.github.javaparser.ast.body.ClassOrInterfaceDeclaration;
import com.github.javaparser.ast.body.CompactConstructorDeclaration;
import com.github.javaparser.ast.body.ConstructorDeclaration;
import com.github.javaparser.ast.body.EnumConstantDeclaration;
import com.github.javaparser.ast.body.EnumDeclaration;
import com.github.javaparser.ast.body.FieldDeclaration;
import com.github.javaparser.ast.body.InitializerDeclaration;
import com.github.javaparser.ast.body.MethodDeclaration;
import com.github.javaparser.ast.body.RecordDeclaration;
import com.github.javaparser.ast.body.TypeDeclaration;
import com.github.javaparser.ast.body.VariableDeclarator;
import com.github.javaparser.ast.expr.Expression;
import com.github.javaparser.ast.expr.FieldAccessExpr;
import com.github.javaparser.ast.expr.InstanceOfExpr;
import com.github.javaparser.ast.expr.MethodCallExpr;
import com.github.javaparser.ast.expr.MethodReferenceExpr;
import com.github.javaparser.ast.expr.NameExpr;
import com.github.javaparser.ast.expr.ObjectCreationExpr;
import com.github.javaparser.ast.expr.PatternExpr;
import com.github.javaparser.ast.expr.RecordPatternExpr;
import com.github.javaparser.ast.expr.TypePatternExpr;
import com.github.javaparser.ast.expr.VariableDeclarationExpr;
import com.github.javaparser.ast.stmt.BlockStmt;
import com.github.javaparser.ast.stmt.SwitchEntry;
import com.github.javaparser.ast.stmt.TryStmt;
import com.github.javaparser.ast.type.ClassOrInterfaceType;
import com.github.javaparser.ast.type.Type;
import com.github.javaparser.ast.body.Parameter;
import com.github.javaparser.resolution.MethodUsage;
import com.github.javaparser.resolution.declarations.ResolvedConstructorDeclaration;
import com.github.javaparser.resolution.declarations.ResolvedFieldDeclaration;
import com.github.javaparser.resolution.declarations.ResolvedMethodDeclaration;
import com.github.javaparser.resolution.declarations.ResolvedMethodLikeDeclaration;
import com.github.javaparser.resolution.declarations.ResolvedReferenceTypeDeclaration;
import com.github.javaparser.resolution.types.ResolvedReferenceType;
import com.github.javaparser.resolution.types.ResolvedType;
import com.github.javaparser.symbolsolver.JavaSymbolSolver;
import com.github.javaparser.symbolsolver.resolution.typesolvers.CombinedTypeSolver;
import com.github.javaparser.symbolsolver.resolution.typesolvers.JavaParserTypeSolver;
import com.github.javaparser.symbolsolver.resolution.typesolvers.ReflectionTypeSolver;
import io.github.maijunsec.archanalyzer.core.detection.Baseline;
import io.github.maijunsec.archanalyzer.core.detection.BaselineLoader;
import io.github.maijunsec.archanalyzer.core.detection.Rule;
import io.github.maijunsec.archanalyzer.core.detection.RuleLoader;
import io.github.maijunsec.archanalyzer.core.frontend.FrontendException;
import io.github.maijunsec.archanalyzer.core.frontend.LineSignature;
import io.github.maijunsec.archanalyzer.core.frontend.SourceLines;
import io.github.maijunsec.archanalyzer.core.frontend.ParseRequest;
import io.github.maijunsec.archanalyzer.core.frontend.SourceExclusions;
import io.github.maijunsec.archanalyzer.core.frontend.SourceFrontend;
import io.github.maijunsec.archanalyzer.core.model.BehaviouralNode;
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
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * The Java frontend: parses Java sources with JavaParser and projects them onto the
 * language-agnostic core model.
 *
 * <p>Parsing happens in three passes. The first registers every type, the second
 * registers every field and method, and the third resolves references. Splitting
 * the work this way removes the ordering problem that a single pass would have,
 * because by the time references are resolved every declaration already exists.
 */
public final class JavaParserFrontend implements SourceFrontend {

    /** The name the model gives to the package that Java calls the default package. */
    private static final String DEFAULT_PACKAGE = "(default)";

    /** Maps a declaration to the model node it produced, across passes. */
    private final Map<TypeDeclaration<?>, TypeNode> typeByDeclaration = new IdentityHashMap<>();
    private final Map<Node, BehaviouralNode> methodByDeclaration = new IdentityHashMap<>();
    /** The lines of the analyzed source files, read once per file. */
    private final Map<String, List<String>> sourceLines = new HashMap<>();

    @Override
    public String languageId() { return "java"; }

    /**
     * The rules that fit Java.
     *
     * <p>They live in the core, because the conventions of Java are the ones
     * the core was written for.
     */
    @Override
    public List<Rule> defaultRules() {
        return defaultRules(BaselineLoader.bundled());
    }

    /**
     * The rules of Java, resolved against a baseline.
     *
     * @param baseline the thresholds the conditions refer to
     * @return the rules of this frontend
     */
    @Override
    public List<Rule> defaultRules(Baseline baseline) {
        try {
            List<Rule> rules = new ArrayList<>();
            rules.addAll(RuleLoader.loadResource("/rules/class-flaws.yml", baseline));
            rules.addAll(RuleLoader.loadResource("/rules/method-flaws.yml", baseline));
            rules.addAll(RuleLoader.loadResource("/rules/package-flaws.yml", baseline));
            return rules;
        } catch (IOException ex) {
            throw new FrontendException("could not read the rules of the Java frontend", ex);
        }
    }

    @Override
    public String displayName() { return "Java"; }

    @Override
    public SystemModel parse(ParseRequest request) {
        List<Path> sourceFiles = collectSourceFiles(request);
        if (sourceFiles.isEmpty()) {
            throw new FrontendException("no Java source files found under " + request.sourceRoots());
        }

        SystemModel model = new SystemModel("java-analysis");
        // The frontend looks for the four kinds of reference that every
        // frontend looks for, so that the accuracy audit can tell "nothing was
        // found" from "nothing was looked for". The accesses to global data
        // are not among them: Java has no global variable, so there is
        // nothing to look for.
        model.declareStandardReferenceKinds();
        JavaModelBuilder builder = new JavaModelBuilder(model);

        CombinedTypeSolver typeSolver = buildTypeSolver(request);
        JavaParser parser = new JavaParser(buildParserConfiguration(typeSolver));
        List<CompilationUnit> units = new ArrayList<>();
        for (Path file : sourceFiles) {
            try {
                ParseResult<CompilationUnit> result = parser.parse(file);
                if (result.getResult().isPresent()) {
                    units.add(result.getResult().get());
                }
                // The problems are reported in every case, and not only when
                // the file could not be read at all: a file that the parser
                // understood in part holds fewer types than it should, and a
                // report that does not say so describes a smaller program
                // than the one that was analysed.
                reportProblems(file, result.getProblems());
            } catch (IOException ex) {
                throw new FrontendException("failed to read " + file, ex);
            }
        }

        // The symbol solver looks for a type at the place its package says:
        // <root>/<the package as a path>/<the name of the type>.java. A
        // repository whose modules live in their own directories - the normal
        // case for a build with more than one module - has no such root, so
        // the solver cannot name a type of the project and every reference to
        // it is counted as a gap. The roots are known once the files are
        // parsed, and the resolution of the references comes after the parse,
        // so they can be added then.
        addPackageRoots(typeSolver, units, request);

        for (CompilationUnit unit : units) {
            registerTypes(unit, builder);
        }
        for (CompilationUnit unit : units) {
            registerMembers(unit, builder);
        }
        for (CompilationUnit unit : units) {
            resolveReferences(unit, builder, model);
        }

        linkPackageDependencies(model, builder);
        return model;
    }

    /** The type solver of the symbol solver. */
    private CombinedTypeSolver buildTypeSolver(ParseRequest request) {
        CombinedTypeSolver typeSolver = new CombinedTypeSolver();
        typeSolver.add(new ReflectionTypeSolver(false));
        for (Path root : request.sourceRoots()) {
            if (Files.isDirectory(root)) {
                typeSolver.add(new JavaParserTypeSolver(root));
            }
        }
        for (Path entry : request.classpath()) {
            if (Files.isDirectory(entry) || Files.isRegularFile(entry)) {
                typeSolver.add(new JavaParserTypeSolver(entry));
            }
        }
        return typeSolver;
    }

    /**
     * The parser of the frontend reads the newest Java the parser knows.
     *
     * <p>A file that the parser cannot read is a file whose types the
     * model does not hold, and every reference to one of them is counted as
     * a gap of the model. The unnamed variable of Java 22 - "for (int _
     * : items)" - is a keyword that the older levels refuse, and the JDK of
     * Java 25 uses it, so the file that holds it was lost whole, with
     * every type it names.
     */
    private ParserConfiguration buildParserConfiguration(CombinedTypeSolver typeSolver) {
        return new ParserConfiguration()
                .setLanguageLevel(ParserConfiguration.LanguageLevel.BLEEDING_EDGE)
                .setSymbolResolver(new JavaSymbolSolver(typeSolver))
                .setAttributeComments(false);
    }

    /**
     * The directories under which the packages of the parsed files live.
     *
     * <p>The symbol solver looks for a type at the place its package says, so
     * it needs a root for every package the project holds. The package of a
     * file is known once the file is parsed, and the root follows from it:
     * the directory of the file, as many levels up as the package has parts.
     */
    private void addPackageRoots(CombinedTypeSolver typeSolver,
                                 List<CompilationUnit> units,
                                 ParseRequest request) {
        Set<Path> known = new LinkedHashSet<>();
        for (Path root : request.sourceRoots()) {
            known.add(root.toAbsolutePath().normalize());
        }
        for (CompilationUnit unit : units) {
            Path root = packageRootOf(unit);
            if (root != null && known.add(root)) {
                typeSolver.add(new JavaParserTypeSolver(root));
            }
        }
    }

    /**
     * The directory under which the package of a file lives.
     *
     * @param unit the parsed file
     * @return the directory, or null when the file has none
     */
    private Path packageRootOf(CompilationUnit unit) {
        Optional<PackageDeclaration> declaration = unit.getPackageDeclaration();
        String file = unit.getStorage().map(s -> s.getPath().toString()).orElse(null);
        if (file == null) {
            return null;
        }
        Path directory = Path.of(file).toAbsolutePath().normalize().getParent();
        if (directory == null || !Files.isDirectory(directory)) {
            return null;
        }
        if (declaration.isEmpty()) {
            // A file of the default package declares no package, so it has
            // no package path to strip: the directory that holds it is the
            // root under which the solver has to look for it. Without this
            // the solver is given no root for the default package at all,
            // and every reference to a type of the default package is
            // counted as a gap of the model.
            return directory;
        }
        int parts = declaration.get().getNameAsString().split("\\.").length;
        for (int i = 0; i < parts && directory != null; i++) {
            directory = directory.getParent();
        }
        if (directory == null || !Files.isDirectory(directory)) {
            return null;
        }
        return directory;
    }

    private List<Path> collectSourceFiles(ParseRequest request) {
        List<Path> files = new ArrayList<>();
        for (Path root : request.sourceRoots()) {
            if (!Files.isDirectory(root)) {
                continue;
            }
            try (Stream<Path> stream = Files.walk(root)) {
                stream.filter(Files::isRegularFile)
                       .filter(path -> path.toString().endsWith(".java"))
                       .filter(path -> !isExcluded(path, request))
                       .sorted(Comparator.comparing(Path::toString))
                       .forEach(files::add);
            } catch (IOException ex) {
                throw new FrontendException("failed to scan " + root, ex);
            }
        }
        return files;
    }

    private boolean isExcluded(Path path, ParseRequest request) {
        return SourceExclusions.isExcluded(path, request.excludes());
    }

    private void reportProblems(Path file, List<Problem> problems) {
        problems.stream()
                .limit(5)
                .forEach(p -> System.err.println("[parse problem] " + file + ": " + p.getMessage()));
    }

    // ---- pass 1: type declarations ------------------------------------------

    private void registerTypes(CompilationUnit unit, JavaModelBuilder builder) {
        PackageNode pkg = packageOf(unit, builder);
        String file = pathOf(unit);
        for (TypeDeclaration<?> declaration : unit.getTypes()) {
            registerType(declaration, pkg, file, builder);
        }
        recordUnusedImports(unit);
    }

    /**
     * Records the imports of the file that nothing in the file uses.
     *
     * <p>An import binds a name; the file uses it when the name is mentioned
     * somewhere outside the import statements. The text of the file is read
     * rather than its syntax tree, because a name that is only mentioned in a
     * comment still counts as used - that is what a reader of the file
     * expects, and what the compiler of the language says.
     *
     * <p>A wildcard import binds names the frontend cannot enumerate, and a
     * static import binds a member whose use is not decidable here, so
     * neither is reported.
     *
     * <p>The imports belong to the type that declares the file: the one whose
     * name is the name of the file, or the first one the file declares.
     */
    private void recordUnusedImports(CompilationUnit unit) {
        TypeNode owner = ownerOfFile(unit);
        if (owner == null) {
            return;
        }
        String body = bodyWithoutImports(unit);
        for (ImportDeclaration declaration : unit.getImports()) {
            if (declaration.isAsterisk() || declaration.isStatic()) {
                continue;
            }
            // The import binds the last segment of its name: "java.util.List"
            // binds "List", and that is the name the file mentions.
            String qualified = declaration.getNameAsString();
            int dot = qualified.lastIndexOf('.');
            String name = dot < 0 ? qualified : qualified.substring(dot + 1);
            if (name.isEmpty() || mentions(body, name)) {
                continue;
            }
            owner.addUnusedImport(name);
        }
    }

    /** The type that owns the imports of the file. */
    private TypeNode ownerOfFile(CompilationUnit unit) {
        List<TypeDeclaration<?>> declarations = unit.getTypes();
        if (declarations.isEmpty()) {
            return null;
        }
        String fileName = fileNameOf(unit);
        for (TypeDeclaration<?> declaration : declarations) {
            if (declaration.getNameAsString().equals(fileName)) {
                return typeByDeclaration.get(declaration);
            }
        }
        return typeByDeclaration.get(declarations.get(0));
    }

    /** The name of the file the unit was read from, without its extension. */
    private String fileNameOf(CompilationUnit unit) {
        String path = pathOf(unit);
        if (path == null) {
            return "";
        }
        int slash = Math.max(path.lastIndexOf('/'), path.lastIndexOf('\\'));
        String name = slash < 0 ? path : path.substring(slash + 1);
        int dot = name.lastIndexOf('.');
        return dot < 0 ? name : name.substring(0, dot);
    }

    /** The text of the file without its import statements. */
    private String bodyWithoutImports(CompilationUnit unit) {
        StringBuilder body = new StringBuilder();
        for (String line : textOf(unit).split("\\R")) {
            if (line.stripLeading().startsWith("import ")) {
                continue;
            }
            body.append(line).append('\n');
        }
        return body.toString();
    }

    /**
     * The text of the file the unit was read from.
     *
     * <p>The file is read rather than printed from the tree, because a name
     * that is only mentioned in a comment counts as used.
     */
    private String textOf(CompilationUnit unit) {
        String path = pathOf(unit);
        if (path != null) {
            try {
                return Files.readString(Path.of(path));
            } catch (IOException | RuntimeException ex) {
                // The tree still holds the text of the file.
            }
        }
        return unit.toString();
    }

    /** Whether the text mentions the name as a whole word. */
    private boolean mentions(String body, String name) {
        return Pattern.compile("\\b" + Pattern.quote(name) + "\\b").matcher(body).find();
    }


    private PackageNode packageOf(CompilationUnit unit, JavaModelBuilder builder) {
        String packageName = unit.getPackageDeclaration()
                .map(p -> p.getNameAsString())
                .orElse("");
        return builder.packageFor(packageName, pathOf(unit));
    }

    private String pathOf(CompilationUnit unit) {
        return unit.getStorage().map(s -> s.getPath().toString()).orElse(null);
    }

    private void registerType(TypeDeclaration<?> declaration,
                              PackageNode pkg,
                              String file,
                              JavaModelBuilder builder) {
        TypeKind kind = kindOf(declaration);
        boolean isAbstract = declaration.hasModifier(Modifier.Keyword.ABSTRACT)
                || kind == TypeKind.INTERFACE
                || kind == TypeKind.ANNOTATION;

        String fqn = pkg.fqn() + "." + declaration.getNameAsString();
        TypeNode type = builder.addType(fqn, declaration.getNameAsString(), kind, isAbstract,
                pkg, file, declaration.getBegin().map(p -> p.line).orElse(-1),
                declaration.getEnd().map(p -> p.line).orElse(-1));
        typeByDeclaration.put(declaration, type);

        for (TypeDeclaration<?> nested : nestedTypes(declaration)) {
            registerType(nested, pkg, file, builder, type);
        }
    }

    private void registerType(TypeDeclaration<?> declaration,
                              PackageNode pkg,
                              String file,
                              JavaModelBuilder builder,
                              TypeNode outer) {
        TypeKind kind = kindOf(declaration);
        boolean isAbstract = declaration.hasModifier(Modifier.Keyword.ABSTRACT)
                || kind == TypeKind.INTERFACE
                || kind == TypeKind.ANNOTATION;

        String fqn = outer.fqn() + "." + declaration.getNameAsString();
        TypeNode type = builder.addType(fqn, declaration.getNameAsString(), kind, isAbstract,
                pkg, file, declaration.getBegin().map(p -> p.line).orElse(-1),
                declaration.getEnd().map(p -> p.line).orElse(-1));
        typeByDeclaration.put(declaration, type);

        for (TypeDeclaration<?> nested : nestedTypes(declaration)) {
            registerType(nested, pkg, file, builder, type);
        }
    }

    /** The nested type declarations of a type. */
    private List<TypeDeclaration<?>> nestedTypes(TypeDeclaration<?> declaration) {
        List<TypeDeclaration<?>> nested = new ArrayList<>();
        for (BodyDeclaration<?> member : declaration.getMembers()) {
            if (member instanceof TypeDeclaration<?> typeDeclaration) {
                nested.add(typeDeclaration);
            }
        }
        return nested;
    }

    private TypeKind kindOf(TypeDeclaration<?> declaration) {
        if (declaration instanceof ClassOrInterfaceDeclaration classOrInterface) {
            return classOrInterface.isInterface() ? TypeKind.INTERFACE : TypeKind.CLASS;
        }
        if (declaration instanceof EnumDeclaration) {
            return TypeKind.ENUM;
        }
        if (declaration instanceof RecordDeclaration) {
            return TypeKind.RECORD;
        }
        if (declaration instanceof AnnotationDeclaration) {
            return TypeKind.ANNOTATION;
        }
        return TypeKind.CLASS;
    }

    // ---- pass 2: members ----------------------------------------------------

    private void registerMembers(CompilationUnit unit, JavaModelBuilder builder) {
        for (TypeDeclaration<?> declaration : unit.getTypes()) {
            registerMembersOf(declaration, builder);
        }
    }

    private void registerMembersOf(TypeDeclaration<?> declaration, JavaModelBuilder builder) {
        TypeNode type = typeByDeclaration.get(declaration);
        if (type == null) {
            return;
        }
        PackageNode pkg = type.owningPackage();
        String file = type.sourceFile();

        // The constants of an enum are attributes of the enum, and
        // every use of one is a reference to the type that owns it.
        if (declaration instanceof EnumDeclaration enumDeclaration) {
            for (EnumConstantDeclaration constant : enumDeclaration.getEntries()) {
                String constantFqn = type.fqn() + "." + constant.getNameAsString();
                StructuralNode constantField = builder.addField(constantFqn,
                        constant.getNameAsString(), type, pkg, file,
                        constant.getBegin().map(p -> p.line).orElse(-1),
                        constant.getEnd().map(p -> p.line).orElse(-1),
                        true);
                // A constant of an enum is visible to everyone.
                constantField.setVisibility(Visibility.PUBLIC);
            }
        }

        // The components of a record are the state of the record, and the
        // accessor that reads one is a method of the record like any other.
        // The compiler writes both, so the frontend has to write them too:
        // a record whose components are invisible has no state in the model,
        // and every use of one looks like a reference that was never resolved.
        if (declaration instanceof RecordDeclaration recordDeclaration) {
            // The components of a record are parameters of its declaration.
            for (Parameter component : recordDeclaration.getParameters()) {
                String componentName = component.getNameAsString();
                int line = component.getBegin().map(p -> p.line).orElse(-1);
                StructuralNode node = builder.addField(
                        type.fqn() + "." + componentName, componentName, type, pkg, file,
                        line, line, false);
                // The compiler writes the components of a record as private
                // fields and reads them through public accessors.
                node.setVisibility(Visibility.PRIVATE);
                TypeNode componentType = recordTypeReference(builder, type, component.getType(),
                        file, lineOf(component.getType(), line));
                if (componentType != null) {
                    node.setTypeFqn(componentType.fqn());
                }
                BehaviouralNode accessor = builder.addMethod(
                        memberFqn(type.fqn(), componentName, List.of()), componentName,
                        type, pkg, file, line, line, 1, 1, 1, false, false, true);
                accessor.setVisibility(Visibility.PUBLIC);
                accessor.markAccessor();
            }
        }

        for (FieldDeclaration field : declaration.getFields()) {
            boolean isStatic = field.hasModifier(Modifier.Keyword.STATIC);
            for (VariableDeclarator variable : field.getVariables()) {
                String fieldFqn = type.fqn() + "." + variable.getNameAsString();
                io.github.maijunsec.archanalyzer.core.model.StructuralNode node = builder.addField(
                        fieldFqn, variable.getNameAsString(), type, pkg, file,
                        variable.getBegin().map(p -> p.line).orElse(-1),
                        variable.getEnd().map(p -> p.line).orElse(-1),
                        isStatic);
                node.setVisibility(visibilityOf(field));
                // A field of another type is a dependency of the type on it.
                TypeNode fieldType = recordTypeReference(builder, type, variable.getType(),
                        file, lineOf(variable.getType(), lineOf(variable, -1)));
                if (fieldType != null) {
                    node.setTypeFqn(fieldType.fqn());
                }
            }
        }

        // The initializer blocks of a type are members of their own: the
        // code of a static map or of a default setup is invisible otherwise.
        registerInitializers(declaration, type, pkg, file, builder);

        // The compact constructor of a record is the constructor the record
        // declares, and getConstructors() does not return it.
        registerCompactConstructors(declaration, type, pkg, file, builder);

        for (MethodDeclaration method : declaration.getMethods()) {
            String methodFqn = memberFqn(type.fqn(), method.getNameAsString(),
                    parameterTypeNames(method.getParameters()));
            int complexity = method.getBody().map(CyclomaticComplexityVisitor::compute).orElse(1);
            int beginLine = method.getBegin().map(p -> p.line).orElse(-1);
            int endLine = method.getEnd().map(p -> p.line).orElse(-1);
            int loc = endLine - beginLine + 1;
            BehaviouralNode node = builder.addMethod(methodFqn, method.getNameAsString(),
                    type, pkg, file,
                    beginLine, endLine,
                    complexity, Math.max(loc, 0),
                    SourceLines.countCodeLines(sourceLines(file), beginLine, endLine),
                    false,
                    method.hasModifier(Modifier.Keyword.STATIC),
                    method.hasModifier(Modifier.Keyword.PUBLIC));
            node.setVisibility(visibilityOf(method));
            if (isAccessorMethod(type, method)) {
                node.markAccessor();
            }
            for (Parameter parameter : method.getParameters()) {
                recordParameterType(node, parameter, builder);
            }
            // The type a method returns is a dependency of the member on it,
            // and the model keeps it as a fact of its own.
            TypeNode returnType = recordTypeReference(builder, node, method.getType(),
                    file, lineOf(method.getType(), beginLine));
            if (returnType != null) {
                node.setReturnTypeFqn(returnType.fqn());
            }
            methodByDeclaration.put(method, node);
            describeMember(node, method.getBody().orElse(null), beginLine, endLine);
        }

        for (ConstructorDeclaration constructor : declaration.getConstructors()) {
            String methodFqn = memberFqn(type.fqn(), constructor.getNameAsString(),
                    parameterTypeNames(constructor.getParameters()));
            int complexity = CyclomaticComplexityVisitor.compute(constructor.getBody());
            int beginLine = constructor.getBegin().map(p -> p.line).orElse(-1);
            int endLine = constructor.getEnd().map(p -> p.line).orElse(-1);
            int loc = endLine - beginLine + 1;
            BehaviouralNode node = builder.addMethod(methodFqn, constructor.getNameAsString(),
                    type, pkg, file,
                    beginLine, endLine,
                    complexity, Math.max(loc, 0),
                    SourceLines.countCodeLines(sourceLines(file), beginLine, endLine),
                    true, false,
                    constructor.hasModifier(Modifier.Keyword.PUBLIC));
            node.setVisibility(visibilityOf(constructor));
            for (Parameter parameter : constructor.getParameters()) {
                recordParameterType(node, parameter, builder);
            }
            methodByDeclaration.put(constructor, node);
            describeMember(node, constructor.getBody(), beginLine, endLine);
        }

        for (TypeDeclaration<?> nested : nestedTypes(declaration)) {
            registerMembersOf(nested, builder);
        }
    }

    /**
     * Registers the initializer blocks of a type as members of their own.
     *
     * <p>An initializer block is a member of a type that is neither a field
     * nor a method nor a constructor: it is a block of code that runs when
     * the type is loaded or when an object of the type is built. The code of
     * a static map or of a default setup is invisible otherwise, and with it
     * the size and the complexity of the type.
     *
     * <p>The blocks are named after their kind, and a type that holds more
     * than one block of a kind numbers them, so that every member of the
     * model has a name of its own.
     */
    private void registerInitializers(TypeDeclaration<?> declaration,
                                      TypeNode type,
                                      PackageNode pkg,
                                      String file,
                                      JavaModelBuilder builder) {
        int staticBlocks = 0;
        int instanceBlocks = 0;
        for (BodyDeclaration<?> member : declaration.getMembers()) {
            if (!(member instanceof InitializerDeclaration initializer)) {
                continue;
            }
            boolean isStatic = initializer.isStatic();
            int ordinal = isStatic ? ++staticBlocks : ++instanceBlocks;
            String name = (isStatic ? "static_initializer" : "instance_initializer")
                    + (ordinal > 1 ? "_" + ordinal : "");
            BlockStmt body = initializer.getBody();
            int beginLine = initializer.getBegin().map(p -> p.line).orElse(-1);
            int endLine = initializer.getEnd().map(p -> p.line).orElse(-1);
            int loc = endLine - beginLine + 1;
            BehaviouralNode node = builder.addMethod(memberFqn(type.fqn(), name, List.of()),
                    name, type, pkg, file, beginLine, endLine,
                    CyclomaticComplexityVisitor.compute(body),
                    Math.max(loc, 0),
                    SourceLines.countCodeLines(sourceLines(file), beginLine, endLine),
                    false, isStatic, false);
            // An initializer block cannot be reached from the outside.
            node.setVisibility(Visibility.PRIVATE);
            methodByDeclaration.put(initializer, node);
            describeMember(node, body, beginLine, endLine);
        }
    }

    /**
     * Registers the compact constructor of a record as the constructor it is.
     *
     * <p>A compact constructor is a constructor of a node type of its own,
     * and getConstructors() does not return it: a record whose constructor
     * checks its components has no constructor member at all without this.
     *
     * <p>The parameters of a compact constructor are the components of the
     * record, and the compiler gives them to it, so the components are the
     * parameters here as well.
     */
    private void registerCompactConstructors(TypeDeclaration<?> declaration,
                                             TypeNode type,
                                             PackageNode pkg,
                                             String file,
                                             JavaModelBuilder builder) {
        if (!(declaration instanceof RecordDeclaration record)) {
            return;
        }
        List<Parameter> components = record.getParameters();
        for (CompactConstructorDeclaration compact : record.getCompactConstructors()) {
            String name = compact.getNameAsString();
            String fqn = memberFqn(type.fqn(), name, parameterTypeNames(components));
            BlockStmt body = compact.getBody();
            int beginLine = compact.getBegin().map(p -> p.line).orElse(-1);
            int endLine = compact.getEnd().map(p -> p.line).orElse(-1);
            int loc = endLine - beginLine + 1;
            BehaviouralNode node = builder.addMethod(fqn, name, type, pkg, file,
                    beginLine, endLine,
                    CyclomaticComplexityVisitor.compute(body),
                    Math.max(loc, 0),
                    SourceLines.countCodeLines(sourceLines(file), beginLine, endLine),
                    true, false,
                    compact.hasModifier(Modifier.Keyword.PUBLIC));
            node.setVisibility(visibilityOf(compact));
            for (Parameter component : components) {
                recordParameterType(node, component, builder);
            }
            methodByDeclaration.put(compact, node);
            describeMember(node, body, beginLine, endLine);
        }
    }

    /**
     * The members of a type that are neither fields nor methods nor
     * constructors: the initializer blocks and the compact constructors.
     */
    private List<BodyDeclaration<?>> auxiliaryMembers(TypeDeclaration<?> declaration) {
        List<BodyDeclaration<?>> members = new ArrayList<>();
        for (BodyDeclaration<?> member : declaration.getMembers()) {
            if (member instanceof InitializerDeclaration
                    || member instanceof CompactConstructorDeclaration) {
                members.add(member);
            }
        }
        return members;
    }

    /** The body of an auxiliary member, or null when it has none. */
    private BlockStmt bodyOf(BodyDeclaration<?> member) {
        if (member instanceof InitializerDeclaration initializer) {
            return initializer.getBody();
        }
        if (member instanceof CompactConstructorDeclaration compact) {
            return compact.getBody();
        }
        return null;
    }

    /**
     * Whether a method is a pure accessor of its own class's state.
     *
     * <p>The classifier is deliberately conservative: the method must follow a
     * recognised accessor naming convention, take the expected number of
     * arguments, and consist of a single statement. A predicate such as
     * {@code isVip()} that derives its result from the state still counts, because
     * it reads state and nothing else.
     */
    /**
     * The access level of a declaration.
     *
     * <p>Java has four levels. A declaration that states none of them is
     * package private, which is the level that everything in the same
     * package can see.
     *
     * @param declaration the declaration as it was written
     * @return the level of the declaration
     */
    private static Visibility visibilityOf(NodeWithModifiers declaration) {
        if (declaration.hasModifier(Modifier.Keyword.PUBLIC)) {
            return Visibility.PUBLIC;
        }
        if (declaration.hasModifier(Modifier.Keyword.PROTECTED)) {
            return Visibility.PROTECTED;
        }
        if (declaration.hasModifier(Modifier.Keyword.PRIVATE)) {
            return Visibility.PRIVATE;
        }
        return Visibility.PACKAGE;
    }

    private boolean isAccessorMethod(TypeNode type, MethodDeclaration method) {
        if (method.getBody().isEmpty()) {
            return false;
        }
        BlockStmt body = method.getBody().get();
        if (body.getStatements().size() != 1) {
            return false;
        }
        String name = method.getNameAsString();
        int parameterCount = method.getParameters().size();

        if (name.startsWith("get") && name.length() > 3 && Character.isUpperCase(name.charAt(3))) {
            return parameterCount == 0 && hasField(type, decapitalize(name.substring(3)));
        }
        if (name.startsWith("set") && name.length() > 3 && Character.isUpperCase(name.charAt(3))) {
            return parameterCount == 1 && hasField(type, decapitalize(name.substring(3)));
        }
        if ((name.startsWith("is") && name.length() > 2 && Character.isUpperCase(name.charAt(2)))
                || (name.startsWith("has") && name.length() > 3 && Character.isUpperCase(name.charAt(3)))) {
            return parameterCount == 0;
        }
        return parameterCount == 0 && hasField(type, name);
    }

    /** Whether the type declares or inherits a field with the given name. */
    private boolean hasField(TypeNode type, String fieldName) {
        for (StructuralNode field : type.fields()) {
            if (field.simpleName().equals(fieldName)) {
                return true;
            }
        }
        for (TypeNode superType : type.superTypes()) {
            if (hasField(superType, fieldName)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Fills in the syntactic details of a member.
     *
     * <p>Three facts come from the syntax alone, so they are collected while
     * the member is registered: how deeply its control structures are nested,
     * which chains of calls it performs, and what its lines look like once the
     * identifiers and literals are normalised away.
     *
     * @param node      the member of the model
     * @param body      the body of the member, null when it has none
     * @param beginLine the first line of the member
     * @param endLine   the last line of the member
     */
    private void describeMember(BehaviouralNode node,
                                BlockStmt body,
                                int beginLine,
                                int endLine) {
        node.setMaxNestingDepth(body == null ? 0 : NestingDepthVisitor.compute(body));
        if (body != null) {
            for (List<String> chain : CallChainExtractor.extract(body)) {
                node.addCallChain(chain);
            }
        }
        recordSourceLines(node, beginLine, endLine);
    }

    /**
     * Records the signatures of the lines of a member.
     *
     * <p>The lines are read from the source file rather than from the parsed
     * tree, because the signatures have to describe the code as it was
     * written. Lines that carry no code, such as blank lines and comments,
     * contribute no signature.
     */
    private void recordSourceLines(BehaviouralNode node, int beginLine, int endLine) {
        List<String> lines = sourceLines(node.sourceFile());
        if (lines.isEmpty() || beginLine < 1) {
            return;
        }
        int from = Math.min(beginLine - 1, lines.size());
        int to = Math.min(endLine, lines.size());
        if (to <= from) {
            return;
        }
        // The closing brace of the body is left out: it is written the
        // same way everywhere and it says nothing about the code.
        for (String signature : LineSignature.ofBody(lines.subList(from, to))) {
            node.addSourceLineHash(signature);
        }
    }

    /** The lines of a source file, empty when the file cannot be read. */
    private List<String> sourceLines(String file) {
        if (file == null) {
            return List.of();
        }
        return sourceLines.computeIfAbsent(file, path -> {
            try {
                return Files.readAllLines(Path.of(path));
            } catch (IOException | RuntimeException ex) {
                return List.of();
            }
        });
    }

    // ---- pass 3: references -------------------------------------------------

    private void resolveReferences(CompilationUnit unit, JavaModelBuilder builder, SystemModel model) {
        for (TypeDeclaration<?> declaration : unit.getTypes()) {
            resolveTypeReferences(declaration, builder, model);
        }
    }

    private void resolveTypeReferences(TypeDeclaration<?> declaration,
                                       JavaModelBuilder builder,
                                       SystemModel model) {
        TypeNode type = typeByDeclaration.get(declaration);
        if (type == null) {
            return;
        }

        List<ClassOrInterfaceType> supertypes = new ArrayList<>();
        if (declaration instanceof ClassOrInterfaceDeclaration classOrInterface) {
            supertypes.addAll(classOrInterface.getExtendedTypes());
            supertypes.addAll(classOrInterface.getImplementedTypes());
        } else if (declaration instanceof EnumDeclaration enumDeclaration) {
            supertypes.addAll(enumDeclaration.getImplementedTypes());
        } else if (declaration instanceof RecordDeclaration recordDeclaration) {
            supertypes.addAll(recordDeclaration.getImplementedTypes());
        }
        for (ClassOrInterfaceType supertype : supertypes) {
            Optional<ResolvedReferenceType> resolved = resolveReferenceType(supertype);
            if (resolved.isPresent()) {
                TypeNode superNode = projectType(builder, resolved.get().getQualifiedName());
                if (superNode != null) {
                    model.countReference(ReferenceKind.INHERIT, true);
                    builder.recordInheritance(type, superNode);
                }
                // A type that the solver names and that the model does not
                // hold belongs to a library. Its absence from the model is
                // not a gap in the model.
                continue;
            }
            // The solver could not name the supertype. The model holds every
            // type that was parsed, so the name of the supertype and the
            // package of the type that declares it are enough to find it.
            TypeNode superNode = findSupertypeInModel(supertype, type, builder);
            if (superNode == null) {
                model.countUnresolved(ReferenceKind.INHERIT,
                        type.sourceFile(),
                        lineOf(supertype, type.startLine()),
                        supertype.getNameAsString());
                continue;
            }
            model.countReference(ReferenceKind.INHERIT, true);
            builder.recordInheritance(type, superNode);
        }

        for (MethodDeclaration method : declaration.getMethods()) {
            BehaviouralNode node = methodByDeclaration.get(method);
            if (node == null || method.getBody().isEmpty()) {
                continue;
            }
            resolveBody(method.getBody().get(), node, type, builder, model);
        }

        // A constructor holds the calls and the data accesses of the object
        // it builds, exactly like a method does.
        for (ConstructorDeclaration constructor : declaration.getConstructors()) {
            BehaviouralNode node = methodByDeclaration.get(constructor);
            if (node == null || constructor.getBody().isEmpty()) {
                continue;
            }
            resolveBody(constructor.getBody(), node, type, builder, model);
        }

        // The body of an initializer block and the body of a compact
        // constructor hold calls and accesses just like a method body does.
        for (BodyDeclaration<?> member : auxiliaryMembers(declaration)) {
            BehaviouralNode node = methodByDeclaration.get(member);
            BlockStmt body = bodyOf(member);
            if (node == null || body == null) {
                continue;
            }
            resolveBody(body, node, type, builder, model);
        }

        // A nested type is a type of its own. Its members carry the same
        // edges as the members of a type that stands on its own.
        for (TypeDeclaration<?> nested : nestedTypes(declaration)) {
            resolveTypeReferences(nested, builder, model);
        }
    }

    private void resolveBody(BlockStmt body,
                             BehaviouralNode method,
                             TypeNode enclosingType,
                             JavaModelBuilder builder,
                             SystemModel model) {
        for (FieldAccessExpr access : body.findAll(FieldAccessExpr.class)) {
            try {
                if (access.resolve() instanceof ResolvedFieldDeclaration field) {
                    if (!isProjectType(builder, field.declaringType().getQualifiedName())) {
                        continue;
                    }
                    StructuralNode target = fieldOf(builder, field);
                    if (target == null) {
                        if (declaredByEnclosingAnonymousClass(access, field.getName())) {
                            // The name is declared by an anonymous class that
                            // encloses the access. The solver cannot name an
                            // anonymous class and reports the type around it
                            // instead, so the frontend looked for the name
                            // among the attributes of that type and did not
                            // find it. The name is there - the model holds no
                            // owner for it, so the reference is counted and
                            // resolved, and no edge is drawn.
                            model.countReference(ReferenceKind.FIELD, true);
                            continue;
                        }
                        model.countUnresolved(ReferenceKind.FIELD,
                                method.sourceFile(),
                                lineOf(access, method.startLine()),
                                field.getName());
                    } else {
                        model.countReference(ReferenceKind.FIELD, true);
                    }
                    if (target != null) {
                        builder.recordAccess(method, target, enclosingType);
                    }
                }
            } catch (RuntimeException ex) {
                // The expression cannot be resolved at all. It is the scope
                // of an access in most cases, and the scope is a type name,
                // not a value. There is nothing missing from the model.
            }
        }

        for (NameExpr name : body.findAll(NameExpr.class)) {
            try {
                if (name.resolve() instanceof ResolvedFieldDeclaration field) {
                    if (!isProjectType(builder, field.declaringType().getQualifiedName())) {
                        continue;
                    }
                    StructuralNode target = fieldOf(builder, field);
                    if (target == null) {
                        if (declaredByEnclosingAnonymousClass(name, field.getName())) {
                            // The name is declared by an anonymous class that
                            // encloses the access. The solver cannot name an
                            // anonymous class and reports the type around it
                            // instead, so the frontend looked for the name
                            // among the attributes of that type and did not
                            // find it. The name is there - the model holds no
                            // owner for it, so the reference is counted and
                            // resolved, and no edge is drawn.
                            model.countReference(ReferenceKind.FIELD, true);
                            continue;
                        }
                        model.countUnresolved(ReferenceKind.FIELD,
                                method.sourceFile(),
                                lineOf(name, method.startLine()),
                                field.getName());
                    } else {
                        model.countReference(ReferenceKind.FIELD, true);
                    }
                    if (target != null) {
                        builder.recordAccess(method, target, enclosingType);
                    }
                }
            } catch (RuntimeException ex) {
                // The name cannot be resolved. It is the scope of a call or
                // the name of a type in most cases, and neither is a value
                // that the model should carry.
            }
        }

        for (MethodCallExpr call : body.findAll(MethodCallExpr.class)) {
            ResolvedMethodDeclaration declaration = null;
            try {
                declaration = call.resolve();
            } catch (RuntimeException ex) {
                // The solver cannot choose between the overloads of a name,
                // or it cannot resolve the call at all. The types of the
                // arguments may still name one of the overloads.
            }
            TypeNode calledType;
            String targetFqn;
            int arity = call.getArguments().size();
            if (declaration != null) {
                calledType = projectType(builder,
                        declaration.declaringType().getQualifiedName());
                if (calledType == null) {
                    // A call into the JDK or into a library is neither
                    // resolved nor missing: there is nothing to link and
                    // nothing is wrong.
                    continue;
                }
                targetFqn = targetOf(calledType, declaration.declaringType(),
                        declaration.getName(), declaration.getNumberOfParams(),
                        call,
                        memberFqn(calledType.fqn(), declaration.getName(),
                                parameterTypeNames(declaration)));
                arity = declaration.getNumberOfParams();
            } else {
                // The solver did not choose. The type that declares the
                // member is the type of the scope of the call; a call that
                // is written without a receiver names a member of the type
                // that holds it.
                ResolvedType scope = scopeOf(call);
                if (scope == null) {
                    calledType = enclosingType;
                } else if (scope instanceof ResolvedReferenceType reference) {
                    calledType = projectType(builder, reference.getQualifiedName());
                    if (calledType == null) {
                        // A call into the JDK or into a library is neither
                        // resolved nor missing: there is nothing to link.
                        continue;
                    }
                } else {
                    continue;
                }
                targetFqn = targetByArguments(calledType, call.getNameAsString(),
                        call);
                if (targetFqn == null
                        && scope instanceof ResolvedReferenceType reference) {
                    ResolvedReferenceTypeDeclaration scopeDeclaration =
                            reference.getTypeDeclaration().orElse(null);
                    if (scopeDeclaration != null) {
                        targetFqn = applicableOverload(scopeDeclaration, calledType,
                                call.getNameAsString(), call);
                    }
                }
            }
            if (calledType == null) {
                continue;
            }
            model.countReference(ReferenceKind.CALL, true);
            // The type that declares the callee is a type of the project, and
            // the frontend bound it to a node of the model. It is a type
            // reference of its own: the coupling between the types is
            // computed from it.
            model.countReference(ReferenceKind.TYPE, true);
            String declaringTypeFqn = calledType.fqn();
            if (targetFqn != null) {
                builder.recordCall(method, targetFqn, declaringTypeFqn, arity);
            }

            method.addReferencedType(declaringTypeFqn);
            if (calledType != enclosingType) {
                builder.recordReference(method, calledType);
            }
            if (declaration != null) {
                String attribute = attributeOf(builder, calledType, declaration);
                if (attribute != null) {
                    builder.recordAccessorAccess(method, calledType, attribute, enclosingType);
                }
            }
        }

        // The creation of an object is a call to the constructor of its type.
        // Without this edge a class that is only ever built and never named
        // again is invisible to the coupling of the project.
        for (ObjectCreationExpr creation : body.findAll(ObjectCreationExpr.class)) {
            ResolvedConstructorDeclaration constructor = null;
            try {
                constructor = creation.resolve();
            } catch (RuntimeException ex) {
                // The solver cannot choose between the constructors of the
                // type, or it cannot resolve the creation at all. The types
                // of the arguments may still name one of them.
            }
            TypeNode createdType;
            String targetFqn;
            int arity = creation.getArguments().size();
            if (constructor != null) {
                createdType = projectType(builder,
                        constructor.declaringType().getQualifiedName());
                if (createdType == null) {
                    // An object of the JDK or of a library is neither resolved
                    // nor missing: there is nothing to link.
                    continue;
                }
                targetFqn = targetOf(createdType, constructor.declaringType(),
                        constructor.getName(), constructor.getNumberOfParams(),
                        creation,
                        memberFqn(createdType.fqn(), constructor.getName(),
                                parameterTypeNames(constructor)));
                arity = constructor.getNumberOfParams();
            } else {
                // The solver did not choose. The type that is built is
                // written out in the source, so it is known.
                createdType = createdTypeOf(builder, creation);
                if (createdType == null) {
                    continue;
                }
                targetFqn = targetByArguments(createdType, createdType.simpleName(),
                        creation);
            }
            model.countReference(ReferenceKind.CALL, true);
            model.countReference(ReferenceKind.TYPE, true);
            String declaringTypeFqn = createdType.fqn();
            if (targetFqn != null) {
                builder.recordCall(method, targetFqn, declaringTypeFqn, arity);
            }
            method.addReferencedType(declaringTypeFqn);
            if (createdType != enclosingType) {
                builder.recordReference(method, createdType);
            }
        }

        // A method reference is a call site without a call expression: the
        // member that holds it calls the member that is referenced, and the
        // type that declares that member is a dependency of it.
        for (MethodReferenceExpr reference : body.findAll(MethodReferenceExpr.class)) {
            recordMethodReference(reference, method, enclosingType, builder, model);
        }

        // The pattern of an instanceof narrows a value to a type, and the
        // narrowed type is a dependency of the member that holds it.
        for (InstanceOfExpr instanceOf : body.findAll(InstanceOfExpr.class)) {
            instanceOf.getPattern().ifPresent(pattern ->
                    recordPatternType(builder, method, pattern, method.sourceFile(),
                            lineOf(pattern, method.startLine())));
        }

        // The pattern of a switch arm narrows a value to a type in the same
        // way the pattern of an instanceof does.
        for (SwitchEntry entry : body.findAll(SwitchEntry.class)) {
            for (Expression label : entry.getLabels()) {
                if (label instanceof PatternExpr pattern) {
                    recordPatternType(builder, method, pattern, method.sourceFile(),
                            lineOf(pattern, method.startLine()));
                }
            }
        }

        // The resources of a try block are closed when the block ends,
        // whether it ends normally or not.
        for (TryStmt tryBlock : body.findAll(TryStmt.class)) {
            for (Expression resource : tryBlock.getResources()) {
                recordResource(builder, method, resource, enclosingType, model);
            }
        }

        // The type of a local variable is a dependency of the member on it.
        // A method that only receives an object and passes it on says
        // nothing about the types it works with otherwise.
        for (VariableDeclarationExpr variable : body.findAll(VariableDeclarationExpr.class)) {
            for (VariableDeclarator declarator : variable.getVariables()) {
                recordTypeReference(builder, method, declarator.getType(),
                        method.sourceFile(),
                        lineOf(declarator.getType(), method.startLine()));
            }
        }
    }

    /**
     * Records a method reference as the call it is.
     *
     * <p>A method reference is a call site without a call expression: the
     * member that holds it calls the member that is referenced, and the type
     * that declares the referenced member is a dependency of it. Without
     * this the callers of a member that is only ever referenced are not
     * counted, and the member looks unused.
     */
    private void recordMethodReference(MethodReferenceExpr reference,
                                       BehaviouralNode method,
                                       TypeNode enclosingType,
                                       JavaModelBuilder builder,
                                       SystemModel model) {
        if ("new".equals(reference.getIdentifier())) {
            recordConstructorReference(reference, method, enclosingType, builder, model);
            return;
        }
        ResolvedMethodDeclaration declaration;
        try {
            declaration = reference.resolve();
        } catch (RuntimeException ex) {
            // The reference cannot be resolved. Nothing is known about its
            // target, so nothing can be said about it.
            return;
        }
        TypeNode calledType = projectType(builder,
                declaration.declaringType().getQualifiedName());
        if (calledType == null) {
            // The reference points into the JDK or into a library: there is
            // nothing to link and nothing is wrong.
            return;
        }
        model.countReference(ReferenceKind.CALL, true);
        model.countReference(ReferenceKind.TYPE, true);
        String declaringTypeFqn = calledType.fqn();
        String targetFqn = memberFqn(declaringTypeFqn, declaration.getName(),
                parameterTypeNames(declaration));
        builder.recordCall(method, targetFqn, declaringTypeFqn,
                declaration.getNumberOfParams());
        method.addReferencedType(declaringTypeFqn);
        if (calledType != enclosingType) {
            builder.recordReference(method, calledType);
        }
        String attribute = attributeOf(builder, calledType, declaration);
        if (attribute != null) {
            builder.recordAccessorAccess(method, calledType, attribute, enclosingType);
        }
    }

    /**
     * Records a constructor reference as the call and the dependency it is.
     *
     * <p>The symbol solver cannot resolve a constructor reference, so the
     * type that is constructed is resolved and the constructor is looked for
     * in it. The number of the parameters of the constructor follows the
     * function the reference stands for; when that function cannot be named,
     * the constructor is only recorded when the type declares exactly one.
     */
    private void recordConstructorReference(MethodReferenceExpr reference,
                                            BehaviouralNode method,
                                            TypeNode enclosingType,
                                            JavaModelBuilder builder,
                                            SystemModel model) {
        ResolvedType scopeType;
        try {
            scopeType = reference.getScope().calculateResolvedType();
        } catch (RuntimeException ex) {
            // The type that is constructed cannot be resolved.
            return;
        }
        if (!(scopeType instanceof ResolvedReferenceType referenceType)) {
            return;
        }
        TypeNode createdType = projectType(builder, referenceType.getQualifiedName());
        if (createdType == null) {
            // The type is one of the JDK or of a library: there is nothing
            // to link and nothing is wrong.
            return;
        }
        model.countReference(ReferenceKind.TYPE, true);
        method.addReferencedType(createdType.fqn());
        if (createdType != enclosingType) {
            builder.recordReference(method, createdType);
        }
        ResolvedConstructorDeclaration constructor =
                constructorOf(referenceType, arityOf(reference));
        if (constructor == null) {
            return;
        }
        model.countReference(ReferenceKind.CALL, true);
        String declaringTypeFqn = createdType.fqn();
        String targetFqn = memberFqn(declaringTypeFqn, constructor.getName(),
                parameterTypeNames(constructor));
        builder.recordCall(method, targetFqn, declaringTypeFqn,
                constructor.getNumberOfParams());
    }

    /**
     * The number of the parameters of the function a method reference stands
     * for, or -1 when it cannot be told.
     */
    private int arityOf(MethodReferenceExpr reference) {
        try {
            ResolvedType target = reference.calculateResolvedType();
            if (!(target instanceof ResolvedReferenceType referenceType)) {
                return -1;
            }
            for (ResolvedMethodDeclaration candidate : referenceType.getAllMethods()) {
                if (candidate.isAbstract()) {
                    return candidate.getNumberOfParams();
                }
            }
        } catch (RuntimeException ex) {
            // The function that the reference stands for cannot be resolved.
        }
        return -1;
    }

    /**
     * The constructor of a type that a constructor reference stands for.
     *
     * @param referenceType the type that is constructed
     * @param arity         the number of the parameters of the function, -1 when it is unknown
     * @return the constructor, or null when it cannot be told
     */
    private ResolvedConstructorDeclaration constructorOf(ResolvedReferenceType referenceType,
                                                         int arity) {
        Optional<ResolvedReferenceTypeDeclaration> declaration = referenceType.getTypeDeclaration();
        if (declaration.isEmpty()) {
            return null;
        }
        List<ResolvedConstructorDeclaration> constructors = declaration.get().getConstructors();
        if (constructors.isEmpty()) {
            return null;
        }
        if (arity < 0) {
            // The function is not known, so only a type that declares a
            // single constructor can be resolved to one.
            return constructors.size() == 1 ? constructors.get(0) : null;
        }
        for (ResolvedConstructorDeclaration candidate : constructors) {
            if (candidate.getNumberOfParams() == arity) {
                return candidate;
            }
        }
        return null;
    }

    /**
     * Records the type that a pattern binds as the dependency it is.
     *
     * <p>The pattern of an instanceof narrows a value to a type, and the
     * narrowed type is a dependency of the member that holds the pattern.
     */
    private void recordPatternType(JavaModelBuilder builder,
                                   BehaviouralNode method,
                                   PatternExpr pattern,
                                   String file,
                                   int line) {
        Type patternType = null;
        if (pattern instanceof TypePatternExpr typePattern) {
            patternType = typePattern.getType();
        } else if (pattern instanceof RecordPatternExpr recordPattern) {
            patternType = recordPattern.getType();
        }
        if (patternType == null) {
            return;
        }
        recordTypeReference(builder, method, patternType, file, line);
    }

    /**
     * Records the type of a resource of a try block and the close it gets.
     *
     * <p>The resources of a try block are closed when the block ends, whether
     * it ends normally or not. The close is a call that the source does not
     * write out, so the frontend has to find it in the type of the resource.
     */
    private void recordResource(JavaModelBuilder builder,
                                BehaviouralNode method,
                                Expression resource,
                                TypeNode enclosingType,
                                SystemModel model) {
        boolean declaredHere = resource instanceof VariableDeclarationExpr;
        ResolvedType resourceType = typeOfResource(resource);
        if (!(resourceType instanceof ResolvedReferenceType referenceType)) {
            return;
        }
        TypeNode provider = projectType(builder, referenceType.getQualifiedName());
        if (provider == null) {
            // A resource of the JDK or of a library is neither resolved nor
            // missing: there is nothing to link.
            return;
        }
        if (!declaredHere) {
            // The type of a resource that was declared before the try block
            // is named nowhere else in the body, so the dependency on it is
            // recorded here. The type of a resource that is declared in the
            // try block is recorded already, with its declaration.
            model.countReference(ReferenceKind.TYPE, true);
            if (provider != enclosingType) {
                builder.recordReference(method, provider);
            }
        }
        // The close that the try block performs without writing it out.
        for (ResolvedMethodDeclaration candidate : referenceType.getAllMethods()) {
            if (!"close".equals(candidate.getName()) || candidate.getNumberOfParams() != 0) {
                continue;
            }
            TypeNode closingType = projectType(builder,
                    candidate.declaringType().getQualifiedName());
            if (closingType == null) {
                // The close belongs to the JDK or to a library: there is
                // nothing to link and nothing is wrong.
                continue;
            }
            model.countReference(ReferenceKind.CALL, true);
            String declaringTypeFqn = closingType.fqn();
            builder.recordCall(method, memberFqn(declaringTypeFqn, "close", List.of()),
                    declaringTypeFqn, 0);
            return;
        }
    }

    /** The type of a resource of a try block, as the symbol solver sees it. */
    private ResolvedType typeOfResource(Expression resource) {
        try {
            if (resource instanceof VariableDeclarationExpr declaration
                    && !declaration.getVariables().isEmpty()) {
                Type declared = declaration.getVariable(0).getType();
                if (declared instanceof ClassOrInterfaceType referenceType) {
                    return resolveType(referenceType);
                }
                return null;
            }
            return resource.calculateResolvedType();
        } catch (RuntimeException ex) {
            // The type of the resource cannot be resolved.
            return null;
        }
    }
    /** The line a node stands on, the given one when it is not known. */
    private int lineOf(com.github.javaparser.ast.Node node, int fallbackLine) {
        return node.getBegin().map(begin -> begin.line).orElse(fallbackLine);
    }

    /** Whether a type belongs to the analyzed project rather than to the JDK. */
    private boolean isProjectType(JavaModelBuilder builder, String typeFqn) {
        return projectType(builder, typeFqn) != null;
    }

    /**
     * The type of the project that a qualified name stands for.
     *
     * <p>The symbol solver names a type by its package and its own name, and
     * so does the model, with one exception: a type of the default package has
     * no package in its name, while the model names the package it is in. The
     * solver gives such a type its simple name, and the model knows it under
     * the name of the default package.
     *
     * @param qualifiedName the name as the symbol solver gives it
     * @param builder       the model of the project
     * @return the type, or null when the name is not one of the project
     */
    private TypeNode projectType(JavaModelBuilder builder, String qualifiedName) {
        if (qualifiedName == null || qualifiedName.isBlank()) {
            return null;
        }
        TypeNode direct = builder.typeByFqn(qualifiedName);
        if (direct != null) {
            return direct;
        }
        if (!qualifiedName.contains(".")) {
            return builder.typeByFqn(DEFAULT_PACKAGE + "." + qualifiedName);
        }
        return null;
    }

    /**
     * The attribute of the project that a resolved field stands for.
     *
     * <p>The attribute is looked for in the type that declares it, so that it
     * is the attribute the model knows and not the one the solver named.
     *
     * @param field   the field as the symbol solver resolved it
     * @param builder the model of the project
     * @return the attribute, or null when it is not one of the project
     */
    private StructuralNode fieldOf(JavaModelBuilder builder,
                                   ResolvedFieldDeclaration field) {
        TypeNode owner = projectType(builder, field.declaringType().getQualifiedName());
        if (owner == null) {
            return null;
        }
        for (StructuralNode candidate : owner.fields()) {
            if (candidate.simpleName().equals(field.getName())) {
                return candidate;
            }
        }
        return null;
    }

    /**
     * Whether the name is declared by an anonymous class that encloses the access.
     *
     * <p>An anonymous class has no name of its own, and the symbol solver
     * cannot give it one: it reports the type that stands around it as the
     * type that declares the field. The frontend then looks for the name
     * among the attributes of that type, does not find it there, and reports
     * a gap of the model - although the name is declared right there, in the
     * body of the anonymous class the access stands in.
     *
     * <p>The names that are looked for are the fields of the anonymous class
     * bodies that enclose the access, from the innermost one outwards: the
     * name belongs to the innermost body that declares it, which is what the
     * language says.
     *
     * @param access the access as it was written
     * @param name   the name of the attribute
     * @return true when an anonymous class that encloses the access declares it
     */
    private boolean declaredByEnclosingAnonymousClass(Node access, String name) {
        for (Optional<Node> parent = access.getParentNode();
             parent.isPresent();
             parent = parent.get().getParentNode()) {
            Node node = parent.get();
            if (!(node instanceof ObjectCreationExpr creation)) {
                continue;
            }
            Optional<NodeList<BodyDeclaration<?>>> body = creation.getAnonymousClassBody();
            if (body.isEmpty()) {
                continue;
            }
            for (BodyDeclaration<?> member : body.get()) {
                if (!(member instanceof FieldDeclaration field)) {
                    continue;
                }
                for (VariableDeclarator variable : field.getVariables()) {
                    if (variable.getNameAsString().equals(name)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /**
     * The attribute an accessor call reads or writes, or null when the call is
     * ordinary behaviour rather than attribute plumbing.
     *
     * <p>Three shapes are recognised: the {@code getX}/{@code setX} pair, the
     * boolean {@code isX}/{@code hasX} predicate, and a no-argument method named
     * exactly after a field of the provider type, which is how records and
     * Kotlin-style value classes expose their state.
     *
     * <p>A {@code getX} or {@code setX} only counts when the provider really has
     * an {@code x} field. Otherwise it is a derived value, not access to
     * existing state, and counting it would inflate ATFD.
     */
    private String attributeOf(JavaModelBuilder builder,
                               TypeNode provider,
                               ResolvedMethodDeclaration declaration) {
        String name = declaration.getName();
        int parameterCount = declaration.getNumberOfParams();
        String attribute = null;

        if (name.startsWith("get") && name.length() > 3 && Character.isUpperCase(name.charAt(3))) {
            attribute = decapitalize(name.substring(3));
            if (parameterCount != 0 || !builder.hasField(provider.fqn(), attribute)) {
                return null;
            }
        } else if (name.startsWith("set") && name.length() > 3 && Character.isUpperCase(name.charAt(3))) {
            attribute = decapitalize(name.substring(3));
            if (parameterCount != 1 || !builder.hasField(provider.fqn(), attribute)) {
                return null;
            }
        } else if (name.startsWith("is") && name.length() > 2 && Character.isUpperCase(name.charAt(2))) {
            attribute = decapitalize(name.substring(2));
            if (parameterCount != 0) {
                return null;
            }
        } else if (name.startsWith("has") && name.length() > 3 && Character.isUpperCase(name.charAt(3))) {
            attribute = decapitalize(name.substring(3));
            if (parameterCount != 0) {
                return null;
            }
        } else if (parameterCount == 0 && builder.hasField(provider.fqn(), name)) {
            attribute = name;
        }

        return attribute;
    }

    /**
     * The qualified name of a member, the way the model names it.
     *
     * <p>The identity of a member is its name and the types of its
     * parameters: two methods of the same name and the same number of
     * parameters are two members of their own, and the call that names one
     * of them has to land on that one. The name of the member alone would
     * let the two of them share one identity, and the call would land on
     * the one that was registered last.
     */
    /** The mark of a parameter that takes a variable number of arguments. */
    private static final String VARIADIC = "...";

    private static String memberFqn(String declaringTypeFqn,
                                    String name,
                                    List<String> parameterTypes) {
        return declaringTypeFqn + "." + name + "(" + String.join(",", parameterTypes) + ")";
    }

    /**
     * The qualified name of the member that a call reaches.
     *
     * <p>The solver picks an overload of a name, and the choice it makes
     * is not always the same from one run to the next: it looks at the
     * candidates in an order that it does not fix, so the same call can
     * reach a different overload from one run to the next. The types of
     * the arguments are the ground truth here: when they name one of the
     * overloads of the type, that one is the member the call reaches, and
     * the call graph does not move from one run to the next.
     *
     * @param calledType the type that declares the member
     * @param name       the name of the member
     * @param arity      the number of the parameters of the member
     * @param call       the call, the arguments of which name the member
     * @param chosen     the name the solver gives to the member
     * @return the name of the member the call reaches
     */
    private String targetOf(TypeNode calledType,
                            ResolvedReferenceTypeDeclaration declaringType,
                            String name,
                            int arity,
                            NodeWithArguments<?> call,
                            String chosen) {
        List<BehaviouralNode> candidates = new ArrayList<>();
        for (BehaviouralNode member : calledType.members()) {
            if (member.simpleName().equals(name)
                    && member.parameterTypes().size() == arity) {
                candidates.add(member);
            }
        }
        if (candidates.size() < 2) {
            // There is one member of that name and arity, or none: the
            // solver has nothing to choose between.
            return chosen;
        }
        String byArguments = targetByArguments(calledType, name, call);
        if (byArguments != null) {
            return byArguments;
        }
        String applicable = applicableOverload(declaringType, calledType, name, call);
        if (applicable != null) {
            return applicable;
        }
        // The arguments fit none of the overloads, or more than one of
        // them: the solver decides.
        return chosen;
    }

    /**
     * The member that the arguments of a call name.
     *
     * <p>The types of the arguments are the ground truth of an overload:
     * when they name one of the overloads of the type, that one is the
     * member the call reaches. It is the rule that does not depend on the
     * order in which the solver looks at the candidates.
     *
     * @param scope the type that holds the overloads of the name
     * @param name  the name of the member
     * @param call  the call, the arguments of which name the member
     * @return the name of the member, or null when the arguments name none
     */
    private String targetByArguments(TypeNode scope,
                                    String name,
                                    NodeWithArguments<?> call) {
        List<String> arguments = argumentTypeNames(call);
        if (arguments.isEmpty()) {
            return null;
        }
        for (BehaviouralNode candidate : scope.members()) {
            if (candidate.simpleName().equals(name)
                    && candidate.parameterTypes().size() == arguments.size()
                    && candidate.parameterTypes().equals(arguments)) {
                return candidate.fqn();
            }
        }
        return null;
    }

    /**
     * The type of the project that the scope of a call stands for.
     *
     * <p>The scope is the receiver of the call. A call that is written
     * without a receiver has no scope that can be resolved, and the type
     * that holds the member is the answer then.
     *
     * @return the type, or null when the call reaches the JDK or a library
     */
    private ResolvedType scopeOf(MethodCallExpr call) {
        if (call.getScope().isEmpty()) {
            // The call is written without a receiver.
            return null;
        }
        try {
            return call.getScope().get().calculateResolvedType();
        } catch (RuntimeException ex) {
            // The receiver cannot be resolved: nothing is known about the
            // type that declares the member.
            return null;
        }
    }

    /**
     * The type of the project that an object creation builds.
     *
     * @return the type, or null when it is not one of the project
     */
    private TypeNode createdTypeOf(JavaModelBuilder builder, ObjectCreationExpr creation) {
        try {
            ResolvedType type = creation.getType().resolve();
            if (type instanceof ResolvedReferenceType referenceType) {
                return projectType(builder, referenceType.getQualifiedName());
            }
            return null;
        } catch (RuntimeException ex) {
            return null;
        }
    }

    /**
     * The types of the arguments of a call, the way the identity of a
     * member writes them.
     *
     * <p>An argument whose type cannot be resolved leaves the list empty:
     * the caller then keeps the member the solver named.
     */
    private List<String> argumentTypeNames(NodeWithArguments<?> call) {
        List<String> names = new ArrayList<>();
        for (ResolvedType type : argumentTypes(call)) {
            names.add(type.describe());
        }
        return names;
    }

    /**
     * The types of the arguments of a call.
     *
     * <p>An argument whose type cannot be resolved leaves the list empty:
     * the caller then keeps the member the solver named.
     */
    private List<ResolvedType> argumentTypes(NodeWithArguments<?> call) {
        List<ResolvedType> types = new ArrayList<>();
        for (Expression argument : call.getArguments()) {
            try {
                types.add(argument.calculateResolvedType());
            } catch (RuntimeException ex) {
                return List.of();
            }
        }
        return types;
    }

    /**
     * The overload that the arguments of a call make applicable.
     *
     * <p>The solver does not use the arguments in that order: it looks at
     * the candidates in an order that it does not fix, so the same call can
     * reach a different overload from one run to the next, and a call that
     * fits two of them is reported as an ambiguity and lost. An overload
     * that the arguments fit is the member the call reaches.
     *
     * @param referenceType the type that declares the overloads of the name
     * @param scope         the type of the model that declares them
     * @param name          the name of the member
     * @param call          the call, the arguments of which name the member
     * @return the name of the member, or null when the arguments fit none
     *         of the overloads or more than one of them
     */
    private String applicableOverload(ResolvedReferenceTypeDeclaration declaration,
                                      TypeNode scope,
                                      String name,
                                      NodeWithArguments<?> call) {
        List<ResolvedType> arguments = argumentTypes(call);
        if (arguments.isEmpty()) {
            return null;
        }
        String found = null;
        try {
            for (MethodUsage usage : declaration.getAllMethods()) {
                ResolvedMethodDeclaration candidate = usage.getDeclaration();
                if (!candidate.getName().equals(name)
                        || candidate.getNumberOfParams() != arguments.size()
                        || !fits(candidate, arguments)) {
                    continue;
                }
                if (found != null) {
                    // More than one overload fits: the solver decides.
                    return null;
                }
                found = memberFqn(scope.fqn(), candidate.getName(),
                        parameterTypeNames(candidate));
            }
        } catch (RuntimeException ex) {
            // The methods of the type cannot be looked at: the solver
            // decides.
            return null;
        }
        return found;
    }

    /**
     * Whether the arguments of a call fit the parameters of an overload.
     */
    private boolean fits(ResolvedMethodDeclaration candidate,
                         List<ResolvedType> arguments) {
        try {
            for (int i = 0; i < candidate.getNumberOfParams(); i++) {
                if (!candidate.getParam(i).getType().isAssignableBy(arguments.get(i))) {
                    return false;
                }
            }
            return true;
        } catch (RuntimeException ex) {
            // The types cannot be compared: the overload does not fit.
            return false;
        }
    }

    /**
     * The names of the parameter types of a declaration, the way the
     * identity of a member writes them.
     *
     * <p>The names are the ones the symbol solver gives the types, so that
     * the registration of a member and the call to it write the same name.
     */
    private static List<String> parameterTypeNames(List<Parameter> parameters) {
        List<String> names = new ArrayList<>();
        for (Parameter parameter : parameters) {
            names.add(typeNameOf(parameter.getType())
                    + (parameter.isVarArgs() ? VARIADIC : ""));
        }
        return names;
    }

    /** The names of the parameter types of a resolved member. */
    private static List<String> parameterTypeNames(ResolvedMethodLikeDeclaration declaration) {
        List<String> names = new ArrayList<>();
        for (int i = 0; i < declaration.getNumberOfParams(); i++) {
            names.add(declaration.getParam(i).getType().describe()
                    + (declaration.getParam(i).isVariadic() ? VARIADIC : ""));
        }
        return names;
    }

    /**
     * The name of a type, the way the identity of a member writes it.
     *
     * <p>A type that the solver cannot name keeps the name it was written
     * with: the member still has a name of its own, and the call to it
     * cannot be resolved anyway.
     */
    private static String typeNameOf(Type type) {
        try {
            return type.resolve().describe();
        } catch (RuntimeException ex) {
            return type.asString();
        }
    }
    /** Lowercases the first character of an identifier. */
    private String decapitalize(String name) {
        if (name.isEmpty()) {
            return name;
        }
        return Character.toLowerCase(name.charAt(0)) + name.substring(1);
    }

    /**
     * Records the type of a parameter.
     *
     * <p>The type is recorded by its qualified name when it can be resolved,
     * and by the name it was written with otherwise. The data clump criterion
     * reads the list to see which members take the same types.
     */
    private void recordParameterType(BehaviouralNode node,
                                         Parameter parameter,
                                         JavaModelBuilder builder) {
        Type type = parameter.getType();
        String name;
        if (type instanceof ClassOrInterfaceType referenceType) {
            String qualified = resolveReferenceType(referenceType)
                    .map(ResolvedReferenceType::getQualifiedName)
                    .orElse(null);
            TypeNode project = projectType(builder, qualified);
            if (project != null) {
                name = project.fqn();
            } else {
                name = qualified != null ? qualified : referenceType.getNameAsString();
            }
        } else {
            name = type.asString();
        }
        node.addParameterType(name);
        // A member that takes a type depends on it.
        recordTypeReference(builder, node, type, node.sourceFile(), lineOf(type, node.startLine()));
    }

    /**
     * Records that an entity names a type of the project.
     *
     * <p>Only the types of the project are recorded: a type of the JDK is
     * not part of the model, and an edge to it would say nothing about the
     * coupling of the project.
     *
     * <p>The name is counted as well, so that the report says how many of
     * the type names the frontend looked for and how many of them it found.
     * A type that the solver names and that the model does not hold belongs
     * to a library: the frontend never looked for it in the project, and its
     * absence from the model is not a gap in the model. A name that the
     * solver cannot resolve is a name that was looked for and not found.
     *
     * @param builder the model of the project
     * @param source  the entity that names the type
     * @param type    the type as it was written
     * @param file    the file the type stands in
     * @param line    the line the type stands on
     * @return the type of the project, or null when there is none
     */
    private TypeNode recordTypeReference(JavaModelBuilder builder,
                                     io.github.maijunsec.archanalyzer.core.model.ModelEntity source,
                                     Type type,
                                     String file,
                                     int line) {
        if (!(type instanceof ClassOrInterfaceType writtenType)) {
            return null;
        }
        ResolvedType resolved = resolveType(writtenType);
        if (resolved == null) {
            // The solver could not name the type. The frontend looked for it
            // in the project and did not find it, and the place it stands is
            // kept so that the list of them can be looked at.
            builder.countUnresolved(ReferenceKind.TYPE, file, line,
                    writtenType.getNameAsString());
            return null;
        }
        if (resolved.isTypeVariable()) {
            // A type variable is a placeholder that the declaration itself
            // fills in. It is not a name of the project, and the frontend
            // never looked for it in it.
            return null;
        }
        if (!(resolved instanceof ResolvedReferenceType referenceType)) {
            return null;
        }
        TypeNode target = projectType(builder, referenceType.getQualifiedName());
        if (target == null) {
            // The solver names the type and the model does not hold it: the
            // type belongs to the JDK or to a library. The frontend never
            // looked for it in the project, and its absence from the model
            // is not a gap in the model.
            return null;
        }
        builder.countReference(ReferenceKind.TYPE, true);
        if (target == source) {
            return null;
        }
        builder.recordReference(source, target);
        return target;
    }

    /**
     * The type of a supertype.
     *
     * <p>The symbol solver names the type when the source root follows the
     * layout of the packages. When it does not - a repository whose modules
     * live in their own directories is the normal case - the solver cannot
     * name it, and the inheritance edge is lost. The model holds every type
     * that was parsed, so the name of the supertype and the package of the
     * type that declares it are enough to find it there.
     *
     * <p>The order of the attempts is the one the other frontends use: the
     * solver first, then the qualified name, then the package of the
     * declaring type, and finally a name that only one type of the project
     * has.
     *
     * @param supertype the supertype as it was written
     * @param owner     the type that declares it
     * @param builder   the model of the project
     * @return the type, or null when it is not one of the project
     */
    private TypeNode findSupertypeInModel(ClassOrInterfaceType supertype,
                                       TypeNode owner,
                                       JavaModelBuilder builder) {
        String name = supertype.getNameAsString();
        String qualified = qualifiedName(supertype);
        if (qualified.contains(".")) {
            TypeNode node = builder.typeByFqn(qualified);
            if (node != null) {
                return node;
            }
        }
        PackageNode pkg = owner.owningPackage();
        if (pkg != null) {
            TypeNode node = builder.typeByFqn(pkg.fqn() + "." + name);
            if (node != null) {
                return node;
            }
        }
        TypeNode found = null;
        for (TypeNode candidate : builder.types().values()) {
            if (!candidate.simpleName().equals(name)) {
                continue;
            }
            if (found != null) {
                // Two types of the project have the name: the choice would
                // be a guess, and a wrong link is worse than no link.
                return null;
            }
            found = candidate;
        }
        return found;
    }

    /** The name of a type as it was written, with the scopes in front of it. */
    private String qualifiedName(ClassOrInterfaceType type) {
        Optional<ClassOrInterfaceType> scope = type.getScope();
        if (scope.isEmpty()) {
            return type.getNameAsString();
        }
        return qualifiedName(scope.get()) + "." + type.getNameAsString();
    }

    private Optional<ResolvedReferenceType> resolveReferenceType(ClassOrInterfaceType type) {
        ResolvedType resolved = resolveType(type);
        if (resolved instanceof ResolvedReferenceType referenceType) {
            return Optional.of(referenceType);
        }
        return Optional.empty();
    }

    /**
     * The type that a name stands for, as the symbol solver sees it.
     *
     * @param type the type as it was written
     * @return the resolved type, or null when the solver could not name it
     */
    private ResolvedType resolveType(ClassOrInterfaceType type) {
        try {
            return type.resolve();
        } catch (RuntimeException ex) {
            // Unresolvable types are counted by the caller.
            return null;
        }
    }

    // ---- package dependencies ------------------------------------------------

    /**
     * Derives package-level dependencies from the type level relations, so that
     * the architecture analysis works on the same edges the metrics use.
     */
    private void linkPackageDependencies(SystemModel model, JavaModelBuilder builder) {
        for (TypeNode type : model.types()) {
            PackageNode from = type.owningPackage();
            if (from == null) {
                continue;
            }
            for (BehaviouralNode member : type.members()) {
                for (String calledTypeFqn : member.calledTypes()) {
                    TypeNode called = projectType(builder, calledTypeFqn);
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
}
