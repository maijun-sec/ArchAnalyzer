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
 * The wording of a gap in the model.
 *
 * <p>A gap is a reference that a frontend looked for among the symbols of
 * the project and did not find. What was looked for is said by the kind of
 * the reference, so the kind says what the reason is: one vocabulary for all
 * the frontends is what makes the list of the gaps comparable across the
 * languages.
 *
 * <p>The frontends do not write the wording themselves. They name the kind of
 * the reference, and the core turns that into the sentence, so that a missing
 * attribute reads the same in a Java project and in a Go one.
 */
public enum GapReason {

    /** A type named in a signature, in a field, in a cast or in a body. */
    TYPE("the type is not one of the types of the project"),

    /** A read or a write of an attribute. */
    FIELD("the attribute is not one of the attributes of the project"),

    /** A call of a member. */
    CALL("the member is not one of the members of the project"),

    /** The supertype of a type. */
    INHERIT("the supertype is not one of the types of the project"),

    /** A read or a write of a global variable. */
    GLOBAL("the global variable is not one of the variables of the project");

    private final String text;

    GapReason(String text) {
        this.text = text;
    }

    /** The wording of the gap of that kind. */
    public String text() {
        return text;
    }

    /**
     * The reason of that kind of reference.
     *
     * @param kind the kind of the reference, null when it is not known
     * @return the reason, null when the kind is not one of the five
     */
    public static GapReason of(ReferenceKind kind) {
        if (kind == null) {
            return null;
        }
        switch (kind) {
            case TYPE:
                return TYPE;
            case FIELD:
                return FIELD;
            case CALL:
                return CALL;
            case INHERIT:
                return INHERIT;
            case GLOBAL:
                return GLOBAL;
            default:
                return null;
        }
    }
}
