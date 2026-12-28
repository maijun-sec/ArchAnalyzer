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

package io.github.maijunsec.archanalyzer.cxx;

import io.github.maijunsec.archanalyzer.core.detection.Baseline;
import io.github.maijunsec.archanalyzer.core.detection.BaselineLoader;
import io.github.maijunsec.archanalyzer.core.detection.Rule;
import io.github.maijunsec.archanalyzer.core.detection.RuleLoader;
import io.github.maijunsec.archanalyzer.core.frontend.FrontendException;
import io.github.maijunsec.archanalyzer.core.frontend.GlobalAccessScanner;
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

import java.io.IOException;
import java.lang.foreign.MemorySegment;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

/**
 * The C and C++ frontend: parses translation units with libclang and projects
 * them onto the language-agnostic core model.
 *
 * <p>The frontend reads the compile database of the project, so every file is
 * parsed with exactly the flags that its own build uses. The translation unit
 * is then walked once, and everything the model needs is captured while the
 * walk runs: a cursor is only valid while libclang is visiting it.
 *
 * <p>The mapping onto the model is the following.
 *
 * <ul>
 *   <li>a namespace becomes a package, a directory without a namespace becomes
 *       a package of its own;</li>
 *   <li>a class, a struct, a union and an enum become types;</li>
 *   <li>a method, a constructor, a destructor and a free function become
 *       behavioural nodes;</li>
 *   <li>a field and a global variable become structural nodes;</li>
 *   <li>a base class becomes an inheritance edge;</li>
 *   <li>a call becomes a call edge and a member access becomes a data access;</li>
 *   <li>a variable of file scope becomes an attribute of its package, and the
 *       member that reads it becomes an edge of the kind global access.</li>
 * </ul>
 */
public final class ClangFrontend implements SourceFrontend {

    /** The file extensions that are parsed. */
    private static final Set<String> SOURCE_EXTENSIONS = Set.of(
            ".c", ".cc", ".cpp", ".cxx", ".c++", ".h", ".hh", ".hpp", ".hxx", ".h++", ".inl");

    /**
     * The cursor kinds that introduce a decision point.
     *
     * <p>A switch statement is not a decision of its own: its cases are, and
     * they are counted one by one, the same way the labels of a switch are
     * counted in the other languages.
     *
     * <p>A try block is not a decision point either: the catch clauses
     * beside it are the alternatives to the block, and they are counted.
     * This is the definition the metric definitions of this repository write
     * down, and the one the other frontends follow.
     */
    private static final Set<Integer> DECISION_KINDS = Set.of(
            CursorKind.IF_STMT, CursorKind.FOR_STMT, CursorKind.CXX_FOR_RANGE_STMT,
            CursorKind.WHILE_STMT, CursorKind.DO_STMT, CursorKind.CASE_STMT,
            CursorKind.DEFAULT_STMT, CursorKind.CONDITIONAL_OPERATOR,
            CursorKind.CXX_CATCH_STMT);

    /**
     * The cursor kinds that open a control structure, and so raise the
     * nesting depth.
     *
     * <p>A block on its own does not count, and a catch clause does not
     * either, because a catch clause is an alternative to the block of the
     * try statement rather than something nested inside it.
     */
    private static final Set<Integer> BLOCK_KINDS = Set.of(
            CursorKind.IF_STMT, CursorKind.FOR_STMT, CursorKind.CXX_FOR_RANGE_STMT,
            CursorKind.WHILE_STMT, CursorKind.DO_STMT, CursorKind.SWITCH_STMT,
            CursorKind.CXX_TRY_STMT);

    /** The kinds that introduce a type. */
    private static final Set<Integer> TYPE_KINDS = Set.of(
            CursorKind.CLASS_DECL, CursorKind.CLASS_TEMPLATE,
            CursorKind.CLASS_TEMPLATE_PARTIAL_SPECIALIZATION,
            CursorKind.STRUCT_DECL, CursorKind.UNION_DECL, CursorKind.ENUM_DECL);

    /**
     * The names that belong to the language or to the standard library.
     *
     * <p>They are never part of the model of a project, so a reference to one
     * of them is not a reference that went unresolved.
     */
    private static final Set<String> EXTERNAL_TYPES = Set.of(
            "void", "bool", "char", "char8_t", "char16_t", "char32_t", "wchar_t",
            "short", "int", "long", "float", "double", "signed", "unsigned",
            "size_t", "ssize_t", "ptrdiff_t", "intptr_t", "uintptr_t",
            "int8_t", "int16_t", "int32_t", "int64_t",
            "uint8_t", "uint16_t", "uint32_t", "uint64_t",
            "auto", "nullptr_t", "FILE", "string", "ostream", "istream",
            "string_view", "stringstream", "vector", "map", "set", "pair",
            "shared_ptr", "unique_ptr", "weak_ptr", "optional", "variant");

    /**
     * The prefix of the names of the functions that the compiler provides.
     *
     * <p>The compiler reserves the name that begins with {@code __builtin_}
     * for the functions that it builds into the program: {@code
     * __builtin_va_start} and {@code __builtin_expect} among them. No file
     * of a project declares them, and the compiler reports them at the
     * place where they are used, as if the file that used them had
     * declared them.
     */
    private static final String COMPILER_FUNCTION_PREFIX = "__builtin_";

    /**
     * The prefix of the namespace that an anonymous namespace carries.
     *
     * <p>It is not a name that the model knows, so a type of an anonymous
     * namespace is named by the part that stands behind it.
     */
    private static final String ANONYMOUS_NAMESPACE = "(anonymous namespace)::";

    /**
     * The keywords that the language writes in front of the name of a type.
     *
     * <p>C writes the name of a structure as {@code struct point}, and C++
     * writes the name of a scoped enumeration as {@code enum class Color}.
     * The keyword tells which kind of type a name is, and not which type
     * it is. The longest keyword comes first, for the name of a scoped
     * enumeration begins with the keyword of an enumeration.
     */
    private static final List<String> TYPE_KEYWORDS = List.of(
            "enum class ", "enum struct ", "class ", "struct ", "union ", "enum ");

    /**
     * The depth at which the walk through an expression stops.
     *
     * <p>Clang wraps the values of an expression in a tree of wrappers, and
     * a program that nests its expressions deeply enough reaches this bound.
     * The walk stops there: an expression that is nested deeper than this
     * holds no call that a call chain would name.
     */
    private static final int MAX_EXPRESSION_DEPTH = 200;

    /**
     * The access levels of libclang, as its own enumeration numbers them.
     *
     * <p>They are the values of {@code CX_CXXAccessSpecifier}: an invalid
     * access specifier, a public one, a protected one and a private one.
     */
    private static final int ACCESS_INVALID = 0;
    private static final int ACCESS_PUBLIC = 1;
    private static final int ACCESS_PROTECTED = 2;
    private static final int ACCESS_PRIVATE = 3;

    /**
     * The extensions of the files that the parser reads as C.
     *
     * <p>The rule is the one of the compiler driver: a file whose extension
     * names a C file is read as C, and a file whose extension names a C++
     * file is read as C++. A C translation unit has no access levels at
     * all, which is why the members of a C structure belong to the file
     * that holds them rather than to a section of a class.
     */
    private static final Set<String> C_EXTENSIONS = Set.of(".c", ".h");

    /** The kinds that introduce a member function. */
    private static final Set<Integer> METHOD_KINDS = Set.of(
            CursorKind.CXX_METHOD, CursorKind.CXX_CONSTRUCTOR, CursorKind.CXX_DESTRUCTOR,
            CursorKind.CXX_CONVERSION, CursorKind.FUNCTION_DECL,
            CursorKind.FUNCTION_TEMPLATE);

    /**
     * The kinds of a template parameter.
     *
     * <p>A template parameter is a formal parameter of a template. It is not
     * a type of the project, and a reference to one is not a reference that
     * went unresolved: the frontend never looked for it among the types of
     * the project.
     */
    private static final Set<Integer> TEMPLATE_PARAMETER_KINDS = Set.of(
            CursorKind.TEMPLATE_TYPE_PARAMETER, CursorKind.NON_TYPE_TEMPLATE_PARAMETER);

    /**
     * The name that clang gives to the canonical type of a template
     * parameter.
     *
     * <p>libclang does not give a template parameter a type of its own: the
     * canonical name of such a type is the one that the abstract syntax tree
     * of clang uses for it, {@code type-parameter-<depth>-<index>}.
     */
    private static final String TEMPLATE_PARAMETER_PREFIX = "type-parameter-";

    /**
     * The body of every member of the project, keyed by the name of the member.
     *
     * <p>A member of a C or C++ program is reported more than once: a
     * declaration in a header and its definition in a source file are two
     * reports of one member. The body that the accesses to the global data are
     * looked for in is the body of the report that holds the most of it, the
     * same rule that the size of the member follows.
     */
    private final Map<String, MemberBody> memberBodies = new LinkedHashMap<>();

    /** The lines of the files of the project, read once and kept. */
    private final Map<String, List<String>> fileLines = new LinkedHashMap<>();

    /**
     * The body of a member: the lines of a file, and the names that the member
     * declares itself.
     *
     * @param file      the file the body stands in
     * @param startLine the first line of the body
     * @param endLine   the last line of the body
     * @param locals    the names of the parameters and of the local variables
     *                  of the member, the ones that hide a global
     */
    private record MemberBody(String file, int startLine, int endLine, Set<String> locals) {
    }

    @Override
    public String languageId() {
        return "cxx";
    }

    @Override
    public String displayName() {
        return "C/C++ (libclang)";
    }

    /**
     * The rules that fit C and C++.
     *
     * <p>They differ from the rules of the core where the language makes a
     * difference: C and C++ have no interfaces. They do have accessors,
     * although the language does not know them: a getter is a method that
     * somebody wrote by hand, and the frontend recognises it by the shape of
     * its body and by the name it carries, so that the data class criterion
     * can tell the plumbing of a type from its behaviour.
     */
    @Override
    public List<Rule> defaultRules() {
        return defaultRules(BaselineLoader.bundled());
    }

    /**
     * The rules of C and C++, resolved against a baseline.
     *
     * @param baseline the thresholds the conditions refer to
     * @return the rules of this frontend
     */
    @Override
    public List<Rule> defaultRules(Baseline baseline) {
        try {
            return RuleLoader.loadResource("/rules/cxx-flaws.yml", baseline);
        } catch (IOException ex) {
            throw new FrontendException("could not read the rules of the C/C++ frontend", ex);
        }
    }

    @Override
    public SystemModel parse(ParseRequest request) {
        List<Path> sources = new ArrayList<>();
        List<Path> roots = new ArrayList<>();
        for (Path root : request.sourceRoots()) {
            for (Path file : sourcesOf(root, request)) {
                sources.add(file);
                roots.add(root);
            }
        }
        if (sources.isEmpty()) {
            throw new FrontendException("no C or C++ source files found under "
                    + request.sourceRoots());
        }

        CompileDatabase database = CompileDatabase.load(request.compileDatabase());
        SystemModel model = new SystemModel("cxx-analysis");
        // The frontend looks for all four kinds of reference, so that the
        // accuracy audit can tell "nothing was found" from "nothing was
        // looked for".
        model.declareAllReferenceKinds();
        CxxModelBuilder builder = new CxxModelBuilder(model);

        List<String> includePaths = includePathsOf(sources);

        // The files that belong to the project. A type that is declared
        // outside of them belongs to a library and not to the project.
        ProjectScope scope = ProjectScope.of(request);

        LibClang clang = ClangLibrary.load();
        MemorySegment index = clang.createIndex();
        List<Unit> units = new ArrayList<>();
        try {
            // The flags of every file, and the translation unit of every
            // file. A file that the compile database does not know is a
            // header, and it is parsed with the flags of a translation unit
            // that includes it.
            Map<Path, List<String>> flags = new LinkedHashMap<>();
            Map<Path, Unit> parsed = new LinkedHashMap<>();
            Map<Path, Set<String>> inclusions = new LinkedHashMap<>();

            // The files that the database knows are the translation units of
            // the build. They are parsed first, for they tell which files
            // the build includes and with which flags.
            for (int i = 0; i < sources.size(); i++) {
                Path file = sources.get(i);
                if (!database.knows(file)) {
                    continue;
                }
                List<String> fileFlags = database.flagsFor(file);
                Set<String> included = new LinkedHashSet<>();
                Unit unit = readUnit(clang, index, file, roots.get(i), fileFlags,
                        scope, null, 0, included);
                parsed.put(key(file), unit);
                flags.put(key(file), fileFlags);
                inclusions.put(key(file), included);
            }

            // A file that the database does not know is a header of the
            // project. It is not compiled on its own: it is included by a
            // translation unit of the build, and the flags of that
            // translation unit are the ones the header was written for.
            // They hold the include paths of the build and of the standard
            // library, and a header that is parsed without them finds no
            // standard library at all. Its templates then lose their
            // bodies, for the parser cannot even read them.
            for (int i = 0; i < sources.size(); i++) {
                Path file = sources.get(i);
                if (database.knows(file)) {
                    continue;
                }
                List<String> fileFlags = headerFlags(file, database, inclusions,
                        includePaths);
                Unit unit = readUnit(clang, index, file, roots.get(i), fileFlags,
                        scope, null, 0, null);
                parsed.put(key(file), unit);
                flags.put(key(file), fileFlags);
            }

            for (Path file : sources) {
                units.add(parsed.get(key(file)));
            }

            // The bodies of the templates come back. The parser holds
            // the body of a template to itself when the template is only
            // instantiated where it is used, so a second pass asks for the
            // instantiations that the project itself names. The parse that
            // holds more cursors is the one that is kept, so a body that the
            // first parse already held is not lost.
            units = recoverTemplateBodies(clang, index, units, flags, scope);
        } finally {
            clang.disposeIndex(index);
        }

        // The model is built in two passes. The first pass registers every
        // type of every translation unit, the second one registers the
        // members. The order matters: a type that is declared in a header and
        // defined in a source file is only one type when the source file is
        // read after the header has been read.
        memberBodies.clear();
        fileLines.clear();
        for (Unit unit : units) {
            registerTypes(unit, builder);
        }
        for (Unit unit : units) {
            registerMembers(unit, builder);
        }

        // The references are linked when every type of the project is
        // known. A reference that is read before the declaration it names
        // is registered would be a gap in the model, and the order of the
        // files is the order of the directories: the file that is read
        // first would lose every attribute that a header later in the
        // walk declares.
        // The types of the model, by the place where they are declared. A
        // header of the project is read on its own and in the units that
        // include it, and the name of a declaration may change with the
        // macros of the build: a header that is read on its own does not
        // have the macros that the file that includes it defines. The place
        // where a declaration stands is the same in both readings, and it is
        // what tells one declaration from another.
        Map<String, TypeNode> typesByDeclaration = new HashMap<>();
        for (Unit unit : units) {
            for (CursorInfo info : unit.cursors) {
                if (!TYPE_KINDS.contains(info.kind())) {
                    continue;
                }
                TypeNode type = unit.types.get(info.id());
                if (type == null) {
                    continue;
                }
                String site = declarationSite(info.filePath(), info.startLine());
                if (site == null) {
                    continue;
                }
                if (unit.isOwn(info)) {
                    // The file that declares a type is the one that holds
                    // its members.
                    typesByDeclaration.put(site, type);
                } else {
                    typesByDeclaration.putIfAbsent(site, type);
                }
            }
        }

        for (Unit unit : units) {
            linkReferences(unit, builder, typesByDeclaration);
            // The accessors are marked at the very end, because the
            // judgement needs the edges of the model: the hierarchy tells
            // the state of a base class from the state of another type.
            markAccessors(unit, builder, unit.complexity, unit.children);
        }

        // The global variables the members read. They are looked for last,
        // because the globals of the whole project have to be known before a
        // single body is read.
        linkGlobalAccesses(model, builder);

        linkPackageDependencies(model, builder);
        return model;
    }

    // ---- one translation unit -----------------------------------------------

    private Unit readUnit(LibClang clang,
                          MemorySegment index,
                          Path file,
                          Path root,
                          List<String> flags,
                          ProjectScope scope,
                          String content,
                          int lastLine,
                          Set<String> included) {
        MemorySegment unit = clang.parseTranslationUnit(index, file.toString(), flags, content);
        try {
            reportDiagnostics(clang, unit, file, lastLine > 0);
            if (included != null) {
                included.addAll(clang.inclusionsOf(unit));
            }

            MemorySegment tuCursor = clang.translationUnitCursor(unit);
            long mainFile = clang.cursorFileId(tuCursor);

            // Every cursor is kept, not only the ones of the file itself. A
            // type that comes from an included header has to be known before
            // the members of this file are registered, because a definition
            // outside of the class belongs to the declaration in the header.
            List<CursorInfo> cursors = new ArrayList<>();
            MemorySegment stub = collectingStub(clang, mainFile, cursors, scope);
            clang.visitChildren(tuCursor, stub);

            return new Unit(file, root, mainFile, isCpp(flags, file), cursors, scope);
        } finally {
            clang.disposeTranslationUnit(unit);
        }
    }

    /**
     * The visitor that collects the cursors of a translation unit.
     *
     * <p>Not every cursor is worth describing. A cursor of another file than
     * the one that was parsed belongs to no part of the model, unless it is
     * a type or the base class of a type: the types of a header have to be
     * known, because a definition outside of the class belongs to the
     * declaration in the header, and the base class of such a type is an
     * edge of the model.
     *
     * <p>Describing a cursor costs a dozen round trips to the parser, and a
     * translation unit that includes a standard library holds hundreds of
     * thousands of cursors. The ones that cannot matter are therefore left
     * alone, and the tree below them is not walked at all.
     */
    private MemorySegment collectingStub(LibClang clang,
                                         long mainFileId,
                                         List<CursorInfo> cursors,
                                         ProjectScope scope) {
        return clang.visitorStub((cursor, parent, data) -> {
            int kind = clang.cursorKind(cursor);
            if (TYPE_KINDS.contains(kind)) {
                // A type of the standard library, and a type of a file
                // outside the project, are not part of the model of a
                // project, and neither is anything below them.
                String path = clang.cursorFilePath(cursor);
                if (isExternalType(clang, cursor, path, scope)) {
                    return 1;
                }
                CursorInfo info = describe(clang, cursor, parent, path);
                if (info != null) {
                    cursors.add(info);
                }
                return 2;
            }
            if (kind == CursorKind.NAMESPACE) {
                // The whole of the standard library hangs under the namespace
                // std, and none of it belongs to the model of a project. A
                // namespace of a file outside the project belongs to the
                // library that the project builds against.
                String path = clang.cursorFilePath(cursor);
                if (isExternalNamespace(clang, cursor, path, scope)) {
                    return 1;
                }
                CursorInfo info = describe(clang, cursor, parent, path);
                if (info != null) {
                    cursors.add(info);
                }
                return 2;
            }
            if (kind == CursorKind.CXX_BASE_SPECIFIER) {
                // The base class of a class that a header declares is an edge
                // of the model, even though the header is not the file that
                // was parsed.
                CursorInfo info = describe(clang, cursor, parent, null);
                if (info == null) {
                    return 1;
                }
                cursors.add(info);
                return info.fileId() == mainFileId ? 2 : 1;
            }
            if (clang.cursorFileId(cursor) != mainFileId) {
                // Only the code of the file that was parsed is analysed.
                return 1;
            }
            CursorInfo info = describe(clang, cursor, parent, null);
            if (info != null) {
                cursors.add(info);
            }
            // Recurse so that the whole tree is visited in one pass.
            return 2;
        });
    }

    /**
     * Whether a type belongs to a library rather than to the project.
     *
     * <p>The name of the type tells the standard library: it lives in the
     * namespace {@code std}, and the inline namespace of libc++,
     * {@code std::__1}, is a part of it.
     *
     * <p>The file that declares the type tells the rest. A type that is
     * declared in a file outside the project belongs to a library that the
     * project builds against: the implementation details of the standard
     * library, and the headers of a third party library. The file decides
     * it, and not the name of the type, for a type of the project may well
     * be called {@code Widget}.
     *
     * <p>A file whose path is not known leaves the question to the name of
     * the type alone.
     */
    private boolean isExternalType(LibClang clang, MemorySegment cursor,
                                   String filePath, ProjectScope scope) {
        String spelling = clang.typeSpelling(clang.canonicalType(clang.cursorType(cursor)));
        if (isStandardLibrary(spelling)) {
            return true;
        }
        if (filePath == null || filePath.isBlank()) {
            return false;
        }
        return !scope.contains(filePath);
    }

    /**
     * Whether a namespace belongs to a library rather than to the project.
     *
     * <p>The whole of the standard library hangs under the namespace
     * {@code std}, and the namespaces of the implementation details of the
     * libraries hang under a file outside the project.
     */
    private boolean isExternalNamespace(LibClang clang, MemorySegment cursor,
                                        String filePath, ProjectScope scope) {
        if ("std".equals(clang.cursorSpelling(cursor))) {
            return true;
        }
        if (filePath == null || filePath.isBlank()) {
            return false;
        }
        return !scope.contains(filePath);
    }

    private void reportDiagnostics(LibClang clang, MemorySegment unit, Path file,
                                   boolean quiet) {
        for (LibClang.Diagnostic diagnostic : clang.diagnostics(unit)) {
            if (quiet) {
                // The second parse is a step of the analysis and not the
                // file of the project: what it reports is about the
                // instantiations that the frontend added itself.
                continue;
            }
            if (diagnostic.severity() >= 3) {
                // The diagnostic stands where it stands: in the header that
                // was included, not in the file that was parsed.
                String where = diagnostic.file() == null || diagnostic.file().isBlank()
                        ? file.toString()
                        : diagnostic.file();
                System.err.println("[clang error] " + where + ":" + diagnostic.line()
                        + ":" + diagnostic.column() + ": " + diagnostic.message());
            }
        }
    }

    // ---- capturing the tree --------------------------------------------------

    /**
     * Everything the model needs to know about one cursor.
     *
     * <p>The identity of a cursor is built from its kind, its name, its range
     * and the node it points at. The node alone is not enough, because the
     * statements of a function share the node of that function, and the
     * columns are needed as well, because the nested expressions of a line
     * begin at the same place.
     */
    private record CursorInfo(int kind,
                              String kindName,
                              String spelling,
                              String id,
                              String parentId,
                              String semanticParentId,
                              String semanticParentSpelling,
                              int semanticParentKind,
                              int startLine,
                              int startColumn,
                              int endLine,
                              int endColumn,
                              long fileId,
                              String filePath,
                              String typeSpelling,
                              String canonicalTypeSpelling,
                              String typeFilePath,
                              String referencedSpelling,
                              String referencedParentSpelling,
                              int referencedParentKind,
                              String referencedParentFilePath,
                              int referencedParentLine,
                              int referencedKind,
                              String referencedFilePath,
                              int accessSpecifier,
                              boolean isStatic,
                              boolean isAbstract,
                              String binaryOperator,
                              int parameterCount,
                              String resultTypeSpelling,
                              int referencedArity,
                              boolean templateParameter,
                              int templateKind) {
    }

    /**
     * Describes a cursor.
     *
     * @param filePath the path of the file that the cursor stands in, when
     *                 the caller has already read it
     */
    private CursorInfo describe(LibClang clang, MemorySegment cursor, MemorySegment parent,
                                String filePath) {
        int kind = clang.cursorKind(cursor);
        String kindName = clang.cursorKindSpelling(kind);
        String spelling = canonicalAggregateName(clang.cursorSpelling(cursor));
        int[] extent = clang.cursorExtentOf(cursor);
        int startLine = extent[0];
        int startColumn = extent[1];
        int endLine = extent[2];
        int endColumn = extent[3];
        long data = clang.cursorId(cursor);

        MemorySegment semantic = clang.cursorSemanticParent(cursor);
        boolean hasSemantic = !clang.cursorIsNull(semantic);
        int semanticKind = hasSemantic ? clang.cursorKind(semantic) : 0;

        String referencedSpelling = null;
        String referencedParentSpelling = null;
        int referencedParentKind = 0;
        String referencedParentFilePath = null;
        int referencedParentLine = 0;
        int referencedKind = 0;
        String referencedFilePath = null;
        int referencedArity = -1;
        if (kind == CursorKind.CALL_EXPR || kind == CursorKind.MEMBER_REF_EXPR
                || kind == CursorKind.DECL_REF_EXPR || kind == CursorKind.TYPE_REF) {
            MemorySegment referenced = clang.cursorReferenced(cursor);
            if (!clang.cursorIsNull(referenced)) {
                // The kind of the declaration that is named tells a field of a
                // type from a parameter, a local variable or a function.
                referencedKind = clang.cursorKind(referenced);
                referencedSpelling = clang.cursorSpelling(referenced);
                MemorySegment owner = clang.cursorSemanticParent(referenced);
                if (!clang.cursorIsNull(owner)) {
                    referencedParentKind = clang.cursorKind(owner);
                    // A function of the file has no owner: the
                    // translation unit is the file, and the name of the
                    // file is not the name of a type. The spelling of the
                    // translation unit is the path of the file, and a
                    // name that begins with a path names no member.
                    if (referencedParentKind != CursorKind.TRANSLATION_UNIT) {
                        referencedParentSpelling =
                                canonicalAggregateName(clang.cursorSpelling(owner));
                        // The place where the owner is declared. The name of
                        // a declaration may change with the macros of the
                        // build, and the place where it stands does not.
                        referencedParentFilePath = clang.cursorFilePath(owner);
                        referencedParentLine = clang.cursorStartLine(owner);
                    }
                }
                referencedFilePath = clang.cursorFilePath(referenced);
                if (kind == CursorKind.CALL_EXPR) {
                    // The number of parameters of the function that is
                    // called. It is what tells two overloads apart.
                    referencedArity = clang.cursorNumArguments(referenced);
                }
            }
        }

        String binaryOperator = null;
        if (kind == CursorKind.BINARY_OPERATOR) {
            binaryOperator = clang.binaryOperatorSpelling(
                    clang.cursorBinaryOperatorKind(cursor));
        }

        int access = 0;
        boolean isStatic = false;
        boolean isAbstract = false;
        if (METHOD_KINDS.contains(kind) || kind == CursorKind.FIELD_DECL) {
            access = clang.cursorAccessSpecifier(cursor);
            isStatic = clang.cursorIsStatic(cursor);
        }
        if (TYPE_KINDS.contains(kind)) {
            isAbstract = clang.recordIsAbstract(cursor);
        }

        // A template parameter is not a type of the project: it is a formal
        // parameter of the template that declares it. The cursor that a
        // reference points at says what kind of declaration it is, and the
        // canonical name of such a type is the one that clang gives to it.
        boolean templateParameter = false;
        if (kind == CursorKind.TYPE_REF) {
            templateParameter = TEMPLATE_PARAMETER_KINDS.contains(referencedKind);
        } else if (METHOD_KINDS.contains(kind)) {
            // The type that a member returns is a reference of its own, so
            // it has to be told apart from the type of the project.
            templateParameter = isTemplateParameterType(clang, clang.cursorResultType(cursor));
        }

        // The kind of the declaration that a template stands for: it is
        // what tells a class template from a struct template, for the
        // cursor of the template itself is a class template in both cases.
        int templateKind = 0;
        if (kind == CursorKind.CLASS_TEMPLATE
                || kind == CursorKind.CLASS_TEMPLATE_PARTIAL_SPECIALIZATION) {
            templateKind = clang.templateCursorKind(cursor);
        }

        boolean hasParent = parent != null && !clang.cursorIsNull(parent);
        int[] parentExtent = hasParent ? clang.cursorExtentOf(parent) : new int[4];
        int[] semanticExtent = hasSemantic ? clang.cursorExtentOf(semantic) : new int[4];
        return new CursorInfo(
                kind,
                kindName,
                spelling,
                identity(kind, spelling, startLine, startColumn, endLine, endColumn, data),
                hasParent ? identity(clang.cursorKind(parent),
                        canonicalAggregateName(clang.cursorSpelling(parent)),
                        parentExtent[0], parentExtent[1],
                        parentExtent[2], parentExtent[3],
                        clang.cursorId(parent)) : null,
                hasSemantic ? identity(clang.cursorKind(semantic),
                        canonicalAggregateName(clang.cursorSpelling(semantic)),
                        semanticExtent[0], semanticExtent[1],
                        semanticExtent[2], semanticExtent[3],
                        clang.cursorId(semantic)) : null,
                hasSemantic ? canonicalAggregateName(clang.cursorSpelling(semantic)) : null,
                semanticKind,
                startLine,
                startColumn,
                endLine,
                endColumn,
                clang.cursorFileId(cursor),
                filePath,
                typeSpellingOf(clang, cursor, kind),
                canonicalTypeSpellingOf(clang, cursor, kind),
                typeFilePathOf(clang, cursor, kind),
                referencedSpelling,
                referencedParentSpelling,
                referencedParentKind,
                referencedParentFilePath,
                referencedParentLine,
                referencedKind,
                referencedFilePath,
                access,
                isStatic,
                isAbstract,
                binaryOperator,
                clang.cursorNumArguments(cursor),
                resultTypeSpellingOf(clang, cursor, kind),
                referencedArity,
                templateParameter,
                templateKind);
    }

    /**
     * Whether a type is a template parameter.
     *
     * <p>libclang does not give a template parameter a type of its own: the
     * canonical name of such a type is the one that the abstract syntax tree
     * of clang uses for it, {@code type-parameter-<depth>-<index>}. It is
     * the only name that the library hands out for it.
     */
    private boolean isTemplateParameterType(LibClang clang, MemorySegment type) {
        if (type == null) {
            return false;
        }
        return isTemplateParameterName(clang.typeSpelling(clang.canonicalType(type)));
    }

    /**
     * Whether a canonical type name is the name of a template parameter.
     *
     * <p>The name of a template parameter in the abstract syntax tree of
     * clang is {@code type-parameter-<depth>-<index>}. A function type that
     * a template parameter stands for carries the name of the parameter in
     * front of its parentheses, and a parameter pack carries a tail of dots.
     */
    private static boolean isTemplateParameterName(String spelling) {
        if (spelling == null) {
            return false;
        }
        String value = spelling.trim();
        int parenthesis = value.indexOf('(');
        if (parenthesis > 0) {
            value = value.substring(0, parenthesis).trim();
        }
        if (value.endsWith("...")) {
            value = value.substring(0, value.length() - 3).trim();
        }
        return value.startsWith(TEMPLATE_PARAMETER_PREFIX);
    }

    private String typeSpellingOf(LibClang clang, MemorySegment cursor, int kind) {
        if (kind != CursorKind.TYPE_REF && kind != CursorKind.PARM_DECL
                && kind != CursorKind.FIELD_DECL && kind != CursorKind.CXX_BASE_SPECIFIER
                && kind != CursorKind.VAR_DECL) {
            return null;
        }
        String spelling = clang.typeSpelling(clang.cursorType(cursor));
        return spelling.isBlank() ? null : spelling;
    }

    /**
     * The canonical name of the type that a cursor mentions.
     *
     * <p>The canonical name is the name that the type really has, and it is
     * fully qualified: an alias is expanded into the type that it stands for,
     * and a template keeps its arguments. It is the name that tells one type
     * from another, whatever the code wrote.
     */
    private String canonicalTypeSpellingOf(LibClang clang, MemorySegment cursor, int kind) {
        if (kind != CursorKind.TYPE_REF && kind != CursorKind.CXX_BASE_SPECIFIER
                && kind != CursorKind.CLASS_DECL
                && kind != CursorKind.CLASS_TEMPLATE_PARTIAL_SPECIALIZATION) {
            return null;
        }
        String spelling = clang.typeSpelling(clang.canonicalType(clang.cursorType(cursor)));
        return spelling.isBlank() ? null : spelling;
    }

    /**
     * The file that declares the type that a cursor names.
     *
     * <p>It is the declaration of the canonical type, so that an alias
     * names the file of the type that it stands for and not the file of
     * the alias itself. It is what tells a type of the project from a type
     * of a library that the project builds against.
     *
     * <p>The path is null when the cursor names no type, and when the type
     * that it names has no declaration of its own: a primitive type has
     * none, and neither has a type that the language does not declare.
     */
    private String typeFilePathOf(LibClang clang, MemorySegment cursor, int kind) {
        MemorySegment type = null;
        if (kind == CursorKind.TYPE_REF || kind == CursorKind.CXX_BASE_SPECIFIER
                || kind == CursorKind.VAR_DECL || kind == CursorKind.FIELD_DECL
                || kind == CursorKind.PARM_DECL) {
            type = clang.cursorType(cursor);
        } else if (METHOD_KINDS.contains(kind)) {
            type = clang.cursorResultType(cursor);
        }
        if (type == null) {
            return null;
        }
        MemorySegment declaration = clang.typeDeclaration(clang.canonicalType(type));
        if (clang.cursorIsNull(declaration)) {
            return null;
        }
        return clang.cursorFilePath(declaration);
    }

    /**
     * The type that a function returns.
     *
     * <p>A function that returns a type depends on that type as much as one
     * that takes it as a parameter, and the coupling metrics have to see it.
     *
     * <p>The name that the type is written under may be another name for a
     * type: C writes {@code wint_t} for {@code unsigned int} and
     * {@code Point} for {@code struct point}. The type that the name stands
     * for is the type itself, and it is the one that the model knows, so the
     * canonical type is the one that is looked for.
     */
    private String resultTypeSpellingOf(LibClang clang, MemorySegment cursor, int kind) {
        if (!METHOD_KINDS.contains(kind)) {
            return null;
        }
        MemorySegment result = clang.canonicalType(clang.cursorResultType(cursor));
        String spelling = clang.typeSpelling(result);
        if (spelling.isBlank() || "void".equals(spelling)) {
            return null;
        }
        return spelling;
    }

    /**
     * The visibility of a member or of an attribute.
     *
     * <p>libclang answers with the access specifier that the language gave
     * to the declaration: {@code CX_CXXPublic}, {@code CX_CXXProtected} or
     * {@code CX_CXXPrivate}. A declaration that the language gave no access
     * to answers {@code CX_CXXInvalidAccessSpecifier}: a free function, a
     * global variable, a member of a C structure. Such a declaration is
     * {@link Visibility#PACKAGE}, the level that everything in the same file
     * can see.
     *
     * <p>A C translation unit states no access level at all, so every member
     * of one is {@link Visibility#PACKAGE} whatever the parser reports.
     *
     * @param cpp            whether the translation unit is read as C++
     * @param accessSpecifier the access specifier that libclang reported
     * @return the level of the declaration
     */
    private static Visibility visibilityOf(boolean cpp, int accessSpecifier) {
        if (!cpp) {
            return Visibility.PACKAGE;
        }
        return switch (accessSpecifier) {
            case ACCESS_PUBLIC -> Visibility.PUBLIC;
            case ACCESS_PROTECTED -> Visibility.PROTECTED;
            case ACCESS_PRIVATE -> Visibility.PRIVATE;
            default -> Visibility.PACKAGE;
        };
    }

    private static String identity(int kind, String spelling, int startLine,
                                   int startColumn, int endLine, int endColumn,
                                   long data) {
        return kind + "|" + spelling + "|" + startLine + "|" + startColumn
                + "|" + endLine + "|" + endColumn + "|" + data;
    }

    // ---- building the model --------------------------------------------------

    /**
     * One translation unit.
     *
     * <p>Every cursor of the unit is kept, not only the ones of the file that
     * was parsed: a type that comes from an included header has to be known
     * before the members of the file are registered, because a definition
     * outside of the class belongs to the declaration in the header.
     */
    private static final class Unit {
        private final Path file;
        private final Path root;
        private final long mainFileId;

        /** The files that belong to the project. */
        private final ProjectScope scope;

        /**
         * Whether the translation unit is read as C++.
         *
         * <p>A C translation unit has no access levels, so the visibility
         * of its members does not come from an access specifier.
         */
        private final boolean cpp;
        private final List<CursorInfo> cursors;
        private final Map<String, CursorInfo> byId = new LinkedHashMap<>();
        private final Map<String, TypeNode> types = new LinkedHashMap<>();
        private final Map<String, BehaviouralNode> methods = new LinkedHashMap<>();
        private final Map<String, StructuralNode> fields = new LinkedHashMap<>();
        private final List<Call> calls = new ArrayList<>();
        private final List<Access> accesses = new ArrayList<>();
        private final List<Inheritance> inheritances = new ArrayList<>();
        private final List<TypeReference> typeReferences = new ArrayList<>();
        private final Map<String, String> fieldTypes = new LinkedHashMap<>();

        /** The result type of every member, keyed by the cursor it came from. */
        private final Map<String, String> resultTypes = new LinkedHashMap<>();

        /**
         * The complexity of every function of the unit.
         *
         * <p>The accessors are marked when the whole model is known, and the
         * judgement needs the complexity of every function of the unit.
         */
        private Map<String, int[]> complexity = new LinkedHashMap<>();

        /**
         * The children of every cursor of the unit.
         *
         * <p>The accessors are marked when the whole model is known, and the
         * judgement needs the children of every cursor of the unit.
         */
        private Map<String, List<CursorInfo>> children = new LinkedHashMap<>();
        private final List<CursorInfo> methodCursors = new ArrayList<>();
        private final Map<String, String> qualifiedNames = new LinkedHashMap<>();
        private final Map<String, PackageNode> namespacePackages = new LinkedHashMap<>();
        private PackageNode rootPackage;

        Unit(Path file, Path root, long mainFileId, boolean cpp,
                  List<CursorInfo> cursors, ProjectScope scope) {
            this.file = file;
            this.root = root;
            this.mainFileId = mainFileId;
            this.cpp = cpp;
            this.cursors = cursors;
            this.scope = scope;
            for (CursorInfo info : cursors) {
                byId.put(info.id(), info);
            }
        }

        /** Whether the cursor belongs to the file that was parsed. */
        boolean isOwn(CursorInfo info) {
            return info.fileId() == mainFileId;
        }
    }

    /**
     * The files that belong to the project.
     *
     * <p>A type that is declared in a file outside of them belongs to a
     * library and not to the project: it is not part of the model of the
     * project, and a reference to it is neither a reference that was
     * resolved nor a gap in the model.
     *
     * <p>The project is what the analysis was pointed at: the source roots,
     * and the directory that holds the compile database. The latter is the
     * directory that the build of the project runs in, and a project that
     * keeps its own headers beside its sources has them inside it. The
     * headers of the standard library and of a third party library are
     * outside of it, and so are the implementation details of the
     * standard library.
     */
    private static final class ProjectScope {

        /** The directories that hold the files of the project. */
        private final List<Path> directories = new ArrayList<>();

        /** The files of the project that were named one by one. */
        private final Set<Path> files = new LinkedHashSet<>();

        private ProjectScope() {
        }

        /** The scope of the analysis that was asked for. */
        static ProjectScope of(ParseRequest request) {
            ProjectScope scope = new ProjectScope();
            for (Path root : request.sourceRoots()) {
                scope.add(root);
            }
            Path database = request.compileDatabase();
            if (database != null) {
                Path directory = database.toAbsolutePath().normalize().getParent();
                if (directory != null) {
                    scope.directories.add(directory);
                }
            }
            return scope;
        }

        /** Adds a source root: a directory of files, or a file of its own. */
        private void add(Path root) {
            Path absolute = root.toAbsolutePath().normalize();
            if (Files.isRegularFile(absolute)) {
                files.add(absolute);
            } else {
                directories.add(absolute);
            }
        }

        /**
         * Whether the file with the given path belongs to the project.
         *
         * @param path the path of the file, as the parser knows it
         * @return true when the file is one of the project
         */
        boolean contains(String path) {
            if (path == null || path.isBlank()) {
                return false;
            }
            Path file;
            try {
                file = Path.of(path).toAbsolutePath().normalize();
            } catch (InvalidPathException ex) {
                return false;
            }
            if (files.contains(file)) {
                return true;
            }
            for (Path directory : directories) {
                if (file.startsWith(directory)) {
                    return true;
                }
            }
            return false;
        }
    }

    /**
     * A call that a member performs.
     *
     * <p>The line is the line the call stands on.
     */
    private record Call(String methodId, String targetSpelling, String targetOwner,
                        int targetArity, int line, int targetKind,
                        String targetFilePath) {
    }

    /**
     * A reference to a member of a type.
     *
     * <p>The kind of the declaration that is named tells an attribute of a
     * type from a constant of an enumeration or from a static member, and
     * only the first of them is an attribute of the model.
     *
     * <p>The line is the line the reference stands on.
     */
    private record Access(String methodId, String memberSpelling, String memberOwner,
                          int referencedKind, int referencedParentKind, int line,
                          String referencedFilePath, String ownerFilePath,
                          int ownerLine) {
    }

    /**
     * A base class of a type.
     *
     * <p>The line is the line of the base specifier, which is the line the
     * name of the base class stands on.
     */
    /**
     * A base class of a type.
     *
     * <p>The line is the line of the base specifier, which is the line the
     * name of the base class stands on.
     *
     * <p>The path is the file that declares the base class. It is what
     * tells a base class of the project from a base class of a library.
     */
    private record Inheritance(String typeId, String baseName, int line,
                               String baseFilePath) {
    }

    /**
     * A type that is named in the code.
     *
     * <p>The owner is the identity of the cursor that names the type: a method
     * when the type appears in a signature or in the body, a type when it
     * appears in a field.
     *
     * <p>The name of the type is the canonical name of it, for the canonical
     * name is the name of the type itself, and an alias is expanded into the
     * type that it stands for.
     *
     * <p>The line is the line the name of the type stands on, and 0 when it is
     * not known: the type that a member returns is named in a declaration
     * whose line the parser does not hand out.
     */
    private record TypeReference(String ownerId, String targetSpelling, String targetOwner,
                                 int line, String typeFilePath,
                                 boolean templateParameter) {
    }

    /**
     * Registers every type of a translation unit.
     *
     * <p>The types of the included headers are registered as well, because
     * the members that a source file defines outside of the class belong to
     * the declaration in the header.
     */
    private void registerTypes(Unit unit, CxxModelBuilder builder) {
        // The packages: a namespace, or the directory of the file. Two files
        // of different directories belong to different packages, so that the
        // architecture analysis can tell them apart.
        String directory = directoryOf(unit.file, unit.root);
        unit.rootPackage = builder.packageFor(directory, directory,
                PackageNode.Kind.DIRECTORY, null, unit.file.toString());

        for (CursorInfo info : unit.cursors) {
            if (!TYPE_KINDS.contains(info.kind()) || info.spelling().isBlank()) {
                continue;
            }
            if (isUnnamedAggregate(info)) {
                // An aggregate without a name is not a type of the model.
                // The parser names it after the file and the line it stands
                // on, and a reader of the report has no use for that. Its
                // members belong to the type that holds it, which is what
                // the language says as well.
                continue;
            }
            String name = nameOfType(info);
            String ownerFqn = qualifiedNameOf(info.semanticParentId(), unit);
            String fqn = ownerFqn.isEmpty() ? name : ownerFqn + "::" + name;
            if (isStandardLibrary(fqn)) {
                // The standard library is not part of the model of a
                // project: its types would pollute the packages and the
                // coupling, and a rule would be raised against them.
                continue;
            }
            unit.qualifiedNames.put(info.id(), fqn);

            PackageNode owner = packageOf(info.semanticParentId(), unit, builder);
            TypeNode type = builder.addType(fqn, name, typeKindOf(info),
                    info.isAbstract(), owner, unit.file.toString(),
                    info.startLine(), info.endLine());
            unit.types.put(info.id(), type);
        }
    }

    /**
     * Registers the members of a translation unit and the edges between them.
     *
     * <p>Only the cursors of the file itself are members of it. The ones that
     * come from an included header belong to that header, and they are read
     * when the header itself is parsed.
     */
    private void registerMembers(Unit unit, CxxModelBuilder builder) {
        List<CursorInfo> cursors = unit.cursors;

        // The complexity and the nesting of every function, computed before the
        // members are created, because the complexity belongs to the method.
        Map<String, int[]> complexity = computeComplexity(unit);
        unit.complexity = complexity;

        // The children of every cursor, so that the parameters of a function
        // can be found and the chains of calls can be followed.
        Map<String, List<CursorInfo>> children = childrenOf(unit);
        unit.children = children;

        // The number of parameters of a function template. libclang does not
        // count them, so they are counted here: a template is a member of
        // the model like any other function, and the number of its
        // parameters is a part of its name.
        Map<String, Integer> arity = new LinkedHashMap<>();
        for (CursorInfo info : cursors) {
            if (info.kind() != CursorKind.FUNCTION_TEMPLATE) {
                continue;
            }
            int count = 0;
            for (CursorInfo child : children.getOrDefault(info.id(), List.of())) {
                if (child.kind() == CursorKind.PARM_DECL) {
                    count++;
                }
            }
            arity.put(info.id(), count);
        }

        // The members. A function that is declared inside a class and defined
        // outside of it is reported twice; the two reports are merged.
        Map<String, CursorInfo> declarations = new LinkedHashMap<>();
        Map<String, Integer> access = new LinkedHashMap<>();
        for (CursorInfo info : cursors) {
            if (!unit.isOwn(info) || !METHOD_KINDS.contains(info.kind())) {
                continue;
            }
            String fqn = methodFqn(info, unit, arity);
            CursorInfo known = declarations.get(fqn);
            if (known == null || span(info) > span(known)) {
                declarations.put(fqn, info);
            }
            // The access specifier of a member is the one that the
            // class states. A report that states none keeps the level that
            // another report of the same member states.
            Integer stated = access.get(fqn);
            if (stated == null || stated == ACCESS_INVALID) {
                access.put(fqn, info.accessSpecifier());
            }
        }

        List<String> lines = linesOf(unit.file.toString());

        for (Map.Entry<String, CursorInfo> entry : declarations.entrySet()) {
            CursorInfo info = entry.getValue();
            String fqn = entry.getKey();
            TypeNode owner = unit.types.get(info.semanticParentId());
            PackageNode pkg = owner != null ? owner.owningPackage()
                    : packageOf(info.semanticParentId(), unit, builder);
            int loc = Math.max(info.endLine() - info.startLine() + 1, 0);
            int nloc = SourceLines.countCodeLines(lines, info.startLine(), info.endLine());
            int[] shape = complexity.getOrDefault(info.id(), new int[] {1, 0});
            Visibility visibility = visibilityOf(unit.cpp,
                    access.getOrDefault(fqn, ACCESS_INVALID));
            BehaviouralNode method = builder.addMethod(fqn, info.spelling(), owner, pkg,
                    unit.file.toString(), info.startLine(), info.endLine(),
                    shape[0], loc, nloc,
                    isConstructor(info.kind()),
                    info.isStatic(),
                    visibility == Visibility.PUBLIC);
            // The level of a member is the level of the section that it is
            // declared in. A report that states no level does not lower the
            // level that another report of the same member states.
            if (visibility != Visibility.PACKAGE
                    || method.visibility() == Visibility.PACKAGE) {
                method.setVisibility(visibility);
            }
            method.setMaxNestingDepth(Math.max(method.maxNestingDepth(), shape[1]));
            List<String> parameterTypes = new ArrayList<>();
            for (CursorInfo parameter : children.getOrDefault(info.id(), List.of())) {
                if (parameter.kind() == CursorKind.PARM_DECL
                        && parameter.typeSpelling() != null) {
                    parameterTypes.add(parameter.typeSpelling());
                }
            }
            method.setParameterTypes(parameterTypes);
            method.mergeSourceLineHashes(
                    lineSignatures(lines, info.startLine(), info.endLine()));
            unit.methods.put(info.id(), method);
            unit.methodCursors.add(info);
            // A function that returns a type depends on that type.
            if (info.resultTypeSpelling() != null) {
                unit.typeReferences.add(new TypeReference(info.id(),
                        info.resultTypeSpelling(), null, 0, info.typeFilePath(),
                        info.templateParameter()));
                // The type that the member returns is a fact of its own: the
                // model keeps it, and the coupling measures count it.
                unit.resultTypes.put(info.id(), info.resultTypeSpelling());
            }
        }

        // The names that the members declare themselves: a local variable or
        // a parameter hides a global of the same name. They are looked for
        // after the members are known, because a name belongs to the member
        // that holds it.
        Map<String, Set<String>> locals = localsOf(unit);

        // The body of every member. A member is reported more than once: a
        // declaration in a header and its definition in a source file are two
        // reports of one member. The report that holds the most of the body
        // wins, the same rule that the size of the member follows, so that
        // the definition is preferred over the declaration.
        for (Map.Entry<String, CursorInfo> entry : declarations.entrySet()) {
            CursorInfo info = entry.getValue();
            String fqn = entry.getKey();
            MemberBody body = new MemberBody(unit.file.toString(), info.startLine(),
                    info.endLine(), locals.getOrDefault(info.id(), Set.of()));
            MemberBody known = memberBodies.get(fqn);
            if (known == null || span(info) > known.endLine() - known.startLine()) {
                memberBodies.put(fqn, body);
            }
        }

        // The chains of calls: a call on the result of another call.
        for (CursorInfo info : cursors) {
            if (info.kind() != CursorKind.CALL_EXPR) {
                continue;
            }
            List<String> chain = callChain(info, children);
            if (chain.size() < 2) {
                continue;
            }
            String owner = enclosingMethod(unit, info);
            BehaviouralNode method = owner == null ? null : unit.methods.get(owner);
            if (method != null) {
                method.addCallChain(chain);
            }
        }

        // The fields and the global variables.
        for (CursorInfo info : cursors) {
            if (!unit.isOwn(info)) {
                continue;
            }
            boolean enumConstant = info.kind() == CursorKind.ENUM_CONSTANT_DECL;
            boolean staticMember = isStaticDataMember(info);
            if (info.kind() != CursorKind.FIELD_DECL && !enumConstant
                    && !staticMember && !isGlobalVariable(info)) {
                continue;
            }
            String ownerFqn = qualifiedNameOf(info.semanticParentId(), unit);
            TypeNode owner = ownerTypeOf(info.semanticParentId(), unit);
            PackageNode pkg = owner != null ? owner.owningPackage()
                    : packageOf(info.semanticParentId(), unit, builder);
            // A variable that belongs to no type is named after the package it
            // belongs to, the same way it is named in the other languages. A
            // variable of a type keeps the name of the C++ convention.
            String simple = owner != null
                    ? (ownerFqn.isEmpty() ? info.spelling() : ownerFqn + "::" + info.spelling())
                    : globalFqn(pkg, info.spelling());
            unit.qualifiedNames.put(info.id(), simple);
            // A variable of file scope is a static variable of its package: it
            // belongs to no object. A static data member is static by the
            // language.
            boolean isStaticField = owner != null
                    ? (staticMember || info.isStatic())
                    : true;
            StructuralNode field = builder.addField(simple, info.spelling(), owner, pkg,
                    unit.file.toString(), info.startLine(), info.endLine(), isStaticField);
            // An attribute of a class is as visible as the section that it
            // is declared in. A global variable belongs to its file. A
            // constant of an enumeration is visible to everyone.
            Visibility visibility = enumConstant
                    ? Visibility.PUBLIC
                    : visibilityOf(unit.cpp, info.accessSpecifier());
            if (visibility != Visibility.PACKAGE
                    || field.visibility() == Visibility.PACKAGE) {
                field.setVisibility(visibility);
            }
            if (info.typeSpelling() != null) {
                unit.fieldTypes.put(info.id(), info.typeSpelling());
            }
            unit.fields.put(info.id(), field);
        }

        // The references that need the whole model.
        for (CursorInfo info : cursors) {
            if (!unit.isOwn(info)) {
                continue;
            }
            if (info.kind() == CursorKind.CALL_EXPR && info.referencedSpelling() != null) {
                String owner = enclosingMethod(unit, info);
                if (owner != null) {
                    unit.calls.add(new Call(owner, info.referencedSpelling(),
                            info.referencedParentSpelling(), info.referencedArity(),
                            info.startLine(), info.referencedKind(),
                            info.referencedFilePath()));
                }
            } else if (info.kind() == CursorKind.MEMBER_REF_EXPR
                    && info.referencedSpelling() != null) {
                String owner = enclosingMethod(unit, info);
                if (owner != null) {
                    unit.accesses.add(new Access(owner, info.referencedSpelling(),
                            info.referencedParentSpelling(), info.referencedKind(),
                            info.referencedParentKind(), info.startLine(),
                            info.referencedFilePath(), info.referencedParentFilePath(),
                            info.referencedParentLine()));
                }
            } else if (info.kind() == CursorKind.DECL_REF_EXPR
                    && info.referencedSpelling() != null
                    && (info.referencedKind() == CursorKind.ENUM_CONSTANT_DECL
                        || info.referencedKind() == CursorKind.VAR_DECL)) {
                // A constant of an enumeration and a static data member are
                // named by a qualified name, and the parser reports that
                // name as a reference to a declaration rather than as an
                // access to a member. They are the state of their type, so
                // the read of one is a data access like any other.
                String owner = enclosingMethod(unit, info);
                if (owner != null) {
                    unit.accesses.add(new Access(owner, info.referencedSpelling(),
                            info.referencedParentSpelling(), info.referencedKind(),
                            info.referencedParentKind(), info.startLine(),
                            info.referencedFilePath(), info.referencedParentFilePath(),
                            info.referencedParentLine()));
                }
            }
        }
        for (CursorInfo info : cursors) {
            if (info.kind() != CursorKind.CXX_BASE_SPECIFIER) {
                continue;
            }
            String owner = enclosingType(unit, info);
            String base = baseNameOf(info);
            if (owner != null && base != null) {
                unit.inheritances.add(new Inheritance(owner, base, info.startLine(),
                        info.typeFilePath()));
            }
        }

        // The types that the code names. They are the edges that the coupling
        // between the types is computed from: a field of another type, a
        // parameter of another type, a local variable of another type.
        for (CursorInfo info : cursors) {
            if (!unit.isOwn(info) || info.kind() != CursorKind.TYPE_REF) {
                continue;
            }
            // The canonical name is the name of the type itself: an alias
            // is expanded into the type that it stands for.
            String target = info.canonicalTypeSpelling();
            if (target == null) {
                target = info.referencedSpelling();
            }
            if (target == null) {
                continue;
            }
            String method = enclosingMethod(unit, info);
            if (method != null) {
                unit.typeReferences.add(new TypeReference(method, target,
                        info.referencedParentSpelling(), info.startLine(),
                        info.typeFilePath(), info.templateParameter()));
                continue;
            }
            String type = enclosingType(unit, info);
            if (type != null) {
                unit.typeReferences.add(new TypeReference(type, target,
                        info.referencedParentSpelling(), info.startLine(),
                        info.typeFilePath(), info.templateParameter()));
            }
        }

        // The type of a declaration that the parser names with a template.
        // A declaration of an ordinary type comes with a mention of that
        // type, and the mention is the reference. A declaration of an
        // instantiation comes with a mention of the template instead, and
        // the declaration itself is what says which type it holds.
        for (CursorInfo info : cursors) {
            if (!unit.isOwn(info)) {
                continue;
            }
            if (info.kind() != CursorKind.VAR_DECL
                    && info.kind() != CursorKind.FIELD_DECL
                    && info.kind() != CursorKind.PARM_DECL) {
                continue;
            }
            String spelling = info.typeSpelling();
            if (spelling == null || !spelling.contains("<")) {
                continue;
            }
            boolean mentioned = false;
            for (CursorInfo child : children.getOrDefault(info.id(), List.of())) {
                if (child.kind() == CursorKind.TYPE_REF) {
                    mentioned = true;
                    break;
                }
            }
            if (mentioned) {
                continue;
            }
            String target = cleanTypeSpellingWithArguments(spelling);
            String method = enclosingMethod(unit, info);
            if (method != null) {
                unit.typeReferences.add(new TypeReference(method, target, null,
                        info.startLine(), info.typeFilePath(), false));
                continue;
            }
            String type = enclosingType(unit, info);
            if (type != null) {
                unit.typeReferences.add(new TypeReference(type, target, null,
                        info.startLine(), info.typeFilePath(), false));
            }
        }

        // The references of the unit are not linked here: they are linked
        // when every type of the project is known, for a reference that is
        // read before the declaration it names is registered would be a gap
        // in the model, and the order of the files is the order of the
        // directories.
    }


    // ---- the bodies of the templates -----------------------------------------

    /**
     * The explicit instantiations that make the bodies of the templates
     * visible.
     *
     * <p>The key is the name of the template, and the value holds the
     * statements that instantiate it. The statements are written at the end
     * of the file in the second pass, and the parser reads the file with
     * them.
     */
    private static final class Instantiations {
        private final Map<String, Set<String>> statements = new LinkedHashMap<>();

        /** Adds the statement that instantiates the template. */
        void add(String template, String statement) {
            if (template == null || statement == null) {
                return;
            }
            statements.computeIfAbsent(template, key -> new LinkedHashSet<>()).add(statement);
        }

        /** The statements that instantiate the template. */
        Set<String> of(String template) {
            return statements.getOrDefault(template, Set.of());
        }
    }

    /**
     * The second pass over the translation units: the bodies of the
     * templates come back.
     *
     * <p>The parser keeps the body of a template to itself until the
     * template is instantiated: the tree of the cursors of a member of a
     * class template holds the parameters of the member and the types it
     * mentions, but not the statements of its body. The measures of such a
     * member are therefore the measures of a body that is empty, and the
     * calls it makes and the state it reads are missing from the model.
     *
     * <p>An explicit instantiation brings the body back: the parser then
     * walks the instantiated member, whose statements stand where the
     * statements of the template stand. The instantiations that are asked
     * for are the ones that the project names itself, so the arguments are
     * the ones that the code was written with.
     *
     * <p>The second parse is a fallback. When it holds fewer cursors than
     * the first one, the cursors of the first parse are kept, and the model
     * is the one that the first parse gives.
     *
     * @param units the translation units of the first parse
     * @return the translation units to build the model with
     */
    private List<Unit> recoverTemplateBodies(LibClang clang,
                                             MemorySegment index,
                                             List<Unit> units,
                                             Map<Path, List<String>> flags,
                                             ProjectScope scope) {
        Instantiations instantiations = new Instantiations();
        for (Unit unit : units) {
            collectInstantiations(unit, instantiations);
        }
        List<Unit> recovered = new ArrayList<>();
        for (Unit unit : units) {
            recovered.add(recoverUnit(clang, index, unit, flags, scope,
                    instantiations));
        }
        return recovered;
    }

    /**
     * The translation unit of a file with the bodies of its templates.
     *
     * @return the unit of the second parse, or the unit of the first one
     *         when the second parse holds nothing new
     */
    private Unit recoverUnit(LibClang clang,
                              MemorySegment index,
                              Unit unit,
                              Map<Path, List<String>> flags,
                              ProjectScope scope,
                              Instantiations instantiations) {
        String suffix = instantiationSuffix(unit, instantiations);
        if (suffix.isEmpty()) {
            return unit;
        }
        String content;
        try {
            content = Files.readString(unit.file);
        } catch (IOException ex) {
            return unit;
        }
        Unit second = readUnit(clang, index, unit.file, unit.root,
                flags.get(key(unit.file)), scope, content + suffix,
                lineCountOf(content), null);
        return second.cursors.size() >= unit.cursors.size() ? second : unit;
    }

    /**
     * The flags of a file that the compile database does not know.
     *
     * <p>Such a file is a header of the project, and the build does not
     * compile it on its own: it includes it. The flags of a translation unit
     * that includes it are therefore the flags the header was written for,
     * and they hold the include paths of the build and of the standard
     * library. The include paths of the project are added to them, for a
     * header may include another one of the project that the build reaches
     * in another way.
     *
     * @param file        the header
     * @param database    the compile database
     * @param inclusions  the files that every known translation unit includes
     * @param includePaths the include paths of the project
     * @return the flags to parse the header with
     */
    private List<String> headerFlags(Path file,
                                     CompileDatabase database,
                                     Map<Path, Set<String>> inclusions,
                                     List<String> includePaths) {
        Path owner = ownerOf(file, inclusions);
        List<String> flags = owner != null
                ? database.flagsFor(owner)
                : database.defaultFlags(file);
        List<String> result = new ArrayList<>();
        if (!hasLanguage(flags)) {
            // The language of a header does not follow from its extension
            // alone: the compiler of the build reads a .h file as C, and
            // the header of a C++ project is C++. The language of the
            // translation unit that includes the header is the one that the
            // build uses for it, and it has to be told to the parser
            // explicitly, for the parser only knows the file it is given.
            result.add(isCpp(owner != null ? owner : file) ? "-xc++" : "-xc");
        }
        result.addAll(flags);
        result.addAll(includePaths);
        return result;
    }

    /**
     * Whether the flags already tell the language of the file.
     *
     * @param flags the flags of a translation unit
     * @return true when one of them names a language
     */
    private static boolean hasLanguage(List<String> flags) {
        for (String flag : flags) {
            if (flag.startsWith("-x")) {
                return true;
            }
        }
        return false;
    }

    /**
     * The translation unit that a header belongs to.
     *
     * <p>It is the one that includes it. A translation unit of the same
     * directory is the better one, for the two are written together, and
     * the first of them is taken when there is no such unit.
     *
     * @param file       the header
     * @param inclusions the files that every known translation unit includes
     * @return the translation unit, null when no unit includes the header
     */
    private Path ownerOf(Path file, Map<Path, Set<String>> inclusions) {
        Path wanted = key(file);
        Path first = null;
        for (Map.Entry<Path, Set<String>> entry : inclusions.entrySet()) {
            if (!includesFile(entry.getValue(), wanted)) {
                continue;
            }
            if (first == null) {
                first = entry.getKey();
            }
            Path directory = entry.getKey().getParent();
            if (directory != null && directory.equals(wanted.getParent())) {
                return entry.getKey();
            }
        }
        return first;
    }

    /** Whether a set of paths holds a file. */
    private static boolean includesFile(Set<String> paths, Path file) {
        for (String path : paths) {
            if (path.equalsIgnoreCase(file.toString())) {
                return true;
            }
            try {
                if (Path.of(path).toAbsolutePath().normalize().equals(file)) {
                    return true;
                }
            } catch (InvalidPathException ex) {
                // A path that the platform does not know names no file of
                // the project.
            }
        }
        return false;
    }

    /** The key of a file: its path, absolute and without a "." in it. */
    private static Path key(Path file) {
        return file.toAbsolutePath().normalize();
    }

    /**
     * The explicit instantiations that make the bodies of the templates of a
     * file visible.
     *
     * @param unit          the translation unit
     * @param instantiations the instantiations of the project
     * @return the statements to add to the file, empty when the file has no
     *         template that is instantiated
     */
    private String instantiationSuffix(Unit unit, Instantiations instantiations) {
        StringBuilder suffix = new StringBuilder();
        for (CursorInfo info : unit.cursors) {
            if (!unit.isOwn(info)) {
                continue;
            }
            if (info.kind() != CursorKind.CLASS_TEMPLATE
                    && info.kind() != CursorKind.FUNCTION_TEMPLATE) {
                continue;
            }
            String name = qualifiedNameOf(info, unit);
            Set<String> statements = new LinkedHashSet<>(instantiations.of(name));
            statements.addAll(instantiations.of(info.spelling()));
            for (String statement : statements) {
                suffix.append('\n').append(statement);
            }
        }
        return suffix.toString();
    }

    /**
     * The instantiations that the code of a translation unit asks for.
     *
     * <p>An instantiation is a template that the code names with its
     * arguments: a variable of the type of a template, a field of it, a
     * parameter of it. The arguments are the ones that the code was written
     * with, and they are what the second pass asks for.
     *
     * @param unit          the translation unit
     * @param instantiations the instantiations to add to
     */
    private void collectInstantiations(Unit unit, Instantiations instantiations) {
        Map<String, List<CursorInfo>> children = childrenOf(unit);
        // The specializations that the file declares itself: an explicit
        // specialization and an explicit instantiation are both a class
        // of their own. The file already says what it wants, and the
        // second pass does not ask for them again.
        Set<String> declared = new LinkedHashSet<>();
        for (CursorInfo info : unit.cursors) {
            if (!unit.isOwn(info) || info.kind() != CursorKind.CLASS_DECL) {
                continue;
            }
            String spelling = info.canonicalTypeSpelling();
            if (spelling != null && templateArgumentsOf(spelling) != null) {
                declared.add(spelling);
            }
        }
        Map<String, Set<String>> specializations = new LinkedHashMap<>();
        for (CursorInfo info : unit.cursors) {
            if (!unit.isOwn(info)) {
                continue;
            }
            String spelling = specializationSpellingOf(info);
            if (spelling == null || templateArgumentsOf(spelling) == null) {
                continue;
            }
            if (declared.contains(spelling)) {
                continue;
            }
            specializations
                    .computeIfAbsent(templateNameOf(spelling), key -> new LinkedHashSet<>())
                    .add(spelling);
        }
        for (CursorInfo info : unit.cursors) {
            if (!unit.isOwn(info)) {
                continue;
            }
            if (info.kind() == CursorKind.CLASS_TEMPLATE) {
                String name = qualifiedNameOf(info, unit);
                Set<String> used = specializations.getOrDefault(name, Set.of());
                if (used.isEmpty()) {
                    used = specializations.getOrDefault(info.spelling(), Set.of());
                }
                for (String spelling : used) {
                    List<String> arguments = templateArgumentsOf(spelling);
                    if (arguments == null) {
                        continue;
                    }
                    String statement = "template class " + name + "<"
                            + String.join(", ", arguments) + ">;";
                    instantiations.add(name, statement);
                    instantiations.add(info.spelling(), statement);
                }
            } else if (info.kind() == CursorKind.FUNCTION_TEMPLATE) {
                collectFunctionInstantiations(unit, children, info, instantiations);
            }
        }
    }

    /**
     * The instantiations of a function template.
     *
     * <p>The parser reports the function that an instantiation of a function
     * template produces as a function of its own, and its signature shows
     * the types that the arguments stand for. The arguments are read from
     * the signature: the parameter of the template that is a template
     * parameter is told by the parameter of the instantiation.
     *
     * @param unit          the translation unit
     * @param children      the children of every cursor of the unit
     * @param template      the function template
     * @param instantiations the instantiations to add to
     */
    private void collectFunctionInstantiations(Unit unit,
                                               Map<String, List<CursorInfo>> children,
                                               CursorInfo template,
                                               Instantiations instantiations) {
        List<String> declared = parameterTypesOf(template, children);
        Set<String> names = templateParameterNames(template, children);
        for (CursorInfo candidate : unit.cursors) {
            if (candidate.kind() != CursorKind.FUNCTION_DECL
                    || !candidate.spelling().equals(template.spelling())) {
                continue;
            }
            // A function that has a body of its own is an explicit
            // specialisation of the template, and the parser hands that
            // body out right away. Only the function that the parser made
            // out of an instantiation is of interest here.
            if (hasBody(candidate, children)) {
                continue;
            }
            List<String> actual = parameterTypesOf(candidate, children);
            Map<String, String> substitution = new LinkedHashMap<>();
            List<String> arguments = new ArrayList<>();
            for (int i = 0; i < declared.size() && i < actual.size(); i++) {
                if (!names.contains(declared.get(i))) {
                    continue;
                }
                substitution.put(declared.get(i), actual.get(i));
                arguments.add(actual.get(i));
            }
            if (arguments.isEmpty()) {
                continue;
            }
            String result = substitute(template.resultTypeSpelling(), substitution);
            if (result == null || result.equals(template.resultTypeSpelling())) {
                result = candidate.resultTypeSpelling();
            }
            if (result == null) {
                continue;
            }
            List<String> parameters = new ArrayList<>();
            for (String parameter : declared) {
                parameters.add(substitute(parameter, substitution));
            }
            instantiations.add(template.spelling(), "template " + result + " "
                    + template.spelling() + "<" + String.join(", ", arguments)
                    + ">(" + String.join(", ", parameters) + ");");
        }
    }

    /**
     * The name of a type that is written with the arguments of a template.
     *
     * @param info the cursor that names the type
     * @return the name of the type, null when the cursor names none
     */
    private String specializationSpellingOf(CursorInfo info) {
        String spelling = switch (info.kind()) {
            case CursorKind.VAR_DECL, CursorKind.FIELD_DECL, CursorKind.PARM_DECL ->
                    info.typeSpelling();
            case CursorKind.TYPE_REF -> info.canonicalTypeSpelling();
            default -> null;
        };
        if (spelling == null) {
            return null;
        }
        String cleaned = cleanTypeSpellingWithArguments(spelling);
        return cleaned.contains("<") ? cleaned : null;
    }

    /**
     * The arguments that a name of a template was given.
     *
     * @param spelling the name of the type, with its arguments
     * @return the arguments, null when the name is the name of no template
     */
    private static List<String> templateArgumentsOf(String spelling) {
        int angle = spelling.indexOf('<');
        if (angle < 0 || !spelling.endsWith(">")) {
            return null;
        }
        String inside = spelling.substring(angle + 1, spelling.length() - 1).trim();
        if (inside.isEmpty()) {
            return null;
        }
        List<String> arguments = new ArrayList<>();
        int depth = 0;
        int start = 0;
        for (int i = 0; i < inside.length(); i++) {
            char c = inside.charAt(i);
            if (c == '<' || c == '(') {
                depth++;
            } else if (c == '>' || c == ')') {
                depth--;
            } else if (c == ',' && depth == 0) {
                arguments.add(inside.substring(start, i).trim());
                start = i + 1;
            }
        }
        arguments.add(inside.substring(start).trim());
        return arguments;
    }

    /**
     * The name of the template that a name with arguments stands for.
     *
     * @param spelling the name of the type, with its arguments
     * @return the name of the template
     */
    private static String templateNameOf(String spelling) {
        int angle = spelling.indexOf('<');
        return (angle < 0 ? spelling : spelling.substring(0, angle)).trim();
    }

    /**
     * The qualified name of a cursor.
     *
     * @param info the cursor
     * @param unit the translation unit the cursor belongs to
     * @return the qualified name of the declaration
     */
    private String qualifiedNameOf(CursorInfo info, Unit unit) {
        String owner = qualifiedNameOf(info.semanticParentId(), unit);
        return owner.isEmpty() ? info.spelling() : owner + "::" + info.spelling();
    }

    /**
     * The types of the parameters of a function.
     *
     * @param info     the cursor of the function
     * @param children the children of every cursor of the unit
     * @return the types of the parameters
     */
    private static List<String> parameterTypesOf(CursorInfo info,
                                                  Map<String, List<CursorInfo>> children) {
        List<String> types = new ArrayList<>();
        for (CursorInfo child : children.getOrDefault(info.id(), List.of())) {
            if (child.kind() == CursorKind.PARM_DECL && child.typeSpelling() != null) {
                types.add(child.typeSpelling());
            }
        }
        return types;
    }

    /**
     * The names of the parameters that a template declares.
     *
     * @param template the cursor of the template
     * @param children the children of every cursor of the unit
     * @return the names of the template parameters
     */
    private static Set<String> templateParameterNames(CursorInfo template,
                                                      Map<String, List<CursorInfo>> children) {
        Set<String> names = new LinkedHashSet<>();
        for (CursorInfo child : children.getOrDefault(template.id(), List.of())) {
            if (child.kind() == CursorKind.TEMPLATE_TYPE_PARAMETER) {
                names.add(child.spelling());
            }
        }
        return names;
    }

    /**
     * A type with the template parameters of a type replaced by the
     * arguments that they stand for.
     *
     * @param spelling     the type
     * @param substitution the type that every template parameter stands for
     * @return the type with the parameters replaced
     */
    private static String substitute(String spelling, Map<String, String> substitution) {
        if (spelling == null || substitution.isEmpty()) {
            return spelling;
        }
        StringBuilder out = new StringBuilder();
        int i = 0;
        while (i < spelling.length()) {
            char c = spelling.charAt(i);
            if (Character.isLetter(c) || c == '_') {
                int j = i;
                while (j < spelling.length()
                        && (Character.isLetterOrDigit(spelling.charAt(j))
                            || spelling.charAt(j) == '_')) {
                    j++;
                }
                String word = spelling.substring(i, j);
                String replacement = substitution.get(word);
                out.append(replacement == null ? word : replacement);
                i = j;
            } else {
                out.append(c);
                i++;
            }
        }
        return out.toString();
    }

    /**
     * Whether the body of a function is part of the tree of the cursors.
     *
     * @param info     the cursor of the function
     * @param children the children of every cursor of the unit
     * @return whether the function has a body in the tree
     */
    private static boolean hasBody(CursorInfo info, Map<String, List<CursorInfo>> children) {
        for (CursorInfo child : children.getOrDefault(info.id(), List.of())) {
            if (child.kind() == CursorKind.COMPOUND_STMT) {
                return true;
            }
        }
        return false;
    }

    /**
     * The children of every cursor of a translation unit.
     *
     * @param unit the translation unit
     * @return the children, keyed by the identity of their parent
     */
    private static Map<String, List<CursorInfo>> childrenOf(Unit unit) {
        Map<String, List<CursorInfo>> children = new LinkedHashMap<>();
        for (CursorInfo info : unit.cursors) {
            if (info.parentId() != null) {
                children.computeIfAbsent(info.parentId(), k -> new ArrayList<>()).add(info);
            }
        }
        return children;
    }

    /**
     * The number of lines of a text.
     *
     * @param content the text
     * @return the number of lines
     */
    private static int lineCountOf(String content) {
        int lines = 0;
        for (int i = 0; i < content.length(); i++) {
            if (content.charAt(i) == '\n') {
                lines++;
            }
        }
        if (!content.isEmpty() && !content.endsWith("\n")) {
            lines++;
        }
        return lines;
    }

    // ---- the global variables -----------------------------------------------

    /**
     * The names that the members of a translation unit declare themselves.
     *
     * <p>A local variable and a parameter hide a global of the same name: the
     * name stands for the local one, and the global is not read at all.
     *
     * @param unit the translation unit
     * @return the names of the locals of every member, keyed by the identity
     *         of the cursor of the member
     */
    private Map<String, Set<String>> localsOf(Unit unit) {
        Map<String, Set<String>> locals = new LinkedHashMap<>();
        for (CursorInfo info : unit.cursors) {
            if (!unit.isOwn(info)) {
                continue;
            }
            if (info.kind() != CursorKind.VAR_DECL && info.kind() != CursorKind.PARM_DECL) {
                continue;
            }
            if (info.kind() == CursorKind.VAR_DECL && isGlobalVariable(info)) {
                // A variable of file scope is a global and not a local.
                continue;
            }
            String method = enclosingMethod(unit, info);
            if (method == null) {
                continue;
            }
            locals.computeIfAbsent(method, key -> new LinkedHashSet<>()).add(info.spelling());
        }
        return locals;
    }

    /**
     * The name of a global variable: the name of the package it belongs to and
     * its own name.
     *
     * <p>The root directory of a project carries an empty name, and a name that
     * starts with a dot is not a name that a reader can use, so the variable
     * keeps its own name there.
     *
     * @param pkg  the package the variable belongs to
     * @param name the name of the variable
     * @return the qualified name of the variable
     */
    private static String globalFqn(PackageNode pkg, String name) {
        if (pkg == null || pkg.fqn() == null || pkg.fqn().isBlank()) {
            return name;
        }
        return pkg.fqn() + "." + name;
    }

    /**
     * Records the global variables that the members of the project read.
     *
     * <p>A global variable belongs to no type: it stands at file scope in a
     * package. Which variables those are is a fact only the frontend has,
     * because it is the one that reads the files and sees the variables that
     * stand outside of every function, of every class and of every namespace.
     * The way a body is matched against the names of the globals is the same
     * for every language, so that the answer does not depend on the frontend
     * that produced it.
     *
     * <p>The globals of the whole project are looked at, not only the ones of
     * the package of the member: a member may well read a global of another
     * package, and that is exactly the dependency the criterion of the global
     * data access is about.
     *
     * <p>A local variable of the same name hides the global: the name stands
     * for the local one, and the global is not read at all. Such a name is
     * left out, because a report that says a member reads a global that it
     * does not read is worse than a report that says nothing.
     *
     * @param model   the model of the project
     * @param builder the builder the model is written with
     */
    private void linkGlobalAccesses(SystemModel model, CxxModelBuilder builder) {
        List<StructuralNode> globals = globalsOf(model);
        if (globals.isEmpty()) {
            return;
        }
        for (BehaviouralNode member : membersOf(model)) {
            MemberBody body = memberBodies.get(member.fqn());
            if (body == null) {
                continue;
            }
            String text = bodyOf(body);
            if (text.isEmpty()) {
                continue;
            }
            for (StructuralNode global : GlobalAccessScanner.mentioned(globals, text)) {
                if (body.locals().contains(global.simpleName())) {
                    // A local variable of the same name hides the global, so
                    // the global is not read at all.
                    continue;
                }
                builder.recordGlobalAccess(member, global);
            }
        }
    }

    /**
     * The global variables of the project: the fields that belong to no type.
     *
     * <p>A field of a package is a variable of file scope: it stands outside
     * of every function, of every class and of every namespace, and it belongs
     * to no class.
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

    /**
     * Every member of the project: the members of its types and the free
     * functions of its packages.
     *
     * @param model the model of the project
     * @return the members of the project
     */
    private static List<BehaviouralNode> membersOf(SystemModel model) {
        List<BehaviouralNode> members = new ArrayList<>();
        for (TypeNode type : model.types()) {
            members.addAll(type.members());
        }
        for (PackageNode pkg : model.packages()) {
            members.addAll(pkg.members());
        }
        return members;
    }

    /**
     * The text of the body of a member: the lines of its file, from the first
     * line of the member to its last one.
     *
     * @param body the body of the member
     * @return the text of the body, empty when the file cannot be read
     */
    private String bodyOf(MemberBody body) {
        List<String> lines = linesOf(body.file());
        if (lines.isEmpty() || body.startLine() < 1) {
            return "";
        }
        int end = Math.min(body.endLine(), lines.size());
        if (end < body.startLine()) {
            return "";
        }
        return String.join("\n", lines.subList(body.startLine() - 1, end));
    }

    /** The lines of a file, read once and kept. */
    private List<String> linesOf(String file) {
        return fileLines.computeIfAbsent(file, path -> readLines(Path.of(path)));
    }


    // ---- accessors ------------------------------------------------------------

    /**
     * Marks the members that are pure accessors of the state of their own type.
     *
     * <p>C and C++ have no accessor of their own: a getter is a method that
     * somebody wrote by hand, and nothing in the language says that it is one.
     * The shape of the body is what says it, and the shape is read from the
     * cursors of libclang. A member is an accessor when it hands out the state
     * of its own type and nothing else: it reads or writes one field of its
     * own type, it touches no field of another type, it calls nothing and it
     * takes no branch.
     *
     * <p>The name of the member is a part of the decision and not a fallback,
     * because a member that touches nothing but the state of its own type is
     * not always an accessor of it: {@code counter_ = counter_ + 1;} changes
     * that state and is behaviour, not plumbing. The conventional names,
     * {@code getX}, {@code setX}, {@code isX} and {@code hasX}, are what tell
     * the two apart, and so is the name of the field itself, for a member
     * that hands out its field under the name of that field is an accessor
     * whatever the convention of the project is.
     *
     * <p>A constructor, a destructor, a conversion operator and a free
     * function are never accessors, whatever their body looks like.
     */
    private void markAccessors(Unit unit,
                               CxxModelBuilder builder,
                               Map<String, int[]> complexity,
                               Map<String, List<CursorInfo>> children) {
        Map<String, TypeNode> typesByFqn = new HashMap<>();
        Map<String, TypeNode> typesBySimpleName = new HashMap<>();
        for (TypeNode type : builder.types().values()) {
            typesBySimpleName.putIfAbsent(type.simpleName(), type);
            typesByFqn.put(type.fqn(), type);
        }

        for (CursorInfo info : unit.methodCursors) {
            BehaviouralNode member = unit.methods.get(info.id());
            if (member == null || member.owner() == null) {
                continue;
            }
            if (info.kind() != CursorKind.CXX_METHOD) {
                continue;
            }
            if (complexity.getOrDefault(info.id(), new int[] {1, 0})[0] > 1) {
                // A member that takes a branch does more than it hands out.
                continue;
            }
            Set<String> ownFields = ownFieldsOf(info, children, builder,
                    member.owner(), typesByFqn, typesBySimpleName);
            if (ownFields == null) {
                continue;
            }
            if (isAccessorName(info)
                    || (info.parameterCount() == 0
                        && namedAfterItsField(info.spelling(), ownFields))) {
                member.markAccessor();
            }
        }
    }

    /**
     * The fields of the own type that the body of a member touches, when the
     * body does nothing else.
     *
     * <p>The body is pure when it calls nothing, when it touches no field of
     * another type and when it touches exactly one field of the type that
     * declares the member. A body that calls something, that reaches into
     * another type or that works on more than one field does more than it
     * hands out, and it is not an accessor.
     *
     * <p>libclang reports the reference to an instance field as a member
     * reference and the reference to a static field as a declaration
     * reference. Both name the declaration they point at, and that
     * declaration names the type that holds it, which is what tells the state
     * of a type from the state of another one.
     *
     * @return the fields of the own type that the body touches, or null when
     *         the body is not pure
     */
    private Set<String> ownFieldsOf(CursorInfo info,
                                    Map<String, List<CursorInfo>> children,
                                    CxxModelBuilder builder,
                                    TypeNode owner,
                                    Map<String, TypeNode> typesByFqn,
                                    Map<String, TypeNode> typesBySimpleName) {
        Set<String> ownFields = new LinkedHashSet<>();
        for (CursorInfo cursor : subtreeOf(info.id(), children)) {
            if (cursor.kind() == CursorKind.CALL_EXPR) {
                // A member that calls something does more than it hands out.
                return null;
            }
            if (cursor.kind() != CursorKind.MEMBER_REF_EXPR
                    && cursor.kind() != CursorKind.DECL_REF_EXPR) {
                continue;
            }
            boolean field = cursor.referencedKind() == CursorKind.FIELD_DECL;
            boolean variable = cursor.referencedKind() == CursorKind.VAR_DECL;
            if (!field && !variable) {
                // A parameter, a local variable or a function is not a field.
                continue;
            }
            TypeNode provider = resolveOwner(cursor.referencedParentSpelling(),
                    typesByFqn, typesBySimpleName);
            if (provider == null) {
                if (variable) {
                    // A local variable or a global one is not the state of a
                    // type, and it does not make the member impure either.
                    continue;
                }
                // A field of a type that is not in the model is the state of
                // another type as far as this member is concerned.
                return null;
            }
            if (provider != owner && !builder.isSuperTypeOf(owner, provider)) {
                // The data of another type is not the state of this one.
                return null;
            }
            ownFields.add(cursor.referencedSpelling());
        }
        if (ownFields.size() != 1) {
            return null;
        }
        return ownFields;
    }

    /**
     * Whether the name of a member is one of the conventional accessor names.
     *
     * <p>The conventions of C and C++ are the ones of the whole of the
     * industry: a getter is named {@code getX}, a setter {@code setX} and a
     * predicate {@code isX} or {@code hasX}. The letter behind the prefix has
     * to be a capital one, so that {@code getaway} is not a getter.
     *
     * <p>The number of the parameters is a part of the convention: a getter
     * takes none and a setter takes exactly one.
     */
    private static boolean isAccessorName(CursorInfo info) {
        String name = info.spelling();
        int parameters = info.parameterCount();
        if (startsWithCapital(name, "get")) {
            return parameters == 0;
        }
        if (startsWithCapital(name, "set")) {
            return parameters == 1;
        }
        if (startsWithCapital(name, "is") || startsWithCapital(name, "has")) {
            return parameters == 0;
        }
        return false;
    }

    /** Whether a name starts with a prefix and a capital letter behind it. */
    private static boolean startsWithCapital(String name, String prefix) {
        return name != null
                && name.length() > prefix.length()
                && name.startsWith(prefix)
                && Character.isUpperCase(name.charAt(prefix.length()));
    }

    /**
     * Whether a member hands out a field under the name of that field.
     *
     * <p>The name of the field is written without the underscore that the
     * convention of C++ often puts at its end, so that a member called
     * {@code balance} is the accessor of the field {@code balance_}.
     */
    private static boolean namedAfterItsField(String name, Set<String> fields) {
        if (name == null) {
            return false;
        }
        for (String field : fields) {
            if (field.equals(name)) {
                return true;
            }
            if (field.endsWith("_")
                    && field.substring(0, field.length() - 1).equals(name)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Every cursor below the given one.
     *
     * <p>The walk keeps the cursors that it has seen, because the identity of
     * a cursor is not unique: two operators of the same kind that stand on
     * the same line of the same body share it, and the tree of the cursors
     * therefore holds a cursor below itself.
     */
    private List<CursorInfo> subtreeOf(String id,
                                        Map<String, List<CursorInfo>> children) {
        List<CursorInfo> out = new ArrayList<>();
        collectSubtree(id, children, out, new HashSet<>());
        return out;
    }

    private void collectSubtree(String id,
                                 Map<String, List<CursorInfo>> children,
                                 List<CursorInfo> out,
                                 Set<String> visited) {
        if (!visited.add(id)) {
            return;
        }
        for (CursorInfo child : children.getOrDefault(id, List.of())) {
            out.add(child);
            collectSubtree(child.id(), children, out, visited);
        }
    }

    /** The qualified name of the type that holds a member. */
    private static String ownerFqnOf(BehaviouralNode member) {
        return member.owner() == null ? null : member.owner().fqn();
    }

    /**
     * The chain of calls that a call belongs to.
     *
     * <p>A chain is a call on the result of another call, as in
     * {@code a.b().c()}. The chain holds the name of every call, the
     * receiver of the chain first, so that it reads in the order the calls
     * are written.
     */
    private List<String> callChain(CursorInfo call, Map<String, List<CursorInfo>> children) {
        List<String> chain = new ArrayList<>();
        // The chain walks down the tree of the calls, and the tree is not
        // always a tree: two cursors of the same kind, with the same name
        // and on the same lines, share one identity, and a cursor may then
        // be found among its own children. The calls that were walked are
        // remembered, so that such a cycle ends the chain instead of
        // lasting forever.
        Set<String> walked = new HashSet<>();
        CursorInfo current = call;
        while (current != null && walked.add(current.id())) {
            if (current.referencedSpelling() != null) {
                String owner = current.referencedParentSpelling();
                chain.add(owner == null ? current.referencedSpelling()
                        : owner + "::" + current.referencedSpelling());
            }
            current = innerCall(current, children);
        }
        // The chain was walked from the outermost call down to the receiver,
        // and it is given back the other way round.
        java.util.Collections.reverse(chain);
        return chain;
    }

    /** The call whose result the given call is made on. */
    private CursorInfo innerCall(CursorInfo call, Map<String, List<CursorInfo>> children) {
        for (CursorInfo child : children.getOrDefault(call.id(), List.of())) {
            if (child.kind() == CursorKind.CALL_EXPR) {
                return child;
            }
            if (child.kind() == CursorKind.MEMBER_REF_EXPR
                    || child.kind() == CursorKind.DECL_REF_EXPR) {
                CursorInfo inner = callBelow(child, children);
                if (inner != null) {
                    return inner;
                }
            }
        }
        return null;
    }

    /**
     * The call that an expression holds, when it holds one.
     *
     * <p>Clang wraps the object of a member call in an expression that says
     * how the value is used, and the call that made it hides behind that
     * wrapper: the tree of {@code a.b().c()} holds the call of {@code c},
     * the reference to the member {@code c}, the wrapper and the call of
     * {@code b}. The wrapper is looked through, or the chains of the calls
     * of a C or C++ program are never found.
     *
     * <p>The tree of the expressions is not always a tree: two cursors of
     * the same kind, with the same name and on the same lines, share one
     * identity, and a cursor may then be found among its own children.
     * The cursors that are being looked through are remembered, so that
     * such a cycle ends the walk instead of lasting forever - otherwise a
     * header with a deeply nested expression takes the whole analysis down
     * with a stack overflow.
     *
     * @param expression the expression to look into
     * @param children  the children of every cursor of the unit
     * @return the call the expression holds, or null when it holds none
     */
    private CursorInfo callBelow(CursorInfo expression, Map<String, List<CursorInfo>> children) {
        return callBelow(expression, children, new HashSet<>(), 0);
    }

    /** The call that an expression holds, when it holds one. */
    private CursorInfo callBelow(CursorInfo expression, Map<String, List<CursorInfo>> children,
                                 Set<String> path, int depth) {
        if (depth > MAX_EXPRESSION_DEPTH || !path.add(expression.id())) {
            return null;
        }
        try {
            for (CursorInfo child : children.getOrDefault(expression.id(), List.of())) {
                if (child.kind() == CursorKind.CALL_EXPR) {
                    return child;
                }
            }
            for (CursorInfo child : children.getOrDefault(expression.id(), List.of())) {
                if (child.kind() != CursorKind.UNEXPOSED_EXPR) {
                    continue;
                }
                CursorInfo inner = callBelow(child, children, path, depth + 1);
                if (inner != null) {
                    return inner;
                }
            }
            return null;
        } finally {
            path.remove(expression.id());
        }
    }

    /** The signatures of the code lines of a range. */
    private List<String> lineSignatures(List<String> lines, int startLine, int endLine) {
        if (lines.isEmpty() || startLine < 1 || endLine > lines.size()) {
            return List.of();
        }
        // The closing brace of the body is left out: it is written the
        // same way everywhere and it says nothing about the code.
        return io.github.maijunsec.archanalyzer.core.frontend.LineSignature.ofBody(
                lines.subList(startLine - 1, endLine));
    }

    /**
     * The include paths of a project without a compile database.
     *
     * <p>A project has a layout even when it has no compile database: the
     * header of a class lives in a directory of the project, and the source
     * file that includes it lives somewhere else. Without the directories of
     * the project on the include path, the headers are not found, and the code
     * that uses them is parsed without the types it works with.
     *
     * @param sources every source file of the project
     * @return the flags that put the directories of the project on the
     *         include path
     */
    private static List<String> includePathsOf(List<Path> sources) {
        Set<Path> directories = new LinkedHashSet<>();
        for (Path source : sources) {
            Path parent = source.toAbsolutePath().getParent();
            if (parent != null) {
                directories.add(parent);
            }
        }
        List<String> flags = new ArrayList<>();
        for (Path directory : directories) {
            flags.add("-I" + directory.toString());
        }
        return flags;
    }

    /**
     * The directory of a file, relative to the root it was found under.
     *
     * <p>The name of the directory becomes the name of the package, so that
     * two directories of the same project do not end up in one package.
     */
    private String directoryOf(Path file, Path root) {
        Path parent = file.toAbsolutePath().getParent();
        Path base = root.toAbsolutePath();
        if (parent == null || base == null) {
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

    private int span(CursorInfo info) {
        return info.endLine() - info.startLine();
    }

    private boolean isConstructor(int kind) {
        return kind == CursorKind.CXX_CONSTRUCTOR;
    }

    private boolean isGlobalVariable(CursorInfo info) {
        return info.kind() == CursorKind.VAR_DECL
                && (info.semanticParentKind() == CursorKind.TRANSLATION_UNIT
                    || info.semanticParentKind() == CursorKind.NAMESPACE);
    }

    /**
     * Whether a declaration is a static data member of a class.
     *
     * <p>libclang reports a member variable of a class as a field, and a
     * static one as a variable whose semantic parent is the class. A
     * variable of a class is the one kind of attribute that the model had
     * no place for, and it is the state of the class just like a field is.
     */
    private static boolean isStaticDataMember(CursorInfo info) {
        return info.kind() == CursorKind.VAR_DECL
                && TYPE_KINDS.contains(info.semanticParentKind());
    }

    /**
     * The name of an aggregate that has no name of its own.
     *
     * <p>The parser calls such an aggregate after the file it stands in
     * and the line it stands on, and the path it writes is the path the
     * build reached the file by: two translation units that reach the
     * same header by different paths name the same aggregate
     * differently, and the model then holds two types for one aggregate.
     * The members are registered on one of them, and the references find
     * the other one, and every read of a member of the aggregate is a
     * gap in the model.
     *
     * <p>The name that the model gives it does not depend on the path:
     * the file is named by the path that names it everywhere else, and
     * the aggregate by the position it stands at. The name keeps the
     * difference that the parser makes: an aggregate that the code names
     * as anonymous is not a type of the model, and its members belong to
     * the type that holds it, and an aggregate that has no name of its
     * own is a type of the model.
     *
     * @param spelling the name that the parser gives the declaration
     * @return the name of the aggregate in the model
     */
    private static String canonicalAggregateName(String spelling) {
        if (spelling == null) {
            return null;
        }
        boolean anonymous = spelling.contains("(anonymous");
        if (!anonymous && !spelling.contains("(unnamed")) {
            return spelling;
        }
        int at = spelling.indexOf(" at ");
        if (at < 0) {
            return spelling;
        }
        String where = spelling.substring(at + 4).trim();
        int column = where.lastIndexOf(':');
        int line = column > 0 ? where.lastIndexOf(':', column - 1) : -1;
        if (line <= 0) {
            return spelling;
        }
        String path = where.substring(0, line);
        String position = where.substring(line);
        String normalized = path;
        try {
            normalized = Path.of(path).normalize().toString();
        } catch (InvalidPathException ex) {
            // A path that the system cannot read is kept as it is.
        }
        return "(" + (anonymous ? "anonymous" : "unnamed") + " "
                + kindOfAggregate(spelling.substring(0, at))
                + " at " + normalized + position + ")";
    }

    /**
     * The kind of an aggregate that has no name of its own.
     *
     * @param name the name that the parser gives the declaration
     * @return the kind of the aggregate: a union, a structure or an enumeration
     */
    private static String kindOfAggregate(String name) {
        for (String kind : List.of("union", "struct", "enum")) {
            if (name.contains(kind)) {
                return kind;
            }
        }
        return "aggregate";
    }

    /**
     * Whether a declaration is an aggregate without a name.
     *
     * <p>An anonymous union or an anonymous struct is not a type that the
     * code names. The parser calls it after the file and the line it stands
     * on, and the members of it belong to the type that holds it.
     */
    private static boolean isUnnamedAggregate(CursorInfo info) {
        return info.spelling().startsWith("(anonymous");
    }

    /**
     * The type that owns a declaration.
     *
     * <p>The type is the one that the declaration belongs to, or the one
     * that holds it when the declaration belongs to an aggregate without a
     * name: a member of an anonymous union is a member of the type that
     * holds the union, as the language says.
     *
     * @param parentId the declaration that holds the one that is looked for
     * @param unit     the translation unit that is read
     * @return the type, or null when there is none
     */
    private TypeNode ownerTypeOf(String parentId, Unit unit) {
        String id = parentId;
        while (id != null) {
            TypeNode type = unit.types.get(id);
            if (type != null) {
                return type;
            }
            CursorInfo parent = unit.byId.get(id);
            if (parent == null) {
                return null;
            }
            id = parent.semanticParentId();
        }
        return null;
    }

    /**
     * The name that a type is known by in the model.
     *
     * <p>An explicit specialization of a class template is a type of its
     * own: it is the template that was written with its arguments. It is
     * named by them, so that it does not collapse into the template that it
     * specializes. The members of the pattern and the members of the
     * specialization are not the same members, and the model keeps them
     * apart.
     */
    private String nameOfType(CursorInfo info) {
        if (info.kind() != CursorKind.CLASS_DECL
                && info.kind() != CursorKind.CLASS_TEMPLATE_PARTIAL_SPECIALIZATION) {
            return info.spelling();
        }
        String specialized = info.canonicalTypeSpelling();
        if (specialized == null || !specialized.contains("<")) {
            return info.spelling();
        }
        return specialized;
    }

    private TypeKind typeKindOf(CursorInfo info) {
        return switch (info.kind()) {
            case CursorKind.STRUCT_DECL -> TypeKind.STRUCT;
            case CursorKind.UNION_DECL -> TypeKind.UNION;
            case CursorKind.ENUM_DECL -> TypeKind.ENUM;
            case CursorKind.CLASS_TEMPLATE, CursorKind.CLASS_TEMPLATE_PARTIAL_SPECIALIZATION ->
                    // A template is a class template in the cursor of
                    // libclang, whether it was written as a class or as
                    // a struct. The declaration that it stands for says
                    // which of the two it is.
                    info.templateKind() == CursorKind.STRUCT_DECL
                            ? TypeKind.STRUCT : TypeKind.CLASS;
            default -> TypeKind.CLASS;
        };
    }

    /** The qualified name of a function. */
    private String methodFqn(CursorInfo info, Unit unit, Map<String, Integer> arity) {
        String ownerFqn = qualifiedNameOf(info.semanticParentId(), unit);
        String simple = ownerFqn.isEmpty() ? info.spelling()
                : ownerFqn + "::" + info.spelling();
        return simple + "(" + arity.getOrDefault(info.id(), info.parameterCount()) + ")";
    }

    /**
     * The qualified name of the declaration a cursor belongs to.
     *
     * <p>Namespaces become packages, classes become types and everything else
     * is qualified by the declaration that holds it.
     */
    private String qualifiedNameOf(String parentId, Unit unit) {
        if (parentId == null) {
            return "";
        }
        String known = unit.qualifiedNames.get(parentId);
        if (known != null) {
            return known;
        }
        CursorInfo parent = unit.byId.get(parentId);
        if (parent == null) {
            return "";
        }
        if (parent.kind() == CursorKind.NAMESPACE) {
            String owner = qualifiedNameOf(parent.semanticParentId(), unit);
            String fqn = owner.isEmpty() ? parent.spelling() : owner + "::" + parent.spelling();
            unit.qualifiedNames.put(parentId, fqn);
            return fqn;
        }
        return qualifiedNameOf(parent.semanticParentId(), unit);
    }

    private PackageNode packageOf(String parentId, Unit unit, CxxModelBuilder builder) {
        if (parentId == null) {
            return unit.rootPackage;
        }
        PackageNode known = unit.namespacePackages.get(parentId);
        if (known != null) {
            return known;
        }
        CursorInfo parent = unit.byId.get(parentId);
        if (parent == null || parent.kind() != CursorKind.NAMESPACE) {
            return unit.rootPackage;
        }
        String owner = qualifiedNameOf(parent.semanticParentId(), unit);
        String fqn = owner.isEmpty() ? parent.spelling() : owner + "::" + parent.spelling();
        PackageNode parentPackage = packageOf(parent.semanticParentId(), unit, builder);
        PackageNode node = builder.packageFor(fqn, parent.spelling(),
                PackageNode.Kind.NAMESPACE, parentPackage, unit.file.toString());
        unit.namespacePackages.put(parentId, node);
        return node;
    }

    /**
     * The innermost function that contains a cursor.
     *
     * <p>The containment is decided by the source range, because the walk does
     * not tell when a subtree ends.
     */
    private String enclosingMethod(Unit unit, CursorInfo info) {
        String best = null;
        int bestSize = Integer.MAX_VALUE;
        for (CursorInfo candidate : unit.methodCursors) {
            if (candidate.fileId() != info.fileId()) {
                continue;
            }
            if (candidate.startLine() > info.startLine()
                    || candidate.endLine() < info.startLine()) {
                continue;
            }
            int size = candidate.endLine() - candidate.startLine();
            if (size < bestSize) {
                bestSize = size;
                best = candidate.id();
            }
        }
        return best;
    }

    /**
     * The type that contains a cursor.
     *
     * <p>The range of the cursor is compared with the range of the cursor of
     * the type, not with the range that the type carries, because a type is
     * reported by every translation unit that sees it and the ranges of the
     * reports belong to different files.
     */
    private String enclosingType(Unit unit, CursorInfo info) {
        String best = null;
        int bestSize = Integer.MAX_VALUE;
        for (Map.Entry<String, TypeNode> entry : unit.types.entrySet()) {
            CursorInfo candidate = unit.byId.get(entry.getKey());
            if (candidate == null || candidate.fileId() != info.fileId()) {
                continue;
            }
            if (candidate.startLine() > info.startLine()
                    || candidate.endLine() < info.startLine()) {
                continue;
            }
            int size = candidate.endLine() - candidate.startLine();
            if (size < bestSize) {
                bestSize = size;
                best = entry.getKey();
            }
        }
        return best;
    }

    /**
     * Counts the decision points and the nesting of every function.
     *
     * <p>The count is the classic cyclomatic complexity: one plus the number of
     * branches, loops, cases, catch clauses, conditional expressions and short
     * circuit operators.
     *
     * @return the complexity and the nesting depth, keyed by the identity of
     *         the function
     */
    private Map<String, int[]> computeComplexity(Unit unit) {
        List<CursorInfo> cursors = unit.cursors;
        Map<String, int[]> result = new LinkedHashMap<>();
        for (CursorInfo method : cursors) {
            if (!unit.isOwn(method) || !METHOD_KINDS.contains(method.kind())) {
                continue;
            }
            int complexity = 1;
            List<CursorInfo> blocks = new ArrayList<>();
            for (CursorInfo info : cursors) {
                if (info.fileId() != method.fileId()) {
                    continue;
                }
                if (info.startLine() < method.startLine()
                        || info.endLine() > method.endLine()) {
                    continue;
                }
                if (info.id().equals(method.id())) {
                    continue;
                }
                if (DECISION_KINDS.contains(info.kind())) {
                    complexity++;
                }
                if (info.kind() == CursorKind.BINARY_OPERATOR
                        && ("&&".equals(info.binaryOperator())
                            || "||".equals(info.binaryOperator()))) {
                    complexity++;
                }
                if (BLOCK_KINDS.contains(info.kind())) {
                    blocks.add(info);
                }
            }
            result.put(method.id(), new int[] {complexity, maxNesting(blocks)});
        }
        return result;
    }

    /**
     * The depth of the deepest block.
     *
     * <p>The blocks are sorted by their start and walked with a stack, so that
     * the depth of a block is the number of blocks that contain it.
     */
    private int maxNesting(List<CursorInfo> blocks) {
        if (blocks.isEmpty()) {
            return 0;
        }
        List<CursorInfo> sorted = new ArrayList<>(blocks);
        sorted.sort(Comparator.comparingInt(CursorInfo::startLine)
                .thenComparing(Comparator.comparingInt(CursorInfo::endLine).reversed()));
        List<CursorInfo> stack = new ArrayList<>();
        int max = 0;
        for (CursorInfo block : sorted) {
            while (!stack.isEmpty()
                    && stack.get(stack.size() - 1).endLine() < block.startLine()) {
                stack.remove(stack.size() - 1);
            }
            max = Math.max(max, stack.size() + 1);
            stack.add(block);
        }
        return max;
    }

    // ---- references ----------------------------------------------------------

    private void linkReferences(Unit unit, CxxModelBuilder builder,
                                 Map<String, TypeNode> typesByDeclaration) {
        // The types of the whole model, not only the ones of this unit: a
        // call often reaches a type that another translation unit declared.
        Map<String, TypeNode> typesBySimpleName = new HashMap<>();
        Map<String, TypeNode> typesByFqn = new HashMap<>();
        for (TypeNode type : builder.types().values()) {
            typesBySimpleName.putIfAbsent(type.simpleName(), type);
            typesByFqn.put(type.fqn(), type);
        }

        for (Inheritance inheritance : unit.inheritances) {
            TypeNode subType = unit.types.get(inheritance.typeId());
            if (subType == null) {
                continue;
            }
            String base = inheritance.baseName();
            TypeNode superType = resolveType(base, null, typesByFqn, typesBySimpleName);
            if (superType == null) {
                // A base class that is declared in a file outside the
                // project belongs to the outside world: it is the standard
                // library or another library that the project builds
                // against. One that the project declares and the model does
                // not hold is a gap in the model.
                if (!isExternalDeclaration(inheritance.baseFilePath(), base, unit.scope)) {
                    builder.countUnresolved(ReferenceKind.INHERIT,
                            fileOf(unit, inheritance.typeId()),
                            inheritance.line(),
                            base);
                }
                continue;
            }
            builder.countReference(ReferenceKind.INHERIT, true);
            if (superType != subType) {
                builder.recordInheritance(subType, superType);
            }
        }

        for (Call call : unit.calls) {
            BehaviouralNode method = unit.methods.get(call.methodId());
            if (method == null) {
                continue;
            }
            if (!METHOD_KINDS.contains(call.targetKind())) {
                // The callee is not a function: it is a variable, a
                // parameter or a member that holds a pointer to one. The
                // call goes through that pointer, and it names no member of
                // the project.
                continue;
            }
            TypeNode ownerType = resolveOwner(call.targetOwner(), typesByFqn, typesBySimpleName);
            String ownerFqn = ownerType != null ? ownerType.fqn()
                    : (call.targetOwner() == null || call.targetOwner().isBlank()
                        ? null : call.targetOwner());
            String qualified = ownerFqn == null ? call.targetSpelling()
                    : ownerFqn + "::" + call.targetSpelling();
            // The arity is part of the name of a member, because a class may
            // have several members of the same name.
            String targetFqn = call.targetArity() >= 0
                    ? qualified + "(" + call.targetArity() + ")"
                    : qualified;
            // A call whose callee belongs to a type that is not part of the
            // model is a call into the outside world: the frontend never
            // looked for it among the members of the project, and it is not
            // counted.
            if (ownerType != null) {
                // The callee belongs to a type of the project, so the frontend
                // looked for it among the members of that type.
                if (builder.methodForCall(targetFqn) != null
                        || call.targetKind() == CursorKind.CXX_CONSTRUCTOR) {
                    // A constructor that the compiler generates is not a
                    // member of the model: the code that calls it calls a
                    // type of the project, and the call is resolved. The
                    // same holds for the constructor of a type that the
                    // language writes one for, the copy constructor and the
                    // move constructor.
                    builder.countReference(ReferenceKind.CALL, true);
                } else {
                    builder.countUnresolved(ReferenceKind.CALL,
                            fileOf(unit, call.methodId()),
                            call.line(),
                            call.targetSpelling());
                }
            } else {
                // A call to a function that is not a member of a type:
                // the frontend looked for it among the members of the
                // packages of the project, for a function of a file or
                // of a namespace is a member of a package. The call is
                // counted when the model holds the function, and it is
                // a gap when the function is declared in the project and
                // the model does not hold it. A function of a library
                // that the project builds against is neither.
                if (builder.methodForCall(targetFqn) != null) {
                    builder.countReference(ReferenceKind.CALL, true);
                } else if (!isCompilerFunction(call.targetSpelling())
                        && !isExternalDeclaration(call.targetFilePath(),
                                call.targetSpelling(), unit.scope)) {
                    builder.countUnresolved(ReferenceKind.CALL,
                            fileOf(unit, call.methodId()),
                            call.line(),
                            call.targetSpelling());
                }
            }
            builder.recordCall(method, targetFqn, ownerFqn);
            if (ownerType != null && ownerType != method.owner()) {
                builder.recordReference(method, ownerType);
                method.addReferencedType(ownerType.fqn());
            }
        }

        for (TypeReference reference : unit.typeReferences) {
            if (reference.templateParameter()) {
                // A template parameter is not a type of the project: it is a
                // formal parameter of the template that declares it. The
                // frontend never looked for it among the types of the
                // project, so it is neither a reference that was resolved
                // nor a gap in the model.
                continue;
            }
            TypeNode target = resolveType(reference.targetSpelling(), reference.targetOwner(),
                    typesByFqn, typesBySimpleName);
            if (target == null) {
                // A type of the standard library, a primitive type and a
                // type of a library that the project builds against are not
                // part of the model, and their absence is not a gap in it.
                if (!isExternalTypeReference(reference.typeFilePath(),
                        reference.targetSpelling(), unit.scope)) {
                    builder.countUnresolved(ReferenceKind.TYPE,
                            fileOf(unit, reference.ownerId()),
                            reference.line(),
                            reference.targetSpelling());
                }
                continue;
            }
            builder.countReference(ReferenceKind.TYPE, true);
            BehaviouralNode method = unit.methods.get(reference.ownerId());
            if (method != null) {
                // A member that names its own type does not depend on it.
                if (target != method.owner()) {
                    builder.recordReference(method, target);
                    method.addReferencedType(target.fqn());
                }
                continue;
            }
            TypeNode type = unit.types.get(reference.ownerId());
            if (type != null && type != target) {
                builder.recordReference(type, target);
            }
        }

        // The type that a member returns is a fact of the model in its
        // own right: it is the qualified name of the type that the member
        // returns, when that type is one of the types of the model. A
        // member that returns a primitive type or a type of the standard
        // library returns no type of the model, and the type that it
        // returns stays unknown rather than guessed.
        for (Map.Entry<String, BehaviouralNode> entry : unit.methods.entrySet()) {
            String spelling = unit.resultTypes.get(entry.getKey());
            if (spelling == null) {
                continue;
            }
            BehaviouralNode member = entry.getValue();
            TypeNode target = resolveType(spelling, ownerFqnOf(member),
                    typesByFqn, typesBySimpleName);
            if (target != null) {
                member.setReturnTypeFqn(target.fqn());
            }
        }

        // The type of a field is a dependency of the type that holds it.
        for (Map.Entry<String, StructuralNode> entry : unit.fields.entrySet()) {
            StructuralNode field = entry.getValue();
            String spelling = unit.fieldTypes.get(entry.getKey());
            if (spelling == null || field.owner() == null) {
                continue;
            }
            TypeNode target = resolveType(spelling, null, typesByFqn, typesBySimpleName);
            if (target == null) {
                continue;
            }
            field.setTypeFqn(target.fqn());
            if (target != field.owner()) {
                builder.recordReference(field.owner(), target);
            }
        }

        for (Access access : unit.accesses) {
            BehaviouralNode method = unit.methods.get(access.methodId());
            if (method == null || access.memberOwner() == null) {
                continue;
            }
            if (access.referencedKind() != CursorKind.FIELD_DECL
                    && access.referencedKind() != CursorKind.ENUM_CONSTANT_DECL
                    && access.referencedKind() != CursorKind.VAR_DECL) {
                // The reference does not name an attribute: it names
                // something else, and the model keeps no attribute for it.
                continue;
            }
            if (access.referencedKind() == CursorKind.VAR_DECL
                    && METHOD_KINDS.contains(access.referencedParentKind())) {
                // A variable that is declared inside a function is a local
                // variable: it is the state of the function and not the
                // state of a type. The name of the function that holds it
                // is not the name of a type, and the read of one is not a
                // read of an attribute of the model.
                continue;
            }
            TypeNode ownerType = ownerOf(access, typesByFqn, typesBySimpleName,
                    typesByDeclaration);
            if (ownerType == null) {
                // The attribute belongs to a type that is not part of the
                // model: the state is the state of another project, and the
                // frontend never looked for it in this one.
                continue;
            }
            boolean bound = false;
            for (StructuralNode field : ownerType.fields()) {
                if (field.simpleName().equals(access.memberSpelling())) {
                    bound = true;
                    builder.recordAccess(method, field, method.owner());
                    method.addReferencedType(ownerType.fqn());
                }
            }
            if (bound) {
                builder.countReference(ReferenceKind.FIELD, true);
            } else if (!isExternalMember(access.referencedFilePath(), unit.scope)) {
                // A member that a file outside the project declares belongs
                // to a library that the project builds against. The model
                // does not hold it, and that is not a gap in the model: the
                // file that declares it is not one of the files of the
                // project.
                builder.countUnresolved(ReferenceKind.FIELD,
                        fileOf(unit, access.methodId()),
                        access.line(),
                        access.memberSpelling());
            }
        }
    }

    /**
     * The file that a cursor stands in.
     *
     * <p>The path of a header that the file includes is not known, because
     * libclang hands out the identity of a file rather than its name. The path
     * of the file that was parsed is the only one that can be given.
     *
     * @param unit     the translation unit the cursor belongs to
     * @param cursorId the identity of the cursor
     * @return the path of the file, or null when it is not known
     */
    private String fileOf(Unit unit, String cursorId) {
        CursorInfo cursor = unit.byId.get(cursorId);
        if (cursor == null || cursor.fileId() != unit.mainFileId) {
            return null;
        }
        return unit.file.toString();
    }

    /**
     * Finds the type that a name refers to.
     *
     * <p>The name is looked up as it was written first, then qualified by the
     * declaration it was found in, and finally by its simple name alone. The
     * last one is the fallback for a type that is nested in another one, whose
     * full name the cursor does not carry.
     *
     * <p>A qualified name is only the type of the namespace that it carries,
     * though: a type of the project that happens to have the same simple name
     * is a different type, and linking the two would be a wrong edge.
     */
    private TypeNode resolveType(String spelling,
                                 String owner,
                                 Map<String, TypeNode> typesByFqn,
                                 Map<String, TypeNode> typesBySimpleName) {
        if (spelling == null || spelling.isBlank()) {
            return null;
        }
        // A specialization is named by the arguments that it was given, so
        // the name with the arguments is looked up before the name without
        // them: a use of the specialization finds the specialization, and a
        // use of another instantiation finds the template.
        String withArguments = cleanTypeSpellingWithArguments(spelling);
        if (withArguments.contains("<")) {
            TypeNode specialized = typesByFqn.get(withArguments);
            if (specialized != null) {
                return specialized;
            }
            if (owner != null && !owner.isBlank()) {
                specialized = typesByFqn.get(owner + "::" + withArguments);
                if (specialized != null) {
                    return specialized;
                }
            }
        }
        String cleaned = cleanTypeSpelling(spelling);
        if (cleaned.isEmpty()) {
            return null;
        }
        TypeNode found = typesByFqn.get(cleaned);
        if (found != null) {
            return found;
        }
        if (cleaned.contains("::")) {
            return null;
        }
        if (owner != null && !owner.isBlank()) {
            found = typesByFqn.get(owner + "::" + cleaned);
            if (found != null) {
                return found;
            }
        }
        return typesBySimpleName.get(cleaned);
    }

    /**
     * The name of a type without the keyword that stands in front of it.
     *
     * <p>The model knows a type by its name alone: the keyword that the
     * language writes in front of the name says which kind of type it is,
     * and not which type it is. A reference that carries the keyword
     * names the type that stands behind it, and the name of the keyword
     * is taken off before the type is looked for.
     *
     * @param spelling the name as it was written
     * @return the name without its keyword
     */
    private static String withoutTypeKeyword(String spelling) {
        String value = spelling.trim();
        for (String keyword : TYPE_KEYWORDS) {
            if (value.startsWith(keyword)) {
                return value.substring(keyword.length()).trim();
            }
        }
        return value;
    }

    /**
     * The name of a type as it was written, without its qualifiers and its
     * pointer or reference marks, but with the arguments of a template.
     *
     * <p>The name of a specialization is the name of the template and the
     * arguments that it was given, and the model knows it by that name.
     */
    private String cleanTypeSpellingWithArguments(String spelling) {
        String value = spelling.trim();
        if (value.startsWith("const ")) {
            value = value.substring("const ".length()).trim();
        }
        value = withoutTypeQualifier(value);
        value = withoutTypeKeyword(value);
        if (value.startsWith(ANONYMOUS_NAMESPACE)) {
            value = value.substring(ANONYMOUS_NAMESPACE.length()).trim();
        }
        int space = value.indexOf(' ');
        if (space > 0) {
            value = value.substring(0, space).trim();
        }
        while (!value.isEmpty()
                && (value.endsWith("*") || value.endsWith("&") || value.endsWith("::"))) {
            value = value.substring(0, value.length() - 1).trim();
        }
        return value;
    }

    /**
     * The name of a type without the qualifier that C puts in front of it.
     *
     * <p>C writes the complex type of a floating point type as
     * {@code _Complex double}, and the imaginary type of one as
     * {@code _Imaginary float}. The qualifier says which kind of type the
     * name is, and not which type it is. The model knows a type by its name
     * alone, so the qualifier is not part of the name that is looked for.
     *
     * @param value the name of the type as it was written
     * @return the name of the type that the qualifier stands in front of
     */
    private static String withoutTypeQualifier(String value) {
        for (String qualifier : List.of("_Complex ", "_Imaginary ")) {
            if (value.startsWith(qualifier)) {
                return value.substring(qualifier.length()).trim();
            }
        }
        return value;
    }

    /**
     * The bare name of a type, without its qualifiers, its template arguments
     * and its pointer or reference marks.
     */
    private String cleanTypeSpelling(String spelling) {
        String value = spelling.trim();
        if (value.startsWith("const ")) {
            value = value.substring("const ".length()).trim();
        }
        value = withoutTypeQualifier(value);
        value = withoutTypeKeyword(value);
        if (value.startsWith(ANONYMOUS_NAMESPACE)) {
            // The name of an anonymous namespace is not a name that the
            // model knows, so the type is named by the part behind it.
            value = value.substring(ANONYMOUS_NAMESPACE.length()).trim();
        }
        int angle = value.indexOf('<');
        if (angle > 0) {
            value = value.substring(0, angle).trim();
        }
        int space = value.indexOf(' ');
        if (space > 0) {
            value = value.substring(0, space).trim();
        }
        while (!value.isEmpty()
                && (value.endsWith("*") || value.endsWith("&") || value.endsWith("::"))) {
            value = value.substring(0, value.length() - 1).trim();
        }
        return value;
    }

    /**
     * Whether a qualified name belongs to the standard library.
     *
     * <p>The name is looked at as a whole, and not by its simple name: a type
     * of the project may well be called {@code string} or {@code vector}, and
     * it belongs to the model.
     *
     * <p>The inline namespace of libc++, {@code std::__1}, is covered by the
     * same prefix.
     */
    private static boolean isStandardLibrary(String qualifiedName) {
        return qualifiedName != null && qualifiedName.startsWith("std::");
    }

    /**
     * Whether a name that the model does not hold belongs to the outside
     * world.
     *
     * <p>A type whose declaration lies in a file outside the project
     * belongs to a library that the project builds against: a reference to
     * it is neither a reference that was resolved nor a gap in the model.
     *
     * <p>The name of the standard library is the fallback for the case
     * where the file of the declaration is not known, which is the case of
     * a primitive type: it has no declaration of its own.
     */
    private boolean isExternalDeclaration(String filePath, String name,
                                          ProjectScope scope) {
        if (name == null || name.isBlank()) {
            return true;
        }
        if (cleanTypeSpelling(name).startsWith("std::")) {
            return true;
        }
        if (filePath != null && !filePath.isBlank()) {
            return !scope.contains(filePath);
        }
        return isExternalType(name);
    }

    /**
     * Whether a function is one that the compiler provides.
     *
     * <p>The compiler builds a number of functions into the program, and
     * it gives them a name that begins with {@code __builtin_}. They are
     * not declared by any file of a project, and the parser reports them
     * at the place where they are used, as if the file that used them had
     * declared them. A call to one of them is a call into the compiler,
     * and the model of the project does not hold it.
     *
     * @param name the name of the function that is called
     * @return true when the compiler provides the function
     */
    private static boolean isCompilerFunction(String name) {
        return name != null && name.startsWith(COMPILER_FUNCTION_PREFIX);
    }

    /**
     * Whether a reference to a type is a reference to the outside world.
     *
     * <p>A type that no file declares is a type of the language or of the
     * compiler: a primitive type, and the type that carries the arguments
     * of a function that is written with a variable number of them. No
     * file of the project declares it, and so no file of the project can
     * hold it: the model is not at fault when it does not.
     *
     * <p>A type that a file of a library declares belongs to that library,
     * and the same holds for it.
     *
     * @param filePath the file that declares the type, null when there is none
     * @param name     the name of the type
     * @param scope    the scope of the analysis
     * @return true when the type is not one of the types of the project
     */
    private boolean isExternalTypeReference(String filePath, String name,
                                           ProjectScope scope) {
        if (filePath == null || filePath.isBlank()) {
            return true;
        }
        return isExternalDeclaration(filePath, name, scope);
    }

    /**
     * Whether a member that the model does not hold belongs to the outside
     * world.
     *
     * <p>A member that a file outside the project declares belongs to a
     * library that the project builds against. The model does not hold it,
     * and that is not a gap in it: the file that declares it is not one of
     * the files of the project. A member that a file of the project declares
     * and the model does not hold is a gap in the model, and the file that
     * declares it is what tells the two apart.
     *
     * <p>A member whose file is not known cannot be shown to belong to the
     * outside world, and the model is still expected to hold it.
     *
     * @param filePath the file that declares the member
     * @param scope    the scope of the analysis
     * @return true when the member is not one of the members of the project
     */
    private boolean isExternalMember(String filePath, ProjectScope scope) {
        if (filePath == null || filePath.isBlank()) {
            return false;
        }
        return !scope.contains(filePath);
    }

    /**
     * Whether a name belongs to the outside world rather than to the project.
     *
     * <p>A primitive type or a type of the standard library is not part of the
     * model, and the fact that it was not found in it says nothing about the
     * completeness of the model. The inline namespace of libc++, {@code
     * std::__1}, is covered by the same prefix as the standard library
     * itself.
     */
    private boolean isExternalType(String name) {
        if (name == null || name.isBlank()) {
            return true;
        }
        String value = cleanTypeSpelling(name);
        if (value.startsWith("std::")) {
            return true;
        }
        int colon = value.lastIndexOf("::");
        String simple = colon >= 0 ? value.substring(colon + 2) : value;
        return EXTERNAL_TYPES.contains(simple);
    }

    /**
     * The type that holds the member that an access names.
     *
     * <p>The type is the one that declares the member. The place where a
     * declaration stands tells it from another type of the same name, for the
     * name of a declaration may change with the macros of the build. The
     * name of the owner is the fallback, for the place of a declaration is
     * not known when the parser does not give it.
     *
     * @param access             the access to a member
     * @param typesByFqn         the types of the model, by their name
     * @param typesBySimpleName  the types of the model, by their short name
     * @param typesByDeclaration the types of the model, by their declaration
     * @return the type that holds the member, null when there is none
     */
    private TypeNode ownerOf(Access access,
                             Map<String, TypeNode> typesByFqn,
                             Map<String, TypeNode> typesBySimpleName,
                             Map<String, TypeNode> typesByDeclaration) {
        String site = declarationSite(access.ownerFilePath(), access.ownerLine());
        if (site != null) {
            TypeNode declared = typesByDeclaration.get(site);
            if (declared != null) {
                return declared;
            }
        }
        return resolveOwner(access.memberOwner(), typesByFqn, typesBySimpleName);
    }

    /**
     * The place where a declaration stands.
     *
     * <p>The file that declares it and the line it stands on tell one
     * declaration from another. The name of a declaration may change with the
     * macros of the build, and the place where it stands does not.
     *
     * @param filePath the file that declares it
     * @param line     the line it stands on
     * @return the place of the declaration, null when the file is unknown
     */
    private static String declarationSite(String filePath, int line) {
        if (filePath == null || filePath.isBlank() || line <= 0) {
            return null;
        }
        return canonicalPath(filePath) + ":" + line;
    }

    /**
     * The path of a file in one spelling.
     *
     * <p>The parser hands out the path of a file in the spelling that the
     * build used to reach it. A header that a translation unit includes
     * through an include path of the build carries the separator of that
     * path, and the same header read on its own carries the separator of
     * the file system. The two spellings name one file, and a place is
     * only the place of a declaration when the file that holds it is named
     * in one way.
     *
     * @param path the path of the file, as the parser knows it
     * @return the path of the file, with the separator of the web
     */
    private static String canonicalPath(String path) {
        return path.replace('\\', '/');
    }

    private TypeNode resolveOwner(String owner,
                                  Map<String, TypeNode> typesByFqn,
                                  Map<String, TypeNode> typesBySimpleName) {
        if (owner == null) {
            return null;
        }
        TypeNode type = typesByFqn.get(owner);
        return type != null ? type : typesBySimpleName.get(owner);
    }

    /**
     * The name of a base class.
     *
     * <p>The canonical name of the base is the one that is used, for it is
     * the name of the type itself: an alias is expanded into the type that it
     * stands for. The type of a base specifier carries the keyword of the
     * class, as in {@code class demo::Base}, so the keyword is taken off before
     * the name is used. The spelling of the cursor is the fallback, for the
     * case that the type of the base cannot be read.
     */
    private String baseNameOf(CursorInfo info) {
        String canonical = info.canonicalTypeSpelling();
        if (canonical != null && !canonical.isBlank()) {
            return canonical.trim();
        }
        String spelling = info.typeSpelling();
        if (spelling != null) {
            String value = spelling.trim();
            for (String keyword : List.of("class ", "struct ", "union ", "enum ")) {
                if (value.startsWith(keyword)) {
                    value = value.substring(keyword.length()).trim();
                    break;
                }
            }
            int space = value.indexOf(' ');
            if (space > 0) {
                value = value.substring(0, space).trim();
            }
            if (!value.isEmpty()) {
                return value;
            }
        }
        return info.spelling();
    }

    // ---- package dependencies ------------------------------------------------

    /**
     * Derives the package level dependencies from the type level relations, so
     * that the architecture analysis works on the same edges the metrics use.
     */
    private void linkPackageDependencies(SystemModel model, CxxModelBuilder builder) {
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

    // ---- files ---------------------------------------------------------------

    /** The source files under one root. */
    private List<Path> sourcesOf(Path root, ParseRequest request) {
        List<Path> files = new ArrayList<>();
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
        return files;
    }

    private boolean isSourceFile(Path path) {
        String name = path.getFileName().toString().toLowerCase(Locale.ROOT);
        return SOURCE_EXTENSIONS.stream().anyMatch(name::endsWith);
    }

    /**
     * Whether a file is read as C++ rather than as C.
     *
     * <p>The rule is the one of the compiler driver: a file whose extension
     * names a C file is read as C, and every other file that the frontend
     * parses is read as C++. The language matters for the visibility,
     * because C has no access levels at all.
     */
    private static boolean isCpp(Path file) {
        String name = file.getFileName().toString().toLowerCase(Locale.ROOT);
        int dot = name.lastIndexOf('.');
        String extension = dot < 0 ? "" : name.substring(dot);
        return !C_EXTENSIONS.contains(extension);
    }

    /**
     * Whether a translation unit is read as C++, by the flags of its parse.
     *
     * <p>The rule of the compiler driver is that the language is named by the
     * flag that was given to it, not by the extension of the file. A header
     * of a C++ project is a {@code .h} file, and the driver reads it as C++
     * because the translation unit that includes it says so. The extension
     * is only the fallback for a parse that names no language at all.
     *
     * @param flags the flags of the parse
     * @param file  the file that is parsed
     * @return true when the file is read as C++
     */
    private static boolean isCpp(List<String> flags, Path file) {
        for (int i = 0; i < flags.size(); i++) {
            String flag = flags.get(i);
            String language = null;
            if ("-x".equals(flag) && i + 1 < flags.size()) {
                // The language follows the flag in its own word.
                language = flags.get(i + 1).toLowerCase(Locale.ROOT);
            } else if (flag.startsWith("-x") && flag.length() > 2) {
                // The compiler driver writes the flag and the language
                // together: "-xc++", "-xc", "-xobjective-c++".
                language = flag.substring(2).toLowerCase(Locale.ROOT);
            }
            if (language == null) {
                continue;
            }
            if (language.contains("++")) {
                return true;
            }
            if (language.startsWith("c") || language.startsWith("objective-c")) {
                return false;
            }
        }
        return isCpp(file);
    }

    private boolean isExcluded(Path path, ParseRequest request) {
        return SourceExclusions.isExcluded(path, request.excludes());
    }

    private List<String> readLines(Path file) {
        try {
            return Files.readAllLines(file);
        } catch (IOException ex) {
            return List.of();
        }
    }


}
