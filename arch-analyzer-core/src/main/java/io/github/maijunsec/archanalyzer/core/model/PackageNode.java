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
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * A package, namespace or directory - the unit that architecture-level metrics
 * (coupling, instability, cycles) are computed over.
 *
 * <p>For Java this is a package; for C/C++ it may be a namespace or a directory
 * depending on how the frontend chooses to group. The model does not care.
 */
public final class PackageNode implements ModelEntity {

    /** How a package was derived; affects only reporting, never the metrics. */
    public enum Kind { PACKAGE, NAMESPACE, DIRECTORY, MODULE }

    private final String fqn;
    private final String simpleName;
    private final Kind kind;
    private final PackageNode parent;
    private final String sourceFile;
    private final int startLine;
    private final int endLine;

    private final List<PackageNode> children = new ArrayList<>();
    private final List<TypeNode> directTypes = new ArrayList<>();

    /**
     * The free functions of the package.
     *
     * <p>C and C++ put a lot of code outside of the classes: a free function
     * belongs to a file or to a namespace, not to a type. The package is the
     * only place that can hold it, so the package holds it. Without this, a
     * free function would not be part of the model at all, and every metric
     * that counts members would miss it.
     */
    private final List<BehaviouralNode> members = new ArrayList<>();

    /**
     * The global variables of the package.
     *
     * <p>A variable that is declared at file scope belongs to no type, just
     * like a free function belongs to no type. The package is the only place
     * that can hold it, so the package holds it.
     */
    private final List<StructuralNode> fields = new ArrayList<>();

    /** Package-level dependency edges, keyed by target package. */
    private final Map<String, Set<String>> outgoing = new LinkedHashMap<>();
    private final Map<String, Set<String>> incoming = new LinkedHashMap<>();
    /** FQN of the type that caused each outgoing edge, for drill-down. */
    private final Map<String, Set<String>> outgoingOrigins = new LinkedHashMap<>();

    /**
     * The packages that this one imports.
     *
     * <p>An import is a dependency of the module that writes it on the
     * module it names, whether the body of the module calls a member of it
     * or not. The fact belongs to the file, and the file belongs to the
     * package, so the package holds it: the package graph follows the
     * imports and not only the members that are called.
     */
    private final List<String> imports = new ArrayList<>();

    public PackageNode(String fqn,
                       String simpleName,
                       Kind kind,
                       PackageNode parent,
                       String sourceFile,
                       int startLine,
                       int endLine) {
        this.fqn = fqn;
        this.simpleName = simpleName;
        this.kind = kind;
        this.parent = parent;
        this.sourceFile = sourceFile;
        this.startLine = startLine;
        this.endLine = endLine;
    }

    @Override public String fqn() { return fqn; }
    @Override public String simpleName() { return simpleName; }
    @Override public String sourceFile() { return sourceFile; }
    @Override public int startLine() { return startLine; }
    @Override public int endLine() { return endLine; }
    @Override public PackageNode owningPackage() { return parent; }

    public Kind kind() { return kind; }
    public PackageNode parent() { return parent; }
    public List<PackageNode> children() { return children; }
    public List<TypeNode> directTypes() { return directTypes; }

    public void addChild(PackageNode child) { children.add(child); }

    public void addType(TypeNode type) { directTypes.add(type); }

    /** The free functions that belong to this package. */
    public List<BehaviouralNode> members() { return members; }

    /** The global variables of the package. */
    public List<StructuralNode> fields() { return fields; }

    /**
     * Adds a global variable to the package, unless it is already there.
     *
     * <p>The same variable is seen by every translation unit that reaches it.
     */
    public void addField(StructuralNode field) {
        for (StructuralNode existing : fields) {
            if (existing.fqn().equals(field.fqn())) {
                return;
            }
        }
        fields.add(field);
    }

    /**
     * Adds a free function to the package, unless it is already there.
     *
     * <p>The same function is seen by every translation unit that reaches it,
     * so it is added again and again. A package that counted it twice would
     * report twice the code it holds.
     */
    public void addMember(BehaviouralNode member) {
        for (BehaviouralNode existing : members) {
            if (existing.fqn().equals(member.fqn())) {
                return;
            }
        }
        members.add(member);
    }

    /** Records that this package depends on {@code targetFqn}. */
    public void addOutgoing(String targetFqn, String originTypeFqn) {
        outgoing.computeIfAbsent(targetFqn, k -> new LinkedHashSet<>()).add(targetFqn);
        if (originTypeFqn != null) {
            outgoingOrigins
                    .computeIfAbsent(targetFqn, k -> new LinkedHashSet<>())
                    .add(originTypeFqn);
        }
    }

    /** Records that {@code sourceFqn} depends on this package. */
    public void addIncoming(String sourceFqn) {
        incoming.computeIfAbsent(sourceFqn, k -> new LinkedHashSet<>()).add(sourceFqn);
    }

    /**
     * Records that this package imports the package of that name.
     *
     * <p>The name is kept as it is written, so that the model can be written
     * out and read back without losing the fact.
     *
     * @param targetFqn the package that is imported
     */
    public void addImport(String targetFqn) {
        if (!imports.contains(targetFqn)) {
            imports.add(targetFqn);
        }
    }

    /** The packages that this one imports. */
    public List<String> imports() {
        return List.copyOf(imports);
    }

    /** Distinct packages this one depends on. */
    public Set<String> outgoingTargets() { return outgoing.keySet(); }

    /** Distinct packages that depend on this one. */
    public Set<String> incomingSources() { return incoming.keySet(); }

    /** The types in this package that cause each outgoing dependency. */
    public Set<String> originsFor(String targetFqn) {
        Set<String> origins = outgoingOrigins.get(targetFqn);
        return origins == null ? Set.of() : origins;
    }

    @Override
    public String toString() { return kind + " " + fqn; }
}
