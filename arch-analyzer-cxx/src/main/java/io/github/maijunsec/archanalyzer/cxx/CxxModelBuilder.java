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

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Projects a parsed C or C++ translation unit onto the language-agnostic core
 * model.
 *
 * <p>The builder is the only place that knows what a C++ construct means in
 * the model. Names use the C++ separator {@code ::}, so a type in the
 * namespace {@code demo} is called {@code demo::Order}.
 */
public final class CxxModelBuilder {

    private final SystemModel model;
    private final Map<String, PackageNode> packages = new LinkedHashMap<>();
    private final Map<String, TypeNode> types = new LinkedHashMap<>();
    private final Map<String, StructuralNode> fields = new LinkedHashMap<>();
    private final Map<String, BehaviouralNode> methods = new LinkedHashMap<>();

    public CxxModelBuilder(SystemModel model) {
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
     * Adds a type declaration to the model.
     *
     * <p>A type of a C or C++ program is seen by every translation unit that
     * reaches it, so the same type is reported again and again. The reports
     * are of one type, so the second report returns the type that is already
     * there instead of adding a second one.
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

    /** Adds a field or a global variable to the model. */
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
            // A variable that belongs to no type belongs to the package.
            pkg.addField(field);
        }
        return field;
    }

    /** Whether the type already carries the field with this qualified name. */
    private boolean hasFieldOf(TypeNode type, String fqn) {
        for (StructuralNode field : type.fields()) {
            if (field.fqn().equals(fqn)) {
                return true;
            }
        }
        return false;
    }

    /** Adds a method or a free function to the model. */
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
            // The member is known already: a declaration in a header and its
            // definition in a source file are one member, so the reports are
            // merged instead of counted twice.
            existing.mergeFrom(new BehaviouralNode(fqn, simpleName, owner, pkg,
                    sourceFile, startLine, endLine, complexity, loc, nloc,
                    isConstructor, isStatic, isPublic));
            attach(methods.get(fqn), owner, pkg);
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
     * <p>A member of a type belongs to that type. A free function belongs to
     * the package it was written in: there is no type that could hold it, and
     * a function that is in no container at all would be missing from every
     * metric that counts members.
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
     * Records that a method reads or writes a field.
     *
     * <p>The distinction between own and foreign data is decided here, once,
     * because every coupling metric is computed from it.
     */
    public void recordAccess(BehaviouralNode method, StructuralNode field,
                              TypeNode enclosingType) {
        if (method == null || field == null) {
            return;
        }
        TypeNode provider = field.owner();
        if (provider == null) {
            return;
        }
        // A direct field read: it reaches into the data of another object.
        method.addDataAccess(provider.fqn(), field.simpleName(),
                isOwn(provider, enclosingType), false);
        field.addAccessor(method.fqn());
        model.addRelation(new Relation(RelationKind.ACCESS, method, field));
    }

    /**
     * Records that a member reads or writes a global variable.
     *
     * <p>The edge is kept apart from the edge of an attribute access: the key
     * of a data access is "provider type # attribute", and the provider of a
     * global is a package. A package that was counted as if it were a type
     * would pollute the coupling measures.
     *
     * <p>The reference is counted once the edge is recorded, so that the number
     * of the references of this kind is the number of the edges.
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

    /** Whether a provider type holds the data of the enclosing type itself. */
    private boolean isOwn(TypeNode provider, TypeNode enclosingType) {
        return enclosingType != null
                && (provider == enclosingType || isSuperTypeOf(enclosingType, provider));
    }

    /** Whether the type declares or inherits a field with the given name. */
    public boolean hasField(String typeFqn, String fieldName) {
        TypeNode type = types.get(typeFqn);
        if (type == null) {
            return false;
        }
        for (StructuralNode field : type.fields()) {
            if (field.simpleName().equals(fieldName)) {
                return true;
            }
        }
        for (TypeNode superType : type.superTypes()) {
            if (hasField(superType.fqn(), fieldName)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Records that a method calls another method.
     *
     * <p>The name of the target carries the number of its parameters, because
     * a class may have several members with the same name. When the exact
     * name is not known, the member that has the name is looked for, and the
     * call is recorded under the name that member really has: the metrics
     * that count the callers of a member look for that name.
     */
    public void recordCall(BehaviouralNode method,
                            String targetMethodFqn,
                            String declaringTypeFqn) {
        if (method == null || targetMethodFqn == null) {
            return;
        }
        BehaviouralNode target = methodForCall(targetMethodFqn);
        if (target != null) {
            method.addCall(target.fqn(), declaringTypeFqn);
            model.addRelation(new Relation(RelationKind.CALL, method, target));
            return;
        }
        method.addCall(targetMethodFqn, declaringTypeFqn);
    }

    /**
     * The member that a name stands for.
     *
     * <p>The name of a member carries the number of its parameters, because
     * a class may have several members of the same name. When the exact name
     * is not known, the member that has the name is looked for.
     *
     * @param fqn the qualified name of the member
     * @return the member, or null when the model does not hold it
     */
    public BehaviouralNode methodForCall(String fqn) {
        if (fqn == null) {
            return null;
        }
        BehaviouralNode target = methods.get(fqn);
        return target != null ? target : findByQualifiedName(fqn);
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
     * analysis knows nothing about. The kind of the reference is kept, because
     * the four kinds are resolved in different ways and fail in different ways.
     *
     * @param kind     the kind of the reference
     * @param resolved whether the reference was found
     */
    public void countReference(ReferenceKind kind, boolean resolved) {
        model.countReference(kind, resolved);
    }

    /**
     * Counts a reference that was looked for and not found, and keeps where it
     * stands so that the list of them can be looked at.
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

    /** Records that an entity references a type. */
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

    /** Looks up a type that has already been registered. */
    public TypeNode typeByFqn(String fqn) {
        return types.get(fqn);
    }

    /** Looks up a field that has already been registered. */
    public StructuralNode fieldByFqn(String fqn) {
        return fields.get(fqn);
    }

    /** Looks up a method that has already been registered. */
    public BehaviouralNode methodByFqn(String fqn) {
        return methods.get(fqn);
    }

    /** All types created so far. */
    public Map<String, TypeNode> types() {
        return types;
    }
}
