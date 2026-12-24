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
import io.github.maijunsec.archanalyzer.core.model.Relation;
import io.github.maijunsec.archanalyzer.core.model.RelationKind;
import io.github.maijunsec.archanalyzer.core.model.StructuralNode;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Two modules of a package may hold a member of the same name.
 *
 * <p>The package is the directory the modules live in, and two modules of it
 * may hold a function of the same name and the same number of parameters, or
 * a global variable of the same name. The qualified name of such a member
 * was the bare name of it, so the model could hold only one of the two: the
 * one that was registered first, and the other one was gone.
 *
 * <p>The qualified name of a member that a module holds carries the path of
 * the module now, so the model holds every one of them, and a call reaches
 * the member of the module it names.
 */
class PythonModuleMemberTest {

    /** The sample: two modules of a package that hold the same names. */
    private static final Path SAMPLE = Path.of("src", "test", "resources", "modulemember");

    private SystemModel model() {
        return new PythonFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    /** The member of the model that has the given qualified name. */
    private BehaviouralNode member(SystemModel model, String fqn) {
        for (PackageNode pkg : model.packages()) {
            for (BehaviouralNode candidate : pkg.members()) {
                if (candidate.fqn().equals(fqn)) {
                    return candidate;
                }
            }
        }
        throw new AssertionError("the model holds no member " + fqn);
    }

    /** The global variable of the model that has the given qualified name. */
    private StructuralNode global(SystemModel model, String fqn) {
        for (PackageNode pkg : model.packages()) {
            for (StructuralNode candidate : pkg.fields()) {
                if (candidate.fqn().equals(fqn)) {
                    return candidate;
                }
            }
        }
        throw new AssertionError("the model holds no global " + fqn);
    }

    /** Whether the model holds the relation between the two members. */
    private boolean hasRelation(SystemModel model, RelationKind kind, String from, String to) {
        for (Relation relation : model.relations()) {
            if (relation.kind() == kind
                    && relation.source().fqn().equals(from)
                    && relation.target().fqn().equals(to)) {
                return true;
            }
        }
        return false;
    }

    @Test
    @DisplayName("the functions of two modules of a package are both held")
    void theFunctionsOfTwoModulesAreBothHeld() {
        SystemModel model = model();

        // The two modules hold a function of the same name and the same
        // number of parameters. The qualified name of the function carries
        // the path of the module it lives in, so the model holds both.
        member(model, "data.alpha::build(1)");
        member(model, "data.beta::build(1)");
        member(model, "data.alpha::make(0)");
        member(model, "data.beta::make(0)");
    }

    @Test
    @DisplayName("the call without a receiver reaches the function of the own module")
    void theCallWithoutAReceiverReachesTheFunctionOfTheOwnModule() {
        SystemModel model = model();

        // "build(2)" reaches the module level of Python, and the module of
        // the caller comes first: the call of the first module reaches the
        // function of that module, and not the one of the other.
        assertTrue(hasRelation(model, RelationKind.CALL,
                        "data.alpha::make(0)", "data.alpha::build(1)"),
                "the call did not reach the function of the own module");
        assertTrue(!hasRelation(model, RelationKind.CALL,
                        "data.alpha::make(0)", "data.beta::build(1)"),
                "the call reached the function of the other module");
        assertTrue(hasRelation(model, RelationKind.CALL,
                        "data.beta::make(0)", "data.beta::build(1)"),
                "the call did not reach the function of the own module");
    }

    @Test
    @DisplayName("the call on a module reaches the function of that module")
    void theCallOnAModuleReachesTheFunctionOfThatModule() {
        SystemModel model = model();

        // "alpha.build(1)" calls the function of the module "alpha", and
        // "beta.build(1)" the one of the module "beta".
        assertTrue(hasRelation(model, RelationKind.CALL,
                        "data.app::run(0)", "data.alpha::build(1)"),
                "the call did not reach the function of the module");
        assertTrue(hasRelation(model, RelationKind.CALL,
                        "data.app::run(0)", "data.beta::build(1)"),
                "the call did not reach the function of the module");
    }

    @Test
    @DisplayName("the globals of two modules of a package are both held")
    void theGlobalsOfTwoModulesAreBothHeld() {
        SystemModel model = model();

        // The two modules hold a global variable of the same name, and the
        // model holds both of them.
        global(model, "data.alpha::LIMIT");
        global(model, "data.beta::LIMIT");
    }

    @Test
    @DisplayName("the global the body reads is the one of the own module")
    void theGlobalTheBodyReadsIsTheOneOfTheOwnModule() {
        SystemModel model = model();

        // The body of the function reads the global of its own module, and
        // the two modules hold a global of the same name.
        assertTrue(hasRelation(model, RelationKind.GLOBAL_ACCESS,
                        "data.alpha::build(1)", "data.alpha::LIMIT"),
                "the read did not reach the global of the own module");
        assertTrue(hasRelation(model, RelationKind.GLOBAL_ACCESS,
                        "data.beta::build(1)", "data.beta::LIMIT"),
                "the read did not reach the global of the own module");
    }

    @Test
    @DisplayName("the package holds the members of every module of it")
    void thePackageHoldsTheMembersOfEveryModuleOfIt() {
        SystemModel model = model();

        // The package is the directory the modules live in, and it holds the
        // free functions and the globals of all of them: five functions and
        // two globals.
        PackageNode data = model.packageByFqn("data").orElseThrow();
        assertEquals(5, data.members().size(),
                "the free functions of the package: " + data.members());
        assertEquals(2, data.fields().size(),
                "the globals of the package: " + data.fields());
    }
}
