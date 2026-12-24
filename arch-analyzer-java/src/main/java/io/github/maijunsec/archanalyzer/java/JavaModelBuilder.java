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

import com.github.javaparser.ast.body.TypeDeclaration;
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
 * Projects a parsed Java compilation unit onto the language-agnostic core model.
 *
 * <p>The builder resolves references through the symbol solver so that access and
 * call edges point at the real declaring type rather than at a name that merely
 * looks like it.
 */
public final class JavaModelBuilder {

    private final SystemModel model;
    private final Map<String, PackageNode> packages = new LinkedHashMap<>();
    private final Map<String, TypeNode> types = new LinkedHashMap<>();
    private final Map<String, StructuralNode> fields = new LinkedHashMap<>();
    private final Map<String, BehaviouralNode> methods = new LinkedHashMap<>();

    public JavaModelBuilder(SystemModel model) {
        this.model = model;
    }

    /** The package node for a package name, created on demand. */
    public PackageNode packageFor(String packageName, String sourceFile) {
        String key = packageName == null || packageName.isBlank() ? "(default)" : packageName;
        return packages.computeIfAbsent(key, name -> {
            PackageNode node = new PackageNode(name, name, PackageNode.Kind.PACKAGE,
                    null, sourceFile, -1, -1);
            model.addPackage(node);
            return node;
        });
    }

    /** Adds a type declaration to the model. */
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
        model.addType(type);
        owner.addType(type);
        return type;
    }

    /** Adds a field to the model and links it to its declaring type. */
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

    /** Adds a method to the model and links it to its declaring type. */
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
        }
        return method;
    }

    /**
     * Records that a method accesses a field, distinguishing own from foreign.
     *
     * <p>The distinction is what ATFD, FDP and LAA are computed from, so it must be
     * decided here, once, and never recomputed downstream. The attribute is
     * recorded as "providerType#attribute", the same key an accessor call
     * produces, so that a direct field read and a getter call of the same
     * attribute count once.
     */
    public void recordAccess(BehaviouralNode method, StructuralNode field, TypeNode enclosingType) {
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
     * Records that a method reaches another type's data through an accessor.
     *
     * <p>In Java the data of another object is normally reached through a getter,
     * not by touching its field. Counting only direct field reads would make
     * ATFD close to zero in a well-encapsulated codebase and would hide the
     * feature envy that the accessor call itself expresses.
     */
    public void recordAccessorAccess(BehaviouralNode method,
                                     TypeNode provider,
                                     String attribute,
                                     TypeNode enclosingType) {
        if (method == null || provider == null || attribute == null) {
            return;
        }
        // The data is reached through an accessor, not by touching the field.
        method.addDataAccess(provider.fqn(), attribute,
                isOwn(provider, enclosingType), true);
    }

    /** Whether a provider type holds the data of the enclosing type itself. */
    private boolean isOwn(TypeNode provider, TypeNode enclosingType) {
        return enclosingType != null
                && (provider == enclosingType || isSuperTypeOf(enclosingType, provider));
    }

    /**
     * Whether the type declares or inherits a field with the given name.
     */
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
     * <p>The name of a member carries the types of its parameters, because a
     * class may have several members with the same name and the same number
     * of parameters. When the exact name is not known, the member that has
     * the name and that number of parameters is looked for, and the call is
     * recorded under the name that member really has: the metrics that count
     * the callers of a member look for that name.
     */
    public void recordCall(BehaviouralNode method,
                            String targetMethodFqn,
                            String declaringTypeFqn,
                            int parameterCount) {
        if (method == null || targetMethodFqn == null) {
            return;
        }
        BehaviouralNode target = methods.get(targetMethodFqn);
        if (target == null) {
            target = findByQualifiedName(targetMethodFqn, parameterCount);
        }
        if (target != null) {
            method.addCall(target.fqn(), declaringTypeFqn);
            model.addRelation(new Relation(RelationKind.CALL, method, target));
            return;
        }
        method.addCall(targetMethodFqn, declaringTypeFqn);
    }

    /**
     * The member whose qualified name is the given one, whatever the types
     * of its parameters.
     *
     * <p>The name of the member and the number of its parameters are what
     * tell the overloads of a name apart when the types do not match
     * exactly - a call that names a generic type, for instance.
     *
     * @return the member, or null when there is none or more than one
     */
    private BehaviouralNode findByQualifiedName(String fqn, int parameterCount) {
        String name = fqn.contains("(") ? fqn.substring(0, fqn.indexOf('(')) : fqn;
        BehaviouralNode found = null;
        for (BehaviouralNode candidate : methods.values()) {
            if (!candidate.fqn().startsWith(name + "(")) {
                continue;
            }
            if (candidate.parameterTypes().size() != parameterCount) {
                continue;
            }
            if (found != null) {
                return null;
            }
            found = candidate;
        }
        return found;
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

    /** All packages created so far. */
    public Map<String, PackageNode> packages() {
        return packages;
    }

    /** All types created so far. */
    public Map<String, TypeNode> types() {
        return types;
    }
}
