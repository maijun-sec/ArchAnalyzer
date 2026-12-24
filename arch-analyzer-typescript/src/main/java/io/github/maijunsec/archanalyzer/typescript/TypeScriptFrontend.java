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
 * The TypeScript frontend: reads the sources of a TypeScript project with the
 * compiler of TypeScript and projects them onto the language-agnostic core
 * model.
 *
 * <p>This frontend is the first one that is not written in Java, and that is
 * exactly the point of the design. The core knows the intermediate model and
 * nothing else; a frontend that writes that model may be written in any
 * language, as long as it writes the same form. The extractor here is a
 * program of Node, and the model it produces is read by the core like the
 * model of any other frontend.
 *
 * <p>The mapping onto the model is the following.
 *
 * <ul>
 *   <li>a directory becomes a package, the same way it does in C and C++;</li>
 *   <li>a class becomes a type, an interface becomes an interface and an
 *       enum becomes an enum;</li>
 *   <li>a type alias that writes the type out becomes a type of its own,
 *       and one that names a type that is named elsewhere is expanded into
 *       that type, the way a typedef of C is expanded;</li>
 *   <li>a field of a class, and a parameter of a constructor that declares a
 *       property, become attributes;</li>
 *   <li>a method, a constructor, an accessor and a class property that holds
 *       a function become members;</li>
 *   <li>a base class becomes an inheritance edge;</li>
 *   <li>a call becomes a call edge and an attribute access becomes a data
 *       access.</li>
 * </ul>
 *
 * <p>The reading itself is shared with the other dialects of the language and
 * lives in {@link TypeScriptDialectFrontend}; this frontend says which
 * dialect it is and where its rules are.
 */
public final class TypeScriptFrontend extends TypeScriptDialectFrontend {

    /** The files that are parsed. */
    private static final Set<String> SOURCE_EXTENSIONS = Set.of(".ts", ".tsx");

    @Override
    public String languageId() {
        return "typescript";
    }

    @Override
    public String displayName() {
        return "TypeScript (TypeScript compiler)";
    }

    @Override
    protected String mode() {
        return "typescript";
    }

    @Override
    protected Set<String> sourceExtensions() {
        return SOURCE_EXTENSIONS;
    }

    @Override
    protected String ruleResource() {
        return "/rules/typescript-flaws.yml";
    }
}
