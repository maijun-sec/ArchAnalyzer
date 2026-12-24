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

package io.github.maijunsec.archanalyzer.core.metrics;

import io.github.maijunsec.archanalyzer.core.metrics.impl.PackageShapeMetrics;
import io.github.maijunsec.archanalyzer.core.model.BehaviouralNode;
import io.github.maijunsec.archanalyzer.core.model.PackageNode;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeKind;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * A parameter whose type is not known is not part of a data clump.
 *
 * <p>The list of the parameter types keeps the arity of the signature, so a
 * parameter whose type the frontend does not know is a null entry - or an
 * empty one, when the frontend writes the type as the source wrote it. Such
 * an entry says nothing about the shape of the data: three members that take
 * the same three parameters whose types are unknown carry no clump, and the
 * measure must not report one.
 */
class UnknownParameterTypeTest {

    private MetricContext context;
    private TypeNode unknown;
    private TypeNode blank;
    private TypeNode knownFirst;
    private TypeNode knownSecond;
    private TypeNode knownThird;

    @BeforeEach
    void setUp() {
        SystemModel model = new SystemModel("test");
        PackageNode pkg = new PackageNode("p", "p", PackageNode.Kind.PACKAGE, null, null, -1, -1);
        model.addPackage(pkg);

        unknown = type(model, pkg, "Unknown");
        member(unknown, "m").setParameterTypes(java.util.Arrays.asList(null, null, null));
        blank = type(model, pkg, "Blank");
        member(blank, "m").setParameterTypes(List.of("", "", ""));
        // Three owners that carry the same pair of types: that is a clump.
        knownFirst = type(model, pkg, "KnownFirst");
        member(knownFirst, "m").setParameterTypes(List.of("p.Order", "p.Customer"));
        knownSecond = type(model, pkg, "KnownSecond");
        member(knownSecond, "m").setParameterTypes(List.of("p.Order", "p.Customer"));
        knownThird = type(model, pkg, "KnownThird");
        member(knownThird, "m").setParameterTypes(List.of("p.Customer", "p.Order"));

        context = new MetricContext(model);
    }

    private TypeNode type(SystemModel model, PackageNode pkg, String name) {
        TypeNode type = new TypeNode("p." + name, name, TypeKind.CLASS, false, pkg, name + ".java", 1, 3);
        model.addType(type);
        return type;
    }

    private BehaviouralNode member(TypeNode type, String name) {
        BehaviouralNode member = new BehaviouralNode(type.fqn() + "." + name, name, type,
                type.owningPackage(), type.sourceFile(), 1, 3, 1, 3, 3, false, false, true);
        type.addMember(member);
        return member;
    }

    @Test
    @DisplayName("parameters whose type is unknown carry no clump")
    void unknownTypesCarryNoClump() {
        assertEquals(0.0, context.value(new PackageShapeMetrics.ClumpParameters(), unknown), 1e-9);
    }

    @Test
    @DisplayName("parameters whose type is written as nothing carry no clump")
    void blankTypesCarryNoClump() {
        assertEquals(0.0, context.value(new PackageShapeMetrics.ClumpParameters(), blank), 1e-9);
    }

    @Test
    @DisplayName("a pair of types that travels together is still a clump")
    void knownTypesStillFormAClump() {
        assertEquals(1.0, context.value(new PackageShapeMetrics.ClumpParameters(), knownFirst), 1e-9);
        assertEquals(1.0, context.value(new PackageShapeMetrics.ClumpParameters(), knownSecond), 1e-9);
        assertEquals(1.0, context.value(new PackageShapeMetrics.ClumpParameters(), knownThird), 1e-9);
    }
}
