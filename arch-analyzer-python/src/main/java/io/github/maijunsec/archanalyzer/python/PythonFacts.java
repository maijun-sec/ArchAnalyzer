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

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

/**
 * The facts that the Python fact extractor reports.
 *
 * <p>The extractor is a small Python program that runs the parser of CPython
 * over a project and writes down what it found. These records are the contract
 * between that program and this frontend: the frontend reads them and never
 * looks at Python source itself.
 *
 * <p>The names of the record components are the names of the JSON fields, with
 * one exception: {@code static}, {@code async}, {@code constructor} and
 * {@code accessor} are reserved words in Java, so their components carry a
 * different name and name the field they belong to.
 */
public final class PythonFacts {

    private PythonFacts() {
    }

    /** The whole dump of one project. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Dump(@JsonProperty("files") List<SourceFile> files,
                        @JsonProperty("errors") List<SyntaxError> errors) {

        public Dump {
            files = files == null ? List.of() : List.copyOf(files);
            errors = errors == null ? List.of() : List.copyOf(errors);
        }
    }

    /** What the extractor found in one module. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record SourceFile(@JsonProperty("path") String path,
                              @JsonProperty("classes") List<ClassDef> classes,
                              @JsonProperty("functions") List<Callable> functions,
                              @JsonProperty("globals") List<Global> globals,
                              @JsonProperty("imports") List<Import> imports,
                              @JsonProperty("reexports") List<Reexport> reexports,
                              @JsonProperty("runtimeClasses") List<String> runtimeClasses,
                              @JsonProperty("calls") List<Call> calls) {

        public SourceFile {
            calls = calls == null ? List.of() : List.copyOf(calls);
            classes = classes == null ? List.of() : List.copyOf(classes);
            functions = functions == null ? List.of() : List.copyOf(functions);
            globals = globals == null ? List.of() : List.copyOf(globals);
            imports = imports == null ? List.of() : List.copyOf(imports);
            reexports = reexports == null ? List.of() : List.copyOf(reexports);
            runtimeClasses = runtimeClasses == null ? List.of() : List.copyOf(runtimeClasses);
        }
    }

    /**
     * The object whose members a module hands on to its own namespace.
     *
     * <p>The {@code source} component is the expression that names the object,
     * as it was written: "globals().update((name,
     * getattr(context._default_context, name)) for name in __all__)" hands the
     * members of "context._default_context" on to the module.
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Reexport(@JsonProperty("source") String source,
                            @JsonProperty("line") int line) {
    }

    /**
     * An import of a module.
     *
     * <p>The {@code module} component is the dotted path of the module that is
     * imported, and the {@code level} component says how many dots the
     * import had in front of it: a level of zero is an absolute import, and a
     * level of one is an import of the package the module itself lives in.
     *
     * <p>The {@code names} component holds the names the import binds: the
     * name of a plain import is its first segment, unless the import gives
     * it another name.
     *
     * <p>The {@code bindsModule} component says what the names stand for: an
     * import of a module binds the name of the module, and an import of a
     * name binds names of a module. The two are told apart, because the name
     * of a module is a module and the name of a name is not.
     *
     * <p>The {@code sources} component holds the names the bound names stand
     * for, in the order of the {@code names} component: "from . import types
     * as t" binds the name "t" to the name "types" of the package, and
     * "import a.b as c" binds the name "c" to the module "a.b".
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Import(@JsonProperty("module") String module,
                         @JsonProperty("level") int level,
                         @JsonProperty("names") List<String> names,
                         @JsonProperty("sources") List<String> sources,
                         @JsonProperty("bindsModule") boolean bindsModule,
                         @JsonProperty("fallback") boolean fallback,
                         @JsonProperty("line") int line) {

        public Import {
            names = names == null ? List.of() : List.copyOf(names);
            sources = sources == null ? List.of() : List.copyOf(sources);
        }
    }

    /**
     * A class of a module.
     *
     * <p>The {@code metaclass} component names the metaclass that builds
     * the class, as it was written: "class Foo(Base, metaclass=Meta):".
     * The metaclass is a base of the class in the type system of Python,
     * and the attributes that the methods of the metaclass write on the
     * class belong to the class. The component is null when the class
     * names no metaclass.
     *
     * <p>The {@code local} component says that the class is declared in a
     * body: the name of such a class carries the name of the member that
     * holds it, and the name of a class of the module does not. The
     * {@code holder} component names the member that holds the class, and
     * it is null when no member holds it.
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ClassDef(@JsonProperty("name") String name,
                            @JsonProperty("bases") List<String> bases,
                            @JsonProperty("metaclass") String metaclass,
                            @JsonProperty("enum") boolean enumClass,
                            @JsonProperty("dataClass") boolean dataClass,
                            @JsonProperty("typedDict") boolean typedDict,
                            @JsonProperty("matchArgs") boolean matchArgs,
                            @JsonProperty("noTypeCheck") boolean noTypeCheck,
                            @JsonProperty("line") int line,
                            @JsonProperty("end") int end,
                            @JsonProperty("fields") List<Field> fields,
                            @JsonProperty("methods") List<Callable> methods,
                            @JsonProperty("local") boolean local,
                            @JsonProperty("holder") String holder,
                            @JsonProperty("decorators") List<Decorator> decorators) {

        public ClassDef {
            bases = bases == null ? List.of() : List.copyOf(bases);
            fields = fields == null ? List.of() : List.copyOf(fields);
            methods = methods == null ? List.of() : List.copyOf(methods);
            decorators = decorators == null ? List.of() : List.copyOf(decorators);
        }
    }

    /**
     * A decorator of a class that is a call.
     *
     * <p>The {@code name} component is the name of the function the
     * decorator calls, as it was written, and the {@code arguments} component
     * holds the text of every argument of the call. A decorator that copies
     * the members of a class onto the class it decorates names that class
     * in one of its arguments.
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Decorator(@JsonProperty("name") String name,
                             @JsonProperty("arguments") List<String> arguments) {

        public Decorator {
            arguments = arguments == null ? List.of() : List.copyOf(arguments);
        }
    }

    /**
     * An attribute of a class.
     *
     * <p>A field with {@code staticMember} set is a class attribute, one
     * without is an instance attribute that the methods of the class write on
     * the receiver.
     *
     * <p>The {@code builtin} component names the type of the standard library
     * the attribute holds, when the facts know it: an attribute that is given
     * a list holds a list. Such an object is not part of the model of the
     * project, and its absence from the model is not a gap in it.
     *
     * <p>The {@code values} component names the names that the value the
     * attribute is given may be one of: an attribute that is given a name
     * holds what that name holds, and an attribute that is given a choice
     * holds one of the names the choice offers. The component is null when
     * the facts do not say what the attribute is given: an attribute that is
     * written by its name at run time carries no value.
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Field(@JsonProperty("name") String name,
                        @JsonProperty("static") boolean staticMember,
                        @JsonProperty("type") String type,
                        @JsonProperty("builtin") String builtin,
                        @JsonProperty("values") List<String> values,
                        @JsonProperty("narrowed") String narrowed,
                        @JsonProperty("line") int line,
                        @JsonProperty("end") int end) {
    }

    /**
     * A method of a class or a function of a module.
     *
     * <p>The {@code path} component says where the member stands in
     * the module: the name of the class that owns it comes first, so
     * the definition "helper" of the body of "run" of the class
     * "Order" is the member "Order.run.helper". The frontend looks a
     * class that a body declares up under the path of the member that
     * holds it.
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Callable(@JsonProperty("name") String name,
                           @JsonProperty("path") String path,
                           @JsonProperty("line") int line,
                           @JsonProperty("end") int end,
                           @JsonProperty("async") boolean asyncFunction,
                           @JsonProperty("static") boolean staticMember,
                           @JsonProperty("constructor") boolean constructorMethod,
                           @JsonProperty("accessor") boolean accessorMethod,
                           @JsonProperty("decorators") List<String> decorators,
                           @JsonProperty("dynamicAttributes") boolean dynamicAttributes,
                           @JsonProperty("copiesMembers") Integer copiesMembers,
                           @JsonProperty("receiver") String receiver,
                           @JsonProperty("params") List<Param> params,
                           @JsonProperty("returns") String returns,
                           @JsonProperty("returnsValue") String returnsValue,
                           @JsonProperty("decisions") List<Decision> decisions,
                           @JsonProperty("blocks") List<Block> blocks,
                           @JsonProperty("calls") List<Call> calls,
                           @JsonProperty("chains") List<Chain> chains,
                           @JsonProperty("reads") List<Access> reads,
                           @JsonProperty("writes") List<Access> writes,
                           @JsonProperty("vars") List<Var> vars,
                           @JsonProperty("globalReads") List<String> globalReads,
                           @JsonProperty("globalWrites") List<GlobalWrite> globalWrites,
                           @JsonProperty("imports") List<Import> imports,
                           @JsonProperty("givesAttributes") List<List<Integer>> givesAttributes,
                           @JsonProperty("nested") List<Nested> nested) {

        public Callable {
            decorators = decorators == null ? List.of() : List.copyOf(decorators);
            params = params == null ? List.of() : List.copyOf(params);
            decisions = decisions == null ? List.of() : List.copyOf(decisions);
            blocks = blocks == null ? List.of() : List.copyOf(blocks);
            calls = calls == null ? List.of() : List.copyOf(calls);
            chains = chains == null ? List.of() : List.copyOf(chains);
            reads = reads == null ? List.of() : List.copyOf(reads);
            writes = writes == null ? List.of() : List.copyOf(writes);
            vars = vars == null ? List.of() : List.copyOf(vars);
            globalReads = globalReads == null ? List.of() : List.copyOf(globalReads);
            globalWrites = globalWrites == null ? List.of() : List.copyOf(globalWrites);
            imports = imports == null ? List.of() : List.copyOf(imports);
            givesAttributes = givesAttributes == null
                    ? List.of()
                    : List.copyOf(givesAttributes);
            nested = nested == null ? List.of() : List.copyOf(nested);
        }

        /** The number of parameters, the receiver excluded. */
        public int arity() {
            return params.size();
        }
    }

    /**
     * The lines of a definition that the body of a callable declares.
     *
     * <p>The lines of a nested definition belong to the nested member and
     * not to the member that holds it, so every line of the file is
     * counted once.
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Nested(@JsonProperty("line") int line,
                          @JsonProperty("end") int end) {
    }

    /**
     * A parameter of a callable.
     *
     * <p>The {@code default} component holds the value that the parameter
     * holds when the call site says nothing: "def f(base=TestCase)" holds
     * the class "TestCase" when the caller gives no base. The component is
     * null when the parameter has no default.
     *
     * <p>The {@code kwargs} component says that the parameter takes a
     * dictionary of keyword arguments: "def f(cls, **options)" holds every
     * key that the call sites name. The {@code varargs} component says that
     * the parameter takes a list of positional arguments.
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Param(@JsonProperty("name") String name,
                        @JsonProperty("type") String type,
                        @JsonProperty("default") String defaultValue,
                        @JsonProperty("kwargs") boolean kwargs,
                        @JsonProperty("varargs") boolean varargs) {

        /**
         * Whether the parameter takes a dictionary of keyword arguments.
         *
         * <p>Such a parameter holds every key that the call sites name:
         * "def f(cls, **options)" holds the keys of the "options" of every
         * call site, and the name of a key is what a body that reads the
         * dictionary looks up.
         */
        public boolean keywordDictionary() {
            return kwargs;
        }

        /**
         * Whether the parameter takes a list of positional arguments.
         */
        public boolean positionalList() {
            return varargs;
        }
    }

    /** A decision point of a body. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Decision(@JsonProperty("kind") String kind,
                           @JsonProperty("line") int line,
                           @JsonProperty("count") Integer count) {
    }

    /** A control structure that opens a block. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Block(@JsonProperty("kind") String kind,
                        @JsonProperty("line") int line,
                        @JsonProperty("end") int end) {
    }

    /**
     * A call of a body.
     *
     * <p>The number of arguments is the arity of the call: it is what tells
     * two methods of the same name apart. A call site that does not say how
     * many arguments it passes says -1, and the name alone has to do then.
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Call(@JsonProperty("name") String name,
                       @JsonProperty("owner") String owner,
                       @JsonProperty("line") int line,
                       @JsonProperty("args") int args,
                       @JsonProperty("arguments") List<String> arguments,
                       @JsonProperty("ownerType") String ownerType,
                       @JsonProperty("guarded") boolean guarded,
                       @JsonProperty("subscript") boolean subscript,
                       @JsonProperty("keywords") List<String> keywords,
                       @JsonProperty("unpacked") List<String> unpacked) {

        /**
         * Whether the call is made on an element of a container.
         *
         * <p>A subscript reaches into the data that an object holds, and the
         * member of the element it reaches is not a member of the object:
         * "self['menu'].delete(0, 'end')" calls "delete" on the element that
         * the key "menu" holds. The model holds no type for that element,
         * and its absence is not a gap in the model.
         */
        public boolean throughSubscript() {
            return subscript;
        }

        /**
         * Whether a guard says that the owner has the member.
         *
         * <p>A guard of the builtin hasattr says that the object has the
         * member at run time, and the model holds no member for an
         * attribute that the source creates at run time. Its absence is
         * not a gap in the model.
         */
        public boolean guardedByHasattr() {
            return guarded;
        }
        public Call {
            // The list keeps the place of every argument, so an argument
            // that cannot be written down is a null entry.
            arguments = arguments == null ? List.of()
                    : java.util.Collections.unmodifiableList(
                            new java.util.ArrayList<>(arguments));
            // The names of the keyword arguments the call names, and the
            // names of the dictionaries it unpacks.
            keywords = keywords == null ? List.of()
                    : java.util.Collections.unmodifiableList(
                            new java.util.ArrayList<>(keywords));
            unpacked = unpacked == null ? List.of()
                    : java.util.Collections.unmodifiableList(
                            new java.util.ArrayList<>(unpacked));
        }
    }

    /**
     * A chain of calls: a call that is made on the result of another call.
     *
     * <p>The names come in the order the calls are written, the receiver of
     * the chain first, so that the chain reads as it is written.
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Chain(@JsonProperty("names") List<String> names) {
        public Chain {
            names = names == null ? List.of() : List.copyOf(names);
        }
    }

    /**
     * A read or a write of an attribute.
     *
     * <p>An access with the {@code subscript} component set reaches into the
     * data that the owner holds instead of into an attribute of the owner:
     * it is the key of a dictionary or the element of a list, as in
     * {@code cfg["key"]} and {@code registry[id].name}. The model holds no
     * field for such a name, so its absence is not a gap in the model.
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Access(@JsonProperty("name") String name,
                         @JsonProperty("owner") String owner,
                         @JsonProperty("line") int line,
                         @JsonProperty("subscript") boolean subscript,
                         @JsonProperty("dynamic") boolean dynamic,
                         @JsonProperty("super") boolean superAccess,
                         @JsonProperty("ownerType") String ownerType,
                         @JsonProperty("guarded") boolean guarded) {

        /**
         * Whether a guard says that the owner has the attribute.
         *
         * <p>A guard of the builtin hasattr says that the object has the
         * attribute at run time: "hasattr(order, 'total')" says that the
         * order has the attribute "total", whatever the type of the order
         * is. The model holds no field for an attribute that the source
         * creates at run time, and its absence is not a gap in the model.
         */
        public boolean guardedByHasattr() {
            return guarded;
        }

        /** Whether the access reaches into the data of the owner. */
        public boolean throughSubscript() {
            return subscript;
        }

        /**
         * Whether the attribute is read through a call of the builtin super.
         *
         * <p>{@code super().total} reads the attribute of an ancestor, and
         * the source does not name the ancestor: the access says that it is
         * one, and the frontend looks the name up in the ancestors of the
         * class that holds the member.
         */
        public boolean throughSuper() {
            return superAccess;
        }

        /**
         * Whether the attribute is written or read by its name at run time.
         *
         * <p>{@code setattr(order, "total", 3)} writes an attribute that the
         * source never writes as an attribute. The name is a literal there,
         * so the access is a fact; but the attribute is created at run time,
         * and the model holds no field for it unless the class writes it on
         * the receiver.
         */
        public boolean dynamicAttribute() {
            return dynamic;
        }
    }

    /**
     * A local variable of a body.
     *
     * <p>The {@code builtin} component names the type of the standard library
     * the variable holds, when the facts know it: a variable that is given a
     * list holds a list.
     *
     * <p>The {@code constructed} component names the class that the value
     * builds, when the value builds one: "policy = DefaultCookiePolicy()"
     * builds an object of the class "DefaultCookiePolicy". The name may be
     * the name of a function all the same, and the frontend looks the name up
     * among the classes that the module reaches before it believes it.
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Var(@JsonProperty("name") String name,
                      @JsonProperty("type") String type,
                      @JsonProperty("value") String value,
                      @JsonProperty("builtin") String builtin,
                      @JsonProperty("constructed") String constructed,
                      @JsonProperty("module") String module,
                      @JsonProperty("line") int line) {
    }

    /**
     * A variable of a module, outside of any class.
     *
     * <p>The {@code value} component holds the text of what the module
     * assigns to the variable, when it assigns something. A module level
     * assignment may name a type, as {@code Alias = Base} does, and the
     * frontend cannot tell what such a name stands for without it.
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Global(@JsonProperty("name") String name,
                         @JsonProperty("type") String type,
                         @JsonProperty("value") String value,
                         @JsonProperty("module") String module,
                         @JsonProperty("line") int line,
                         @JsonProperty("end") int end) {
    }

    /**
     * A value that a body gives to a name of the module.
     *
     * <p>A body may declare a name global: "global ET" makes the name "ET"
     * a name of the module, and the value that the body gives it is a value
     * of the module. The {@code module} component names the module that the
     * value returns, when the value is a call that takes the name of a
     * module.
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record GlobalWrite(@JsonProperty("name") String name,
                              @JsonProperty("value") String value,
                              @JsonProperty("module") String module,
                              @JsonProperty("line") int line) {
    }

    /** A file that could not be parsed. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record SyntaxError(@JsonProperty("path") String path,
                              @JsonProperty("line") int line,
                              @JsonProperty("message") String message) {
    }
}
