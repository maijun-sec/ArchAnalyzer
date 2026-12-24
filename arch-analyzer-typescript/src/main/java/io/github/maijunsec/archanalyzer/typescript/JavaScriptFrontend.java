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

import java.util.Set;

/**
 * The JavaScript frontend: reads the sources of a JavaScript project with the
 * compiler of TypeScript and projects them onto the language-agnostic core
 * model.
 *
 * <p>JavaScript is read with the same compiler as TypeScript, with the
 * checking of JavaScript turned on: the types of the sources are the ones
 * the compiler infers from the annotations of the documentation and from the
 * values themselves. A JavaScript source states its types nowhere else, so
 * the compiler is the only one who knows them.
 *
 * <p>The reading itself is shared with the other dialects of the language and
 * lives in {@link TypeScriptDialectFrontend}; this frontend says which
 * dialect it is and where its rules are.
 */
public final class JavaScriptFrontend extends TypeScriptDialectFrontend {

    /** The files that are parsed. */
    private static final Set<String> SOURCE_EXTENSIONS = Set.of(".js", ".mjs", ".cjs", ".jsx");

    @Override
    public String languageId() {
        return "javascript";
    }

    @Override
    public String displayName() {
        return "JavaScript (TypeScript compiler)";
    }

    @Override
    protected String mode() {
        return "javascript";
    }

    @Override
    protected Set<String> sourceExtensions() {
        return SOURCE_EXTENSIONS;
    }

    @Override
    protected String ruleResource() {
        return "/rules/javascript-flaws.yml";
    }
}
