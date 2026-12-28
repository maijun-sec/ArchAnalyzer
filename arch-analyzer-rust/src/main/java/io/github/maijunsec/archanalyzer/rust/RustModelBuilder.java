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

import io.github.maijunsec.archanalyzer.core.model.BehaviouralNode;
import io.github.maijunsec.archanalyzer.core.model.ModelEntity;
import io.github.maijunsec.archanalyzer.core.model.PackageNode;
import io.github.maijunsec.archanalyzer.core.model.ReferenceKind;
import io.github.maijunsec.archanalyzer.core.model.Relation;
import io.github.maijunsec.archanalyzer.core.model.RelationKind;
import io.github.maijunsec.archanalyzer.core.model.StructuralNode;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeKind;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Builds the language-agnostic model out of the facts of a Rust project.
 *
 * <p>The builder owns the indexes the resolver needs: the packages, the
 * types, the fields and the members. Every edge of the model is drawn here,
 * so that the five kinds of edge stay strictly apart.
 *
 * <p>The names of the methods are the ones of the Go builder, so that the
 * two frontends can be read side by side.
 */
public final class RustModelBuilder {

    private final SystemModel model;
    private final Map<String, PackageNode> packages = new LinkedHashMap<>();
    private final Map<String, TypeNode> types = new LinkedHashMap<>();
    private final Map<String, StructuralNode> fields = new LinkedHashMap<>();
    private final Map<String, BehaviouralNode> methods = new LinkedHashMap<>();
    private final Map<String, List<TypeNode>> typesBySimpleName = new LinkedHashMap<>();
    /** The types that every package declares, by the qualified name of the package. */
    private final Map<String, List<TypeNode>> typesByPackage = new LinkedHashMap<>();
    /** The names of the type parameters every package declares. */
    private final Map<String, Set<String>> typeParameters = new LinkedHashMap<>();
    /** The names that the use declarations of every module bind. */
    private final Map<String, Map<String, Bound>> bindings = new LinkedHashMap<>();
    /** The structures that stand for a value of their own type. */
    private final Set<String> unitStructs = new LinkedHashSet<>();
    /** The packages that hold the root of a crate. */
    private final Set<String> crateRoots = new LinkedHashSet<>();
    /** The types that the aliases of the project stand for, by the name of the alias. */
    private final Map<String, String> aliasTargets = new LinkedHashMap<>();

    public RustModelBuilder(SystemModel model) {
        this.model = model;
    }

    /** The model the builder writes. */
    public SystemModel model() {
        return model;
    }

    // ---- the packages -------------------------------------------------------

    /**
     * The package of a qualified name, created on demand.
     *
     * @param fqn        the qualified name of the package
     * @param simpleName the name of the package
     * @param parent     the package that holds this one, null for the root
     * @param sourceFile the file the package was found in
     * @return the package
     */
    public PackageNode packageFor(String fqn,
                                  String simpleName,
                                  PackageNode parent,
                                  String sourceFile) {
        PackageNode existing = packages.get(fqn);
        if (existing != null) {
            return existing;
        }
        PackageNode node = new PackageNode(fqn, simpleName, PackageNode.Kind.PACKAGE,
                parent, sourceFile, -1, -1);
        packages.put(fqn, node);
        model.addPackage(node);
        if (parent != null) {
            parent.addChild(node);
        }
        return node;
    }

    /** Every package of the model, by qualified name. */
    public Map<String, PackageNode> packages() {
        return packages;
    }

    /** The package of a qualified name, or null. */
    public PackageNode packageByFqn(String fqn) {
        return packages.get(fqn);
    }

    /** The package of a package name, or null when the model holds none. */
    public PackageNode packageByName(String simpleName) {
        for (PackageNode candidate : packages.values()) {
            if (simpleName != null && simpleName.equals(candidate.simpleName())) {
                return candidate;
            }
        }
        return null;
    }

    /** The package of a package name, when exactly one package carries it. */
    public PackageNode uniquePackageNamed(String simpleName) {
        PackageNode found = null;
        for (PackageNode candidate : packages.values()) {
            if (simpleName == null || !simpleName.equals(candidate.simpleName())) {
                continue;
            }
            if (found != null) {
                // Two packages of the same name cannot be told apart.
                return null;
            }
            found = candidate;
        }
        return found;
    }

    /**
     * Declares that a package holds the root of a crate.
     *
     * <p>The root of a crate is the module that the keyword {@code crate}
     * names: a path that starts with it is a path inside the project, and
     * the types it names are the ones of the crate.
     *
     * @param pkg the package that holds the root of the crate
     */
    public void declareCrateRoot(PackageNode pkg) {
        if (pkg != null) {
            crateRoots.add(pkg.fqn());
        }
    }

    /**
     * The root of the crate a package belongs to.
     *
     * <p>The root is the nearest ancestor of the package that holds the
     * file the crate is built from. A package that belongs to no crate is
     * its own root.
     *
     * @param pkg the package
     * @return the package that holds the root of the crate
     */
    public PackageNode crateRootOf(PackageNode pkg) {
        if (pkg == null) {
            return null;
        }
        PackageNode current = pkg;
        while (current != null && !crateRoots.contains(current.fqn())) {
            current = current.parent();
        }
        return current == null ? pkg : current;
    }

    /**
     * Records that a package depends on another one.
     *
     * <p>The edge is drawn from the declaration that causes it and not from
     * the relations, because a module may well depend on another one and
     * name none of its types.
     *
     * @param from the package that depends
     * @param to   the package that is depended on
     */
    public void recordPackageDependency(PackageNode from, PackageNode to) {
        if (from == null || to == null || from == to) {
            return;
        }
        from.addImport(to.fqn());
        from.addOutgoing(to.fqn(), null);
        to.addIncoming(from.fqn());
    }

    // ---- the types ----------------------------------------------------------

    /**
     * Adds a type declaration to the model.
     *
     * @param fqn        the qualified name of the type
     * @param simpleName the name of the type
     * @param kind       the kind of the type
     * @param isAbstract whether the type is a promise and not an implementation
     * @param owner      the package that holds the type
     * @param sourceFile the file the type stands in
     * @param startLine  the first line of the type
     * @param endLine    the last line of the type
     * @return the type
     */
    public TypeNode addType(String fqn,
                            String simpleName,
                            TypeKind kind,
                            boolean isAbstract,
                            PackageNode owner,
                            String sourceFile,
                            int startLine,
                            int endLine) {
        TypeNode type = new TypeNode(fqn, simpleName, kind, isAbstract, owner,
                sourceFile, startLine, endLine);
        types.put(fqn, type);
        typesBySimpleName.computeIfAbsent(simpleName, k -> new ArrayList<>()).add(type);
        if (owner != null) {
            typesByPackage.computeIfAbsent(owner.fqn(), k -> new ArrayList<>()).add(type);
        }
        model.addType(type);
        if (owner != null) {
            owner.addType(type);
        }
        return type;
    }

    /**
     * Declares the type that an alias stands for.
     *
     * <p>An alias is a second name of a type: a value whose type is the
     * alias is a value of the type it stands for, and the members it
     * carries are the members of that type.
     *
     * @param aliasFqn  the qualified name of the alias
     * @param targetFqn the qualified name of the type it stands for
     */
    public void declareAliasTarget(String aliasFqn, String targetFqn) {
        if (aliasFqn == null || targetFqn == null) {
            return;
        }
        aliasTargets.put(aliasFqn, targetFqn);
    }

    /**
     * The type an alias stands for, or null when it stands for none.
     *
     * @param aliasFqn the qualified name of the alias
     * @return the qualified name of the type it stands for
     */
    public String aliasTarget(String aliasFqn) {
        return aliasFqn == null ? null : aliasTargets.get(aliasFqn);
    }

    /**
     * The types that a package declares.
     *
     * @param pkg the package
     * @return the types it declares
     */
    public List<TypeNode> typesOf(PackageNode pkg) {
        if (pkg == null) {
            return List.of();
        }
        List<TypeNode> declared = typesByPackage.get(pkg.fqn());
        return declared == null ? List.of() : declared;
    }

    /**
     * Notes that a structure stands for a value of its own type.
     *
     * <p>A unit structure is written {@code struct Empty;} and has no
     * field, so the name of the structure is a value of that type.
     *
     * @param type the structure
     */
    public void markUnitStruct(TypeNode type) {
        if (type != null) {
            unitStructs.add(type.fqn());
        }
    }

    /**
     * Whether a structure stands for a value of its own type.
     *
     * @param type the structure
     * @return whether the name of the structure is a value of that type
     */
    public boolean isUnitStruct(TypeNode type) {
        return type != null && unitStructs.contains(type.fqn());
    }

    /** The type of a qualified name, or null. */
    public TypeNode typeByFqn(String fqn) {
        return types.get(fqn);
    }

    /** Every type of the model, by qualified name. */
    public Map<String, TypeNode> typesByFqn() {
        return types;
    }

    /** Every type that carries a given simple name. */
    public List<TypeNode> typesBySimpleName(String simpleName) {
        return typesBySimpleName.getOrDefault(simpleName, List.of());
    }

    /** Every type of the model. */
    public List<TypeNode> types() {
        return new ArrayList<>(types.values());
    }

    // ---- the type parameters ------------------------------------------------

    /**
     * Remembers the type parameters a generic declaration carries.
     *
     * <p>A generic type, a generic function and a generic implementation
     * declare the parameters they are written with. A name of such a
     * parameter stands for a type that the source itself declares. The model
     * holds no notion of a type parameter, so the names are kept apart: a
     * name that is one of them is a known name of the package, and not a
     * type the project is missing.
     *
     * @param pkg   the package the declaration lives in
     * @param names the names of the parameters
     */
    public void declareTypeParameters(PackageNode pkg, Iterable<String> names) {
        if (pkg == null || names == null) {
            return;
        }
        Set<String> known = typeParameters.computeIfAbsent(pkg.fqn(),
                k -> new LinkedHashSet<>());
        for (String name : names) {
            if (name != null && !name.isBlank()) {
                known.add(name);
            }
        }
    }

    /**
     * Whether a name is a type parameter of a package of the project.
     *
     * <p>A type parameter is a name the source declares, so a reference to
     * one is never a gap of the model.
     *
     * @param pkg  the package the name is used in
     * @param name the name that is looked for
     * @return whether the name is a type parameter of the package
     */
    public boolean isTypeParameter(PackageNode pkg, String name) {
        if (pkg == null || name == null) {
            return false;
        }
        Set<String> known = typeParameters.get(pkg.fqn());
        return known != null && known.contains(name);
    }

    /**
     * A name that a use declaration binds, and the path it stands for.
     *
     * @param local the name the declaration binds
     * @param path  the path of the thing the name stands for
     */
    public record Bound(String local, String path) {
    }

    /**
     * Declares that a use declaration of a module binds a name.
     *
     * <p>A use declaration brings a name into a module from another one,
     * and the name stands for a type that the module itself does not
     * declare. The module it names may be one of the project, and then the
     * name is a type of the project that the model looks for there. It may
     * be a module of another crate or of the standard library, and then the
     * name stands for a type that the model of the project does not miss.
     *
     * @param pkg   the module the declaration stands in
     * @param local the name the declaration binds
     * @param path  the path of the thing the name stands for
     */
    public boolean declareBinding(PackageNode pkg,
                                   String local,
                                   String path) {
        if (pkg == null || local == null || local.isBlank()) {
            return false;
        }
        Map<String, Bound> known = bindings.computeIfAbsent(pkg.fqn(),
                k -> new LinkedHashMap<>());
        Bound before = known.get(local);
        if (before != null && before.path().equals(path)) {
            return false;
        }
        known.put(local, new Bound(local, path));
        return true;
    }

    /**
     * The bindings of a module, by the name they bind.
     *
     * @param pkg the module
     * @return the bindings of the module
     */
    public Map<String, Bound> bindingsOf(PackageNode pkg) {
        if (pkg == null) {
            return Map.of();
        }
        Map<String, Bound> known = bindings.get(pkg.fqn());
        return known == null ? Map.of() : known;
    }

    /**
     * The binding of a name in a module, or null when it binds none.
     *
     * @param pkg  the module
     * @param name the name that is looked for
     * @return the binding of the name, or null when there is none
     */
    public Bound bindingOf(PackageNode pkg, String name) {
        if (pkg == null || name == null) {
            return null;
        }
        Map<String, Bound> known = bindings.get(pkg.fqn());
        return known == null ? null : known.get(name);
    }

    // ---- the fields ---------------------------------------------------------

    /**
     * Adds a field to the model and links it to its declaring type.
     *
     * @param fqn        the qualified name of the field
     * @param simpleName the name of the field
     * @param owner      the type that declares the field, null for a global
     * @param pkg        the package the field belongs to
     * @param sourceFile the file the field stands in
     * @param startLine  the first line of the field
     * @param endLine    the last line of the field
     * @param isStatic   whether the field is a global one
     * @return the field
     */
    public StructuralNode addField(String fqn,
                                   String simpleName,
                                   TypeNode owner,
                                   PackageNode pkg,
                                   String sourceFile,
                                   int startLine,
                                   int endLine,
                                   boolean isStatic) {
        StructuralNode field = new StructuralNode(fqn, simpleName, owner, pkg,
                sourceFile, startLine, endLine, isStatic);
        fields.put(fqn, field);
        if (owner != null) {
            owner.addField(field);
        }
        return field;
    }

    /**
     * Adds a global variable to the model.
     *
     * <p>A variable that stands at the scope of a module belongs to that
     * module and to no type. The module is the only place that can hold it,
     * so the module holds it.
     *
     * @param fqn        the qualified name of the variable
     * @param simpleName the name of the variable
     * @param pkg        the package the variable belongs to
     * @param sourceFile the file the variable stands in
     * @param startLine  the first line of the variable
     * @param endLine    the last line of the variable
     * @param isStatic   whether the variable is a static one
     * @return the variable
     */
    public StructuralNode addGlobal(String fqn,
                                     String simpleName,
                                     PackageNode pkg,
                                     String sourceFile,
                                     int startLine,
                                     int endLine,
                                     boolean isStatic) {
        StructuralNode variable = addField(fqn, simpleName, null, pkg,
                sourceFile, startLine, endLine, isStatic);
        if (pkg != null) {
            pkg.addField(variable);
        }
        return variable;
    }

    /** The field of a qualified name, or null. */
    public StructuralNode fieldByFqn(String fqn) {
        return fields.get(fqn);
    }

    /** The field a type declares under a name, or null. */
    public StructuralNode fieldOf(TypeNode type, String name) {
        if (type == null) {
            return null;
        }
        for (StructuralNode field : type.fields()) {
            if (name != null && name.equals(field.simpleName())) {
                return field;
            }
        }
        return null;
    }

    // ---- the members --------------------------------------------------------

    /**
     * Adds a member to the model and links it to its declaring type.
     *
     * @param fqn        the qualified name of the member
     * @param simpleName the name of the member
     * @param owner      the type that declares the member, null for a free function
     * @param pkg        the package the member belongs to
     * @param sourceFile the file the member stands in
     * @param startLine  the first line of the member
     * @param endLine    the last line of the member
     * @param complexity the cyclomatic complexity of the member
     * @param loc        the number of lines of the member
     * @param nloc       the number of lines of the member that carry code
     * @param isConstructor whether the member builds a type
     * @param isStatic   whether the member belongs to no type
     * @param isPublic   whether the member is visible to everyone
     * @return the member
     */
    public BehaviouralNode addMethod(String fqn,
                                     String simpleName,
                                     TypeNode owner,
                                     PackageNode pkg,
                                     String sourceFile,
                                     int startLine,
                                     int endLine,
                                     int complexity,
                                     int loc,
                                     int nloc,
                                     boolean isConstructor,
                                     boolean isStatic,
                                     boolean isPublic) {
        BehaviouralNode method = new BehaviouralNode(fqn, simpleName, owner, pkg,
                sourceFile, startLine, endLine, complexity, loc, nloc,
                isConstructor, isStatic, isPublic);
        methods.put(fqn, method);
        if (owner != null) {
            owner.addMember(method);
        } else if (pkg != null) {
            pkg.addMember(method);
        }
        return method;
    }

    /** The member of a qualified name, or null. */
    public BehaviouralNode methodByFqn(String fqn) {
        return methods.get(fqn);
    }

    /**
     * Whether the model holds a member under this qualified name.
     *
     * @param fqn the qualified name of the member
     * @return whether the model holds it
     */
    public boolean holdsMember(String fqn) {
        return fqn != null && methods.containsKey(fqn);
    }

    /**
     * The member of a type that carries a name and a number of parameters.
     *
     * <p>Rust does not allow two methods of the same name and the same
     * number of parameters in one type, so a name and an arity identify a
     * method exactly.
     */
    public BehaviouralNode findMethod(TypeNode type, String name, int arity) {
        if (type == null) {
            return null;
        }
        BehaviouralNode found = null;
        for (BehaviouralNode member : type.members()) {
            if (name == null || !name.equals(member.simpleName())) {
                continue;
            }
            if (member.parameterTypes().size() != arity) {
                continue;
            }
            if (found != null) {
                // Two members of the same name and the same arity: the call
                // cannot be resolved to one of them.
                return null;
            }
            found = member;
        }
        return found;
    }

    /** The member of a type that carries a name, whatever its arity. */
    public BehaviouralNode findMethod(TypeNode type, String name) {
        if (type == null) {
            return null;
        }
        for (BehaviouralNode member : type.members()) {
            if (name != null && name.equals(member.simpleName())) {
                return member;
            }
        }
        return null;
    }

    /**
     * The free function of a package that carries a name and a number of
     * parameters.
     */
    public BehaviouralNode findPackageFunction(PackageNode pkg, String name, int arity) {
        if (pkg == null) {
            return null;
        }
        BehaviouralNode found = null;
        for (BehaviouralNode member : pkg.members()) {
            if (name == null || !name.equals(member.simpleName())) {
                continue;
            }
            if (member.parameterTypes().size() != arity) {
                continue;
            }
            if (found != null) {
                return null;
            }
            found = member;
        }
        return found;
    }

    /** The free function of a package that carries a name, whatever its arity. */
    public BehaviouralNode findPackageFunction(PackageNode pkg, String name) {
        if (pkg == null) {
            return null;
        }
        for (BehaviouralNode member : pkg.members()) {
            if (name != null && name.equals(member.simpleName())) {
                return member;
            }
        }
        return null;
    }

    // ---- the references -----------------------------------------------------

    /** Counts one reference that was looked for. */
    public void countReference(ReferenceKind kind, boolean resolved) {
        model.countReference(kind, resolved);
    }

    /**
     * Counts one reference that was looked for and not found.
     *
     * @param kind   the kind of the reference
     * @param file   the file the reference stands in
     * @param line   the line the reference stands on
     * @param symbol the name that was looked for
     */
    public void countUnresolved(ReferenceKind kind,
                                String file,
                                int line,
                                String symbol) {
        model.countUnresolved(kind, file, line, symbol);
    }

    // ---- the edges ----------------------------------------------------------

    /**
     * Records that a member reads a field.
     *
     * <p>The provider is the type that declares the field, and the attribute
     * is the name of the field. The distinction between the data of the
     * enclosing type and the data of another type is what ATFD, FDP and LAA
     * are computed from, so it is decided here, once.
     */
    public void recordAccess(BehaviouralNode method, StructuralNode field, TypeNode enclosingType) {
        if (method == null || field == null) {
            return;
        }
        TypeNode provider = field.owner();
        if (provider == null) {
            return;
        }
        boolean own = enclosingType != null && provider == enclosingType;
        method.addDataAccess(provider.fqn(), field.simpleName(), own, false);
        field.addAccessor(method.fqn());
        model.addRelation(new Relation(RelationKind.ACCESS, method, field));
    }

    /**
     * Records that a member reads or writes a global variable.
     *
     * <p>The edge is kept apart from the edge of an attribute access: the
     * key of a data access is "provider type # attribute", and the
     * provider of a global is a package. A package that was counted as if
     * it were a type would pollute the coupling measures.
     *
     * @param method the member that reads or writes the variable
     * @param global the global variable it reads or writes
     * @return whether the edge was recorded
     */
    public boolean recordGlobalAccess(BehaviouralNode method, StructuralNode global) {
        if (method == null || global == null) {
            return false;
        }
        for (Relation relation : model.relations()) {
            if (relation.kind() == RelationKind.GLOBAL_ACCESS
                    && relation.source() == method
                    && relation.target() == global) {
                // The edge is already there: the member reads the variable
                // once, however often the name shows up in its body.
                return false;
            }
        }
        model.addRelation(new Relation(RelationKind.GLOBAL_ACCESS, method, global));
        model.countReference(ReferenceKind.GLOBAL, true);
        return true;
    }

    /** Records that a member calls another member. */
    public void recordCall(BehaviouralNode method, BehaviouralNode target, TypeNode declaringType) {
        if (method == null || target == null) {
            return;
        }
        method.addCall(target.fqn(), declaringType == null ? null : declaringType.fqn());
        model.addRelation(new Relation(RelationKind.CALL, method, target));
    }

    /**
     * Records a call whose target could not be found.
     *
     * <p>The name of the member is still kept, because the metrics that
     * count the fan-out of a type look at the types that are reached and not
     * at the members that were found.
     */
    public void recordUnresolvedCall(BehaviouralNode method, String memberFqn, TypeNode declaringType) {
        if (method == null || memberFqn == null) {
            return;
        }
        method.addCall(memberFqn, declaringType == null ? null : declaringType.fqn());
    }

    /** Records that an entity names a type. */
    public void recordReference(ModelEntity source, TypeNode target) {
        if (source == null || target == null) {
            return;
        }
        model.addRelation(new Relation(RelationKind.REFER, source, target));
    }

    /**
     * Records an inheritance edge.
     *
     * <p>In Rust the edge is the one of a trait implementation: the type
     * keeps a promise and inherits nothing from it. The core keeps the
     * promises out of the tree of the classes, so the edge does not make a
     * hierarchy of the types.
     */
    public void recordInheritance(TypeNode subType, TypeNode superType) {
        if (subType == null || superType == null) {
            return;
        }
        subType.addSuperType(superType);
        superType.addSubType(subType);
        model.addRelation(new Relation(RelationKind.INHERIT, subType, superType));
    }
}
