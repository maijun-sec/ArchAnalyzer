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

package io.github.maijunsec.archanalyzer.core.quality;

import io.github.maijunsec.archanalyzer.core.detection.FlawInstance;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Computes the Quality Deficit Index.
 *
 * <p>QDI follows inFusion's definition: the total is the sum of every flaw's impact,
 * and the normalized value divides by the code size so that projects of different
 * sizes can be compared.
 *
 * <pre>
 *   total QDI         = sum over flaws of (count * impact)
 *   normalized QDI    = 1000 * (total QDI / LOC)
 * </pre>
 */
public final class QdiCalculator {

    private final QualityModel qualityModel;

    public QdiCalculator(QualityModel qualityModel) {
        this.qualityModel = qualityModel;
    }

    /**
     * Aggregates findings into a QDI result.
     *
     * <p>The index is normalised by two line counts. The line count of
     * inFusion includes the comments and the blank lines, and the effective
     * line count does not, so the two answers differ by the amount of the
     * commentary. That difference is a known bias of the product, so both
     * denominators are written out instead of one of them being picked
     * silently.
     *
     * @param flaws        the detected flaws
     * @param totalLoc     lines of code including comments and blanks
     * @param effectiveLoc the lines of code that carry code
     */
    public QdiResult compute(List<FlawInstance> flaws, int totalLoc, int effectiveLoc) {
        Map<String, Double> byFlawType = new LinkedHashMap<>();
        Map<String, Integer> flawCounts = new LinkedHashMap<>();
        Map<String, Double> byDesignProperty = new LinkedHashMap<>();
        Map<String, Double> byQualityAttribute = new LinkedHashMap<>();

        double total = 0.0;
        for (FlawInstance flaw : flaws) {
            double weight = qualityModel.flawWeightOf(flaw.flawId());
            double contribution = flaw.score() * weight;
            total += contribution;

            byFlawType.merge(flaw.flawId(), contribution, Double::sum);
            flawCounts.merge(flaw.flawId(), 1, Integer::sum);

            for (String propertyName : designPropertiesOf(flaw.flawId())) {
                byDesignProperty.merge(propertyName, contribution, Double::sum);
                for (QualityAttribute attribute : attributesOf(propertyName)) {
                    byQualityAttribute.merge(attribute.name(), contribution * qualityModel.weightOf(attribute),
                            Double::sum);
                }
            }
        }

        double normalized = totalLoc == 0 ? 0.0 : 1000.0 * total / totalLoc;
        double normalizedEffective = effectiveLoc == 0 ? 0.0 : 1000.0 * total / effectiveLoc;
        return new QdiResult(total, normalized, normalizedEffective, totalLoc, effectiveLoc,
                flawCounts, byFlawType, flawImpacts(flawCounts, byFlawType),
                byDesignProperty, byQualityAttribute);
    }

    /**
     * The worth of one defect of every kind, with the number of them and the
     * worth of all of them.
     *
     * <p>inFusion shows three columns per kind of defect: how many there
     * were, what one of them is worth and what they are worth together. The
     * instances of a kind can carry different severities here, so the worth
     * of one of them is the mean of the instances. When a kind has a single
     * severity band, which is the usual case, the mean is the worth of one
     * defect.
     *
     * @param flawCounts the number of instances of every kind
     * @param byFlawType the contribution of every kind
     * @return the impact of every kind, the biggest contribution first
     */
    private List<QdiResult.FlawImpact> flawImpacts(Map<String, Integer> flawCounts,
                                                    Map<String, Double> byFlawType) {
        List<QdiResult.FlawImpact> impacts = new ArrayList<>();
        for (Map.Entry<String, Integer> entry : flawCounts.entrySet()) {
            String flawId = entry.getKey();
            int count = entry.getValue();
            double total = byFlawType.getOrDefault(flawId, 0.0);
            impacts.add(new QdiResult.FlawImpact(flawId, count,
                    count == 0 ? 0.0 : total / count, total));
        }
        impacts.sort(Comparator.comparingDouble(QdiResult.FlawImpact::totalImpact).reversed()
                .thenComparing(QdiResult.FlawImpact::flawId));
        return impacts;
    }

    private List<String> designPropertiesOf(String flawId) {
        // Flaws carry their design properties on the rule; the engine result keeps
        // only the score, so the mapping is resolved through the rule registry.
        return designPropertyResolver == null ? List.of() : designPropertyResolver.apply(flawId);
    }

    private List<QualityAttribute> attributesOf(String propertyName) {
        try {
            return qualityModel.attributesOf(DesignProperty.valueOf(propertyName));
        } catch (IllegalArgumentException ex) {
            return List.of();
        }
    }

    /** Supplies the design properties for each flaw id. */
    private java.util.function.Function<String, List<String>> designPropertyResolver;

    /** Sets the resolver that maps a flaw id to its design properties. */
    public QdiCalculator withDesignProperties(java.util.function.Function<String, List<String>> resolver) {
        this.designPropertyResolver = resolver;
        return this;
    }

    /**
     * The aggregated quality deficit.
     *
     * @param total             the unnormalized QDI
     * @param normalized        QDI per thousand lines of code
     * @param normalizedEffective QDI per thousand lines of code that carry code
     * @param totalLoc          the line count including comments and blanks
     * @param effectiveLoc      the line count that carries code
     * @param flawCounts        how many instances of each flaw type were found
     * @param byFlawType        contribution of each flaw type
     * @param flawImpacts       the worth of one defect and of all of them
     * @param byDesignProperty  contribution of each design property
     * @param byQualityAttribute contribution of each quality attribute
     */
    public record QdiResult(double total,
                             double normalized,
                             double normalizedEffective,
                             int totalLoc,
                             int effectiveLoc,
                             Map<String, Integer> flawCounts,
                             Map<String, Double> byFlawType,
                             List<FlawImpact> flawImpacts,
                             Map<String, Double> byDesignProperty,
                             Map<String, Double> byQualityAttribute) {

        public QdiResult {
            flawCounts = Map.copyOf(flawCounts);
            byFlawType = Map.copyOf(byFlawType);
            flawImpacts = List.copyOf(flawImpacts);
            byDesignProperty = Map.copyOf(byDesignProperty);
            byQualityAttribute = Map.copyOf(byQualityAttribute);
        }

        /**
         * The impact of one defect of a kind, and the impact of all of them.
         *
         * @param flawId        the kind of the defect
         * @param count         how many instances of it were found
         * @param impactPerFlaw what one instance is worth on average
         * @param totalImpact   what all of them are worth together
         */
        public record FlawImpact(String flawId,
                                 int count,
                                 double impactPerFlaw,
                                 double totalImpact) {
        }
    }
}
