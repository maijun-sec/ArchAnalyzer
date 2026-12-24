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
 * A method, constructor or free function.
 *
 * <p>The sets on this class carry the pre-resolved dependency edges that the metric
 * engine consumes. Each is a set, which encodes inFusion's counting convention:
 * calling the same method twice from one method counts once.
 *
 * <p>Data accesses are modelled uniformly. In Java the data of another object is
 * usually reached through an accessor rather than by touching its field, so a
 * direct field read and a getter call are both recorded as a "data access" of a
 * named attribute. That is what makes ATFD, FDP and LAA behave the way Lanza and
 * Marinescu describe them in a Java codebase.
 */
public final class BehaviouralNode implements ModelEntity {

    private final String fqn;
    private final String simpleName;
    private final TypeNode owner;
    private final PackageNode owningPackage;
    private final String sourceFile;
    private final int startLine;
    private final int endLine;

    private int cyclomaticComplexity;
    private int loc;
    private int nloc;
    private final List<String> parameterTypes = new ArrayList<>();
    private final boolean isConstructor;
    private final boolean isStatic;

    /**
     * The visibility of this member.
     *
     * <p>The frontend states it, because only the frontend knows the access
     * levels of the language it reads. The core uses it for the measures of
     * encapsulation: how much of a type is visible from the outside.
     *
     * <p>A member that the frontend does not classify keeps the level that the
     * coarse public flag implies, so that a frontend that says nothing is
     * still correct.
     */
    private Visibility visibility;

    /**
     * The type this member returns, when it is known.
     *
     * <p>The frontend fills it in, because only the frontend knows the type
     * as the code wrote it. A returned type is a dependency of the member just
     * as much as a parameter type is, and the coupling measures count it.
     */
    private String returnTypeFqn;

    /**
     * Whether this member is a pure accessor of the enclosing type's own data.
     *
     * <p>The frontend decides this, because only the frontend knows the language's
     * accessor convention. The core uses it to separate real behaviour from
     * attribute plumbing, which is what the Data Class detector needs.
     */
    private boolean accessor;

    /**
     * Attributes of the enclosing type that this entity accesses, keyed by
     * "providerType#attribute".
     */
    private final Set<String> accessesOwnData = new LinkedHashSet<>();
    /** Attributes of other types that this entity accesses, same key format. */
    private final Set<String> accessesForeignData = new LinkedHashSet<>();
    /**
     * The foreign attributes that were reached by touching the field itself.
     *
     * <p>Reaching the data of another object through its getter is a milder
     * form of coupling than reaching into the field, because the getter keeps
     * the access inside the class that owns the data. The weighted ATFD tells
     * the two apart.
     */
    private final Set<String> foreignDataDirect = new LinkedHashSet<>();
    /** The foreign attributes that were reached through an accessor. */
    private final Set<String> foreignDataViaAccessor = new LinkedHashSet<>();
    /** The distinct types that provide this entity's foreign data. */
    private final Set<String> foreignDataProviders = new LinkedHashSet<>();

    /** FQNs of methods invoked by this entity. */
    private final Set<String> calledMethods = new LinkedHashSet<>();
    /** FQNs of types whose methods this entity invokes. */
    private final Set<String> calledTypes = new LinkedHashSet<>();

    /**
     * The deepest nesting of control structures inside this entity.
     *
     * <p>The frontend computes it, because only the frontend knows the syntax
     * of the language. The core uses it for the nesting criteria.
     */
    private int maxNestingDepth;

    /**
     * The chains of calls that this entity performs.
     *
     * <p>A chain is the sequence of methods that are called on the result of
     * the previous call, as in {@code a.b().c()}. The frontend extracts them
     * because the chain is a property of the syntax, not of the model.
     */
    private final List<List<String>> callChains = new ArrayList<>();

    /**
     * A normalised hash of every line of the body.
     *
     * <p>Two methods with the same hashes have the same shape, which is how
     * the duplication criterion recognises copies. The frontend computes the
     * hashes because it is the only layer that sees the source text.
     */
    private final List<String> sourceLineHashes = new ArrayList<>();
    /** FQNs of types named in this entity's signature or body. */
    private final Set<String> referencedTypes = new LinkedHashSet<>();

    public BehaviouralNode(String fqn,
                           String simpleName,
                           TypeNode owner,
                           PackageNode owningPackage,
                           String sourceFile,
                           int startLine,
                           int endLine,
                           int cyclomaticComplexity,
                           int loc,
                           int nloc,
                           boolean isConstructor,
                           boolean isStatic,
                           boolean isPublic) {
        this.fqn = fqn;
        this.simpleName = simpleName;
        this.owner = owner;
        this.owningPackage = owningPackage;
        this.sourceFile = sourceFile;
        this.startLine = startLine;
        this.endLine = endLine;
        this.cyclomaticComplexity = cyclomaticComplexity;
        this.loc = loc;
        this.nloc = nloc;
        this.isConstructor = isConstructor;
        this.isStatic = isStatic;
        this.visibility = isPublic ? Visibility.PUBLIC : Visibility.PACKAGE;
    }

    @Override public String fqn() { return fqn; }
    @Override public String simpleName() { return simpleName; }
    @Override public String sourceFile() { return sourceFile; }
    @Override public int startLine() { return startLine; }
    @Override public int endLine() { return endLine; }
    @Override public PackageNode owningPackage() { return owningPackage; }

    /** The declaring type; null for free functions. */
    public TypeNode owner() { return owner; }

    public int cyclomaticComplexity() { return cyclomaticComplexity; }
    public int loc() { return loc; }
    public int nloc() { return nloc; }
    public List<String> parameterTypes() { return parameterTypes; }
    public boolean isConstructor() { return isConstructor; }
    public boolean isStatic() { return isStatic; }

    /** Whether the member is publicly visible. */
    public boolean isPublic() { return visibility() == Visibility.PUBLIC; }

    /**
     * The visibility of this member.
     *
     * @return the level, never null
     */
    public Visibility visibility() {
        return visibility == null ? Visibility.PACKAGE : visibility;
    }

    /** Records the visibility of this member. */
    public void setVisibility(Visibility visibility) {
        if (visibility != null) {
            this.visibility = visibility;
        }
    }

    /** The type this member returns, or null when it is not known. */
    public String returnTypeFqn() { return returnTypeFqn; }

    /** Records the type this member returns. */
    public void setReturnTypeFqn(String returnTypeFqn) { this.returnTypeFqn = returnTypeFqn; }

    /** Whether the member is a pure accessor of the enclosing type's own data. */
    public boolean isAccessor() { return accessor; }

    /** Marks this member as an accessor. */
    public void markAccessor() { this.accessor = true; }

    /** Attributes of the enclosing type that this entity accesses. */
    public Set<String> accessesOwnData() { return accessesOwnData; }

    /** Attributes of other types that this entity accesses. */
    public Set<String> accessesForeignData() { return accessesForeignData; }

    /** The foreign attributes that were reached by touching the field itself. */
    public Set<String> foreignDataDirect() { return foreignDataDirect; }

    /** The foreign attributes that were reached through an accessor. */
    public Set<String> foreignDataViaAccessor() { return foreignDataViaAccessor; }

    /** The distinct types that provide this entity's foreign data. */
    public Set<String> foreignDataProviders() { return foreignDataProviders; }

    public Set<String> calledMethods() { return calledMethods; }
    public Set<String> calledTypes() { return calledTypes; }
    public Set<String> referencedTypes() { return referencedTypes; }

    /**
     * Adds a parameter type.
     *
     * <p>The list keeps the order of the signature, and it keeps a type that
     * appears twice, because the arity of a signature matters as much as the
     * types it carries.
     */
    public void addParameterType(String typeFqn) {
        if (typeFqn != null) {
            parameterTypes.add(typeFqn);
        }
    }

    /**
     * Replaces the parameter types with the ones of a report.
     *
     * <p>A declaration in a header and its definition in a source file are two
     * reports of the same signature. The types are put in as a whole, so that
     * the second report does not add the same parameters twice.
     */
    public void setParameterTypes(List<String> types) {
        parameterTypes.clear();
        if (types != null) {
            parameterTypes.addAll(types);
        }
    }

    /**
     * Records a data access.
     *
     * @param providerTypeFqn the type that owns the attribute
     * @param attributeName   the attribute being accessed
     * @param own             whether the provider is the enclosing type or an ancestor
     */
    public void addDataAccess(String providerTypeFqn, String attributeName, boolean own) {
        addDataAccess(providerTypeFqn, attributeName, own, false);
    }

    /**
     * Records a data access and how the data was reached.
     *
     * @param providerTypeFqn the type that owns the attribute
     * @param attributeName   the attribute being accessed
     * @param own             whether the provider is the enclosing type or an ancestor
     * @param viaAccessor     whether the data was reached through an accessor
     *                        rather than by touching the field itself
     */
    public void addDataAccess(String providerTypeFqn,
                               String attributeName,
                               boolean own,
                               boolean viaAccessor) {
        String key = providerTypeFqn + "#" + attributeName;
        if (own) {
            accessesOwnData.add(key);
            return;
        }
        accessesForeignData.add(key);
        foreignDataProviders.add(providerTypeFqn);
        if (viaAccessor) {
            foreignDataViaAccessor.add(key);
        } else {
            foreignDataDirect.add(key);
        }
    }

    public void addCall(String methodFqn, String declaringTypeFqn) {
        calledMethods.add(methodFqn);
        if (declaringTypeFqn != null) {
            calledTypes.add(declaringTypeFqn);
        }
    }

    /**
     * Records that this entity calls the methods of a type.
     *
     * <p>The type is counted on its own, without the method that was called:
     * the fan-out of a type is the number of types it reaches, not the number
     * of calls it makes.
     *
     * @param typeFqn the type whose methods are called
     */
    public void addCalledType(String typeFqn) {
        if (typeFqn != null) {
            calledTypes.add(typeFqn);
        }
    }

    public void addReferencedType(String typeFqn) { referencedTypes.add(typeFqn); }

    /** The deepest nesting of control structures inside this entity. */
    public int maxNestingDepth() { return maxNestingDepth; }

    /** Records the deepest nesting of control structures. */
    public void setMaxNestingDepth(int depth) { this.maxNestingDepth = depth; }

    /** The chains of calls that this entity performs. */
    public List<List<String>> callChains() { return callChains; }

    /** Records a chain of calls. */
    public void addCallChain(List<String> chain) {
        if (chain != null && chain.size() > 1) {
            callChains.add(List.copyOf(chain));
        }
    }

    /** The normalised hashes of the lines of the body. */
    public List<String> sourceLineHashes() { return sourceLineHashes; }

    /**
     * Merges another report of the same member into this one.
     *
     * <p>A member of a C or C++ program is often reported more than once: a
     * declaration in a header and its definition in a source file, or the
     * same header reached through several translation units. The reports are
     * of one member, so they are merged instead of counted twice.
     *
     * <p>The numbers of a declaration and of a definition do not overlap, so
     * the larger ones are taken. The sets of accesses, calls and signatures
     * are unions.
     *
     * @param other another report of the same member
     */
    public void mergeFrom(BehaviouralNode other) {
        if (other == null || other == this) {
            return;
        }
        this.cyclomaticComplexity = Math.max(this.cyclomaticComplexity, other.cyclomaticComplexity);
        this.loc = Math.max(this.loc, other.loc);
        this.nloc = Math.max(this.nloc, other.nloc);
        this.maxNestingDepth = Math.max(this.maxNestingDepth, other.maxNestingDepth);
        this.accessor = this.accessor || other.accessor;
        // The level of a declaration and of its definition is the same level,
        // so the more specific of the two is kept.
        if (this.visibility == null || this.visibility == Visibility.PACKAGE) {
            this.visibility = other.visibility;
        }
        if (this.returnTypeFqn == null) {
            this.returnTypeFqn = other.returnTypeFqn;
        }
        // The signature is replaced as a whole rather than merged: the
        // parameters of a declaration and of its definition are the same
        // parameters, and adding them together would double the arity.
        if (other.parameterTypes.size() > this.parameterTypes.size()) {
            this.parameterTypes.clear();
            this.parameterTypes.addAll(other.parameterTypes);
        }
        this.accessesOwnData.addAll(other.accessesOwnData);
        this.accessesForeignData.addAll(other.accessesForeignData);
        this.foreignDataDirect.addAll(other.foreignDataDirect);
        this.foreignDataViaAccessor.addAll(other.foreignDataViaAccessor);
        this.foreignDataProviders.addAll(other.foreignDataProviders);
        this.calledMethods.addAll(other.calledMethods);
        this.calledTypes.addAll(other.calledTypes);
        this.referencedTypes.addAll(other.referencedTypes);
        for (List<String> chain : other.callChains) {
            this.callChains.add(chain);
        }
        // The body of a member is replaced rather than merged: a
        // declaration in a header and its definition in a source file hold
        // the same body, and adding them together would count it twice.
        if (other.sourceLineHashes.size() > this.sourceLineHashes.size()) {
            this.sourceLineHashes.clear();
            this.sourceLineHashes.addAll(other.sourceLineHashes);
        }
    }

    /** Records the normalised hash of one line of the body. */
    public void addSourceLineHash(String hash) {
        if (hash != null && !hash.isBlank()) {
            sourceLineHashes.add(hash);
        }
    }

    /**
     * Takes the body of another report of the member, when that report holds
     * more of it.
     *
     * <p>The rule is the same as the one for the size of the member: the
     * larger report wins, so that a declaration never hides the body of the
     * definition that comes with it.
     *
     * @param hashes the hashes of the lines of another report
     */
    public void mergeSourceLineHashes(List<String> hashes) {
        if (hashes == null || hashes.size() <= this.sourceLineHashes.size()) {
            return;
        }
        this.sourceLineHashes.clear();
        this.sourceLineHashes.addAll(hashes);
    }

    /**
     * Whether this entity participates in instance-level cohesion analysis.
     * Static methods and constructors are excluded, matching the Lanza and Marinescu
     * definition of TCC / LCC.
     */
    /**
     * The weak signature of the member: its name and its number of parameters.
     *
     * <p>Two members of the same name may have different signatures, and only
     * the ones with the same signature can replace each other. The qualified
     * name carries the type as well, which is what makes it unique; the
     * signature drops it, which is what makes it comparable.
     *
     * <p>The arity comes from the parameter types the frontend recorded, not
     * from the text of the qualified name, so that the signature is the same
     * in every language whatever shape a frontend gives to a name.
     */
    public String signature() {
        return simpleName + "(" + parameterTypes.size() + ")";
    }

    /**
     * The weak signature of a qualified name: its name and its parameter count.
     *
     * <p>The name is the last segment of the qualified name, so the type that
     * declares it drops away. The parameter count is taken from the name
     * itself when it carries one, as the frontends write it.
     *
     * @param fqn the qualified name of a member
     * @return the signature, without the type that declares it
     */
    public static String signatureOf(String fqn) {
        if (fqn == null) {
            return "";
        }
        int paren = fqn.indexOf('(');
        String head = paren < 0 ? fqn : fqn.substring(0, paren);
        int dot = head.lastIndexOf('.');
        int colon = head.lastIndexOf("::");
        int cut = Math.max(dot, colon);
        String name = cut < 0 ? head : head.substring(colon > dot ? cut + 2 : cut + 1);
        return paren < 0 ? name : name + fqn.substring(paren);
    }

    /**
     * The name of the member that a qualified name points at.
     *
     * <p>It is the name without the parameter count, so that a member can be
     * recognised in a call target, where only the name is known.
     *
     * @param fqn the qualified name of a member
     * @return the name of the member
     */
    public static String memberNameOf(String fqn) {
        if (fqn == null) {
            return "";
        }
        int paren = fqn.indexOf('(');
        String head = paren < 0 ? fqn : fqn.substring(0, paren);
        int dot = head.lastIndexOf('.');
        int colon = head.lastIndexOf("::");
        int cut = Math.max(dot, colon);
        return cut < 0 ? head : head.substring(colon > dot ? cut + 2 : cut + 1);
    }

    public boolean isCohesionCandidate() { return !isStatic && !isConstructor; }

    @Override
    public String toString() { return "method " + fqn; }
}
