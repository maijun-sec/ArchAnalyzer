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

import io.github.maijunsec.archanalyzer.core.frontend.ParseRequest;
import io.github.maijunsec.archanalyzer.core.model.BehaviouralNode;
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
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * The extractor states the access level of the members and of the
 * attributes, and the type that a member gives back.
 *
 * <p>TypeScript states the access level of a member with a keyword, so the
 * keyword is the fact: a member that states "public" is public, a member
 * that states "private" is private, and a member that states no keyword is
 * public as well, because that is the default of the language.
 *
 * <p>The type that a member gives back is a fact of its own, because a
 * returned type is a dependency of the member just as much as the type of
 * a parameter is. A type that the project does not hold is not guessed.
 */
class TypeScriptVisibilityTest {

    private static final Path SAMPLE = Path.of("src", "test", "resources", "sample");

    private SystemModel model() {
        return new TypeScriptFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    @Test
    @DisplayName("a member that states the public keyword is public")
    void statesThePublicMembers() {
        SystemModel model = model();
        assertEquals(Visibility.PUBLIC,
                member(model, "shop.OrderService.register(2)").visibility());
        assertEquals(Visibility.PUBLIC,
                member(model, "healthy.Counter.getCount(0)").visibility());
    }

    @Test
    @DisplayName("a member that states the private keyword is private")
    void statesThePrivateMembers() {
        SystemModel model = model();
        assertEquals(Visibility.PRIVATE,
                member(model, "healthy.Counter.increment(0)").visibility());
    }

    @Test
    @DisplayName("an attribute states the access level as well")
    void statesTheAttributes() {
        SystemModel model = model();
        assertEquals(Visibility.PRIVATE,
                field(model, "healthy.Counter", "count").visibility());
        assertEquals(Visibility.PUBLIC,
                field(model, "shop.Product", "sku").visibility());
    }

    @Test
    @DisplayName("a member that states no keyword is public, the default of the language")
    void statesTheDefaultMembers() {
        SystemModel model = model();
        assertEquals(Visibility.PUBLIC,
                member(model, "shop.Product.inStock(0)").visibility());
    }

    @Test
    @DisplayName("the type a member gives back is a fact of its own")
    void statesTheReturnedTypes() {
        SystemModel model = model();
        // The function builds a customer of the shop, so it gives one back.
        assertEquals("shop.Customer",
                packageMember(model, "_root.buildCustomer(2)").returnTypeFqn());
        // A type that is not a type of the project is not guessed.
        assertNull(member(model, "shop.PriceCalculator.priceOf(3)").returnTypeFqn());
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

    private static BehaviouralNode packageMember(SystemModel model, String fqn) {
        for (PackageNode pkg : model.packages()) {
            for (BehaviouralNode candidate : pkg.members()) {
                if (candidate.fqn().equals(fqn)) {
                    return candidate;
                }
            }
        }
        throw new AssertionError("the model has no member " + fqn);
    }

    private static StructuralNode field(SystemModel model, String typeFqn, String name) {
        return model.typeByFqn(typeFqn).orElseThrow().fields().stream()
                .filter(candidate -> candidate.simpleName().equals(name))
                .findFirst()
                .orElseThrow(() -> new AssertionError(
                        "the type " + typeFqn + " has no attribute " + name));
    }
}
