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

package io.archanalyzer.core.quality;

import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Maps design flaws onto design properties and quality attributes, and carries the
 * weights used when aggregating into the Quality Deficit Index.
 *
 * <p>The mapping is data, not code: a rule declares which design properties it
 * belongs to, and this model decides how those roll up into quality attributes.
 */
public final class QualityModel {

    private final Map<DesignProperty, List<QualityAttribute>> propertyToAttributes =
            new EnumMap<>(DesignProperty.class);
    private final Map<QualityAttribute, Double> attributeWeights = new EnumMap<>(QualityAttribute.class);
    private final Map<String, Double> flawWeights = new LinkedHashMap<>();

    /** Creates a model with the default mapping and weights. */
    public static QualityModel defaults() {
        QualityModel model = new QualityModel();
        model.map(DesignProperty.SIZE_COMPLEXITY, QualityAttribute.UNDERSTANDABILITY, QualityAttribute.MAINTAINABILITY);
        model.map(DesignProperty.ENCAPSULATION, QualityAttribute.MAINTAINABILITY, QualityAttribute.REUSABILITY);
        model.map(DesignProperty.COUPLING, QualityAttribute.MAINTAINABILITY, QualityAttribute.REUSABILITY);
        model.map(DesignProperty.COHESION, QualityAttribute.MAINTAINABILITY, QualityAttribute.UNDERSTANDABILITY);
        model.map(DesignProperty.HIERARCHIES, QualityAttribute.REUSABILITY, QualityAttribute.MAINTAINABILITY);
        model.map(DesignProperty.TESTABILITY, QualityAttribute.TESTABILITY, QualityAttribute.UNDERSTANDABILITY);
        for (QualityAttribute attribute : QualityAttribute.values()) {
            model.attributeWeights.put(attribute, attribute.defaultWeight());
        }
        return model;
    }

    /** Associates a design property with one or more quality attributes. */
    public QualityModel map(DesignProperty property, QualityAttribute... attributes) {
        propertyToAttributes.put(property, List.of(attributes));
        return this;
    }

    /** Overrides the weight of a quality attribute. */
    public QualityModel weight(QualityAttribute attribute, double weight) {
        attributeWeights.put(attribute, weight);
        return this;
    }

    /** Overrides the weight of a flaw type in the QDI. */
    public QualityModel flawWeight(String flawId, double weight) {
        flawWeights.put(flawId, weight);
        return this;
    }

    /** The weight of a flaw type; 1.0 when unset. */
    public double flawWeightOf(String flawId) {
        return flawWeights.getOrDefault(flawId, 1.0);
    }

    /** The quality attributes a design property contributes to. */
    public List<QualityAttribute> attributesOf(DesignProperty property) {
        return propertyToAttributes.getOrDefault(property, List.of());
    }

    /** The weight of a quality attribute. */
    public double weightOf(QualityAttribute attribute) {
        return attributeWeights.getOrDefault(attribute, attribute.defaultWeight());
    }

    /** The weights of all quality attributes. */
    public Map<QualityAttribute, Double> attributeWeights() {
        return Map.copyOf(attributeWeights);
    }
}
