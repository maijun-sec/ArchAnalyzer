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

package io.github.maijunsec.archanalyzer.core.inheritance;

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
 * The model that the tests of the inheritance share.
 *
 * <p>The model holds the two trees that the tool keeps apart: the tree of
 * the classes (Shape, Circle and Square) and the tree of the contracts
 * (Drawable and Printable). Circle keeps the promise of Drawable and
 * Square keeps the promise of Printable, so the map holds both kinds of
 * edge. The type App stands in no relation at all and is not drawn.
 */
public final class InheritanceFixture {

    private InheritanceFixture() {
    }

    /** The model of the fixture. */
    public static SystemModel model() {
        SystemModel model = new SystemModel("inheritance-fixture", "java",
                CommentStyle.C_LIKE);
        PackageNode core = new PackageNode("com.example.core", "core",
                PackageNode.Kind.PACKAGE, null, "core/Core.java", 1, 80);
        PackageNode app = new PackageNode("com.example.app", "app",
                PackageNode.Kind.PACKAGE, null, "app/App.java", 1, 80);
        model.addPackage(core);
        model.addPackage(app);

        TypeNode shape = type(model, core, "Shape", TypeKind.CLASS, true,
                "core/Shape.java");
        TypeNode circle = type(model, core, "Circle", TypeKind.CLASS, false,
                "core/Circle.java");
        TypeNode square = type(model, core, "Square", TypeKind.CLASS, false,
                "core/Square.java");
        TypeNode drawable = type(model, core, "Drawable", TypeKind.INTERFACE, true,
                "core/Drawable.java");
        TypeNode printable = type(model, core, "Printable", TypeKind.INTERFACE, true,
                "core/Printable.java");
        TypeNode appType = type(model, app, "App", TypeKind.CLASS, false,
                "app/App.java");

        member(shape, "area", "core/Shape.java", 3, 5);
        member(shape, "describe", "core/Shape.java", 7, 11);
        member(circle, "radius", "core/Circle.java", 3, 5);
        member(square, "side", "core/Square.java", 3, 5);
        member(drawable, "draw", "core/Drawable.java", 3, 5);
        member(printable, "print", "core/Printable.java", 3, 5);
        member(appType, "main", "app/App.java", 3, 5);

        extendsTo(model, circle, shape);
        extendsTo(model, square, shape);
        extendsTo(model, printable, drawable);
        extendsTo(model, circle, drawable);
        extendsTo(model, square, printable);

        return model;
    }

    /**
     * A model whose hierarchy holds a diamond.
     *
     * <p>Base is extended by Left and by Right, and Bottom extends both of
     * them, so the descendants of Left and of Right overlap. The types that
     * a type reaches are counted once, even when two paths lead to them.
     */
    public static SystemModel diamondModel() {
        SystemModel model = new SystemModel("inheritance-diamond", "java",
                CommentStyle.C_LIKE);
        PackageNode pkg = new PackageNode("com.example.diamond", "diamond",
                PackageNode.Kind.PACKAGE, null, "diamond/Diamond.java", 1, 80);
        model.addPackage(pkg);

        TypeNode base = diamondType(model, pkg, "Base", "diamond/Base.java");
        TypeNode left = diamondType(model, pkg, "Left", "diamond/Left.java");
        TypeNode right = diamondType(model, pkg, "Right", "diamond/Right.java");
        TypeNode bottom = diamondType(model, pkg, "Bottom", "diamond/Bottom.java");

        member(base, "run", "diamond/Base.java", 3, 5);
        member(left, "run", "diamond/Left.java", 3, 5);
        member(right, "run", "diamond/Right.java", 3, 5);
        member(bottom, "run", "diamond/Bottom.java", 3, 5);

        extendsTo(model, left, base);
        extendsTo(model, right, base);
        extendsTo(model, bottom, left);
        extendsTo(model, bottom, right);
        return model;
    }

    /** A type of the diamond model, with its file and its package. */
    private static TypeNode diamondType(SystemModel model,
                                         PackageNode pkg,
                                         String name,
                                         String file) {
        TypeNode type = new TypeNode("com.example.diamond." + name, name,
                TypeKind.CLASS, false, pkg, file, 1, 40);
        model.addType(type);
        pkg.addType(type);
        return type;
    }

    /** A rule that fires on every method of three lines or more. */
    public static List<Rule> methodRule() {
        String yaml = """
                rules:
                  - id: INHERITANCE_TEST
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

    /** A type of the model, with its file and its package. */
    private static TypeNode type(SystemModel model,
                                 PackageNode pkg,
                                 String name,
                                 TypeKind kind,
                                 boolean isAbstract,
                                 String file) {
        TypeNode type = new TypeNode("com.example.core." + name, name,
                kind, isAbstract, pkg, file, 1, 40);
        model.addType(type);
        pkg.addType(type);
        return type;
    }

    /** A member of a type. */
    private static void member(TypeNode owner, String name, String file, int from, int to) {
        int lines = to - from + 1;
        owner.addMember(new BehaviouralNode(owner.fqn() + "." + name, name,
                owner, owner.owningPackage(), file, from, to,
                1, lines, lines, false, false, true));
    }

    /** The relation of inheritance between two types. */
    private static void extendsTo(SystemModel model, TypeNode subType, TypeNode superType) {
        subType.addSuperType(superType);
        superType.addSubType(subType);
        model.addRelation(new Relation(RelationKind.INHERIT, subType, superType));
    }
}
