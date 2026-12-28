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

package io.github.maijunsec.archanalyzer.rust;

import io.github.maijunsec.archanalyzer.core.model.BehaviouralNode;
import io.github.maijunsec.archanalyzer.core.model.PackageNode;
import io.github.maijunsec.archanalyzer.core.model.StructuralNode;
import io.github.maijunsec.archanalyzer.core.model.TypeKind;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import io.github.maijunsec.archanalyzer.rust.antlr.RustParser;
import org.antlr.v4.runtime.ParserRuleContext;
import org.antlr.v4.runtime.tree.ParseTree;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Reads what a Rust body does with the types it can prove.
 *
 * <p>The class finds the member a call reaches. The frontend asks it for the
 * target of a call, and it answers with the member of the model or with
 * nothing: a call that cannot be bound is left out of the model, because a
 * coupling that is not proven is not a coupling.
 *
 * <p>Rust writes the receiver of a call apart from the call, and the three
 * shapes of a call are told apart here.
 *
 * <ul>
 *   <li>a call that is made on a value, as in {@code p.f()}, reaches a
 *       member of the type of the value. The frontend knows that type and
 *       hands it over, so the member is looked for in that type and in the
 *       promises it keeps, and nowhere else;</li>
 *   <li>a call that is made by its path, as in {@code Point::new(1, 2)} or
 *       in {@code helper()}, reaches a function that takes no receiver: a
 *       free function of the module, a free function of another module of
 *       the project or an associated function of a type;</li>
 *   <li>a call of a macro, as in {@code twice!(x)}, is a call by its path:
 *       a macro is a free function of its module.</li>
 * </ul>
 *
 * <p>A trait is a promise and not an ancestor: the member of a trait is
 * reached through the type that keeps the promise, and the member of the
 * promise is reached through the value that carries it.
 *
 * <p>The names of the standard library and the names of the type parameters
 * belong to no type of the project. A receiver of such a type is no receiver
 * at all, and the call it makes reaches no member of the project.
 *
 * <p>Rust does not allow two members of the same name and the same number of
 * parameters in one type, so a name and a number of arguments identify a
 * member exactly. The number of the arguments is the only thing the call
 * says about the member it reaches; the types of the arguments are read as
 * well, but only to rule a member out whose parameters are of another type
 * of the project.
 */
public final class RustResolver {

    private final RustModelBuilder builder;
    private final Map<String, TypeNode> typesByFqn;

    /**
     * The variables of the body of every member that was read, by name.
     *
     * <p>The frontend declares the parameters and the bindings of a body as
     * it reads them. The resolver keeps them per member, because the scope
     * of a body belongs to the member that holds it.
     */
    private final Map<String, Map<String, String>> scopes = new LinkedHashMap<>();

    /**
     * The members that write the data of their own type, by name.
     *
     * <p>A member that writes the state of its own type is not a reader of
     * it. The frontend notes the write while it reads the body, and the
     * decision on the accessor is made when the body is known.
     */
    private final Set<String> ownWrites = new LinkedHashSet<>();

    /**
     * Every member of the model, in the order the sources are read.
     *
     * <p>The frontend reads the bodies of the members in the order of the
     * sources. The order of the members is what tells the resolver where
     * the reading stands: the members that stand before the member that is
     * being read have been read, and the members that stand after it have
     * not.
     */
    private List<BehaviouralNode> ordered;

    /** The place of every member in that order. */
    private Map<String, Integer> positions;

    /** The number of the members that were read. */
    private int read;

    /**
     * Whether the members of the types of the project take a receiver, by
     * their name and their number of parameters.
     *
     * <p>The distinction matters: a member that takes a receiver is called
     * on a value, and a member that takes none is called by its path. A
     * call that reaches neither is not bound.
     */
    private final Map<String, Receiver> methodReceivers = new LinkedHashMap<>();

    /**
     * Whether the free functions of the modules of the project take a
     * receiver, by their name and their number of parameters.
     *
     * <p>The free functions and the members of the types live in two
     * namespaces, and a name may be written in both of them: a macro of a
     * module and a method of a type may carry the same name. The two are
     * therefore kept apart.
     */
    private final Map<String, Receiver> functionReceivers = new LinkedHashMap<>();

    /**
     * @param builder    the builder the model is written with
     * @param typesByFqn the types of the project, by qualified name
     */
    public RustResolver(RustModelBuilder builder, Map<String, TypeNode> typesByFqn) {
        this.builder = builder;
        this.typesByFqn = typesByFqn;
    }

    /**
     * The types of the parameters of a signature, in the order of the
     * signature.
     *
     * @param context the list of parameters, as it was written
     * @return the type of every parameter, the name of the type as it was
     *         written when the project does not hold it
     */
    public List<String> parameterTypes(ParserRuleContext context) {
        List<String> out = new ArrayList<>();
        if (!(context instanceof RustParser.FunctionParametersContext parameters)) {
            return out;
        }
        for (RustParser.FunctionParamContext parameter : parameters.functionParam()) {
            String written = RustTypeReader.read(parameter);
            // A parameter whose type is not written keeps its place in the
            // list: the number of the parameters is part of the signature,
            // and a member is bound to a call by that number.
            out.add(written == null ? "" : written);
        }
        rememberReceiver(parameters);
        return out;
    }

    /**
     * Remembers the type of a variable of a body.
     *
     * @param method  the member the variable belongs to
     * @param name    the name of the variable
     * @param typeFqn the type of the variable, as it is known
     */
    public void rememberVariable(BehaviouralNode method, String name, String typeFqn) {
        if (method == null || name == null || name.isBlank()) {
            return;
        }
        enter(method);
        scopeOf(method).put(name, typeFqn);
    }

    /**
     * Resolves a call, whatever the shape it is written in.
     *
     * <p>The receiver of the call is not handed over, so the resolver looks
     * for it in this order: a local variable of the body of the member, the
     * member itself or one of the fields it holds, a free function of the
     * module of the member, a free function of another module of the
     * project and an associated function of a type of the project. The first
     * one that names a member of the project wins.
     *
     * <p>Two members that could be the target of the call are not bound to
     * one of them: a call that cannot be told apart from another one is not
     * a call that is proven.
     *
     * @param method        the member the call stands in
     * @param name          the name of the member that is called
     * @param argumentTypes the types of the arguments of the call
     * @return the member that is called, or null when the call reaches none
     */
    public BehaviouralNode resolve(BehaviouralNode method, String name, List<String> argumentTypes) {
        if (method == null || name == null || name.isBlank()) {
            return null;
        }
        enter(method);
        int arity = argumentTypes == null ? 0 : argumentTypes.size();
        // The receiver is a variable of the body.
        List<BehaviouralNode> variables = new ArrayList<>();
        for (String typeFqn : scopeOf(method).values()) {
            TypeNode type = typeOf(typeFqn);
            if (type == null) {
                // The type of the variable belongs to no type of the
                // project: the receiver is not known.
                continue;
            }
            BehaviouralNode member = throughType(type, name, arity, true, argumentTypes);
            if (member != null) {
                variables.add(member);
            }
        }
        BehaviouralNode found = one(variables);
        if (found != null) {
            return found;
        }
        if (!variables.isEmpty()) {
            // Two variables of the body could be the receiver.
            return null;
        }

        // The receiver is the member itself, or one of the fields it holds.
        List<BehaviouralNode> selves = new ArrayList<>();
        BehaviouralNode own = throughType(method.owner(), name, arity, true, argumentTypes);
        if (own != null) {
            selves.add(own);
        }
        for (TypeNode field : fieldsOf(method.owner())) {
            BehaviouralNode member = throughType(field, name, arity, true, argumentTypes);
            if (member != null) {
                selves.add(member);
            }
        }
        found = one(selves);
        if (found != null) {
            return found;
        }
        if (!selves.isEmpty()) {
            // The member itself and one of the fields it holds could be the
            // receiver.
            return null;
        }

        // The name is a free function or an associated function.
        return byPath(method, name, arity, argumentTypes);
    }

    /**
     * Resolves a call that is made on a value.
     *
     * <p>The frontend knows the type of the receiver, and the call reaches
     * a member of that type or of the promises the type keeps. When the
     * type of the receiver is known, a call that is not in it is not bound
     * to anything else.
     *
     * @param method          the member the call stands in
     * @param receiverTypeFqn the type of the receiver, as it is known
     * @param name            the name of the member that is called
     * @param argumentTypes   the types of the arguments of the call
     * @return the member that is called, or null when the call reaches none
     */
    public BehaviouralNode resolveOn(BehaviouralNode method,
                                     String receiverTypeFqn,
                                     String name,
                                     List<String> argumentTypes) {
        if (method == null || name == null || name.isBlank()) {
            return null;
        }
        enter(method);
        int arity = argumentTypes == null ? 0 : argumentTypes.size();
        TypeNode receiver = typeOf(receiverTypeFqn);
        if (receiver == null) {
            // The type of the receiver is not one of the project: the call
            // is not made on a value of the project, and it is looked for by
            // its path.
            return byPath(method, name, arity, argumentTypes);
        }
        // A value whose type is an alias is a value of the type the alias
        // stands for, and the call reaches the member of that type.
        TypeNode target = targetOf(receiver, 0);
        if (target != null) {
            BehaviouralNode member = throughType(target, name, arity, true, argumentTypes);
            if (member != null) {
                return member;
            }
        }
        return throughType(receiver, name, arity, true, argumentTypes);
    }

    /**
     * The type an alias stands for, or null when it stands for none.
     *
     * <p>An alias may stand for another alias, and the chain is followed
     * until the type it ends at is found.
     *
     * @param type  the alias
     * @param depth the depth of the walk down the chain
     * @return the type the alias stands for, or null
     */
    private TypeNode targetOf(TypeNode type, int depth) {
        if (type == null || depth > 8 || type.kind() != TypeKind.ALIAS) {
            return null;
        }
        String target = builder.aliasTarget(type.fqn());
        if (target == null) {
            return null;
        }
        TypeNode found = typeOf(target);
        if (found == null) {
            return null;
        }
        // An alias may stand for another alias, and the chain is followed
        // to the type it ends at.
        TypeNode end = targetOf(found, depth + 1);
        return end == null ? found : end;
    }

    /**
     * Resolves a call that is made by its path.
     *
     * <p>A member that is called by its path takes no receiver: it is a free
     * function of a module or an associated function of a type.
     *
     * @param method        the member the call stands in
     * @param name          the name of the member that is called
     * @param argumentTypes the types of the arguments of the call
     * @return the member that is called, or null when the call reaches none
     */
    public BehaviouralNode resolveByPath(BehaviouralNode method,
                                         String name,
                                         List<String> argumentTypes) {
        if (method == null || name == null || name.isBlank()) {
            return null;
        }
        enter(method);
        int arity = argumentTypes == null ? 0 : argumentTypes.size();
        return byPath(method, name, arity, argumentTypes);
    }

    /**
     * The free function or the associated function that a call reaches.
     *
     * @param method        the member the call stands in
     * @param name          the name of the member that is called
     * @param arity         the number of the arguments of the call
     * @param argumentTypes the types of the arguments of the call
     * @return the member that is called, or null when the call reaches none
     */
    private BehaviouralNode byPath(BehaviouralNode method,
                                   String name,
                                   int arity,
                                   List<String> argumentTypes) {
        // The name is a free function of the module of the member.
        BehaviouralNode function = builder.findPackageFunction(method.owningPackage(), name, arity);
        if (function != null && accepts(function, false) && fits(function, argumentTypes)) {
            return function;
        }
        // The name is a free function of another module of the project.
        BehaviouralNode elsewhere = freeFunction(method.owningPackage(), name, arity, argumentTypes);
        if (elsewhere != null) {
            return elsewhere;
        }
        // The name is an associated function of a type of the project.
        return associatedFunction(name, arity, argumentTypes);
    }

    // ---- the scopes ---------------------------------------------------------

    /** The variables of the body of a member. */
    private Map<String, String> scopeOf(BehaviouralNode method) {
        return scopes.computeIfAbsent(method.fqn(), key -> new LinkedHashMap<>());
    }

    /**
     * Reads the member whose body is being read.
     *
     * <p>The frontend reads the bodies of the members one after the other,
     * so the member that is being read says where the reading stands.
     */
    private void enter(BehaviouralNode method) {
        finishBefore(method);
    }

    /**
     * Finishes the members that stand before the member that is being read.
     *
     * <p>A member that stands before the one that is being read has been
     * read, and its body is known. A member the resolver hears nothing
     * about - a member that takes no parameter and calls nothing - is
     * finished all the same, because the order of the sources says so.
     */
    private void finishBefore(BehaviouralNode method) {
        List<BehaviouralNode> members = orderedMembers();
        Integer position = positions.get(method.fqn());
        if (position == null || position <= read) {
            return;
        }
        while (read < position) {
            finish(members.get(read));
            read++;
        }
    }

    /**
     * Finishes the members that stand at the end of the sources.
     *
     * <p>A member is finished when the resolver reads the member that follows
     * it, because the body of a member has to be known when the decision on
     * it is made. The last member of the sources has no follower, so it is
     * finished here: without it, the reader of the data of its own type that
     * stands last is never told apart from a member that does real work.
     */
    public void finishAll() {
        List<BehaviouralNode> members = orderedMembers();
        while (read < members.size()) {
            finish(members.get(read));
            read++;
        }
    }

    /** Every member of the model, in the order the sources are read. */
    private List<BehaviouralNode> orderedMembers() {
        if (ordered != null) {
            return ordered;
        }
        List<BehaviouralNode> members = new ArrayList<>();
        for (PackageNode pkg : builder.model().packages()) {
            members.addAll(pkg.members());
        }
        for (TypeNode type : builder.model().types()) {
            members.addAll(type.members());
        }
        members.sort(Comparator.comparing(BehaviouralNode::sourceFile)
                .thenComparingInt(BehaviouralNode::startLine));
        ordered = members;
        positions = new LinkedHashMap<>();
        for (int i = 0; i < ordered.size(); i++) {
            positions.put(ordered.get(i).fqn(), i);
        }
        return ordered;
    }

    /**
     * Finishes the body of a member.
     *
     * <p>Rust has no convention of getters, so the decision is made on the
     * body and not on the name, the way it is made in Go: a member that
     * reads the data of its own type, calls nothing, reads no data of
     * another type, takes no branch and writes nothing of its own type is a
     * reader.
     */
    private void finish(BehaviouralNode member) {
        if (member == null) {
            return;
        }
        if (!member.accessesOwnData().isEmpty()
                && member.accessesForeignData().isEmpty()
                && member.calledMethods().isEmpty()
                && member.cyclomaticComplexity() <= 1
                && !ownWrites.contains(member.fqn())) {
            member.markAccessor();
        }
    }

    /**
     * Notes that a member writes the data of its own type.
     *
     * <p>The frontend notes the write while it reads the body of the
     * member, and the decision on the accessor is made when the body is
     * known.
     *
     * @param member the member that writes the data of its own type
     */
    public void markOwnWrite(BehaviouralNode member) {
        if (member != null) {
            ownWrites.add(member.fqn());
        }
    }

    // ---- the targets --------------------------------------------------------

    /**
     * The member of a type that a call reaches.
     *
     * <p>The member of the type itself comes first, and the member of one of
     * the traits it keeps comes second: a trait is a promise, and the member
     * of the promise is reached through the type that keeps it.
     *
     * @param type          the type of the receiver
     * @param name          the name of the member that is called
     * @param arity         the number of the arguments of the call
     * @param receiver      whether the call is made on a value
     * @param argumentTypes the types of the arguments of the call
     * @return the member that is called, or null when there is none
     */
    private BehaviouralNode throughType(TypeNode type,
                                        String name,
                                        int arity,
                                        boolean receiver,
                                        List<String> argumentTypes) {
        if (type == null) {
            return null;
        }
        BehaviouralNode own = builder.findMethod(type, name, arity);
        if (own != null && accepts(own, receiver) && fits(own, argumentTypes)) {
            return own;
        }
        BehaviouralNode found = null;
        for (TypeNode promise : type.superTypes()) {
            BehaviouralNode member = throughType(promise, name, arity, receiver, argumentTypes);
            if (member == null) {
                continue;
            }
            if (found != null) {
                // Two promises hold a member of that name.
                return null;
            }
            found = member;
        }
        return found;
    }

    /**
     * The types of the fields of a type that the project holds.
     *
     * <p>The receiver of a call made on the member itself may be one of the
     * fields it holds, as in {@code self.base.value()}.
     *
     * @param type the type that holds the fields
     * @return the types of the fields, the ones the project does not hold
     *         left out
     */
    private List<TypeNode> fieldsOf(TypeNode type) {
        List<TypeNode> types = new ArrayList<>();
        if (type == null) {
            return types;
        }
        for (StructuralNode field : type.fields()) {
            TypeNode fieldType = typeOf(field.typeFqn());
            if (fieldType != null) {
                types.add(fieldType);
            }
        }
        return types;
    }

    /**
     * The free function of another module of the project that a call
     * reaches.
     *
     * @param pkg           the module of the member that holds the call
     * @param name          the name of the function that is called
     * @param arity         the number of the arguments of the call
     * @param argumentTypes the types of the arguments of the call
     * @return the function that is called, or null when there is none
     */
    private BehaviouralNode freeFunction(PackageNode pkg,
                                        String name,
                                        int arity,
                                        List<String> argumentTypes) {
        BehaviouralNode found = null;
        for (PackageNode candidate : builder.model().packages()) {
            if (candidate == pkg) {
                continue;
            }
            BehaviouralNode function = builder.findPackageFunction(candidate, name, arity);
            if (function == null || !accepts(function, false) || !fits(function, argumentTypes)) {
                continue;
            }
            if (found != null) {
                // Two modules hold a function of that name.
                return null;
            }
            found = function;
        }
        return found;
    }

    /**
     * The associated function of a type of the project that a call reaches.
     *
     * <p>An associated function is called by its path, as in
     * {@code Point::new(1, 2)}, and it takes no receiver. A member that takes
     * a receiver is called on a value, and it is not looked for here.
     *
     * @param name          the name of the function that is called
     * @param arity         the number of the arguments of the call
     * @param argumentTypes the types of the arguments of the call
     * @return the function that is called, or null when there is none
     */
    private BehaviouralNode associatedFunction(String name, int arity, List<String> argumentTypes) {
        BehaviouralNode found = null;
        for (TypeNode type : builder.model().types()) {
            BehaviouralNode member = builder.findMethod(type, name, arity);
            if (member == null || !accepts(member, false) || !fits(member, argumentTypes)) {
                continue;
            }
            if (found != null) {
                // Two types hold a member of that name.
                return null;
            }
            found = member;
        }
        return found;
    }

    /**
     * The member that the candidates name, when they name one.
     *
     * @param candidates the members that could be the target of the call
     * @return the member, or null when the candidates name none or more
     */
    private static BehaviouralNode one(List<BehaviouralNode> candidates) {
        BehaviouralNode found = null;
        for (BehaviouralNode candidate : candidates) {
            if (found == null) {
                found = candidate;
                continue;
            }
            if (found != candidate) {
                // Two members could be the target of the call.
                return null;
            }
        }
        return found;
    }

    // ---- the shapes of the calls ---------------------------------------------

    /**
     * Whether a member is of the shape a call needs.
     *
     * <p>A call that is made on a value reaches a member that takes a
     * receiver, and a call that is made by its path reaches a member that
     * takes none. When the model does not say, the member is taken.
     *
     * @param member   the member that could be the target of the call
     * @param receiver whether the call is made on a value
     * @return whether the member is of the shape the call needs
     */
    private boolean accepts(BehaviouralNode member, boolean receiver) {
        Receiver known = flagsOf(member).get(key(member));
        if (known == null || known == Receiver.UNKNOWN) {
            return true;
        }
        return known == (receiver ? Receiver.TAKES : Receiver.DOES_NOT_TAKE);
    }

    /**
     * Whether the arguments of a call fit the parameters of a member.
     *
     * <p>Only the arguments whose type is a type of the project are looked
     * at: a type that the project does not hold says nothing, and a
     * parameter that is not written down says nothing either.
     *
     * @param member        the member that could be the target of the call
     * @param argumentTypes the types of the arguments of the call
     * @return whether the arguments fit the parameters
     */
    private boolean fits(BehaviouralNode member, List<String> argumentTypes) {
        if (argumentTypes == null) {
            return true;
        }
        List<String> parameters = member.parameterTypes();
        if (parameters.size() != argumentTypes.size()) {
            return false;
        }
        for (int i = 0; i < parameters.size(); i++) {
            TypeNode declared = typeOf(parameters.get(i));
            TypeNode given = typeOf(argumentTypes.get(i));
            if (declared == null || given == null) {
                continue;
            }
            if (!declared.fqn().equals(given.fqn())) {
                return false;
            }
        }
        return true;
    }

    /** The type of a qualified name, or null when the project holds none. */
    private TypeNode typeOf(String fqn) {
        if (fqn == null || fqn.isBlank() || typesByFqn == null) {
            return null;
        }
        return typesByFqn.get(fqn);
    }

    // ---- the receivers ------------------------------------------------------

    /**
     * Remembers whether a function takes a receiver.
     *
     * <p>The receiver of a function is written apart from its parameters,
     * and the grammar tells the two apart. Two functions of the same name
     * and the same number of parameters may take a receiver or not, and
     * then nothing is said about either of them.
     *
     * @param parameters the parameters of the function, as they were written
     */
    private void rememberReceiver(RustParser.FunctionParametersContext parameters) {
        String name = nameOf(parameters);
        if (name == null) {
            return;
        }
        Receiver receiver = parameters.selfParam() != null
                ? Receiver.TAKES
                : Receiver.DOES_NOT_TAKE;
        String key = key(name, parameters.functionParam().size());
        Map<String, Receiver> flags = isMember(parameters) ? methodReceivers : functionReceivers;
        Receiver known = flags.get(key);
        if (known == null) {
            flags.put(key, receiver);
        } else if (known != receiver) {
            flags.put(key, Receiver.UNKNOWN);
        }
    }

    /**
     * Whether a function is a member of a type.
     *
     * <p>The function of a module is a free function, and the function of
     * an implementation or of a promise is a member of a type. The two
     * live in two namespaces, and the name of a macro of a module may be
     * the name of a member of a type.
     *
     * @param parameters the parameters of the function, as they were written
     * @return whether the function is a member of a type
     */
    private static boolean isMember(RustParser.FunctionParametersContext parameters) {
        ParseTree parent = parameters.getParent();
        if (!(parent instanceof RustParser.Function_Context function)) {
            return false;
        }
        return function.getParent() instanceof RustParser.AssociatedItemContext;
    }

    /**
     * The flags of the namespace a member lives in.
     *
     * @param member the member that could be the target of a call
     * @return the flags of the free functions, or the flags of the members
     *         of the types
     */
    private Map<String, Receiver> flagsOf(BehaviouralNode member) {
        return member.owner() == null ? functionReceivers : methodReceivers;
    }

    /** The name of the function a list of parameters belongs to. */
    private static String nameOf(RustParser.FunctionParametersContext parameters) {
        ParseTree parent = parameters.getParent();
        if (parent instanceof RustParser.Function_Context function) {
            String text = function.identifier().getText();
            // A name that is a keyword of the language carries a raw marker,
            // and the marker is not part of the name.
            return text.startsWith("r#") ? text.substring(2) : text;
        }
        return null;
    }

    /** The key a function is known under: its name and its arity. */
    private static String key(String name, int arity) {
        return name + "(" + arity + ")";
    }

    /** The key a member is known under: its name and its arity. */
    private static String key(BehaviouralNode member) {
        return key(member.simpleName(), member.parameterTypes().size());
    }

    /** Whether a function takes a receiver. */
    private enum Receiver {
        /** The function takes a receiver and is called on a value. */
        TAKES,
        /** The function takes no receiver and is called by its path. */
        DOES_NOT_TAKE,
        /** Nothing is known about the function. */
        UNKNOWN
    }
}
