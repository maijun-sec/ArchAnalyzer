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

package io.github.maijunsec.archanalyzer.java;

import io.github.maijunsec.archanalyzer.core.frontend.ParseRequest;
import io.github.maijunsec.archanalyzer.core.model.BehaviouralNode;
import io.github.maijunsec.archanalyzer.core.model.Relation;
import io.github.maijunsec.archanalyzer.core.model.RelationKind;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The constructs of Java that the frontend used to skip are read now.
 *
 * <p>A method reference is a call without a call expression, a constructor
 * of a record can be a compact one, an initializer block is a member of its
 * own, the pattern of an instanceof narrows a value to a type, the resource
 * of a try block is closed without the source saying so, and the guard of a
 * pattern switch is a decision of its own.
 */
class JavaConstructsTest {

    private static final Path CONSTRUCTS = Path.of("src", "test", "resources", "constructs");

    private static SystemModel model() {
        return new JavaParserFrontend().parse(ParseRequest.ofSources(List.of(CONSTRUCTS)));
    }

    @Test
    @DisplayName("the initializer blocks of a type are members of their own")
    void readsTheInitializerBlocks() {
        SystemModel model = model();
        TypeNode warehouse = model.typeByFqn("com.example.constructs.Warehouse").orElseThrow();

        BehaviouralNode staticBlock = warehouse.memberByFqn("com.example.constructs.Warehouse.static_initializer()");
        assertNotNull(staticBlock, "the static initializer is not a member");
        assertTrue(staticBlock.isStatic(), "the static initializer is not static");
        assertTrue(hasRelation(model, RelationKind.CALL,
                        "com.example.constructs.Warehouse.static_initializer()",
                        "com.example.constructs.Item.Item(java.lang.String)"),
                "the static initializer does not build the item it stores");

        BehaviouralNode instanceBlock = warehouse.memberByFqn("com.example.constructs.Warehouse.instance_initializer()");
        assertNotNull(instanceBlock, "the instance initializer is not a member");
        assertTrue(hasRelation(model, RelationKind.ACCESS,
                        "com.example.constructs.Warehouse.instance_initializer()",
                        "com.example.constructs.Warehouse.lead"),
                "the instance initializer does not write the leading item");
    }

    @Test
    @DisplayName("the compact constructor of a record is a constructor")
    void readsTheCompactConstructor() {
        SystemModel model = model();
        TypeNode money = model.typeByFqn("com.example.constructs.Money").orElseThrow();
        BehaviouralNode constructor = money.memberByFqn("com.example.constructs.Money.Money(int,java.lang.String)");
        assertNotNull(constructor, "the compact constructor is not a member");
        assertTrue(constructor.isConstructor(), "the compact constructor is not a constructor");
        assertEquals(2, constructor.cyclomaticComplexity(),
                "the check of the compact constructor is not a decision");
    }

    @Test
    @DisplayName("a method reference is a call")
    void readsTheMethodReference() {
        SystemModel model = model();
        assertTrue(hasRelation(model, RelationKind.CALL,
                        "com.example.constructs.Warehouse.nameOf()",
                        "com.example.constructs.Item.getName()"),
                "the method reference is not a call");
    }

    @Test
    @DisplayName("a constructor reference is a call")
    void readsTheConstructorReference() {
        SystemModel model = model();
        assertTrue(hasRelation(model, RelationKind.CALL,
                        "com.example.constructs.Warehouse.fresh()",
                        "com.example.constructs.Item.Item(java.lang.String)"),
                "the constructor reference is not a call");
    }

    @Test
    @DisplayName("the pattern of an instanceof is a dependency")
    void readsTheInstanceOfPattern() {
        SystemModel model = model();
        assertTrue(hasRelation(model, RelationKind.REFER,
                        "com.example.constructs.Warehouse.pick(java.lang.Object)",
                        "com.example.constructs.Item"),
                "the narrowed type is not a dependency");
    }

    @Test
    @DisplayName("the resource of a try block is closed")
    void readsTheResource() {
        SystemModel model = model();
        assertTrue(hasRelation(model, RelationKind.CALL,
                        "com.example.constructs.Warehouse.read()",
                        "com.example.constructs.Stock.close()"),
                "the resource is not closed");
    }

    @Test
    @DisplayName("the pattern of a switch arm is a dependency")
    void readsTheSwitchPattern() {
        SystemModel model = model();
        assertTrue(hasRelation(model, RelationKind.REFER,
                        "com.example.constructs.Warehouse.byKind(java.lang.Object)",
                        "com.example.constructs.Item"),
                "the narrowed type of the switch arm is not a dependency");
    }

    @Test
    @DisplayName("the guard of a pattern switch is a decision")
    void countsTheGuardOfAPatternSwitch() {
        BehaviouralNode byKind = model().typeByFqn("com.example.constructs.Warehouse").orElseThrow()
                .memberByFqn("com.example.constructs.Warehouse.byKind(java.lang.Object)");
        // One base, the arm of the pattern, its guard and the default arm.
        assertEquals(4, byKind.cyclomaticComplexity());
    }

    private static boolean hasRelation(SystemModel model, RelationKind kind,
                                       String source, String target) {
        for (Relation relation : model.relations()) {
            if (relation.kind() == kind
                    && relation.source().fqn().equals(source)
                    && relation.target().fqn().equals(target)) {
                return true;
            }
        }
        return false;
    }
}