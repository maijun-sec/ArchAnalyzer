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

package io.github.maijunsec.archanalyzer.core.model;

/**
 * The kind of reference a frontend looked for.
 *
 * <p>The five kinds are the five things a frontend has to resolve for the
 * model to be complete: the name of a type, the read of an attribute, the
 * call of a member, the supertype of a type and the read of a global
 * variable. They are told apart because they are resolved in different ways
 * and they fail in different ways, and a completeness figure that mixes them
 * says nothing about where the analysis went wrong.
 */
public enum ReferenceKind {

    /** A type named in a signature, in a field, in a cast or in a body. */
    TYPE("type reference"),

    /** A read or a write of an attribute. */
    FIELD("attribute access"),

    /** A call of a member. */
    CALL("method call"),

    /** The supertype of a type. */
    INHERIT("inheritance"),

    /**
     * A read or a write of a global variable.
     *
     * <p>A global variable belongs to no type: it stands at file scope in a
     * package. The frontend that reads the file is the one that knows it, so
     * it is the one that declares that it looks for these accesses.
     */
    GLOBAL("global access");

    private final String label;

    ReferenceKind(String label) {
        this.label = label;
    }

    /** What the kind is called in a report. */
    public String label() {
        return label;
    }

    /** The kind of that name, or null when the name is not one of them. */
    public static ReferenceKind parse(String name) {
        if (name == null) {
            return null;
        }
        for (ReferenceKind candidate : values()) {
            if (candidate.name().equalsIgnoreCase(name.trim())) {
                return candidate;
            }
        }
        return null;
    }
}
