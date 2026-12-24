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
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * A read of an attribute that a class answers at run time was a gap in the
 * model.
 *
 * <p>A class that defines {@code __getattr__} answers every name that is
 * asked of it: the attributes it holds at run time are not written down in
 * the source, and the model holds none of them. The frontend looked for the
 * name among the attributes of the class and found none, so the read was
 * counted as a gap in the model - and the model does not miss it: the class
 * holds the attribute, the source does not say which one.
 *
 * <p>The stand-in of the Cython module is the shape a real project has: the
 * module binds the name of a module that is not there to a class that
 * answers every name, and the annotations of the compiled source name the
 * types of that module.
 */
class PythonDynamicAttributeClassTest {

    /** The sample: two classes that answer every attribute name. */
    private static final Path SAMPLE = Path.of("src", "test", "resources", "dynattr");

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
    @DisplayName("the read of an attribute the class answers at run time is not a gap")
    void theReadOfAnAttributeTheClassAnswersAtRunTimeIsNotAGap() {
        SystemModel model = model();

        // The class holds the attribute at run time, and the model holds no
        // field for it: its absence is not a gap in the model.
        assertEquals(0, model.referenceCounts(ReferenceKind.FIELD).unresolved(),
                "unresolved: " + model.unresolvedSamples());
    }

    @Test
    @DisplayName("the read is a data access of the class that answers every name")
    void theReadIsADataAccessOfTheClassThatAnswersEveryName() {
        SystemModel model = model();

        // "proxy.missing" reads the state of the proxy, and the proxy is an
        // object of the class that answers every name.
        BehaviouralNode read = member(model, "data.app::read(1)");
        assertEquals(Set.of("data.Proxy#missing"), read.accessesForeignData(),
                "the data accesses: " + read.accessesForeignData());
    }

    @Test
    @DisplayName("the name of a type of the module that is not there is not a gap")
    void theNameOfATypeOfTheModuleThatIsNotThereIsNotAGap() {
        SystemModel model = model();

        // "cython.Py_ssize_t" names a type of the Cython module: the module
        // binds the name to the stand-in that answers every name, and the
        // model holds no field for the type it names.
        BehaviouralNode annotate = member(model, "data.cy::annotate(0)");
        assertEquals(Set.of("data.fake_cython#Py_ssize_t"),
                annotate.accessesForeignData(),
                "the data accesses: " + annotate.accessesForeignData());
    }
}
