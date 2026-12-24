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

package io.github.maijunsec.archanalyzer.kotlin;

import io.github.maijunsec.archanalyzer.core.frontend.ParseRequest;
import io.github.maijunsec.archanalyzer.core.model.BehaviouralNode;
import io.github.maijunsec.archanalyzer.core.model.ReferenceKind;
import io.github.maijunsec.archanalyzer.core.model.Relation;
import io.github.maijunsec.archanalyzer.core.model.RelationKind;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests for the constructor that the compiler writes for a class that
 * declares none.
 *
 * <p>The sample of the test carries the four cases that matter: a class
 * that declares no constructor at all, a class that declares a primary
 * constructor, a class whose primary constructor has nothing but default
 * values and a class that declares a secondary constructor. The first one
 * gets the public constructor without parameters that the compiler writes
 * for it, and the other three keep the constructor they declare.
 *
 * <p>The file stands in the root of the sample, so its types belong to the
 * root package of the model.
 */
class KotlinImplicitConstructorTest {

    private static final Path SAMPLE = Path.of("src", "test", "resources", "constructors");

    /** The model of the sample. Reading it again and again is expensive. */
    private static SystemModel model;

    private static synchronized SystemModel model() {
        if (model == null) {
            model = new KotlinFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
        }
        return model;
    }

    @Test
    @DisplayName("a class that declares no constructor has the one the compiler writes")
    void writesTheImplicitConstructor() {
        SystemModel model = model();
        BehaviouralNode constructor = model.typeByFqn("_root.Plain").orElseThrow()
                .memberByFqn("_root.Plain.Plain(0)");
        assertNotNull(constructor, "the class has no constructor");
        assertTrue(constructor.isConstructor());
        assertFalse(constructor.isAccessor());
        assertFalse(constructor.isStatic());
        assertTrue(constructor.isPublic());
        assertEquals(1, constructor.cyclomaticComplexity());
    }

    @Test
    @DisplayName("a class that declares a constructor does not get a second one")
    void doesNotWriteASecondConstructor() {
        SystemModel model = model();
        // The class that declares a primary constructor keeps it.
        assertNull(model.typeByFqn("_root.WithPrimary").orElseThrow()
                .memberByFqn("_root.WithPrimary.WithPrimary(0)"));
        // The class whose primary constructor has nothing but default values
        // keeps it as well: the call that leaves the defaults out reaches
        // the constructor that is written down.
        assertNull(model.typeByFqn("_root.WithDefaults").orElseThrow()
                .memberByFqn("_root.WithDefaults.WithDefaults(0)"));
        // The class that declares a secondary constructor keeps that one.
        assertNull(model.typeByFqn("_root.WithSecondary").orElseThrow()
                .memberByFqn("_root.WithSecondary.WithSecondary(0)"));
        assertNotNull(model.typeByFqn("_root.WithSecondary").orElseThrow()
                .memberByFqn("_root.WithSecondary.WithSecondary(1)"));
    }

    @Test
    @DisplayName("an interface and an object are not created by a call")
    void doesNotWriteTheConstructorOfAnInterfaceOrAnObject() {
        SystemModel model = model();
        assertNull(model.typeByFqn("_root.Service").orElseThrow()
                .memberByFqn("_root.Service.Service(0)"));
        assertNull(model.typeByFqn("_root.Registry").orElseThrow()
                .memberByFqn("_root.Registry.Registry(0)"));
    }

    @Test
    @DisplayName("the call of the implicit constructor reaches it")
    void resolvesTheCallOfTheImplicitConstructor() {
        SystemModel model = model();
        // The five calls of the sample all reach a member of the model: the
        // constructor of the class that declares none is one of them.
        assertEquals(5, model.referenceCounts(ReferenceKind.CALL).total());
        assertEquals(5, model.referenceCounts(ReferenceKind.CALL).resolved());
        assertEquals(0, model.referenceCounts(ReferenceKind.CALL).unresolved());
        assertEquals(0, model.unresolvedReferences());
        assertTrue(hasRelation(model, RelationKind.CALL, "_root.User.build(0)",
                "_root.Plain.Plain(0)"));
    }

    @Test
    @DisplayName("the constructor the compiler writes has no lines of its own")
    void doesNotChangeTheSizeOfTheClass() {
        SystemModel model = model();
        BehaviouralNode constructor = model.typeByFqn("_root.Plain").orElseThrow()
                .memberByFqn("_root.Plain.Plain(0)");
        // The constructor is not written down, so it has no lines and no
        // hashes: the lines of the class stay the lines of the class.
        assertEquals(0, constructor.loc());
        assertEquals(0, constructor.nloc());
        assertTrue(constructor.sourceLineHashes().isEmpty());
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
