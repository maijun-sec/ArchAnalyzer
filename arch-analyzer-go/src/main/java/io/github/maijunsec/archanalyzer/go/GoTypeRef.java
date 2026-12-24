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

package io.github.maijunsec.archanalyzer.go;

import java.util.List;

/**
 * A type of the Go language, as the source writes it.
 *
 * <p>Go writes the type of everything it declares: a field, a parameter, a
 * result, a conversion and a composite literal all carry one. This class
 * holds that written type together with the parts of it that a name can be
 * looked up in: the named type it mentions and the types of its elements.
 *
 * <p>Only what the source writes is kept. The type of a local variable that
 * can only be inferred from the value it was given - {@code x := f()} - is
 * not written down anywhere, and the frontend does not invent one.
 *
 * <p>A generic type is written with the arguments it is instantiated with,
 * and they are kept apart from the name of the type. The model has no notion
 * of a type parameter, so {@code Stack[int]} is the type {@code Stack}.
 */
final class GoTypeRef {

    /** The shape of a written type. */
    enum Kind {
        /** A named type, written as one name or as a qualified name. */
        NAMED,
        /** A pointer to another type: {@code *T}. */
        POINTER,
        /** A slice: {@code []T}. */
        SLICE,
        /** An array: {@code [N]T}. */
        ARRAY,
        /** A map: {@code map[K]V}. */
        MAP,
        /** A channel: {@code chan T}. */
        CHAN,
        /** A function type: {@code func(...) ...}. */
        FUNC,
        /** An anonymous interface: {@code interface{...}}. */
        INTERFACE,
        /** An anonymous structure: {@code struct{...}}. */
        STRUCT
    }

    private final Kind kind;
    private final String text;
    private final String mentionedName;
    private final String qualifier;
    private final GoTypeRef element;
    private final GoTypeRef key;
    private final GoTypeRef value;
    private final GoTypeRef result;
    private final List<String> typeArguments;

    private GoTypeRef(Kind kind,
                      String text,
                      String mentionedName,
                      String qualifier,
                      GoTypeRef element,
                      GoTypeRef key,
                      GoTypeRef value,
                      GoTypeRef result,
                      List<String> typeArguments) {
        this.kind = kind;
        this.text = text;
        this.mentionedName = mentionedName;
        this.qualifier = qualifier;
        this.element = element;
        this.key = key;
        this.value = value;
        this.result = result;
        this.typeArguments = typeArguments == null ? List.of() : List.copyOf(typeArguments);
    }

    /** A named type, written as {@code name} or as {@code qualifier.name}. */
    static GoTypeRef named(String text, String qualifier, String name) {
        return named(text, qualifier, name, List.of());
    }

    /**
     * A named type, written with the type arguments it is instantiated with.
     *
     * <p>The arguments are recorded, but they never become part of the name
     * of the type: {@code Stack[int]} is the type {@code Stack}.
     */
    static GoTypeRef named(String text, String qualifier, String name,
                           List<String> typeArguments) {
        return new GoTypeRef(Kind.NAMED, text, name, qualifier, null, null, null, null,
                typeArguments);
    }

    /** A type of one of the composite shapes. */
    static GoTypeRef composite(Kind kind,
                                String text,
                                GoTypeRef element,
                                GoTypeRef key,
                                GoTypeRef value,
                                GoTypeRef result) {
        String name = null;
        String qualifier = null;
        GoTypeRef mentioned = mentionedOf(kind, element, value, result);
        if (mentioned != null) {
            name = mentioned.mentionedName;
            qualifier = mentioned.qualifier;
        }
        return new GoTypeRef(kind, text, name, qualifier, element, key, value, result,
                mentioned == null ? List.of() : mentioned.typeArguments());
    }

    /** The type of one of the elements, of the values or of the result. */
    private static GoTypeRef mentionedOf(Kind kind,
                                         GoTypeRef element,
                                         GoTypeRef value,
                                         GoTypeRef result) {
        return switch (kind) {
            case POINTER, SLICE, ARRAY, CHAN -> element;
            case MAP -> value;
            case FUNC -> result != null ? result : element;
            default -> null;
        };
    }

    /** The shape of the written type. */
    Kind kind() {
        return kind;
    }

    /** The type as the source writes it, for example {@code []Order}. */
    String text() {
        return text;
    }

    /**
     * The simple name of the type this one mentions, or null when it mentions
     * none - the case of a builtin type such as {@code int} or of an anonymous
     * interface.
     */
    String mentionedName() {
        return mentionedName;
    }

    /** The package the mentioned type is qualified with, or null. */
    String qualifier() {
        return qualifier;
    }

    /**
     * The type arguments the type is written with, empty when it has none.
     *
     * <p>They are recorded, but they are not part of the name of the type:
     * the model has no notion of a type parameter. A type of a composite shape
     * carries the arguments of the type it mentions, so the pointer to a
     * {@code Stack[int]} carries the arguments of the {@code Stack}.
     */
    List<String> typeArguments() {
        return typeArguments;
    }

    /**
     * A copy of this type that carries the type arguments it is written with.
     */
    GoTypeRef withTypeArguments(List<String> typeArguments) {
        return new GoTypeRef(kind, text, mentionedName, qualifier, element, key, value,
                result, typeArguments);
    }

    /** The type of the elements of a slice, an array or a channel. */
    GoTypeRef element() {
        return element;
    }

    /** The type of the keys of a map. */
    GoTypeRef key() {
        return key;
    }

    /** The type of the values of a map. */
    GoTypeRef value() {
        return value;
    }

    /** The type of the result of a function type. */
    GoTypeRef result() {
        return result;
    }

    /** The type of the elements of a slice, an array or a channel. */
    GoTypeRef elementOrValue() {
        return kind == Kind.MAP ? value : element;
    }

    /**
     * Whether the type mentions a named type at all.
     *
     * <p>A builtin type such as {@code int} or {@code error} mentions none,
     * and neither does an anonymous interface.
     */
    boolean mentionsNamedType() {
        return mentionedName != null;
    }

    @Override
    public String toString() {
        return text;
    }
}
