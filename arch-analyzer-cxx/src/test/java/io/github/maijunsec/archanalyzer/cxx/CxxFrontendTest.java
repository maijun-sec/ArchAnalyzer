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

package io.github.maijunsec.archanalyzer.cxx;

import io.github.maijunsec.archanalyzer.core.frontend.ParseRequest;
import io.github.maijunsec.archanalyzer.core.model.BehaviouralNode;
import io.github.maijunsec.archanalyzer.core.model.PackageNode;
import io.github.maijunsec.archanalyzer.core.model.StructuralNode;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** End to end test of the C and C++ frontend. */
class CxxFrontendTest {

    @Test
    void parsesTheSample() {
        ClangFrontend frontend = new ClangFrontend();
        SystemModel model = frontend.parse(ParseRequest.ofSources(
                List.of(Path.of("src", "test", "resources", "sample"))));

        System.out.println("MODEL packages=" + model.packages().size()
                + " types=" + model.types().size());
        for (PackageNode pkg : model.packages()) {
            System.out.println("  package " + pkg.kind() + " " + pkg.fqn());
        }
        for (TypeNode type : model.types()) {
            System.out.println("  type " + type.kind() + " " + type.fqn()
                    + " abstract=" + type.isAbstract()
                    + " lines=" + type.startLine() + "-" + type.endLine()
                    + " supers=" + type.superTypes().size());
            for (StructuralNode field : type.fields()) {
                System.out.println("    field " + field.simpleName()
                        + " static=" + field.isStatic());
            }
            for (BehaviouralNode member : type.members()) {
                System.out.println("    method " + member.simpleName()
                        + " complexity=" + member.cyclomaticComplexity()
                        + " loc=" + member.loc() + " nloc=" + member.nloc()
                        + " public=" + member.isPublic()
                        + " static=" + member.isStatic()
                        + " calls=" + member.calledMethods()
                        + " foreign=" + member.accessesForeignData());
            }
        }
        System.out.println("MODEL relations=" + model.relations().size());

        assertFalse(model.types().isEmpty(), "the sample declares a class");
        assertTrue(model.types().stream().anyMatch(t -> t.fqn().endsWith("Greeter")),
                "the sample declares demo::Greeter");
    }
}
