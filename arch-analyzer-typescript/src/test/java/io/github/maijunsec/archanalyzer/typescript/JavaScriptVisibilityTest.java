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
package io.github.maijunsec.archanalyzer.typescript;

import io.github.maijunsec.archanalyzer.core.analysis.Analyzer;
import io.github.maijunsec.archanalyzer.core.frontend.ParseRequest;
import io.github.maijunsec.archanalyzer.core.metrics.MetricCalculator;
import io.github.maijunsec.archanalyzer.core.metrics.MetricContext;
import io.github.maijunsec.archanalyzer.core.metrics.MetricRegistry;
import io.github.maijunsec.archanalyzer.core.model.BehaviouralNode;
import io.github.maijunsec.archanalyzer.core.model.ModelEntity;
import io.github.maijunsec.archanalyzer.core.model.PackageNode;
import io.github.maijunsec.archanalyzer.core.model.StructuralNode;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import io.github.maijunsec.archanalyzer.core.model.Visibility;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * The access level of a declaration, read in JavaScript.
 *
 * <p>JavaScript has no access control at all: what the language knows is
 * the scope a declaration lives in, and not who may reach it. A member of a
 * class is read from everywhere the class itself is read, so it is public.
 * A declaration at the file scope is bound to that file, so it stays at the
 * package level. The hash in front of a name is the one access control the
 * language has, and it keeps the field to its class.
 *
 * <p>The number of the public attributes is the measure that tells the
 * difference: a class of JavaScript that keeps its state in plain fields
 * hands it all out, and a measure that reads zero for it would say the
 * opposite.
 */
class JavaScriptVisibilityTest {

    private static final Path SAMPLE = Path.of("src", "test", "resources", "jvisibility");

    /** The measures of the model. */
    private static final MetricRegistry REGISTRY = Analyzer.defaultMetrics();

    private SystemModel model() {
        return new JavaScriptFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    @Test
    @DisplayName("a member of a class is public, because the language hides nothing")
    void statesTheClassMembersAsPublic() {
        SystemModel model = model();

        assertEquals(Visibility.PUBLIC,
                member(model, "shop.Product.constructor(2)").visibility());
        assertEquals(Visibility.PUBLIC,
                member(model, "shop.Product.getLabel(0)").visibility());
        assertEquals(Visibility.PUBLIC,
                member(model, "shop.Product.priceOf(0)").visibility());
    }

    @Test
    @DisplayName("an attribute of a class is public as well")
    void statesTheClassAttributesAsPublic() {
        SystemModel model = model();

        assertEquals(Visibility.PUBLIC,
                field(model, "shop.Product", "sku").visibility());
        assertEquals(Visibility.PUBLIC,
                field(model, "shop.Product", "price").visibility());
        assertEquals(Visibility.PUBLIC,
                field(model, "shop.Product", "count").visibility());
    }

    @Test
    @DisplayName("the hash in front of a name is the one access control the language has")
    void keepsThePrivateFieldPrivate() {
        SystemModel model = model();

        assertEquals(Visibility.PRIVATE,
                field(model, "shop.Product", "#secret").visibility());
    }

    @Test
    @DisplayName("a declaration at the file scope stays at the package level")
    void keepsTheFileScopeDeclarationsAtThePackageLevel() {
        SystemModel model = model();

        assertEquals(Visibility.PACKAGE,
                packageMember(model, "_root.labelOf(1)").visibility());
        assertEquals(Visibility.PACKAGE,
                packageField(model, "_root", "built").visibility());
    }

    @Test
    @DisplayName("the number of the public attributes of a class is not zero")
    void countsThePublicAttributes() {
        SystemModel model = model();
        MetricContext context = new MetricContext(model);
        TypeNode product = model.typeByFqn("shop.Product").orElseThrow();

        // The class keeps four attributes and hands three of them out; the
        // fourth one is behind a hash.
        assertEquals(4.0, measure(context, "NOA", product),
                "the attributes of the class");
        assertEquals(3.0, measure(context, "NPA", product),
                "the public attributes of the class");
    }

    // ---- the members of the model --------------------------------------------

    private static BehaviouralNode member(SystemModel model, String fqn) {
        for (TypeNode type : model.types()) {
            BehaviouralNode found = type.memberByFqn(fqn);
            if (found != null) {
                return found;
            }
        }
        throw new AssertionError("the model has no member " + fqn);
    }

    private static StructuralNode field(SystemModel model, String typeFqn, String name) {
        TypeNode type = model.typeByFqn(typeFqn).orElseThrow();
        for (StructuralNode field : type.fields()) {
            if (field.simpleName().equals(name)) {
                return field;
            }
        }
        throw new AssertionError("the type " + typeFqn + " has no field " + name);
    }

    private static BehaviouralNode packageMember(SystemModel model, String fqn) {
        for (PackageNode pkg : model.packages()) {
            for (BehaviouralNode member : pkg.members()) {
                if (member.fqn().equals(fqn)) {
                    return member;
                }
            }
        }
        throw new AssertionError("the model has no member " + fqn);
    }

    private static StructuralNode packageField(SystemModel model, String packageFqn, String name) {
        PackageNode pkg = model.packageByFqn(packageFqn).orElseThrow();
        for (StructuralNode field : pkg.fields()) {
            if (field.simpleName().equals(name)) {
                return field;
            }
        }
        throw new AssertionError("the package " + packageFqn + " has no field " + name);
    }

    /** The value of one of the measures of the model. */
    private static double measure(MetricContext context, String id, ModelEntity entity) {
        MetricCalculator calculator = REGISTRY.find(id, entity);
        assertNotNull(calculator, "the measure " + id + " is not registered for this entity");
        Object value = context.value(calculator, entity);
        return value instanceof Number number ? number.doubleValue() : Double.NaN;
    }
}
