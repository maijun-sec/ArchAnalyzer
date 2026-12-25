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
import io.github.maijunsec.archanalyzer.core.model.ReferenceKind;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The names that stand for a module of the project
 *
 * <p>A module may bind a name to a module of the project: "ET =
 * import_fresh_module('xml.etree.ElementTree')" binds the name "ET" to the
 * module "xml.etree.ElementTree", and the name "ET.Element" names the class
 * "Element" of that module. The value that a name is bound to may be the
 * name of another one, and a body that declares a name global binds it to
 * the value it gives it. The model held no class for the base class, and
 * the base class was a gap of the model.
 */
class PythonModuleAliasTest {

    /** The sample: the names that stand for a module of the project. */
    private static final Path SAMPLE = Path.of("src", "test", "resources",
            "r74modalias");

    private SystemModel model() {
        return new PythonFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    @Test
    @DisplayName("the base class of a module that a name stands for is no gap")
    void theBaseClassOfAModuleThatANameStandsForIsNoGap() {
        SystemModel model = model();

        // "mod = load('shop.base')" binds the name "mod" to the module
        // "shop.base", and "class Derived(mod.Base)" derives from the class
        // "Base" of that module: the base class is not a gap.
        assertEquals(List.of(),
                model.unresolvedSamples().stream()
                        .map(gap -> gap.kind() + ":" + gap.symbol())
                        .toList(),
                "gaps: " + model.unresolvedSamples());
        assertEquals(0, model.referenceCounts(ReferenceKind.INHERIT).unresolved(),
                "unresolved: " + model.unresolvedSamples());
        assertTrue(model.typeByFqn("_root.Derived").orElseThrow()
                        .superTypes().stream()
                        .anyMatch(type -> type.fqn().equals("shop.Base")),
                "the class does not derive from the class of the module");
    }

    @Test
    @DisplayName("the name that a body binds globally is no gap")
    void theNameThatABodyBindsGloballyIsNoGap() {
        SystemModel model = model();

        // "global other" makes the name "other" a name of the module, and
        // the body binds it to the module "shop.base". The name of the
        // module reaches the class of the module, and the base class of
        // "Derived2" is not a gap.
        assertEquals(2, model.referenceCounts(ReferenceKind.INHERIT).total(),
                "the sample holds no base class: "
                        + model.referenceCounts(ReferenceKind.INHERIT));
        assertEquals(0, model.referenceCounts(ReferenceKind.INHERIT).unresolved(),
                "unresolved: " + model.unresolvedSamples());
        assertTrue(model.typeByFqn("_root.Derived2").orElseThrow()
                        .superTypes().stream()
                        .anyMatch(type -> type.fqn().equals("shop.Base")),
                "the class does not derive from the class of the module");
    }

    @Test
    @DisplayName("the method that the language writes on every object is no gap")
    void theMethodThatTheLanguageWritesOnEveryObjectIsNoGap() {
        SystemModel model = model();

        // "element.__setstate__(state)" calls the method that the language
        // writes on every object since Python 3.11: "object.__setstate__".
        // The project does not write it, so the model does not miss it, and
        // the call is not counted.
        assertEquals(List.of(),
                model.unresolvedSamples().stream()
                        .filter(sample -> "__setstate__".equals(sample.symbol()))
                        .map(sample -> sample.kind() + ":" + sample.symbol())
                        .toList(),
                "gaps: " + model.unresolvedSamples());
        // The call of the language is not counted: the sample holds one
        // call, the one that loads the module.
        assertEquals(1, model.referenceCounts(ReferenceKind.CALL).total(),
                "the sample holds no call: "
                        + model.referenceCounts(ReferenceKind.CALL));
    }
}
