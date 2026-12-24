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

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.UnaryOperator;

/**
 * Builds the intermediate model out of its language-neutral form.
 *
 * <p>This is the way in for a frontend that is not written in Java: it
 * writes the model as JSON, the core reads it here, and every layer above
 * this one works exactly as it does for a frontend that runs in the JVM.
 *
 * <p>Two things are derived while loading instead of being read from the
 * file, because they are properties of the model and not of the code:
 *
 * <ul>
 *   <li>the hierarchy of the types, which is read as the names of the
 *       supertypes and becomes the edges of the inheritance graph;</li>
 *   <li>the "own data" of a member, which is the data of its own type and of
 *       the types it inherits from. Whether a read is of own or of foreign
 *       data decides half of the coupling metrics, so it is decided here,
 *       once, for every frontend alike.</li>
 * </ul>
 */
public final class ModelImporter {

    private ModelImporter() {
    }

    /** Reads a model from a file. */
    public static SystemModel read(Path file) throws IOException {
        return importModel(ModelJson.read(file));
    }

    /** Builds the model out of its language-neutral form. */
    public static SystemModel importModel(ModelJson.Document document) {
        return importModel(document, UnaryOperator.identity());
    }

    /**
     * Builds the model out of its language-neutral form, under other names.
     *
     * <p>The names are what a merge of several languages needs: two
     * languages may name their packages and their types the same way, and
     * the model of a language that is merged into another one is built
     * under a namespace of its own. A name the rename does not know stays
     * as it is, so that the names that are not the names of an entity - a
     * primitive type, a name that was not resolved - are left alone.
     *
     * @param document the language-neutral form of the model
     * @param rename   the new name of an entity
     * @return the model
     */
    public static SystemModel importModel(ModelJson.Document document,
                                           UnaryOperator<String> rename) {
        SystemModel model = new SystemModel(
                document.name() == null ? "model" : document.name(),
                document.language(),
                document.commentStyle());
        Map<String, PackageNode> packages = new LinkedHashMap<>();
        Map<String, TypeNode> types = new LinkedHashMap<>();
        Map<String, ModelEntity> entities = new LinkedHashMap<>();

        readPackages(document, model, packages, rename);
        readImports(document, packages, rename);
        readTypes(document, model, packages, types, entities, rename);
        readHierarchy(document, types, rename);
        readAttributes(document, packages, types, entities, rename);
        readMembers(document, packages, types, entities, rename);
        readRelations(document, model, entities, rename);
        readReferences(document, model);
        // The dependencies between the packages are derived from the
        // relations, so a model that is read back holds them like a model
        // that a frontend built.
        model.derivePackageDependencies();
        return model;
    }

    private static void readPackages(ModelJson.Document document,
                                      SystemModel model,
                                      Map<String, PackageNode> packages,
                                      UnaryOperator<String> rename) {
        for (ModelJson.PackageDto dto : document.packages()) {
            PackageNode parent = null;
            if (dto.parent() != null) {
                parent = packages.get(rename.apply(dto.parent()));
                if (parent == null) {
                    throw new IllegalArgumentException(
                            "the package " + dto.fqn() + " comes before its parent " + dto.parent());
                }
            }
            PackageNode pkg = new PackageNode(rename.apply(dto.fqn()),
                    dto.simpleName() == null ? dto.fqn() : dto.simpleName(),
                    packageKind(dto.kind()), parent, dto.sourceFile(),
                    dto.startLine(), dto.endLine());
            packages.put(pkg.fqn(), pkg);
            model.addPackage(pkg);
            if (parent != null) {
                parent.addChild(pkg);
            }
        }
    }

    /**
     * Reads the imports of the packages and builds the dependency edges.
     *
     * <p>An import is a dependency of the module that writes it on the
     * module it names, whether the body of the module calls a member of it
     * or not. A module that nobody calls and that holds no member of its
     * own states no relation, so the package graph that follows the
     * relations alone does not see it: the imports are read as well, so the
     * package graph follows them.
     *
     * <p>The edges of the relations are derived as well, so a package that
     * is reached by a call is a dependency of the package that calls it,
     * whether the call is an import or not.
     *
     * @param document the language-neutral form of the model
     * @param packages the packages of the model
     * @param rename   the new name of an entity
     */
    private static void readImports(ModelJson.Document document,
                                    Map<String, PackageNode> packages,
                                    UnaryOperator<String> rename) {
        for (ModelJson.PackageDto dto : document.packages()) {
            PackageNode from = packages.get(rename.apply(dto.fqn()));
            if (from == null) {
                continue;
            }
            for (String imported : dto.imports()) {
                PackageNode to = packages.get(rename.apply(imported));
                if (to == null || to == from) {
                    continue;
                }
                from.addImport(to.fqn());
                from.addOutgoing(to.fqn(), null);
                to.addIncoming(from.fqn());
            }
        }
    }

    private static void readTypes(ModelJson.Document document,
                                   SystemModel model,
                                   Map<String, PackageNode> packages,
                                   Map<String, TypeNode> types,
                                   Map<String, ModelEntity> entities,
                                   UnaryOperator<String> rename) {
        for (ModelJson.TypeDto dto : document.types()) {
            PackageNode pkg = dto.packageFqn() == null
                    ? null : packages.get(rename.apply(dto.packageFqn()));
            TypeNode type = new TypeNode(rename.apply(dto.fqn()),
                    dto.simpleName() == null ? dto.fqn() : dto.simpleName(),
                    typeKind(dto.kind()), dto.isAbstract(), pkg, dto.sourceFile(),
                    dto.startLine(), dto.endLine());
            for (String unused : dto.unusedImports()) {
                type.addUnusedImport(unused);
            }
            type.setExported(dto.exported());
            types.put(type.fqn(), type);
            entities.put(type.fqn(), type);
            model.addType(type);
            if (pkg != null) {
                pkg.addType(type);
            }
        }
    }

    private static void readHierarchy(ModelJson.Document document,
                                      Map<String, TypeNode> types,
                                      UnaryOperator<String> rename) {
        for (ModelJson.TypeDto dto : document.types()) {
            TypeNode type = types.get(rename.apply(dto.fqn()));
            if (type == null) {
                continue;
            }
            for (String superFqn : dto.supertypes()) {
                TypeNode superType = types.get(rename.apply(superFqn));
                if (superType == null || superType == type) {
                    continue;
                }
                type.addSuperType(superType);
                superType.addSubType(type);
            }
        }
    }

    private static void readAttributes(ModelJson.Document document,
                                       Map<String, PackageNode> packages,
                                       Map<String, TypeNode> types,
                                       Map<String, ModelEntity> entities,
                                       UnaryOperator<String> rename) {
        for (ModelJson.TypeDto dto : document.types()) {
            TypeNode owner = types.get(rename.apply(dto.fqn()));
            if (owner == null) {
                continue;
            }
            for (ModelJson.AttributeDto attribute : dto.attributes()) {
                owner.addField(attribute(attribute, owner, owner.owningPackage(),
                        entities, rename));
            }
        }
        for (ModelJson.PackageDto dto : document.packages()) {
            PackageNode pkg = packages.get(rename.apply(dto.fqn()));
            if (pkg == null) {
                continue;
            }
            for (ModelJson.AttributeDto attribute : dto.attributes()) {
                pkg.addField(attribute(attribute, null, pkg, entities, rename));
            }
        }
    }

    private static StructuralNode attribute(ModelJson.AttributeDto dto,
                                            TypeNode owner,
                                            PackageNode pkg,
                                            Map<String, ModelEntity> entities,
                                            UnaryOperator<String> rename) {
        StructuralNode node = new StructuralNode(rename.apply(dto.fqn()),
                dto.simpleName() == null ? dto.fqn() : dto.simpleName(),
                owner, pkg, dto.sourceFile(), dto.startLine(), dto.endLine(),
                dto.isStatic());
        if (dto.typeFqn() != null) {
            node.setTypeFqn(rename.apply(dto.typeFqn()));
        }
        if (dto.visibility() != null) {
            node.setVisibility(Visibility.parse(dto.visibility()));
        }
        for (String accessor : dto.accessors()) {
            node.addAccessor(rename.apply(accessor));
        }
        entities.put(node.fqn(), node);
        return node;
    }

    private static void readMembers(ModelJson.Document document,
                                    Map<String, PackageNode> packages,
                                    Map<String, TypeNode> types,
                                    Map<String, ModelEntity> entities,
                                    UnaryOperator<String> rename) {
        for (ModelJson.TypeDto dto : document.types()) {
            TypeNode owner = types.get(rename.apply(dto.fqn()));
            if (owner == null) {
                continue;
            }
            for (ModelJson.MemberDto member : dto.members()) {
                owner.addMember(member(member, owner, owner.owningPackage(),
                        types, entities, rename));
            }
        }
        for (ModelJson.PackageDto dto : document.packages()) {
            PackageNode pkg = packages.get(rename.apply(dto.fqn()));
            if (pkg == null) {
                continue;
            }
            for (ModelJson.MemberDto member : dto.members()) {
                pkg.addMember(member(member, null, pkg, types, entities, rename));
            }
        }
    }

    private static BehaviouralNode member(ModelJson.MemberDto dto,
                                          TypeNode owner,
                                          PackageNode pkg,
                                          Map<String, TypeNode> types,
                                          Map<String, ModelEntity> entities,
                                          UnaryOperator<String> rename) {
        BehaviouralNode node = new BehaviouralNode(rename.apply(dto.fqn()),
                dto.simpleName() == null ? dto.fqn() : dto.simpleName(),
                owner, pkg, dto.sourceFile(), dto.startLine(), dto.endLine(),
                dto.complexity(), dto.loc(), dto.nloc(),
                dto.isConstructor(), dto.isStatic(), dto.isPublic());
        if (dto.isAccessor()) {
            node.markAccessor();
        }
        node.setMaxNestingDepth(dto.maxNesting());
        node.setParameterTypes(renamed(dto.parameterTypes(), rename));
        if (dto.returnTypeFqn() != null) {
            node.setReturnTypeFqn(rename.apply(dto.returnTypeFqn()));
        }
        if (dto.visibility() != null) {
            node.setVisibility(Visibility.parse(dto.visibility()));
        }
        for (ModelJson.DataAccessDto access : dto.dataAccesses()) {
            String provider = rename.apply(access.provider());
            node.addDataAccess(provider, rename.apply(access.attribute()),
                    isOwn(owner, provider), access.viaAccessor());
        }
        for (String called : dto.calledMethods()) {
            node.addCall(rename.apply(called), null);
        }
        for (String calledType : dto.calledTypes()) {
            node.addCalledType(rename.apply(calledType));
        }
        for (String referenced : dto.referencedTypes()) {
            node.addReferencedType(rename.apply(referenced));
        }
        for (List<String> chain : dto.callChains()) {
            node.addCallChain(renamed(chain, rename));
        }
        node.mergeSourceLineHashes(dto.sourceLineHashes());
        entities.put(node.fqn(), node);
        return node;
    }

    private static void readRelations(ModelJson.Document document,
                                      SystemModel model,
                                      Map<String, ModelEntity> entities,
                                      UnaryOperator<String> rename) {
        for (ModelJson.RelationDto dto : document.relations()) {
            ModelEntity from = entities.get(rename.apply(dto.from()));
            ModelEntity to = entities.get(rename.apply(dto.to()));
            if (from == null || to == null) {
                // An edge to something the model does not hold cannot be
                // measured, and guessing would be worse than leaving it out.
                continue;
            }
            model.addRelation(new Relation(relationKind(dto.kind()), from, to));
        }
    }

    private static void readReferences(ModelJson.Document document, SystemModel model) {
        ModelJson.ReferencesDto references = document.references();
        if (references == null) {
            return;
        }
        if (references.byKind().isEmpty()) {
            // A file that states no kind of reference: only the two figures
            // are known, and the kind of the references is not.
            model.setReferenceCounts(references.total(), references.unresolved());
            return;
        }
        Map<ReferenceKind, SystemModel.ReferenceCounts> byKind = new LinkedHashMap<>();
        for (ModelJson.ReferenceCountDto dto : references.byKind()) {
            ReferenceKind kind = ReferenceKind.parse(dto.kind());
            if (kind == null) {
                continue;
            }
            byKind.put(kind, new SystemModel.ReferenceCounts(kind,
                    dto.total(), dto.resolved(), dto.unresolved()));
        }
        model.setReferenceCounts(byKind);
        for (ModelJson.UnresolvedReferenceDto dto : references.unresolvedSamples()) {
            ReferenceKind kind = ReferenceKind.parse(dto.kind());
            if (kind == null) {
                continue;
            }
            // The wording of the gap comes from the kind of the reference,
            // so that it reads the same in every language. What the
            // frontend wrote in the file is kept in the file, but it is
            // not what the report says.
            model.addUnresolvedSample(new UnresolvedReference(kind,
                    dto.file(), dto.line(), dto.symbol(),
                    GapReason.of(kind).text()));
        }
    }

    /**
     * The names of a list, under their new names.
     *
     * @param names  the names
     * @param rename the new name of an entity
     * @return the new names
     */
    private static List<String> renamed(List<String> names,
                                        UnaryOperator<String> rename) {
        if (names == null || names.isEmpty()) {
            return List.of();
        }
        List<String> out = new ArrayList<>(names.size());
        for (String name : names) {
            out.add(rename.apply(name));
        }
        return out;
    }

    /**
     * Whether the provider holds the data of the enclosing type itself.
     *
     * <p>The data of a type is the data of the types it inherits from, so a
     * read of an inherited attribute is a read of own data.
     */
    private static boolean isOwn(TypeNode owner, String providerFqn) {
        if (owner == null || providerFqn == null) {
            return false;
        }
        if (owner.fqn().equals(providerFqn)) {
            return true;
        }
        Set<String> seen = new HashSet<>();
        Deque<TypeNode> stack = new ArrayDeque<>(owner.superTypes());
        while (!stack.isEmpty()) {
            TypeNode candidate = stack.pop();
            if (candidate == null || !seen.add(candidate.fqn())) {
                continue;
            }
            if (candidate.fqn().equals(providerFqn)) {
                return true;
            }
            stack.addAll(candidate.superTypes());
        }
        return false;
    }

    private static TypeKind typeKind(String kind) {
        if (kind == null) {
            return TypeKind.CLASS;
        }
        for (TypeKind candidate : TypeKind.values()) {
            if (candidate.name().equalsIgnoreCase(kind)) {
                return candidate;
            }
        }
        return TypeKind.CLASS;
    }

    private static PackageNode.Kind packageKind(String kind) {
        if (kind == null) {
            return PackageNode.Kind.PACKAGE;
        }
        for (PackageNode.Kind candidate : PackageNode.Kind.values()) {
            if (candidate.name().equalsIgnoreCase(kind)) {
                return candidate;
            }
        }
        return PackageNode.Kind.PACKAGE;
    }

    private static RelationKind relationKind(String kind) {
        if (kind == null) {
            return RelationKind.REFER;
        }
        for (RelationKind candidate : RelationKind.values()) {
            if (candidate.name().equalsIgnoreCase(kind)) {
                return candidate;
            }
        }
        return RelationKind.REFER;
    }
}
