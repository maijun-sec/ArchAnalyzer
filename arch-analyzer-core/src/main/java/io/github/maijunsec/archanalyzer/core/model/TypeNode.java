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

package io.github.maijunsec.archanalyzer.core.model;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * A type in the intermediate model: a class, interface, enum, record, annotation,
 * struct or union.
 */
public final class TypeNode implements ModelEntity {

    private final String fqn;
    private final String simpleName;
    private final TypeKind kind;
    private final boolean isAbstract;
    private final PackageNode owningPackage;
    private final String sourceFile;
    private final int startLine;
    private final int endLine;

    private final List<String> unusedImports = new ArrayList<>();

    /**
     * Whether the type is exposed to the other modules.
     *
     * <p>Only the frontend knows: it is the one that reads the export
     * statement of the language. A type that is not exported belongs to its
     * own module, and the criterion of the underutilised abstraction tells
     * the two apart: an abstraction that nobody outside the module may use
     * cannot be underutilised.
     */
    private boolean exported;
    private final List<BehaviouralNode> members = new ArrayList<>();
    private final List<StructuralNode> fields = new ArrayList<>();
    private final Set<TypeNode> superTypes = new LinkedHashSet<>();
    private final Set<TypeNode> subTypes = new LinkedHashSet<>();

    public TypeNode(String fqn,
                    String simpleName,
                    TypeKind kind,
                    boolean isAbstract,
                    PackageNode owningPackage,
                    String sourceFile,
                    int startLine,
                    int endLine) {
        this.fqn = fqn;
        this.simpleName = simpleName;
        this.kind = kind;
        this.isAbstract = isAbstract;
        this.owningPackage = owningPackage;
        this.sourceFile = sourceFile;
        this.startLine = startLine;
        this.endLine = endLine;
    }

    @Override public String fqn() { return fqn; }
    @Override public String simpleName() { return simpleName; }
    @Override public String sourceFile() { return sourceFile; }
    @Override public int startLine() { return startLine; }
    @Override public int endLine() { return endLine; }
    @Override public PackageNode owningPackage() { return owningPackage; }

    public TypeKind kind() { return kind; }

    public boolean isAbstract() { return isAbstract; }

    /**
     * The imports of the file of this type that nothing in the file uses.
     *
     * <p>Only the frontend can tell, because only it reads the imports of a
     * file and the names the file mentions. The imports of a file belong to
     * the type that declares it - a file of a language that has no type has
     * no place to keep them.
     */
    public List<String> unusedImports() { return unusedImports; }

    /** Whether the type is exposed to the other modules. */
    public boolean isExported() { return exported; }

    /** Records that the type is exposed to the other modules. */
    public void setExported(boolean exported) { this.exported = exported; }

    /** Records one import of the file that nothing in the file uses. */
    public void addUnusedImport(String name) {
        if (name != null && !name.isBlank() && !unusedImports.contains(name)) {
            unusedImports.add(name);
        }
    }

    /** Methods and constructors declared by this type. */
    public List<BehaviouralNode> members() { return members; }

    /** Fields declared by this type. */
    public List<StructuralNode> fields() { return fields; }

    /** Direct supertypes (extends / implements). */
    public Set<TypeNode> superTypes() { return superTypes; }

    /** Direct subtypes. */
    public Set<TypeNode> subTypes() { return subTypes; }

    public void addMember(BehaviouralNode member) { members.add(member); }

    public void addField(StructuralNode field) { fields.add(field); }

    /**
     * Merges another report of the same type into this one.
     *
     * <p>A type of a C or C++ program is reported once per translation unit
     * that sees it, and the reports have to become one type rather than
     * several. The members and the fields are merged by their qualified name.
     *
     * @param other another report of the same type
     */
    public void mergeFrom(TypeNode other) {
        if (other == null || other == this) {
            return;
        }
        for (BehaviouralNode member : other.members) {
            BehaviouralNode known = memberByFqn(member.fqn());
            if (known == null) {
                members.add(member);
            } else {
                known.mergeFrom(member);
            }
        }
        for (StructuralNode field : other.fields) {
            boolean known = false;
            for (StructuralNode existing : fields) {
                if (existing.fqn().equals(field.fqn())) {
                    known = true;
                    break;
                }
            }
            if (!known) {
                fields.add(field);
            }
        }
        superTypes.addAll(other.superTypes);
        subTypes.addAll(other.subTypes);
    }

    /** The member with the given qualified name, or null. */
    public BehaviouralNode memberByFqn(String fqn) {
        for (BehaviouralNode member : members) {
            if (member.fqn().equals(fqn)) {
                return member;
            }
        }
        return null;
    }

    public void addSuperType(TypeNode superType) { superTypes.add(superType); }

    public void addSubType(TypeNode subType) { subTypes.add(subType); }

    @Override
    public String toString() { return kind + " " + fqn; }
}
