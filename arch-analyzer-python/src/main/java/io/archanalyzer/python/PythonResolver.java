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

package io.archanalyzer.python;

import io.archanalyzer.core.model.BehaviouralNode;
import io.archanalyzer.core.model.PackageNode;
import io.archanalyzer.core.model.StructuralNode;
import io.archanalyzer.core.model.TypeNode;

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
     */
    record Owner(TypeNode type, String builtin) {

        /** The owner is a type of the project. */
        static Owner of(TypeNode type) {
            return new Owner(type, null);
        }

        /** The owner is an object of the standard library. */
        static Owner builtin(String builtin) {
            return new Owner(null, builtin);
        }

        /** Nothing is known about the owner. */
        static Owner unknown() {
            return new Owner(null, null);
        }

        /** Whether the owner belongs to the standard library. */
        boolean isBuiltin() {
            return builtin != null;
        }
    }

    /** The types of the standard library, which no model of a project holds. */
    static final Set<String> BUILTIN_TYPES = Set.of(
            "list", "dict", "set", "frozenset", "tuple",
            "str", "int", "float", "bool", "bytes");

    private final PythonModelBuilder builder;

    /** The types of the project, by their simple name. */
    private final Map<String, List<TypeNode>> typesBySimpleName = new LinkedHashMap<>();
    /** The members of the project, by their simple name. */
    private final Map<String, List<BehaviouralNode>> methodsBySimpleName = new LinkedHashMap<>();
    /** The type of every known attribute, by the class that holds it. */
    private final Map<String, Map<String, TypeNode>> fieldTypes = new LinkedHashMap<>();
    /** The builtin type of every known attribute, by the class that holds it. */
    private final Map<String, Map<String, String>> builtinFieldTypes = new LinkedHashMap<>();

    PythonResolver(PythonModelBuilder builder) {
        this.builder = builder;
    }

    /** Reads the types and the members that have been registered so far. */
    void index() {
        typesBySimpleName.clear();
        methodsBySimpleName.clear();
        for (TypeNode type : builder.types().values()) {
            typesBySimpleName.computeIfAbsent(type.simpleName(), k -> new ArrayList<>())
                    .add(type);
        }
        for (BehaviouralNode method : builder.methods().values()) {
            methodsBySimpleName.computeIfAbsent(method.simpleName(), k -> new ArrayList<>())
                    .add(method);
        }
    }

    /** Records the type of an attribute of a class. */
    void setFieldType(TypeNode owner, String fieldName, TypeNode type) {
        if (owner == null || fieldName == null || type == null) {
            return;
        }
        fieldTypes.computeIfAbsent(owner.fqn(), k -> new LinkedHashMap<>())
                .put(fieldName, type);
    }

    /** The type of an attribute of a class, inherited attributes included. */
    TypeNode fieldType(TypeNode type, String fieldName) {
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
     * Records that an attribute of a class holds an object of the standard
     * library, as a list.
     */
    void setBuiltinFieldType(TypeNode owner, String fieldName, String builtin) {
        if (owner == null || fieldName == null || builtin == null) {
            return;
        }
        builtinFieldTypes.computeIfAbsent(owner.fqn(), k -> new LinkedHashMap<>())
                .put(fieldName, builtin);
    }

    /** The builtin type of an attribute of a class, inherited ones included. */
    String builtinFieldType(TypeNode type, String fieldName) {
        if (type == null || fieldName == null) {
            return null;
        }
        String found = builtinFieldTypes.getOrDefault(type.fqn(), Map.of()).get(fieldName);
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
        return BUILTIN_TYPES.contains(name) ? name : null;
    }

    /**
     * Whether a base class belongs to Python itself.
     *
     * <p>Every class of Python derives from {@code object}, and a class may
     * derive from a container of the standard library. Such a base class is
     * not part of the model of a project, and the frontend knows it before
     * it looks: it is neither counted nor recorded as a gap.
     *
     * @param name the name of the base class as it was written
     * @return whether the name is one of Python itself
     */
    static boolean isBuiltinBase(String name) {
        return name != null && ("object".equals(name.trim()) || builtinName(name) != null);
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
        String name = cleanAnnotation(annotation);
        if (name == null || name.isBlank()) {
            return null;
        }
        TypeNode exact = builder.typeByFqn(name);
        if (exact != null) {
            return exact;
        }
        String simple = name.substring(name.lastIndexOf('.') + 1);
        List<TypeNode> candidates = typesBySimpleName.get(simple);
        if (candidates == null || candidates.isEmpty()) {
            return null;
        }
        if (candidates.size() == 1) {
            return candidates.get(0);
        }
        // The same name in two modules: the one of the module the name was
        // written in wins, because that is the one the author meant.
        if (context != null) {
            for (TypeNode candidate : candidates) {
                if (candidate.owningPackage() == context) {
                    return candidate;
                }
            }
        }
        return candidates.get(0);
    }

    /**
     * The bare name of a type, without the wrappers Python puts around it.
     *
     * <p>{@code Optional[X]}, {@code list[X]}, {@code dict[K, V]} and
     * {@code Union[X, Y]} all name one type: the first one of their
     * arguments. {@code X | None} names {@code X}. {@code final} and
     * {@code ClassVar} say nothing about the type.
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
        String[] segments = path.split("\\.");
        if (segments.length == 0) {
            // A path that is nothing but dots ("...") says nothing about a
            // type: the split of it is empty.
            return Owner.unknown();
        }
        Owner current;
        String head = segments[0];
        if ("self".equals(head) || "cls".equals(head)) {
            current = Owner.of(context.enclosingType());
        } else {
            PythonFacts.Var variable = context.variables().get(head);
            if (variable == null || !visiting.add(head)) {
                return Owner.unknown();
            }
            current = ownerOfVariable(variable, context, visiting);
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
                current = Owner.of(next);
                continue;
            }
            String builtin = builtinFieldType(currentType, segments[i]);
            if (builtin != null) {
                current = Owner.builtin(builtin);
                continue;
            }
            return Owner.unknown();
        }
        return current;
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
            TypeNode annotated = resolveTypeName(variable.type(), context.owningPackage());
            if (annotated != null) {
                return Owner.of(annotated);
            }
            String annotatedBuiltin = builtinName(variable.type());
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
            // "Order(...)" or "build_order(...)": the name of the class that
            // was built, or the name of a function that says what it returns.
            String callee = value.substring(0, value.indexOf('(')).trim();
            // "Order(...)": the name of the class that was built.
            TypeNode type = resolveTypeName(callee, context.owningPackage());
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
        String fqn = target.returnTypeFqn();
        if (fqn == null || fqn.isBlank()) {
            return null;
        }
        TypeNode type = builder.typeByFqn(fqn);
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
            TypeNode built = resolveTypeName(callee, context.owningPackage());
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
            if (found == null || found.returnTypeFqn() == null || found.returnTypeFqn().isBlank()) {
                return null;
            }
            return found;
        }
        Owner receiver = resolveOwnerOf(callee.substring(0, dot), context, visiting);
        if (receiver.type() == null) {
            return null;
        }
        BehaviouralNode target = findMethod(receiver.type(), callee.substring(dot + 1), -1);
        if (target == null || target.returnTypeFqn() == null || target.returnTypeFqn().isBlank()) {
            return null;
        }
        return target;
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
     *                   the call site does not say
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
            candidates.addAll(methodsBySimpleName.getOrDefault(name, List.of()));
        }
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
        for (TypeNode superType : type.superTypes()) {
            List<BehaviouralNode> level = new ArrayList<>();
            collectMethods(superType, name, level);
            if (!level.isEmpty()) {
                out.addAll(level);
                return;
            }
            collectInheritedMethods(superType, name, out);
        }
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
            "__name__");

    /** Whether the attribute belongs to every object and not to the project. */
    public static boolean isBuiltinAttribute(String name) {
        return BUILTIN_ATTRIBUTES.contains(name);
    }

    /** The attribute of a class, inherited attributes included. */
    StructuralNode findField(TypeNode type, String name) {
        if (type == null || name == null) {
            return null;
        }
        for (StructuralNode field : type.fields()) {
            if (field.simpleName().equals(name)) {
                return field;
            }
        }
        for (TypeNode superType : builder.superTypesOf(type)) {
            for (StructuralNode field : superType.fields()) {
                if (field.simpleName().equals(name)) {
                    return field;
                }
            }
        }
        return null;
    }
}
