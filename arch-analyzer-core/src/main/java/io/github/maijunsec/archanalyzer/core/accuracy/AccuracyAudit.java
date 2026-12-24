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

package io.github.maijunsec.archanalyzer.core.accuracy;

import io.github.maijunsec.archanalyzer.core.metrics.MetricCalculator;
import io.github.maijunsec.archanalyzer.core.metrics.MetricContext;
import io.github.maijunsec.archanalyzer.core.metrics.MetricRegistry;
import io.github.maijunsec.archanalyzer.core.metrics.MetricScope;
import io.github.maijunsec.archanalyzer.core.model.BehaviouralNode;
import io.github.maijunsec.archanalyzer.core.model.ModelEntity;
import io.github.maijunsec.archanalyzer.core.model.ModelExporter;
import io.github.maijunsec.archanalyzer.core.model.ModelImporter;
import io.github.maijunsec.archanalyzer.core.model.ModelJson;
import io.github.maijunsec.archanalyzer.core.model.PackageNode;
import io.github.maijunsec.archanalyzer.core.model.ReferenceKind;
import io.github.maijunsec.archanalyzer.core.model.RelationKind;
import io.github.maijunsec.archanalyzer.core.model.SystemEntity;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import io.github.maijunsec.archanalyzer.core.model.UnresolvedReference;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * How far the numbers of a model can be trusted.
 *
 * <p>An analysis produces two kinds of numbers: the ones the frontend
 * measured from the source text, and the ones the metric engine derived from
 * the model. The first kind is exact as far as the frontend read the source.
 * The second kind is only as good as the model, and the model is only as
 * good as the references that were resolved. This class says how good it is,
 * in three parts:
 *
 * <ul>
 *   <li>the <b>resolution</b> of every kind of reference, because the four
 *       kinds are resolved in different ways and fail in different ways;</li>
 *   <li>the <b>references that were not found</b>, with the place they stand
 *       in, because a figure that says "13% unresolved" says nothing about
 *       where to look;</li>
 *   <li>the <b>applicability</b> of every measure, because a measure that
 *       could not be computed for most of the entities says nothing about
 *       the code, and a measure that was computed has a value that may be
 *       resting on an incomplete model.</li>
 * </ul>
 *
 * <p>Which references a measure rests on is not written down anywhere: it is
 * <b>measured</b>. The model is rebuilt once per kind of reference with that
 * kind taken out of it, and a measure whose value changes when the kind is
 * taken out is a measure that reads that kind. Nothing in this class can
 * therefore drift away from the measures it describes.
 *
 * <p>The model that is measured and the models that are masked are built the
 * same way: both are read back from the contract, so that the only
 * difference between them is the kind that was taken out. A model that a
 * frontend built holds facts that the contract does not carry, and a
 * difference that comes from those facts would be read as a dependency on
 * every kind of reference.
 *
 * <p>The measurement also says which measures rest on a kind of reference
 * that the frontend never counted. The numbers of those measures were
 * computed from facts that were resolved, but nothing says how well they
 * were resolved, so the audit names them apart instead of giving them a
 * share of 100%.
 */
public final class AccuracyAudit {

    /** How many entities are looked at per measure when the dependencies are measured. */
    public static final int DEFAULT_PROBE_SAMPLE = 25;

    /** The accuracy of one kind of reference. */
    public record ReferenceAccuracy(ReferenceKind kind,
                                    int total,
                                    int resolved,
                                    int unresolved,
                                    double ratio) {
    }

    /**
     * The accuracy of one measure.
     *
     * @param id          the id of the measure
     * @param scope       the scope it is defined at
     * @param entities    the entities of that scope the model holds
     * @param computed    the entities the measure could be computed for
     * @param notApplicable the entities it could not be computed for
     * @param zeros       the entities whose value is zero
     * @param coverage    the share of the entities it could be computed for
     * @param min         the smallest value it took
     * @param median      the middle value it took
     * @param max         the largest value it took
     * @param dependsOn   the kinds of reference its value rests on
     * @param unmeasuredDependencies the kinds it rests on that the frontend
     *                               never counted, so that nothing is known
     *                               about their resolution
     * @param resolution  the resolution of every kind it rests on that was
     *                    counted; a kind that was not counted is not in here
     * @param note        what the figures say, in one line
     */
    public record MetricAccuracy(String id,
                                  String scope,
                                  int entities,
                                  int computed,
                                  int notApplicable,
                                  int zeros,
                                  double coverage,
                                  double min,
                                  double median,
                                  double max,
                                  Set<ReferenceKind> dependsOn,
                                  Set<ReferenceKind> unmeasuredDependencies,
                                  Map<ReferenceKind, Double> resolution,
                                  String note) {
    }

    /** The verdict of the whole audit. */
    public record Verdict(String state, List<String> findings) {
    }

    private final SystemModel model;
    private final MetricRegistry registry;
    private final MetricContext context;
    private final List<ReferenceAccuracy> references = new ArrayList<>();
    private final List<MetricAccuracy> metrics = new ArrayList<>();
    private final Map<String, Set<ReferenceKind>> dependencies = new LinkedHashMap<>();
    private final List<UnresolvedReference> unresolved;
    private final Map<String, Integer> unresolvedByFile = new LinkedHashMap<>();
    private final Verdict verdict;

    private AccuracyAudit(SystemModel model,
                          MetricRegistry registry,
                          int probeSample) {
        this.model = model;
        this.registry = registry;
        this.context = new MetricContext(model);
        this.unresolved = model.unresolvedSamples();

        for (ReferenceKind kind : ReferenceKind.values()) {
            SystemModel.ReferenceCounts counts = model.referenceCounts(kind);
            references.add(new ReferenceAccuracy(kind, counts.total(),
                    counts.resolved(), counts.unresolved(), counts.ratio()));
        }
        for (UnresolvedReference sample : unresolved) {
            String file = sample.file() == null ? "(unknown file)" : sample.file();
            unresolvedByFile.merge(file, 1, Integer::sum);
        }
        measureDependencies(probeSample);
        measureMetrics();
        this.verdict = buildVerdict();
    }

    /** The audit of a model, with the dependencies measured on a sample. */
    public static AccuracyAudit of(SystemModel model, MetricRegistry registry) {
        return of(model, registry, DEFAULT_PROBE_SAMPLE);
    }

    /**
     * The audit of a model.
     *
     * @param model       the model that was read
     * @param registry    the measures that were computed from it
     * @param probeSample how many entities per measure are looked at when the
     *                    dependencies are measured; 0 skips the measurement
     */
    public static AccuracyAudit of(SystemModel model, MetricRegistry registry, int probeSample) {
        return new AccuracyAudit(model, registry, Math.max(probeSample, 0));
    }

    public SystemModel model() { return model; }

    /** The accuracy of every kind of reference. */
    public List<ReferenceAccuracy> referenceAccuracy() { return List.copyOf(references); }

    /** The accuracy of every measure. */
    public List<MetricAccuracy> metricAccuracy() { return List.copyOf(metrics); }

    /** The references that were looked for and not found. */
    public List<UnresolvedReference> unresolvedReferences() { return List.copyOf(unresolved); }

    /** How many unresolved references there are in every file. */
    public Map<String, Integer> unresolvedByFile() {
        return Collections.unmodifiableMap(unresolvedByFile);
    }

    /** The verdict of the whole audit. */
    public Verdict verdict() { return verdict; }

    // ---- the dependencies of the measures -----------------------------------

    /**
     * Measures which kinds of reference every measure rests on.
     *
     * <p>The model is rebuilt once per kind with that kind taken out of it,
     * and a measure whose value changes is a measure that reads that kind.
     * The model it is compared with is read back from the contract as well,
     * so that the two differ in nothing but the kind that was taken out.
     */
    private void measureDependencies(int probeSample) {
        if (probeSample <= 0) {
            return;
        }
        ModelJson.Document original = ModelExporter.export(model);
        // The model that is measured and the models that are masked are both
        // read back from the contract, so that the only difference between
        // them is the kind that was taken out. A model that a frontend built
        // holds facts the contract does not carry, and a difference that
        // comes from those facts would be read as a dependency on every
        // kind of reference.
        SystemModel baseline = ModelImporter.importModel(original);
        MetricContext baselineContext = new MetricContext(baseline);
        Map<ReferenceKind, SystemModel> masked = new EnumMap<>(ReferenceKind.class);
        Map<ReferenceKind, MetricContext> contexts = new EnumMap<>(ReferenceKind.class);
        for (ReferenceKind kind : ReferenceKind.values()) {
            SystemModel copy = ModelImporter.importModel(mask(original, kind));
            masked.put(kind, copy);
            contexts.put(kind, new MetricContext(copy));
        }

        for (MetricCalculator<?, ?> calculator : registry.calculators()) {
            List<ModelEntity> entities = entitiesFor(baseline, calculator.scope());
            if (entities.isEmpty()) {
                continue;
            }
            int limit = Math.min(probeSample, entities.size());
            Set<ReferenceKind> found = new LinkedHashSet<>();
            for (ReferenceKind kind : ReferenceKind.values()) {
                if (changesValue(calculator, entities, limit, masked.get(kind), contexts.get(kind),
                        baselineContext)) {
                    found.add(kind);
                }
            }
            dependencies.put(calculator.id(), found);
        }
    }

    /** Whether taking a kind of reference out of the model changes the value of a measure. */
    private boolean changesValue(MetricCalculator<?, ?> calculator,
                                 List<ModelEntity> entities,
                                 int limit,
                                 SystemModel masked,
                                 MetricContext maskedContext,
                                 MetricContext baselineContext) {
        Map<String, ModelEntity> byFqn = new LinkedHashMap<>();
        for (ModelEntity entity : entitiesFor(masked, calculator.scope())) {
            byFqn.put(entity.fqn(), entity);
        }
        for (int i = 0; i < limit; i++) {
            ModelEntity entity = entities.get(i);
            ModelEntity counterpart = byFqn.get(entity.fqn());
            if (counterpart == null) {
                continue;
            }
            Double original = value(calculator, entity, baselineContext);
            Double changed = value(calculator, counterpart, maskedContext);
            if (original == null && changed == null) {
                continue;
            }
            if (original == null || changed == null) {
                return true;
            }
            if (Math.abs(original - changed) > 1e-9) {
                return true;
            }
        }
        return false;
    }

    /**
     * Whether the resolution of a kind of reference is known.
     *
     * <p>A model that says which kinds the frontend looks for gives the
     * answer: a kind it does not look for was never looked for, so nothing
     * is known about it. A model that says nothing about the kinds falls back
     * to the references it does hold.
     */
    private boolean isMeasured(ReferenceKind kind) {
        if (!model.referenceCounts().isEmpty()) {
            return model.countsReferenceKind(kind);
        }
        return model.referenceCounts(kind).total() > 0;
    }

    /** The value of a measure for an entity, null when it cannot be computed. */
    private Double value(MetricCalculator<?, ?> calculator,
                          ModelEntity entity,
                          MetricContext context) {
        try {
            double value = context.computeUnchecked(calculator, entity);
            return Double.isNaN(value) ? null : value;
        } catch (RuntimeException ex) {
            // A measure that cannot be computed at all is a fact about the
            // model, and the audit reports it rather than hiding it.
            return null;
        }
    }

    // ---- the measures themselves --------------------------------------------

    /** Measures how well every measure could be computed and what it took. */
    private void measureMetrics() {
        for (MetricCalculator<?, ?> calculator : registry.calculators()) {
            List<ModelEntity> entities = entitiesFor(model, calculator.scope());
            int computed = 0;
            int zeros = 0;
            List<Double> values = new ArrayList<>();
            for (ModelEntity entity : entities) {
                Double value = value(calculator, entity, context);
                if (value == null) {
                    continue;
                }
                computed++;
                values.add(value);
                if (value == 0.0) {
                    zeros++;
                }
            }
            int notApplicable = entities.size() - computed;
            double coverage = entities.isEmpty() ? 1.0 : (double) computed / entities.size();
            Set<ReferenceKind> dependsOn =
                    dependencies.getOrDefault(calculator.id(), Set.of());
            // A kind the frontend never counted has no resolution figure, and
            // a share of 100% would say that it was perfect. It is therefore
            // kept out of the resolution and named apart.
            Set<ReferenceKind> unmeasured = new LinkedHashSet<>();
            Map<ReferenceKind, Double> resolution = new LinkedHashMap<>();
            for (ReferenceKind kind : dependsOn) {
                if (!isMeasured(kind)) {
                    unmeasured.add(kind);
                    continue;
                }
                resolution.put(kind, model.resolutionRatio(kind));
            }
            metrics.add(new MetricAccuracy(
                    calculator.id(),
                    calculator.scope().name(),
                    entities.size(),
                    computed,
                    notApplicable,
                    zeros,
                    coverage,
                    minimum(values),
                    median(values),
                    maximum(values),
                    dependsOn,
                    unmeasured,
                    resolution,
                    note(calculator, entities.size(), computed, notApplicable,
                            resolution, unmeasured)));
        }
    }

    /**
     * What the figures of a measure say about it.
     *
     * <p>The note says three things: whether the measure could be computed at
     * all, whether it could be computed for every entity, and whether it
     * rests on references that were not all resolved.
     */
    private String note(MetricCalculator<?, ?> calculator,
                        int entities,
                        int computed,
                        int notApplicable,
                        Map<ReferenceKind, Double> resolution,
                        Set<ReferenceKind> unmeasured) {
        if (entities == 0) {
            return "the model holds no entity of the scope " + calculator.scope()
                    + ", so the measure has nothing to say";
        }
        if (computed == 0) {
            return "the measure does not apply to this model";
        }
        StringBuilder text = new StringBuilder();
        if (notApplicable == 0) {
            text.append("computed for every entity");
        } else {
            text.append("computed for ").append(computed).append(" of ").append(entities)
                    .append(" entities");
        }
        for (Map.Entry<ReferenceKind, Double> entry : resolution.entrySet()) {
            double ratio = entry.getValue();
            if (ratio >= 1.0) {
                continue;
            }
            SystemModel.ReferenceCounts counts = model.referenceCounts(entry.getKey());
            text.append("; rests on the ").append(entry.getKey().label())
                    .append(", of which ").append(counts.unresolved())
                    .append(" of ").append(counts.total())
                    .append(" were not resolved");
        }
        for (ReferenceKind kind : unmeasured) {
            text.append("; rests on the ").append(kind.label())
                    .append(", which the frontend did not count, so its resolution is unknown");
        }
        return text.toString();
    }

    private static double minimum(List<Double> values) {
        if (values.isEmpty()) {
            return Double.NaN;
        }
        double min = Double.MAX_VALUE;
        for (double value : values) {
            min = Math.min(min, value);
        }
        return min;
    }

    private static double maximum(List<Double> values) {
        if (values.isEmpty()) {
            return Double.NaN;
        }
        double max = -Double.MAX_VALUE;
        for (double value : values) {
            max = Math.max(max, value);
        }
        return max;
    }

    private static double median(List<Double> values) {
        if (values.isEmpty()) {
            return Double.NaN;
        }
        List<Double> sorted = new ArrayList<>(values);
        Collections.sort(sorted);
        int middle = sorted.size() / 2;
        if (sorted.size() % 2 == 1) {
            return sorted.get(middle);
        }
        return (sorted.get(middle - 1) + sorted.get(middle)) / 2.0;
    }

    // ---- the verdict --------------------------------------------------------

    /**
     * The verdict of the audit.
     *
     * <p>No threshold is invented here. The state says whether every
     * reference that the reported measures rest on was looked for and found,
     * and the findings name what is missing: a kind of reference that was
     * looked for and not found, or a kind that the frontend never counted at
     * all and that the measures rest on anyway.
     */
    private Verdict buildVerdict() {
        List<String> findings = new ArrayList<>();
        boolean anyMeasured = false;
        boolean complete = true;
        for (ReferenceAccuracy accuracy : references) {
            if (accuracy.total() == 0) {
                continue;
            }
            anyMeasured = true;
            if (accuracy.ratio() < 1.0) {
                complete = false;
                findings.add(String.format(Locale.ROOT,
                        "%s: %d of %d were not resolved (%.1f%% resolved)",
                        accuracy.kind().label(),
                        accuracy.unresolved(),
                        accuracy.total(),
                        accuracy.ratio() * 100));
            }
        }
        if (!anyMeasured) {
            return new Verdict("UNMEASURED", List.of(
                    "the frontend did not look for any reference, so the completeness of the model is unknown"));
        }
        long unusable = metrics.stream().filter(m -> m.entities() > 0 && m.computed() == 0).count();
        if (unusable > 0) {
            findings.add(unusable + " of the " + metrics.size()
                    + " measures could not be computed for any entity");
        }
        // A measure that rests on a kind of reference the frontend never
        // counted cannot be vouched for either: the numbers it is made of
        // were resolved, but nothing says how well.
        Map<ReferenceKind, Integer> affected = new LinkedHashMap<>();
        for (MetricAccuracy metric : metrics) {
            for (ReferenceKind kind : metric.unmeasuredDependencies()) {
                affected.merge(kind, 1, Integer::sum);
            }
        }
        for (Map.Entry<ReferenceKind, Integer> entry : affected.entrySet()) {
            complete = false;
            findings.add(String.format(Locale.ROOT,
                    "the frontend did not count the %s, so the resolution of %d measures is unknown",
                    entry.getKey().label(),
                    entry.getValue()));
        }
        return new Verdict(complete ? "COMPLETE" : "INCOMPLETE", findings);
    }

    // ---- the masking --------------------------------------------------------

    /**
     * The model with one kind of reference taken out of it.
     *
     * <p>The kind is taken out of the facts it produced: the edges of that
     * kind, and the data of the members and the types that the edges were
     * built from. What is left is the model as it would have been if that
     * kind of reference had never been resolved.
     */
    private static ModelJson.Document mask(ModelJson.Document document, ReferenceKind kind) {
        List<ModelJson.TypeDto> types = new ArrayList<>();
        for (ModelJson.TypeDto type : document.types()) {
            List<String> supertypes = kind == ReferenceKind.INHERIT
                    ? List.<String>of() : type.supertypes();
            List<ModelJson.AttributeDto> attributes = new ArrayList<>();
            for (ModelJson.AttributeDto attribute : type.attributes()) {
                attributes.add(kind == ReferenceKind.TYPE
                        ? withoutTypeFqn(attribute) : attribute);
            }
            List<ModelJson.MemberDto> members = new ArrayList<>();
            for (ModelJson.MemberDto member : type.members()) {
                members.add(mask(member, kind));
            }
            // The unused imports are not a reference to a type, so they
            // survive the masking: the measure that counts them must not
            // change when a kind of reference is taken out.
            types.add(new ModelJson.TypeDto(type.fqn(), type.simpleName(), type.kind(),
                    type.isAbstract(), type.packageFqn(), type.sourceFile(),
                    type.startLine(), type.endLine(), supertypes, attributes, members,
                    type.unusedImports(), type.exported()));
        }

        List<ModelJson.PackageDto> packages = new ArrayList<>();
        for (ModelJson.PackageDto pkg : document.packages()) {
            List<ModelJson.AttributeDto> attributes = new ArrayList<>();
            for (ModelJson.AttributeDto attribute : pkg.attributes()) {
                attributes.add(kind == ReferenceKind.TYPE
                        ? withoutTypeFqn(attribute) : attribute);
            }
            List<ModelJson.MemberDto> members = new ArrayList<>();
            for (ModelJson.MemberDto member : pkg.members()) {
                members.add(mask(member, kind));
            }
            packages.add(new ModelJson.PackageDto(pkg.fqn(), pkg.simpleName(), pkg.kind(),
                    pkg.parent(), pkg.sourceFile(), pkg.startLine(), pkg.endLine(),
                    attributes, members, pkg.imports()));
        }

        List<ModelJson.RelationDto> relations = new ArrayList<>();
        for (ModelJson.RelationDto relation : document.relations()) {
            if (relationKindOf(kind) != null && relationKindOf(kind).name().equals(relation.kind())) {
                continue;
            }
            relations.add(relation);
        }

        return new ModelJson.Document(document.version(), document.name(), document.language(),
                document.commentStyle(), packages, types, relations, document.references());
    }

    /**
     * The edge kind that a kind of reference produces.
     *
     * <p>A type that is named in a signature is a REFER edge, a read of an
     * attribute is an ACCESS edge, a call is a CALL edge, a supertype is an
     * INHERIT edge and a read of a global variable is a GLOBAL_ACCESS edge.
     */
    private static RelationKind relationKindOf(ReferenceKind kind) {
        return switch (kind) {
            case TYPE -> RelationKind.REFER;
            case FIELD -> RelationKind.ACCESS;
            case CALL -> RelationKind.CALL;
            case INHERIT -> RelationKind.INHERIT;
            case GLOBAL -> RelationKind.GLOBAL_ACCESS;
        };
    }

    /** The member without the facts of the masked kind. */
    private static ModelJson.MemberDto mask(ModelJson.MemberDto member, ReferenceKind kind) {
        List<ModelJson.DataAccessDto> accesses = kind == ReferenceKind.FIELD
                ? List.of() : member.dataAccesses();
        List<String> calledMethods = kind == ReferenceKind.CALL
                ? List.of() : member.calledMethods();
        List<String> calledTypes = kind == ReferenceKind.CALL
                ? List.of() : member.calledTypes();
        List<String> referencedTypes = kind == ReferenceKind.TYPE
                ? List.of() : member.referencedTypes();
        List<String> parameterTypes = kind == ReferenceKind.TYPE
                ? List.of() : member.parameterTypes();
        String returnType = kind == ReferenceKind.TYPE ? null : member.returnTypeFqn();
        return new ModelJson.MemberDto(member.fqn(), member.simpleName(), member.ownerFqn(),
                member.packageFqn(), member.sourceFile(), member.startLine(), member.endLine(),
                member.complexity(), member.loc(), member.nloc(), member.maxNesting(),
                member.isConstructor(), member.isStatic(), member.isPublic(), member.isAccessor(),
                parameterTypes, accesses, calledMethods, calledTypes, referencedTypes,
                member.callChains(), member.sourceLineHashes(), returnType, member.visibility());
    }

    /** The attribute without the type that was named in it. */
    private static ModelJson.AttributeDto withoutTypeFqn(ModelJson.AttributeDto attribute) {
        return new ModelJson.AttributeDto(attribute.fqn(), attribute.simpleName(),
                attribute.ownerFqn(), attribute.packageFqn(), attribute.sourceFile(),
                attribute.startLine(), attribute.endLine(), attribute.isStatic(),
                null, attribute.accessors(), attribute.visibility());
    }

    // ---- the entities of a scope --------------------------------------------

    /** The entities of a scope, exactly the ones the analyzer uses. */
    private static List<ModelEntity> entitiesFor(SystemModel model, MetricScope scope) {
        List<ModelEntity> entities = new ArrayList<>();
        switch (scope) {
            case TYPE -> entities.addAll(model.types());
            case METHOD -> {
                for (TypeNode type : model.types()) {
                    entities.addAll(type.members());
                }
                for (PackageNode pkg : model.packages()) {
                    entities.addAll(pkg.members());
                }
            }
            case PACKAGE -> entities.addAll(model.packages());
            case SYSTEM -> entities.add(new SystemEntity(model));
            default -> throw new IllegalStateException("unsupported scope " + scope);
        }
        return entities;
    }
}
