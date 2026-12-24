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

import io.github.maijunsec.archanalyzer.core.frontend.CommentStyle;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * The complete intermediate model for one analyzed system.
 *
 * <p>This is the single artifact every downstream layer consumes: the metric engine
 * computes from it, the detection engine rules over it, the quality model aggregates
 * over it, and the report writers serialize it. Nothing below this class ever
 * re-reads source code.
 */
public final class SystemModel {

    private final String name;
    private final List<TypeNode> types = new ArrayList<>();

    /**
     * The language the model was read from, when it is known.
     *
     * <p>It is part of the model because the model is written to a file that
     * other programs read, and a file that says nothing about its language
     * cannot be analyzed again: the rules of a criterion depend on it.
     */
    private String language;

    /** The comment syntax of the language the model was read from. */
    private CommentStyle commentStyle = CommentStyle.C_LIKE;

    /**
     * The languages the model holds, when it holds more than one.
     *
     * <p>A model that is the merge of several languages gives every language
     * a namespace of its own, and the namespace is the id of the language.
     * The list is what tells the entity of the merged model from the entity
     * of the language that wrote it.
     */
    private final List<String> languages = new ArrayList<>();
    private final List<PackageNode> packages = new ArrayList<>();
    private final List<Relation> relations = new ArrayList<>();

    private final Map<String, TypeNode> typesByFqn = new LinkedHashMap<>();
    private final Map<String, PackageNode> packagesByFqn = new LinkedHashMap<>();
    private final Map<String, Set<TypeNode>> typesBySimpleName = new LinkedHashMap<>();

    /** Counts used to report how complete the model is. */
    private int unresolvedReferences;
    private int totalReferences;

    /** The counts per kind of reference, so that every kind can be told apart. */
    private final Map<ReferenceKind, ReferenceCounts> referenceCounts =
            new EnumMap<>(ReferenceKind.class);

    /** The references that were looked for and not found, up to a limit. */
    private final List<UnresolvedReference> unresolvedSamples = new ArrayList<>();

    /** How many unresolved references did not fit into the list. */
    private int unresolvedSampleOverflow;

    /** How many unresolved references are kept. A list of all of them would be
     *  as big as the project on a codebase that does not resolve, and the
     *  figure of how many there are is in the counts anyway. */
    public static final int MAX_UNRESOLVED_SAMPLES = 500;

    public SystemModel(String name) {
        this.name = name;
    }

    /** A model that knows the language it was read from. */
    public SystemModel(String name, String language, CommentStyle commentStyle) {
        this.name = name;
        this.language = language;
        if (commentStyle != null) {
            this.commentStyle = commentStyle;
        }
    }

    public String name() { return name; }

    /** The language the model was read from, null when it is not known. */
    public String language() { return language; }

    /** The comment syntax of the language the model was read from. */
    public CommentStyle commentStyle() { return commentStyle; }

    /**
     * Records the language the model was read from.
     *
     * <p>A frontend knows the language it read, and a model that was read
     * from its language-neutral form knows it as well. The model keeps it so
     * that writing the model out again does not lose it.
     *
     * @param language      the language id
     * @param commentStyle  the comment syntax of that language
     */
    public void setLanguage(String language, CommentStyle commentStyle) {
        if (language != null && !language.isBlank()) {
            this.language = language;
        }
        if (commentStyle != null) {
            this.commentStyle = commentStyle;
        }
    }

    /**
     * The languages the model holds.
     *
     * <p>The list is empty when the model holds a single language, because a
     * single language needs no namespace of its own.
     *
     * @return the ids of the languages
     */
    public List<String> languages() {
        return List.copyOf(languages);
    }

    /**
     * Declares the languages the model holds.
     *
     * @param ids the ids of the languages, one namespace each
     */
    public void setLanguages(List<String> ids) {
        languages.clear();
        if (ids == null) {
            return;
        }
        for (String id : ids) {
            if (id != null && !id.isBlank() && !languages.contains(id)) {
                languages.add(id);
            }
        }
    }

    /**
     * The language an entity belongs to.
     *
     * <p>A model that holds one language says so for every entity of it. A
     * model that holds several gives every language a namespace of its own,
     * and the namespace of an entity is the one its name starts with.
     *
     * @param entity the entity
     * @return the id of the language, null when it is not known
     */
    public String languageOf(ModelEntity entity) {
        if (entity == null) {
            return null;
        }
        List<String> namespaces = namespaces();
        if (namespaces.isEmpty()) {
            return language;
        }
        String fqn = entity.fqn();
        String found = null;
        for (String id : namespaces) {
            if (fqn.startsWith(id + ".")
                    && (found == null || id.length() > found.length())) {
                found = id;
            }
        }
        return found;
    }

    /**
     * The namespaces of the languages the model holds.
     *
     * <p>A model that was merged holds them in its own list. A model that was
     * merged, written out and read back keeps the languages in its name, so
     * the namespaces are the names in it.
     *
     * @return the namespaces, empty when the model holds one language
     */
    private List<String> namespaces() {
        if (!languages.isEmpty()) {
            return languages;
        }
        if (language == null || !language.contains("+")) {
            return List.of();
        }
        List<String> parts = new ArrayList<>();
        for (String part : language.split("\\+")) {
            String trimmed = part.trim();
            if (!trimmed.isEmpty() && !parts.contains(trimmed)) {
                parts.add(trimmed);
            }
        }
        return parts;
    }

    // ---- registration -------------------------------------------------------

    public void addPackage(PackageNode pkg) {
        packages.add(pkg);
        packagesByFqn.put(pkg.fqn(), pkg);
    }

    public void addType(TypeNode type) {
        types.add(type);
        typesByFqn.put(type.fqn(), type);
        typesBySimpleName.computeIfAbsent(type.simpleName(), k -> new LinkedHashSet<>()).add(type);
    }

    /**
     * Adds a relation, unless the same one is already there.
     *
     * <p>The same relation is found more than once when the entities it joins
     * are seen by several translation units, and a relation that is counted
     * twice would inflate the measures that count edges.
     */
    public void addRelation(Relation relation) {
        for (Relation existing : relations) {
            if (existing.kind() == relation.kind()
                    && existing.source() == relation.source()
                    && existing.target() == relation.target()) {
                return;
            }
        }
        relations.add(relation);
    }

    /**
     * Declares that the frontend looks for one kind of reference.
     *
     * <p>A kind that is declared and that the project holds no reference of
     * is not a gap: the frontend looked and found nothing. A kind that is
     * not declared was never looked for, so nothing is known about how well
     * it would have been resolved. The audit tells the two apart.
     *
     * @param kind the kind of reference the frontend looks for
     */
    public void declareReferenceKind(ReferenceKind kind) {
        if (kind == null) {
            return;
        }
        referenceCounts.putIfAbsent(kind, new ReferenceCounts(kind, 0, 0, 0));
    }

    /**
     * Declares that the frontend looks for every kind of reference.
     *
     * <p>The five kinds are the type reference, the attribute access, the
     * method call, the inheritance and the access to a global variable.
     */
    public void declareAllReferenceKinds() {
        for (ReferenceKind kind : ReferenceKind.values()) {
            declareReferenceKind(kind);
        }
    }

    /**
     * Declares that the frontend looks for the four kinds of reference that
     * every frontend looks for, and not for the accesses to global data.
     *
     * <p>Java is the frontend that needs this one: the language has no global
     * variable, so there is nothing to look for. A frontend that says it looks
     * for the accesses to global data when it does not would make the accuracy
     * audit believe that the measures of the family GAGD are measured.
     */
    public void declareStandardReferenceKinds() {
        declareReferenceKind(ReferenceKind.TYPE);
        declareReferenceKind(ReferenceKind.FIELD);
        declareReferenceKind(ReferenceKind.CALL);
        declareReferenceKind(ReferenceKind.INHERIT);
    }

    /**
     * Whether the frontend looks for this kind of reference.
     *
     * @param kind the kind of reference
     * @return true when the kind was declared or counted
     */
    public boolean countsReferenceKind(ReferenceKind kind) {
        return kind != null && referenceCounts.containsKey(kind);
    }

    /**
     * Counts one reference that was looked for.
     *
     * <p>The kind of the reference is kept, because the four kinds are
     * resolved in different ways and fail in different ways. A completeness
     * figure that mixes them says nothing about where the analysis went
     * wrong.
     *
     * @param kind     the kind of the reference
     * @param resolved whether the reference was found
     */
    public void countReference(ReferenceKind kind, boolean resolved) {
        totalReferences++;
        if (!resolved) {
            unresolvedReferences++;
        }
        ReferenceCounts current = referenceCounts.get(kind);
        int total = current == null ? 0 : current.total();
        int found = current == null ? 0 : current.resolved();
        int missed = current == null ? 0 : current.unresolved();
        if (resolved) {
            found++;
        } else {
            missed++;
        }
        referenceCounts.put(kind, new ReferenceCounts(kind, total + 1, found, missed));
    }

    /**
     * Keeps one unresolved reference without counting it again.
     *
     * <p>A model that was read from its language-neutral form already carries
     * the counts; the list of the references that were not found is read
     * with them and must not be counted a second time.
     *
     * @param sample the reference that was not found
     */
    public void addUnresolvedSample(UnresolvedReference sample) {
        if (sample == null) {
            return;
        }
        if (unresolvedSamples.size() < MAX_UNRESOLVED_SAMPLES) {
            unresolvedSamples.add(sample);
        } else {
            unresolvedSampleOverflow++;
        }
    }

    /**
     * Counts one reference that was looked for and not found, and keeps where
     * it stands so that the list of them can be looked at.
     *
     * <p>The wording of the gap is not written by the frontend: it follows
     * from the kind of the reference, so that the list of the gaps reads the
     * same in every language. See {@link GapReason}.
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
        countReference(kind, false);
        addUnresolvedSample(new UnresolvedReference(kind, file, line, symbol,
                GapReason.of(kind).text()));
    }

    /**
     * Sets the counts of the references that were looked for.
     *
     * <p>A model that was read from its language-neutral form carries the
     * counts of the frontend that built it: the frontend is the only layer
     * that knows how many references it looked for.
     *
     * @param total     the number of references that were looked for
     * @param unresolved the number of them that were not found
     */
    public void setReferenceCounts(int total, int unresolved) {
        this.totalReferences = Math.max(total, 0);
        this.unresolvedReferences = Math.max(unresolved, 0);
    }

    /**
     * Sets the counts of the references of every kind.
     *
     * <p>A model that was read from its language-neutral form carries the
     * counts of the frontend that built it: the frontend is the only layer
     * that knows how many references it looked for.
     *
     * @param counts the counts per kind
     */
    public void setReferenceCounts(Map<ReferenceKind, ReferenceCounts> counts) {
        referenceCounts.clear();
        if (counts == null) {
            return;
        }
        int total = 0;
        int missed = 0;
        for (ReferenceCounts entry : counts.values()) {
            referenceCounts.put(entry.kind(), entry);
            total += entry.total();
            missed += entry.unresolved();
        }
        this.totalReferences = total;
        this.unresolvedReferences = missed;
    }

    // ---- lookup -------------------------------------------------------------

    public Optional<TypeNode> typeByFqn(String fqn) {
        return Optional.ofNullable(typesByFqn.get(fqn));
    }

    public Optional<PackageNode> packageByFqn(String fqn) {
        return Optional.ofNullable(packagesByFqn.get(fqn));
    }

    /** All types sharing a simple name; ambiguous when more than one is returned. */
    public Set<TypeNode> typesBySimpleName(String simpleName) {
        Set<TypeNode> found = typesBySimpleName.get(simpleName);
        return found == null ? Set.of() : Collections.unmodifiableSet(found);
    }

    public List<TypeNode> types() { return types; }

    public List<PackageNode> packages() { return packages; }

    public List<Relation> relations() { return relations; }

    /**
     * Every entity of the model.
     *
     * <p>The types with their members and their fields, and the packages
     * with theirs. The report, the insight query and the change impact all
     * walk the model the same way, and they walk it here.
     *
     * @return every entity the model holds
     */
    public List<ModelEntity> entities() {
        List<ModelEntity> out = new ArrayList<>();
        for (TypeNode type : types) {
            out.add(type);
            out.addAll(type.members());
            out.addAll(type.fields());
        }
        for (PackageNode pkg : packages) {
            out.add(pkg);
            out.addAll(pkg.members());
            out.addAll(pkg.fields());
        }
        return out;
    }

    /** All relations of one kind whose source is the given entity. */
    public List<Relation> outgoingFrom(ModelEntity entity, RelationKind kind) {
        List<Relation> out = new ArrayList<>();
        for (Relation r : relations) {
            if (r.kind() == kind && r.source() == entity) {
                out.add(r);
            }
        }
        return out;
    }

    /** Total number of type references attempted during parsing. */
    public int totalReferences() { return totalReferences; }

    /** Number of type references that could not be resolved. */
    public int unresolvedReferences() { return unresolvedReferences; }

    /** The counts of every kind of reference. */
    public Map<ReferenceKind, ReferenceCounts> referenceCounts() {
        return Collections.unmodifiableMap(referenceCounts);
    }

    /** The counts of one kind of reference, never null. */
    public ReferenceCounts referenceCounts(ReferenceKind kind) {
        ReferenceCounts counts = referenceCounts.get(kind);
        return counts == null ? new ReferenceCounts(kind, 0, 0, 0) : counts;
    }

    /** The references that were looked for and not found. */
    public List<UnresolvedReference> unresolvedSamples() {
        return List.copyOf(unresolvedSamples);
    }

    /** How many unresolved references did not fit into the list. */
    public int unresolvedSampleOverflow() { return unresolvedSampleOverflow; }

    /**
     * How many of the references of one kind were resolved.
     *
     * @param kind the kind of the reference
     * @return the share of them that were found, 1.0 when there were none
     */
    public double resolutionRatio(ReferenceKind kind) {
        return referenceCounts(kind).ratio();
    }

    /**
     * How many references of one kind were looked for, and how many of them
     * were found.
     *
     * @param kind the kind of the reference
     */
    public record ReferenceCounts(ReferenceKind kind,
                                  int total,
                                  int resolved,
                                  int unresolved) {
        /** The share of the references that were found. */
        public double ratio() {
            return total == 0 ? 1.0 : (double) resolved / total;
        }
    }

    /**
     * Derives the dependencies between the packages from the relations.
     *
     * <p>A package depends on another one as soon as anything of it reaches
     * into the other: a call, a type named in a signature, an inheritance or
     * a field that is read. Deriving the edges from the relations instead of
     * counting only the calls is what keeps the package metrics honest, and
     * it keeps the architecture analysis and the coupling metrics working on
     * the same edges.
     */
    public void derivePackageDependencies() {
        for (Relation relation : relations) {
            PackageNode from = relation.source().owningPackage();
            PackageNode to = relation.target().owningPackage();
            if (from == null || to == null || from == to) {
                continue;
            }
            from.addOutgoing(to.fqn(), relation.source().fqn());
            to.addIncoming(from.fqn());
        }
    }

    /**
     * Share of type references resolved to a known type. A low value means the
     * conclusions rest on an incomplete model, and the report must say so.
     */
    public double resolutionRatio() {
        return totalReferences == 0
                ? 1.0
                : (double) (totalReferences - unresolvedReferences) / totalReferences;
    }
}
