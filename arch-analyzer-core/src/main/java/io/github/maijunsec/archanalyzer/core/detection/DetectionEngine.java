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

package io.github.maijunsec.archanalyzer.core.detection;

import io.github.maijunsec.archanalyzer.core.metrics.MetricContext;
import io.github.maijunsec.archanalyzer.core.metrics.MetricRegistry;
import io.github.maijunsec.archanalyzer.core.metrics.MetricScope;
import io.github.maijunsec.archanalyzer.core.model.BehaviouralNode;
import io.github.maijunsec.archanalyzer.core.model.ModelEntity;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Applies detection strategies to a model.
 *
 * <p>The engine evaluates each rule against every entity of the rule's scope and
 * produces a {@link FlawInstance} for each match, carrying the severity band and
 * the evaluation trace that explains the match.
 */
public final class DetectionEngine {

    private final MetricContext metricContext;
    private final MetricRegistry metricRegistry;
    private final List<Rule> rules;

    /** The logger that reports the rules that cannot be evaluated. */
    private static final System.Logger LOGGER =
            System.getLogger("io.github.maijunsec.archanalyzer.core.detection");

    public DetectionEngine(SystemModel model, MetricRegistry metricRegistry, List<Rule> rules) {
        this(model, new MetricContext(model), metricRegistry, rules);
    }

    /**
     * An engine that works on a context that is already built.
     *
     * <p>The indexes of the context are the expensive part of the analysis,
     * so a caller that has one shares it with the engine rather than paying
     * for it twice.
     */
    public DetectionEngine(SystemModel model,
                           MetricContext metricContext,
                           MetricRegistry metricRegistry,
                           List<Rule> rules) {
        this.metricContext = metricContext;
        this.metricRegistry = metricRegistry;
        this.rules = rules;
    }

    /** Runs every rule and returns the findings, ordered by score then entity. */
    public List<FlawInstance> detect() {
        List<FlawInstance> findings = new ArrayList<>();
        for (Rule rule : rules) {
            findings.addAll(applyRule(rule));
        }
        findings.sort((a, b) -> {
            int byScore = Double.compare(b.score(), a.score());
            return byScore != 0 ? byScore : a.flawId().compareTo(b.flawId());
        });
        return findings;
    }

    /** The rules this engine applies. */
    public List<Rule> rules() { return rules; }

    private List<FlawInstance> applyRule(Rule rule) {
        List<FlawInstance> found = new ArrayList<>();
        String language = rule.language();
        for (ModelEntity entity : entitiesFor(rule.scope())) {
            // A rule that belongs to a language is applied to the entities
            // of that language only: the thresholds of a criterion follow
            // the conventions of the language the rule was written for, and
            // the conventions of one language are not the conventions of
            // another one.
            if (language != null && !language.equals(languageOf(entity))) {
                continue;
            }
            EvaluationContext context = new EvaluationContext(entity, metricContext, metricRegistry);
            rule.variables().forEach(context::with);

            List<RuleDecision> trace = new ArrayList<>();
            boolean triggered;
            try {
                triggered = ExpressionEvaluator.evaluate(rule.condition(), context, trace);
            } catch (RuntimeException ex) {
                // A rule that cannot be evaluated must not abort the whole
                // run, but it must not vanish either: a rule that names a
                // metric that does not exist is a mistake in the rule file,
                // and it has to be visible when it happens.
                LOGGER.log(System.Logger.Level.WARNING,
                        "rule " + rule.id() + " cannot be evaluated for " + entity.fqn(), ex);
                continue;
            }
            if (!triggered) {
                continue;
            }

            Severity severity = rule.defaultSeverity();
            double score = severity.rank();
            for (Rule.SeverityBand band : rule.severityBands()) {
                boolean matches;
                try {
                    matches = band.alwaysMatches()
                            || ExpressionEvaluator.evaluate(band.condition(), context, new ArrayList<>());
                } catch (RuntimeException ex) {
                    LOGGER.log(System.Logger.Level.WARNING,
                            "the severity band of rule " + rule.id()
                                    + " cannot be evaluated for " + entity.fqn(), ex);
                    continue;
                }
                if (matches) {
                    severity = band.severity();
                    score = band.score();
                    break;
                }
            }

            // The impact of a finding is the score of its band raised by the
            // degree of the violation: two findings of the same kind that pass
            // their threshold by different amounts do not weigh the same.
            double degree = ImpactDegree.of(rule.condition(), context);
            double impact = score * (1.0 + degree) * rule.weight();

            Map<String, Object> evidence = new LinkedHashMap<>(context.evidence());
            found.add(new FlawInstance(
                    rule.id(),
                    rule.name(),
                    entity,
                    location(entity),
                    severity,
                    impact,
                    degree,
                    evidence,
                    trace,
                    rule.advice(),
                    rule.source(),
                    rule.thresholdSource()));
        }
        return found;
    }

    /**
     * The language an entity belongs to.
     *
     * @param entity the entity
     * @return the id of the language, null when it is not known
     */
    private String languageOf(ModelEntity entity) {
        return metricContext.model().languageOf(entity);
    }

    private List<ModelEntity> entitiesFor(MetricScope scope) {
        SystemModel model = metricContext.model();
        List<ModelEntity> entities = new ArrayList<>();
        switch (scope) {
            case TYPE -> entities.addAll(model.types());
            case METHOD -> {
                for (TypeNode type : model.types()) {
                    entities.addAll(type.members());
                }
                // A free function is a behavioural entity as well; it belongs to
                // a package rather than to a type.
                for (io.github.maijunsec.archanalyzer.core.model.PackageNode pkg : model.packages()) {
                    entities.addAll(pkg.members());
                }
            }
            case PACKAGE -> entities.addAll(model.packages());
            case SYSTEM -> entities.add(new io.github.maijunsec.archanalyzer.core.model.SystemEntity(model));
            default -> throw new IllegalStateException("unsupported scope " + scope);
        }
        return entities;
    }

    private String location(ModelEntity entity) {
        // A package has no single source location; its identity is its name.
        if (entity instanceof io.github.maijunsec.archanalyzer.core.model.PackageNode pkg) {
            return pkg.fqn();
        }
        if (entity.sourceFile() == null) {
            return entity.fqn();
        }
        if (entity.startLine() < 0) {
            return entity.sourceFile();
        }
        return entity.sourceFile() + ":" + entity.startLine();
    }

    /** The metric context, exposed so the quality layer can reuse the indexes. */
    public MetricContext metricContext() { return metricContext; }
}
