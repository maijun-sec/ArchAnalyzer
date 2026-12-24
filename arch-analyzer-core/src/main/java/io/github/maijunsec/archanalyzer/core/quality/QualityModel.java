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

import java.util.Collections;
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
 *
 * <p>Where the mapping and the weights come from is a file, not this class:
 * the mechanism analysis prescribes a {@code quality-model.yml}, and the file
 * that ships with the tool holds the numbers the tool has always used. A team
 * that weighs the quality attributes the way its own process does points the
 * command line at its own file. This class only reads what the file says.
 *
 * <p>The model also says where it came from, so that a report can name it the
 * way it names the threshold baseline: a number nobody can trace is a guess.
 */
public final class QualityModel {

    private final String name;
    private final String description;
    private final String source;
    private final Map<DesignProperty, List<QualityAttribute>> propertyToAttributes =
            new EnumMap<>(DesignProperty.class);
    private final Map<QualityAttribute, Double> attributeWeights = new EnumMap<>(QualityAttribute.class);
    private final Map<String, Double> flawWeights = new LinkedHashMap<>();

    /** Creates a model that says where it came from. */
    public QualityModel(String name, String description, String source) {
        this.name = name == null ? "" : name;
        this.description = description == null ? "" : description;
        this.source = source == null ? "" : source;
    }

    /**
     * The model that ships with the tool.
     *
     * <p>The numbers live in the file that ships with the tool, so that the
     * file and the code cannot drift apart.
     */
    public static QualityModel defaults() {
        return QualityModelLoader.bundled();
    }

    /** A model with nothing in it, for the runs that do not use one. */
    public static QualityModel empty() {
        return new QualityModel("", "", "");
    }

    /** The name of the model. */
    public String name() {
        return name;
    }

    /** What the model is and where it comes from. */
    public String description() {
        return description;
    }

    /** Where the model was read from: a file, or the one that ships. */
    public String source() {
        return source;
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

    /** The weights of the flaw types, keyed by their id. */
    public Map<String, Double> flawWeights() {
        return Collections.unmodifiableMap(new LinkedHashMap<>(flawWeights));
    }

    /** The quality attributes a design property contributes to. */
    public List<QualityAttribute> attributesOf(DesignProperty property) {
        return propertyToAttributes.getOrDefault(property, List.of());
    }

    /**
     * The weight of a quality attribute.
     *
     * <p>An attribute the model does not weigh carries no share: the file is
     * the whole truth, so a weight that is not written down is not a number.
     */
    public double weightOf(QualityAttribute attribute) {
        return attributeWeights.getOrDefault(attribute, 0.0);
    }

    /** The weights of all quality attributes. */
    public Map<QualityAttribute, Double> attributeWeights() {
        return Collections.unmodifiableMap(new LinkedHashMap<>(attributeWeights));
    }

    /** The mapping of the design properties onto the quality attributes. */
    public Map<DesignProperty, List<QualityAttribute>> propertyMapping() {
        return Collections.unmodifiableMap(new LinkedHashMap<>(propertyToAttributes));
    }
}
