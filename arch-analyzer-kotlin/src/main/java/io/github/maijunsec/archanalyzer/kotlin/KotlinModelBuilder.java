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
import java.util.List;
import java.util.Map;

/**
 * Projects the facts of a Kotlin project onto the language-agnostic core model.
 *
 * <p>The builder is the only place that knows what a Kotlin construct means in
 * the model. Names use the dot of the model, so a class in the package
 * {@code shop} is called {@code shop.Order}.
 *
 * <p>Every member is registered under its qualified name and the registration
 * is idempotent: the same report of the same member merges into the one that
 * is already there instead of being counted twice.
 */
public final class KotlinModelBuilder {

    private final SystemModel model;
    private final Map<String, PackageNode> packages = new LinkedHashMap<>();
    private final Map<String, TypeNode> types = new LinkedHashMap<>();
    private final Map<String, StructuralNode> fields = new LinkedHashMap<>();
    private final Map<String, BehaviouralNode> methods = new LinkedHashMap<>();

    public KotlinModelBuilder(SystemModel model) {
        this.model = model;
    }

    /** The package node for a qualified name, created on demand. */
    public PackageNode packageFor(String fqn,
                                  String simpleName,
                                  PackageNode.Kind kind,
                                  PackageNode parent,
                                  String sourceFile) {
        return packages.computeIfAbsent(fqn, name -> {
            PackageNode node = new PackageNode(name, simpleName, kind, parent,
                    sourceFile, -1, -1);
            model.addPackage(node);
            if (parent != null) {
                parent.addChild(node);
            }
            return node;
        });
    }

    /**
     * Adds a type to the model.
     *
     * <p>A type is reported once. The report of a type that is already there
     * returns the type that is already there.
     */
    public TypeNode addType(String fqn,
                            String simpleName,
                            TypeKind kind,
                            boolean isAbstract,
                            PackageNode owner,
                            String sourceFile,
                            int startLine,
                            int endLine) {
        TypeNode existing = types.get(fqn);
        if (existing != null) {
            return existing;
        }
        TypeNode type = new TypeNode(fqn, simpleName, kind, isAbstract, owner,
                sourceFile, startLine, endLine);
        types.put(fqn, type);
        model.addType(type);
        if (owner != null) {
            owner.addType(type);
        }
        return type;
    }

    /** Adds an attribute of a type or a variable of a package to the model. */
    public StructuralNode addField(String fqn,
                                   String simpleName,
                                   TypeNode owner,
                                   PackageNode pkg,
                                   String sourceFile,
                                   int startLine,
                                   int endLine,
                                   boolean isStatic) {
        StructuralNode existing = fields.get(fqn);
        if (existing != null) {
            return existing;
        }
        StructuralNode field = new StructuralNode(fqn, simpleName, owner, pkg,
                sourceFile, startLine, endLine, isStatic);
        fields.put(fqn, field);
        if (owner != null) {
            if (!hasFieldOf(owner, fqn)) {
                owner.addField(field);
            }
        } else if (pkg != null) {
            pkg.addField(field);
        }
        return field;
    }

    /**
     * The global variables of the project: the fields that belong to no type.
     *
     * <p>A global variable stands at file scope in a package. The frontend is
     * the one that knows it, because the frontend is the one that reads the
     * file and sees it there.
     *
     * @return the globals, in the order they were declared
     */
    public List<StructuralNode> globals() {
        List<StructuralNode> out = new ArrayList<>();
        for (StructuralNode field : fields.values()) {
            if (field.owner() == null) {
                out.add(field);
            }
        }
        return out;
    }

    /**
     * Records that a member reads a global variable.
     *
     * <p>The edge is kept apart from the edge of an access to the data of a
     * type, because the provider of a global is a package and not a type: a
     * package that was counted as if it were a type would pollute the
     * coupling measures.
     *
     * <p>The reference is counted once, when the edge is written, so that the
     * number of the references of this kind is the number of the edges.
     *
     * @param member the member that reads the global
     * @param global the global variable that is read
     */
    public void recordGlobalAccess(BehaviouralNode member, StructuralNode global) {
        if (member == null || global == null) {
            return;
        }
        for (Relation existing : model.relations()) {
            if (existing.kind() == RelationKind.GLOBAL_ACCESS
                    && existing.source() == member
                    && existing.target() == global) {
                // The edge is already there: the reference was counted then.
                return;
            }
        }
        model.addRelation(new Relation(RelationKind.GLOBAL_ACCESS, member, global));
        model.countReference(ReferenceKind.GLOBAL, true);
    }

    private boolean hasFieldOf(TypeNode type, String fqn) {
        for (StructuralNode field : type.fields()) {
            if (field.fqn().equals(fqn)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Adds a member of a type or a function of a package to the model.
     *
     * <p>A member that is already there is merged into the one that is already
     * there: the reports of one member are the reports of one member.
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
        BehaviouralNode existing = methods.get(fqn);
        if (existing != null) {
            existing.mergeFrom(new BehaviouralNode(fqn, simpleName, owner, pkg,
                    sourceFile, startLine, endLine, complexity, loc, nloc,
                    isConstructor, isStatic, isPublic));
            attach(existing, owner, pkg);
            return existing;
        }
        BehaviouralNode method = new BehaviouralNode(fqn, simpleName, owner, pkg,
                sourceFile, startLine, endLine, complexity, loc, nloc,
                isConstructor, isStatic, isPublic);
        methods.put(fqn, method);
        attach(method, owner, pkg);
        return method;
    }

    /**
     * Puts a member where it belongs.
     *
     * <p>A member of a type belongs to that type. A top level function belongs
     * to the package of its file, which is the only container that can hold
     * it: a function that is in no container at all would be missing from
     * every metric that counts members.
     */
    private void attach(BehaviouralNode method, TypeNode owner, PackageNode pkg) {
        if (owner != null) {
            if (owner.memberByFqn(method.fqn()) == null) {
                owner.addMember(method);
            }
            return;
        }
        if (pkg != null) {
            pkg.addMember(method);
        }
    }

    /**
     * Records that a member reaches the data of a type.
     *
     * <p>The distinction between own and foreign data is decided here, once,
     * because every coupling metric is computed from it.
     *
     * @param method      the member that reaches the data
     * @param provider    the type that owns the attribute
     * @param attribute   the attribute that is reached
     * @param enclosing   the type the member belongs to
     * @param viaAccessor whether the data was reached through an accessor
     *                    rather than by touching the field itself
     */
    public void recordAccess(BehaviouralNode method,
                              TypeNode provider,
                              String attribute,
                              TypeNode enclosing,
                              boolean viaAccessor) {
        if (method == null || provider == null || attribute == null) {
            return;
        }
        method.addDataAccess(provider.fqn(), attribute,
                isOwn(provider, enclosing), viaAccessor);
        StructuralNode field = fieldByFqn(provider.fqn() + "." + attribute);
        if (field != null) {
            field.addAccessor(method.fqn());
            model.addRelation(new Relation(RelationKind.ACCESS, method, field));
        }
    }

    /** Whether a provider type holds the data of the enclosing type itself. */
    private boolean isOwn(TypeNode provider, TypeNode enclosing) {
        return enclosing != null
                && (provider == enclosing || isSuperTypeOf(enclosing, provider));
    }

    /**
     * Records that a member calls another member.
     *
     * <p>The call is recorded under the qualified name the target really has,
     * because the metrics that count the callers of a member look for that
     * name.
     */
    public void recordCall(BehaviouralNode method,
                           String targetMethodFqn,
                           String declaringTypeFqn) {
        if (method == null || targetMethodFqn == null) {
            return;
        }
        BehaviouralNode target = memberOf(targetMethodFqn);
        if (target != null) {
            method.addCall(target.fqn(), declaringTypeFqn);
            model.addRelation(new Relation(RelationKind.CALL, method, target));
            return;
        }
        method.addCall(targetMethodFqn, declaringTypeFqn);
    }

    /**
     * The member that a call reaches, whatever its arity.
     *
     * @param fqn the qualified name of the member
     * @return the member, or null when the model does not hold it
     */
    private BehaviouralNode memberOf(String fqn) {
        if (fqn == null) {
            return null;
        }
        BehaviouralNode target = methods.get(fqn);
        if (target == null) {
            target = findByQualifiedName(fqn);
        }
        return target;
    }

    /**
     * Whether the model holds the member that a call reaches.
     *
     * <p>This is what tells a call that was bound to a member of the
     * project from a call that was bound to a member the model does not
     * hold: the second one is a gap in the model.
     *
     * @param fqn the qualified name of the member
     * @return whether the model holds it
     */
    public boolean holdsMember(String fqn) {
        return memberOf(fqn) != null;
    }

    /**
     * The member whose qualified name is the given one, whatever its arity.
     *
     * @return the member, or null when there is none or more than one
     */
    private BehaviouralNode findByQualifiedName(String fqn) {
        String name = fqn.contains("(") ? fqn.substring(0, fqn.indexOf('(')) : fqn;
        BehaviouralNode found = null;
        for (BehaviouralNode candidate : methods.values()) {
            if (!candidate.fqn().startsWith(name + "(")) {
                continue;
            }
            if (found != null) {
                return null;
            }
            found = candidate;
        }
        return found;
    }

    /**
     * Counts a reference that was looked for.
     *
     * <p>The count is what the report shows as the completeness of the model:
     * a reference that could not be resolved is a part of the code that the
     * analysis knows nothing about. The kind of the reference is kept,
     * because the four kinds are resolved in different ways and fail in
     * different ways.
     *
     * @param kind     the kind of the reference
     * @param resolved whether the reference was found
     */
    public void countReference(ReferenceKind kind, boolean resolved) {
        model.countReference(kind, resolved);
    }

    /**
     * Counts a reference that was looked for and not found, and keeps where
     * it stands so that the list of them can be looked at.
     *
     * @param kind   the kind of the reference
     * @param file   the file the reference stands in, null when it is not known
     * @param line   the line the reference stands on, 0 when it is not known
     * @param symbol the name that was looked for
     */
    public void countUnresolved(ReferenceKind kind,
                                String file,
                                int line,
                                String symbol) {
        model.countUnresolved(kind, file, line, symbol);
    }

    /** Records that an entity names a type. */
    public void recordReference(ModelEntity source, TypeNode target) {
        if (source == null || target == null) {
            return;
        }
        model.addRelation(new Relation(RelationKind.REFER, source, target));
    }

    /** Records an inheritance edge. */
    public void recordInheritance(TypeNode subType, TypeNode superType) {
        if (subType == null || superType == null) {
            return;
        }
        subType.addSuperType(superType);
        superType.addSubType(subType);
        model.addRelation(new Relation(RelationKind.INHERIT, subType, superType));
    }

    /** Whether candidate is a (transitive) supertype of type. */
    public boolean isSuperTypeOf(TypeNode type, TypeNode candidate) {
        if (type == null || candidate == null) {
            return false;
        }
        if (type == candidate) {
            return true;
        }
        for (TypeNode superType : type.superTypes()) {
            if (superType == candidate || isSuperTypeOf(superType, candidate)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Whether the type declares or inherits a field with the given name.
     */
    public boolean hasField(TypeNode type, String fieldName) {
        if (type == null) {
            return false;
        }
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

    /** Looks up a type that has already been registered. */
    public TypeNode typeByFqn(String fqn) {
        return types.get(fqn);
    }

    /** Looks up a field that has already been registered. */
    public StructuralNode fieldByFqn(String fqn) {
        return fields.get(fqn);
    }

    /** Looks up a member that has already been registered. */
    public BehaviouralNode methodByFqn(String fqn) {
        return methods.get(fqn);
    }

    /** All types created so far. */
    public Map<String, TypeNode> types() {
        return types;
    }

    /** All members created so far. */
    public Map<String, BehaviouralNode> methods() {
        return methods;
    }

    /** The supertypes of a type, nearest first. */
    public List<TypeNode> superTypesOf(TypeNode type) {
        List<TypeNode> out = new ArrayList<>();
        collectSuperTypes(type, out);
        return out;
    }

    private void collectSuperTypes(TypeNode type, List<TypeNode> out) {
        if (type == null) {
            return;
        }
        for (TypeNode superType : type.superTypes()) {
            if (!out.contains(superType)) {
                out.add(superType);
                collectSuperTypes(superType, out);
            }
        }
    }
}
