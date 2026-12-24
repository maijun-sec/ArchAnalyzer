/*
 * Copyright (c) 2026 maijun
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to
 * deal in the Software without restriction, including without limitation the
 * rights to use, copy, modify, merge, publish, distribute, sublicense, and/or
 * sell copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in
 * all copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN
 * THE SOFTWARE.
 */
package io.github.maijunsec.archanalyzer.python;

import io.github.maijunsec.archanalyzer.core.frontend.ParseRequest;
import io.github.maijunsec.archanalyzer.core.model.Relation;
import io.github.maijunsec.archanalyzer.core.model.RelationKind;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A name that an import binds stands for the name it was given.
 *
 * <p>An import may bind a name to another name: "import parser_mod as
 * parser" binds the name "parser" to the module "parser_mod", and "from
 * email import _header_value_parser as parser" binds the name "parser" to
 * the module "email._header_value_parser". The frontend looked the name up
 * by the name it was written with, and the member the name names was not
 * found: the call reached nothing at all.
 *
 * <p>The module of a receiver is the module the import names, and the rest
 * of the receiver names the members of it: "sys.platform" names the member
 * "platform" of the module "sys", and not the module "platform" of the
 * project.
 *
 * <p>Three more facts of the language belong to the same round: a module
 * may give an attribute to a class of its own, a class may have an ancestor
 * the model does not hold, and the receiver of a call may name a module of a
 * package.
 */
class PythonImportAliasTest {

    /** The sample: the names that an import binds and the members they name. */
    private static final Path SAMPLE = Path.of("src", "test", "resources", "aliasmodule");

    private SystemModel model() {
        return new PythonFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    private boolean hasRelation(SystemModel model, RelationKind kind,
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

    private List<String> relations(SystemModel model) {
        return model.relations().stream()
                .map(relation -> relation.kind() + " " + relation.source().fqn()
                        + " -> " + relation.target().fqn())
                .toList();
    }

    private boolean reachesType(SystemModel model, String source, String type) {
        for (Relation relation : model.relations()) {
            if (relation.source().fqn().equals(source)
                    && relation.target().fqn().startsWith(type)) {
                return true;
            }
        }
        return false;
    }

    @Test
    @DisplayName("the call reaches the member of the module the import names")
    void theCallReachesTheMemberOfTheModuleTheImportNames() {
        SystemModel model = model();

        // "parser.quote_string(value)" calls the function of the module
        // "parser_mod", and the import binds the name "parser" to that
        // module.
        assertTrue(hasRelation(model, RelationKind.CALL,
                        "holder::use(1)", "parser_mod::quote_string(1)"),
                "the call of the function of the module: " + relations(model));
    }

    @Test
    @DisplayName("the call builds the class of the module the import names")
    void theCallBuildsTheClassOfTheModuleTheImportNames() {
        SystemModel model = model();

        // "parser.TokenList()" builds the class of the module "parser_mod",
        // and the model holds that class.
        assertTrue(reachesType(model, "holder::build(0)", "_root.TokenList"),
                "the class of the module: " + relations(model));
        assertTrue(hasRelation(model, RelationKind.CALL,
                        "holder::build(0)", "_root.TokenList.__init__(0)"),
                "the call of the class of the module: " + relations(model));
    }

    @Test
    @DisplayName("the member of a module outside the project is no gap")
    void theMemberOfAModuleOutsideTheProjectIsNoGap() {
        SystemModel model = model();

        // "_sys.platform.startswith(...)" reaches a member of the module
        // "sys", which is not one of the project: the model holds no
        // member of it, and its absence is not a gap in the model.
        assertTrue(model.unresolvedSamples().stream()
                        .noneMatch(sample -> "startswith".equals(sample.symbol())),
                "the member of the module outside the project: "
                        + model.unresolvedSamples());
    }

    @Test
    @DisplayName("the call reaches the member of a module of a package")
    void theCallReachesTheMemberOfAModuleOfAPackage() {
        SystemModel model = model();

        // "pkg.mod.helper(value)" calls the function of the module "pkg.mod",
        // and the import binds the name "pkg" to the package "pkg".
        assertTrue(hasRelation(model, RelationKind.CALL,
                        "holder::use_module(1)", "pkg.mod::helper(1)"),
                "the call of the function of the module of a package: "
                        + relations(model));
    }

    @Test
    @DisplayName("the member of an attribute of a class is no gap")
    void theMemberOfAnAttributeOfAClassIsNoGap() {
        SystemModel model = model();

        // "Thing.LIMIT.format()" calls a member of a string, and the model
        // holds no member of the standard library: the call is not a gap in
        // the model.
        assertTrue(hasRelation(model, RelationKind.ACCESS,
                        "holder::use_attribute(0)", "pkg.Thing.LIMIT"),
                "the attribute of the class: " + relations(model));
        assertTrue(model.unresolvedSamples().stream()
                        .noneMatch(sample -> "format".equals(sample.symbol())),
                "the member of the attribute of the class: "
                        + model.unresolvedSamples());
    }

    @Test
    @DisplayName("the constant that the module gives to the class is its attribute")
    void theConstantThatTheModuleGivesToTheClassIsItsAttribute() {
        SystemModel model = model();

        // "Marker.LIMIT = 10" gives the attribute "LIMIT" to the class
        // "Marker", and the read of "self.LIMIT" reaches it.
        assertTrue(hasRelation(model, RelationKind.ACCESS,
                        "_root.Marker.read(0)", "_root.Marker.LIMIT"),
                "the constant did not become an attribute of the class: "
                        + relations(model));
    }

    @Test
    @DisplayName("the member of an ancestor the model does not hold is no gap")
    void theMemberOfAnAncestorTheModelDoesNotHoldIsNoGap() {
        SystemModel model = model();

        // "super().total" reads the attribute of an ancestor of the class,
        // and the model does not hold that ancestor: the model does not
        // miss the attribute.
        assertTrue(model.unresolvedSamples().stream()
                        .noneMatch(sample -> "total".equals(sample.symbol())),
                "the member of the ancestor: " + model.unresolvedSamples());
    }
}
