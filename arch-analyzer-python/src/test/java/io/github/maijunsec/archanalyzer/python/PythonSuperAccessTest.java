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
package io.github.maijunsec.archanalyzer.python;

import io.github.maijunsec.archanalyzer.core.frontend.ParseRequest;
import io.github.maijunsec.archanalyzer.core.model.BehaviouralNode;
import io.github.maijunsec.archanalyzer.core.model.PackageNode;
import io.github.maijunsec.archanalyzer.core.model.ReferenceKind;
import io.github.maijunsec.archanalyzer.core.model.Relation;
import io.github.maijunsec.archanalyzer.core.model.RelationKind;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A read of a member of an ancestor through super was a gap in the model.
 *
 * <p>{@code super().label} reads a member of an ancestor, and the source
 * does not name the ancestor: the frontend looked the name up among the
 * attributes of the ancestors and found none, because a property is a
 * member of the class and not an attribute of it. The read was counted as a
 * gap in the model, and the model does not miss it: the ancestor holds the
 * member.
 *
 * <p>Every read of an ancestor through super was such a gap in the corpus:
 * the names that are read that way are properties.
 */
class PythonSuperAccessTest {

    /** The sample: a class that reads the members of its base through super. */
    private static final Path SAMPLE = Path.of("src", "test", "resources", "superaccess");

    private SystemModel model() {
        return new PythonFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    /** The member of the project with that qualified name. */
    private BehaviouralNode member(SystemModel model, String fqn) {
        for (PackageNode pkg : model.packages()) {
            for (BehaviouralNode member : pkg.members()) {
                if (member.fqn().equals(fqn)) {
                    return member;
                }
            }
        }
        for (TypeNode type : model.types()) {
            for (BehaviouralNode member : type.members()) {
                if (member.fqn().equals(fqn)) {
                    return member;
                }
            }
        }
        throw new AssertionError("the model holds no member " + fqn);
    }

    @Test
    @DisplayName("the read of a member of an ancestor through super is not a gap")
    void theReadOfAMemberOfAnAncestorThroughSuperIsNotAGap() {
        SystemModel model = model();

        // "super().label" reads a property of the base class: the model
        // holds the member, and its absence as an attribute is not a gap
        // in the model.
        assertEquals(0, model.referenceCounts(ReferenceKind.FIELD).unresolved(),
                "unresolved: " + model.unresolvedSamples());
    }

    @Test
    @DisplayName("the read of an attribute of an ancestor is an access of it")
    void theReadOfAnAttributeOfAnAncestorIsAnAccessOfIt() {
        SystemModel model = model();

        // "super().name" reads the attribute of the base class, and the
        // access is recorded against the class that holds it.
        boolean read = false;
        for (Relation relation : model.relations()) {
            if (relation.kind() == RelationKind.ACCESS
                    && relation.source().fqn().equals("data.Derived.describe(0)")
                    && relation.target().fqn().equals("data.Base.name")) {
                read = true;
            }
        }
        assertTrue(read, "the read of the attribute of the base class");
    }

    @Test
    @DisplayName("the read of a property of an ancestor is not an access of data")
    void theReadOfAPropertyOfAnAncestorIsNotAnAccessOfData() {
        SystemModel model = model();

        // A property is a member of the class and not data of it: the read
        // is resolved, and only the attribute is an access of data.
        BehaviouralNode describe = member(model, "data.Derived.describe(0)");
        assertEquals(Set.of("data.Base#name"), describe.accessesOwnData(),
                "the data accesses: " + describe.accessesOwnData());
        assertEquals(Set.of(), describe.accessesForeignData(),
                "the foreign data accesses: " + describe.accessesForeignData());
    }
}
