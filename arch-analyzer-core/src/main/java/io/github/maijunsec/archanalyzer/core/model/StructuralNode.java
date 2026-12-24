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

import java.util.LinkedHashSet;
import java.util.Set;

/**
 * A variable-like declaration: a field, a property or a global variable.
 */
public final class StructuralNode implements ModelEntity {

    private final String fqn;
    private final String simpleName;
    private final TypeNode owner;
    private final PackageNode owningPackage;
    private final String sourceFile;
    private final int startLine;
    private final int endLine;
    private final boolean isStatic;
    private final Set<String> accessors = new LinkedHashSet<>();

    /**
     * The visibility of this attribute.
     *
     * <p>The frontend states it, because only the frontend knows the access
     * levels of the language it reads. An attribute that the frontend does
     * not classify stays at {@link Visibility#PACKAGE}, the level a field
     * has when the language says nothing about it. A language that has no
     * access control at all, such as JavaScript, states the attributes of a
     * class as {@link Visibility#PUBLIC}, because the language hides
     * nothing, and the declarations at the file scope as
     * {@link Visibility#PACKAGE}.
     */
    private Visibility visibility = Visibility.PACKAGE;

    /**
     * The type of the variable, when it is known.
     *
     * <p>The frontend fills it in, because only the frontend knows the type
     * as the code wrote it. The core uses it to know which types a type
     * holds, which is what the coupling between the types is made of.
     */
    private String typeFqn;

    public StructuralNode(String fqn,
                          String simpleName,
                          TypeNode owner,
                          PackageNode owningPackage,
                          String sourceFile,
                          int startLine,
                          int endLine,
                          boolean isStatic) {
        this.fqn = fqn;
        this.simpleName = simpleName;
        this.owner = owner;
        this.owningPackage = owningPackage;
        this.sourceFile = sourceFile;
        this.startLine = startLine;
        this.endLine = endLine;
        this.isStatic = isStatic;
    }

    @Override public String fqn() { return fqn; }
    @Override public String simpleName() { return simpleName; }
    @Override public String sourceFile() { return sourceFile; }
    @Override public int startLine() { return startLine; }
    @Override public int endLine() { return endLine; }
    @Override public PackageNode owningPackage() { return owningPackage; }

    /** The type that declares this variable; null for globals and locals. */
    public TypeNode owner() { return owner; }

    public boolean isStatic() { return isStatic; }

    /** The type of the variable, or null when it is not known. */
    public String typeFqn() { return typeFqn; }

    /** The visibility of this attribute. */
    public Visibility visibility() { return visibility; }

    /** Records the visibility of this attribute. */
    public void setVisibility(Visibility visibility) {
        if (visibility != null) {
            this.visibility = visibility;
        }
    }

    /** Records the type of the variable. */
    public void setTypeFqn(String typeFqn) { this.typeFqn = typeFqn; }

    /** FQNs of the behavioural entities that access this variable. */
    public Set<String> accessors() { return accessors; }

    public void addAccessor(String accessorFqn) { accessors.add(accessorFqn); }

    @Override
    public String toString() { return "field " + fqn; }
}
