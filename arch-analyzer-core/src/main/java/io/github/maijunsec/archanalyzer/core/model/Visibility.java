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
 * The visibility of a member or of an attribute.
 *
 * <p>The set is the union of the access levels the supported languages use, so
 * that a single definition, for example "the number of public attributes",
 * stays meaningful across frontends. A language that has no access levels at
 * all, such as JavaScript, reports {@link #PUBLIC} for the members of a class,
 * because the language hides nothing, and {@link #PACKAGE} for the
 * declarations at the file scope, because the language binds those to the
 * file that holds them.
 *
 * <p>The frontend decides the level, because only the frontend knows the
 * access rules of the language it reads. The core uses it for the measures of
 * encapsulation: how much of a type is visible from the outside.
 */
public enum Visibility {

    /** Visible to everyone. */
    PUBLIC,

    /** Visible to the subclasses of the owner and to the package of the owner. */
    PROTECTED,

    /** Visible to the package of the owner only. */
    PACKAGE,

    /** Visible to the owner only. */
    PRIVATE;

    /**
     * Whether the member can be reached from outside the package of its owner.
     *
     * <p>A protected member can: a subclass that lives in another package
     * reaches it.
     */
    public boolean isVisibleOutsidePackage() {
        return this == PUBLIC || this == PROTECTED;
    }

    /**
     * The visibility named by the contract.
     *
     * @param name the name of the level, or null
     * @return the level, or {@link #PACKAGE} when the name is unknown
     */
    public static Visibility parse(String name) {
        if (name != null) {
            for (Visibility candidate : values()) {
                if (candidate.name().equalsIgnoreCase(name.trim())) {
                    return candidate;
                }
            }
        }
        return PACKAGE;
    }
}
