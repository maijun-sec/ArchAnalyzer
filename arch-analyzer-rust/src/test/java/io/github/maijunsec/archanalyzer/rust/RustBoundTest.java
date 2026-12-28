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

package io.github.maijunsec.archanalyzer.rust;

import io.github.maijunsec.archanalyzer.core.frontend.ParseRequest;
import io.github.maijunsec.archanalyzer.core.model.ReferenceKind;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
/**
 * A name that a use declaration binds comes from the crate it names.
 *
 * <p>The name is written with a module - <code>inner::PhantomData</code> -
 * and the module is one of the project, but the name is bound by a use
 * declaration of the module to a name of another crate. The frontend read
 * the module of the path and stopped there.
 */
class RustBoundTest {

    /** The sample program. */
    private static final Path SAMPLE = Path.of("src", "test", "resources", "rust", "bound");

    @Test
    void theNameBoundInTheModuleComesFromTheCrateItNames() {
        SystemModel model = new RustFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
        SystemModel.ReferenceCounts types = model.referenceCounts(ReferenceKind.TYPE);
        assertEquals(1, types.total(),
                "the name of another crate is a reference of the model: " + types);
        assertEquals(0, types.unresolved(),
                "the name bound in the module comes from another crate: " + types);
    }
}