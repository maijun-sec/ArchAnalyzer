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

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Writes the intermediate model in its language-neutral form.
 *
 * <p>The counterpart of {@link ModelImporter}. It is what makes the contract
 * testable: a model built by a frontend can be written out, read back and
 * compared with the original, entity by entity and metric by metric. A
 * frontend written in another language can be checked the same way, against
 * a frontend written in Java.
 */
public final class ModelExporter {

    private ModelExporter() {
    }

    /** Writes a model to a file. */
    public static void write(SystemModel model, Path file) throws IOException {
        ModelJson.write(export(model), file);
    }

    /** The language-neutral form of the model. */
    public static ModelJson.Document export(SystemModel model) {
        List<ModelJson.PackageDto> packages = new ArrayList<>();
        for (PackageNode pkg : model.packages()) {
            packages.add(new ModelJson.PackageDto(
                    pkg.fqn(),
                    pkg.simpleName(),
                    pkg.kind().name(),
                    pkg.parent() == null ? null : pkg.parent().fqn(),
                    pkg.sourceFile(),
                    pkg.startLine(),
                    pkg.endLine(),
                    attributes(pkg.fields()),
                    members(pkg.members()),
                    pkg.imports()));
        }

        List<ModelJson.TypeDto> types = new ArrayList<>();
        for (TypeNode type : model.types()) {
            List<String> supertypes = new ArrayList<>();
            for (TypeNode superType : type.superTypes()) {
                supertypes.add(superType.fqn());
            }
            types.add(new ModelJson.TypeDto(
                    type.fqn(),
                    type.simpleName(),
                    type.kind().name(),
                    type.isAbstract(),
                    type.owningPackage() == null ? null : type.owningPackage().fqn(),
                    type.sourceFile(),
                    type.startLine(),
                    type.endLine(),
                    supertypes,
                    attributes(type.fields()),
                    members(type.members()),
                    type.unusedImports(),
                    type.isExported()));
        }

        List<ModelJson.RelationDto> relations = new ArrayList<>();
        for (Relation relation : model.relations()) {
            relations.add(new ModelJson.RelationDto(
                    relation.kind().name(),
                    relation.source().fqn(),
                    relation.target().fqn()));
        }

        return new ModelJson.Document(ModelJson.VERSION,
                model.name(),
                model.language(),
                model.commentStyle(),
                packages,
                types,
                relations,
                references(model));
    }

    /**
     * The references that were looked for, per kind, and the ones that were
     * not found.
     *
     * <p>The kinds are written out because the four of them are resolved in
     * different ways, and a reader that wants to know how far the model can
     * be trusted has to be able to tell them apart.
     */
    private static ModelJson.ReferencesDto references(SystemModel model) {
        List<ModelJson.ReferenceCountDto> byKind = new ArrayList<>();
        // A kind the frontend looks for is written out even when the
        // project holds no reference of it: "nothing was found" and "nothing
        // was looked for" are two different things.
        for (Map.Entry<ReferenceKind, SystemModel.ReferenceCounts> entry
                : model.referenceCounts().entrySet()) {
            SystemModel.ReferenceCounts counts = entry.getValue();
            byKind.add(new ModelJson.ReferenceCountDto(entry.getKey().name(),
                    counts.total(), counts.resolved(), counts.unresolved()));
        }
        List<ModelJson.UnresolvedReferenceDto> samples = new ArrayList<>();
        for (UnresolvedReference sample : model.unresolvedSamples()) {
            samples.add(new ModelJson.UnresolvedReferenceDto(
                    sample.kind() == null ? null : sample.kind().name(),
                    sample.file(),
                    sample.line(),
                    sample.symbol(),
                    sample.reason()));
        }
        return new ModelJson.ReferencesDto(model.totalReferences(),
                model.unresolvedReferences(), byKind, samples);
    }

    private static List<ModelJson.AttributeDto> attributes(List<StructuralNode> fields) {
        List<ModelJson.AttributeDto> out = new ArrayList<>();
        for (StructuralNode field : fields) {
            out.add(new ModelJson.AttributeDto(
                    field.fqn(),
                    field.simpleName(),
                    field.owner() == null ? null : field.owner().fqn(),
                    field.owningPackage() == null ? null : field.owningPackage().fqn(),
                    field.sourceFile(),
                    field.startLine(),
                    field.endLine(),
                    field.isStatic(),
                    field.typeFqn(),
                    new ArrayList<>(field.accessors()),
                    field.visibility().name()));
        }
        return out;
    }

    private static List<ModelJson.MemberDto> members(List<BehaviouralNode> members) {
        List<ModelJson.MemberDto> out = new ArrayList<>();
        for (BehaviouralNode member : members) {
            out.add(new ModelJson.MemberDto(
                    member.fqn(),
                    member.simpleName(),
                    member.owner() == null ? null : member.owner().fqn(),
                    member.owningPackage() == null ? null : member.owningPackage().fqn(),
                    member.sourceFile(),
                    member.startLine(),
                    member.endLine(),
                    member.cyclomaticComplexity(),
                    member.loc(),
                    member.nloc(),
                    member.maxNestingDepth(),
                    member.isConstructor(),
                    member.isStatic(),
                    member.isPublic(),
                    member.isAccessor(),
                    new ArrayList<>(member.parameterTypes()),
                    dataAccesses(member),
                    new ArrayList<>(member.calledMethods()),
                    new ArrayList<>(member.calledTypes()),
                    new ArrayList<>(member.referencedTypes()),
                    new ArrayList<>(member.callChains()),
                    new ArrayList<>(member.sourceLineHashes()),
                    member.returnTypeFqn(),
                    member.visibility().name()));
        }
        return out;
    }

    /**
     * The data reads of a member.
     *
     * <p>The model keeps them as "provider#attribute" keys, split into the
     * data of the own type and the data of the other types. The contract
     * writes them out as they are, with the way the data was reached, so
     * that the weighted ATFD keeps telling the two apart.
     */
    private static List<ModelJson.DataAccessDto> dataAccesses(BehaviouralNode member) {
        List<ModelJson.DataAccessDto> out = new ArrayList<>();
        for (String key : member.accessesOwnData()) {
            addAccess(out, key, false);
        }
        for (String key : member.accessesForeignData()) {
            addAccess(out, key, member.foreignDataViaAccessor().contains(key));
        }
        return out;
    }

    private static void addAccess(List<ModelJson.DataAccessDto> out, String key, boolean viaAccessor) {
        int hash = key.indexOf('#');
        if (hash <= 0 || hash == key.length() - 1) {
            return;
        }
        out.add(new ModelJson.DataAccessDto(key.substring(0, hash),
                key.substring(hash + 1), viaAccessor));
    }
}
