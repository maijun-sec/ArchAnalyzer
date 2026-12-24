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

package io.github.maijunsec.archanalyzer.core.metrics;

import io.github.maijunsec.archanalyzer.core.model.BehaviouralNode;
import io.github.maijunsec.archanalyzer.core.model.ModelEntity;
import io.github.maijunsec.archanalyzer.core.model.PackageNode;
import io.github.maijunsec.archanalyzer.core.model.Relation;
import io.github.maijunsec.archanalyzer.core.model.StructuralNode;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeKind;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Shared, cached evaluation context for the metric engine.
 *
 * <p>The context owns the indexes that every metric would otherwise rebuild:
 * transitive supertypes, subtypes, per-type member lists and per-package type
 * lists. Computing those once turns an O(n^2) metric suite into something usable
 * on a large codebase.
 */
public final class MetricContext {

    private final SystemModel model;
    private final Map<ModelEntity, Map<String, Number>> cache = new IdentityHashMap<>();

    private final Map<TypeNode, List<TypeNode>> allSuperTypes = new IdentityHashMap<>();
    private final Map<TypeNode, List<TypeNode>> allSubTypes = new IdentityHashMap<>();
    // The ancestors and the descendants of the inheritance family. An
    // interface is a promise and not an ancestor, so the tree of the classes
    // and the tree of the contracts are two trees.
    private final Map<TypeNode, List<TypeNode>> hierarchyAncestors = new IdentityHashMap<>();
    private final Map<TypeNode, List<TypeNode>> hierarchySubTypes = new IdentityHashMap<>();
    private final Map<TypeNode, List<TypeNode>> hierarchyDescendants = new IdentityHashMap<>();
    private final Map<TypeNode, List<BehaviouralNode>> instanceMethods = new IdentityHashMap<>();
    private final Map<TypeNode, List<StructuralNode>> allFields = new IdentityHashMap<>();
    private final Map<TypeNode, Set<StructuralNode>> inheritedFields = new IdentityHashMap<>();
    private final Map<PackageNode, List<TypeNode>> typesInPackage = new IdentityHashMap<>();
    private final Map<PackageNode, List<BehaviouralNode>> freeFunctions = new IdentityHashMap<>();
    private final Map<PackageNode, List<StructuralNode>> globalVariables = new IdentityHashMap<>();
    /** Every behavioural entity of the system, members and free functions alike. */
    private List<BehaviouralNode> allMembers;
    /** The type that declares each member, keyed by the qualified name of the member. */
    private final Map<String, TypeNode> ownerByMemberFqn = new LinkedHashMap<>();

    /** How often each line signature occurs in the system. */
    private Map<String, Integer> lineSignatureCounts;
    /** The members that call each member, keyed by the qualified name of the member that is called. */
    private Map<String, Set<String>> callersByCallee;
    /** The parameter types that travel together. */
    private Set<String> parameterClumps;

    // ---- the relations of the model ---------------------------------------

    /** The edges that start at an entity. */
    private final Map<ModelEntity, List<Relation>> outgoingRelations = new IdentityHashMap<>();
    /** The edges that end at an entity. */
    private final Map<ModelEntity, List<Relation>> incomingRelations = new IdentityHashMap<>();
    /** The types that access each attribute, keyed by "provider#attribute". */
    private final Map<String, Set<String>> attributeOwners = new LinkedHashMap<>();
    /** The lines of each member that belong to a block duplicated in another type. */
    private Map<String, Set<Integer>> duplicatedPositions;
    /** The lines of each member that belong to a block duplicated inside its own type. */
    private Map<String, Set<Integer>> duplicatedLocalPositions;
    /** The lines of each member that belong to a block duplicated in a sibling type. */
    private Map<String, Set<Integer>> duplicatedSiblingPositions;
    /** The lines of each member that belong to a block written twice in the system. */
    private Map<String, Set<Integer>> duplicatedSystemPositions;
    /** The lines of each member that belong to a block written in another package. */
    private Map<String, Set<Integer>> duplicatedPackagePositions;
    /** The code of each package: the members of its types and its free functions. */
    private Map<String, List<BehaviouralNode>> membersByPackageFqn;
    /** The groups of parameters that travel together. */
    private List<Set<String>> parameterClumpGroups;

    /** The number of consecutive lines that make a block of duplicated code. */
    private static final int DUPLICATION_BLOCK = 5;

    public MetricContext(SystemModel model) {
        this.model = model;
        buildIndexes();
    }

    public SystemModel model() { return model; }

    private void buildIndexes() {
        for (TypeNode type : model.types()) {
            typesInPackage.computeIfAbsent(type.owningPackage(), k -> new ArrayList<>()).add(type);
        }
        for (PackageNode pkg : model.packages()) {
            for (BehaviouralNode member : pkg.members()) {
                freeFunctions.computeIfAbsent(pkg, k -> new ArrayList<>()).add(member);
            }
            for (StructuralNode field : pkg.fields()) {
                globalVariables.computeIfAbsent(pkg, k -> new ArrayList<>()).add(field);
            }
        }
        for (Relation relation : model.relations()) {
            outgoingRelations.computeIfAbsent(relation.source(), k -> new ArrayList<>()).add(relation);
            incomingRelations.computeIfAbsent(relation.target(), k -> new ArrayList<>()).add(relation);
        }
        for (TypeNode type : model.types()) {
            for (BehaviouralNode member : type.members()) {
                for (String attribute : member.accessesOwnData()) {
                    attributeOwners.computeIfAbsent(attribute, k -> new LinkedHashSet<>())
                            .add(type.fqn());
                }
                for (String attribute : member.accessesForeignData()) {
                    attributeOwners.computeIfAbsent(attribute, k -> new LinkedHashSet<>())
                            .add(type.fqn());
                }
            }
        }
        for (TypeNode type : model.types()) {
            collectSuperTypes(type, allSuperTypes.computeIfAbsent(type, k -> new ArrayList<>()),
                    new LinkedHashSet<>());
        }
        for (TypeNode type : model.types()) {
            for (TypeNode superType : type.superTypes()) {
                allSubTypes.computeIfAbsent(superType, k -> new ArrayList<>()).add(type);
            }
        }
        for (TypeNode type : model.types()) {
            collectAncestors(type, hierarchyAncestors.computeIfAbsent(type, k -> new ArrayList<>()),
                    new LinkedHashSet<>());
        }
        for (TypeNode type : model.types()) {
            for (TypeNode superType : type.superTypes()) {
                if (isHierarchyEdge(type, superType)) {
                    hierarchySubTypes.computeIfAbsent(superType, k -> new ArrayList<>()).add(type);
                }
            }
        }
        for (TypeNode type : model.types()) {
            collectDescendants(type, hierarchyDescendants.computeIfAbsent(type, k -> new ArrayList<>()),
                    new LinkedHashSet<>());
        }
        for (TypeNode type : model.types()) {
            List<BehaviouralNode> cohesion = new ArrayList<>();
            for (BehaviouralNode member : type.members()) {
                if (member.isCohesionCandidate()) {
                    cohesion.add(member);
                }
            }
            instanceMethods.put(type, cohesion);
            List<StructuralNode> fields = new ArrayList<>(type.fields());
            inheritedFields.put(type, new LinkedHashSet<>());
            allFields.put(type, fields);
            for (BehaviouralNode member : type.members()) {
                ownerByMemberFqn.put(member.fqn(), type);
            }
        }
        for (TypeNode type : model.types()) {
            Set<StructuralNode> inherited = new LinkedHashSet<>();
            for (TypeNode superType : hierarchyAncestors.getOrDefault(type, List.of())) {
                inherited.addAll(superType.fields());
            }
            inheritedFields.put(type, inherited);
        }
    }

    private void collectSuperTypes(TypeNode type, List<TypeNode> out, Set<TypeNode> seen) {
        for (TypeNode superType : type.superTypes()) {
            if (seen.add(superType)) {
                out.add(superType);
                collectSuperTypes(superType, out, seen);
            }
        }
    }

    /** The descendants of the type in the sense of the inheritance family, transitive. */
    private void collectDescendants(TypeNode type, List<TypeNode> out, Set<TypeNode> seen) {
        for (TypeNode subType : hierarchySubTypes(type)) {
            if (seen.add(subType)) {
                out.add(subType);
                collectDescendants(subType, out, seen);
            }
        }
    }

    /** The ancestors of the type in the sense of the inheritance family. */
    private void collectAncestors(TypeNode type, List<TypeNode> out, Set<TypeNode> seen) {
        for (TypeNode superType : hierarchySuperTypes(type)) {
            if (seen.add(superType)) {
                out.add(superType);
                collectAncestors(superType, out, seen);
            }
        }
    }

    /**
     * Whether the type carries a promise and not an implementation.
     *
     * <p>An interface (and an annotation, which is an interface of the
     * language of Java) states what a type has to do and not what it has.
     */
    private static boolean isContract(TypeNode type) {
        return type.kind() == TypeKind.INTERFACE || type.kind() == TypeKind.ANNOTATION;
    }

    /**
     * Whether the edge between the two types is a hierarchy edge.
     *
     * <p>An edge between a class and an interface is the keeping of a
     * promise and not an inheritance: the class has to provide the
     * operations of the interface, but it inherits nothing from it. Every
     * other edge is a hierarchy edge - between two classes, or between two
     * contracts.
     */
    private static boolean isHierarchyEdge(TypeNode subType, TypeNode superType) {
        return isContract(subType) == isContract(superType);
    }

    // ---- indexes ------------------------------------------------------------

    /** All supertypes, transitive, nearest first. */
    public List<TypeNode> allSuperTypes(TypeNode type) {
        return allSuperTypes.getOrDefault(type, List.of());
    }

    /** The direct subtypes of the type. */
    public List<TypeNode> allSubTypes(TypeNode type) {
        return allSubTypes.getOrDefault(type, List.of());
    }

    /**
     * The ancestors of the type in the sense of the inheritance family.
     *
     * <p>An interface is a promise and not an ancestor: a type that keeps to
     * it inherits nothing from it. The tree of the classes and the tree of
     * the contracts are two trees, and this is the one the type belongs to.
     */
    public List<TypeNode> hierarchyAncestors(TypeNode type) {
        return hierarchyAncestors.getOrDefault(type, List.of());
    }

    /** The direct descendants of the type in the sense of the inheritance family. */
    public List<TypeNode> hierarchySubTypes(TypeNode type) {
        return hierarchySubTypes.getOrDefault(type, List.of());
    }

    /**
     * The descendants of the type in the sense of the inheritance family.
     *
     * <p>They are transitive: a descendant is a descendant whether it stands
     * near the type or far down the tree.
     */
    public List<TypeNode> hierarchyDescendants(TypeNode type) {
        return hierarchyDescendants.getOrDefault(type, List.of());
    }

    /**
     * The supertypes of the type in the sense of the inheritance family.
     *
     * <p>They are the supertypes the type inherits from: an interface is
     * left out, because a type that keeps to a promise inherits nothing
     * from it.
     */
    public List<TypeNode> hierarchySuperTypes(TypeNode type) {
        List<TypeNode> found = new ArrayList<>();
        for (TypeNode superType : type.superTypes()) {
            if (isHierarchyEdge(type, superType)) {
                found.add(superType);
            }
        }
        return found;
    }

    /** Instance methods eligible for cohesion analysis. */
    public List<BehaviouralNode> instanceMethods(TypeNode type) {
        return instanceMethods.getOrDefault(type, List.of());
    }

    /** Fields declared directly by the type. */
    public List<StructuralNode> declaredFields(TypeNode type) {
        return type.fields();
    }

    /** Fields inherited from supertypes. */
    public Set<StructuralNode> inheritedFields(TypeNode type) {
        return inheritedFields.getOrDefault(type, Set.of());
    }

    /** Every field visible on the type, declared or inherited. */
    public List<StructuralNode> allFields(TypeNode type) {
        List<StructuralNode> out = new ArrayList<>(type.fields());
        out.addAll(inheritedFields(type));
        return out;
    }

    /** Types declared directly in a package. */
    public List<TypeNode> typesInPackage(PackageNode pkg) {
        return typesInPackage.getOrDefault(pkg, List.of());
    }

    /** The free functions of a package, the ones that belong to no type. */
    public List<BehaviouralNode> freeFunctionsInPackage(PackageNode pkg) {
        return freeFunctions.getOrDefault(pkg, List.of());
    }

    /** The global variables of a package, the ones that belong to no type. */
    public List<StructuralNode> globalVariablesInPackage(PackageNode pkg) {
        return globalVariables.getOrDefault(pkg, List.of());
    }

    /**
     * The edges that start at an entity.
     *
     * <p>The metric engine reads the relations of the model, not only the
     * sets that the members carry: the edges tell which type is named in a
     * signature, which type is inherited from and which data is read, and
     * those three kinds of coupling are the ones that the coupling metrics
     * are computed from.
     */
    public List<Relation> outgoingRelations(ModelEntity entity) {
        return outgoingRelations.getOrDefault(entity, List.of());
    }

    /** The edges that end at an entity. */
    public List<Relation> incomingRelations(ModelEntity entity) {
        return incomingRelations.getOrDefault(entity, List.of());
    }

    /**
     * The types whose members access each attribute.
     *
     * @return the owning types, keyed by "providerType#attribute"
     */
    public Map<String, Set<String>> attributeOwners() {
        return attributeOwners;
    }

    /**
     * The number of lines of a type that belong to a block of code that is
     * written more than once.
     *
     * <p>The judgement is made on blocks of consecutive lines, not on single
     * lines: a line that says "}" or "else {" is written everywhere, and
     * counting it as duplication says nothing about the design. A block of
     * five normalized lines that appears in two members is duplicated code,
     * and every line of it counts.
     */
    public int duplicatedLinesOf(TypeNode type) {
        if (duplicatedPositions == null) {
            buildDuplicationIndex();
        }
        return coveredLines(duplicatedPositions, type);
    }

    /**
     * The number of lines of a type that are copied inside the type itself.
     *
     * <p>The duplicated code criterion of Lanza and Marinescu counts the code
     * that two classes share. A copy inside one class is the same smell, and
     * it is counted apart so that the two cases can be told in a report.
     */
    public int duplicatedLinesLocalOf(TypeNode type) {
        if (duplicatedPositions == null) {
            buildDuplicationIndex();
        }
        return coveredLines(duplicatedLocalPositions, type);
    }

    /**
     * The number of lines of a type that are copied in one of its siblings.
     *
     * <p>Two types are siblings when they have a parent in common. The code
     * that two siblings write twice is the duplication of the inFusion help
     * documentation calls sibling duplication: the part that belongs in the
     * parent, written twice below it. It is counted apart from the other two
     * kinds of duplication, so that a report can tell which one it found.
     */
    public int duplicatedLinesSiblingOf(TypeNode type) {
        if (duplicatedSiblingPositions == null) {
            buildDuplicationIndex();
        }
        return coveredLines(duplicatedSiblingPositions, type);
    }

    /**
     * The number of lines of the whole system that belong to a duplicated block.
     *
     * <p>The free functions of the packages are part of the code of the
     * system, so the block they write twice counts as well. The owner of a
     * free function is its package, and a block that is written in two
     * packages is a copy between them, the way a block that is written in
     * two types is a copy between the types.
     */
    public int duplicatedLinesInSystem() {
        if (duplicatedSystemPositions == null) {
            buildSystemDuplicationIndex();
        }
        int total = 0;
        for (Set<Integer> covered : duplicatedSystemPositions.values()) {
            total += covered.size();
        }
        return total;
    }

    /** The number of lines of the whole system that are copied inside a type. */
    public int duplicatedLinesLocalInSystem() {
        if (duplicatedPositions == null) {
            buildDuplicationIndex();
        }
        int total = 0;
        for (Set<Integer> covered : duplicatedLocalPositions.values()) {
            total += covered.size();
        }
        return total;
    }

    /**
     * The number of lines of a package that are copied in another package.
     *
     * <p>The significant external duplication of the inFusion help documentation is
     * the code that two packages write twice: a fragment that belongs to one of
     * them and is written in both. The measure has the scope of the package, so
     * that a report can name the two packages that copy each other and not only
     * the types that hold the copy.
     *
     * <p>The reading of "external" is defined by this tool: the block has to be
     * written in two different packages. A copy inside one package is the
     * duplication of the types of that package and is counted there.
     */
    public int duplicatedLinesPackageOf(PackageNode pkg) {
        if (duplicatedPackagePositions == null) {
            buildPackageDuplicationIndex();
        }
        int total = 0;
        for (BehaviouralNode member : membersByPackageFqn.getOrDefault(pkg.fqn(), List.of())) {
            Set<Integer> covered = duplicatedPackagePositions.get(member.fqn());
            if (covered != null) {
                total += covered.size();
            }
        }
        return total;
    }

    /** The lines of the members of a type that an index marks as duplicated. */
    private int coveredLines(Map<String, Set<Integer>> index, TypeNode type) {
        int total = 0;
        for (BehaviouralNode member : type.members()) {
            Set<Integer> covered = index.get(member.fqn());
            if (covered != null) {
                total += covered.size();
            }
        }
        return total;
    }

    /**
     * Finds the blocks of code that are written more than once.
     *
     * <p>A block is a run of five consecutive lines whose normalized shapes
     * are the same. Two members that hold the same block are a copy and
     * paste, whether they are in the same class or in two of them.
     */
    private void buildDuplicationIndex() {
        int block = DUPLICATION_BLOCK;
        Map<String, Set<String>> membersByBlock = new LinkedHashMap<>();
        Map<String, Set<String>> typesByBlock = new LinkedHashMap<>();
        for (TypeNode type : model.types()) {
            for (BehaviouralNode member : type.members()) {
                List<String> hashes = member.sourceLineHashes();
                for (int i = 0; i + block <= hashes.size(); i++) {
                    String key = String.join("\n", hashes.subList(i, i + block));
                    membersByBlock.computeIfAbsent(key, k -> new LinkedHashSet<>())
                            .add(member.fqn());
                    typesByBlock.computeIfAbsent(key, k -> new LinkedHashSet<>())
                            .add(type.fqn());
                }
            }
        }
        duplicatedPositions = new LinkedHashMap<>();
        duplicatedLocalPositions = new LinkedHashMap<>();
        duplicatedSiblingPositions = new LinkedHashMap<>();
        Map<String, Set<String>> siblingsByType = siblingsByType();
        for (TypeNode type : model.types()) {
            Set<String> siblings = siblingsByType.getOrDefault(type.fqn(), Set.of());
            for (BehaviouralNode member : type.members()) {
                List<String> hashes = member.sourceLineHashes();
                Set<Integer> covered = new LinkedHashSet<>();
                Set<Integer> coveredLocal = new LinkedHashSet<>();
                Set<Integer> coveredSibling = new LinkedHashSet<>();
                for (int i = 0; i + block <= hashes.size(); i++) {
                    String key = String.join("\n", hashes.subList(i, i + block));
                    Set<String> holders = membersByBlock.get(key);
                    Set<String> owners = typesByBlock.get(key);
                    // The same block in two types is the duplicated code of the
                    // criterion of Lanza and Marinescu. The same block in two
                    // members of one type is a copy inside a single class.
                    boolean crossType = owners != null && owners.size() > 1;
                    boolean insideType = owners != null && owners.size() == 1
                            && holders != null && holders.size() > 1;
                    // The third kind of duplication: the block is written twice
                    // and one of the two is a sibling of this type, so the code
                    // that belongs in the parent is written below it twice.
                    boolean siblingType = owners != null && !siblings.isEmpty()
                            && owners.stream().anyMatch(owner ->
                                    !owner.equals(type.fqn()) && siblings.contains(owner));
                    for (int line = i; line < i + block; line++) {
                        if (crossType) {
                            covered.add(line);
                        }
                        if (insideType) {
                            coveredLocal.add(line);
                        }
                        if (siblingType) {
                            coveredSibling.add(line);
                        }
                    }
                }
                if (!covered.isEmpty()) {
                    duplicatedPositions.put(member.fqn(), covered);
                }
                if (!coveredLocal.isEmpty()) {
                    duplicatedLocalPositions.put(member.fqn(), coveredLocal);
                }
                if (!coveredSibling.isEmpty()) {
                    duplicatedSiblingPositions.put(member.fqn(), coveredSibling);
                }
            }
        }
    }

    /**
     * Finds the blocks of the system that are written in two owners.
     *
     * <p>The index of the system is not the index of the types: a free
     * function belongs to a package and to no type, and the code it writes
     * twice is a part of the code of the system. The owner of a free function
     * is its package, so a block that is written in two packages counts as
     * well as a block that is written in two types.
     *
     * <p>The block that is written twice inside one owner is the copy of a
     * single type or of a single package, and it is left to the type level
     * measures, the same way the copy inside one type is left to them.
     */
    private void buildSystemDuplicationIndex() {
        int block = DUPLICATION_BLOCK;
        Map<String, Set<String>> ownersByBlock = new LinkedHashMap<>();
        Map<String, List<BehaviouralNode>> membersByOwner = new LinkedHashMap<>();
        for (TypeNode type : model.types()) {
            membersByOwner.computeIfAbsent("type " + type.fqn(), k -> new ArrayList<>())
                    .addAll(type.members());
        }
        for (PackageNode pkg : model.packages()) {
            membersByOwner.computeIfAbsent("package " + pkg.fqn(), k -> new ArrayList<>())
                    .addAll(pkg.members());
        }
        for (Map.Entry<String, List<BehaviouralNode>> entry : membersByOwner.entrySet()) {
            String owner = entry.getKey();
            for (BehaviouralNode member : entry.getValue()) {
                List<String> hashes = member.sourceLineHashes();
                for (int i = 0; i + block <= hashes.size(); i++) {
                    String key = String.join("\n", hashes.subList(i, i + block));
                    ownersByBlock.computeIfAbsent(key, k -> new LinkedHashSet<>()).add(owner);
                }
            }
        }
        duplicatedSystemPositions = new LinkedHashMap<>();
        for (List<BehaviouralNode> members : membersByOwner.values()) {
            for (BehaviouralNode member : members) {
                List<String> hashes = member.sourceLineHashes();
                Set<Integer> covered = new LinkedHashSet<>();
                for (int i = 0; i + block <= hashes.size(); i++) {
                    String key = String.join("\n", hashes.subList(i, i + block));
                    Set<String> owners = ownersByBlock.get(key);
                    if (owners == null || owners.size() < 2) {
                        continue;
                    }
                    for (int line = i; line < i + block; line++) {
                        covered.add(line);
                    }
                }
                if (!covered.isEmpty()) {
                    duplicatedSystemPositions.put(member.fqn(), covered);
                }
            }
        }
    }

    /**
     * Finds the blocks of code that are written in two packages.
     *
     * <p>The index of the packages is not the index of the types: the code of a
     * package is the code of the types it declares and the code of its free
     * functions. A block that two packages write is a copy between them, and
     * every line of it counts for the package that holds it.
     */
    private void buildPackageDuplicationIndex() {
        int block = DUPLICATION_BLOCK;
        Map<String, Set<String>> packagesByBlock = new LinkedHashMap<>();
        membersByPackageFqn = new LinkedHashMap<>();
        for (TypeNode type : model.types()) {
            PackageNode pkg = type.owningPackage();
            if (pkg == null) {
                continue;
            }
            membersByPackageFqn.computeIfAbsent(pkg.fqn(), k -> new ArrayList<>())
                    .addAll(type.members());
        }
        for (PackageNode pkg : model.packages()) {
            membersByPackageFqn.computeIfAbsent(pkg.fqn(), k -> new ArrayList<>())
                    .addAll(pkg.members());
        }
        for (Map.Entry<String, List<BehaviouralNode>> entry : membersByPackageFqn.entrySet()) {
            String owner = entry.getKey();
            for (BehaviouralNode member : entry.getValue()) {
                List<String> hashes = member.sourceLineHashes();
                for (int i = 0; i + block <= hashes.size(); i++) {
                    String key = String.join("\n", hashes.subList(i, i + block));
                    packagesByBlock.computeIfAbsent(key, k -> new LinkedHashSet<>()).add(owner);
                }
            }
        }
        duplicatedPackagePositions = new LinkedHashMap<>();
        for (Map.Entry<String, List<BehaviouralNode>> entry : membersByPackageFqn.entrySet()) {
            String owner = entry.getKey();
            for (BehaviouralNode member : entry.getValue()) {
                List<String> hashes = member.sourceLineHashes();
                Set<Integer> covered = new LinkedHashSet<>();
                for (int i = 0; i + block <= hashes.size(); i++) {
                    String key = String.join("\n", hashes.subList(i, i + block));
                    Set<String> holders = packagesByBlock.get(key);
                    // The block is external when two packages write it.
                    if (holders == null || holders.size() < 2 || !holders.contains(owner)) {
                        continue;
                    }
                    for (int line = i; line < i + block; line++) {
                        covered.add(line);
                    }
                }
                if (!covered.isEmpty()) {
                    duplicatedPackagePositions.put(member.fqn(), covered);
                }
            }
        }
    }

    /**
     * The types that share a parent with a type.
     *
     * <p>Two types are siblings when they have a direct supertype in common.
     * The parent may be a class or an interface: two types that implement the
     * same interface are siblings as well, and the code they write twice is
     * duplicated just as much. The parent is looked up by its qualified name,
     * so that the answer does not depend on the frontends keeping the same
     * object for the parent of two types.
     */
    private Map<String, Set<String>> siblingsByType() {
        Map<String, Set<String>> siblings = new LinkedHashMap<>();
        Map<String, List<TypeNode>> childrenByParent = new LinkedHashMap<>();
        for (TypeNode type : model.types()) {
            siblings.put(type.fqn(), new LinkedHashSet<>());
            for (TypeNode superType : type.superTypes()) {
                childrenByParent.computeIfAbsent(superType.fqn(), k -> new ArrayList<>())
                        .add(type);
            }
        }
        for (List<TypeNode> children : childrenByParent.values()) {
            for (TypeNode child : children) {
                for (TypeNode other : children) {
                    if (other != child) {
                        siblings.get(child.fqn()).add(other.fqn());
                    }
                }
            }
        }
        return siblings;
    }

    /**
     * The type that declares a member.
     *
     * @param memberFqn the qualified name of the member
     * @return the declaring type, or null when the member belongs to no type
     */
    public TypeNode ownerOfMember(String memberFqn) {
        return ownerByMemberFqn.get(memberFqn);
    }

    /**
     * Every behavioural entity of the system.
     *
     * <p>The members of the types and the free functions of the packages. A C or
     * C++ program puts a lot of its code in free functions, so a count that only
     * looks at the members of the types would miss a large part of it.
     */
    public List<BehaviouralNode> allMembers() {
        if (allMembers == null) {
            List<BehaviouralNode> out = new ArrayList<>();
            for (TypeNode type : model.types()) {
                out.addAll(type.members());
            }
            for (PackageNode pkg : model.packages()) {
                out.addAll(pkg.members());
            }
            allMembers = out;
        }
        return allMembers;
    }

    /** All types in a package, including those in nested packages. */
    public List<TypeNode> typesInPackageTree(PackageNode pkg) {
        List<TypeNode> out = new ArrayList<>(typesInPackage(pkg));
        for (PackageNode child : pkg.children()) {
            out.addAll(typesInPackageTree(child));
        }
        return out;
    }

    // ---- caching ------------------------------------------------------------

    /**
     * Returns the memoised value of a metric, computing it on first request.
     */
    @SuppressWarnings("unchecked")
    public <E extends ModelEntity, T extends Number> T value(
            MetricCalculator<E, T> calculator, E entity) {
        Map<String, Number> perEntity = cache.computeIfAbsent(entity, k -> new HashMap<>());
        Number cached = perEntity.get(calculator.id());
        if (cached == null) {
            cached = calculator.compute(entity, this);
            perEntity.put(calculator.id(), cached);
        }
        return (T) cached;
    }

    /**
     * Computes a metric without generics, for callers that work with the
     * registry's heterogeneous view.
     *
     * @return the metric value as a double
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public double computeUnchecked(MetricCalculator calculator, ModelEntity entity) {
        Object result = value(calculator, entity);
        return result instanceof Number number ? number.doubleValue() : Double.NaN;
    }

    /** Convenience for looking up a metric by id across all registered calculators. */
    public double valueById(String metricId, ModelEntity entity, MetricRegistry registry) {
        MetricCalculator<?, ?> calculator = registry.find(metricId, entity);
        if (calculator == null) {
            throw new IllegalArgumentException(
                    "no metric '" + metricId + "' registered for " + entity.getClass().getSimpleName());
        }
        return computeTyped(calculator, entity);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private double computeTyped(MetricCalculator calculator, ModelEntity entity) {
        Object result = value(calculator, entity);
        return result instanceof Number number ? number.doubleValue() : Double.NaN;
    }

    /**
     * How often each line signature occurs in the whole system.
     *
     * <p>The index is built once, because the duplication criteria compare the
     * lines of a type with the lines of every other type.
     */
    public Map<String, Integer> lineSignatureCounts() {
        if (lineSignatureCounts == null) {
            Map<String, Integer> counts = new LinkedHashMap<>();
            for (BehaviouralNode member : allMembers()) {
                for (String signature : member.sourceLineHashes()) {
                    counts.merge(signature, 1, Integer::sum);
                }
            }
            lineSignatureCounts = counts;
        }
        return lineSignatureCounts;
    }

    /**
     * The members that call each member of the system.
     *
     * <p>The index is built once, because the criteria that ask who calls a
     * member ask it for every member and for every type of the system: a
     * search of the whole system for every one of them would make the
     * analysis of a large project slow for no gain.
     *
     * @return the callers of each member, keyed by the qualified name of
     *         the member that is called
     */
    public Map<String, Set<String>> callersByCallee() {
        if (callersByCallee == null) {
            Map<String, Set<String>> index = new LinkedHashMap<>();
            for (BehaviouralNode member : allMembers()) {
                for (String called : member.calledMethods()) {
                    index.computeIfAbsent(called, k -> new LinkedHashSet<>())
                            .add(member.fqn());
                }
            }
            callersByCallee = index;
        }
        return callersByCallee;
    }

    /**
     * The parameter types that travel together in the signatures of the
     * system.
     *
     * <p>A type belongs to the set when it shares a pair of parameters with
     * at least two other owners, and when neither of the two is a type that
     * every signature carries anyway. A string or an integer travels
     * together with everything; a pair of domain types that keeps showing up
     * is a data clump waiting to be extracted.
     */
    public Set<String> parameterClumps() {
        Set<String> clumps = parameterClumps;
        if (clumps == null) {
            clumps = new LinkedHashSet<>();
            for (Set<String> group : parameterClumpGroups()) {
                clumps.addAll(group);
            }
            parameterClumps = clumps;
        }
        return clumps;
    }

    /**
     * The groups of parameters that travel together.
     *
     * <p>A group is a pair of parameter types that the signatures of at least
     * three different owners carry together. The types that every signature
     * carries anyway, such as a string or an integer, never belong to a group,
     * because they travel together by accident and not by design.
     *
     * @return the groups, each of them a set of parameter types
     */
    public List<Set<String>> parameterClumpGroups() {
        if (parameterClumpGroups == null) {
            Map<String, Set<String>> typesPerPair = new LinkedHashMap<>();
            for (BehaviouralNode member : allMembers()) {
                String owner = member.owner() != null
                        ? member.owner().fqn() : member.fqn();
                List<String> parameters = member.parameterTypes();
                for (int i = 0; i < parameters.size(); i++) {
                    for (int j = i + 1; j < parameters.size(); j++) {
                        String first = parameters.get(i);
                        String second = parameters.get(j);
                        if (first == null || second == null
                                || first.isBlank() || second.isBlank()) {
                            // A parameter whose type is not known says nothing
                            // about the shape of the data: it cannot be part
                            // of a clump.
                            continue;
                        }
                        if (first.equals(second)) {
                            continue;
                        }
                        if (isCommonType(first) || isCommonType(second)) {
                            continue;
                        }
                        String key = first.compareTo(second) <= 0
                                ? first + "|" + second : second + "|" + first;
                        typesPerPair.computeIfAbsent(key, k -> new LinkedHashSet<>())
                                    .add(owner);
                    }
                }
            }
            List<Set<String>> groups = new ArrayList<>();
            for (Map.Entry<String, Set<String>> entry : typesPerPair.entrySet()) {
                if (entry.getValue().size() < 3) {
                    continue;
                }
                Set<String> group = new LinkedHashSet<>();
                for (String parameter : entry.getKey().split("\\|")) {
                    group.add(parameter);
                }
                groups.add(group);
            }
            parameterClumpGroups = groups;
        }
        return parameterClumpGroups;
    }

    /**
     * The types that every signature carries anyway.
     *
     * <p>They travel together by accident, not by design, so they say
     * nothing about the shape of the data.
     */
    private static boolean isCommonType(String name) {
        if (name == null) {
            return true;
        }
        String value = name.trim();
        if (value.isEmpty()) {
            // A type that is not written down says nothing.
            return true;
        }
        int dot = value.lastIndexOf('.');
        if (dot >= 0) {
            value = value.substring(dot + 1);
        }
        int generic = value.indexOf('<');
        if (generic > 0) {
            value = value.substring(0, generic);
        }
        return COMMON_TYPES.contains(value);
    }

    /** The types that are too common to carry a design signal. */
    private static final Set<String> COMMON_TYPES = Set.of(
            "String", "CharSequence", "Object", "Class", "Number", "Boolean",
            "Byte", "Short", "Character", "Integer", "Long", "Float", "Double",
            "BigDecimal", "BigInteger", "int", "long", "double", "float",
            "boolean", "char", "byte", "short", "void", "var",
            "List", "ArrayList", "Map", "HashMap", "Set", "HashSet", "Collection",
            "Iterable", "Optional", "Stream", "Comparable", "AutoCloseable",
            "Exception", "RuntimeException", "Throwable", "Error");

    /** Package-level dependency counts, computed on demand and cached. */
    public Map<PackageNode, PackageCoupling> couplingCounts() {
        Map<PackageNode, PackageCoupling> out = new LinkedHashMap<>();
        for (PackageNode pkg : model.packages()) {
            out.put(pkg, new PackageCoupling(pkg.outgoingTargets().size(), pkg.incomingSources().size()));
        }
        return out;
    }

    /**
     * The afferent and efferent coupling of a package.
     *
     * @param efferent outgoing dependencies (what this package depends on)
     * @param afferent incoming dependencies (what depends on this package)
     */
    public record PackageCoupling(int efferent, int afferent) {

        /** Instability factor: Ce / (Ca + Ce). Zero when the package is isolated. */
        public double instability() {
            int total = afferent + efferent;
            return total == 0 ? 0.0 : (double) efferent / total;
        }
    }
}
