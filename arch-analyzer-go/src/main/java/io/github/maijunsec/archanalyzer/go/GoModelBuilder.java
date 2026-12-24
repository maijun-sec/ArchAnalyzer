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
 * Builds the language-agnostic model out of the facts of a Go project.
 *
 * <p>The builder owns the indexes the resolver needs: the packages, the
 * types, the fields and the members. Every edge of the model is drawn here,
 * so that the four kinds of edge stay strictly apart.
 */
final class GoModelBuilder {

    private final SystemModel model;
    private final Map<String, PackageNode> packages = new LinkedHashMap<>();
    private final Map<String, TypeNode> types = new LinkedHashMap<>();
    private final Map<String, StructuralNode> fields = new LinkedHashMap<>();
    private final Map<String, BehaviouralNode> methods = new LinkedHashMap<>();
    private final Map<String, List<TypeNode>> typesBySimpleName = new LinkedHashMap<>();
    private final Map<String, GoTypeRef> fieldTypes = new LinkedHashMap<>();
    private final Map<String, GoTypeRef> aliases = new LinkedHashMap<>();
    /** The types a type embeds, in the order they were declared. */
    private final Map<TypeNode, List<TypeNode>> embeddedTypes = new LinkedHashMap<>();
    /** The methods a type offers besides the ones it declares. */
    private final Map<TypeNode, List<BehaviouralNode>> promotedMethods = new LinkedHashMap<>();
    /** The names of the type parameters every package declares. */
    private final Map<String, Set<String>> typeParameters = new LinkedHashMap<>();

    GoModelBuilder(SystemModel model) {
        this.model = model;
    }

    SystemModel model() {
        return model;
    }

    // ---- the packages -------------------------------------------------------

    /** The package of a qualified name, created on demand. */
    PackageNode packageFor(String fqn, String simpleName, String sourceFile) {
        return packages.computeIfAbsent(fqn, key -> {
            PackageNode node = new PackageNode(key, simpleName, PackageNode.Kind.PACKAGE,
                    null, sourceFile, -1, -1);
            model.addPackage(node);
            return node;
        });
    }

    /** Every package of the model, by qualified name. */
    Map<String, PackageNode> packages() {
        return packages;
    }

    // ---- the types ----------------------------------------------------------

    /** Adds a type declaration to the model. */
    TypeNode addType(String fqn,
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
        model.addType(type);
        if (owner != null) {
            owner.addType(type);
        }
        return type;
    }

    /** The type of a qualified name, or null. */
    TypeNode typeByFqn(String fqn) {
        return types.get(fqn);
    }

    /** Every type that carries a given simple name. */
    List<TypeNode> typesBySimpleName(String simpleName) {
        return typesBySimpleName.getOrDefault(simpleName, List.of());
    }

    /** Every type of the model. */
    List<TypeNode> types() {
        return new ArrayList<>(types.values());
    }

    // ---- the type parameters ------------------------------------------------

    /**
     * Remembers the type parameters a generic declaration carries.
     *
     * <p>A generic type and a generic function declare the parameters they
     * are written with, and a name of such a parameter stands for a type that
     * the source itself declares. The model holds no notion of a type
     * parameter, so the names are kept apart: a name that is one of them is
     * a known name of the package, and not a type the project is missing.
     *
     * @param pkg   the package the declaration lives in
     * @param names the names of the parameters
     */
    void declareTypeParameters(PackageNode pkg, Iterable<String> names) {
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
    boolean isTypeParameter(PackageNode pkg, String name) {
        if (pkg == null || name == null) {
            return false;
        }
        Set<String> known = typeParameters.get(pkg.fqn());
        return known != null && known.contains(name);
    }

    // ---- the embedding -------------------------------------------------------

    /**
     * Records that a type embeds another one.
     *
     * <p>An embedded type is a field of the outer type, but its methods are
     * part of the method set of the outer type as well: a call that is made on
     * the outer type reaches the method of the embedded one. The relation is
     * kept apart from the members of the type, because the members of a type
     * are the ones it declares, and the measures of a type count what it
     * declares.
     *
     * @param outer    the type that embeds the other one
     * @param embedded the type it embeds
     */
    void embed(TypeNode outer, TypeNode embedded) {
        if (outer == null || embedded == null || outer == embedded) {
            return;
        }
        embeddedTypes.computeIfAbsent(outer, k -> new ArrayList<>()).add(embedded);
    }

    /** The types that a type embeds. */
    List<TypeNode> embeddedTypesOf(TypeNode type) {
        return embeddedTypes.getOrDefault(type, List.of());
    }

    /** Records a method that a type offers because it embeds another one. */
    void promote(TypeNode outer, BehaviouralNode member) {
        if (outer == null || member == null) {
            return;
        }
        List<BehaviouralNode> members = promotedMethods.computeIfAbsent(outer, k -> new ArrayList<>());
        for (BehaviouralNode known : members) {
            if (known.fqn().equals(member.fqn())) {
                return;
            }
        }
        members.add(member);
    }

    /** The methods that a type offers because it embeds another one. */
    List<BehaviouralNode> promotedMethodsOf(TypeNode type) {
        return promotedMethods.getOrDefault(type, List.of());
    }

    /**
     * Every method a type offers: the ones it declares and the ones it
     * promotes from the types it embeds.
     *
     * <p>The method set does not depend on the type arguments of a generic
     * type: the model holds one type for {@code Stack} whatever it is
     * instantiated with, and the methods of the type are the methods of
     * every one of its instantiations.
     */
    List<BehaviouralNode> methodSet(TypeNode type) {
        if (type == null) {
            return List.of();
        }
        List<BehaviouralNode> out = new ArrayList<>(type.members());
        out.addAll(promotedMethodsOf(type));
        return out;
    }

    /**
     * Records that a name of a package is an alias of another type.
     *
     * <p>A Go alias is not a type of its own: {@code type A = B} says that A
     * and B are the same type, so a name that stands for A stands for B.
     */
    void addAlias(PackageNode pkg, String name, GoTypeRef target) {
        aliases.put(aliasKey(pkg, name), target);
    }

    /** The type an alias stands for, or null when the name is not an alias. */
    GoTypeRef aliasOf(PackageNode pkg, String name) {
        return aliases.get(aliasKey(pkg, name));
    }

    private static String aliasKey(PackageNode pkg, String name) {
        return (pkg == null ? "" : pkg.fqn()) + "." + name;
    }

    // ---- the fields ---------------------------------------------------------

    /** Adds a field to the model and links it to its declaring type. */
    StructuralNode addField(String fqn,
                             String simpleName,
                             TypeNode owner,
                             PackageNode pkg,
                             String sourceFile,
                             int startLine,
                             int endLine,
                             boolean isStatic,
                             GoTypeRef type) {
        StructuralNode field = new StructuralNode(fqn, simpleName, owner, pkg,
                sourceFile, startLine, endLine, isStatic);
        fields.put(fqn, field);
        if (type != null) {
            fieldTypes.put(fqn, type);
        }
        if (owner != null) {
            owner.addField(field);
        }
        return field;
    }

    /** The written type of a field, or null when it is not known. */
    GoTypeRef fieldType(StructuralNode field) {
        return field == null ? null : fieldTypes.get(field.fqn());
    }

    /** The field of a qualified name, or null. */
    StructuralNode fieldByFqn(String fqn) {
        return fields.get(fqn);
    }

    /** The field a type declares under a name, or null. */
    StructuralNode fieldOf(TypeNode type, String name) {
        if (type == null) {
            return null;
        }
        for (StructuralNode field : type.fields()) {
            if (field.simpleName().equals(name)) {
                return field;
            }
        }
        return null;
    }

    // ---- the members --------------------------------------------------------

    /** Adds a member to the model and links it to its declaring type. */
    BehaviouralNode addMethod(String fqn,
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
    BehaviouralNode methodByFqn(String fqn) {
        return methods.get(fqn);
    }

    /**
     * The member of a type that carries a name and a number of parameters.
     *
     * <p>Go does not allow two methods of the same name and the same number
     * of parameters in one type, so a name and an arity identify a method
     * exactly.
     */
    BehaviouralNode findMethod(TypeNode type, String name, int arity) {
        if (type == null) {
            return null;
        }
        BehaviouralNode found = null;
        for (BehaviouralNode member : type.members()) {
            if (!member.simpleName().equals(name)) {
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
        if (found != null) {
            return found;
        }
        // The methods that the type promotes from the types it embeds. A
        // method that the type declares itself wins over a promoted one,
        // because that is what Go does.
        BehaviouralNode promoted = null;
        for (BehaviouralNode member : promotedMethodsOf(type)) {
            if (!member.simpleName().equals(name)) {
                continue;
            }
            if (member.parameterTypes().size() != arity) {
                continue;
            }
            if (promoted != null) {
                // Two embedded types offer a method of the same name: Go
                // would not compile that, and the frontend does not guess.
                return null;
            }
            promoted = member;
        }
        return promoted;
    }

    /**
     * The free function of a package that carries a name and a number of
     * parameters.
     *
     * <p>Go does not allow two free functions of the same name and the same
     * number of parameters in one package, so a name and an arity identify a
     * function exactly.
     */
    BehaviouralNode findPackageFunction(PackageNode pkg, String name, int arity) {
        if (pkg == null) {
            return null;
        }
        BehaviouralNode found = null;
        for (BehaviouralNode member : pkg.members()) {
            if (!member.simpleName().equals(name)) {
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

    /** The package of a qualified name, or null. */
    PackageNode packageByFqn(String fqn) {
        return packages.get(fqn);
    }

    /** The free function of a package that carries a name, whatever its arity. */
    BehaviouralNode findPackageFunction(PackageNode pkg, String name) {
        if (pkg == null) {
            return null;
        }
        for (BehaviouralNode member : pkg.members()) {
            if (member.simpleName().equals(name)) {
                return member;
            }
        }
        return null;
    }

    /** The package of a package name, or null when the model holds none. */
    PackageNode packageByName(String simpleName) {
        for (PackageNode candidate : packages.values()) {
            if (candidate.simpleName().equals(simpleName)) {
                return candidate;
            }
        }
        return null;
    }

    /**
     * Whether a qualifier names a package of the project.
     *
     * <p>A type that is written with the qualifier of a package the model does
     * not hold belongs to the standard library or to a third party. It is not
     * a gap of the model: the model of the project does not miss it. Only a
     * type that a package of the project should hold and does not is a gap,
     * and that is what the other frontends count as well.
     */
    boolean isProjectQualifier(String qualifier) {
        return qualifier != null && !qualifier.isBlank() && packageByName(qualifier) != null;
    }

    /** The member of a type that carries a name, whatever its arity. */
    BehaviouralNode findMethod(TypeNode type, String name) {
        if (type == null) {
            return null;
        }
        for (BehaviouralNode member : type.members()) {
            if (member.simpleName().equals(name)) {
                return member;
            }
        }
        for (BehaviouralNode member : promotedMethodsOf(type)) {
            if (member.simpleName().equals(name)) {
                return member;
            }
        }
        return null;
    }

    /** The package of a name, when exactly one package carries it. */
    PackageNode uniquePackageNamed(String simpleName) {
        PackageNode found = null;
        for (PackageNode candidate : packages.values()) {
            if (!candidate.simpleName().equals(simpleName)) {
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

    // ---- the edges ----------------------------------------------------------

    /**
     * Records that a member reads a field.
     *
     * <p>The provider is the type that declares the field, and the attribute
     * is the name of the field. The distinction between the data of the
     * enclosing type and the data of another type is what ATFD, FDP and LAA
     * are computed from, so it is decided here, once.
     */
    void recordAccess(BehaviouralNode method, StructuralNode field, TypeNode enclosingType) {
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
     * <p>The reference is counted once the edge is recorded, so that the
     * number of the references of this kind is the number of the edges.
     *
     * @param method the member that reads or writes the variable
     * @param global the global variable it reads or writes
     * @return whether the edge was recorded
     */
    boolean recordGlobalAccess(BehaviouralNode method, StructuralNode global) {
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
    void recordCall(BehaviouralNode method, BehaviouralNode target, TypeNode declaringType) {
        if (method == null || target == null) {
            return;
        }
        method.addCall(target.fqn(), declaringType == null ? null : declaringType.fqn());
        model.addRelation(new Relation(RelationKind.CALL, method, target));
    }

    /**
     * Records a call whose target could not be found.
     *
     * <p>The name of the member is still kept, because the metrics that count
     * the fan-out of a type look at the types that are reached and not at the
     * members that were found.
     */
    void recordUnresolvedCall(BehaviouralNode method, String memberFqn, TypeNode declaringType) {
        if (method == null || memberFqn == null) {
            return;
        }
        method.addCall(memberFqn, declaringType == null ? null : declaringType.fqn());
    }

    /** Records that an entity names a type. */
    void recordReference(ModelEntity source, TypeNode target) {
        if (source == null || target == null) {
            return;
        }
        model.addRelation(new Relation(RelationKind.REFER, source, target));
    }

    /** Records an inheritance edge. */
    void recordInheritance(TypeNode subType, TypeNode superType) {
        if (subType == null || superType == null) {
            return;
        }
        subType.addSuperType(superType);
        superType.addSubType(subType);
        model.addRelation(new Relation(RelationKind.INHERIT, subType, superType));
    }
}
