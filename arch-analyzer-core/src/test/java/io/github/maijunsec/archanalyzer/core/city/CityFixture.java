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

package io.github.maijunsec.archanalyzer.core.city;

import io.github.maijunsec.archanalyzer.core.analysis.AnalysisResult;
import io.github.maijunsec.archanalyzer.core.analysis.Analyzer;
import io.github.maijunsec.archanalyzer.core.detection.Baseline;
import io.github.maijunsec.archanalyzer.core.detection.Rule;
import io.github.maijunsec.archanalyzer.core.detection.RuleLoader;
import io.github.maijunsec.archanalyzer.core.frontend.CommentStyle;
import io.github.maijunsec.archanalyzer.core.model.BehaviouralNode;
import io.github.maijunsec.archanalyzer.core.model.PackageNode;
import io.github.maijunsec.archanalyzer.core.model.Relation;
import io.github.maijunsec.archanalyzer.core.model.RelationKind;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeKind;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;

import java.io.StringReader;
import java.util.List;

/**
 * The models that the tests of the city share.
 *
 * <p>The fixture holds two packages: the beta type uses the alpha type, so
 * the model has one dependency and the city has one road.
 */
public final class CityFixture {

    private CityFixture() {
    }

    /** A model of two packages: the beta type uses the alpha type. */
    public static SystemModel model() {
        SystemModel model = new SystemModel("city-fixture", "java", CommentStyle.C_LIKE);
        PackageNode alpha = new PackageNode("com.example.alpha", "alpha",
                PackageNode.Kind.PACKAGE, null, "alpha/Alpha.java", 1, 40);
        PackageNode beta = new PackageNode("com.example.beta", "beta",
                PackageNode.Kind.PACKAGE, null, "beta/Beta.java", 1, 40);
        model.addPackage(alpha);
        model.addPackage(beta);

        TypeNode alphaType = new TypeNode("com.example.alpha.Alpha", "Alpha",
                TypeKind.CLASS, false, alpha, "alpha/Alpha.java", 1, 40);
        TypeNode betaType = new TypeNode("com.example.beta.Beta", "Beta",
                TypeKind.CLASS, false, beta, "beta/Beta.java", 1, 40);
        model.addType(alphaType);
        model.addType(betaType);
        alpha.addType(alphaType);
        beta.addType(betaType);

        alphaType.addMember(new BehaviouralNode("com.example.alpha.Alpha.run", "run",
                alphaType, alpha, "alpha/Alpha.java", 3, 5, 1, 3, 3, false, false, true));
        alphaType.addMember(new BehaviouralNode("com.example.alpha.Alpha.helper", "helper",
                alphaType, alpha, "alpha/Alpha.java", 7, 13, 1, 7, 7, false, false, true));
        betaType.addMember(new BehaviouralNode("com.example.beta.Beta.go", "go",
                betaType, beta, "beta/Beta.java", 3, 7, 1, 5, 5, false, false, true));

        model.addRelation(new Relation(RelationKind.REFER, betaType, alphaType));
        return model;
    }

    /** A model with the given number of types in one package. */
    public static SystemModel bigModel(int types) {
        SystemModel model = new SystemModel("big-fixture", "java", CommentStyle.C_LIKE);
        PackageNode pkg = new PackageNode("com.example.big", "big",
                PackageNode.Kind.PACKAGE, null, "big/Big.java", 1, 40);
        model.addPackage(pkg);
        for (int i = 0; i < types; i++) {
            String name = "Type" + i;
            TypeNode type = new TypeNode("com.example.big." + name, name,
                    TypeKind.CLASS, false, pkg, "big/" + name + ".java", 1, 40);
            model.addType(type);
            pkg.addType(type);
            type.addMember(new BehaviouralNode("com.example.big." + name + ".run",
                    "run", type, pkg, "big/" + name + ".java", 3, 5,
                    1, 3 + i, 3, false, false, true));
        }
        return model;
    }

    /**
     * A model whose values are lopsided.
     *
     * <p>Four of the five types hold a single line of code and one of them
     * holds forty, so a measure that is read in the quarters of the city
     * has to keep the four small types in the lowest quarter - a city that
     * piled them into the highest one would say the opposite of what the
     * measure says.
     */
    public static SystemModel skewedModel() {
        SystemModel model = new SystemModel("skewed-fixture", "java", CommentStyle.C_LIKE);
        PackageNode pkg = new PackageNode("com.example.skewed", "skewed",
                PackageNode.Kind.PACKAGE, null, "skewed/Skewed.java", 1, 40);
        model.addPackage(pkg);
        for (int i = 0; i < 5; i++) {
            String name = "Type" + i;
            int lines = i == 4 ? 40 : 1;
            TypeNode type = new TypeNode("com.example.skewed." + name, name,
                    TypeKind.CLASS, false, pkg, "skewed/" + name + ".java", 1, 40);
            model.addType(type);
            pkg.addType(type);
            type.addMember(new BehaviouralNode("com.example.skewed." + name + ".run",
                    "run", type, pkg, "skewed/" + name + ".java", 3, 5,
                    1, lines, lines, false, false, true));
        }
        return model;
    }

    /** The analysis of the lopsided model, without any rule. */
    public static AnalysisResult skewed() {
        return new Analyzer(List.of()).analyze(skewedModel());
    }

    /** A rule that fires on every method of three lines or more. */
    public static List<Rule> methodRule() {
        String yaml = """
                rules:
                  - id: CITY_TEST
                    name: Test flaw
                    scope: METHOD
                    condition: "loc >= 3"
                    severity: MEDIUM
                    weight: 1.0
                    designProperties: [SIZE_COMPLEXITY]
                    advice: none
                """;
        return RuleLoader.load(new StringReader(yaml), Baseline.empty());
    }

    /** The analysis of the fixture, with the defects of the method rule. */
    public static AnalysisResult analysis() {
        return new Analyzer(methodRule()).analyze(model());
    }

    /** The analysis of the fixture, without any rule. */
    public static AnalysisResult clean() {
        return new Analyzer(List.of()).analyze(model());
    }
}
