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
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;

/**
 * Merges the models of several languages into one.
 *
 * <p>The model of the system is language-neutral, so the models of several
 * languages can be merged into one: the packages, the types and the
 * relations of every language end up in a single model, and the analysis
 * measures the whole system at once instead of one language at a time. A
 * system with a Java core and a TypeScript front end is one system, and its
 * quality index is one number.
 *
 * <p>Every language gets a namespace of its own, because two languages may
 * name their packages and their types the same way, and a model that holds
 * two types of the same name measures neither of them. The namespace is the
 * id of the language, so the name of an entity of a merged model reads
 * "typescript.src.app.Main": the name the entity has in the language that
 * wrote it, and the language it belongs to.
 *
 * <p>The models are put together through their language-neutral form, which
 * is the contract between a frontend and the core: the entities are built
 * again under their new names, and the edges between them point at the
 * entities that were built with them.
 */
public final class ModelMerger {

    private ModelMerger() {
    }

    /**
     * Merges the models of several languages into one model.
     *
     * <p>A model that is not there is an empty model, and a model that is
     * the only one is the model itself: a run of one language changes
     * nothing.
     *
     * @param models the models, one per language
     * @return the merged model
     */
    public static SystemModel merge(List<SystemModel> models) {
        if (models == null || models.isEmpty()) {
            return new SystemModel("polyglot");
        }
        if (models.size() == 1) {
            return models.get(0);
        }
        List<String> languages = new ArrayList<>();
        for (SystemModel model : models) {
            String language = model.language();
            if (language != null && !language.isBlank() && !languages.contains(language)) {
                languages.add(language);
            }
        }
        SystemModel merged = new SystemModel(models.get(0).name(),
                languages.isEmpty() ? "polyglot" : String.join("+", languages),
                models.get(0).commentStyle());
        Map<ReferenceKind, int[]> counts = new LinkedHashMap<>();
        int total = 0;
        int unresolved = 0;
        List<String> namespaces = new ArrayList<>();
        for (SystemModel model : models) {
            ModelJson.Document document = ModelExporter.export(model);
            SystemModel imported = ModelImporter.importModel(document,
                    namespaced(document, namespace(model, namespaces)));
            for (PackageNode pkg : imported.packages()) {
                merged.addPackage(pkg);
            }
            for (TypeNode type : imported.types()) {
                merged.addType(type);
            }
            for (Relation relation : imported.relations()) {
                merged.addRelation(relation);
            }
            for (UnresolvedReference sample : imported.unresolvedSamples()) {
                merged.addUnresolvedSample(sample);
            }
            // The references of the languages are the references of the
            // system, so their counts are counted together.
            ModelJson.ReferencesDto references = document.references();
            if (references == null) {
                continue;
            }
            total += references.total();
            unresolved += references.unresolved();
            for (ModelJson.ReferenceCountDto dto : references.byKind()) {
                ReferenceKind kind = ReferenceKind.parse(dto.kind());
                if (kind == null) {
                    continue;
                }
                int[] current = counts.computeIfAbsent(kind, key -> new int[3]);
                current[0] += dto.total();
                current[1] += dto.resolved();
                current[2] += dto.unresolved();
            }
        }
        if (counts.isEmpty()) {
            merged.setReferenceCounts(total, unresolved);
        } else {
            Map<ReferenceKind, SystemModel.ReferenceCounts> byKind = new LinkedHashMap<>();
            for (Map.Entry<ReferenceKind, int[]> entry : counts.entrySet()) {
                int[] value = entry.getValue();
                byKind.put(entry.getKey(), new SystemModel.ReferenceCounts(
                        entry.getKey(), value[0], value[1], value[2]));
            }
            merged.setReferenceCounts(byKind);
        }
        // The namespaces of the languages are what tells the entities of one
        // language from the entities of another one, so the model keeps
        // them.
        merged.setLanguages(namespaces);
        // The dependencies between the packages are derived from the
        // relations, so the merged model holds them like a model that a
        // frontend built.
        merged.derivePackageDependencies();
        return merged;
    }

    /**
     * The namespace of a language.
     *
     * <p>The id of the language is the namespace of its entities, and a
     * namespace that is taken gets a number behind it, so that two models
     * of the same language never share the names of their entities.
     *
     * @param model  the model of the language
     * @param taken  the namespaces that are taken already
     * @return the namespace of the language
     */
    private static String namespace(SystemModel model, List<String> taken) {
        String language = model.language();
        String base = language == null || language.isBlank() ? "model" : language;
        String namespace = base;
        int suffix = 2;
        while (taken.contains(namespace)) {
            namespace = base + suffix++;
        }
        taken.add(namespace);
        return namespace;
    }

    /**
     * The new names of the entities of a language.
     *
     * <p>Every entity of the language gets the namespace of the language in
     * front of its name. A name that is not the name of an entity - a
     * primitive type, a name that was not resolved - is left alone, because
     * it names nothing that the model holds.
     *
     * @param document  the language-neutral form of the model
     * @param namespace the namespace of the language
     * @return the new name of an entity
     */
    private static UnaryOperator<String> namespaced(ModelJson.Document document,
                                                    String namespace) {
        Map<String, String> names = new LinkedHashMap<>();
        String prefix = namespace + ".";
        for (ModelJson.PackageDto dto : document.packages()) {
            names.put(dto.fqn(), prefix + dto.fqn());
            for (ModelJson.AttributeDto attribute : dto.attributes()) {
                names.put(attribute.fqn(), prefix + attribute.fqn());
            }
            for (ModelJson.MemberDto member : dto.members()) {
                names.put(member.fqn(), prefix + member.fqn());
            }
        }
        for (ModelJson.TypeDto dto : document.types()) {
            names.put(dto.fqn(), prefix + dto.fqn());
            for (ModelJson.AttributeDto attribute : dto.attributes()) {
                names.put(attribute.fqn(), prefix + attribute.fqn());
            }
            for (ModelJson.MemberDto member : dto.members()) {
                names.put(member.fqn(), prefix + member.fqn());
            }
        }
        return name -> names.getOrDefault(name, name);
    }
}
