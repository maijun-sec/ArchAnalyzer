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

import io.github.maijunsec.archanalyzer.core.model.BehaviouralNode;
import io.github.maijunsec.archanalyzer.core.model.PackageNode;
import io.github.maijunsec.archanalyzer.core.model.StructuralNode;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Resolves the names that the facts of a Python project use.
 *
 * <p>Python names are resolved at run time, so the facts only carry what the
 * code wrote: {@code order.total} says that something is read from an object,
 * not which type the object has. This class turns those names into the types
 * and the members of the model, and it is where every guess that cannot be
 * avoided is made.
 *
 * <p>The guesses are:
 *
 * <ul>
 *   <li>a type name is looked up by its last segment, so {@code a.b.C} finds
 *       {@code C};</li>
 *   <li>the owner of an access or of a call is a chain of attributes, and every
 *       step of the chain has to be typed for the chain to resolve;</li>
 *   <li>a local variable is typed by its annotation, or by the expression it
 *       was given.</li>
 *   <li>an attribute that holds an object of the standard library, as a list
 *       holds, is not a type of the project: the owner of an access or of a
 *       call may be such an object, and the model does not miss it.</li>
 * </ul>
 */
final class PythonResolver {

    /**
     * The context of a method, the thing that makes a name resolvable.
     *
     * @param method        the member the names belong to
     * @param callable      the facts the member was built from
     * @param enclosingType the class the member belongs to, null for a function
     * @param owningPackage the package the member belongs to
     * @param variables     the local variables of the body, by name
     */
    record MethodContext(BehaviouralNode method,
                         PythonFacts.Callable callable,
                         TypeNode enclosingType,
                         PackageNode owningPackage,
                         Map<String, PythonFacts.Var> variables) {
    }

    /**
     * The module that writes a base class.
     *
     * <p>The base class of a module is read with the module itself: the
     * imports of the module say which names come from another module, and
     * the modules of the project say which of them are inside it.
     *
     * @param file    the module that writes the base class
     * @param path    the path of the module, as it is imported under
     * @param context the package the module lives in
     * @param modules the modules of the project, by the path they are imported under
     * @param files   the files the modules live in, by the path they are
     *                imported under
     */
    record Module(PythonFacts.SourceFile file,
                  String path,
                  PackageNode context,
                  Map<String, String> modules,
                  Map<String, String> files) {
    }

    /**
     * The module a call is made on.
     *
     * <p>A call may be made on a module of the project: {@code Image.new(...)}
     * calls the function {@code new} of the module {@code Image}. The
     * receiver may name a class of a module as well, as
     * {@code Image.Exif(...)} does, and then the class is what the call is
     * made on.
     *
     * @param file the file the module lives in
     * @param type the class the receiver names, null when the receiver names
     *             the module itself
     */
    record ModuleOwner(String file, TypeNode type) {
    }

    /**
     * The member that a call on a module names.
     *
     * <p>The member is the one the call is linked to. The type is the class
     * the call builds when the module holds no member to point at: a class
     * that declares no constructor of its own is held by the model all the
     * same.
     *
     * @param member the member, or null when there is none
     * @param type   the class the call builds, or null when it builds none
     * @param value  whether the module binds the name to a value that may
     *               hold a callable
     */
    record ModuleMember(BehaviouralNode member, TypeNode type, boolean value) {
    }

    /**
     * A container of the standard library and what it holds.
     *
     * <p>{@code list[Order]} names the list of the standard library and
     * gives it the element type {@code Order}. The list is not a type of the
     * project, and the order it holds is not the type of the list: the two
     * are kept apart so that a call on the list is a call of the standard
     * library and an attribute of an element is an attribute of the order.
     *
     * @param builtin the name of the builtin container
     * @param element the type of the objects the container holds, null when
     *                the annotation does not say
     */
    record Container(String builtin, TypeNode element) {
    }

    /**
     * The owner of an access or of a call.
     *
     * <p>The owner is either a type of the project, an object of the
     * standard library, or something nothing is known about. The second kind
     * is not part of the model, and its absence from the model is not a gap
     * in the model: the frontend has to leave it alone instead of counting
     * it as a reference it could not resolve. The third kind is a limit of
     * the language: Python does not say what the type of an object is unless
     * the source annotates it, so the frontend cannot tell an undeclared
     * attribute of the project from an attribute of a third party package.
     * Neither of them is a gap either.
     *
     * @param type    the type of the owner, null when the owner is not one of
     *                the project
     * @param builtin the name of the builtin type of the owner, null when the
     *                owner is a type of the project
     * @param element the type of the objects a container of the standard
     *                library holds, null when the owner is not one
     */
    record Owner(TypeNode type, String builtin, TypeNode element, boolean built,
                 boolean guessed) {

        /** The owner is a type of the project. */
        static Owner of(TypeNode type) {
            return new Owner(type, null, null, false, false);
        }

        /**
         * The owner is a type of the project whose type is a guess.
         *
         * <p>The call sites of a member say what its parameters hold, and
         * a parameter whose call sites agree on one type is given that
         * type. The type is a guess all the same: a call site that says
         * nothing about the type of the argument may hand another
         * object, and the model does not know which one it is. A read
         * of an attribute that the guessed type does not hold is
         * therefore not a gap of the model.
         */
        static Owner guessed(TypeNode type) {
            return new Owner(type, null, null, false, true);
        }

        /**
         * The owner is a type of the project that the constructor builds.
         *
         * <p>The type is the one the constructor gives to the object it
         * builds for a parameter, and the caller may give another object
         * instead: the member the object has may be a member of that other
         * object, and the model does not miss it.
         */
        static Owner built(TypeNode type) {
            return new Owner(type, null, null, true, false);
        }

        /** The owner is an object of the standard library. */
        static Owner builtin(String builtin) {
            return new Owner(null, builtin, null, false, false);
        }

        /** The owner is a container of the standard library. */
        static Owner container(Container container) {
            return new Owner(null, container.builtin(), container.element(), false,
                    false);
        }

        /** Nothing is known about the owner. */
        static Owner unknown() {
            return new Owner(null, null, null, false, false);
        }

        /** Whether the owner belongs to the standard library. */
        boolean isBuiltin() {
            return builtin != null;
        }

        /**
         * Whether the type of the owner is a guess.
         *
         * @return whether the type of the owner was given by the call
         *         sites and not by the source
         */
        boolean isGuessed() {
            return guessed;
        }

        /** Whether the owner holds objects of a type of the project. */
        boolean hasElement() {
            return element != null;
        }

        /**
         * Whether the type of the owner is one the constructor builds.
         *
         * <p>The caller may hand another object to the constructor, and the
         * member that the object has may be a member of that other object.
         * The model holds no member for it, and its absence is not a gap in
         * the model.
         */
        boolean isBuilt() {
            return built;
        }
    }

    /**
     * The exceptions of the language.
     *
     * <p>Python 3.15 keeps its exceptions in the interpreter itself: there
     * is no Python source for {@code Exception} and {@code ValueError}, so a
     * class of the standard library that derives from one of them names a
     * type that no model of a project can hold.
     *
     * <p>The aliases of an exception are exceptions of the language all the
     * same: {@code IOError} and {@code EnvironmentError} are other names of
     * {@code OSError}, and a class that derives from one of them derives from
     * an exception of the language.
     */
    static final Set<String> BUILTIN_EXCEPTIONS = Set.of(
            "ArithmeticError", "AssertionError", "AttributeError",
            "BaseException", "BaseExceptionGroup", "BlockingIOError",
            "BrokenPipeError", "BufferError", "BytesWarning",
            "ChildProcessError", "ConnectionAbortedError",
            "ConnectionError", "ConnectionRefusedError",
            "ConnectionResetError", "DeprecationWarning", "EOFError",
            "EnvironmentError", "Exception", "ExceptionGroup",
            "FileExistsError",
            "FileNotFoundError", "FloatingPointError", "FutureWarning",
            "IOError", "ImportError", "ImportWarning", "IndentationError",
            "InterruptedError", "IsADirectoryError", "KeyError",
            "LookupError", "MemoryError", "ModuleNotFoundError",
            "NameError", "NotADirectoryError", "NotImplementedError",
            "OSError", "OverflowError", "PendingDeprecationWarning",
            "PermissionError", "ProcessLookupError", "RecursionError",
            "ReferenceError", "ResourceWarning", "RuntimeError",
            "RuntimeWarning", "StopAsyncIteration", "StopIteration",
            "SyntaxError", "SyntaxWarning", "SystemError", "TabError",
            "TimeoutError", "TypeError", "UnboundLocalError",
            "UnicodeDecodeError", "UnicodeEncodeError", "UnicodeError",
            "UnicodeTranslateError", "UnicodeWarning", "UserWarning",
            "ValueError", "Warning", "ZeroDivisionError",
            // The exceptions of the language that the list above does not
            // hold yet. They are exceptions of the language all the same,
            // and a class that derives from one of them derives from a
            // type that no model of a project holds.
            "EncodingWarning", "GeneratorExit", "ImportCycleError",
            "IndexError", "KeyboardInterrupt", "PythonFinalizationError",
            "SystemExit", "WindowsError");

    /**
     * The types of the standard library, which no model of a project holds.
     */
    static final Set<String> BUILTIN_TYPES = builtinTypes();

    /** The types of the standard library and the exceptions of the language. */
    private static Set<String> builtinTypes() {
        Set<String> all = new LinkedHashSet<>();
        all.addAll(Set.of(
                // The types of the data model.
                "bool", "bytearray", "bytes", "complex", "dict", "float",
                "frozendict", "frozenset", "int", "list", "memoryview",
                "range", "sentinel", "set", "slice", "str", "tuple",
                // The classes that are not values but factories.
                "classmethod", "enumerate", "filter", "map", "property",
                "reversed", "staticmethod", "super", "type", "zip"));
        all.addAll(BUILTIN_EXCEPTIONS);
        return Set.copyOf(all);
    }

    /**
     * The names of the builtins of the language that are not types.
     *
     * <p>Python writes its builtins into the interpreter: there is no
     * Python source for {@code repr} or {@code dict}. A body that reads such
     * a name reads the builtin of the language and not the global variable
     * of another module.
     */
    private static final Set<String> BUILTIN_NAMES = Set.of(
            "abs", "aiter", "all", "anext", "any", "ascii", "bin",
            "breakpoint", "callable", "chr", "compile", "copyright",
            "credits", "delattr", "dir", "divmod", "eval", "exec", "exit",
            "format", "frozendict", "getattr", "globals", "hasattr",
            "hash", "help", "hex", "id", "input", "isinstance",
            "issubclass", "iter", "len", "license", "locals", "map",
            "max", "min", "next", "oct", "open", "ord", "pow", "print",
            "quit", "repr", "reversed", "round", "sentinel", "setattr",
            "sorted", "sum", "vars",
            "Ellipsis", "NotImplemented", "None", "True", "False",
            "__build_class__", "__debug__", "__doc__", "__import__",
            "__lazy_import__", "__loader__", "__name__", "__package__",
            "__spec__");

    /**
     * The builtin containers, the ones that take a type argument.
     *
     * <p>{@code list[Order]} names the list of the standard library: the
     * element type is what the list holds and not what the object is. The
     * containers are therefore read as themselves and not as their element
     * type, in the same way that the Java frontend reads a
     * {@code List<Order>} as a list and not as an order.
     */
    static final Set<String> BUILTIN_CONTAINERS = Set.of(
            "list", "dict", "set", "frozenset", "tuple", "bytearray",
            "deque");

    /**
     * The names of typing that name a container of the standard library.
     *
     * <p>{@code List[Order]} names the list of the standard library, like
     * {@code list[Order]} does: the name of typing is the name of the
     * container, and the element type is what the container holds. The name
     * has to come from typing: a project that declares a class of the name
     * "List" and does not import it from typing says something else.
     */
    private static final Map<String, String> TYPING_CONTAINERS = Map.ofEntries(
            Map.entry("List", "list"),
            Map.entry("Dict", "dict"),
            Map.entry("Set", "set"),
            Map.entry("FrozenSet", "frozenset"),
            Map.entry("Tuple", "tuple"),
            Map.entry("Type", "type"),
            Map.entry("Deque", "deque"),
            Map.entry("DefaultDict", "defaultdict"),
            Map.entry("OrderedDict", "ordereddict"),
            Map.entry("Counter", "counter"),
            Map.entry("ChainMap", "chainmap"),
            // The abstract containers of typing. They name a container of
            // the standard library all the same, and the name in front of
            // the type arguments names no class of the project: "Iterable"
            // is not a class of the project, and the class that the type
            // argument names is not what "Iterable[Requirement]" holds.
            Map.entry("Iterable", "iterable"),
            Map.entry("Iterator", "iterator"),
            Map.entry("Sequence", "sequence"),
            Map.entry("MutableSequence", "mutablesequence"),
            Map.entry("Mapping", "mapping"),
            Map.entry("MutableMapping", "mutablemapping"),
            Map.entry("AbstractSet", "abstractset"),
            Map.entry("MutableSet", "mutableset"),
            Map.entry("Collection", "collection"),
            Map.entry("Generator", "generator"),
            Map.entry("Coroutine", "coroutine"),
            Map.entry("AsyncIterable", "asynciterable"),
            Map.entry("AsyncIterator", "asynciterator"),
            Map.entry("AsyncGenerator", "asyncgenerator"),
            Map.entry("ContextManager", "contextmanager"),
            Map.entry("AsyncContextManager", "asynccontextmanager"),
            Map.entry("ItemsView", "itemsview"),
            Map.entry("KeysView", "keysview"),
            Map.entry("ValuesView", "valuesview"),
            Map.entry("MappingView", "mappingview"));

    private final PythonModelBuilder builder;

    /** The types of the project, by their simple name. */
    private final Map<String, List<TypeNode>> typesBySimpleName = new LinkedHashMap<>();
    /** The members of the project, by their simple name. */
    private final Map<String, List<BehaviouralNode>> methodsBySimpleName = new LinkedHashMap<>();
    /** The type of every known attribute, by the class that holds it. */
    private final Map<String, Map<String, TypeNode>> fieldTypes = new LinkedHashMap<>();
    /**
     * The members of the project, by the name that identifies them, with the
     * bodies they hold.
     */
    private final Map<String, MethodContext> members = new LinkedHashMap<>();
    /**
     * The attributes whose type the constructor builds, by the class that
     * holds them.
     */
    private final Map<String, Map<String, TypeNode>> builtFieldTypes = new LinkedHashMap<>();
    /** The classes that are descriptors, and the ones that are not. */
    private final Map<String, Boolean> descriptorTypes = new LinkedHashMap<>();
    /** The globals of the modules, by the file the modules live in. */
    private final Map<String, Set<String>> globalsByFile = new LinkedHashMap<>();
    /** The objects whose members the modules re-export, by their file. */
    private final Map<String, List<String>> reexportsByFile = new LinkedHashMap<>();
    /** The aliases of the project, by the name they bind. */
    private final Map<String, List<TypeAlias>> aliasesByName = new LinkedHashMap<>();
    /** The builtin type of every known attribute, by the class that holds it. */
    private final Map<String, Map<String, Container>> builtinFieldTypes = new LinkedHashMap<>();
    /** The types that derive from a type, by the qualified name of the type. */
    private final Map<String, List<TypeNode>> subtypesByFqn = new LinkedHashMap<>();
    /** Whether the index of the subtypes has been built. */
    private boolean subtypesIndexed;
    /** The types of the project that derive from an exception of the language. */
    private final Set<String> exceptionTypes = new LinkedHashSet<>();
    /** The types of the project that are enums of the standard library. */
    private final Set<String> enumTypes = new LinkedHashSet<>();
    /** The types of the project that are data classes of the standard library. */
    private final Set<String> dataClassTypes = new LinkedHashSet<>();
    /** The types of the project that are typed dictionaries of the standard library. */
    private final Set<String> typedDictTypes = new LinkedHashSet<>();
    /** The types of the project that hold the names of the pattern matching. */
    private final Set<String> matchArgTypes = new LinkedHashSet<>();
    /** The types of the project that carry the marker of typing. */
    private final Set<String> noTypeCheckTypes = new LinkedHashSet<>();
    /** The types that have an ancestor the model does not hold. */
    private final Set<String> unheldAncestors = new LinkedHashSet<>();
    /** The classes that hold attributes that are created at run time. */
    private final Set<String> dynamicTypes = new LinkedHashSet<>();
    /**
     * The classes that a class is put together with at run time.
     *
     * <p>The key is the qualified name of the class, and the value holds
     * the qualified names of the classes that are put together with it:
     * a body may build a class with "type(name, bases, namespace)" or with
     * "types.new_class(name, bases)", and the bases of that class are put
     * together at run time. A class that is one of the bases has, at run
     * time, the members of the other bases.
     */
    private final Map<String, Set<String>> runtimeSiblings = new LinkedHashMap<>();
    /**
     * The attributes that a class holds at run time, by the name of the class.
     *
     * <p>A body may build a class at run time and give it attributes:
     * "setattr(cls, name, value)" does that. The names of the attributes
     * are the names of the keyword arguments that reach the body, and a
     * class the body is built from reaches them as well: the class that is
     * built at run time comes before its bases in the method resolution
     * order, and the body of a base reaches the attributes of the class
     * that is built from it.
     */
    private final Map<String, Set<String>> runtimeAttributes = new LinkedHashMap<>();
    /** The modules of the project, by the file they live in. */
    private final Map<String, Module> modulesByFile = new LinkedHashMap<>();
    /** The classes that more than one class of their package carries. */
    private final Set<String> ambiguousTypes = new LinkedHashSet<>();

    /**
     * The classes that the bodies of the members declare.
     *
     * <p>The classes are held by the file they live in, by the member that
     * holds them and by their own name.
     */
    private final Map<String, Map<String, Map<String, TypeNode>>> localClasses =
            new LinkedHashMap<>();

    /**
     * The names that the bodies bind, by the file they live in and
     * by the member that holds them.
     *
     * <p>A body binds the names it uses: a parameter, a variable, a
     * class that it declares and a definition that it declares. Such a
     * name is a local variable of the body, and the model holds no
     * class for it.
     */
    private final Map<String, Map<String, Set<String>>> bodyNames =
            new LinkedHashMap<>();

    /**
     * The imports that the bodies hold, by the file they live in and
     * by the member that holds them.
     *
     * <p>A body may import a name: "from typing import Protocol" inside
     * the body of a member binds the name "Protocol" to the class
     * "Protocol" of the module "typing". A class that the body declares
     * may take that class as its base: "class P(Protocol): ...". The
     * module the class lives in binds no name, and the base class was a
     * gap of the model.
     */
    private final Map<String, Map<String, List<PythonFacts.Import>>> bodyImports =
            new LinkedHashMap<>();

    /**
     * The values that the names of a file are bound to, by the name.
     *
     * <p>A name of a module may stand for a module of the project, and the
     * value that the name is bound to says which one. The values are held
     * by the file the names live in: a name of one module says nothing about
     * a name of another one.
     */
    private final Map<String, Map<String, List<NameBinding>>> nameBindings =
            new LinkedHashMap<>();

    /**
     * The members of the project, by the file they live in and by the
     * path they stand at in the module.
     *
     * <p>The path of a member says where it stands in the module: the name
     * of the class that owns it comes first. The path tells the frontend
     * which member holds the body of a member: the body of a class that a
     * body declares stands in the body of the member that holds it.
     */
    private final Map<String, Map<String, BehaviouralNode>> membersByPath =
            new LinkedHashMap<>();

    /**
     * The path of the member that holds the class that a body declares,
     * by the qualified name of the class.
     *
     * <p>The path is the path of the member within the module, and the
     * member that holds the body of the class is the one that holds the
     * scope of the free names of that body.
     */
    private final Map<String, String> holderPathByType = new LinkedHashMap<>();

    PythonResolver(PythonModelBuilder builder) {
        this.builder = builder;
    }

    /**
     * The name of a module that stands for a type of the project.
     *
     * <p>A module may bind a name to a type: {@code Alias = Base} makes
     * {@code Alias} another name of {@code Base}. A class that derives from
     * the alias derives from the type behind it, and the frontend has to
     * follow the name to find it.
     *
     * @param value   the text of what the module assigns to the name
     * @param context the package the name was written in
     */
    record TypeAlias(String value, PackageNode context, String file) {
    }

    /**
     * Records that a module binds a name to something.
     *
     * @param name    the name the module binds
     * @param value   the text of what the module assigns to the name
     * @param context the package the name was written in
     */
    void addAlias(String name, String value, PackageNode context, String file) {
        if (name == null || value == null || value.isBlank()) {
            return;
        }
        aliasesByName.computeIfAbsent(name, k -> new ArrayList<>())
                .add(new TypeAlias(value.trim(), context, file));
    }

    /** Reads the types and the members that have been registered so far. */
    void index() {
        typesBySimpleName.clear();
        methodsBySimpleName.clear();
        membersByPath.clear();
        holderPathByType.clear();
        for (TypeNode type : builder.types().values()) {
            typesBySimpleName.computeIfAbsent(type.simpleName(), k -> new ArrayList<>())
                    .add(type);
        }
        for (BehaviouralNode method : builder.methods().values()) {
            methodsBySimpleName.computeIfAbsent(method.simpleName(), k -> new ArrayList<>())
                    .add(method);
            membersByPath.computeIfAbsent(method.sourceFile(), k -> new LinkedHashMap<>())
                    .putIfAbsent(pathOf(method), method);
        }
        indexHolders();
    }

    /**
     * Reads the member that holds the class that a body declares.
     *
     * <p>A class that a body declares stands in the body of the member
     * that holds it, and the scope of the free names of the body of that
     * class is the scope of that member. The holder is a member of the
     * module, unless the class declares a class of its own: the holder is
     * then a class, and the member that holds the body is the one that
     * holds that class.
     */
    private void indexHolders() {
        for (Map<String, Map<String, TypeNode>> byFile : localClasses.values()) {
            for (Map.Entry<String, Map<String, TypeNode>> byHolder : byFile.entrySet()) {
                for (TypeNode type : byHolder.getValue().values()) {
                    holderPathByType.put(type.fqn(), byHolder.getKey());
                }
            }
        }
        for (Map.Entry<String, String> holder : new ArrayList<>(holderPathByType.entrySet())) {
            TypeNode type = builder.typeByFqn(holder.getKey());
            if (type == null) {
                continue;
            }
            holderPathByType.put(holder.getKey(),
                    memberPathOf(holder.getValue(), type.sourceFile(),
                            new LinkedHashSet<>()));
        }
    }

    /**
     * The path of the member that holds the body of a class.
     *
     * <p>The holder of a class that a body declares is a member, unless
     * the class declares a class of its own: the holder is then a class,
     * and the member that holds the body is the one that holds that class.
     *
     * @param holder   the path of the holder, as the facts give it
     * @param file     the file the class lives in
     * @param visiting the paths that are already on the way
     * @return the path of the member that holds the body, or null when the
     *         module holds the body
     */
    private String memberPathOf(String holder, String file, Set<String> visiting) {
        if (holder == null || !visiting.add(holder)) {
            return null;
        }
        TypeNode holderType = typeOfPath(holder, file);
        if (holderType == null) {
            // The holder is a member of the module.
            return holder;
        }
        return memberPathOf(holderPathByType.get(holderType.fqn()), file, visiting);
    }

    /**
     * The class that stands at the path in the file.
     *
     * <p>The path of a class is the name it is declared under in the
     * module: the class "Line" that the body of "total" declares stands at
     * the path "Order.total.Line".
     *
     * @param path the path of the class
     * @param file the file the class lives in
     * @return the class, or null when no class stands at that path
     */
    private TypeNode typeOfPath(String path, String file) {
        if (path == null) {
            return null;
        }
        for (TypeNode type : typesBySimpleName.getOrDefault(path, List.of())) {
            if (file == null || file.equals(type.sourceFile())) {
                return type;
            }
        }
        return null;
    }

    /**
     * The member that stands at the path in the file.
     *
     * @param file the file the member lives in
     * @param path the path of the member
     * @return the member, or null when no member stands at that path
     */
    private BehaviouralNode memberByPath(String file, String path) {
        Map<String, BehaviouralNode> byPath = membersByPath.get(file);
        return byPath == null ? null : byPath.get(path);
    }

    /**
     * The path of the member within its module.
     *
     * <p>The path carries the name of the class that owns the member: the
     * member "helper" of the body of "run" of the class "Order" is the
     * member "Order.run.helper". The name of a class that a body declares
     * carries the name of the member that holds it, and the path of a
     * member of that class carries it as well.
     *
     * @param member the member
     * @return the path of the member
     */
    private static String pathOf(BehaviouralNode member) {
        String name = member.simpleName();
        TypeNode owner = member.owner();
        if (owner == null || name == null) {
            return name;
        }
        return owner.simpleName() + "." + name;
    }

    /**
     * Records the classes that the bodies of the members declare.
     *
     * @param localClasses the classes of the bodies, by file, by member and
     *                     by name
     */
    void addLocalClasses(Map<String, Map<String, Map<String, TypeNode>>> localClasses) {
        if (localClasses != null) {
            this.localClasses.putAll(localClasses);
        }
    }

    /**
     * Records a member of the project with the body it holds.
     *
     * <p>The body of a member says what the member returns when the
     * signature says nothing: a call that reaches the member asks the
     * body of the member what it hands back, and the body is here.
     *
     * @param fqn     the name that identifies the member
     * @param context the member and the body it holds
     */
    void addMember(String fqn, MethodContext context) {
        if (fqn == null || context == null) {
            return;
        }
        members.put(fqn, context);
    }

    /**
     * The parameters whose type the call sites gave, by the member that
     * holds them.
     */
    private final Map<String, Set<String>> guessedParameters = new LinkedHashMap<>();

    /**
     * Records that the type of a parameter is the one the call sites gave.
     *
     * <p>The call sites of a member say what its parameters hold, and a
     * parameter whose call sites agree on one type is given that type.
     * The type is a guess all the same: a call site that says nothing
     * about the type of the argument may hand another object, and the
     * model does not know which one it is. A read of an attribute that
     * the guessed type does not hold is therefore not a gap of the
     * model.
     *
     * @param fqn  the name that identifies the member
     * @param name the name of the parameter
     */
    void markGuessedParameter(String fqn, String name) {
        if (fqn == null || name == null) {
            return;
        }
        guessedParameters.computeIfAbsent(fqn, k -> new LinkedHashSet<>())
                .add(name);
    }

    /**
     * Whether the type of a parameter is the one the call sites gave.
     *
     * @param fqn  the name that identifies the member
     * @param name the name of the parameter
     * @return whether the type of the parameter is a guess
     */
    private boolean isGuessedParameter(String fqn, String name) {
        Set<String> names = guessedParameters.get(fqn);
        return names != null && names.contains(name);
    }

    /**
     * Records the names that the bodies of the members bind.
     *
     * @param bodyNames the names, by file, by member and by name
     */
    void addBodyNames(Map<String, Map<String, Set<String>>> bodyNames) {
        if (bodyNames != null) {
            this.bodyNames.putAll(bodyNames);
        }
    }

    /**
     * Records the imports that the bodies of the members hold.
     *
     * @param bodyImports the imports, by file and by member
     */
    void addBodyImports(Map<String, Map<String, List<PythonFacts.Import>>> bodyImports) {
        if (bodyImports != null) {
            this.bodyImports.putAll(bodyImports);
        }
    }

    /**
     * The value that a name of a module is bound to.
     *
     * @param value  the text of the value, null when the value names nothing
     * @param module the name of the module that the value returns, null when
     *               it returns none
     */
    record NameBinding(String value, String module) {
    }

    /**
     * Records the values that the names of the files are bound to.
     *
     * @param bindings the values, by file and by name
     */
    void addNameBindings(Map<String, Map<String, List<NameBinding>>> bindings) {
        if (bindings != null) {
            this.nameBindings.putAll(bindings);
        }
    }

    /** The type of the project with the given qualified name. */
    TypeNode typeByFqn(String fqn) {
        return builder.typeByFqn(fqn);
    }

    /**
     * The class that the body of the member declares.
     *
     * <p>A class that a body declares is a type of the project, and the name
     * of it is a plain one: the body declares it under that name, and the
     * name stands for the class in that body and nowhere else.
     *
     * @param context the member the name stands in
     * @param simple  the name of the class
     * @return the class, or null when the body declares no class of that
     *         name
     */
    TypeNode localClassOf(MethodContext context, String simple) {
        if (context == null || context.method() == null || simple == null) {
            return null;
        }
        Map<String, Map<String, TypeNode>> byFile =
                localClasses.get(context.method().sourceFile());
        if (byFile == null) {
            return null;
        }
        Map<String, TypeNode> byHolder = byFile.get(holderPath(context));
        return byHolder == null ? null : byHolder.get(simple);
    }

    /**
     * The class that a body that holds the member declares under a plain
     * name.
     *
     * <p>The body of a member of a class closes over the names that the
     * bodies that hold it bind: the class that the body of "run" declares
     * is a name that the body of a method of that class reads. The
     * constructor of the class "DetectDelete" writes "DetectDelete.deleted
     * = False", and the name stands for the class that the body which holds
     * the class declares. The class of the project that carries the same
     * simple name is a different class.
     *
     * @param context the member the name stands in
     * @param simple  the name of the class
     * @return the class, or null when no body that holds the member
     *         declares a class of that name
     */
    TypeNode enclosingLocalClass(MethodContext context, String simple) {
        if (context == null || context.method() == null || simple == null
                || !isTypeName(simple)) {
            return null;
        }
        String file = context.method().sourceFile();
        String holder = holderPath(context);
        while (holder != null && holder.indexOf('.') > 0) {
            holder = holder.substring(0, holder.lastIndexOf('.'));
            TypeNode found = localClassIn(file, holder, simple);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    /**
     * The class that the body of a member declares under a plain name.
     *
     * <p>The classes of the bodies are held by the file they live in,
     * by the member that holds them and by their own name. The base
     * class of a class that a body declares is a name of that body,
     * and the body may declare the class itself.
     *
     * @param file   the file the body lives in
     * @param holder the path of the member that holds the body
     * @param simple the name of the class
     * @return the class, or null when the body declares no class of
     *         that name
     */
    TypeNode localClassIn(String file, String holder, String simple) {
        if (file == null || holder == null || simple == null) {
            return null;
        }
        Map<String, Map<String, TypeNode>> byFile = localClasses.get(file);
        if (byFile == null) {
            return null;
        }
        Map<String, TypeNode> byHolder = byFile.get(holder);
        return byHolder == null ? null : byHolder.get(simple);
    }

    /**
     * Whether the body of a member binds a name.
     *
     * <p>A body binds the names it uses: a parameter, a variable, a
     * class that it declares and a definition that it declares. Such a
     * name is a local variable of the body, and the model holds no
     * class for it.
     *
     * @param file   the file the body lives in
     * @param holder the path of the member that holds the body
     * @param name   the name
     * @return whether the body binds the name
     */
    boolean bindsName(String file, String holder, String name) {
        if (file == null || holder == null || name == null) {
            return false;
        }
        Map<String, Set<String>> byFile = bodyNames.get(file);
        if (byFile == null) {
            return false;
        }
        Set<String> byHolder = byFile.get(holder);
        return byHolder != null && byHolder.contains(name);
    }

    /**
     * The class that an import in the body of a member binds a name to.
     *
     * <p>A body may import a name: "from typing import Protocol" inside
     * the body of a member binds the name "Protocol" to the class
     * "Protocol" of the module "typing". A class that the body declares
     * may take that class as its base: "class P(Protocol): ...". The
     * module the class lives in binds no name of its own, and the base
     * class was a gap of the model.
     *
     * <p>The import names a module of the project, and the class is the
     * one that the module declares: "from ctypes import Structure"
     * binds the name "Structure" to the class "Structure" of the module
     * "ctypes". An import of a module outside the project binds the name
     * to something the model holds no class of, and the absence of the
     * base class from the model is not a gap in it.
     *
     * @param file   the file the body lives in
     * @param holder the path of the member that holds the body
     * @param name   the name of the base class as it was written
     * @param module the module the body lives in
     * @return the class, or null when the name names no class of the
     *         project
     */
    TypeNode bodyImportedType(String file, String holder, String name,
                              Module module) {
        if (file == null || holder == null || name == null || module == null) {
            return null;
        }
        Map<String, List<PythonFacts.Import>> byFile = bodyImports.get(file);
        if (byFile == null) {
            return null;
        }
        List<PythonFacts.Import> imports = byFile.get(holder);
        if (imports == null) {
            return null;
        }
        PythonFacts.Import imported = null;
        for (PythonFacts.Import candidate : imports) {
            if (candidate.names().contains(name)) {
                // The last import wins: the body may import the name
                // twice, and the second import binds it again.
                imported = later(imported, candidate);
            }
        }
        if (imported == null || imported.bindsModule()) {
            // The body binds the name to a module and not to a class.
            return null;
        }
        String path = pathOfImportedName(imported, module);
        if (path == null) {
            return null;
        }
        ModuleOwner owner = ownerOfPath(path, module);
        if (owner == null) {
            // The import names a module outside the project: the base class
            // is a class of that module, and its absence from the model is
            // not a gap in it.
            return null;
        }
        return classBoundByModule(owner.file(), sourceOf(imported, name),
                new LinkedHashSet<>());
    }

    /**
     * The path of the member within its module.
     *
     * <p>The path carries the name of the class that owns the member: the
     * member "helper" of the body of "run" of the class "Order" is the
     * member "Order.run.helper", and the class that the body declares is
     * held by it.
     *
     * @param context the member the name stands in
     * @return the path of the member
     */
    static String holderPath(MethodContext context) {
        if (context.callable() != null
                && context.callable().path() != null
                && !context.callable().path().isEmpty()) {
            // The extractor knows where the member stands in the
            // module: the name of the class that owns it comes first.
            return context.callable().path();
        }
        String name = context.method().simpleName();
        TypeNode owner = context.enclosingType();
        if (owner == null || name == null) {
            return name;
        }
        return owner.simpleName() + "." + name;
    }

    /**
     * Records the modules of the project.
     *
     * <p>A call may be made on a module: {@code Image.new(...)} calls the
     * function {@code new} of the module {@code Image}. The frontend has to
     * know which module a name stands for, and that is what the modules of
     * the project say.
     *
     * @param modules the modules of the project, by the file they live in
     */
    void addModules(Map<String, Module> modules) {
        modulesByFile.putAll(modules);
    }

    /**
     * Records the objects whose members a module hands on to itself.
     *
     * <p>A module may hand the members of an object on to its own namespace:
     * "globals().update((name, getattr(context._default_context, name)) for
     * name in __all__)" binds the name of every member of the context to the
     * module. The call of such a name reaches the member of the object.
     *
     * @param file      the file the module lives in
     * @param reexports the objects the module hands on
     */
    void addReexports(String file, List<PythonFacts.Reexport> reexports) {
        if (file == null || reexports == null || reexports.isEmpty()) {
            return;
        }
        List<String> sources = new ArrayList<>();
        for (PythonFacts.Reexport reexport : reexports) {
            if (reexport.source() != null && !reexport.source().isBlank()) {
                sources.add(reexport.source().trim());
            }
        }
        if (!sources.isEmpty()) {
            reexportsByFile.put(file, sources);
        }
    }

    /**
     * The classes that more than one class of their package carries.
     *
     * <p>Two modules of a package may declare classes of the same name, and
     * the name of the package does not tell them apart: the name of the
     * module does.
     *
     * @param types the qualified names of the classes that are not alone in
     *              their package
     */
    void addAmbiguousTypes(Set<String> types) {
        ambiguousTypes.addAll(types);
    }

    /**
     * The qualified name of a class of a package.
     *
     * <p>A class is named by the package it lives in. A class that is not
     * alone in its package carries the module it is declared in as well:
     * "PIL.Format" is the format of the plugin of the images of Blp and the
     * format of the plugin of the textures of Ftex, and the two are two
     * classes.
     *
     * @param pkg        the package the class lives in
     * @param name       the name of the class
     * @param modulePath the path of the module the class is declared in
     * @return the qualified name of the class, or null when the package is
     *         not known
     */
    String typeFqn(PackageNode pkg, String name, String modulePath) {
        if (pkg == null) {
            return null;
        }
        int dot = name == null ? -1 : name.indexOf('.');
        if (dot > 0) {
            // The class is declared inside another class: the name of the
            // class that declares it comes first, and the qualified name of
            // the class that declares it says which class it is.
            String holder = typeFqn(pkg, name.substring(0, dot), modulePath);
            if (holder == null) {
                return null;
            }
            return holder + "." + name.substring(dot + 1);
        }
        if (ambiguousTypes.contains(pkg.fqn() + "." + name)
                && modulePath != null && !modulePath.isBlank()) {
            return modulePath + "." + name;
        }
        return pkg.fqn() + "." + name;
    }

    // ---- the modules of the project ------------------------------------------

    /**
     * The module a call is made on.
     *
     * <p>The import that binds the name of the receiver says which module it
     * is: an import of a module binds a name of it, and an import of a
     * package binds the name of a module of the package or a name of it. The
     * modules of the project say whether that module is one of them.
     *
     * <p>A name that a local variable holds is not a module: it is an object
     * of the project, and the owner of the call is looked up among the types
     * of the project as before.
     *
     * @param receiver the name of the receiver, as it was written
     * @param context  the member the call stands in
     * @return the module, or null when the receiver names no module of the
     *         project
     */
    ModuleOwner resolveModuleOwner(String receiver, MethodContext context) {
        if (receiver == null || receiver.isBlank() || context == null
                || context.method() == null) {
            return null;
        }
        Module module = modulesByFile.get(context.method().sourceFile());
        if (module == null) {
            return null;
        }
        String head = receiver.split("\\.")[0];
        return moduleOwnerOf(receiver, module, context.variables(),
                importOf(context, head));
    }

    /**
     * The module that a receiver names, when the receiver is written in a
     * module of the project.
     *
     * <p>The import that binds the name of the receiver says which module
     * it is, and the modules of the project say whether that module is one
     * of them. A name that a local variable holds is not a module: it
     * holds an object, and the owner of the call is looked up among the
     * types of the project as before.
     *
     * @param receiver  the name of the receiver, as it was written
     * @param module    the module the receiver is written in
     * @param variables the local variables of the body, by name, null when
     *                  the receiver is written in the body of the module
     * @param local     the import the body of the member binds the name by,
     *                  null when the body binds it by no import
     * @return the module, or null when the receiver names no module of the
     *         project
     */
    ModuleOwner moduleOwnerOf(String receiver, Module module,
                              Map<String, PythonFacts.Var> variables,
                              PythonFacts.Import local) {
        if (receiver == null || receiver.isBlank() || module == null
                || module.files() == null) {
            return null;
        }
        String head = receiver.split("\\.")[0];
        if ("self".equals(head) || "cls".equals(head)) {
            return null;
        }
        if (variables != null && variables.containsKey(head)) {
            // The name is a local variable: it holds an object, and not a
            // module.
            return null;
        }
        PythonFacts.Import imported = local;
        if (imported == null) {
            imported = importOf(module.file(), head);
        }
        if (imported == null) {
            // The name is bound by no import of the module: it stands for
            // nothing the model holds.
            return null;
        }
        String path = pathOfReceiver(receiver, module, imported);
        if (path == null) {
            return null;
        }
        return ownerOfReceiver(path, receiver, module);
    }

    /**
     * The module that lives in a file.
     *
     * @param file the file the module lives in
     * @return the module, or null when the file holds none
     */
    Module moduleByFile(String file) {
        return file == null ? null : modulesByFile.get(file);
    }

    /**
     * The member that a call of a module reaches.
     *
     * <p>A call of the body of a module reaches a function of the module, a
     * function of the project that carries the same name, or a member of a
     * module of the project that the receiver names.
     *
     * @param file the file the call stands in
     * @param call the call
     * @return the member the call reaches, or null when it reaches none
     */
    BehaviouralNode calleeOfModule(String file, PythonFacts.Call call) {
        Module module = modulesByFile.get(file);
        if (module == null || call == null) {
            return null;
        }
        String owner = call.owner();
        if (owner == null || owner.isBlank()) {
            BehaviouralNode own = functionOfModule(file, call.name(), call.args());
            if (own != null) {
                return own;
            }
            return findMethod(null, call.name(), call.args());
        }
        ModuleOwner moduleOwner = moduleOwnerOf(owner, module, null, null);
        if (moduleOwner == null) {
            return null;
        }
        ModuleMember member = findModuleMember(moduleOwner, call.name(),
                call.args());
        return member.member();
    }

    /**
     * The function that a decorator of a class calls.
     *
     * <p>The decorator may be a function of the module that declares the
     * class, or a function of another module that the module imports by a
     * name. The name of the function is looked up the way a call without a
     * receiver is looked up: the function of the module comes first, then
     * the function that an import binds the name to, and last a function
     * of the project that carries the same name.
     *
     * @param module   the module the class lives in
     * @param name     the name of the function, as it was written
     * @param argCount the number of the arguments the call passes
     * @return the function, or null when the name stands for none
     */
    BehaviouralNode decoratorFunction(Module module, String name, int argCount) {
        if (module == null || name == null || name.isBlank()) {
            return null;
        }
        BehaviouralNode own = functionOfModule(module.file().path(), name, argCount);
        if (own != null) {
            return own;
        }
        ImportedMember imported = importedMember(
                new ModuleOwner(module.file().path(), null), name, argCount);
        if (imported.member() != null) {
            return imported.member();
        }
        return findMethod(null, name, argCount);
    }

    /**
     * The path of the module that a receiver names.
     *
     * <p>A relative import names a module of the package the module lives in,
     * and the path of the receiver is the path of that module. An import of a
     * name binds a name of a module: the path is then the path of the module
     * the name is taken from, with the name in front of it, unless the module
     * of a package binds the name to the module of that name.
     *
     * <p>The path is the path of the module alone: the rest of the receiver
     * names the members of the module, and the module is looked up by the
     * path the import gives it and not by the path of the whole receiver.
     * The path "sys.platform" names the module "sys" and the member
     * "platform" of it, and not the module "platform" of the project.
     *
     * @param receiver the name of the receiver, as it was written
     * @param module   the module the call stands in
     * @param imported the import that binds the name of the receiver
     * @return the path of the module, or null when it is not known
     */
    private String pathOfReceiver(String receiver,
                                  Module module,
                                  PythonFacts.Import imported) {
        String[] segments = receiver.split("\\.");
        String name = segments[0];
        // The import may bind the name to another name: "from email import
        // _header_value_parser as parser" binds the name "parser" to the
        // name "_header_value_parser" of the module "email". The name the
        // receiver stands for is the name the import gives it, and not the
        // name it was written with.
        String source = sourceOf(imported, name);
        String importedModule = imported.module() == null ? "" : imported.module();
        String path;
        if (imported.level() > 0) {
            // A relative import names a module of the package the module
            // lives in, or of one of the packages above it.
            String base = packagePath(module.context(), imported.level());
            if (base == null) {
                return null;
            }
            path = base;
            if (!importedModule.isEmpty()) {
                path = path.isEmpty() ? importedModule : path + "." + importedModule;
            }
            path = path.isEmpty() ? source : path + "." + source;
        } else if (importedModule.isEmpty()) {
            // "import shop": the name is the package itself.
            path = source;
        } else if (imported.bindsModule()) {
            // "import shop.models" binds the name "shop" to the package
            // "shop", and "import shop.models as shop_models" binds the
            // name "shop_models" to the module "shop.models".
            path = source.equals(name) || source.startsWith(name + ".")
                    ? name
                    : source;
        } else if (importedModule.equals(source)
                || importedModule.startsWith(source + ".")) {
            // "from shop.models import shop": the name is the module the
            // import names.
            path = source;
        } else {
            // "from shop.models import Order": the name is a name of the
            // module "shop.models". The module of a package may bind the
            // name to the module of that name, and then the name is the
            // module and not a name of it.
            path = boundByPackage(importedModule, source, module);
            if (path == null) {
                return null;
            }
        }
        return path;
    }

    /**
     * The module that a receiver names, and the class of it that the
     * receiver names as well.
     *
     * <p>The import that binds the name of the receiver says which module
     * the receiver names, and the rest of the receiver names the members of
     * that module: "shop.models.Order" names the class "Order" of the module
     * "shop.models", and the import that binds the name "shop" names the
     * package "shop".
     *
     * <p>The module is looked up by the path the import gives it. The
     * project may hold the module under the name it is installed under, and
     * the path of the import is then the end of the path of the module.
     *
     * @param modulePath the path of the module, as the import gives it
     * @param receiver   the name of the receiver, as it was written
     * @param module     the module the call stands in
     * @return the module and the class of it, or null when the receiver
     *         names none
     */
    private ModuleOwner ownerOfReceiver(String modulePath,
                                        String receiver,
                                        Module module) {
        String[] segments = receiver.split("\\.");
        String path = modulePath;
        String file = module.files().get(path);
        if (file == null) {
            String known = modulePathOfProject(path, module);
            if (known != null) {
                path = known;
                file = module.files().get(known);
            }
        }
        if (file == null) {
            // The path may name a class of a module: the import binds a
            // class, and the path is the module and the name of the class.
            ModuleOwner owner = ownerOfPath(path, module);
            if (owner == null || owner.type() == null) {
                return owner;
            }
            // The class is the head of the receiver when the import binds
            // the name to it: "Thing.LIMIT" names an attribute of the class
            // "Thing", and the member that follows the attribute belongs to
            // the attribute and not to the class.
            if (segments.length > 1
                    && owner.type().simpleName().equals(segments[0])) {
                return null;
            }
            return owner;
        }
        // The segments after the first may name a module of the project:
        // the import binds a package, and the receiver names a module of
        // it.
        int last = 1;
        for (int index = 1; index < segments.length; index++) {
            String extended = path + "." + segments[index];
            String extendedFile = module.files().get(extended);
            if (extendedFile == null) {
                break;
            }
            path = extended;
            file = extendedFile;
            last = index + 1;
        }
        if (last == segments.length) {
            return new ModuleOwner(file, null);
        }
        // What is left of the receiver names a class of the module.
        StringBuilder rest = new StringBuilder();
        for (int index = last; index < segments.length; index++) {
            if (rest.length() > 0) {
                rest.append('.');
            }
            rest.append(segments[index]);
        }
        String attribute = rest.toString();
        if (attribute.indexOf('.') >= 0) {
            return null;
        }
        TypeNode type = typeOfModule(file, attribute);
        return type == null ? null : new ModuleOwner(file, type);
    }

    /**
     * The path of what a package binds a name to.
     *
     * <p>The module of a package says what the package exports. "from .
     * import Image" exports the module "Image", and the name stands for the
     * module. "from .Image import Image" exports a name of the module, and
     * the name stands for that name.
     *
     * <p>A package that binds the name to nothing lets the module of that
     * name be imported, and the name stands for that module all the same.
     *
     * @param packagePath the path of the package
     * @param name        the name the package binds
     * @param module      the module the call stands in
     * @return the path of the module the name stands for, or null when it is
     *         not known
     */
    private String boundByPackage(String packagePath,
                                  String name,
                                  Module module) {
        String file = module.files().get(packagePath);
        if (file == null) {
            // The module the name comes from is not one of the project: the
            // name stands for nothing the model holds.
            return null;
        }
        if (!isPackageFile(file)) {
            // The name is a name of the module: "from shop.models import
            // Order" binds the class "Order" of the module "shop.models".
            return packagePath + "." + name;
        }
        Module pack = modulesByFile.get(file);
        if (pack == null) {
            return null;
        }
        for (PythonFacts.Import imported : pack.file().imports()) {
            if (!imported.names().contains(name)) {
                continue;
            }
            if (imported.level() > 0) {
                String importedModule = imported.module();
                if (importedModule == null || importedModule.isEmpty()) {
                    // "from . import Image": the name is the module.
                    return packagePath + "." + name;
                }
                // "from .Image import Image": the name is a name of the
                // module "Image".
                return packagePath + "." + importedModule + "." + name;
            }
            // An absolute import binds a name of another module, and what it
            // binds is not known here.
            return null;
        }
        for (PythonFacts.Global global : pack.file().globals()) {
            if (global.name().equals(name)) {
                // The package binds the name to a value, and the frontend
                // cannot tell what it is.
                return null;
            }
        }
        // The package binds the name to nothing: the module of that name is
        // imported, and the name stands for that module.
        return packagePath + "." + name;
    }

    /**
     * The module that a path names.
     *
     * <p>The longest part of the path that names a module of the project is
     * the module the path names. What is left of the path names a class of
     * it.
     *
     * @param path   the path of the module, or of a class of a module
     * @param module the module the call stands in
     * @return the module, or null when the path names none
     */
    private ModuleOwner ownerOfPath(String path, Module module) {
        String found = null;
        String file = null;
        StringBuilder prefix = new StringBuilder();
        for (String segment : path.split("\\.")) {
            if (prefix.length() > 0) {
                prefix.append('.');
            }
            prefix.append(segment);
            String candidate = fileOfModulePath(prefix.toString(), module);
            if (candidate != null) {
                found = prefix.toString();
                file = candidate;
            }
        }
        if (found == null) {
            return null;
        }
        String rest = path.substring(found.length());
        if (rest.isEmpty()) {
            return new ModuleOwner(file, null);
        }
        // What is left of the path names a class of the module.
        String attribute = rest.substring(1);
        if (attribute.indexOf('.') >= 0) {
            return null;
        }
        TypeNode type = typeOfModule(file, attribute);
        return type == null ? null : new ModuleOwner(file, type);
    }

    /**
     * The file of the module that a path names.
     *
     * <p>The path of a module is relative to the root the project was found
     * under, and an import may name the module by the name it is installed
     * under: the import "from pip._internal.network.session import
     * CacheControlAdapter" names the module "_internal.network.session" of a
     * project whose root is the package "pip" itself. The frontend has to
     * find the module of the project in both cases, or the same code is
     * analysed differently in the two scopes.
     *
     * @param path   the path of the module, as the import names it
     * @param module the module the name stands in
     * @return the file the module lives in, or null when the project holds
     *         no module of that path
     */
    private String fileOfModulePath(String path, Module module) {
        String file = module.files().get(path);
        if (file != null) {
            return file;
        }
        String known = modulePathOfProject(path, module);
        return known == null ? null : module.files().get(known);
    }

    /** Whether a file is the module of a package. */
    private static boolean isPackageFile(String file) {
        return "__init__".equals(fileNameOf(file));
    }

    /**
     * The class of a module that has a name.
     *
     * @param file the file the module lives in
     * @param name the name of the class
     * @return the class, or null when the module holds none of that name
     */
    TypeNode typeOfModule(String file, String name) {
        for (TypeNode candidate : typesBySimpleName.getOrDefault(name, List.of())) {
            if (file.equals(candidate.sourceFile())) {
                return candidate;
            }
        }
        return null;
    }

    /**
     * The class of the project that a call of the module builds.
     *
     * <p>A call builds an object of a class: "DefaultCookiePolicy()" builds
     * an object of the class "DefaultCookiePolicy". A call of a function
     * builds no object of the project: "help = _('text')" calls the function
     * "gettext" of another module under the name "_", and the project may
     * hold a class of that simple name that the call does not build.
     *
     * <p>The module reaches a class by a name that it declares itself, or by
     * a name that an import binds to a class of another module of the
     * project. A name that the module reaches in no other way names no class
     * of it: the class of another module that carries the same simple name
     * is a different class.
     *
     * @param name   the name of the call, as it was written
     * @param module the module that declares the call
     * @return the class, or null when the call builds no object of the project
     */
    TypeNode resolveBuiltClass(String name, Module module) {
        if (name == null || name.isBlank() || module == null) {
            return null;
        }
        PythonFacts.Import imported = importOf(module.file(), name);
        if (imported == null) {
            // No import binds the name: the module reaches the class only
            // when it declares it itself.
            return typeOfModule(module.file().path(), name);
        }
        return classOfImport(name, imported, module);
    }

    /**
     * The class that an import binds a name to.
     *
     * <p>An import binds a name to a class of another module of the
     * project: {@code from shop.models import Order} binds the name
     * "Order" to the class "Order" of the module "shop.models". The import
     * may bind the name to another name of that class, as
     * {@code from .policy import DefaultCookiePolicy as Policy} does, and
     * the class behind the name is the one the call builds.
     *
     * <p>The module the name comes from may be a package that hands the
     * name on: {@code from .live_collector import LiveStatsCollector}
     * binds the name to the class that the package
     * "profiling.sampling.live_collector" takes from its own module
     * "profiling.sampling.live_collector.collector". The class behind the
     * name is the class of that module, and not a class of another module
     * that carries the same simple name. The package may also declare the
     * class itself, and then the class behind the name is that class.
     *
     * @param name     the name the import binds
     * @param imported the import that binds the name
     * @param module   the module the import stands in
     * @return the class, or null when the import binds no class of the
     *         project
     */
    private TypeNode classOfImport(String name,
                                    PythonFacts.Import imported,
                                    Module module) {
        if (imported == null || module == null) {
            return null;
        }
        // The module the name comes from: "from .live_collector import
        // LiveStatsCollector" names the module "pkg.live_collector".
        String path = pathOfImportedModule(imported, module);
        if (path == null) {
            // The import names no module of the project: the name stands
            // for something the model does not hold, and the model holds
            // no class of that name.
            return null;
        }
        String file = fileOfModule(path, module);
        if (file == null) {
            // The module the name comes from is outside the project.
            return null;
        }
        String source = sourceOf(imported, name);
        // The module declares the class itself.
        TypeNode declared = typeOfModule(file, source);
        if (declared != null) {
            return declared;
        }
        if (!isPackageFile(file)) {
            // The module holds no class of that name, and it is no package
            // that hands the name on.
            return null;
        }
        // The module is a package: it may hand the name on to a module of
        // its own, and the class behind the name is the class of that
        // module.
        String handed = handedByPackage(path, source, module);
        if (handed == null) {
            return null;
        }
        ModuleOwner owner = ownerOfPath(handed, module);
        return owner == null ? null : owner.type();
    }

    /**
     * The path of the class that a package hands a name on to.
     *
     * <p>A package may take a class from a module of its own and hand the
     * name on: the package {@code pkg.live_collector} takes the class
     * {@code LiveStatsCollector} from its module
     * {@code pkg.live_collector.collector}, and the name stands for that
     * class. The path of the class is the path of the module that declares
     * it and the name of the class.
     *
     * @param packagePath the path of the package
     * @param name        the name the package binds
     * @param module      the module the name stands in
     * @return the path of the class, or null when the package hands the
     *         name to no class of the project
     */
    private String handedByPackage(String packagePath,
                                   String name,
                                   Module module) {
        String file = module.files().get(packagePath);
        if (file == null) {
            return null;
        }
        Module pack = modulesByFile.get(file);
        if (pack == null) {
            return null;
        }
        for (PythonFacts.Import imported : pack.file().imports()) {
            if (!imported.names().contains(name)
                    && !imported.sources().contains(name)) {
                continue;
            }
            String importedModule = imported.module();
            if (imported.level() > 0) {
                if (importedModule == null || importedModule.isEmpty()) {
                    // "from . import Image": the name is a module of the
                    // package, and a call of a module builds no object.
                    return null;
                }
                String base = packagePath(pack.context(), imported.level());
                if (base == null) {
                    return null;
                }
                return base.isEmpty()
                        ? importedModule + "." + name
                        : base + "." + importedModule + "." + name;
            }
            if (importedModule == null || importedModule.isEmpty()) {
                return null;
            }
            // An absolute import: the name comes from another module of the
            // project, and the class behind it is the class of that module.
            return importedModule + "." + sourceOf(imported, name);
        }
        for (PythonFacts.Global global : pack.file().globals()) {
            if (global.name().equals(name)) {
                // The package binds the name to a value of its own, and the
                // frontend cannot tell what it is.
                return null;
            }
        }
        return null;
    }

    /**
     * The class that a call of a module builds.
     *
     * <p>A call builds an object of a class: {@code Order()} builds an
     * object of the class {@code Order}. The class is a class of the
     * project only when the module reaches it: the module declares it
     * itself, an import of the module binds the name to it, a global of the
     * module names it, or a star import of the module hands it on.
     *
     * <p>The body of the member reaches a class as well: an import in the
     * body of the method binds the name there, and the class it names is
     * the one the call builds.
     *
     * <p>A name that neither the module nor the body reaches a class by
     * stands for something else - a local variable of the body, as
     * {@code _} does in a method that binds it to a helper of its own - and
     * the class of another module that carries the same simple name is a
     * different class. The model does not hold the class the name means,
     * and the absence of its members is no gap in the model.
     *
     * @param name    the name of the call, as it was written
     * @param context the member the call stands in
     * @return the class, or null when the call builds no object of the
     *         project
     */
    private TypeNode reachedClass(String name, MethodContext context) {
        if (name == null || name.isBlank()) {
            return null;
        }
        // A class that the body of the member declares is a type of the
        // project, and the name of it is a plain one: the body declares it
        // under that name, and the name stands for the class in that body.
        TypeNode declared = localClassOf(context, name);
        if (declared != null) {
            return declared;
        }
        if (name.indexOf('.') >= 0) {
            // The name carries a module in front of it: "models.Order(...)"
            // names the class of the module the name says, and the module
            // that writes the name says which module that is.
            return resolveTypeName(name, context);
        }
        Module module = moduleOf(context);
        if (module == null) {
            return null;
        }
        // The body of the member may import the class itself: "from .ansi
        // import AnsiDecoder" binds the name in the body of the method,
        // and the class the import names is the one the call builds.
        PythonFacts.Import local = importOf(context, name);
        if (local != null) {
            return classOfImport(name, local, module);
        }
        // The module declares the class itself, or an import binds the name
        // to a class of another module of the project.
        TypeNode reached = resolveBuiltClass(name, module);
        if (reached != null) {
            return reached;
        }
        // The module binds the name to a value: the value is what the name
        // stands for, and the model holds a type for it only when the value
        // names a class of the project.
        ModuleBinding binding = moduleBinding(name, context);
        if (binding.bound()) {
            // A name that the module binds to a partial of the standard
            // library names no class of the project: the partial is an
            // object of the library, and the call of it is the call of
            // the function that it wraps.
            if (partialOf(module, name) != null) {
                return null;
            }
            return binding.type();
        }
        // The name may come from a star import: the module hands on every
        // name of the module it names.
        for (PythonFacts.Import imported : starImports(module)) {
            String path = pathOfImportedModule(imported, module);
            String file = path == null ? null : fileOfModule(path, module);
            if (file == null) {
                continue;
            }
            TypeNode type = typeOfModule(file, name);
            if (type != null) {
                return type;
            }
        }
        return null;
    }

    /**
     * Whether the module that lives in the file binds the name by an import.
     *
     * <p>The module level of Python binds a name by an assignment and by an
     * import. The model holds the assignments - the global variables of the
     * package - and the classes of the module, but not the bindings that the
     * imports make: an import binds a name to a module, to a class, to a name
     * of the standard library, or to a compiled extension, and the model
     * holds none of them as a member of the module.
     *
     * @param file the file the module lives in
     * @param name the name the module may bind
     * @return whether the module binds the name by an import
     */
    boolean bindsByImport(String file, String name) {
        if (file == null || name == null || name.isBlank()) {
            return false;
        }
        Module module = modulesByFile.get(file);
        if (module == null) {
            return false;
        }
        if (bindsName(module.file(), name)) {
            return true;
        }
        // A star import binds every name of the module it names, and the
        // model holds no member of that module for the name: the read
        // reaches what the import binds, and its absence from the model is
        // not a gap in it.
        return !starImports(module).isEmpty();
    }

    /**
     * The global variable of a module that has a name.
     *
     * <p>The global variables of the modules are the fields of their
     * package, and the file they live in tells which module they belong to:
     * two modules of a package may hold a global variable of the same name.
     *
     * @param file the file the module lives in
     * @param name the name of the variable
     * @return the variable, or null when the module holds none of that name
     */
    StructuralNode globalOfModule(String file, String name) {
        if (file == null || name == null || name.isBlank()) {
            return null;
        }
        for (StructuralNode global : builder.fields().values()) {
            if (file.equals(global.sourceFile()) && name.equals(global.simpleName())) {
                return global;
            }
        }
        return null;
    }

    /**
     * The function of a module that has a name.
     *
     * <p>A function of a module belongs to no class, and the file it lives in
     * tells which module it belongs to: two modules may hold a function of
     * the same name, and the call site says which one it means.
     *
     * @param file     the file the module lives in
     * @param name     the name of the function
     * @param argCount the number of arguments at the call site, or -1 when
     *                 the call site does not say
     * @return the function, or null when the module holds none of that name
     */
    BehaviouralNode functionOfModule(String file, String name, int argCount) {
        List<BehaviouralNode> candidates = new ArrayList<>();
        for (BehaviouralNode candidate : methodsBySimpleName.getOrDefault(name, List.of())) {
            if (candidate.owner() == null && file.equals(candidate.sourceFile())) {
                candidates.add(candidate);
            }
        }
        return pickByArity(candidates, argCount);
    }

    /**
     * Whether the name stands for a member of a module and not for a global
     * variable of another module.
     *
     * <p>A module may bind a name to a global variable of its own, to a
     * class of its own or to a function of its own. The name then stands
     * for what the module binds, and not for the global variable of
     * another module that carries the same name. A wrong edge is worse
     * than no edge.
     *
     * <p>An import binds a name to a member of another module: a class or a
     * function of it, or a module of the project. The read of a name that
     * stands for a class or a function reaches that member, and the read of
     * a name that stands for a module reaches that module. Only a global
     * variable is the global state of the module that holds it, and a read
     * of it is a reach into that state - the dependency the criterion of
     * the global data access is about.
     *
     * @param file the file the module lives in
     * @param name the name the module may bind
     * @return whether the name stands for a member and not for a global
     *         variable of another module
     */
    boolean bindsNameOfModule(String file, String name) {
        if (file == null || name == null || name.isBlank()) {
            return false;
        }
        if (globalOfModule(file, name) != null
                || typeOfModule(file, name) != null
                || functionOfModule(file, name, -1) != null) {
            return true;
        }
        return standsForMember(file, name);
    }

    /**
     * Whether the name that an import binds stands for a member of another
     * module and not for a global variable of it.
     *
     * <p>An import binds a name to what the module it names holds: a class,
     * a function or a global variable of it, or a module of the project. A
     * global variable is the global state of that module, and the read of
     * it reaches that state. A class, a function and a module are members
     * of it, and the read of the name reaches the member and not a global
     * variable of another module that carries the same name.
     *
     * @param file the file the module lives in
     * @param name the name the import may bind
     * @return whether the name stands for a member and not for a global
     *         variable of another module
     */
    private boolean standsForMember(String file, String name) {
        Module module = modulesByFile.get(file);
        if (module == null) {
            return false;
        }
        PythonFacts.Import imported = importOf(module.file(), name);
        if (imported == null) {
            return false;
        }
        String path = pathOfImportedModule(imported, module);
        if (path == null) {
            // The import names no module: the name stands for something
            // outside of the project, and not for a global variable of it.
            return true;
        }
        ModuleOwner source = ownerOfPath(path, module);
        if (source == null) {
            // The module the import names is outside of the project.
            return true;
        }
        if (imported.bindsModule()) {
            // "import a.b" binds the name of the module it names.
            return true;
        }
        // The import may bind the name under another name: "from ._queues
        // import create as create_queue" binds the name "create_queue" to
        // the member "create" of the module it names.
        String bound = sourceOf(imported, name);
        ModuleMember member = findModuleMember(source, bound, -1);
        if (member.member() != null || member.type() != null) {
            // The name stands for a function or a class of another module.
            return true;
        }
        if (member.value()) {
            // The name stands for a global variable of another module: the
            // read of it reaches the global state of that module.
            return false;
        }
        // The module the import names holds no member of that name: the
        // name stands for a module of the project - "from email import
        // header" binds the name "header" to the module "email/header.py" -
        // or for nothing that the model holds.
        ModuleOwner held = ownerOfPath(path + "." + bound, module);
        return held != null && held.type() == null;
    }

    /**
     * The constructor of a class.
     *
     * <p>A class that declares no constructor of its own is built by the
     * constructor the language gives it, and the model holds no member for
     * that one.
     *
     * @param type the class
     * @return the constructor, or null when the class declares none
     */
    BehaviouralNode constructorOf(TypeNode type) {
        if (type == null) {
            return null;
        }
        for (BehaviouralNode member : type.members()) {
            if (member.isConstructor()) {
                return member;
            }
        }
        return null;
    }

    /**
     * The member that a call on a module names.
     *
     * <p>The receiver of the call is a module of the project: the member is a
     * function of it, or a class of it that the call builds. The receiver may
     * be a class of the module as well: the call is then made on the class,
     * and it builds it when the member carries the name of the class.
     *
     * @param owner    the module the call is made on
     * @param name     the name of the member
     * @param argCount the number of arguments at the call site, or -1 when
     *                 the call site does not say
     * @return the member, and the class the call builds when there is no
     *         member to point at
     */
    /**
     * Whether a member of the project carries the name.
     *
     * <p>A name that a member carries is not the name of a class that the
     * call builds: the name of a class is the name of its constructor in the
     * language, and the model holds the constructor under the name
     * "__init__".
     *
     * @param name the name of the member
     * @return whether a member of the project carries the name
     */
    boolean hasMemberNamed(String name) {
        return name != null && !methodsBySimpleName.getOrDefault(name, List.of()).isEmpty();
    }

    /**
     * Records that a type has an ancestor the model does not hold.
     *
     * <p>A class that derives from a class of the standard library, or of a
     * package outside the project, has an ancestor that no model holds: the
     * members of that ancestor are not part of the model, and their absence
     * from it is not a gap in it.
     *
     * @param type the class
     */
    void markUnheldAncestor(TypeNode type) {
        if (type != null) {
            unheldAncestors.add(type.fqn());
        }
    }

    /**
     * Whether a type has an ancestor the model does not hold.
     *
     * <p>The ancestors of a class are the ones it names and the ones they
     * name: a class that derives from a class that derives from a class of
     * the standard library has one too.
     *
     * @param type the class
     * @return whether the class has such an ancestor
     */
    boolean hasUnheldAncestor(TypeNode type) {
        if (type == null) {
            return false;
        }
        if (unheldAncestors.contains(type.fqn())) {
            return true;
        }
        for (TypeNode superType : builder.superTypesOf(type)) {
            if (hasUnheldAncestor(superType)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Whether a class that derives from the given type has an ancestor the
     * model does not hold.
     *
     * <p>A class may be a mixin: the classes that derive from it name
     * another base class as well, and the members the mixin reads on the
     * receiver are the ones of that base class. The base class is one the
     * model does not hold, so the model does not miss the members of it.
     *
     * <p>The ancestors of a class are the ones it names and the ones they
     * name, so a class that derives from a class that derives from a class
     * of the standard library has one too.
     *
     * @param type the class
     * @return whether such a class derives from it
     */
    boolean hasUnheldAncestorInSubtype(TypeNode type) {
        for (TypeNode subtype : subtypesOf(type)) {
            if (hasUnheldAncestor(subtype)) {
                return true;
            }
        }
        return false;
    }

    /**
     * The class that a call without a receiver builds.
     *
     * <p>A call without a receiver reaches the module level: the name is a
     * function of the module, or a class of the project that the call builds,
     * as "Order(...)" is. The name of a class is the name of its constructor
     * in the language, and the model holds the constructor.
     *
     * <p>The class is the one the module declares, or the one it imports:
     * the scope of the language says that the name stands for the class
     * all the same.
     *
     * @param name    the name of the call
     * @param context the member the call stands in
     * @return the class, or null when the name names none
     */
    TypeNode builtClass(String name, MethodContext context) {
        if (name == null || context == null || context.method() == null) {
            return null;
        }
        if (context.variables().containsKey(name)) {
            // The name is a local variable: it holds an object, and not a
            // class - unless the body declares a class of that name, and
            // the name stands for the class.
            return localClassOf(context, name);
        }
        Module module = modulesByFile.get(context.method().sourceFile());
        if (module == null) {
            return null;
        }
        for (PythonFacts.ClassDef definition : module.file().classes()) {
            if (!definition.name().equals(name)) {
                continue;
            }
            PackageNode pkg = module.context();
            TypeNode type = pkg == null
                    ? null
                    : builder.typeByFqn(typeFqn(pkg, name, module.path()));
            if (type != null) {
                return type;
            }
        }
        PythonFacts.Import imported = importOf(module.file(), name);
        if (imported == null) {
            return null;
        }
        String path = pathOfReceiver(name, module, imported);
        if (path == null) {
            return null;
        }
        ModuleOwner owner = ownerOfPath(path, module);
        return owner == null ? null : owner.type();
    }

    ModuleMember findModuleMember(ModuleOwner owner, String name, int argCount) {
        if (owner == null || name == null) {
            return new ModuleMember(null, null, false);
        }
        if (owner.type() != null) {
            // The receiver is a class of the module: the call is made on the
            // class, and it builds it when the member carries the name of
            // the class.
            if (owner.type().simpleName().equals(name)) {
                return new ModuleMember(constructorOf(owner.type()), owner.type(), false);
            }
            return new ModuleMember(findMethod(owner.type(), name, argCount), null, false);
        }
        // The receiver is the module itself: the member is a function of it,
        // or a class of it that the call builds.
        BehaviouralNode function = functionOfModule(owner.file(), name, argCount);
        if (function != null) {
            return new ModuleMember(function, null, false);
        }
        TypeNode type = typeOfModule(owner.file(), name);
        if (type != null) {
            return new ModuleMember(constructorOf(type), type, false);
        }
        // The module may bind the name to another name of a class of it:
        // "Pen = Turtle" makes "Pen" another name of the class "Turtle",
        // and the call on it builds that class.
        TypeNode aliased = aliasedType(owner, name);
        if (aliased != null) {
            return new ModuleMember(constructorOf(aliased), aliased, false);
        }
        // The module may bind the name to a value that holds a callable:
        // "no_deps = partial(...)" binds a name to a value, and the call
        // on it is a call of the project all the same.
        return new ModuleMember(null, null, bindsValue(owner.file(), name));
    }

    /**
     * The class that a name of a module stands for when the module binds it
     * to another name of a class of itself.
     *
     * <p>A module may bind a name to a class of itself: {@code Pen = Turtle}
     * makes {@code Pen} another name of the class {@code Turtle}. The name
     * stands for the class, and the frontend has to follow the name to find
     * it: a class that derives from the alias derives from the class behind
     * it, and a call on it builds that class.
     *
     * @param owner the module that binds the name
     * @param name  the name of the member
     * @return the class the name stands for, or null when the name stands
     *         for no class of the project
     */
    private TypeNode aliasedType(ModuleOwner owner, String name) {
        Module module = modulesByFile.get(owner.file());
        if (module == null) {
            return null;
        }
        return resolveAlias(name, module.context(), owner.file(),
                new LinkedHashSet<>());
    }

    /**
     * The member that a module re-exports.
     *
     * <p>A module may hand the members of an object on to its own namespace:
     * "globals().update((name, getattr(context._default_context, name)) for
     * name in __all__)" binds the name of every member of the context to the
     * module. The call of such a name reaches the member of the object.
     *
     * @param owner    the module the call is made on
     * @param name     the name of the call
     * @param argCount the number of the arguments the call passes
     * @return the member the name stands for
     */
    ModuleMember findReexportedMember(ModuleOwner owner, String name, int argCount) {
        Module module = owner == null ? null : modulesByFile.get(owner.file());
        if (module == null || name == null) {
            return new ModuleMember(null, null, false);
        }
        for (String source : reexportsByFile.getOrDefault(owner.file(), List.of())) {
            TypeNode type = typeOfReexportSource(module, source);
            if (type == null) {
                continue;
            }
            BehaviouralNode member = findMethod(type, name, argCount);
            if (member != null) {
                return new ModuleMember(member, null, false);
            }
            // The member may be an attribute of the object that holds a
            // class: "Process = Process" in the class of the context gives
            // the module the class, and the call of the name builds an
            // object of it.
            TypeNode held = fieldType(type, name);
            if (held != null) {
                return new ModuleMember(null, held, false);
            }
        }
        return new ModuleMember(null, null, false);
    }

    /**
     * The type of the object that a module re-exports.
     *
     * <p>The source is the expression that names the object, as it was
     * written: "context._default_context" names the default context of the
     * module "context". The name in front of it is a module of the project
     * that the module imports, and the name behind it is a global of that
     * module.
     *
     * @param module the module that re-exports the object
     * @param source the expression that names the object
     * @return the type of the object, or null when it is not known
     */
    private TypeNode typeOfReexportSource(Module module, String source) {
        int dot = source.indexOf('.');
        if (dot <= 0 || dot == source.length() - 1) {
            return null;
        }
        String qualifier = source.substring(0, dot).trim();
        String attribute = source.substring(dot + 1).trim();
        ModuleOwner owner = moduleOfQualifier(qualifier, module);
        if (owner == null || owner.type() != null) {
            return null;
        }
        Module holder = modulesByFile.get(owner.file());
        if (holder == null) {
            return null;
        }
        TypeNode type = typeOfModule(owner.file(), attribute);
        if (type != null) {
            return type;
        }
        if (!bindsValue(owner.file(), attribute)) {
            return null;
        }
        return resolveAlias(attribute, holder.context(), owner.file(),
                new LinkedHashSet<>());
    }

    /**
     * The module that the name in front of a re-export names.
     *
     * @param qualifier the name in front of the object
     * @param module    the module that re-exports the object
     * @return the module the name stands for, or null when it stands for none
     */
    private ModuleOwner moduleOfQualifier(String qualifier, Module module) {
        ModuleOwner source = ownerOfPath(qualifier, module);
        if (source != null) {
            return source;
        }
        // The name may name a module that the import that binds it names:
        // "from . import context" binds the name "context" to the module
        // "multiprocessing.context" of the package.
        Qualifier bound = qualifierOf(qualifier, module);
        if (bound.binding() != Binding.PROJECT) {
            return null;
        }
        return ownerOfPath(bound.path(), module);
    }

    /**
     * What the name that a module binds by an import stands for.
     *
     * @param member  the member the name stands for, null when it stands
     *                for none
     * @param type    the class the name stands for, null when it stands for
     *                no class
     * @param foreign whether the name stands for something outside the
     *                project
     * @param value   whether the name stands for a value of the project, and
     *                the model holds it as a global of the module it comes
     *                from
     */
    record ImportedMember(BehaviouralNode member, TypeNode type, boolean foreign,
                          boolean value) {
    }

    /**
     * The member that a module of the project binds by an import.
     *
     * <p>A module may bind a name by an import: "from .wait import
     * wait_for_read" binds the name "wait_for_read" to the function that
     * the module "wait" declares. The module the import names may be a
     * module of the project, and the call reaches the member that module
     * declares. An import of a module outside the project binds the name to
     * something the model holds no member of, and its absence from the
     * model is not a gap in it.
     *
     * @param owner    the module the call is made on
     * @param name     the name of the call
     * @param argCount the number of the arguments the call passes
     * @return what the name stands for
     */
    ImportedMember importedMember(ModuleOwner owner, String name, int argCount) {
        return importedMember(owner, name, argCount, new LinkedHashSet<>());
    }

    /**
     * What the name that a module binds by an import stands for.
     *
     * @param owner    the module the call is made on
     * @param name     the name of the call
     * @param argCount the number of the arguments the call passes
     * @param visiting the names that are already on the way
     * @return what the name stands for
     */
    private ImportedMember importedMember(ModuleOwner owner, String name,
                                           int argCount, Set<String> visiting) {
        if (owner == null || owner.file() == null || name == null) {
            return new ImportedMember(null, null, false, false);
        }
        Module module = modulesByFile.get(owner.file());
        if (module == null) {
            return new ImportedMember(null, null, false, false);
        }
        PythonFacts.Import imported = importOf(module.file(), name);
        if (imported == null) {
            // The module may bind the name by a star import: "from posix
            // import *" binds every name of the module it names.
            ImportedMember starred = starredMember(module, name, argCount,
                    visiting);
            if (starred != null) {
                return starred;
            }
            // The module binds the name by no import: the name is no member
            // of the project.
            return new ImportedMember(null, null, false, false);
        }
        String path = pathOfImportedModule(imported, module);
        if (path == null) {
            return new ImportedMember(null, null, false, false);
        }
        ModuleOwner source = ownerOfPath(path, module);
        if (source == null) {
            // The import names a module that the project does not hold.
            return new ImportedMember(null, null, true, false);
        }
        // The import may bind the name under another name: "from ._queues
        // import create as create_queue" binds the name "create_queue" to
        // the member "create" of the module it names, and the member is
        // looked up under the name it is bound to.
        String bound = imported.bindsModule() ? name : sourceOf(imported, name);
        ModuleMember member = findModuleMember(source, bound, argCount);
        if (member.member() != null || member.type() != null || member.value()) {
            // The module the import names holds the name: the call reaches
            // the member it declares.
            return new ImportedMember(member.member(), member.type(), false, member.value());
        }
        // The module hands the name on: the module "host" imports the name
        // "Base" from the module "native", and that module imports it from
        // another one. The name stands for what the module that holds it
        // says it stands for.
        if (source.type() != null
                || !visiting.add(module.file().path() + "." + name)) {
            // The name stands for itself: two modules that hand the name
            // to each other say nothing about a member.
            return new ImportedMember(null, null, false, false);
        }
        return importedMember(source, bound, argCount, visiting);
    }

    /**
     * What the name that a star import binds stands for.
     *
     * <p>A star import binds every name of the module it names: "from posix
     * import *" binds every name of the module "posix". The module the
     * import names may be a module of the project, and the call then
     * reaches the member that module declares - "asyncio.current_task"
     * reaches the function of the module "asyncio.tasks" that the star
     * import of the package binds. An import of a module outside the
     * project binds the name to something the model holds no member of,
     * and its absence from the model is not a gap in it.
     *
     * @param module   the module that holds the import
     * @param name     the name of the call
     * @param argCount the number of the arguments the call passes
     * @return what the name stands for, or null when the module binds the
     *         name by no star import
     */
    private ImportedMember starredMember(Module module, String name, int argCount) {
        return starredMember(module, name, argCount, new LinkedHashSet<>());
    }

    /**
     * What the name that a star import binds stands for.
     *
     * <p>A star import binds every name of the module it names, and the
     * module it names may hand the name on itself: "from sqlite3.dbapi2
     * import *" binds every name of the module "sqlite3.dbapi2", and that
     * module binds them by a star import of its own. The name stands for
     * what the import at the end of the chain binds.
     *
     * @param module   the module that holds the import
     * @param name     the name of the call
     * @param argCount the number of the arguments the call passes
     * @param visiting the modules that are already on the way
     * @return what the name stands for, or null when the module binds the
     *         name by no star import
     */
    private ImportedMember starredMember(Module module, String name,
                                          int argCount, Set<String> visiting) {
        boolean foreign = false;
        for (PythonFacts.Import star : starImports(module)) {
            String path = pathOfImportedModule(star, module);
            ModuleOwner source = path == null ? null : ownerOfPath(path, module);
            if (source == null) {
                // The import names a module that the project does not hold:
                // the name may stand for something outside the project.
                foreign = true;
                continue;
            }
            ModuleMember member = findModuleMember(source, name, argCount);
            if (member.member() != null || member.type() != null || member.value()) {
                // The module the import names holds the name: the call
                // reaches the member it declares.
                return new ImportedMember(member.member(), member.type(), false, member.value());
            }
            // The module hands the name on: it binds the name by an import
            // of its own, and the name stands for what that import binds.
            // "from .sub import *" binds every name of the module "sub", and
            // the module "sub" may bind the name by an import of its own.
            if (source.type() == null) {
                String key = "star:" + source.file() + "." + name;
                if (visiting.add(key)) {
                    ImportedMember handed = importedMember(source, name,
                            argCount, visiting);
                    if (handed != null
                            && (handed.member() != null
                                    || handed.type() != null
                                    || handed.value() || handed.foreign())) {
                        return handed;
                    }
                }
            }
            // The module hands the name on: it binds the name by a star
            // import of its own, and the name stands for what that import
            // binds.
            Module handed = modulesByFile.get(source.file());
            if (handed != null && visiting.add(handed.path())) {
                ImportedMember on = starredMember(handed, name, argCount, visiting);
                if (on != null) {
                    return on;
                }
            }
        }
        if (foreign) {
            // No module of the project holds the name, and an import of a
            // module outside the project may: the name stands for
            // something outside the project.
            return new ImportedMember(null, null, true, false);
        }
        // The name may be bound by another import.
        return null;
    }

    /**
     * The imports that bind every name of the module they name.
     *
     * @param module the module that holds the imports
     * @return the imports, empty when the module holds none of that kind
     */
    private List<PythonFacts.Import> starImports(Module module) {
        List<PythonFacts.Import> stars = new ArrayList<>();
        if (module == null || module.file() == null) {
            return stars;
        }
        for (PythonFacts.Import imported : module.file().imports()) {
            if (imported.names() != null && imported.names().contains("*")) {
                stars.add(imported);
            }
        }
        return stars;
    }

    /**
     * Whether a module binds a name to a value.
     *
     * <p>A module may bind a name to a value, and the value may hold a
     * callable: "no_deps = partial(...)" binds a name to a value that is
     * called like a function. The model holds the value, so the name is
     * not missing from it.
     *
     * @param file the file the module lives in
     * @param name the name of the value
     * @return whether the module binds the name to a value
     */
    private boolean bindsValue(String file, String name) {
        Module module = modulesByFile.get(file);
        if (module == null) {
            return false;
        }
        Set<String> names = globalsByFile.get(file);
        if (names == null) {
            names = new LinkedHashSet<>();
            for (PythonFacts.Global global : module.file().globals()) {
                names.add(global.name());
            }
            globalsByFile.put(file, names);
        }
        return names.contains(name);
    }

    /**
     * Whether a module binds a name to a value of its own.
     *
     * <p>A module may bind a name to a value that it computes at run time:
     * {@code BaseListProxy = MakeProxyType("BaseListProxy", (...))} binds the
     * name to a class that the model holds no name for. A base class of that
     * name is not a class of the project, and its absence from the model is
     * not a gap in it.
     *
     * @param module the module that may bind the name
     * @param name   the name the module may bind
     * @return whether the module binds the name to a value
     */
    boolean bindsValueOfModule(Module module, String name) {
        if (module == null || name == null) {
            return false;
        }
        return bindsValue(module.file().path(), name);
    }

    /** Records the type of an attribute of a class. */
    void setFieldType(TypeNode owner, String fieldName, TypeNode type) {
        if (owner == null || fieldName == null || type == null) {
            return;
        }
        fieldTypes.computeIfAbsent(owner.fqn(), k -> new LinkedHashMap<>())
                .put(fieldName, type);
    }

    /**
     * Records that the type of an attribute is the one the constructor
     * builds.
     *
     * <p>The constructor builds an object of the project for a parameter
     * and gives it to an attribute: "if policy is None: policy =
     * DefaultCookiePolicy()" gives the attribute "_policy" the class
     * "DefaultCookiePolicy". The caller may hand another object to the
     * constructor, and the member that the object has may be a member of
     * that other object.
     *
     * @param owner      the class that holds the attribute
     * @param fieldName  the name of the attribute
     * @param type       the type the constructor builds
     */
    void setBuiltFieldType(TypeNode owner, String fieldName, TypeNode type) {
        if (owner == null || fieldName == null || type == null) {
            return;
        }
        builtFieldTypes.computeIfAbsent(owner.fqn(), k -> new LinkedHashMap<>())
                .put(fieldName, type);
    }

    /**
     * Whether the type of an attribute is the one the constructor builds.
     *
     * @param owner     the class that holds the attribute
     * @param fieldName the name of the attribute
     * @return whether the constructor builds the object the attribute holds
     */
    boolean isBuiltField(TypeNode owner, String fieldName) {
        if (owner == null || fieldName == null) {
            return false;
        }
        Map<String, TypeNode> fields = builtFieldTypes.get(owner.fqn());
        return fields != null && fields.containsKey(fieldName);
    }

    /** The type of an attribute of a class, inherited attributes included. */
    TypeNode fieldType(TypeNode type, String fieldName) {
        TypeNode found = rawFieldType(type, fieldName);
        if (found != null && isDescriptor(found)) {
            // The attribute holds a descriptor, and the value of the
            // attribute is whatever the "__get__" of the descriptor returns:
            // "pattern = _TemplatePattern" makes the attribute hold the
            // pattern that the descriptor compiles, and not the descriptor.
            // The model holds no type for that value.
            return null;
        }
        return found;
    }

    /** The type an attribute of a class was declared with. */
    private TypeNode rawFieldType(TypeNode type, String fieldName) {
        if (type == null || fieldName == null) {
            return null;
        }
        TypeNode found = fieldTypes.getOrDefault(type.fqn(), Map.of()).get(fieldName);
        if (found != null) {
            return found;
        }
        for (TypeNode superType : builder.superTypesOf(type)) {
            found = fieldTypes.getOrDefault(superType.fqn(), Map.of()).get(fieldName);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    /**
     * Whether a class is a descriptor.
     *
     * <p>A class that declares "__get__" is a descriptor: the value of an
     * attribute that holds a descriptor is whatever the "__get__" of the
     * descriptor returns, and the model holds no type for that value.
     *
     * @param type the class that may be a descriptor
     * @return whether the class, or one of its bases, declares "__get__"
     */
    boolean isDescriptor(TypeNode type) {
        if (type == null) {
            return false;
        }
        Boolean known = descriptorTypes.get(type.fqn());
        if (known != null) {
            return known;
        }
        boolean descriptor = hasMember(type, "__get__");
        descriptorTypes.put(type.fqn(), descriptor);
        return descriptor;
    }

    /**
     * Records that an attribute of a class holds an object of the standard
     * library, as a list.
     *
     * @param owner     the class that holds the attribute
     * @param fieldName the name of the attribute
     * @param builtin   the name of the builtin type the attribute holds
     * @param element   the type of the objects the container holds, null
     *                 when the attribute does not say
     */
    void setBuiltinFieldType(TypeNode owner, String fieldName, String builtin, TypeNode element) {
        if (owner == null || fieldName == null || builtin == null) {
            return;
        }
        builtinFieldTypes.computeIfAbsent(owner.fqn(), k -> new LinkedHashMap<>())
                .put(fieldName, new Container(builtin, element));
    }

    /** The builtin type of an attribute of a class, inherited ones included. */
    Container builtinFieldType(TypeNode type, String fieldName) {
        if (type == null || fieldName == null) {
            return null;
        }
        Container found = builtinFieldTypes.getOrDefault(type.fqn(), Map.of()).get(fieldName);
        if (found != null) {
            return found;
        }
        for (TypeNode superType : builder.superTypesOf(type)) {
            found = builtinFieldTypes.getOrDefault(superType.fqn(), Map.of()).get(fieldName);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    /**
     * The name of a builtin type, when the name is one.
     *
     * <p>The types of the standard library are not part of the model of a
     * project. A name that is one of them says that the object belongs to
     * the standard library rather than to the project.
     */
    static String builtinName(String spelling) {
        if (spelling == null) {
            return null;
        }
        String name = spelling.trim();
        return BUILTIN_TYPES.contains(name) || BUILTIN_CONTAINERS.contains(name)
                ? name : null;
    }

    /**
     * Whether the name is a name of the language itself.
     *
     * <p>The builtins of Python are written into the interpreter: there is
     * no Python source for {@code repr} or {@code dict}. A body that reads
     * such a name reads the builtin of the language and not the global
     * variable of another module.
     *
     * @param name the name, as it was written
     * @return whether the name belongs to the language
     */
    boolean isBuiltinName(String name) {
        if (name == null) {
            return false;
        }
        String trimmed = name.trim();
        return BUILTIN_TYPES.contains(trimmed) || BUILTIN_NAMES.contains(trimmed);
    }

    /**
     * Whether a base class belongs to Python itself.
     *
     * <p>Every class of Python derives from {@code object}, and a class may
     * derive from a type of the language: the exceptions of the language are
     * the common case, and Python 3.15 has no Python source for them at all.
     * Such a base class is not part of the model of a project, and the
     * frontend knows it before it looks: it is neither counted nor recorded
     * as a gap.
     *
     * <p>The name is the builtin of the language only when the module does
     * not bind it itself: a module that imports the name or declares a class
     * of that name means that name, and not the builtin.
     *
     * @param name the name of the base class as it was written
     * @param file the module that writes the base class
     * @return whether the name is one of Python itself
     */
    static boolean isBuiltinBase(String name, PythonFacts.SourceFile file) {
        if (name == null) {
            return false;
        }
        String trimmed = baseName(name);
        if (trimmed == null || !isTypeName(trimmed)) {
            return false;
        }
        if (!"object".equals(trimmed) && !BUILTIN_TYPES.contains(trimmed)) {
            return false;
        }
        if (file != null) {
            for (PythonFacts.ClassDef definition : file.classes()) {
                if (trimmed.equals(definition.name())) {
                    return false;
                }
            }
            for (PythonFacts.Import imported : file.imports()) {
                if (imported.names().contains(trimmed)) {
                    return false;
                }
            }
        }
        return true;
    }

    /**
     * The class of the language a base class names, when it names one.
     *
     * <p>A base class may name a class of the language directly, as
     * {@code Exception} does, or through a name that the module binds to
     * one: {@code UnpackValueError = ValueError} binds the name to the
     * exception of the language, and a class that derives from the alias
     * derives from it. The class of the language is not part of the model,
     * and the frontend knows it before it looks.
     *
     * @param base   the name of the base class as it was written
     * @param module the module that writes the base class
     * @return the name of the class of the language, or null when the base
     *         class names none
     */
    String builtinBase(String base, Module module) {
        if (base == null || module == null || module.file() == null) {
            return null;
        }
        return builtinBase(base, module, new LinkedHashSet<>());
    }

    /**
     * The class of the language a base class names, when it names one.
     *
     * @param base     the name of the base class as it was written
     * @param module   the module that writes the base class
     * @param visiting the names that are already on the way
     * @return the name of the class of the language, or null when the base
     *         class names none
     */
    private String builtinBase(String base, Module module,
                               Set<String> visiting) {
        String plain = baseName(base);
        if (plain == null || !isTypeName(plain)) {
            return null;
        }
        if (isBuiltinBase(plain, module.file())) {
            return plain;
        }
        if (!visiting.add(plain)) {
            // The name stands for itself: two names that stand for each
            // other say nothing about a class.
            return null;
        }
        for (String target : aliasTargets(plain, module.context(), module)) {
            String builtin = builtinBase(target, module, visiting);
            if (builtin != null) {
                return builtin;
            }
        }
        return null;
    }

    /**
     * The name of the function a base class expression calls.
     *
     * <p>A base class may be built by a call: {@code namedtuple("Row", "a
     * b")} is the class that the call returns, and {@code type(X)} is the
     * metaclass of the class X.
     *
     * @param expression the base class as it was written
     * @return the name of the callee, or null when the base class is not a
     *         call
     */
    static String callCallee(String expression) {
        if (expression == null) {
            return null;
        }
        String value = expression.trim();
        int open = value.indexOf('(');
        if (open <= 0 || !value.endsWith(")") || !balanced(value)) {
            return null;
        }
        String callee = value.substring(0, open).trim();
        if (!callee.matches("[A-Za-z_][A-Za-z0-9_]*(\\.[A-Za-z_][A-Za-z0-9_]*)*")) {
            return null;
        }
        return callee;
    }

    /**
     * The argument a base class expression passes to the call.
     *
     * @param expression the base class as it was written
     * @return the text of the argument, or null when the base class is not
     *         a call
     */
    static String callArgument(String expression) {
        if (expression == null) {
            return null;
        }
        String value = expression.trim();
        int open = value.indexOf('(');
        if (open <= 0 || !value.endsWith(")") || !balanced(value)) {
            return null;
        }
        return value.substring(open + 1, value.length() - 1).trim();
    }

    /**
     * Whether the parentheses of the text match.
     *
     * @param value the text
     * @return whether the text opens and closes every parenthesis it opens
     */
    private static boolean balanced(String value) {
        int depth = 0;
        boolean quoted = false;
        char quote = 0;
        for (int index = 0; index < value.length(); index++) {
            char current = value.charAt(index);
            if (quoted) {
                if (current == quote) {
                    quoted = false;
                }
                continue;
            }
            if (current == '\'' || current == '"') {
                quoted = true;
                quote = current;
                continue;
            }
            if (current == '(') {
                depth++;
            } else if (current == ')') {
                depth--;
                if (depth < 0) {
                    return false;
                }
            }
        }
        return depth == 0;
    }

    /**
     * Whether a base class comes from another module.
     *
     * <p>Python has no resolver that names the types of the libraries, so
     * the import statement is the evidence that a name comes from another
     * module. A module outside the project is not part of the model, and the
     * absence of the base class is not a gap in it.
     *
     * <p>The name of the base class may carry the module it comes from, as
     * {@code abc.ABC} does. The import of that module says which module it
     * is: a module of the project is a module the model holds, and a base
     * class of it that the model does not hold is a gap in it.
     *
     * <p>The name may also stand for another name of the module, as
     * {@code Base = MutableMapping} does. A class that derives from such a
     * name derives from a type of another module all the same.
     *
     * @param name   the name of the base class as it was written
     * @param module the module that writes the base class
     * @return whether the base class comes from another module
     */
    boolean isImportedBase(String name, Module module) {
        return isImportedBase(name, module, new LinkedHashSet<>());
    }

    /**
     * Whether a base class comes from another module.
     *
     * @param name     the name of the base class as it was written
     * @param module   the module that writes the base class
     * @param visiting the names that are already on the way
     * @return whether the base class comes from another module
     */
    private boolean isImportedBase(String name, Module module,
                                   Set<String> visiting) {
        if (name == null || module == null || module.file() == null) {
            return false;
        }
        String callee = callCallee(name);
        if (callee != null) {
            // The base class is built by a call: the class it names is the
            // one the call returns, and the callee says where that class
            // comes from.
            return isForeignCallee(callee, callArgument(name), module);
        }
        String plain = baseName(name);
        if (plain == null || !isTypeName(plain)) {
            // The name is not the name of a type: it is an expression, as
            // "type(typing.Protocol)" is, and it says nothing about a type.
            return false;
        }
        int dot = plain.lastIndexOf('.');
        if (dot >= 0) {
            // The name carries the module it comes from: "abc.ABC" is the
            // "ABC" of the module "abc". The import of the module says
            // which module it is, and the module says which package of the
            // project the class comes from: a module of the project is a
            // module the model holds, and a base class of it that the
            // model does not hold is a gap in it.
            Qualifier bound = qualifierOf(plain.substring(0, dot), module);
            if (bound.path() == null) {
                // The name names no module: it is a name that nothing
                // binds, or a name of a module that holds no module under
                // it.
                return false;
            }
            if (packageOfModule(bound.path(), module.modules()) == null) {
                // The module is outside the project: the base class is a
                // class of that module, and its absence from the model is
                // not a gap in it.
                return true;
            }
            // The module may hand on the class of another module: the
            // module "ctypes" holds the class "Structure" of the module
            // "_ctypes", and the name "ctypes.Structure" names that
            // class. A class of a module outside the project is no class
            // of the project, and its absence from the model is not a gap
            // in it.
            ModuleOwner source = ownerOfPath(bound.path(), module);
            if (source != null && source.type() == null) {
                ImportedMember member = importedMember(source,
                        plain.substring(dot + 1), -1);
                if (member.foreign()) {
                    return true;
                }
            }
            return false;
        }
        if (bindsName(module.file(), plain)) {
            return true;
        }
        // The module may bind the name by a star import: "from os import
        // *" binds every name of the module "os", and the base class is a
        // class of that module. A module outside the project is no class
        // of the project, and the absence of the base class is not a gap
        // in it.
        ImportedMember starred = starredMember(module, plain, -1);
        if (starred != null && starred.foreign()) {
            return true;
        }
        // The name may stand for another name of the module: "Base =
        // MutableMapping" binds a name of the module to a type of the
        // standard library.
        if (!visiting.add(plain)) {
            // The name stands for itself: two names that stand for each
            // other say nothing about a type, so the walk ends here.
            return false;
        }
        for (String target : aliasTargets(plain, module.context(), module)) {
            if (isImportedBase(target, module, visiting)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Whether a call builds a class that is not one of the project.
     *
     * <p>A base class may be built by a call: "namedtuple(\"Row\", \"a
     * b\")" is the class that the call returns, and "type(X)" is the
     * metaclass of the class X. The callee says where the class comes
     * from: a callee of another module builds a class of that module, and
     * the metaclass of a class of another module is a class of another
     * module as well.
     *
     * @param callee   the name of the callee
     * @param argument the argument of the call
     * @param module   the module that writes the base class
     * @return whether the class the call builds is not one of the project
     */
    private boolean isForeignCallee(String callee, String argument,
                                    Module module) {
        int dot = callee.lastIndexOf('.');
        if (dot >= 0) {
            // The name carries the module it comes from: "typing.NamedTuple"
            // is a name of the module "typing".
            Qualifier bound = qualifierOf(callee.substring(0, dot), module);
            if (bound.path() == null) {
                // The name names no module: it is a name that nothing
                // binds.
                return false;
            }
            return packageOfModule(bound.path(), module.modules()) == null;
        }
        if ("type".equals(callee) && isBuiltinBase(callee, module.file())) {
            // "type(X)" is the metaclass of the class X, and the metaclass
            // of a class of another module is a class of another module.
            return isForeignClassName(argument, module);
        }
        // The callee is a name of another module: "from collections import
        // namedtuple" binds the name to the module of the standard
        // library, and the class it builds is a class of that module.
        return bindsForeignName(module.file(), callee, module);
    }

    /**
     * Whether a name names a class that is not one of the project.
     *
     * <p>A name may carry the module it comes from, as "typing.Protocol"
     * does, and the module says whether it is a module of the project. A
     * plain name is a name of the standard library when the module imports
     * it from there, and a name of the language is a name of the language
     * all the same.
     *
     * @param name   the name of the class as it was written
     * @param module the module that writes the name
     * @return whether the name names a class that is not one of the project
     */
    private boolean isForeignClassName(String name, Module module) {
        if (name == null || module == null || module.file() == null) {
            return false;
        }
        String plain = baseName(name);
        if (plain == null || !isTypeName(plain)) {
            return false;
        }
        int dot = plain.lastIndexOf('.');
        if (dot >= 0) {
            Qualifier bound = qualifierOf(plain.substring(0, dot), module);
            if (bound.path() == null) {
                return false;
            }
            return packageOfModule(bound.path(), module.modules()) == null;
        }
        if (isBuiltinBase(plain, module.file())) {
            // A class of the language: "int" is a class of the standard
            // library.
            return true;
        }
        return bindsForeignName(module.file(), plain, module);
    }

    /** Whether the module binds the name by an import. */
    private static boolean bindsName(PythonFacts.SourceFile file, String name) {
        for (PythonFacts.Import imported : file.imports()) {
            if (imported.names().contains(name)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Whether the module binds the name to something outside the project.
     *
     * <p>An import binds a name to a module, and the module it names says
     * whether it is part of the project: {@code from io import BytesIO}
     * binds the name to a class of the standard library, and a class of the
     * project that carries the same simple name is a different class.
     *
     * @param file  the file that holds the import
     * @param name  the name the import binds
     * @param module the module that holds the import
     * @return whether the name stands for something outside the project
     */
    private boolean bindsForeignName(String name, MethodContext context) {
        Module module = moduleOf(context);
        if (module == null) {
            return false;
        }
        if (context.callable() != null) {
            for (PythonFacts.Import imported : context.callable().imports()) {
                if (imported.names().contains(name)) {
                    return !namesProjectModule(imported, module);
                }
            }
        }
        return bindsForeignName(module.file(), name, module);
    }

    private boolean bindsForeignName(PythonFacts.SourceFile file, String name,
                                     Module module) {
        // The import that binds the name says what the name stands for: an
        // import of a module outside the project binds the name to it, and
        // the name is not the class of the project that carries the same
        // simple name. A star import binds every name of the module it
        // names, and the source does not write them down, but it binds only
        // the names that no other import binds.
        PythonFacts.Import direct = importOf(file, name);
        if (direct != null) {
            return !namesProjectModule(direct, module);
        }
        for (PythonFacts.Import imported : file.imports()) {
            if (imported.names().contains("*")) {
                return !namesProjectModule(imported, module);
            }
        }
        return false;
    }

    /**
     * The module that a name of a module stands for.
     *
     * <p>A module may bind a name to a module of the project: "ET =
     * import_fresh_module('xml.etree.ElementTree')" binds the name "ET" to
     * the module "xml.etree.ElementTree", and the name "ET.Element" names
     * the class "Element" of that module. The value that a name is bound to
     * may be the name of another one, and the frontend follows the names
     * until it reaches a value that names a module.
     *
     * @param name     the name, as it was written
     * @param module   the module that binds the name
     * @param visiting the names that are already on the way
     * @return the path of the module, or null when the name stands for no
     *         module of the project
     */
    private String moduleOfName(String name, Module module, Set<String> visiting) {
        if (name == null || name.isBlank() || module == null
                || module.file() == null || !visiting.add(name)) {
            // The name stands for itself: two names that stand for each
            // other say nothing about a module.
            return null;
        }
        for (NameBinding binding : bindingsOf(name, module)) {
            if (binding.module() != null && !binding.module().isBlank()) {
                String path = modulePathOfProject(binding.module(), module);
                if (path != null) {
                    // The name stands for the module that the value returns.
                    return path;
                }
                continue;
            }
            String value = binding.value();
            if (value == null || value.isBlank()) {
                continue;
            }
            if (isPlainName(value)) {
                // The name stands for the module that the name of the value
                // stands for.
                String path = moduleOfName(value, module, visiting);
                if (path != null) {
                    return path;
                }
                continue;
            }
            if (isTypeName(value)) {
                // The name stands for a module of the project that the name
                // of the value names: "collections.abc" is the module
                // "collections.abc".
                String path = modulePathOfProject(value, module);
                if (path != null) {
                    return path;
                }
            }
        }
        return null;
    }

    /**
     * The values that a name of a module is bound to.
     *
     * <p>A module binds a name in more places than its own body: a global
     * of the module is a name the module binds, and a body that declares a
     * name global binds it all the same.
     *
     * @param name   the name, as it was written
     * @param module the module that binds the name
     * @return the values the name is bound to
     */
    private List<NameBinding> bindingsOf(String name, Module module) {
        List<NameBinding> out = new ArrayList<>();
        for (PythonFacts.Global global : module.file().globals()) {
            if (global.name().equals(name)) {
                out.add(new NameBinding(global.value(), global.module()));
            }
        }
        Map<String, List<NameBinding>> byName =
                nameBindings.get(module.file().path());
        if (byName != null) {
            List<NameBinding> found = byName.get(name);
            if (found != null) {
                out.addAll(found);
            }
        }
        return out;
    }

    /** Whether a name is the name of one thing and not of a path. */
    private static boolean isPlainName(String name) {
        return name != null && name.matches("[A-Za-z_][A-Za-z0-9_]*");
    }

    /**
     * The module that a qualifier names.
     *
     * <p>The import that binds the name in front of the qualified name says
     * which module it is: an import of a module binds the name of the
     * module, and an import of a name binds a name of a module. The name of
     * a module is not a module: "from .compat import httplib" binds the
     * name "httplib", and the module that holds the name says what the name
     * stands for - a module of the project, a module of the standard
     * library, or a class of the project.
     *
     * <p>A name that no import binds stands for nothing the model holds,
     * and a name that stands for something outside the project names no
     * class of it: a class of the project that carries the same simple
     * name is a different class.
     *
     * @param qualifier the name in front of the class, as it was written
     * @param module    the module that writes the base class
     * @return the module the qualifier names
     */
    private Qualifier qualifierOf(String qualifier, Module module) {
        if (qualifier == null || qualifier.isBlank() || module == null
                || module.file() == null) {
            return new Qualifier(null, Binding.NONE);
        }
        String[] segments = qualifier.split("\\.");
        if (segments.length == 0 || segments[0].isEmpty()) {
            // The qualifier is nothing but dots: it names no module.
            return new Qualifier(null, Binding.NONE);
        }
        String name = segments[0];
        Set<String> visiting = new LinkedHashSet<>();
        PythonFacts.Import imported = importOfAny(module.file(), name);
        Qualifier bound;
        if (imported == null) {
            // The name is bound by no import of the module: it may stand for
            // a module that the module binds it to, as "ET =
            // import_fresh_module('xml.etree.ElementTree')" binds the name
            // "ET" to a module of the project.
            String path = moduleOfName(name, module, visiting);
            bound = path == null
                    ? new Qualifier(null, Binding.NONE)
                    : new Qualifier(path, Binding.PROJECT);
        } else {
            bound = bindingOfImportedName(name, module, imported,
                    visiting);
        }
        for (int index = 1; index < segments.length; index++) {
            if (bound.binding() != Binding.PROJECT) {
                // The name stands for something else, and what is left of
                // the qualifier says nothing about a module of the
                // project.
                return bound;
            }
            // What is left of the qualifier names a module of the module
            // the name stands for.
            bound = bindingOfModuleName(bound.path(), segments[index], module,
                    visiting);
        }
        return bound;
    }

    /**
     * What the name that an import binds stands for.
     *
     * <p>An import of a module binds the name of the module, and an import
     * of a name binds a name of a module. The name of a module is a module,
     * and the name of a name is not: the module that holds the name says
     * what it stands for.
     *
     * @param name     the name the import binds
     * @param module   the module that holds the import
     * @param imported the import
     * @param visiting the names that are already on the way
     * @return what the name stands for
     */
    private Qualifier bindingOfImportedName(String name,
                                             Module module,
                                             PythonFacts.Import imported,
                                             Set<String> visiting) {
        String importedModule = imported.module() == null ? "" : imported.module();
        String source = sourceOf(imported, name);
        if (imported.level() > 0) {
            // A relative import names a module of the package the file
            // lives in, or of one of the packages above it.
            String base = packagePath(module.context(), imported.level());
            if (base == null) {
                return new Qualifier(null, Binding.NONE);
            }
            if (importedModule.isEmpty()) {
                // "from . import name": the name is a name of the package.
                return bindingOfPackageName(base, source, module, visiting);
            }
            // "from .mod import name": the name is a name of the module.
            return bindingOfModuleName(moduleOfPackageName(base, importedModule),
                    source, module, visiting);
        }
        if (imported.bindsModule()) {
            if (source.equals(name)) {
                // "import name": the name is the module.
                return moduleQualifier(name, module);
            }
            if (source.startsWith(name + ".")) {
                // "import a.b": the name is the package "a".
                return moduleQualifier(name, module);
            }
            // "import a.b as name": the name is the module "a.b".
            return moduleQualifier(source, module);
        }
        if (importedModule.isEmpty()) {
            // The import binds names of no module: they stand for nothing.
            return new Qualifier(null, Binding.NONE);
        }
        // "from a import name": the name is a name of the module "a".
        return bindingOfModuleName(importedModule, source, module, visiting);
    }

    /**
     * What the name of a module stands for.
     *
     * <p>The name of a module is a class, a value, or the name of something
     * the module binds by an import. A module of the project says what it
     * binds the name to, and a module outside the project binds it to
     * something the model does not hold.
     *
     * @param modulePath the path of the module that holds the name
     * @param name       the name
     * @param module     the module that writes the name
     * @param visiting   the names that are already on the way
     * @return what the name stands for
     */
    private Qualifier bindingOfModuleName(String modulePath,
                                           String name,
                                           Module module,
                                           Set<String> visiting) {
        String known = modulePathOfProject(modulePath, module);
        if (known == null) {
            // The module is not one of the project: the name comes from
            // outside the project.
            return new Qualifier(modulePath, Binding.FOREIGN);
        }
        String file = module.files().get(known);
        if (file == null) {
            return new Qualifier(modulePath, Binding.FOREIGN);
        }
        if (isPackageFile(file)) {
            return bindingOfPackageName(known, name, module, visiting);
        }
        Module holder = modulesByFile.get(file);
        if (holder == null) {
            return new Qualifier(modulePath, Binding.FOREIGN);
        }
        PythonFacts.Import imported = importOfAny(holder.file(), name);
        if (imported == null) {
            // The name is a class or a value of the module: it is not a
            // module.
            return new Qualifier(modulePath, Binding.FOREIGN);
        }
        if (!visiting.add(modulePath + "." + name)) {
            // The name stands for itself: two names that stand for each
            // other say nothing about a module.
            return new Qualifier(modulePath, Binding.FOREIGN);
        }
        return bindingOfImportedName(name, holder, imported, visiting);
    }

    /**
     * What the name of a package stands for.
     *
     * <p>The package may bind the name to a module of its own, and then the
     * name is that module. A package that binds the name to nothing lets
     * the module of that name be imported, and the name stands for that
     * module all the same.
     *
     * @param packagePath the path of the package
     * @param name        the name
     * @param module      the module that writes the name
     * @param visiting    the names that are already on the way
     * @return what the name stands for
     */
    private Qualifier bindingOfPackageName(String packagePath,
                                            String name,
                                            Module module,
                                            Set<String> visiting) {
        Module pack = modulesByFile.get(
                module.files().get(packagePath.isEmpty()
                        ? PythonFrontend.ROOT_PACKAGE
                        : packagePath));
        if (pack == null) {
            return new Qualifier(moduleOfPackageName(packagePath, name),
                    Binding.FOREIGN);
        }
        for (PythonFacts.Import imported : pack.file().imports()) {
            if (!imported.names().contains(name)
                    && !imported.sources().contains(name)) {
                continue;
            }
            if (imported.level() > 0) {
                String importedModule = imported.module() == null
                        ? ""
                        : imported.module();
                if (importedModule.isEmpty()) {
                    // "from . import name": the name is the module of that
                    // name.
                    return moduleQualifier(moduleOfPackageName(packagePath, name),
                            module);
                }
                // "from .mod import name": the name is a name of that
                // module.
                return bindingOfModuleName(
                        moduleOfPackageName(packagePath, importedModule),
                        name, module, visiting);
            }
            // An absolute import binds a name of another module: the
            // name stands for a name of that module, and the module the
            // import names says whether it is one of the project.
            String source = imported.module() == null
                    ? "" : imported.module();
            if (source.isEmpty()) {
                return new Qualifier(moduleOfPackageName(packagePath, name),
                        Binding.FOREIGN);
            }
            return moduleQualifier(source, module);
        }
        for (PythonFacts.Global global : pack.file().globals()) {
            if (!global.name().equals(name)) {
                continue;
            }
            // The package binds the name to a value. The value may be the
            // name of a module of the project - "abc = _collections_abc"
            // makes the name "abc" the module "_collections_abc" - and the
            // name then stands for that module.
            String target = aliasTarget(global.value());
            if (target != null && target.indexOf('.') < 0) {
                Qualifier bound = moduleQualifier(target, module);
                if (bound.binding() == Binding.PROJECT) {
                    return bound;
                }
            }
            // The package binds the name to a value, and the frontend
            // cannot tell what it is.
            return new Qualifier(moduleOfPackageName(packagePath, name),
                    Binding.FOREIGN);
        }
        // The package binds the name to nothing: the module of that name is
        // imported, and the name stands for that module.
        return moduleQualifier(moduleOfPackageName(packagePath, name), module);
    }

    /**
     * The path of the module of a package that holds a name.
     *
     * <p>The path of a module is relative to the root the project was found
     * under, and the modules of the root package carry no name of the root
     * in front of them.
     *
     * @param packagePath the path of the package
     * @param name        the name of the module
     * @return the path of the module
     */
    private static String moduleOfPackageName(String packagePath, String name) {
        return packagePath == null || packagePath.isEmpty()
                ? name
                : packagePath + "." + name;
    }

    /**
     * The module of a path, when the project holds it.
     *
     * @param path   the path of the module
     * @param module the module that writes the name
     * @return what the path stands for
     */
    private Qualifier moduleQualifier(String path, Module module) {
        String known = modulePathOfProject(path, module);
        if (known != null) {
            return new Qualifier(known, Binding.PROJECT);
        }
        return new Qualifier(path, Binding.FOREIGN);
    }

    /**
     * The path of the module of the project that an import names.
     *
     * <p>The path of a module is relative to the root the project was
     * found under, and an import may name the module by the name it is
     * installed under: the import "from rich.console import Console" names
     * the module "_vendor.rich.console" of a project that vendors the
     * package "rich", and the import "from pip._vendor.requests import
     * Session" names the module "_vendor.requests" of a project whose root
     * is the package "pip". The longest path of the project that the path
     * of the import ends with is the module it names.
     *
     * @param path   the path of the module, as the import names it
     * @param module the module the name stands in
     * @return the path of the module of the project, or null when the
     *         project holds none
     */
    private String modulePathOfProject(String path, Module module) {
        if (path == null || path.isEmpty() || module == null
                || module.modules() == null) {
            return null;
        }
        // A path of one segment names a module of the root of the project,
        // and a module of the project that carries the same name in a
        // package of its own is a different module.
        boolean nested = path.indexOf('.') >= 0;
        String best = null;
        for (String known : module.modules().keySet()) {
            if (path.equals(known) || path.endsWith("." + known)) {
                // The path is the path of the module, or the path of the
                // module with the name of the root of the project in front
                // of it.
                if (best == null || known.length() > best.length()) {
                    best = known;
                }
                continue;
            }
            if (nested && known.endsWith("." + path)) {
                // The module of the project is named by the name it is
                // installed under.
                if (best == null || known.length() > best.length()) {
                    best = known;
                }
            }
        }
        return best;
    }

    /**
     * Whether the class is declared in the module of that path.
     *
     * <p>A package may hold several classes that carry the same name, and
     * the module that declares the class is then the one that tells them
     * apart. A class that a module does not declare is a class of another
     * module of the same package, and it is a different class.
     *
     * @param modulePath the path of the module
     * @param type       the class
     * @param module     the module that writes the name
     * @return whether the module declares the class
     */
    private boolean declaredIn(String modulePath, TypeNode type, Module module) {
        if (modulePath == null || type == null || module.files() == null) {
            return false;
        }
        String file = module.files().get(modulePath);
        if (file == null) {
            file = fileOfModule(modulePath, module);
        }
        return file != null && file.equals(type.sourceFile());
    }

    /** What the name in front of a qualified name stands for. */
    private enum Binding {
        /** The name names a module of the project. */
        PROJECT,
        /** The name stands for something outside the project. */
        FOREIGN,
        /** The name stands for nothing the model holds. */
        NONE
    }

    /**
     * The module that a qualifier names.
     *
     * @param path    the path of the module, null when the name names none
     * @param binding what the name stands for
     */
    private record Qualifier(String path, Binding binding) {
    }

    /**
     * The import that binds the name, in the member the name stands in.
     *
     * <p>An import inside the body of a member binds a name in that body,
     * and the name stands for what the import binds: "from . import Image"
     * binds the name "Image" to the module of the package that carries that
     * name. The import of the module is the one that holds the name when
     * the body holds no import of it.
     *
     * @param context the member the name stands in
     * @param name    the name, as it was written
     * @return the import, or null when the name is bound to no import
     */
    private static PythonFacts.Import importOf(MethodContext context, String name) {
        if (context == null || context.callable() == null) {
            return null;
        }
        PythonFacts.Import found = null;
        for (PythonFacts.Import imported : context.callable().imports()) {
            if (imported.names().contains(name)) {
                found = later(found, imported);
            }
        }
        return found;
    }

    /**
     * The import that binds a name, when two of them bind it.
     *
     * <p>The last import wins: "from _thread import _local as local" binds
     * the name "local", and the "from _threading_local import local" that
     * follows binds it again. An import in the arm of an "except" clause
     * is a fallback: it binds the name only when the import before it
     * failed, and it does not take the name away from it.
     *
     * @param found    the import that was found before
     * @param imported the import that was found now
     * @return the import that binds the name
     */
    private static PythonFacts.Import later(PythonFacts.Import found,
                                            PythonFacts.Import imported) {
        if (found == null
                || found.fallback() == imported.fallback()
                || found.fallback()) {
            return imported;
        }
        return found;
    }

    /**
     * The import that binds the name, when the module has one.
     *
     * <p>A module may bind the same name by two imports, and the last one
     * wins: "from _thread import _local as local" binds the name "local",
     * and the "from _threading_local import local" that follows binds it
     * again - to the class of the module "_threading_local" and not to the
     * one of the module "_thread".
     *
     * @param file the file that holds the imports
     * @param name the name, as it was written
     * @return the import, or null when the module binds the name by no
     *         import
     */
    private static PythonFacts.Import importOf(PythonFacts.SourceFile file, String name) {
        PythonFacts.Import found = null;
        for (PythonFacts.Import imported : file.imports()) {
            if (imported.names().contains(name)) {
                found = later(found, imported);
            }
        }
        return found;
    }

    /**
     * The import that knows the name, when the module has one.
     *
     * <p>A module knows the names it binds and the names it takes from
     * somewhere else: "from . import types as t" binds the name "t" to the
     * name "types" of the package, and the module knows both.
     *
     * @param file the file that holds the imports
     * @param name the name, as it was written
     * @return the import, or null when the module knows no such name
     */
    private static PythonFacts.Import importOfAny(PythonFacts.SourceFile file,
                                                  String name) {
        PythonFacts.Import imported = importOf(file, name);
        if (imported != null) {
            return imported;
        }
        PythonFacts.Import found = null;
        for (PythonFacts.Import candidate : file.imports()) {
            if (candidate.sources().contains(name)) {
                found = candidate;
            }
        }
        return found;
    }

    /**
     * The name that an import binds stands for.
     *
     * <p>An import binds a name to a name: "from . import types as t" binds
     * the name "t" to the name "types" of the package, and "import a.b as c"
     * binds the name "c" to the module "a.b".
     *
     * @param imported the import
     * @param name     the name, as it was written
     * @return the name the import binds it to
     */
    private static String sourceOf(PythonFacts.Import imported, String name) {
        List<String> names = imported.names();
        List<String> sources = imported.sources();
        for (int index = 0; index < names.size(); index++) {
            if (names.get(index).equals(name)) {
                return index < sources.size() ? sources.get(index) : name;
            }
        }
        for (String source : sources) {
            if (source.equals(name)) {
                return source;
            }
        }
        return name;
    }

    /**
     * The package of the module of that path.
     *
     * <p>The longest path of the project that is a prefix of the path is the
     * module the path names, and the package of that module is the package
     * the path belongs to. A path that no module of the project carries
     * names nothing the project holds.
     *
     * @param path    the path of the module
     * @param modules the modules of the project, by their path
     * @return the package of the module, or null when the project holds no
     *         such module
     */
    /**
     * The path of the module of the project that a path names.
     *
     * <p>The longest path of the project that is a prefix of the path is the
     * module the path names, and the path of a module is the path it is
     * imported under: the import of "pip._internal.req" names the module
     * "_internal.req" of a project whose root is the package "pip".
     *
     * @param path   the path of the module, as an import names it
     * @param module the module that holds the import
     * @return the path of the module, or null when the path names none
     */
    private String moduleOfPath(String path, Module module) {
        if (path == null || path.isEmpty() || module.modules() == null) {
            return null;
        }
        String best = null;
        for (String known : module.modules().keySet()) {
            if (!path.equals(known) && !path.startsWith(known + ".")) {
                continue;
            }
            if (best == null || known.length() > best.length()) {
                best = known;
            }
        }
        return best;
    }

    private static String packageOfModule(String path, Map<String, String> modules) {
        if (path == null || path.isEmpty() || modules == null) {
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
     * The path of the package a relative import starts from.
     *
     * <p>A relative import of a level of one names a module of the package
     * the file lives in, and every level above that climbs one package.
     *
     * @param context the package the file lives in
     * @param level   the level of the import
     * @return the path of the package, or null when the import climbs above
     *         the root of the project
     */
    private static String packagePath(PackageNode context, int level) {
        String base = context == null || PythonFrontend.ROOT_PACKAGE.equals(context.fqn())
                ? "" : context.fqn();
        String[] segments = base.isEmpty() ? new String[] { "" } : base.split("\\.");
        int climb = level - 1;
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
        return path.toString();
    }

    /** The names that the module binds a name to. */
    private List<String> aliasTargets(String name, PackageNode context, Module module) {
        List<String> targets = new ArrayList<>();
        for (TypeAlias chosen : chosenAliases(name, context, bindingFile(name, module))) {
            String target = aliasTarget(chosen.value());
            if (target != null && !targets.contains(target)) {
                targets.add(target);
            }
        }
        return targets;
    }

    /**
     * The name of a base class, without the type arguments it may carry.
     *
     * <p>A base class may be written with the type arguments of a generic
     * type: {@code Generic[RT, CT]} names the generic type, and not the
     * type that the first of its arguments names.
     *
     * @param name the name of the base class as it was written
     * @return the name of the type the base class names, or null when the
     *         name is empty
     */
    static String baseName(String name) {
        if (name == null) {
            return null;
        }
        String value = name.trim();
        int bracket = value.indexOf('[');
        if (bracket > 0) {
            value = value.substring(0, bracket).trim();
        }
        return value.isEmpty() ? null : value;
    }

    /** Whether a name is the name of a type, and not an expression. */
    private static boolean isTypeName(String name) {
        return name != null
                && name.matches("[A-Za-z_][A-Za-z0-9_]*(\\.[A-Za-z_][A-Za-z0-9_]*)*");
    }

    /**
     * Whether a base class is written as a plain name.
     *
     * <p>A base class may be written as an expression: "type(Structure)"
     * or "A if flag else B". The model holds no name for such a base, and
     * the absence of the class from the model is not a gap in it: the
     * model never held a class of that name.
     *
     * @param base the name of the base class as it was written
     * @return whether the base class is a plain name
     */
    static boolean isPlainBase(String base) {
        if (base == null) {
            return false;
        }
        String name = baseName(base);
        if (!isTypeName(name)) {
            return false;
        }
        // A base that reads an attribute of the receiver is an expression,
        // and not a name: "class Temp(self.theclass)" derives from
        // whatever the receiver holds, and the model holds no name for it.
        int dot = name.indexOf('.');
        String head = dot < 0 ? name : name.substring(0, dot);
        return !("self".equals(head) || "cls".equals(head));
    }

    /**
     * The builtin type an annotation names, when it names one.
     *
     * <p>The annotation is stripped of the wrappers Python puts around a
     * type first: {@code list[Order]} names the list of the standard library
     * and not a type of the project, and the element type does not change
     * that.
     *
     * @param annotation the annotation as it was written
     * @return the name of the builtin, or null when the annotation names none
     */
    static String builtinAnnotation(String annotation) {
        String name = cleanAnnotation(unquote(annotation));
        return name == null ? null : builtinName(name);
    }

    /**
     * The type argument of a container of the standard library, when the
     * annotation names one.
     *
     * <p>{@code list[Order]} names the list of the standard library and
     * gives it the type argument {@code Order}: the list holds orders, and
     * an order is not what the list is. The argument is what the container
     * holds, and the name of the container is what the object is.
     *
     * @param annotation the annotation as it was written
     * @return the type argument, or null when the annotation names no
     *         container that takes one
     */
    static String containerArgument(String annotation) {
        if (annotation == null) {
            return null;
        }
        String value = unquote(annotation.trim());
        if (value.isEmpty()) {
            return null;
        }
        if (value.startsWith("final ")) {
            value = value.substring("final ".length()).trim();
        }
        if (value.contains("|")) {
            for (String part : value.split("\\|")) {
                String trimmed = part.trim();
                if (!trimmed.isEmpty() && !"None".equals(trimmed)
                        && !"NoneType".equals(trimmed)) {
                    value = trimmed;
                    break;
                }
            }
        }
        int bracket = value.indexOf('[');
        if (bracket <= 0 || !value.endsWith("]")) {
            return null;
        }
        String outer = value.substring(0, bracket).trim();
        if (!BUILTIN_CONTAINERS.contains(outer) && !TYPING_CONTAINERS.containsKey(outer)) {
            return null;
        }
        String inner = value.substring(bracket + 1, value.length() - 1).trim();
        int comma = inner.indexOf(',');
        if (comma >= 0) {
            inner = inner.substring(0, comma).trim();
        }
        return inner.isEmpty() ? null : inner;
    }

    /**
     * The type of the objects that a container of the standard library
     * holds, when the annotation says it.
     *
     * @param annotation the annotation as it was written
     * @param context    the package the name was written in
     * @return the type of the elements, or null when the annotation names no
     *         element of the project
     */
    TypeNode resolveContainerElement(String annotation, PackageNode context) {
        String argument = containerArgument(annotation);
        return argument == null ? null : resolveTypeName(argument, context);
    }

    /**
     * The type of the objects that a container of the standard library
     * holds, when the annotation says it.
     *
     * @param annotation the annotation as it was written
     * @param context    the member the annotation stands in
     * @return the type of the elements, or null when the annotation names no
     *         element of the project
     */
    TypeNode resolveContainerElement(String annotation, MethodContext context) {
        String argument = containerArgument(annotation);
        return argument == null ? null : resolveTypeName(argument, context);
    }

    /**
     * The type of the project that a generic annotation names.
     *
     * <p>A type of the project may take type arguments: {@code
     * ResolutionImpossible[Requirement, Candidate]} names the class
     * {@code ResolutionImpossible} and not the type of its first argument.
     * The module says which class the name means: the class it declares
     * itself, or the class an import binds the name to. A name of typing
     * says something else - {@code Optional[Order]} names the order - and a
     * name that no module of the project binds names no class of it.
     *
     * @param annotation the annotation as it was written
     * @param module     the module the annotation stands in
     * @return the name of the class, or null when the annotation names no
     *         class of the project
     */
    private String genericName(String annotation, Module module) {
        String outer = outerName(annotation);
        if (outer == null || module == null || !isTypeName(outer)) {
            return null;
        }
        if (declaredByModule(outer, module) != null) {
            // The module declares the class itself.
            return outer;
        }
        PythonFacts.Import imported = importOf(module.file(), outer);
        if (imported == null) {
            // No import binds the name: it may be a name of the standard
            // library and not a class of the project.
            return null;
        }
        String path = pathOfImportedModule(imported, module);
        if (path == null || !namesModuleOfProject(path, module)) {
            // The name comes from a module outside the project.
            return null;
        }
        return typesBySimpleName.containsKey(outer) ? outer : null;
    }

    /**
     * The class that the name in front of the type arguments names, when an
     * import binds that name to a class of the project under another name.
     *
     * <p>"from shop.models import Order as Purchase" binds the name
     * "Purchase" to the class "Order" of the module "models", and
     * "Purchase[Line]" names that class - and not the class that the type
     * argument names.
     *
     * @param annotation the annotation as it was written
     * @param module     the module the name was written in
     * @return the class, or null when the name names no class of the project
     */
    private TypeNode aliasedGeneric(String annotation, Module module) {
        String outer = outerName(annotation);
        if (outer == null || module == null) {
            return null;
        }
        if (declaredByModule(outer, module) != null
                || typesBySimpleName.containsKey(outer)) {
            // The name is a class of the project already.
            return null;
        }
        PythonFacts.Import imported = importOf(module.file(), outer);
        if (imported == null || imported.bindsModule()) {
            // No import binds the name, or the name stands for a module:
            // the name in front of the type arguments names no class.
            return null;
        }
        String path = pathOfImportedName(imported, module);
        if (path == null || !namesModuleOfProject(path, module)) {
            // The name comes from a module outside the project, and that
            // module holds no class of the project.
            return null;
        }
        String source = sourceOf(imported, outer);
        if (source == null || source.indexOf('.') >= 0) {
            // The name stands for a name of the module and not for a class
            // of it.
            return null;
        }
        ModuleOwner owner = ownerOfPath(path, module);
        if (owner == null) {
            return null;
        }
        return classBoundByModule(owner.file(), source, new LinkedHashSet<>());
    }

    /**
     * The path of the module that an import takes a name from.
     *
     * <p>A relative import takes the name from a module of the package the
     * file lives in, and every level above that climbs one package.
     *
     * @param imported the import
     * @param module   the module that holds the import
     * @return the path of the module, or null when it is not known
     */
    private String pathOfImportedName(PythonFacts.Import imported, Module module) {
        String importedModule = imported.module() == null ? "" : imported.module();
        if (imported.level() > 0) {
            String base = packagePath(module.context(), imported.level());
            if (base == null) {
                return null;
            }
            if (importedModule.isEmpty()) {
                return base.isEmpty() ? null : base;
            }
            return base.isEmpty() ? importedModule : base + "." + importedModule;
        }
        return importedModule.isEmpty() ? null : importedModule;
    }

    /**
     * The class that a module binds to a name.
     *
     * <p>A module may bind a name to a class that it declares, or to a
     * class that it takes from another module: "from .resolvers import
     * Resolver" binds the name "Resolver" to the class that the module
     * "resolvers" declares, and the name stands for that class.
     *
     * @param file     the file of the module that binds the name
     * @param name     the name the module binds
     * @param visiting the modules that are already on the way
     * @return the class, or null when the module binds no class of that name
     */
    private TypeNode classBoundByModule(String file, String name, Set<String> visiting) {
        if (file == null || name == null || !visiting.add(file + "#" + name)) {
            return null;
        }
        TypeNode declared = typeOfModule(file, name);
        if (declared != null) {
            return declared;
        }
        Module module = modulesByFile.get(file);
        if (module == null) {
            return null;
        }
        PythonFacts.Import imported = importOf(module.file(), name);
        if (imported == null || imported.bindsModule()) {
            return null;
        }
        String path = pathOfImportedName(imported, module);
        if (path == null || !namesModuleOfProject(path, module)) {
            return null;
        }
        ModuleOwner owner = ownerOfPath(path, module);
        if (owner == null) {
            return null;
        }
        return classBoundByModule(owner.file(), name, visiting);
    }

    /**
     * Whether the module that a qualified name comes from is outside the
     * project.
     *
     * <p>The name in front of a class says which module the class comes
     * from: "typing.TypeVar" is the "TypeVar" of the module "typing". A
     * module outside the project holds no class of the project, and the
     * class of the project that carries the same simple name is a
     * different class.
     *
     * @param name   the qualified name, as it was written
     * @param module the module that writes the name
     * @return whether the name names a module outside the project
     */
    private boolean namesForeignModule(String name, Module module) {
        int dot = name.lastIndexOf('.');
        if (dot < 0 || module == null) {
            return false;
        }
        Qualifier bound = qualifierOf(name.substring(0, dot), module);
        return bound.binding() == Binding.FOREIGN;
    }

    /**
     * The name in front of the type arguments of an annotation.
     *
     * @param annotation the annotation as it was written
     * @return the name, or null when the annotation takes no type argument
     */
    private static String outerName(String annotation) {
        if (annotation == null) {
            return null;
        }
        String value = annotation.trim();
        int bracket = value.indexOf('[');
        if (bracket <= 0 || !value.endsWith("]")) {
            return null;
        }
        return value.substring(0, bracket).trim();
    }

    /**
     * The type that a base class names, when it names one of the project.
     *
     * <p>A base class may be written with the module it comes in front of
     * it, as {@code abc.ABC} is. The name in front then says which module
     * the base class comes from, and the type of the project has to be the
     * one of that module: a type that has the same simple name and comes
     * from another module is a different type, and the frontend may not link
     * the two.
     *
     * @param base   the name of the base class as it was written
     * @param module the module that writes the base class
     * @return the type, or null when the base class names no type of the
     *         project
     */
    TypeNode resolveBaseType(String base, Module module) {
        String plain = baseName(base);
        if (plain == null || !isTypeName(plain)) {
            return resolveTypeName(base, module);
        }
        int dot = plain.lastIndexOf('.');
        if (dot < 0) {
            // The name is a plain one: the type of the project that has
            // that simple name.
            TypeNode named = classOfModule(plain, module);
            if (named != null) {
                return named;
            }
            // The module may bind the name by a star import: "from os
            // import *" binds every name of the module "os", and the base
            // class is a class of that module.
            ImportedMember starred = starredMember(module, plain, -1);
            if (starred != null) {
                return starred.type();
            }
            return resolveTypeName(plain, module);
        }
        // The name carries the module it comes from: "ctypes.Structure"
        // names the class "Structure" of the module "ctypes".
        TypeNode qualified = qualifiedType(plain, module);
        if (qualified != null) {
            return qualified;
        }
        // The name may name a class that another class declares inside
        // it: "Test.LoggingTestCase" names the class that the class
        // "Test" declares inside it.
        TypeNode nested = nestedBaseType(plain, module);
        if (nested != null) {
            return nested;
        }
        // The module may hand on the class of another module: the module
        // "collections.abc" holds the class "MutableMapping" of the
        // module "_collections_abc", and the name "collections.abc.
        // MutableMapping" names that class.
        return typeOfQualifiedImport(plain, module);
    }

    /**
     * The class that a base class names through the class that declares
     * it.
     *
     * <p>A class may declare another class inside itself: "class Outer:
     * class Inner: ..." makes "Inner" a class of the project, and the name
     * of the class carries the name of the class that declares it. A class
     * that takes such a class as its base names it "Outer.Inner", and the
     * model holds the class under that name.
     *
     * @param plain  the name of the base class, as it was written
     * @param module the module that writes the base class
     * @return the class, or null when the name names no class of the
     *         project
     */
    private TypeNode nestedBaseType(String plain, Module module) {
        int dot = plain.indexOf('.');
        if (dot <= 0) {
            return null;
        }
        String outer = plain.substring(0, dot);
        String inner = plain.substring(dot + 1);
        if (!isTypeName(outer) || !isTypeName(inner) || inner.indexOf('.') >= 0) {
            // Only a class that another class declares directly is named
            // this way, and the name of a class is a plain one.
            return null;
        }
        TypeNode holder = declaredByModule(outer, module);
        if (holder == null) {
            holder = classOfModule(outer, module);
        }
        if (holder == null) {
            holder = resolveTypeName(outer, module.context(), module,
                    new LinkedHashSet<>());
        }
        if (holder == null) {
            return null;
        }
        return builder.typeByFqn(holder.fqn() + "." + inner);
    }

    /**
     * The type that a qualified name names, when it names one of the
     * project.
     *
     * <p>The name carries the module it comes from: {@code Image.Image} is
     * the class {@code Image} of the module {@code Image}. The module that
     * writes the name says which module that is, and the type of the project
     * has to be the one of that module: a type that has the same simple name
     * and comes from another module is a different type, and the frontend
     * may not link the two.
     *
     * @param plain  the name as it was written
     * @param module the module that writes the name
     * @return the type, or null when the name names no type of the project
     */
    private TypeNode qualifiedType(String plain, Module module) {
        int dot = plain.lastIndexOf('.');
        if (dot < 0) {
            return null;
        }
        String qualifier = plain.substring(0, dot);
        String simple = plain.substring(dot + 1);
        Qualifier bound = qualifierOf(qualifier, module);
        if (bound.binding() == Binding.PROJECT) {
            String path = bound.path();
            // The module says which package of the project the class lives
            // in.
            String pkg = packageOfModule(path, module.modules());
            if (pkg != null) {
                PackageNode node = builder.packageByFqn(pkg);
                String moduleOf = moduleOfPath(path, module);
                TypeNode type = node == null
                        ? null
                        : builder.typeByFqn(typeFqn(node, simple, moduleOf));
                if (type != null && declaredIn(moduleOf, type, module)) {
                    // The class is the one the module declares: a class of
                    // another module of the same package that carries the
                    // same name is a different class.
                    return type;
                }
            }
            // The module may be a package of the model and the class may
            // live in it: "shop.models.Base" names the class of the package
            // "shop.models".
            TypeNode type = builder.typeByFqn(path + "." + simple);
            if (type != null) {
                return type;
            }
        }
        if (bound.binding() == Binding.FOREIGN) {
            // The name stands for something outside the project: a class of
            // the project that carries the same simple name is a different
            // class, and the frontend may not link the two.
            return null;
        }
        List<TypeNode> candidates = typesBySimpleName.get(simple);
        if (candidates == null) {
            return null;
        }
        // The module of the name may be a file of the project that the
        // import does not name: the class is then the one of the file.
        String file = lastSegment(qualifier);
        TypeNode found = null;
        for (TypeNode candidate : candidates) {
            if (!file.equals(fileNameOf(candidate.sourceFile()))) {
                continue;
            }
            if (module.context() != null
                    && candidate.owningPackage() == module.context()) {
                // The module of the package the name was written in is the
                // one the author meant.
                return candidate;
            }
            found = found == null ? candidate : found;
        }
        if (found != null) {
            return found;
        }
        // The name may carry the package the class lives in, as
        // "shop.models.Base" does.
        for (TypeNode candidate : candidates) {
            String fqn = candidate.fqn();
            if (fqn.equals(plain) || fqn.endsWith("." + plain)) {
                return candidate;
            }
        }
        return null;
    }

    /** The last segment of a dotted name. */
    private static String lastSegment(String name) {
        int dot = name.lastIndexOf('.');
        return dot < 0 ? name : name.substring(dot + 1);
    }

    /** The name of the file a type stands in, without its extension. */
    private static String fileNameOf(String path) {
        if (path == null) {
            return "";
        }
        String name = path.replace('\\', '/');
        int slash = name.lastIndexOf('/');
        if (slash >= 0) {
            name = name.substring(slash + 1);
        }
        int dot = name.lastIndexOf('.');
        return dot < 0 ? name : name.substring(0, dot);
    }

    /**
     * Finds the type that an annotation names.
     *
     * <p>The annotation is stripped of the wrappers Python puts around a type
     * first, then the last segment of the name is looked up among the types of
     * the project. A name that is not in the project belongs to the standard
     * library or to a third party package, and there is nothing to link.
     *
     * @param annotation the annotation as it was written
     * @param context    the package the name was written in
     * @return the type, or null when the name is not one of the project
     */
    TypeNode resolveTypeName(String annotation, PackageNode context) {
        return resolveTypeName(annotation, context, null, new LinkedHashSet<>());
    }

    /**
     * Finds the type that a name written in a member stands for.
     *
     * <p>The member lives in a module, and the module says which class a
     * name means: the one the module declares itself, or the one an import
     * binds the name to.
     *
     * @param annotation the name as it was written
     * @param context    the member the name stands in
     * @return the type, or null when the name is not one of the project
     */
    TypeNode resolveTypeName(String annotation, MethodContext context) {
        return resolveTypeName(annotation,
                context == null ? null : context.owningPackage(),
                moduleOf(context),
                new LinkedHashSet<>(),
                context);
    }

    /**
     * Finds the type that a name written in a module stands for.
     *
     * <p>The module says which class a name means: the one it declares
     * itself, or the one an import binds the name to.
     *
     * @param annotation the name as it was written
     * @param module     the module the name was written in
     * @return the type, or null when the name is not one of the project
     */
    TypeNode resolveTypeName(String annotation, Module module) {
        return resolveTypeName(annotation,
                module == null ? null : module.context(),
                module,
                new LinkedHashSet<>());
    }

    /**
     * Finds the type that an annotation names.
     *
     * @param annotation the annotation as it was written
     * @param context    the package the name was written in
     * @param module     the module the name was written in, null when it is
     *                   not known
     * @param visiting   the names that are already on the way
     * @return the type, or null when the name is not one of the project
     */
    private TypeNode resolveTypeName(String annotation,
                                     PackageNode context,
                                     Module module,
                                     Set<String> visiting) {
        return resolveTypeName(annotation, context, module, visiting, null);
    }

    /**
     * Finds the type that an annotation names.
     *
     * @param annotation the annotation as it was written
     * @param context    the package the name was written in
     * @param module     the module the name was written in
     * @param visiting   the names that are already on the way
     * @param member     the member the name stands in, null when the name
     *                   does not stand in a member
     * @return the type, or null when the name is not one of the project
     */
    private TypeNode resolveTypeName(String annotation,
                                     PackageNode context,
                                     Module module,
                                     Set<String> visiting,
                                     MethodContext member) {
        String name = genericName(annotation, module);
        if (name == null) {
            TypeNode aliased = aliasedGeneric(annotation, module);
            if (aliased != null) {
                // The name in front of the type arguments is bound by an
                // import to a class of the project under another name:
                // "from shop.models import Order as Purchase" makes
                // "Purchase[Line]" name the class "Order".
                return aliased;
            }
            name = cleanAnnotation(annotation);
        }
        if (name == null || name.isBlank()) {
            return null;
        }
        if (!isTypeName(name)) {
            // The name is not a name of a type: it is an expression that
            // the source wrote, as "rest[m.end" is. The text behind its
            // last dot names nothing, and a class of the project that
            // carries that name is a different class.
            return null;
        }
        TypeNode exact = builder.typeByFqn(name);
        if (exact != null) {
            return exact;
        }
        if (name.indexOf('.') >= 0) {
            // The name may name a class that another class declares inside
            // it: "Outer.Inner" names the class "Inner" of the class
            // "Outer".
            TypeNode nested = resolveNestedType(name, context, module, visiting);
            if (nested != null) {
                return nested;
            }
        }
        String simple = name.substring(name.lastIndexOf('.') + 1);
        if (module != null && name.indexOf('.') >= 0) {
            // The name carries the module it comes from: "Image.Image" is
            // the class "Image" of the module "Image".
            TypeNode qualified = qualifiedType(name, module);
            if (qualified != null) {
                return qualified;
            }
            if (namesForeignModule(name, module)) {
                // The module the name comes from is outside the project:
                // "typing.TypeVar" names the type variable of the standard
                // library, and the class of the project that carries the
                // same simple name is a different class.
                return null;
            }
            // The module the name comes from may bind the name by an
            // import: "importlib.machinery.SourceFileLoader" is the class
            // that the module "importlib.machinery" imports.
            TypeNode imported = typeOfQualifiedImport(name, module);
            if (imported != null) {
                return imported;
            }
            // The name carries a module in front of it, and that module
            // holds no class of that name: the class of the project that
            // carries the same simple name is a different class.
            return null;
        }
        // A class that the body of the member declares is a type of the
        // project, and the name of it is looked for in the body that
        // declares it: the name of the class shadows the name of a class of
        // the project that carries the same simple name.
        TypeNode local = localClassOf(member, simple);
        if (local == null) {
            // The body of a member of a class closes over the names that
            // the bodies that hold it bind: the class that the body of
            // "run" declares is a name that the body of a method of that
            // class reads.
            local = enclosingLocalClass(member, simple);
        }
        if (local != null) {
            return local;
        }
        List<TypeNode> candidates = typesBySimpleName.get(simple);
        if (candidates == null || candidates.isEmpty()) {
            // The name is not a type of the project. It may be an alias of
            // one: "Alias = Base" binds a name of the module to a type.
            return resolveAlias(simple, context, bindingFile(simple, module), visiting);
        }
        return chooseType(simple, candidates, module, context);
    }

    /**
     * The class that a qualified name names, when the module it comes from
     * binds the name by an import.
     *
     * <p>A module may hand on a class of another module of the project:
     * {@code importlib.machinery} imports {@code SourceFileLoader} from
     * {@code importlib._bootstrap_external}, and the name
     * {@code importlib.machinery.SourceFileLoader} is the class of the
     * module {@code importlib._bootstrap_external}. The module in front of
     * the name says which module the class comes from.
     *
     * @param name   the qualified name, as it was written
     * @param module the module that writes the name
     * @return the class, or null when the module binds the name by no
     *         import of a module of the project
     */
    private TypeNode typeOfQualifiedImport(String name, Module module) {
        int dot = name.lastIndexOf('.');
        if (dot < 0) {
            return null;
        }
        String qualifier = name.substring(0, dot);
        String simple = name.substring(dot + 1);
        ModuleOwner source = ownerOfPath(qualifier, module);
        if (source == null) {
            // The name in front may name a module that the import that
            // binds it names: "from . import futures" binds the name
            // "futures" to the module "asyncio.futures" of the package
            // "asyncio".
            Qualifier bound = qualifierOf(qualifier, module);
            if (bound.binding() != Binding.PROJECT) {
                return null;
            }
            source = ownerOfPath(bound.path(), module);
        }
        if (source == null || source.type() != null) {
            return null;
        }
        ImportedMember member = importedMember(source, simple, -1);
        if (member.type() != null) {
            return member.type();
        }
        // The module may bind the name to a class of the project under
        // another name: "_PyFuture = Future" makes "_PyFuture" another
        // name of the class "Future", and the name "futures._PyFuture"
        // names that class.
        Module holder = modulesByFile.get(source.file());
        if (holder == null) {
            return null;
        }
        return resolveAlias(simple, holder.context(), source.file(),
                new LinkedHashSet<>());
    }

    /**
     * The class that a name means, when several classes have that name.
     *
     * <p>The module that writes the name says which class it means: the one
     * the module declares itself, or the one an import binds the name to. A
     * name that no import binds may name the class of the package the
     * member belongs to.
     *
     * <p>A name that says nothing about a class points at no class at all:
     * the frontend may not pick one of them at random, because a wrong edge
     * is worse than no edge.
     *
     * @param simple     the name of the class, without its package
     * @param candidates the classes of the project that have that name
     * @param module     the module the name was written in, null when it is
     *                   not known
     * @param context    the package the name was written in, null when it is
     *                   not known
     * @return the class, or null when the name says nothing about one
     */
    private TypeNode chooseType(String simple,
                                List<TypeNode> candidates,
                                Module module,
                                PackageNode context) {
        if (module != null) {
            TypeNode named = classOfModule(simple, module);
            if (named != null) {
                return named;
            }
            if (bindsForeignName(module.file(), simple, module)) {
                // The module binds the name by an import of a module that is
                // not part of the project: the name stands for that and
                // not for a class of the project. The class of the project
                // that carries the same simple name is a different class.
                return null;
            }
            if (importedValue(simple, module) != null) {
                // The module binds the name by an import to a value of a
                // module of the project: the name stands for that value and
                // not for a class. A class of the project that carries the
                // same simple name is a different class.
                return null;
            }
            if (module.file().runtimeClasses().contains(simple)) {
                // The module binds the name to a class that it creates at
                // run time: "_IntFlag._convert_('Options', __name__, ...)"
                // binds the name "Options" to a class of the machinery of
                // the enum. A class of the project that carries the same
                // simple name is a different class.
                return null;
            }
        }
        if (candidates.size() == 1) {
            // The module says nothing about the name, and one class of the
            // project carries it: the name is that class.
            return candidates.get(0);
        }
        if (module != null && bindsName(module.file(), simple)) {
            // The module binds the name by an import, and what the import
            // binds is not a class of the project: the name stands for that
            // and not for a class.
            return null;
        }
        if (context != null) {
            // The name may name the class of the package the member
            // belongs to.
            for (TypeNode candidate : candidates) {
                if (candidate.owningPackage() == context) {
                    return candidate;
                }
            }
        }
        // The name says nothing about a class.
        return null;
    }

    /**
     * The class that a module means by a name.
     *
     * <p>The module declares the class itself, or an import binds the name
     * to the class of another module of the project.
     *
     * @param name   the name of the class
     * @param module the module the name was written in
     * @return the class, or null when the module means no class by that name
     */
    private TypeNode classOfModule(String name, Module module) {
        TypeNode declared = declaredByModule(name, module);
        if (declared != null) {
            return declared;
        }
        PythonFacts.Import imported = importOf(module.file(), name);
        if (imported == null) {
            return null;
        }
        String path = pathOfReceiver(name, module, imported);
        if (path == null) {
            return null;
        }
        ModuleOwner owner = ownerOfPath(path, module);
        return owner == null ? null : owner.type();
    }

    /**
     * The class that a module declares itself.
     *
     * <p>A module declares the classes of its own: the class "Order" of the
     * module "shop.models" is declared by that module, and the name of the
     * class is the name the module writes it under. A class that an import
     * binds the name to is declared by another module, and the name may be
     * another name of it.
     *
     * @param name   the name of the class
     * @param module the module the name was written in
     * @return the class, or null when the module declares no class of that
     *         name
     */
    private TypeNode declaredByModule(String name, Module module) {
        for (PythonFacts.ClassDef definition : module.file().classes()) {
            if (!definition.name().equals(name)) {
                continue;
            }
            PackageNode pkg = module.context();
            TypeNode type = pkg == null
                    ? null
                    : builder.typeByFqn(typeFqn(pkg, name, module.path()));
            if (type != null) {
                return type;
            }
        }
        return null;
    }

    /**
     * A value of a module of the project, and the module that holds it.
     *
     * @param global the value, as the facts hold it
     * @param module the module that holds the value
     */
    private record ImportedValue(PythonFacts.Global global, Module module) {
    }

    /**
     * The value of a module that an import binds a name to.
     *
     * <p>An import binds a name to a name of a module: "from shop.models
     * import Order" binds the name "Order" to the class "Order" of the module
     * "shop.models", and "from shop.tokens import Token" binds the name
     * "Token" to the value that the module holds under that name. A value is
     * not a class, and a class of the project that carries the same simple
     * name is a different class.
     *
     * @param name   the name, as it was written
     * @param module the module that holds the import
     * @return the value and the module that holds it, or null when the name
     *         is bound to no value
     */
    private ImportedValue importedValue(String name, Module module) {
        if (module == null || module.file() == null) {
            return null;
        }
        PythonFacts.Import imported = importOf(module.file(), name);
        if (imported == null) {
            return null;
        }
        String path = pathOfImportedModule(imported, module);
        if (path == null) {
            return null;
        }
        String file = fileOfImportedName(path, module);
        if (file == null) {
            return null;
        }
        Module source = modulesByFile.get(file);
        if (source == null || source.file() == null) {
            return null;
        }
        if (typeOfModule(file, name) != null) {
            // The module holds a class of that name: the name is that
            // class, and not a value of the module.
            return null;
        }
        for (PythonFacts.Global global : source.file().globals()) {
            if (global.name().equals(name)) {
                return new ImportedValue(global, source);
            }
        }
        return null;
    }

    /**
     * The type of the object that a value of a module holds.
     *
     * <p>The annotation of the value says what it holds, and the value
     * itself may say it as well: "registry = Registry()" holds a registry.
     *
     * @param global the value, as the facts hold it
     * @param module the module that holds the value
     * @return the type, or null when the value says nothing about one
     */
    private TypeNode typeOfValue(PythonFacts.Global global, Module module) {
        if (global.type() != null) {
            TypeNode annotated = resolveProjectType(global.type(),
                    module.context(), module);
            if (annotated != null) {
                return annotated;
            }
        }
        String value = global.value();
        if (value == null || value.isBlank()) {
            return null;
        }
        int open = value.indexOf('(');
        if (open <= 0 || !value.endsWith(")")) {
            // The value is not the call of a class: the frontend cannot say
            // what the object is.
            return null;
        }
        String name = value.substring(0, open).trim();
        if (name.isEmpty() || name.indexOf('.') >= 0) {
            return null;
        }
        return resolveTypeName(name, module);
    }

    /**
     * The type of the object that a name bound by an import holds.
     *
     * @param name    the name, as it was written
     * @param context the member the name stands in
     * @return the type, or null when the name is bound to no value of the
     *         project
     */
    TypeNode typeOfImportedValue(String name, MethodContext context) {
        Module module = moduleOf(context);
        if (module == null) {
            return null;
        }
        ImportedValue value = importedValue(name, module);
        if (value == null) {
            return null;
        }
        return typeOfValue(value.global(), value.module());
    }

    /**
     * The binding of the module that writes a name.
     *
     * <p>The binding of a module comes before the class of the project that
     * carries the same simple name: "Flags = re.compile(...)" binds the name
     * to a value of the module, and the class "Flags" of another module is a
     * different class. The name of a class that the module declares itself,
     * or that an import of the module binds it to, is the name of that class.
     *
     * @param name    the name the module may bind
     * @param context the member the name was written in
     * @return what the name stands for, and whether the module binds it at all
     */
    ModuleBinding moduleBinding(String name, MethodContext context) {
        Module module = moduleOf(context);
        if (module == null || name == null) {
            return new ModuleBinding(null, false);
        }
        String file = context.method().sourceFile();
        // The module declares the class itself, or binds the name to the
        // class of another module of the project.
        TypeNode declared = classOfModule(name, module);
        if (declared != null) {
            return new ModuleBinding(declared, true);
        }
        // The module binds the name to a value: the value is what the name
        // stands for, and the model holds a type for it only when the value
        // names a class of the project.
        if (bindsValue(file, name)) {
            return new ModuleBinding(resolveAlias(name, module.context(), file,
                    new LinkedHashSet<>()), true);
        }
        return new ModuleBinding(null, false);
    }

    /**
     * What the name that a module binds stands for.
     *
     * @param type  the class the name stands for, null when it stands for no
     *              class of the project
     * @param bound whether the module binds the name at all
     */
    record ModuleBinding(TypeNode type, boolean bound) {
    }

    /** The module a member lives in. */
    Module moduleOf(MethodContext context) {
        if (context == null || context.method() == null) {
            return null;
        }
        return modulesByFile.get(context.method().sourceFile());
    }

    /**
     * The type that an alias of a module stands for.
     *
     * <p>A module may bind a name to a type: {@code Alias = Base} makes
     * {@code Alias} another name of {@code Base}. The frontend follows the
     * name, so that a class that derives from the alias derives from the
     * type behind it.
     *
     * @param name     the name the module binds
     * @param context  the package the name was written in
     * @param visiting the names that are already on the way
     * @return the type, or null when the name stands for no type
     */
    private TypeNode resolveAlias(String name, PackageNode context, String file,
                                 Set<String> visiting) {
        if (name == null || name.isBlank() || !visiting.add(name)) {
            // The alias stands for itself: two names that stand for each
            // other say nothing about a type, so the walk ends here.
            return null;
        }
        List<TypeAlias> aliases = chosenAliases(name, context, file);
        if (aliases.isEmpty()) {
            // The name stands for no alias of the project: the alias of
            // another module says nothing about it.
            return null;
        }
        TypeNode found = null;
        for (TypeAlias chosen : aliases) {
            String target = typeVariableTarget(chosen.value());
            if (target == null) {
                target = aliasTarget(chosen.value());
            }
            if (target == null) {
                continue;
            }
            Set<String> walk = new LinkedHashSet<>(visiting);
            TypeNode resolved = resolveTypeName(target, chosen.context(),
                    modulesByFile.get(chosen.file()), walk);
            if (resolved == null) {
                // The alias stands for another alias.
                resolved = resolveAlias(target.substring(target.lastIndexOf('.') + 1),
                        chosen.context(), chosen.file(), walk);
            }
            if (resolved == null) {
                continue;
            }
            if (found == null) {
                found = resolved;
                continue;
            }
            if (found != resolved) {
                // The module binds the name to several classes: the module
                // "selectors" binds the name "DefaultSelector" to the class
                // of the selector of the platform, and the platform is not
                // in the source. The name says nothing about a class then,
                // and the frontend may not pick one of them at random.
                return null;
            }
        }
        return found;
    }

    /**
     * The alias that the name stands for.
     *
     * <p>The module that binds the name says what the name stands for: the
     * module that an import binds the name to, or the module that writes
     * the name itself. A name that no module of the project binds stands
     * for no alias at all: the alias of another module says nothing about
     * it.
     *
     * @param name    the name the code writes
     * @param context the package the name was written in
     * @param file    the file of the module that binds the name
     * @return the alias, or null when the name stands for none
     */
    private List<TypeAlias> chosenAliases(String name, PackageNode context, String file) {
        List<TypeAlias> candidates = aliasesByName.get(name);
        List<TypeAlias> chosen = new ArrayList<>();
        if (candidates == null || candidates.isEmpty()) {
            return chosen;
        }
        if (file != null) {
            for (TypeAlias candidate : candidates) {
                if (file.equals(candidate.file())) {
                    chosen.add(candidate);
                }
            }
            // The module that binds the name says what the name stands
            // for. A name that this module does not bind stands for
            // nothing: the alias of another module says nothing about it,
            // and a package holds many modules that may bind the same
            // name.
            return chosen;
        }
        if (context != null) {
            // The module the name was written in is not known: the alias of
            // the package the name was written in is the best that is
            // left.
            for (TypeAlias candidate : candidates) {
                if (candidate.context() == context) {
                    chosen.add(candidate);
                }
            }
        }
        return chosen;
    }

    /**
     * The file of the module that binds the name.
     *
     * <p>The module that writes the name binds it by an assignment, and an
     * import binds it as well: the import says which module the name comes
     * from, and that module may bind the name to a type.
     *
     * @param name   the name the code writes
     * @param module the module the name was written in
     * @return the file of the module that binds the name
     */
    private String bindingFile(String name, Module module) {
        if (module == null || module.file() == null) {
            return null;
        }
        PythonFacts.Import imported = importOf(module.file(), name);
        if (imported == null) {
            // The module writes the name itself.
            return module.file().path();
        }
        String file = fileOfModule(pathOfImportedModule(imported, module), module);
        return file != null ? file : module.file().path();
    }

    /**
     * The path of the module that an import binds a name to.
     *
     * @param imported the import
     * @param module   the module that holds the import
     * @return the path of the module, or null when it is not known
     */
    private String pathOfImportedModule(PythonFacts.Import imported, Module module) {
        String importedModule = imported.module() == null ? "" : imported.module();
        if (imported.level() > 0) {
            String base = packagePath(module.context(), imported.level());
            if (base == null) {
                return null;
            }
            if (importedModule.isEmpty()) {
                return base;
            }
            return base.isEmpty() ? importedModule : base + "." + importedModule;
        }
        return importedModule.isEmpty() ? null : importedModule;
    }

    /**
     * The file of the module of that path.
     *
     * <p>The module may be named by the name it is installed under: the
     * import "rich.console" names the module "_vendor.rich.console" of a
     * project that vendors the package "rich".
     *
     * @param path   the path of the module, as an import names it
     * @param module the module that holds the import
     * @return the file of the module, or null when the project holds none
     */
    private String fileOfModule(String path, Module module) {
        if (path == null || path.isEmpty() || module.files() == null) {
            return null;
        }
        String file = module.files().get(path);
        if (file != null) {
            return file;
        }
        // The module may be named by the name it is installed under: the
        // longest path that ends with the path of the import is the one
        // that names it.
        String best = null;
        for (Map.Entry<String, String> entry : module.files().entrySet()) {
            if (!entry.getKey().endsWith("." + path)) {
                continue;
            }
            if (best == null || entry.getKey().length() > best.length()) {
                best = entry.getKey();
            }
        }
        return best == null ? null : module.files().get(best);
    }

    /**
     * The file of the module that an import names.
     *
     * <p>The import may name the module by the name it is installed under:
     * the import "from pip._vendor.pygments.token import Token" names the
     * module "_vendor.pygments.token" of a project that is the package "pip"
     * itself, and the import "from rich.console import Console" names the
     * module "_vendor.rich.console" of a project that vendors the package
     * "rich".
     *
     * @param path   the path of the module, as the import names it
     * @param module the module that holds the import
     * @return the file of the module, or null when the project holds none
     */
    private String fileOfImportedName(String path, Module module) {
        String file = fileOfModule(path, module);
        if (file != null) {
            return file;
        }
        if (path == null || path.isEmpty() || module.files() == null) {
            return null;
        }
        String best = null;
        for (Map.Entry<String, String> entry : module.files().entrySet()) {
            if (!path.endsWith("." + entry.getKey())) {
                continue;
            }
            if (best == null || entry.getKey().length() > best.length()) {
                best = entry.getKey();
            }
        }
        return best == null ? null : module.files().get(best);
    }

    /**
     * The name that an alias stands for.
     *
     * <p>{@code Base} is the name of the type, {@code Base()} is the type
     * that was built, and {@code a.b.Base} is a qualified name. Anything
     * else says nothing about a type.
     *
     * @param value the text of what the module assigns to the name
     * @return the name the alias stands for, or null when it stands for
     *         none
     */
    private static String aliasTarget(String value) {
        if (value == null) {
            return null;
        }
        String target = value.trim();
        int parenthesis = target.indexOf('(');
        if (parenthesis >= 0) {
            target = target.substring(0, parenthesis).trim();
        }
        if (!target.matches("[A-Za-z_][A-Za-z0-9_.]*")) {
            return null;
        }
        return target;
    }

    /**
     * The type that a type variable is bound to.
     *
     * <p>A module may bind a name to a type variable:
     * {@code T = TypeVar("T", bound=Order)} binds the name "T" to a type
     * variable that the language bounds to the order. The type variable
     * stands for the type it is bound to, and an annotation that names it
     * says what the member holds.
     *
     * <p>A type variable that the language bounds to nothing stands for no
     * type, and the name it is bound to says nothing about a type.
     *
     * @param value the text of what the module assigns to the name
     * @return the name of the type the type variable is bound to, or null
     *         when the value is no type variable
     */
    private static String typeVariableTarget(String value) {
        if (value == null) {
            return null;
        }
        String text = value.trim();
        int parenthesis = text.indexOf('(');
        if (parenthesis <= 0 || !text.endsWith(")")) {
            return null;
        }
        String factory = text.substring(0, parenthesis).trim();
        if (!"TypeVar".equals(factory) && !factory.endsWith(".TypeVar")) {
            // The value is no type variable: it is another kind of call.
            return null;
        }
        String arguments = text.substring(parenthesis + 1, text.length() - 1);
        for (String argument : splitAnnotationParts(arguments, ',')) {
            String part = argument.trim();
            if (!part.startsWith("bound=")) {
                continue;
            }
            String bound = unquote(part.substring("bound=".length()).trim());
            if (bound.isEmpty() || !isTypeName(bound)) {
                return null;
            }
            return bound;
        }
        return null;
    }

    /**
     * The bare name of a type, without the wrappers Python puts around it.
     *
     * <p>{@code Optional[X]}, {@code list[X]}, {@code dict[K, V]} and
     * {@code Union[X, Y]} all name one type: the first one of their
     * arguments. {@code X | None} names {@code X}. {@code final} and
     * {@code ClassVar} say nothing about the type.
     *
     * <p>A builtin container is the one exception: {@code list[X]} names
     * the list of the standard library and not the element type, because
     * the object the annotation describes is the list and not what the list
     * holds. The element type is a dependency of the code that holds the
     * list, and not the type of the object.
     *
     * <p>The quotes that may hold an annotation are stripped by the caller:
     * an annotation is written after a colon or an arrow, and the name of a
     * member is not an annotation. The name of a receiver that the source
     * wrote as a string - {@code 'a'.format()} - is a name of a member, and
     * stripping its quotes would name a type that the source never wrote.
     */
    static String cleanAnnotation(String annotation) {
        if (annotation == null) {
            return null;
        }
        String value = annotation.trim();
        if (value.isEmpty()) {
            return null;
        }
        if (value.startsWith("final ")) {
            value = value.substring("final ".length()).trim();
        }
        if (value.startsWith("ClassVar[") && value.endsWith("]")) {
            value = value.substring("ClassVar[".length(), value.length() - 1).trim();
        }
        if (value.contains("|")) {
            for (String part : value.split("\\|")) {
                String trimmed = part.trim();
                if (!trimmed.isEmpty() && !"None".equals(trimmed)
                        && !"NoneType".equals(trimmed)) {
                    value = trimmed;
                    break;
                }
            }
        }
        int bracket = value.indexOf('[');
        if (bracket > 0 && value.endsWith("]")) {
            String outer = value.substring(0, bracket).trim();
            if (BUILTIN_CONTAINERS.contains(outer)) {
                // "list[Order]" names the list of the standard library.
                return outer;
            }
            String inner = value.substring(bracket + 1, value.length() - 1);
            int comma = inner.indexOf(',');
            if (comma >= 0) {
                inner = inner.substring(0, comma);
            }
            return cleanAnnotation(inner.trim());
        }
        return value;
    }

    /**
     * The text of an annotation without the quotes that hold it.
     *
     * <p>An annotation may be written as a string: {@code x: "Order"} says
     * the same as {@code x: Order}, and the text of the string is the name
     * of the type.
     *
     * @param annotation the annotation as it was written
     * @return the text of the annotation, without the quotes
     */
    static String unquote(String annotation) {
        if (annotation == null) {
            return null;
        }
        String value = annotation.trim();
        if (value.length() < 2) {
            return value;
        }
        char first = value.charAt(0);
        if ((first == '\'' || first == '"')
                && value.charAt(value.length() - 1) == first) {
            return value.substring(1, value.length() - 1).trim();
        }
        return value;
    }

    /**
     * The type that the name "Self" stands for, when it stands in a class.
     *
     * <p>A class may write that a member holds or returns the class itself:
     * "def copy(self) -> Self" says that the copy is an object of the class
     * that holds the method. The name says nothing outside of that class, and
     * inside of it the class is what the name stands for.
     *
     * @param annotation the annotation as it was written
     * @param enclosing  the class the annotation stands in, null when it
     *                   stands outside of a class
     * @return the class the name stands for, or null when the name is no
     *         such name
     */
    private static TypeNode selfType(String annotation, TypeNode enclosing) {
        if (annotation == null || enclosing == null) {
            return null;
        }
        return "Self".equals(annotation.trim()) ? enclosing : null;
    }

    /**
     * The names of the types that an annotation names.
     *
     * <p>An annotation may name more than one type: {@code Union[Order,
     * Customer]} names two of them, and {@code Order | Customer} names two
     * of them as well. Every one of them is a dependency of the code that
     * carries the annotation, and the model keeps every one of them.
     *
     * <p>The names are the names as they were written: the name of a
     * container of the standard library is one of them, and the frontend
     * resolves it to no type of the project.
     *
     * @param annotation the annotation as it was written
     * @return the names, without a repetition
     */
    static List<String> annotationTypeNames(String annotation) {
        List<String> names = new ArrayList<>();
        collectAnnotationNames(annotation, names);
        return names;
    }

    /**
     * Collects the names of the types that an annotation names.
     *
     * @param annotation the annotation as it was written
     * @param names      the names that were found so far
     */
    private static void collectAnnotationNames(String annotation,
                                               List<String> names) {
        if (annotation == null) {
            return;
        }
        String value = unquote(annotation.trim());
        if (value.isEmpty()) {
            return;
        }
        if (value.startsWith("[") && value.endsWith("]")) {
            // A list of types, as the arguments of a callable are.
            String elements = value.substring(1, value.length() - 1);
            for (String element : splitAnnotationParts(elements, ',')) {
                collectAnnotationNames(element, names);
            }
            return;
        }
        List<String> union = splitAnnotationParts(value, '|');
        if (union.size() > 1) {
            // A union names a type of each of its parts. The bar of a union
            // that stands inside a subscript is not the bar of this
            // annotation, and the subscript below reads it.
            for (String part : union) {
                collectAnnotationNames(part, names);
            }
            return;
        }
        int bracket = value.indexOf('[');
        if (bracket > 0 && value.endsWith("]")) {
            // A subscript names the type in front of it and every type of
            // its arguments.
            addTypeName(value.substring(0, bracket).trim(), names);
            String inner = value.substring(bracket + 1, value.length() - 1);
            for (String argument : splitAnnotationParts(inner, ',')) {
                collectAnnotationNames(argument, names);
            }
            return;
        }
        addTypeName(value, names);
    }

    /**
     * Adds a name of a type, when it is the name of one.
     *
     * @param name  the name as it was written
     * @param names the names that were found so far
     */
    private static void addTypeName(String name, List<String> names) {
        if (name == null) {
            return;
        }
        String value = name.trim();
        if (value.isEmpty() || !isTypeName(value) || names.contains(value)) {
            // The name is an expression, as "[int, str]" is, and it names no
            // type.
            return;
        }
        names.add(value);
    }

    /**
     * The parts of an annotation, cut at a separator that is not inside a
     * bracket.
     *
     * @param annotation the annotation as it was written
     * @param separator  the separator
     * @return the parts
     */
    private static List<String> splitAnnotationParts(String annotation,
                                                     char separator) {
        List<String> parts = new ArrayList<>();
        int depth = 0;
        int start = 0;
        for (int index = 0; index < annotation.length(); index++) {
            char current = annotation.charAt(index);
            if (current == '[') {
                depth++;
            } else if (current == ']') {
                depth--;
            } else if (current == separator && depth == 0) {
                parts.add(annotation.substring(start, index));
                start = index + 1;
            }
        }
        parts.add(annotation.substring(start));
        return parts;
    }

    /**
     * The type of the object an access or a call is made on.
     *
     * <p>The owner is a chain of attributes: {@code self} or {@code cls} for
     * the receiver of the method, the name of a local variable for anything
     * else. Every step of the chain has to be typed for the chain to resolve,
     * because Python does not say what the type of an attribute is.
     *
     * @return the type of the object, or null when the chain does not resolve
     *         or when it ends on an object of the standard library
     */
    TypeNode resolveOwner(String owner, MethodContext context) {
        return resolveOwnerOf(owner, context).type();
    }

    /**
     * The owner of an access or of a call.
     *
     * <p>The chain of the owner is walked as it is for
     * {@link #resolveOwner(String, MethodContext)}, but the answer says
     * whether the chain ends on a type of the project or on an object of the
     * standard library.
     *
     * @return the owner, never null
     */
    Owner resolveOwnerOf(String owner, MethodContext context) {
        return resolveOwnerOf(owner, context, new LinkedHashSet<>());
    }

    /**
     * The owner of an access or of a call, when a guard says what the
     * object at the head of the chain is.
     *
     * <p>A guard of the builtin isinstance says what the object it tests
     * is: the body of the guard may read the attributes of that type, and
     * the chain that reaches the object starts there.
     *
     * @param owner    the chain of the owner, as it was written
     * @param context  the member the access stands in
     * @param headType the type that the guard gives the object at the head
     *                 of the chain, null when no guard says
     * @return the owner
     */
    Owner resolveOwnerOf(String owner, MethodContext context, String headType) {
        if (owner == null || owner.isBlank()) {
            return Owner.unknown();
        }
        return resolvePath(owner, context, new LinkedHashSet<>(), headType);
    }

    /**
     * The owner of an access or of a call, with the names that are already
     * on the way.
     *
     * <p>The set is what stops the walk when it comes back to a name it has
     * already been: two variables that call each other say nothing about a
     * type, and the walk has to end somewhere.
     */
    private Owner resolveOwnerOf(String owner, MethodContext context, Set<String> visiting) {
        if (owner == null || owner.isBlank()) {
            return Owner.unknown();
        }
        return resolvePath(owner, context, visiting);
    }

    private Owner resolvePath(String path, MethodContext context, Set<String> visiting) {
        return resolvePath(path, context, visiting, null);
    }

    /**
     * The type of the object a call or an access is made on, when the
     * receiver is the name of the body that holds it.
     *
     * <p>A method binds its receiver: the first parameter of the method is
     * the receiver, and the class that declares the method is the type of
     * it. A method that binds no receiver - "def run(helper, value)" -
     * leaves the name "self" free: the name belongs to the body that holds
     * the method, and the object it stands for is the one of that body.
     *
     * @param context the member the call or the access stands in
     * @return the type of the receiver, or null when the model cannot say
     */
    private TypeNode receiverType(MethodContext context) {
        return scopeType(context.method(), new LinkedHashSet<>());
    }

    /**
     * The type of the object the free names of a body stand for.
     *
     * <p>A body binds the names it uses: a parameter, a variable, a class
     * that it declares and a definition that it declares. A member that
     * binds no receiver - "def run(helper, value)" - leaves the name
     * "self" free: the name belongs to the body that holds the member, and
     * the object it stands for is the one of that body.
     *
     * <p>The body that holds a member is the body of the member that holds
     * it: a class that a body declares stands in the body of that member,
     * and a definition that a body declares stands in it as well. The scope
     * of a member that binds a receiver is the class that declares it, and
     * the scope of a member that binds no receiver is the scope of the
     * member that holds it.
     *
     * <p>The body of a class of the module is held by the module, and the
     * model cannot say what the free names of the module stand for.
     *
     * @param member   the member the body belongs to
     * @param visiting the members that are already on the way
     * @return the type of the scope, or null when the model cannot say
     */
    private TypeNode scopeType(BehaviouralNode member, Set<String> visiting) {
        if (member == null) {
            return null;
        }
        if (bindsReceiver(member)) {
            // The member binds the receiver: the class that declares it is
            // the type of the object.
            return member.owner();
        }
        BehaviouralNode scope = scopeOf(member);
        if (scope == null || !visiting.add(scope.fqn())) {
            // The body stands in the module, or the chain of the scopes is
            // a loop: the model cannot say what the free names stand for.
            return null;
        }
        return scopeType(scope, visiting);
    }

    /**
     * Whether the member binds the receiver of its body.
     *
     * <p>A method binds its receiver: the first parameter of the method is
     * the receiver, and the class that declares the method is the type of
     * it. A method that binds no receiver - "def run(helper, value)" -
     * leaves the name "self" free, and a function of a module binds none.
     *
     * @param member the member
     * @return whether the member binds a receiver
     */
    private static boolean bindsReceiver(BehaviouralNode member) {
        return member.owner() != null && !member.isStatic();
    }

    /**
     * The member whose body holds the body of the member.
     *
     * <p>A definition that a body declares stands in the body of the member
     * that holds it: the definition "helper" of the body of "run" of the
     * class "Order" stands in the body of "run". A class that a body
     * declares stands in the body of the member that holds it as well: the
     * class "Line" that the body of "total" declares stands in the body of
     * "total".
     *
     * <p>A method of a class of the module stands in the body of its
     * class, and the body of a class of the module is held by the module.
     * The scope of such a method is null.
     *
     * @param member the member
     * @return the member that holds the body, or null when the module holds
     *         the body
     */
    private BehaviouralNode scopeOf(BehaviouralNode member) {
        String name = member.simpleName();
        String path = pathOf(member);
        if (name != null && name.indexOf('.') > 0) {
            // A definition that a body declares: the name carries the name
            // of the member that holds it, and the path of the member is
            // the path of the holder without the name of the definition.
            int dot = path.lastIndexOf('.');
            return dot < 0
                    ? null
                    : memberByPath(member.sourceFile(), path.substring(0, dot));
        }
        TypeNode owner = member.owner();
        if (owner == null) {
            // A function of the module: the module holds its body.
            return null;
        }
        String holder = owner.fqn() == null
                ? null
                : holderPathByType.get(owner.fqn());
        if (holder == null) {
            // A class of the module: the module holds the body of its
            // class.
            return null;
        }
        return memberByPath(member.sourceFile(), holder);
    }

    private Owner resolvePath(String path,
                              MethodContext context,
                              Set<String> visiting,
                              String headType) {
        String[] segments = path.split("\\.");
        if (segments.length == 0) {
            // A path that is nothing but dots ("...") says nothing about a
            // type: the split of it is empty.
            return Owner.unknown();
        }
        Owner current;
        String head = segments[0];
        if ("self".equals(head)) {
            current = Owner.of(receiverType(context));
        } else if ("cls".equals(head)) {
            // "cls" is the class of the method in a class method, and the
            // parameter of the method when the method takes one: the
            // parameter shadows the class, and its annotation says what it
            // is.
            PythonFacts.Var parameter = context.variables().get("cls");
            if (parameter != null && parameter.type() != null) {
                current = ownerOfVariable(parameter, context, visiting);
            } else if (isDescriptorAccessor(context)) {
                // The "cls" of a descriptor is the class that holds the
                // descriptor, and not the class that declares it: the
                // model does not know which class holds it.
                current = Owner.unknown();
            } else {
                current = Owner.of(context.enclosingType());
            }
        } else if (head.indexOf('(') >= 0) {
            // The head of the chain is a call: "a().b()" holds what the
            // call of "a" returns. The call alone is what the chain starts
            // from: the segments that follow it are walked by the loop
            // below, and the call must not be walked a second time.
            Owner chained = ownerOfChain(head, context, visiting);
            if (chained == null) {
                return Owner.unknown();
            }
            current = chained;
        } else {
            Owner narrowed = narrowedOwner(headType, context);
            if (narrowed != null
                    && (narrowed.type() != null || narrowed.isBuiltin())) {
                // A guard says what the object at the head of the chain is,
                // and the chain is walked from that type.
                current = narrowed;
            } else {
                PythonFacts.Var variable = context.variables().get(head);
                if (variable == null) {
                    // The name is not a local variable. The binding of the
                    // module that writes it comes first: the module may bind
                    // the name to a global of its own, and the class of the
                    // project that carries the same simple name is a
                    // different class.
                    ModuleBinding binding = moduleBinding(head, context);
                    // It may be the name of a
                    // class of the project, as in "Tally.calls": the attribute
                    // of a class is read through the name of the class, and the
                    // class is the owner of the access.
                    TypeNode named;
                    if (binding.bound()) {
                        named = binding.type();
                    } else if (bindsForeignName(head, context)) {
                        // The name stands for something outside the
                        // project: it is not the class of the project that
                        // carries the same simple name.
                        return Owner.unknown();
                    } else {
                        named = resolveTypeName(head, context);
                    }
                    if (named == null) {
                        // The name may be bound by an import to a value of a
                        // module of the project: "from shop.tokens import
                        // Token" binds the name "Token" to the object the module
                        // holds, and the attribute is read on that object.
                        named = typeOfImportedValue(head, context);
                        if (named == null) {
                            return Owner.unknown();
                        }
                    }
                    current = Owner.of(named);
                } else if (!visiting.add(head)) {
                    return Owner.unknown();
                } else {
                    current = ownerOfVariable(variable, context, visiting);
                }
            }
        }
        for (int i = 1; i < segments.length; i++) {
            TypeNode currentType = current.type();
            if (currentType == null) {
                // The chain ended already: on an object of the standard
                // library, or on something nothing is known about.
                return current;
            }
            TypeNode next = fieldType(currentType, segments[i]);
            if (next != null) {
                current = current.isBuilt() || isBuiltField(currentType, segments[i])
                        ? Owner.built(next)
                        : Owner.of(next);
                continue;
            }
            TypeNode called = typeOfCallSegment(currentType, segments[i], context,
                    visiting);
            if (called != null) {
                // The segment is a call: "self.to_base().describe()" holds
                // what the call returns.
                current = Owner.of(called);
                continue;
            }
            Container container = builtinFieldType(currentType, segments[i]);
            if (container != null) {
                current = Owner.container(container);
                continue;
            }
            return Owner.unknown();
        }
        return current;
    }

    /**
     * The type that a call made on a type returns.
     *
     * <p>A chain may call a member on the result of another call:
     * {@code self.to_base().describe()} calls {@code describe} on what
     * {@code to_base} returns. The segment of the chain is then the call
     * itself, and the type of the segment is the type that the call
     * returns.
     *
     * @param type     the type the call is made on
     * @param segment  the segment of the chain, as it was written
     * @param context  the member the chain stands in
     * @param visiting the names that are already on the way
     * @return the type the call returns, or null when the call says
     *         nothing about one
     */
    private TypeNode typeOfCallSegment(TypeNode type, String segment,
                                       MethodContext context, Set<String> visiting) {
        int open = segment.indexOf('(');
        if (open <= 0) {
            return null;
        }
        String name = segment.substring(0, open).trim();
        if (name.isEmpty()) {
            return null;
        }
        if (name.indexOf('.') >= 0) {
            // The call is made on the result of another call: "a().b()".
            Owner chained = ownerOfChain(segment, context, visiting);
            return chained == null ? null : chained.type();
        }
        BehaviouralNode target = findMethod(type, name, -1);
        if (target == null) {
            return null;
        }
        String fqn = target.returnTypeFqn();
        if (fqn == null || fqn.isBlank()) {
            return null;
        }
        return builder.typeByFqn(fqn);
    }

    /**
     * The owner that a guard gives the object it tests.
     *
     * <p>A guard of the builtin isinstance says what the object is: the
     * body of the guard may read the attributes of that type, and the chain
     * that reaches the object starts there. The type is read as an
     * annotation is read: it may name a type of the project, a container of
     * the standard library, or a type of the standard library.
     *
     * @param annotation the type the guard gives the object, as it was written
     * @param context    the member the guard stands in
     * @return the owner, or null when the guard names no type at all
     */
    private boolean isDescriptorAccessor(MethodContext context) {
        if (context == null || context.method() == null) {
            return false;
        }
        String name = context.method().simpleName();
        return "__get__".equals(name) || "__set__".equals(name)
                || "__delete__".equals(name);
    }

    private Owner narrowedOwner(String annotation, MethodContext context) {
        if (annotation == null || annotation.isBlank()) {
            return null;
        }
        String container = containerName(annotation, moduleOf(context));
        if (container != null) {
            // The guard names a container of the standard library: the
            // container is of the standard library, and the element type is
            // what it holds.
            return Owner.container(new Container(container,
                    resolveContainerElement(annotation, context)));
        }
        TypeNode project = resolveProjectType(annotation, context);
        if (project != null) {
            return Owner.of(project);
        }
        // The name may be bound by an import to a class of the project: the
        // guard names that class, and the class is what the module the
        // import names holds under that name.
        TypeNode bound = classBoundByImport(unquote(annotation), context);
        if (bound != null) {
            return Owner.of(bound);
        }
        String builtin = builtinAnnotation(annotation);
        if (builtin != null) {
            return Owner.builtin(builtin);
        }
        return null;
    }

    /**
     * The class that an import binds a name to.
     *
     * <p>An import binds a name to a name of a module: "from shop.models
     * import Order" binds the name "Order" to the class "Order" of the
     * module "shop.models". A guard that names the class names the class the
     * import binds, and the class is what the imported module holds under
     * that name.
     *
     * @param name    the name, as it was written
     * @param context the member the guard stands in
     * @return the class, or null when the name is bound to no class
     */
    private TypeNode classBoundByImport(String name, MethodContext context) {
        Module module = moduleOf(context);
        if (module == null || module.file() == null) {
            return null;
        }
        PythonFacts.Import imported = importOf(context, name);
        if (imported == null) {
            imported = importOf(module.file(), name);
        }
        if (imported == null || imported.bindsModule()) {
            return null;
        }
        String path = pathOfImportedModule(imported, module);
        if (path == null) {
            return null;
        }
        String file = fileOfImportedName(path, module);
        if (file == null) {
            return null;
        }
        return typeOfModule(file, name);
    }

    /**
     * The type of the project that an annotation names.
     *
     * <p>An annotation that names a type of another module names no type of
     * the project: the import that binds the name says which module the name
     * comes from, and a module outside the project is not part of the model.
     *
     * @param annotation the annotation as it was written
     * @param context    the member the annotation stands in
     * @return the type, or null when the annotation names no type of the
     *         project
     */
    TypeNode resolveProjectType(String annotation, MethodContext context) {
        String text = unquote(annotation);
        TypeNode self = selfType(text, context == null ? null : context.enclosingType());
        if (self != null) {
            // The name says the class that holds the member, and the member
            // is in a class: the class is what the name stands for.
            return self;
        }
        if (containerName(text, moduleOf(context)) != null) {
            // The annotation names a container of the standard library: the
            // container is of the standard library, and the element type is
            // what it holds.
            return null;
        }
        if (isForeignAnnotation(text, context)) {
            return null;
        }
        return resolveTypeName(text, context);
    }

    /**
     * The type of the project that an annotation names.
     *
     * <p>An annotation that names a type of another module names no type of
     * the project: the import that binds the name says which module the name
     * comes from, and a module outside the project is not part of the model.
     *
     * @param annotation the annotation as it was written
     * @param context    the package the name was written in
     * @param module     the module the name was written in, null when it is
     *                   not known
     * @return the type, or null when the annotation names no type of the
     *         project
     */
    /**
     * Whether a name carries the module it comes from.
     *
     * <p>A name with a dot in it names a class of a module: "lzma.LZMACompressor"
     * names the class "LZMACompressor" of the module "lzma". A class of the
     * project that carries the same simple name is a different class, and
     * the frontend may not take it for the one the name names.
     *
     * @param name the name as it was written
     * @return whether the name names a class of a module
     */
    private static boolean isQualifiedName(String name) {
        if (name == null) {
            return false;
        }
        String value = name.trim();
        if (value.isEmpty() || value.indexOf('[') >= 0) {
            // A name that takes type arguments names no module.
            return false;
        }
        return value.indexOf('.') > 0 && isTypeName(value);
    }

    TypeNode resolveProjectType(String annotation, PackageNode context, Module module) {
        return resolveProjectType(annotation, context, module, null);
    }

    /**
     * The type of the project that an annotation names, when the annotation
     * stands in a class.
     *
     * <p>An annotation of a class body may name the class itself: "Self"
     * says that the member holds or returns the object of the class that
     * holds it, and the class is what the name stands for there.
     *
     * @param annotation the annotation as it was written
     * @param context    the package the name was written in
     * @param module     the module the name was written in, null when it is
     *                   not known
     * @param enclosing  the class the annotation stands in, null when the
     *                   annotation stands outside of a class
     * @return the type, or null when the annotation names no type of the
     *         project
     */
    TypeNode resolveProjectType(String annotation, PackageNode context, Module module,
                                TypeNode enclosing) {
        String text = unquote(annotation);
        TypeNode self = selfType(text, enclosing);
        if (self != null) {
            // The name says the class that holds the annotation, and the
            // annotation is in a class: the class is what the name stands
            // for.
            return self;
        }
        if (containerName(text, module) != null) {
            // The annotation names a container of the standard library: the
            // container is of the standard library, and the element type is
            // what it holds.
            return null;
        }
        if (module != null && isForeignAnnotation(text, module)) {
            return null;
        }
        if (module != null && isQualifiedName(text)) {
            // The name carries the module it comes from: "lzma.LZMACompressor"
            // names the class of the module "lzma", and not the class of the
            // project that carries the same simple name. The module says
            // which class that is, and the resolver needs it to say so.
            return resolveTypeName(text, context, module,
                    new LinkedHashSet<>());
        }
        if (module != null) {
            // The module says which class a plain name means: the class it
            // declares itself, or the class an import binds the name to.
            // "from shop.models import Order" binds the name "Order" to the
            // class "Order" of the module "shop.models", and the class of
            // another module that carries the same simple name is a
            // different class.
            //
            // The type of an attribute is the class that the call that
            // writes it builds, and the call reads the name the way the
            // module binds it. A name that the module binds to nothing of
            // the project says nothing about a class, and the class of
            // another module that carries the same simple name is not it.
            TypeNode bound = resolveBuiltClass(text, module);
            if (bound != null) {
                return bound;
            }
        }
        return resolveTypeName(text, context);
    }

    /**
     * The types of the project that an annotation names besides the type it
     * describes.
     *
     * <p>An annotation may name several types: {@code Union[Order, Customer]}
     * describes a member that holds an order or a customer, and the member
     * depends on both of them. The type the annotation describes is the
     * first of them, and the others are the dependencies that were missing.
     *
     * @param annotation the annotation as it was written
     * @param context    the member the annotation stands in
     * @return the types, without a repetition
     */
    List<TypeNode> resolveAdditionalTypes(String annotation,
                                          MethodContext context) {
        TypeNode primary = resolveProjectType(annotation, context);
        List<TypeNode> extras = new ArrayList<>();
        if (annotation == null || context == null) {
            return extras;
        }
        for (String name : annotationTypeNames(annotation)) {
            TypeNode named = resolveProjectType(name, context);
            if (named == null || named == primary
                    || holdsType(extras, named.fqn())) {
                continue;
            }
            extras.add(named);
        }
        return extras;
    }

    /**
     * The types of the project that an annotation names besides the type it
     * describes.
     *
     * <p>An annotation may name several types: {@code Union[Order, Customer]}
     * describes an attribute that holds an order or a customer, and the
     * class depends on both of them. The type the annotation describes is
     * the first of them, and the others are the dependencies that were
     * missing.
     *
     * @param annotation the annotation as it was written
     * @param context    the package the name was written in
     * @param module     the module the name was written in, null when it is
     *                   not known
     * @return the types, without a repetition
     */
    List<TypeNode> resolveAdditionalTypes(String annotation,
                                          PackageNode context,
                                          Module module) {
        return resolveAdditionalTypes(annotation, context, module, null);
    }

    /**
     * The types of the project that an annotation names besides the type it
     * describes, when the annotation stands in a class.
     *
     * <p>An annotation of a class body may name the class itself: "Self"
     * says that the member holds or returns the object of the class that
     * holds it, and the class is what the name stands for there.
     *
     * @param annotation the annotation as it was written
     * @param context    the package the name was written in
     * @param module     the module the name was written in, null when it is
     *                   not known
     * @param enclosing  the class the annotation stands in, null when the
     *                   annotation stands outside of a class
     * @return the types, without a repetition
     */
    List<TypeNode> resolveAdditionalTypes(String annotation,
                                          PackageNode context,
                                          Module module,
                                          TypeNode enclosing) {
        TypeNode primary = resolveProjectType(annotation, context, module, enclosing);
        List<TypeNode> extras = new ArrayList<>();
        if (annotation == null) {
            return extras;
        }
        for (String name : annotationTypeNames(annotation)) {
            TypeNode named = resolveProjectType(name, context, module, enclosing);
            if (named == null || named == primary
                    || holdsType(extras, named.fqn())) {
                continue;
            }
            extras.add(named);
        }
        return extras;
    }

    /**
     * Whether a list of types holds a type of a qualified name.
     *
     * @param types the types
     * @param fqn   the qualified name
     * @return whether the list holds such a type
     */
    private static boolean holdsType(List<TypeNode> types, String fqn) {
        for (TypeNode type : types) {
            if (type.fqn().equals(fqn)) {
                return true;
            }
        }
        return false;
    }

    /**
     * The container of the standard library that an annotation names.
     *
     * <p>The annotation may name the container by the name of the language,
     * as {@code list[Order]} does, or by the name of typing, as
     * {@code List[Order]} does. The name of typing is the name of the
     * container only when it comes from typing: a project that declares a
     * class of the name "List" and does not import it from typing says
     * something else.
     *
     * @param annotation the annotation as it was written
     * @param module     the module the annotation stands in, null when it is
     *                   not known
     * @return the name of the builtin container, or null when the annotation
     *         names none
     */
    String containerName(String annotation, Module module) {
        if (annotation == null) {
            return null;
        }
        String value = unquote(annotation.trim());
        if (value.isEmpty()) {
            return null;
        }
        if (value.startsWith("final ")) {
            value = value.substring("final ".length()).trim();
        }
        if (value.contains("|")) {
            for (String part : value.split("\\|")) {
                String trimmed = part.trim();
                if (!trimmed.isEmpty() && !"None".equals(trimmed)
                        && !"NoneType".equals(trimmed)) {
                    value = trimmed;
                    break;
                }
            }
        }
        int bracket = value.indexOf('[');
        if (bracket <= 0 || !value.endsWith("]")) {
            return null;
        }
        String outer = value.substring(0, bracket).trim();
        if (BUILTIN_CONTAINERS.contains(outer)) {
            return outer;
        }
        String builtin = TYPING_CONTAINERS.get(outer);
        if (builtin == null || module == null) {
            return null;
        }
        return isForeignAnnotation(outer, module) ? builtin : null;
    }

    /**
     * Whether the name of an annotation comes from a module outside the
     * project.
     *
     * <p>A module binds a name by an import, and the import says which module
     * the name comes from: "from typing import Any" binds the name of a type
     * of the standard library, and the model does not hold it. A project that
     * has a type of the same name - the module "typing_extensions" of the
     * standard library has one - must not be taken for the type the
     * annotation names.
     *
     * @param annotation the annotation as it was written
     * @param context    the member the annotation stands in
     * @return whether the annotation names a type outside the project
     */
    private boolean isForeignAnnotation(String annotation, MethodContext context) {
        if (context == null || context.method() == null) {
            return false;
        }
        return isForeignAnnotation(annotation, moduleOf(context));
    }

    /**
     * Whether the name of an annotation comes from a module outside the
     * project.
     *
     * <p>A module binds a name by an import, and the import says which module
     * the name comes from: "from typing import Any" binds the name of a type
     * of the standard library, and the model does not hold it. A project that
     * has a type of the same name - the module "typing_extensions" of the
     * standard library has one - must not be taken for the type the
     * annotation names.
     *
     * @param annotation the annotation as it was written
     * @param module     the module the annotation stands in
     * @return whether the annotation names a type outside the project
     */
    boolean isForeignAnnotation(String annotation, Module module) {
        String plain = genericName(annotation, module);
        if (plain == null) {
            plain = cleanAnnotation(annotation);
        }
        if (plain == null || plain.isBlank() || module == null
                || !isTypeName(plain)) {
            // The name is not the name of a type: it is an expression, as
            // "..." is, and it says nothing about a type.
            return false;
        }
        int dot = plain.lastIndexOf('.');
        if (dot >= 0) {
            // The name carries the module it comes from: "typing.Any" is the
            // "Any" of the module "typing". A name that stands for a
            // module outside the project names no type of it.
            Qualifier bound = qualifierOf(plain.substring(0, dot), module);
            return bound.binding() == Binding.FOREIGN && bound.path() != null;
        }
        PythonFacts.Import imported = importOf(module.file(), plain);
        if (imported == null) {
            // No import binds the name: it may be a type of the project.
            return false;
        }
        if (imported.level() > 0) {
            // A relative import names a module of the package the file lives
            // in, and the package may hold a module that is no source: a
            // compiled extension of it. The name such an import binds
            // stands for that module, and the model holds no member of it.
            return !namesProjectModule(imported, module);
        }
        String path = pathOfModule(imported);
        return path != null && !namesModuleOfProject(path, module);
    }

    /**
     * Whether the module that an import names is a module of the project.
     *
     * <p>An import names a module, and the model holds the project: the
     * name it binds stands for that module and for nothing else. A
     * relative import names a module of the package the file lives in, and
     * the package is a part of the project - but the package may hold a
     * module that is no source: a compiled extension of it. "from
     * ._imagingft import Font" names the class of the extension
     * "PIL._imagingft", and the project holds no member of it. The path of
     * a relative import is therefore looked for among the modules the
     * project holds, and not taken for a module of the package.
     *
     * @param imported the import
     * @param module  the module that holds the import
     * @return whether the project holds the module the import names
     */
    private boolean namesProjectModule(PythonFacts.Import imported, Module module) {
        if (imported == null || module == null) {
            return false;
        }
        String path = pathOfImportedModule(imported, module);
        if (path == null || path.isEmpty()) {
            return false;
        }
        if (imported.level() > 0) {
            // The path of a relative import is the path of the module
            // inside the package the file lives in: the project holds it
            // when it holds a module of that path.
            return modulePathOfProject(path, module) != null;
        }
        return namesModuleOfProject(path, module);
    }

    /**
     * Whether a path names a module of the project.
     *
     * <p>The path of a module is relative to the root the project was found
     * under, and an import may name a module by the name it is installed
     * under: the import "from pip._internal.req import Order" names the
     * module "_internal.req" of the project when the project is the package
     * "pip" itself, and the import "from rich.console import Console" names
     * the module "_vendor.rich.console" of the project when the project
     * vendors the package "rich". A module of the project whose path ends
     * with the path of the import is a module of the project all the same.
     *
     * @param path   the path of the module, as the import names it
     * @param module the module that holds the import
     * @return whether the project holds such a module
     */
    private boolean namesModuleOfProject(String path, Module module) {
        if (path == null || path.isEmpty() || module.modules() == null) {
            return false;
        }
        for (String known : module.modules().keySet()) {
            if (path.equals(known) || path.startsWith(known + ".")) {
                // The path of the import is the path of the module.
                return true;
            }
            if (known.endsWith("." + path) || path.endsWith("." + known)) {
                // The module of the project is named by the name it is
                // installed under.
                return true;
            }
        }
        return false;
    }

    /**
     * The path of the module that an import names.
     *
     * <p>An absolute import names the module by its path, and a relative one
     * names a module of the package the file lives in.
     *
     * @param imported the import
     * @return the path of the module, or null when it is not known
     */
    private static String pathOfModule(PythonFacts.Import imported) {
        String importedModule = imported.module() == null ? "" : imported.module();
        return importedModule.isEmpty() ? null : importedModule;
    }

    /**
     * The owner of a local variable.
     *
     * <p>The annotation of the variable is the type. Without one, the
     * expression the variable was given is the clue: {@code Order()} is an
     * order, {@code self.product} is whatever the product attribute holds,
     * and {@code []} is a list of the standard library.
     */
    private Owner ownerOfVariable(PythonFacts.Var variable,
                                  MethodContext context,
                                  Set<String> visiting) {
        if (variable.type() != null) {
            String container = containerName(variable.type(), moduleOf(context));
            if (container != null) {
                // The object is a container of the standard library: the
                // element type is what the container holds and not what the
                // container is. The container may be named by the name of
                // typing, as "List[Order]" is.
                TypeNode element = resolveContainerElement(variable.type(), context);
                return Owner.container(new Container(container, element));
            }
            TypeNode annotated = resolveProjectType(variable.type(), context);
            if (annotated != null) {
                if (context.method() != null
                        && isGuessedParameter(context.method().fqn(),
                                variable.name())) {
                    // The type of the parameter is the one the call
                    // sites gave: a call site that says nothing about
                    // the type of the argument may hand another object,
                    // and the model does not know which one it is. A
                    // read of an attribute that the guessed type does
                    // not hold is not a gap of the model.
                    return Owner.guessed(annotated);
                }
                return Owner.of(annotated);
            }
            String annotatedBuiltin = builtinAnnotation(variable.type());
            if (annotatedBuiltin != null) {
                return Owner.builtin(annotatedBuiltin);
            }
        }
        if (variable.builtin() != null) {
            return Owner.builtin(variable.builtin());
        }
        String value = variable.value();
        if (value == null || value.isBlank()) {
            return Owner.unknown();
        }
        if (value.contains("(")) {
            // The value may be the result of a call made on the result of
            // another call: "a().b()" holds what "b" returns.
            Owner chained = ownerOfChain(value, context, visiting);
            if (chained != null) {
                return chained;
            }
            // "Order(...)" or "build_order(...)": the name of the class that
            // was built, or the name of a function that says what it returns.
            String callee = value.substring(0, value.indexOf('(')).trim();
            // "Order(...)": the name of the class that was built. The class
            // is a class of the project only when the module reaches it.
            TypeNode type = reachedClass(callee, context);
            if (type != null) {
                return Owner.of(type);
            }
            String builtin = builtinName(callee);
            if (builtin != null) {
                return Owner.builtin(builtin);
            }
            // "build_order(...)": a function of the project that says what it
            // returns hands back an object of that type.
            Owner returned = ownerFromReturnType(callee, context, visiting);
            if (returned != null) {
                return returned;
            }
            return Owner.unknown();
        }
        if (value.contains(".")) {
            return resolvePath(value, context, visiting);
        }
        return Owner.unknown();
    }

    /**
     * The owner of the result of a chain of calls.
     *
     * <p>A call may be made on the result of another call: "a().b()" holds
     * what "b" returns, and not what "a" returns. The frontend took the
     * name in front of the first parenthesis - the name of the first call
     * of the chain - and asked what it returns, so the variable was given
     * the type of the receiver of the last call. The reads on the variable
     * were then looked up in that type, and their absence was counted as a
     * gap in the model - and the model does not miss them: the type the
     * code means is the one the last call of the chain returns.
     *
     * @param value    the value of the variable, as it was written
     * @param context  the member the variable stands in
     * @param visiting the names that are already on the way
     * @return the owner, or null when the chain says nothing about a type
     */
    private Owner ownerOfChain(String value,
                               MethodContext context,
                               Set<String> visiting) {
        int open = lastArgumentList(value);
        if (open < 0) {
            return null;
        }
        String callee = value.substring(0, open).trim();
        int dot = callee.lastIndexOf('.');
        if (dot <= 0) {
            // The call has no receiver by name. It may have one all the
            // same: the receiver may be the result of a call, as
            // "Auth()(request)" calls the object that the call of "Auth"
            // built.
            Owner called = ownerOfCalledChain(callee, value, open,
                    context, visiting);
            if (called == null) {
                // The call is the call of a function of the project: the
                // value holds what the function returns.
                called = ownerOfPlainCall(callee, context, visiting);
            }
            if (called == null || called.type() == null) {
                return called;
            }
            // The chain may go on behind the call: "get_theme(...).difflib"
            // holds what the attribute behind the call holds.
            return ownerOfChainTail(value, open, called.type());
        }
        String receiver = callee.substring(0, dot).trim();
        String member = callee.substring(dot + 1).trim();
        if (member.isEmpty() || member.indexOf('(') >= 0) {
            return null;
        }
        TypeNode type = typeOfChainReceiver(receiver, context, visiting);
        if (type == null) {
            return null;
        }
        BehaviouralNode target = findMethod(type, member,
                argumentCount(value, open));
        if (target == null) {
            return null;
        }
        // The callee says what it returns: by its annotation when it has
        // one, and by the value that its body returns when it has not.
        TypeNode returned = typeOfMember(target, visiting);
        if (returned == null) {
            return null;
        }
        // The chain may go on behind the call: "finder.best_candidate("pip").
        // best_candidate" holds what the attribute behind the call holds,
        // and not what the call returns.
        return ownerOfChainTail(value, open, returned);
    }

    /**
     * The type that the value a body returns stands for.
     *
     * <p>The source does not always say what a member returns, and the value
     * that the body returns says it: "return self" returns an object of the
     * class that declares the member, "return Order()" returns an order, and
     * "return self.order" returns what the attribute holds.
     *
     * @param value   the value the body returns, as it was written
     * @param context the member the value stands in
     * @return the type, or null when the value says nothing about one
     */
    TypeNode resolveReturnValue(String value, MethodContext context) {
        return resolveReturnValue(value, context, new LinkedHashSet<>());
    }

    /**
     * The type that the value a body returns stands for.
     *
     * @param value    the value the body returns, as it was written
     * @param context  the member the value stands in
     * @param visiting the values and the members that are already on the way
     * @return the type, or null when the value says nothing about one
     */
    private TypeNode resolveReturnValue(String value,
                                        MethodContext context,
                                        Set<String> visiting) {
        if (value == null || value.isBlank() || context == null) {
            return null;
        }
        String text = value.trim();
        if (text.isEmpty() || !visiting.add(text)) {
            // The walk came back to a value it has already been: two bodies
            // that return each other say nothing about a type.
            return null;
        }
        try {
            // "self": the object the member is called on.
            if ("self".equals(text) || "cls".equals(text)) {
                return context.enclosingType();
            }
            // "self.name": what the attribute of the object holds.
            if (text.startsWith("self.") && isPlainName(text.substring(5))) {
                TypeNode owner = context.enclosingType();
                return owner == null ? null : fieldType(owner, text.substring(5));
            }
            // A name of the body: the value is what the variable holds.
            if (isPlainName(text)) {
                PythonFacts.Var variable = context.variables().get(text);
                if (variable == null) {
                    // The name may be a class of the project that the body
                    // returns: "return Message" returns the class itself.
                    return reachedClass(text, context);
                }
                Owner owner = ownerOfVariable(variable, context, visiting);
                if (owner == null) {
                    return null;
                }
                if (owner.isGuessed()) {
                    // The type of the variable is a guess, and the
                    // member hands back whatever it was given: the
                    // model does not know what the call returns, and
                    // it does not say that it returns nothing.
                    return null;
                }
                return owner.type();
            }
            // A call: the value is what the call returns.
            int open = lastArgumentList(text);
            if (open >= 0) {
                return typeOfCall(text, open, context, visiting);
            }
            // Any other expression: the path that leads to the value.
            Owner owner = resolvePath(text, context, visiting);
            return owner == null ? null : owner.type();
        } finally {
            visiting.remove(text);
        }
    }

    /**
     * The type that a call returns.
     *
     * <p>The callee says what it returns: the annotation of its signature
     * when it has one, and the value that its own body returns when it has
     * not.
     *
     * @param value    the call, as it was written
     * @param open     the place where the arguments of the call begin
     * @param context  the member the call stands in
     * @param visiting the values and the members that are already on the way
     * @return the type, or null when the call says nothing about one
     */
    private TypeNode typeOfCall(String value,
                                int open,
                                MethodContext context,
                                Set<String> visiting) {
        String callee = value.substring(0, open).trim();
        if (callee.isEmpty()) {
            return null;
        }
        int dot = callee.lastIndexOf('.');
        if (dot <= 0) {
            // "Order(...)": the name of the class that was built, or the
            // name of a function of the project.
            TypeNode built = reachedClass(callee, context);
            if (built != null) {
                return built;
            }
            BehaviouralNode target = findMethod(null, callee,
                    argumentCount(value, open));
            if (target == null) {
                // A partial holds the function it wraps, and the call
                // of the partial is the call of that function.
                target = partialTarget(callee, context);
            }
            return target == null ? null : typeOfMember(target, visiting);
        }
        // The call is made on something: "self.parse(...)",
        // "parser.parse(...)" or "Order().copy(...)".
        String receiver = callee.substring(0, dot).trim();
        String member = callee.substring(dot + 1).trim();
        if (member.isEmpty() || member.indexOf('(') >= 0) {
            return null;
        }
        TypeNode owner = typeOfBuiltReceiver(receiver, context);
        if (owner == null) {
            owner = typeOfChainReceiver(receiver, context, visiting);
        }
        if (owner != null) {
            BehaviouralNode target = findMethod(owner, member,
                    argumentCount(value, open));
            if (target != null) {
                TypeNode returned = typeOfMember(target, visiting);
                if (returned == null) {
                    return null;
                }
                // The call may be followed by the attributes of its
                // result: "Order().copy().total" holds what the
                // attribute of the result holds.
                Owner held = ownerOfChainTail(value, open, returned);
                return held == null ? null : held.type();
            }
            // The member may be an attribute that holds a class of the
            // project: "self._class()" builds an object of that class.
            TypeNode held = fieldType(owner, member);
            if (held != null) {
                return held;
            }
        }
        // The name may be a class of a module that the call builds.
        return reachedClass(callee, context);
    }

    /**
     * The type of the object that a receiver builds.
     *
     * <p>The receiver of a call may be the object that a call built:
     * "Order()" is an order, and the call made on it is made on that
     * object.
     *
     * @param receiver the receiver, as it was written
     * @param context  the member the call stands in
     * @return the type, or null when the receiver builds no object of the
     *         project
     */
    private TypeNode typeOfBuiltReceiver(String receiver, MethodContext context) {
        if (!receiver.endsWith("()")) {
            return null;
        }
        String name = receiver.substring(0, receiver.length() - 2).trim();
        if (name.isEmpty() || name.indexOf('.') >= 0 || name.indexOf('(') >= 0) {
            return null;
        }
        return reachedClass(name, context);
    }

    /**
     * The type that a member returns.
     *
     * <p>The signature of the member says what it returns when it carries an
     * annotation. When it carries none, the value that the body of the member
     * returns says it.
     *
     * @param target   the member
     * @param visiting the values and the members that are already on the way
     * @return the type, or null when the member says nothing about one
     */
    private TypeNode typeOfMember(BehaviouralNode target, Set<String> visiting) {
        String fqn = target.returnTypeFqn();
        if (fqn != null && !fqn.isBlank()) {
            TypeNode returned = builder.typeByFqn(fqn);
            if (returned != null) {
                return returned;
            }
        }
        MethodContext context = members.get(target.fqn());
        if (context == null) {
            return null;
        }
        if (!visiting.add(target.fqn())) {
            // The walk came back to a member it has already been: two
            // members that return each other say nothing about a type.
            return null;
        }
        try {
            return resolveReturnValue(context.callable().returnsValue(), context,
                    visiting);
        } finally {
            visiting.remove(target.fqn());
        }
    }

    /**
     * The type that a chain holds behind its last call.
     *
     * <p>A call may be followed by the attributes of its result: "finder.
     * find_best_candidate("pip").best_candidate" holds what the attribute
     * "best_candidate" of the result holds. The frontend took the name in
     * front of the parenthesis and asked what the call returns, and the
     * attribute behind the call was lost - so the variable was given the
     * type of the call and not the type of the attribute, and the reads on
     * it were looked up in the wrong type.
     *
     * <p>When the type of the call does not hold the attribute, the chain says
     * nothing about a type at all: the name holds nothing, and the call made
     * on it reaches nothing that the model holds. The type of the call is not
     * kept in its place - a wrong edge is worse than no edge.
     *
     * @param value    the value of the variable, as it was written
     * @param open     the place where the arguments of the call begin
     * @param returned the type that the call returns
     * @return the type that the chain holds
     */
    private Owner ownerOfChainTail(String value, int open, TypeNode returned) {
        int close = closingParenthesis(value, open);
        if (close < 0) {
            return Owner.of(returned);
        }
        String tail = value.substring(close + 1).trim();
        if (!tail.startsWith(".")) {
            return Owner.of(returned);
        }
        TypeNode current = returned;
        for (String segment : tail.substring(1).split("\\.")) {
            if (current == null || segment.isEmpty()) {
                return Owner.of(returned);
            }
            TypeNode next = fieldType(current, segment);
            if (next == null) {
                // The type does not hold the attribute: the chain says
                // nothing more about a type. The name holds nothing, and
                // the call made on it reaches nothing the model holds: a
                // wrong edge is worse than no edge.
                return Owner.unknown();
            }
            current = next;
        }
        return Owner.of(current);
    }

    /**
     * The place where the parenthesis that was opened at a place is closed.
     *
     * @param value the value, as it was written
     * @param open  the place where the parenthesis was opened
     * @return the index of the parenthesis that closes it, or -1 when the
     *         parenthesis is not closed
     */
    private static int closingParenthesis(String value, int open) {
        int depth = 0;
        for (int index = open; index < value.length(); index++) {
            char c = value.charAt(index);
            if (c == '(') {
                depth++;
            } else if (c == ')') {
                depth--;
                if (depth == 0) {
                    return index;
                }
            }
        }
        return -1;
    }

    /**
     * The type that a call whose receiver is the result of a call returns.
     *
     * <p>"Auth()(request)" calls the object that the call of "Auth" built:
     * the receiver is the result of that call, and the member that is
     * called on it is the one that the language writes on every object,
     * "__call__". The value holds what that member returns.
     *
     * @param callee   the callee, as it was written
     * @param value    the whole value, as it was written
     * @param open     the place where the arguments begin
     * @param context  the member the variable stands in
     * @param visiting the names that are already on the way
     * @return the owner, or null when the chain says nothing about a type
     */
    private Owner ownerOfCalledChain(String callee,
                                     String value,
                                     int open,
                                     MethodContext context,
                                     Set<String> visiting) {
        if (!callee.endsWith(")")) {
            // The call has no receiver: it is the call of a function, and
            // the frontend reads the value as it is written.
            return null;
        }
        TypeNode type = typeOfBuiltCall(callee, context);
        if (type == null) {
            return null;
        }
        BehaviouralNode target = findMethod(type, "__call__",
                argumentCount(value, open));
        if (target == null) {
            return null;
        }
        String fqn = target.returnTypeFqn();
        if (fqn == null || fqn.isBlank()) {
            return null;
        }
        TypeNode returned = builder.typeByFqn(fqn);
        return returned == null ? null : Owner.of(returned);
    }

    /**
     * The function that a partial of the standard library holds.
     *
     * <p>A partial binds the function it wraps: a module that writes
     * "spawn = partial(spawn_repl, ...)" binds the name "spawn" to a
     * partial that calls "spawn_repl", and a call of "spawn" is a call
     * of "spawn_repl". The name of the module binds the partial, and
     * the model holds the value of the name, so the name of the
     * function that the partial holds is known.
     *
     * <p>The function is the one of the module that binds the partial:
     * two modules may declare a function of the same name, and the
     * partial holds the one of its own module.
     *
     * @param name    the name of the call, as it was written
     * @param context the member the call stands in
     * @return the function the partial holds, or null when the name is
     *         bound to no partial
     */
    private BehaviouralNode partialTarget(String name, MethodContext context) {
        if (name == null || name.isBlank() || name.indexOf('.') >= 0) {
            return null;
        }
        Module module = moduleOf(context);
        if (module == null) {
            return null;
        }
        String wrapped = partialOf(module, name);
        if (wrapped != null) {
            return functionOfModule(module.file().path(), wrapped, -1);
        }
        // The name may be bound by an import of the module to a name of
        // another module, and that module may bind it to a partial.
        PythonFacts.Import imported = importOf(module.file(), name);
        if (imported == null) {
            return null;
        }
        String path = pathOfImportedModule(imported, module);
        if (path == null) {
            return null;
        }
        ModuleOwner source = ownerOfPath(path, module);
        if (source == null) {
            return null;
        }
        String bound = imported.bindsModule() ? name : sourceOf(imported, name);
        Module owner = modulesByFile.get(source.file());
        if (owner == null) {
            return null;
        }
        String held = partialOf(owner, bound);
        return held == null ? null : functionOfModule(owner.file().path(), held, -1);
    }

    /**
     * The function that a module binds a name to, when the module binds
     * it to a partial of the standard library.
     *
     * @param module the module that binds the name
     * @param name   the name of the call
     * @return the name of the function the partial holds, or null when
     *         the module binds the name to no partial
     */
    private static String partialOf(Module module, String name) {
        if (module == null || module.file() == null) {
            return null;
        }
        for (PythonFacts.Global global : module.file().globals()) {
            if (!name.equals(global.name())) {
                continue;
            }
            return wrappedFunction(global.value());
        }
        return null;
    }

    /**
     * The function that the value of a name holds, when the value is a
     * partial of the standard library.
     *
     * @param value the value of the name, as it was written
     * @return the name of the function the partial holds, or null when
     *         the value is no partial
     */
    private static String wrappedFunction(String value) {
        if (value == null) {
            return null;
        }
        String text = value.trim();
        if (text.startsWith("partial(")) {
            text = text.substring("partial(".length());
        } else if (text.startsWith("functools.partial(")) {
            text = text.substring("functools.partial(".length());
        } else {
            return null;
        }
        int comma = text.indexOf(',');
        if (comma >= 0) {
            text = text.substring(0, comma);
        }
        text = text.trim();
        return text.isEmpty() ? null : text;
    }

    /**
     * The owner that the call of a function holds.
     *
     * <p>A call of a function of the project holds what the function
     * returns: {@code get_theme(...)} holds a {@code Theme} when the
     * function says that it returns one. A call of a class builds an object
     * of that class, and a call of a builtin of the standard library holds
     * an object of the standard library.
     *
     * @param callee   the name of the callee, as it was written
     * @param context  the member the value stands in
     * @param visiting the names that are already on the way
     * @return the owner, or null when the call says nothing about a type
     */
    private Owner ownerOfPlainCall(String callee,
                                   MethodContext context,
                                   Set<String> visiting) {
        if (callee.indexOf('(') >= 0 || callee.indexOf('.') >= 0) {
            return null;
        }
        TypeNode built = reachedClass(callee, context);
        if (built != null) {
            return Owner.of(built);
        }
        String builtin = builtinName(callee);
        if (builtin != null) {
            return Owner.builtin(builtin);
        }
        Owner returned = ownerFromReturnType(callee, context, visiting);
        if (returned != null) {
            return returned;
        }
        // A partial holds the function it wraps, and the call of the
        // partial is the call of that function.
        BehaviouralNode wrapped = partialTarget(callee, context);
        if (wrapped != null) {
            TypeNode type = typeOfMember(wrapped, visiting);
            return type == null ? null : Owner.of(type);
        }
        return null;
    }

    /**
     * The class that a call builds.
     *
     * <p>"Auth()" builds an object of the class "Auth", and that class is
     * what the receiver of the call that follows it is.
     *
     * @param callee  the callee, as it was written
     * @param context the member the value stands in
     * @return the class, or null when the call builds no class of the project
     */
    private TypeNode typeOfBuiltCall(String callee, MethodContext context) {
        int open = callee.indexOf('(');
        if (open <= 0) {
            return null;
        }
        String name = callee.substring(0, open).trim();
        if (name.isEmpty() || name.indexOf('.') >= 0) {
            return null;
        }
        return reachedClass(name, context);
    }

    /**
     * The type of the receiver of the last call of a chain.
     *
     * <p>The receiver of a chain is a call itself: "a()" or "a().b()". The
     * first link of a chain may also be the receiver of the member, as in
     * "self.add_paragraph().add_run()": the class of the member is then the
     * type of the receiver, and the chain walks on from there.
     *
     * @param receiver the receiver, as it was written
     * @param context  the member the variable stands in
     * @param visiting the names that are already on the way
     * @return the type, or null when the receiver says nothing about one
     */
    private TypeNode typeOfChainReceiver(String receiver,
                                         MethodContext context,
                                         Set<String> visiting) {
        if (!receiver.endsWith(")")) {
            // The receiver is not a call: it may be the receiver of the
            // member, as in "self.add_paragraph().add_run()", and the class
            // of the member is the type of the receiver.
            Owner owner = resolvePath(receiver, context, visiting);
            return owner == null ? null : owner.type();
        }
        String text = receiver.substring(0, receiver.length() - 1).trim();
        int open = text.lastIndexOf('(');
        if (open < 0) {
            return null;
        }
        String callee = text.substring(0, open).trim();
        if (callee.indexOf('.') >= 0) {
            // A chain of its own: "a().b()".
            Owner owner = ownerOfChain(receiver, context, visiting);
            if (owner != null && owner.type() != null) {
                return owner.type();
            }
            // The name may be a class that a module of the project holds,
            // as "email.parser.BytesHeaderParser()" is.
            return reachedClass(callee, context);
        }
        // "a()": the name of a class of the project builds an object of
        // that class, and the name of a function of the project says what
        // it returns.
        TypeNode built = reachedClass(callee, context);
        if (built != null) {
            return built;
        }
        Owner returned = ownerFromReturnType(callee, context, visiting);
        return returned == null ? null : returned.type();
    }

    /**
     * The place where the arguments of the last call of a value begin.
     *
     * @param value the value, as it was written
     * @return the index of the parenthesis, or -1 when the value is not a call
     */
    private static int lastArgumentList(String value) {
        int depth = 0;
        for (int index = value.length() - 1; index >= 0; index--) {
            char c = value.charAt(index);
            if (c == ')') {
                depth++;
            } else if (c == '(') {
                depth--;
                if (depth == 0) {
                    return index;
                }
            }
        }
        return -1;
    }

    /**
     * The number of arguments that the last call of a value passes.
     *
     * @param value the value, as it was written
     * @param open  the place where the arguments begin
     * @return the number of arguments
     */
    private static int argumentCount(String value, int open) {
        int depth = 0;
        int count = 0;
        boolean empty = true;
        for (int index = open + 1; index < value.length(); index++) {
            char c = value.charAt(index);
            if (c == '(' || c == '[' || c == '{') {
                depth++;
            } else if (c == ')' || c == ']' || c == '}') {
                if (depth == 0) {
                    break;
                }
                depth--;
            } else if (c == ',' && depth == 0) {
                count++;
            }
            if (!Character.isWhitespace(c)) {
                empty = false;
            }
        }
        return empty ? 0 : count + 1;
    }

    /**
     * The owner of the result of a call.
     *
     * <p>A function of the project that says what it returns gives the type
     * of the object it hands back: {@code customer = build_customer(...)}
     * holds a {@code Customer} when {@code build_customer} says it returns
     * one, and the reads on that customer belong to that type. Without the
     * annotation there is nothing to say, and the owner stays unknown.
     *
     * @param callee  the name of the callee, as it was written
     * @param context the member the call stands in
     * @return the owner, or null when the callee does not say what it returns
     */
    private Owner ownerFromReturnType(String callee, MethodContext context, Set<String> visiting) {
        if (!visiting.add(callee)) {
            // The walk came back to a name it has already been: two
            // variables that call each other say nothing about a type, so
            // the walk ends here instead of going round and round.
            return null;
        }
        BehaviouralNode target = findCallee(callee, context, visiting);
        if (target == null) {
            return null;
        }
        // The callee says what it returns: by its annotation when it has
        // one, and by the value that its body returns when it has not.
        TypeNode type = typeOfMember(target, visiting);
        return type == null ? null : Owner.of(type);
    }

    /**
     * The type of an expression that stands in a call.
     *
     * <p>The expression is the text of the source, the way the facts keep
     * it: a name, a path, or a call. The type is the one of the project that
     * the expression names - the class that was built, the type that a
     * function returns, or the type of the variable or of the attribute the
     * expression reads.
     *
     * @param expression the expression as it was written
     * @param context    the member the expression stands in
     * @return the type of the project, or null when the expression says
     *         nothing about a type
     */
    TypeNode typeOfExpression(String expression, MethodContext context) {
        if (expression == null || expression.isBlank()) {
            return null;
        }
        String value = expression.trim();
        if (value.contains("(")) {
            String callee = value.substring(0, value.indexOf('(')).trim();
            TypeNode built = reachedClass(callee, context);
            if (built != null) {
                return built;
            }
            Owner returned = ownerFromReturnType(callee, context, new LinkedHashSet<>());
            return returned == null ? null : returned.type();
        }
        if (value.contains(".")) {
            return resolveOwnerOf(value, context).type();
        }
        PythonFacts.Var variable = context.variables().get(value);
        if (variable == null) {
            return null;
        }
        return ownerOfVariable(variable, context, new LinkedHashSet<>()).type();
    }

    /**
     * The member a call names.
     *
     * <p>A name without a receiver is a function of the module or a method
     * of the body; a name with a receiver is a method of the type the
     * receiver holds. A name that two of them share says nothing: the name
     * alone does not tell them apart.
     */
    private BehaviouralNode findCallee(String callee, MethodContext context, Set<String> visiting) {
        if (callee == null || callee.isBlank()) {
            return null;
        }
        int dot = callee.lastIndexOf('.');
        if (dot < 0) {
            // A name without a receiver reaches the module level in Python:
            // inside a body a method of a class needs its receiver, so the
            // methods of the classes are no candidates here. Two functions
            // of the project that carry the name say nothing, for the name
            // alone does not tell them apart.
            BehaviouralNode found = null;
            for (BehaviouralNode candidate : methodsBySimpleName.getOrDefault(callee, List.of())) {
                if (candidate.owner() != null) {
                    continue;
                }
                if (found != null) {
                    return null;
                }
                found = candidate;
            }
            // The member says what it returns by its annotation when it
            // carries one, and by the value that its body returns when it
            // carries none: the caller asks the body of the member.
            return found;
        }
        Owner receiver = resolveOwnerOf(callee.substring(0, dot), context, visiting);
        if (receiver.type() == null) {
            return null;
        }
        BehaviouralNode target = findMethod(receiver.type(), callee.substring(dot + 1), -1);
        if (target == null) {
            return null;
        }
        // The member says what it returns by its annotation when it
        // carries one, and by the value that its body returns when it
        // carries none: the caller asks the body of the member.
        return target;
    }

    /**
     * The function that a call without a receiver names.
     *
     * <p>A name without a receiver reaches the module level of Python: it is
     * a function of the module the call stands in. The module of the caller
     * comes first, because that is what the language says: the name of the
     * module is looked for before any other. When the module of the caller
     * holds no function of that name, the functions of the project are
     * looked at, because the name may come from an import.
     *
     * @param context  the member the call stands in
     * @param name     the name of the function
     * @param argCount the number of arguments at the call site, or -1 when
     *                 the call site does not say
     * @return the function, or null when the call does not tell which one it is
     */
    BehaviouralNode findModuleFunction(MethodContext context, String name, int argCount) {
        if (context == null || context.method() == null) {
            return null;
        }
        // A definition that the body of the caller declares is a local name,
        // and it shadows the names of the module.
        BehaviouralNode nested = nestedDefinition(context, name, argCount);
        if (nested != null) {
            return nested;
        }
        Module module = modulesByFile.get(context.method().sourceFile());
        if (module != null) {
            BehaviouralNode own = functionOfModule(module.file().path(), name, argCount);
            if (own != null) {
                return own;
            }
        }
        return findMethod(null, name, argCount);
    }

    /**
     * The definition that the body of the member declares.
     *
     * <p>A definition that a body declares is a member of its own, and the
     * name of that member carries the name of the member that holds it: the
     * definition "helper" of the body of "run" is the member
     * "run.helper". A definition that the body closes over is a member of
     * the member that holds it: the definition "sibling" of the body of
     * "run.helper" is the member "run.sibling".
     *
     * @param context  the member the call stands in
     * @param name     the name of the definition
     * @param argCount the number of arguments at the call site, or -1 when
     *                 the call site does not say
     * @return the member, or null when the body declares no such definition
     */
    private BehaviouralNode nestedDefinition(MethodContext context,
                                             String name,
                                             int argCount) {
        String simple = context.method().simpleName();
        if (simple == null || simple.isBlank() || name == null || name.isBlank()) {
            return null;
        }
        BehaviouralNode own = memberOf(context.enclosingType(),
                simple + "." + name, argCount);
        if (own != null) {
            return own;
        }
        int dot = simple.lastIndexOf('.');
        if (dot < 0) {
            return null;
        }
        return memberOf(context.enclosingType(),
                simple.substring(0, dot) + "." + name, argCount);
    }

    /**
     * The member of a type that carries the given name.
     *
     * <p>A definition that a body declares is a member of the type that
     * holds the body, and it is never a member of an ancestor of it, so
     * the ancestors are not walked: the name carries the name of the
     * member that holds it, and no ancestor carries a member of that
     * name. A type that is null is the module: the members of a module
     * are the free functions of it.
     *
     * @param type     the type the member belongs to, null for a module
     * @param name     the name of the member
     * @param argCount the number of arguments at the call site, or -1 when
     *                 the call site does not say
     * @return the member, or null when the type holds no such member
     */
    private BehaviouralNode memberOf(TypeNode type, String name, int argCount) {
        List<BehaviouralNode> candidates = new ArrayList<>();
        if (type == null) {
            for (BehaviouralNode candidate
                    : methodsBySimpleName.getOrDefault(name, List.of())) {
                if (candidate.owner() == null) {
                    candidates.add(candidate);
                }
            }
        } else {
            collectMethods(type, name, candidates);
        }
        return pickByArity(candidates, argCount);
    }

    /**
     * The member a call names.
     *
     * <p>A name that belongs to one member of one class is that member. A
     * name that belongs to several is decided by the number of arguments the
     * call passes, when that leaves exactly one candidate: two classes may
     * carry a method of the same name, and the call site says how many
     * arguments it gives.
     *
     * <p>When the number of arguments leaves more than one candidate, or
     * none, the call is left alone, because a wrong link is worse than no
     * link.
     *
     * @param ownerType the type the call is made on, null when it is unknown
     * @param name      the name of the method
     * @param argCount  the number of arguments at the call site, or -1 when
     *                  the call site does not say
     */
    BehaviouralNode findMethod(TypeNode ownerType, String name, int argCount) {
        List<BehaviouralNode> candidates = new ArrayList<>();
        if (ownerType != null) {
            // The class itself comes first: a class that declares the method
            // replaces the one of its base, and that is an override and not
            // an ambiguity. Only when the class does not declare it at all
            // are the base classes looked at, level by level.
            collectMethods(ownerType, name, candidates);
            if (candidates.isEmpty()) {
                collectInheritedMethods(ownerType, name, candidates);
            }
        } else {
            // A name without a receiver reaches the module level of Python:
            // a method of a class needs its receiver, so the methods of the
            // classes are no candidates here. A builtin of the language that
            // shares its name with a method of the project - "list" and
            // "stat" are such names - is a call of the language and not a
            // call of that method.
            for (BehaviouralNode candidate
                    : methodsBySimpleName.getOrDefault(name, List.of())) {
                if (candidate.owner() == null) {
                    candidates.add(candidate);
                }
            }
        }
        return pickByArity(candidates, argCount);
    }

    /**
     * The member that the number of arguments picks.
     *
     * <p>A name that belongs to one member is that member. A name that
     * belongs to several is decided by the number of arguments the call
     * passes, when that leaves exactly one candidate: two members of the
     * same name may take the same number of arguments, and the call site
     * cannot tell them apart then.
     *
     * @param candidates the members of that name
     * @param argCount   the number of arguments at the call site, or -1 when
     *                   the call site does not say
     * @return the member, or null when the call does not tell which one it is
     */
    private BehaviouralNode pickByArity(List<BehaviouralNode> candidates, int argCount) {
        if (candidates.size() == 1) {
            return candidates.get(0);
        }
        if (argCount < 0) {
            return null;
        }
        BehaviouralNode found = null;
        for (BehaviouralNode candidate : candidates) {
            if (candidate.parameterTypes().size() != argCount) {
                continue;
            }
            if (found != null) {
                // Two members of the same name and the same number of
                // arguments: the call cannot be resolved to one of them.
                return null;
            }
            found = candidate;
        }
        return found;
    }

    /**
     * The methods of the base classes, level by level.
     *
     * <p>The first level that declares the method is the one that counts: a
     * class that does not declare the method itself has it from the nearest
     * base that declares it, and a base further up that carries the same
     * name is overridden by that one. It is therefore not a second
     * candidate: two methods of the same name in the same class are an
     * ambiguity, one in the class and one in its base are an override.
     */
    private void collectInheritedMethods(TypeNode type, String name, List<BehaviouralNode> out) {
        // The ancestors are looked at level by level: the bases of the
        // class come first, and the bases of those come after them. The
        // level that declares the method is the one that counts, and the
        // levels above it are not looked at: a base that carries the same
        // name further up is overridden by the one that is nearer, and it
        // is not a second candidate.
        List<TypeNode> level = new ArrayList<>(type.superTypes());
        Set<String> seen = new LinkedHashSet<>();
        while (!level.isEmpty()) {
            List<TypeNode> next = new ArrayList<>();
            for (TypeNode superType : level) {
                if (!seen.add(superType.fqn())) {
                    continue;
                }
                List<BehaviouralNode> declared = new ArrayList<>();
                collectMethods(superType, name, declared);
                if (!declared.isEmpty()) {
                    // The first base of the level that declares the method
                    // is the one that counts: the method resolution order
                    // of Python reaches the bases in the order they are
                    // written, and the first one that carries the name
                    // shadows the ones that come after it.
                    for (BehaviouralNode member : declared) {
                        if (!holds(out, member)) {
                            out.add(member);
                        }
                    }
                    return;
                }
                next.addAll(superType.superTypes());
            }
            level = next;
        }
    }

    /**
     * Whether the members found so far hold the member already.
     *
     * <p>The same member may be reached through two paths of the
     * inheritance: "class Cmd(Left, Right)" reaches the member of the base
     * of both, and that member is one member and not two. The call that
     * names it is not an ambiguity then, and the frontend may not leave it
     * unlinked because of it.
     *
     * @param out    the members that were found so far
     * @param member the member to add
     * @return whether the members hold it already
     */
    private static boolean holds(List<BehaviouralNode> out, BehaviouralNode member) {
        for (BehaviouralNode candidate : out) {
            if (candidate.fqn().equals(member.fqn())) {
                return true;
            }
        }
        return false;
    }

    private void collectMethods(TypeNode type, String name, List<BehaviouralNode> out) {
        for (BehaviouralNode method : type.members()) {
            if (method.simpleName().equals(name)) {
                out.add(method);
            }
        }
    }

    /**
     * The attributes that every object has, and the ones that every class
     * has.
     *
     * <p>They come from the data model of Python: the language writes them,
     * not the project, so their absence from the model is not a gap in it.
     */
    private static final Set<String> BUILTIN_ATTRIBUTES = Set.of(
            "__class__", "__dict__", "__doc__", "__dir__", "__eq__", "__format__",
            "__ge__", "__getattribute__", "__hash__", "__init__", "__init_subclass__",
            "__le__", "__lt__", "__ne__", "__new__", "__reduce__", "__reduce_ex__",
            "__repr__", "__setattr__", "__sizeof__", "__str__", "__subclasshook__",
            "__mro__", "__bases__", "__subclasses__", "__qualname__", "__module__",
            "__name__",
            // Python 3.11 gave every object a state of its own, and the
            // names of it belong to the language and not to the project.
            "__getstate__", "__setstate__");

    /** Whether the attribute belongs to every object and not to the project. */
    public static boolean isBuiltinAttribute(String name) {
        return BUILTIN_ATTRIBUTES.contains(name);
    }

    /**
     * The attributes that every class has.
     *
     * <p>They come from the data model of Python: the interpreter writes
     * them, not the project, so their absence from the model is not a gap
     * in it. The annotations of the class and the slots it holds are
     * written by the class itself or by the machinery that builds it, and
     * the weak reference it supports is written by the interpreter.
     */
    private static final Set<String> CLASS_ATTRIBUTES = Set.of(
            "__annotations__", "__slots__", "__weakref__",
            // The abstract methods of the class: the machinery of "abc"
            // writes them down.
            "__abstractmethods__",
            // The type parameters of the class (PEP 695) and the ones of
            // the generic class (PEP 484).
            "__type_params__", "__parameters__",
            // The bases the class was built with, the attributes it writes
            // on itself and the line it was written on (Python 3.12 and
            // Python 3.13).
            "__orig_bases__", "__static_attributes__", "__firstlineno__",
            // The base of the class and the ones it was built with: the
            // machinery of the type writes them down.
            "__base__", "__bases__");

    /**
     * The attributes that every function has.
     *
     * <p>They come from the data model of Python: the interpreter writes
     * them, not the project, so their absence from the model is not a gap
     * in it. A method has them as well: the function it wraps is its
     * "__func__", the object it is bound to is its "__self__", and the
     * class it was written in is its "__objclass__".
     */
    private static final Set<String> FUNCTION_ATTRIBUTES = Set.of(
            "__code__", "__globals__", "__defaults__", "__kwdefaults__",
            "__closure__", "__func__", "__self__", "__objclass__",
            "__annotate__", "__annotate_func__");

    /**
     * The attributes that every generator and every coroutine has.
     *
     * <p>They come from the data model of Python: the interpreter writes
     * them, not the project, so their absence from the model is not a gap
     * in it.
     */
    private static final Set<String> GENERATOR_ATTRIBUTES = Set.of(
            "gi_code", "gi_frame", "gi_running", "gi_yieldfrom",
            "cr_code", "cr_frame", "cr_await", "cr_running");

    /**
     * The attributes that the machinery of the enum gives to an enum.
     *
     * <p>An enum of the standard library gets them at run time, and the
     * source does not write them down: the name of a member and the
     * value of it are properties of the machinery, and the maps that
     * hold the members are class attributes of it.
     */
    private static final Set<String> ENUM_ATTRIBUTES = Set.of(
            "name", "value", "_name_", "_value_", "_member_map_",
            "_value2member_map_", "_member_names_", "_missing_",
            "_generate_next_value_", "_order_", "_boundary_",
            "_numeric_repr_", "_ignore_",
            // The map of the members of the enum: the machinery of the
            // module writes it on the class.
            "__members__");

    /**
     * The attributes that the machinery of the data classes writes on a
     * data class.
     *
     * <p>The decorator of the standard library builds the class at run
     * time, and the machinery writes the fields of it and the parameters
     * of it on it. The project does not write them down, so the model
     * holds no attribute for them, and their absence from the model is not
     * a gap in it.
     */
    private static final Set<String> DATA_CLASS_ATTRIBUTES = Set.of(
            "__dataclass_fields__", "__dataclass_params__");

    /**
     * The attributes that the machinery of the data classes writes on a
     * data class for the pattern matching of the language.
     *
     * <p>The machinery writes the names of the fields that the pattern
     * matching uses on the class, and it does so unless it is told not
     * to. The project does not write them down, so the model holds no
     * attribute for them, and their absence from the model is not a gap
     * in it.
     */
    private static final Set<String> MATCH_ARG_ATTRIBUTES = Set.of(
            "__match_args__");

    /**
     * The attributes that the machinery of the typed dictionaries writes
     * on a typed dictionary.
     *
     * <p>The factory of the standard library builds the class at run time,
     * and the machinery writes the keys that are required and the keys
     * that are optional on it. The project does not write them down, so
     * the model holds no attribute for them, and their absence from the
     * model is not a gap in it.
     */
    private static final Set<String> TYPED_DICT_ATTRIBUTES = Set.of(
            "__total__", "__optional_keys__", "__required_keys__");

    /**
     * The attributes that the decorator of typing writes on the class it
     * decorates.
     *
     * <p>The marker of typing tells the type checkers that they are to
     * leave the class alone. The decorator of the standard library writes
     * it on the class at run time, and the project does not write it
     * down, so the model holds no attribute for it, and its absence from
     * the model is not a gap in it.
     */
    private static final Set<String> NO_TYPE_CHECK_ATTRIBUTES = Set.of(
            "__no_type_check__");

    /**
     * The attributes that every exception of the language holds.
     *
     * <p>They come from {@code BaseException} and not from the project:
     * {@code self.args} is the tuple of the arguments the exception was
     * raised with, and no class of a project has to declare it.
     */
    private static final Set<String> EXCEPTION_ATTRIBUTES = Set.of(
            "args", "with_traceback", "add_note",
            // The attributes that the language writes on an exception when
            // it is raised: the traceback of it, the exception it was
            // raised from and the one it was raised in the context of.
            "__traceback__", "__cause__", "__context__",
            "__suppress_context__");

    /**
     * Whether an attribute belongs to the language and not to the project.
     *
     * <p>Every object has the attributes of the data model, and every
     * exception has the attributes of {@code BaseException}. Neither of them
     * has to be declared by the project, so their absence from the model is
     * not a gap in it.
     *
     * @param type the type the attribute is read from
     * @param name the name of the attribute
     * @return whether the language writes the attribute
     */
    boolean isBuiltinAttributeOf(TypeNode type, String name) {
        if (isBuiltinAttribute(name)
                || CLASS_ATTRIBUTES.contains(name)
                || FUNCTION_ATTRIBUTES.contains(name)
                || GENERATOR_ATTRIBUTES.contains(name)) {
            return true;
        }
        if (EXCEPTION_ATTRIBUTES.contains(name) && isExceptionType(type)) {
            return true;
        }
        if (DATA_CLASS_ATTRIBUTES.contains(name) && isDataClassType(type)) {
            return true;
        }
        if (MATCH_ARG_ATTRIBUTES.contains(name) && isMatchArgType(type)) {
            return true;
        }
        if (TYPED_DICT_ATTRIBUTES.contains(name) && isTypedDictType(type)) {
            return true;
        }
        if (NO_TYPE_CHECK_ATTRIBUTES.contains(name) && isNoTypeCheckType(type)) {
            return true;
        }
        return ENUM_ATTRIBUTES.contains(name) && isEnumType(type);
    }

    /**
     * Records that a type of the project is a data class.
     *
     * @param type the type that is a data class
     * @return whether the type was not marked before
     */
    boolean markDataClassType(TypeNode type) {
        return type != null && dataClassTypes.add(type.fqn());
    }

    /**
     * Whether a type of the project is a data class.
     *
     * <p>The data class may be reached through the classes of the project:
     * a class that derives from a class that is a data class is a data
     * class all the same.
     *
     * @param type the type to look at
     * @return whether the type is a data class
     */
    boolean isDataClassType(TypeNode type) {
        return isMarked(type, dataClassTypes);
    }

    /**
     * Records that a type of the project is a typed dictionary.
     *
     * @param type the type that is a typed dictionary
     * @return whether the type was not marked before
     */
    boolean markTypedDictType(TypeNode type) {
        return type != null && typedDictTypes.add(type.fqn());
    }

    /**
     * Whether a type of the project is a typed dictionary.
     *
     * @param type the type to look at
     * @return whether the type is a typed dictionary
     */
    boolean isTypedDictType(TypeNode type) {
        return isMarked(type, typedDictTypes);
    }

    /**
     * Records that a type of the project holds the names of the fields
     * that the pattern matching of the language uses.
     *
     * @param type the type that holds the names
     * @return whether the type was not marked before
     */
    boolean markMatchArgType(TypeNode type) {
        return type != null && matchArgTypes.add(type.fqn());
    }

    /**
     * Whether a type of the project holds the names of the fields that
     * the pattern matching of the language uses.
     *
     * <p>The names may be reached through the classes of the project: a
     * class that derives from a class that holds them holds them all the
     * same.
     *
     * @param type the type to look at
     * @return whether the type holds the names
     */
    boolean isMatchArgType(TypeNode type) {
        return isMarked(type, matchArgTypes);
    }

    /**
     * Records that a type of the project carries the marker of typing.
     *
     * @param type the type that carries the marker
     * @return whether the type was not marked before
     */
    boolean markNoTypeCheckType(TypeNode type) {
        return type != null && noTypeCheckTypes.add(type.fqn());
    }

    /**
     * Whether a type of the project carries the marker of typing.
     *
     * <p>The marker may be reached through the classes of the project: a
     * class that derives from a class that carries it carries it all the
     * same.
     *
     * @param type the type to look at
     * @return whether the type carries the marker
     */
    boolean isNoTypeCheckType(TypeNode type) {
        return isMarked(type, noTypeCheckTypes);
    }

    /**
     * Whether a type of the project is one of the kinds that are marked.
     *
     * <p>The kind may be reached through the classes of the project: a
     * class that derives from a class of that kind is of that kind all
     * the same.
     *
     * @param type   the type to look at
     * @param marked the types of that kind
     * @return whether the type is of that kind
     */
    private boolean isMarked(TypeNode type, Set<String> marked) {
        if (type == null) {
            return false;
        }
        Set<String> visiting = new LinkedHashSet<>();
        return isMarked(type, marked, visiting);
    }

    private boolean isMarked(TypeNode type, Set<String> marked,
                             Set<String> visiting) {
        if (type == null || !visiting.add(type.fqn())) {
            return false;
        }
        if (marked.contains(type.fqn())) {
            return true;
        }
        for (TypeNode superType : builder.superTypesOf(type)) {
            if (isMarked(superType, marked, visiting)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Records that a type of the project is an enum of the standard library.
     *
     * @param type the type that is an enum
     */
    void markEnumType(TypeNode type) {
        if (type != null) {
            enumTypes.add(type.fqn());
        }
    }

    /**
     * Whether a type of the project is an enum of the standard library.
     *
     * <p>The enum may be reached through the classes of the project: a
     * class that derives from a class that is an enum is an enum all the
     * same.
     *
     * @param type the type to look at
     * @return whether the type is an enum
     */
    boolean isEnumType(TypeNode type) {
        return isEnumType(type, new LinkedHashSet<>());
    }

    private boolean isEnumType(TypeNode type, Set<String> visiting) {
        if (type == null || !visiting.add(type.fqn())) {
            return false;
        }
        if (enumTypes.contains(type.fqn())) {
            return true;
        }
        for (TypeNode superType : builder.superTypesOf(type)) {
            if (isEnumType(superType, visiting)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Records that a type of the project derives from an exception of the
     * language.
     *
     * @param type the type that derives from the exception
     */
    void markExceptionType(TypeNode type) {
        if (type != null) {
            exceptionTypes.add(type.fqn());
        }
    }

    /**
     * Whether a type of the project is an exception of the language.
     *
     * <p>The exception may be reached through the classes of the project: a
     * class that derives from a class that derives from {@code ValueError} is
     * an exception all the same.
     *
     * @param type the type to look at
     * @return whether the type derives from an exception of the language
     */
    boolean isExceptionType(TypeNode type) {
        return isExceptionType(type, new LinkedHashSet<>());
    }

    private boolean isExceptionType(TypeNode type, Set<String> visiting) {
        if (type == null || !visiting.add(type.fqn())) {
            return false;
        }
        if (exceptionTypes.contains(type.fqn())) {
            return true;
        }
        for (TypeNode superType : builder.superTypesOf(type)) {
            if (isExceptionType(superType, visiting)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Whether a type holds a member of a name.
     *
     * <p>A name may be a method of the class: {@code self.callback} reads
     * the bound method and hands it on, and the class holds the name. The
     * model holds no attribute for it, but its absence is not a gap in the
     * model: the frontend looked for the name in the class and found it.
     *
     * @param type the type that may hold the member
     * @param name the name of the member
     * @return whether the type, or one of its bases, holds the member
     */
    /**
     * Whether a class inherits a member of a name from one of its bases.
     *
     * <p>A call of "super()" reaches a member of a base class: "super().init(...)"
     * reaches the "init" of the base. When the bases that the source names
     * declare no member of that name, the call reaches an ancestor that
     * the model does not hold.
     *
     * @param type the class that calls
     * @param name the name of the member
     * @return whether one of the bases declares the member
     */
    boolean inheritsMember(TypeNode type, String name) {
        if (type == null || name == null) {
            return false;
        }
        for (TypeNode superType : builder.superTypesOf(type)) {
            if (hasMember(superType, name)) {
                return true;
            }
        }
        return false;
    }

    boolean hasMember(TypeNode type, String name) {
        if (type == null || name == null) {
            return false;
        }
        for (BehaviouralNode member : type.members()) {
            if (member.simpleName().equals(name)) {
                return true;
            }
        }
        for (TypeNode superType : builder.superTypesOf(type)) {
            if (hasMember(superType, name)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Whether a type answers every attribute name.
     *
     * <p>A class that defines {@code __getattr__} answers every name that
     * is asked of it: the attributes it holds at run time are not written
     * down in the source, and the model holds none of them. Their absence
     * from the model is not a gap in it.
     *
     * @param type the type that may answer every name
     * @return whether the type, or one of its bases, answers every name
     */
    boolean hasDynamicAttributes(TypeNode type) {
        if (type == null) {
            return false;
        }
        if (dynamicTypes.contains(type.fqn())) {
            return true;
        }
        return hasMember(type, "__getattr__");
    }

    /**
     * Records that a class holds attributes that are created at run time.
     *
     * <p>A decorator may give the object attributes at run time: the model
     * holds no field for them, and their absence from it is not a gap in
     * it.
     *
     * @param type the class
     */
    void markDynamicAttributes(TypeNode type) {
        if (type != null) {
            dynamicTypes.add(type.fqn());
        }
    }

    /**
     * Records that a class is put together with another class at run time.
     *
     * <p>A body may build a class at run time: "type(name, bases, ns)" and
     * "types.new_class(name, bases)" build one. The bases of that class are
     * put together at run time, and every one of them has, at run time, the
     * members of the other ones. A test of the standard library is often
     * written as a mixin - a class that holds the tests and names no base
     * class at all - and the mixin is put together with the class of the
     * tests at run time.
     *
     * <p>The ancestors of the class are put together with it as well: the
     * class that is built at run time has them in its method resolution
     * order, so the body of an ancestor reaches the members of the class it
     * is put together with.
     *
     * @param fqn         the qualified name of the class
     * @param siblingFqn the qualified name of the class it is put together
     *                   with
     */
    void addRuntimeSibling(String fqn, String siblingFqn) {
        addRuntimeSibling(fqn, siblingFqn, new LinkedHashSet<>());
    }

    /**
     * Puts a class together with another class at run time, and its
     * ancestors with it as well.
     *
     * @param fqn         the qualified name of the class
     * @param siblingFqn the qualified name of the class it is put together
     *                   with
     * @param visiting   the classes that are already on the way
     */
    private void addRuntimeSibling(String fqn, String siblingFqn,
                                   Set<String> visiting) {
        if (fqn == null || siblingFqn == null || fqn.equals(siblingFqn)
                || !visiting.add(fqn)) {
            return;
        }
        runtimeSiblings.computeIfAbsent(fqn, k -> new LinkedHashSet<>())
                .add(siblingFqn);
        TypeNode type = builder.typeByFqn(fqn);
        if (type == null) {
            return;
        }
        for (TypeNode ancestor : builder.superTypesOf(type)) {
            addRuntimeSibling(ancestor.fqn(), siblingFqn, visiting);
        }
    }

    /**
     * The classes that the type is put together with at run time.
     *
     * <p>The classes a class derives from are put together with it as
     * well: a class that derives from a mixin is put together with the
     * classes the mixin is put together with.
     *
     * @param type the class
     * @return the classes, never null
     */
    Set<TypeNode> runtimeAncestors(TypeNode type) {
        Set<TypeNode> out = new LinkedHashSet<>();
        collectRuntimeAncestors(type, out, new LinkedHashSet<>());
        return out;
    }

    /**
     * Collects the classes that the type is put together with at run time.
     *
     * @param type     the class
     * @param out      the classes that were found
     * @param visiting the classes that are already on the way
     */
    private void collectRuntimeAncestors(TypeNode type, Set<TypeNode> out,
                                         Set<String> visiting) {
        if (type == null || !visiting.add(type.fqn())) {
            // Two classes that are put together with each other say nothing
            // about a member, so the walk ends here.
            return;
        }
        for (String sibling : runtimeSiblings.getOrDefault(type.fqn(), Set.of())) {
            TypeNode other = builder.typeByFqn(sibling);
            if (other != null) {
                out.add(other);
            }
        }
        for (TypeNode superType : builder.superTypesOf(type)) {
            collectRuntimeAncestors(superType, out, visiting);
        }
    }

    /**
     * The members of a name that the classes the type is put together with
     * at run time hold.
     *
     * <p>The member may be one of an ancestor of those classes: a mixin is
     * put together with a class of the tests, and the member it calls is
     * the one of the class of the tests.
     *
     * @param type the class the call is made on
     * @param name the name of the member
     * @return the members, by their qualified name, never null
     */
    Map<String, BehaviouralNode> runtimeMembers(TypeNode type, String name) {
        Map<String, BehaviouralNode> out = new LinkedHashMap<>();
        for (TypeNode ancestor : runtimeAncestors(type)) {
            collectRuntimeMembers(ancestor, name, out, new LinkedHashSet<>());
        }
        return out;
    }

    /**
     * Collects the members of a name that a class holds.
     *
     * @param type     the class
     * @param name     the name of the member
     * @param out      the members that were found
     * @param visiting the classes that are already on the way
     */
    private void collectRuntimeMembers(TypeNode type, String name,
                                       Map<String, BehaviouralNode> out,
                                       Set<String> visiting) {
        if (type == null || !visiting.add(type.fqn())) {
            return;
        }
        for (BehaviouralNode member : type.members()) {
            if (member.simpleName().equals(name)) {
                out.putIfAbsent(member.fqn(), member);
            }
        }
        for (TypeNode superType : builder.superTypesOf(type)) {
            collectRuntimeMembers(superType, name, out, visiting);
        }
    }

    /**
     * The attributes of a name that the classes the type is put together
     * with at run time hold.
     *
     * <p>The attribute may be one of those classes: a mixin holds
     * the attribute "executor_type" of the class of the tests that is put
     * together with it at run time, and the body of the class of the tests
     * reads it.
     *
     * @param type the class the access is made on
     * @param name the name of the attribute
     * @return the attributes, by their qualified name, never null
     */
    Map<String, StructuralNode> runtimeFields(TypeNode type, String name) {
        Map<String, StructuralNode> out = new LinkedHashMap<>();
        for (TypeNode ancestor : runtimeAncestors(type)) {
            collectRuntimeFields(ancestor, name, out, new LinkedHashSet<>());
        }
        return out;
    }

    /**
     * Collects the attributes of a name that a class holds.
     *
     * @param type     the class
     * @param name     the name of the attribute
     * @param out      the attributes that were found
     * @param visiting the classes that are already on the way
     */
    private void collectRuntimeFields(TypeNode type, String name,
                                      Map<String, StructuralNode> out,
                                      Set<String> visiting) {
        if (type == null || !visiting.add(type.fqn())) {
            return;
        }
        for (StructuralNode field : type.fields()) {
            if (field.simpleName().equals(name)) {
                out.putIfAbsent(field.fqn(), field);
            }
        }
        for (TypeNode superType : builder.superTypesOf(type)) {
            collectRuntimeFields(superType, name, out, visiting);
        }
    }

    /**
     * Records that a class holds attributes at run time.
     *
     * <p>A body may build a class at run time and give it attributes:
     * "setattr(cls, name, value)" does that. The classes the class is
     * built from reach the attributes as well: the class that is built at
     * run time comes before them in the method resolution order, and the
     * body of a base reaches the attributes of the class that is built
     * from it. The ancestors of the base reach them too.
     *
     * @param fqn   the qualified name of the class
     * @param names the names of the attributes
     */
    void addRuntimeAttributes(String fqn, Set<String> names) {
        addRuntimeAttributes(fqn, names, new LinkedHashSet<>());
    }

    /**
     * Records that a class holds attributes at run time, and that its
     * ancestors hold them as well.
     *
     * @param fqn      the qualified name of the class
     * @param names    the names of the attributes
     * @param visiting the classes that are already on the way
     */
    private void addRuntimeAttributes(String fqn, Set<String> names,
                                      Set<String> visiting) {
        if (fqn == null || names == null || names.isEmpty()
                || !visiting.add(fqn)) {
            return;
        }
        runtimeAttributes.computeIfAbsent(fqn, k -> new LinkedHashSet<>())
                .addAll(names);
        TypeNode type = builder.typeByFqn(fqn);
        if (type == null) {
            return;
        }
        for (TypeNode ancestor : builder.superTypesOf(type)) {
            addRuntimeAttributes(ancestor.fqn(), names, visiting);
        }
    }

    /**
     * Whether a class holds an attribute at run time.
     *
     * <p>The attribute may be one of the class that is built at run time
     * from it: the class that is built comes first in the method
     * resolution order, and the body of the class reaches it.
     *
     * @param type the class the access is made on
     * @param name the name of the attribute
     * @return whether the class holds the attribute at run time
     */
    boolean hasRuntimeAttribute(TypeNode type, String name) {
        if (type == null || name == null) {
            return false;
        }
        return runtimeAttributes.getOrDefault(type.fqn(), Set.of())
                .contains(name);
    }

    /**
     * The member that a call names.
     *
     * <p>The frontend looks the callee of a call up when it links the call,
     * and the frontend that puts classes together at run time looks it up
     * as well: it has to know which member of the project a call reaches,
     * to find the call sites of the member that is called.
     *
     * @param context the member the call stands in
     * @param call    the call
     * @return the member the call reaches, or null when it reaches none
     */
    BehaviouralNode calleeOf(MethodContext context, PythonFacts.Call call) {
        if (context == null || call == null) {
            return null;
        }
        String owner = call.owner();
        if (owner == null || owner.isBlank()) {
            return findModuleFunction(context, call.name(), call.args());
        }
        Owner resolved = resolveOwnerOf(owner, context, call.ownerType());
        if (resolved.type() == null) {
            return null;
        }
        return findMethod(resolved.type(), call.name(), call.args());
    }

    /**
     * The types that derive from the given type.
     *
     * <p>A class may leave a member to the classes that derive from it: a
     * mixin calls {@code self.acquire()} and the class that uses the mixin
     * is the one that holds the method. The frontend has to look at the
     * classes that derive from the one it is looking at to know whether the
     * project holds the name.
     *
     * @param type the type to look at
     * @return the types that derive from it, never null
     */
    List<TypeNode> subtypesOf(TypeNode type) {
        if (type == null) {
            return List.of();
        }
        indexSubtypes();
        return subtypesByFqn.getOrDefault(type.fqn(), List.of());
    }

    /** Builds the index of the types that derive from a type. */
    private void indexSubtypes() {
        if (subtypesIndexed) {
            return;
        }
        subtypesIndexed = true;
        for (TypeNode type : builder.types().values()) {
            for (TypeNode superType : new LinkedHashSet<>(builder.superTypesOf(type))) {
                subtypesByFqn.computeIfAbsent(superType.fqn(), k -> new ArrayList<>())
                        .add(type);
            }
        }
    }

    /**
     * Whether a class that derives from the given type holds a member of a
     * name.
     *
     * <p>The member may be a method or an attribute: a base class reads
     * {@code self._selector} and the class that derives from it is the one
     * that holds the attribute.
     *
     * <p>The member may also be one that the class gets from another base
     * it names: a mixin holds no attribute of its own, and the class that
     * uses the mixin names another base class as well, and the attribute
     * is the one of that base class.
     *
     * @param type the type to look at
     * @param name the name of the member
     * @return whether a class that derives from the type holds the member
     */
    boolean hasMemberInSubtype(TypeNode type, String name) {
        if (type == null || name == null) {
            return false;
        }
        for (TypeNode subtype : subtypesOf(type)) {
            if (memberNames(subtype).contains(name)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Whether a class that replaces the attribute of a class holds the
     * member.
     *
     * <p>A class may hold a class as one of its attributes, and the classes
     * that derive from it may put a class of their own there:
     * {@code _BaseNetwork._constants = _BaseConstants} gives the class the
     * class of the constants, and {@code IPv4Network._constants =
     * _IPv4Constants} replaces it with another one. The member the base
     * class reads - {@code self._constants._private_networks_exceptions} -
     * belongs to the class that replaces it, and the model does not miss it.
     *
     * @param type the type of the attribute
     * @param name the name of the member
     * @return whether a class that replaces the attribute holds the member
     */
    boolean hasMemberInReplacedAttribute(TypeNode type, String name) {
        if (type == null || name == null) {
            return false;
        }
        for (Map.Entry<String, Map<String, TypeNode>> owner : fieldTypes.entrySet()) {
            for (Map.Entry<String, TypeNode> field : owner.getValue().entrySet()) {
                if (!field.getValue().equals(type)) {
                    // The attribute holds another class.
                    continue;
                }
                TypeNode declaring = builder.typeByFqn(owner.getKey());
                if (declaring == null) {
                    continue;
                }
                for (TypeNode subtype : subtypesOf(declaring)) {
                    TypeNode replaced = fieldTypes
                            .getOrDefault(subtype.fqn(), Map.of()).get(field.getKey());
                    if (replaced == null || replaced.equals(type)) {
                        continue;
                    }
                    if (findField(replaced, name) != null
                            || hasMember(replaced, name)) {
                        // The class that replaces the attribute holds the
                        // member.
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /**
     * The names of the members a class holds, the ones of its bases
     * included.
     *
     * <p>A class may get a member from a base class it names: a mixin
     * holds no attribute of its own, and the class that uses the mixin
     * gets the attribute from another base it names. The names of the
     * members of a class are therefore the names it declares and the names
     * its bases declare.
     *
     * @param type the class
     * @return the names of the members, never null
     */
    private Set<String> memberNames(TypeNode type) {
        Set<String> names = new LinkedHashSet<>();
        collectMemberNames(type, names, new LinkedHashSet<>());
        return names;
    }

    /**
     * Collects the names of the members a class holds, its bases included.
     *
     * @param type     the class
     * @param names    the names that were found
     * @param visiting the classes that are already on the way
     */
    private void collectMemberNames(TypeNode type, Set<String> names,
                                    Set<String> visiting) {
        if (type == null || !visiting.add(type.fqn())) {
            // The class stands for itself: two classes that derive from
            // each other say nothing about a member, so the walk ends
            // here.
            return;
        }
        for (BehaviouralNode member : type.members()) {
            names.add(member.simpleName());
        }
        for (StructuralNode field : type.fields()) {
            names.add(field.simpleName());
        }
        for (TypeNode superType : type.superTypes()) {
            collectMemberNames(superType, names, visiting);
        }
    }

    /**
     * The attribute of a class, inherited attributes included.
     *
     * <p>A class inherits the attributes of its ancestors, and not only
     * the ones of its direct base: the class {@code Leaf} of a hierarchy
     * of three levels holds the attribute that the class at the bottom
     * declares. The walk goes up the whole chain of the bases.
     *
     * @param type  the class that may hold the attribute
     * @param name  the name of the attribute
     * @return the attribute, or null when no class of the chain holds it
     */
    StructuralNode findField(TypeNode type, String name) {
        return findField(type, name, new LinkedHashSet<>());
    }

    /**
     * The class that another class declares inside it.
     *
     * <p>A class may declare another class inside it: "class Outer: class
     * Inner: ..." makes "Inner" a class of the project, and the class
     * "Outer" holds it under its name. The name of the inner class carries
     * the name of the class that holds it, as "Outer.Inner" does.
     *
     * @param name     the name of the inner class, as it was written
     * @param context  the package the name was written in
     * @param module   the module the name was written in
     * @param visiting the names that are already on the way
     * @return the class, or null when the name names no class of the project
     */
    private TypeNode resolveNestedType(String name,
                                       PackageNode context,
                                       Module module,
                                       Set<String> visiting) {
        int dot = name.indexOf('.');
        if (dot <= 0 || dot == name.length() - 1) {
            return null;
        }
        String outer = name.substring(0, dot);
        String inner = name.substring(dot + 1);
        if (inner.indexOf('.') >= 0) {
            // Only a class that another class declares directly is named
            // this way: the name of a class of a class of a class carries
            // two names in front of it.
            return null;
        }
        TypeNode holder = resolveTypeName(outer, context, module, visiting);
        if (holder == null) {
            return null;
        }
        return builder.typeByFqn(holder.fqn() + "." + inner);
    }

    /**
     * The class that another class declares inside it.
     *
     * <p>A class may declare another class inside it: "class Outer: class
     * Inner: ..." makes "Inner" a class of the project, and the name of
     * the class carries the name of the class that declares it. The model
     * holds the class under that name, and the class that declares it holds
     * it under its own name as well.
     *
     * @param owner the class that declares the other one
     * @param name  the name of the inner class
     * @return the class, or null when the owner declares no class of that
     *         name
     */
    TypeNode nestedTypeOf(TypeNode owner, String name) {
        if (owner == null || name == null || name.isEmpty()) {
            return null;
        }
        return builder.typeByFqn(owner.fqn() + "." + name);
    }

    /**
     * The class that a base class names in the body of a class.
     *
     * <p>The body of a class sees the names that the class declares: "class
     * Outer: class Inner: ...; class Other(Inner): ..." derives "Other"
     * from the class "Inner" that "Outer" declares. The name is a plain
     * one, and the model holds the class under the name of the class that
     * declares it.
     *
     * <p>The name of a class that is declared inside another one is looked
     * for in the class that declares it and in the classes that declare
     * that one: the body of a class is nested in the body of the class that
     * holds it.
     *
     * @param holder the class the base class belongs to
     * @param base   the name of the base class, as it was written
     * @return the class, or null when the name names no class of the body
     */
    TypeNode resolveNestedBase(TypeNode holder, String base) {
        if (holder == null || base == null) {
            return null;
        }
        String name = baseName(base);
        if (name == null || !isTypeName(name) || name.indexOf('.') >= 0) {
            // Only a plain name can name a class of the body of a class.
            return null;
        }
        String scope = holder.fqn();
        PackageNode pkg = holder.owningPackage();
        while (true) {
            int dot = scope.lastIndexOf('.');
            if (dot < 0) {
                return null;
            }
            scope = scope.substring(0, dot);
            if (pkg != null && !scope.startsWith(pkg.fqn())) {
                // The scope has left the package of the class: the body of
                // a package holds no class.
                return null;
            }
            TypeNode found = builder.typeByFqn(scope + "." + name);
            if (found != null) {
                return found;
            }
        }
    }

    /**
     * The attribute of a class, inherited attributes included.
     *
     * @param type     the class that may hold the attribute
     * @param name     the name of the attribute
     * @param visiting the classes that are already on the way
     * @return the attribute, or null when no class of the chain holds it
     */
    private StructuralNode findField(TypeNode type, String name,
                                     Set<String> visiting) {
        if (type == null || name == null || !visiting.add(type.fqn())) {
            // The class stands for itself: two classes that derive from
            // each other say nothing about an attribute, so the walk ends
            // here.
            return null;
        }
        for (StructuralNode field : type.fields()) {
            if (field.simpleName().equals(name)) {
                return field;
            }
        }
        for (TypeNode superType : builder.superTypesOf(type)) {
            StructuralNode found = findField(superType, name, visiting);
            if (found != null) {
                return found;
            }
        }
        return null;
    }
}
