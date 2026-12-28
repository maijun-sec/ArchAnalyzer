/*
 * Copyright (c) 2026 maijun
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without restriction the rights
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

import io.github.maijunsec.archanalyzer.rust.antlr.RustParser;
import org.antlr.v4.runtime.ParserRuleContext;

import java.util.List;
import java.util.Set;

/**
 * Reads the types that the Rust source writes.
 *
 * <p>Rust writes a type in a handful of shapes, and each of them is read
 * here into the same name: a plain path, a path with type arguments, a
 * reference, a raw pointer, a slice, an array, a tuple and a parenthesised
 * type. The name that comes out is the name of the type the source names,
 * without its type arguments and without the module it is written in.
 *
 * <p>The reader never guesses. A type that the source does not write - the
 * type of a local variable that was given a value instead of a type - is not
 * read at all.
 */
public final class RustTypeReader {

    /**
     * The types the language itself declares, and the types the prelude
     * brings into every scope.
     *
     * <p>A primitive type belongs to no package, and neither does a type of
     * the prelude: a Rust program names them without writing where they come
     * from. A reference to one of them is never a reference the model could
     * ever resolve, and it is never a gap of the model either.
     */
    private static final Set<String> PREDECLARED = Set.of(
            // The types of the language.
            "bool", "char", "str",
            "i8", "i16", "i32", "i64", "i128", "isize",
            "u8", "u16", "u32", "u64", "u128", "usize",
            "f32", "f64",
            "Self",
            // The prelude of the edition 2021.
            "Copy", "Send", "Sized", "Sync", "Unpin", "Drop",
            "Fn", "FnMut", "FnOnce",
            "Box", "ToOwned", "Clone", "PartialEq", "PartialOrd", "Eq", "Ord",
            "AsRef", "AsMut", "Into", "From", "Default",
            "Iterator", "Extend", "IntoIterator",
            "DoubleEndedIterator", "ExactSizeIterator",
            "Option", "Some", "None",
            "Result", "Ok", "Err",
            "String", "ToString", "Vec");

    private RustTypeReader() {
    }

    /**
     * Whether a name is one of the types the language declares itself.
     *
     * <p>Such a type belongs to no package, and a reference to it is not a
     * reference the model could ever resolve.
     *
     * @param name the name as it was written
     * @return whether the language declares the type
     */
    public static boolean isPredeclared(String name) {
        return name != null && PREDECLARED.contains(name);
    }

    /**
     * Reads the name of a type.
     *
     * @param context the type as it was written
     * @return the name of the type, or null when the type names none
     */
    public static String read(RustParser.Type_Context context) {
        RustParser.TypePathContext path = pathOf(context);
        return path == null ? null : read(path);
    }

    /**
     * Reads the promise a type names.
     *
     * <p>A promise is a trait that is written as the type of a value: a
     * trait object, that is written {@code dyn Trait}, or a trait that is
     * put in the signature, that is written {@code impl Trait}. A promise
     * names no type of the model, because the model holds the types that
     * are built and not the promises, but it names the trait whose members
     * the value carries, and that is what a call on the value reaches.
     *
     * @param context the type as it was written
     * @return the name of the trait, or null when the type names no promise
     */
    public static String readPromise(ParserRuleContext context) {
        if (context == null) {
            return null;
        }
        if (context instanceof RustParser.Type_Context type) {
            RustParser.TraitObjectTypeContext promise = type.traitObjectType();
            if (promise != null) {
                return readBound(promise.typeParamBounds());
            }
            RustParser.ImplTraitTypeContext impl = type.implTraitType();
            if (impl != null) {
                return readBound(impl.typeParamBounds());
            }
            return readPromise(type.typeNoBounds());
        }
        if (context instanceof RustParser.TypeNoBoundsContext noBounds) {
            RustParser.ReferenceTypeContext reference = noBounds.referenceType();
            if (reference != null) {
                // A reference to a promise carries the promise.
                return readPromise(reference.typeNoBounds());
            }
            RustParser.TraitObjectTypeOneBoundContext promise =
                    noBounds.traitObjectTypeOneBound();
            if (promise != null) {
                return read(promise.traitBound());
            }
            RustParser.ImplTraitTypeOneBoundContext impl = noBounds.implTraitTypeOneBound();
            if (impl != null) {
                return read(impl.traitBound());
            }
            return null;
        }
        if (context instanceof RustParser.ReferenceTypeContext reference) {
            return readPromise(reference.typeNoBounds());
        }
        if (context instanceof RustParser.FunctionParamContext parameter) {
            RustParser.FunctionParamPatternContext pattern = parameter.functionParamPattern();
            if (pattern != null) {
                return readPromise(pattern.type_());
            }
            return readPromise(parameter.type_());
        }
        if (context instanceof RustParser.FunctionParamPatternContext pattern) {
            return readPromise(pattern.type_());
        }
        return null;
    }

    /** The name of the trait a list of bounds names. */
    private static String readBound(RustParser.TypeParamBoundsContext bounds) {
        if (bounds == null) {
            return null;
        }
        for (RustParser.TypeParamBoundContext bound : bounds.typeParamBound()) {
            RustParser.TraitBoundContext trait = bound.traitBound();
            if (trait != null) {
                return read(trait);
            }
        }
        return null;
    }

    /**
     * Reads the name of a type, whatever the shape it is written in.
     *
     * @param context the tree of the type
     * @return the name of the type, or null when it names none
     */
    public static String read(ParserRuleContext context) {
        if (context instanceof RustParser.Type_Context type) {
            return read(type);
        }
        if (context instanceof RustParser.TypePathContext path) {
            return read(path);
        }
        if (context instanceof RustParser.TypePathSegmentContext segment) {
            return simpleName(segment.getText());
        }
        if (context instanceof RustParser.TraitBoundContext bound) {
            return read(bound.typePath());
        }
        if (context instanceof RustParser.FunctionParamContext parameter) {
            return read(parameter);
        }
        if (context instanceof RustParser.FunctionParamPatternContext pattern) {
            return read(pattern.type_());
        }
        if (context instanceof RustParser.StructFieldContext field) {
            return read(field.type_());
        }
        if (context instanceof RustParser.TupleFieldContext field) {
            return read(field.type_());
        }
        if (context instanceof RustParser.ConstantItemContext constant) {
            return read(constant.type_());
        }
        if (context instanceof RustParser.StaticItemContext constant) {
            return read(constant.type_());
        }
        return null;
    }

    /**
     * Reads the name of the type of a parameter.
     *
     * @param context the parameter as it was written
     * @return the name of the type, or null when it names none
     */
    public static String read(RustParser.FunctionParamContext context) {
        if (context == null) {
            return null;
        }
        RustParser.FunctionParamPatternContext pattern = context.functionParamPattern();
        if (pattern != null) {
            return read(pattern.type_());
        }
        return read(context.type_());
    }

    /**
     * Reads the name of a path that names a type.
     *
     * <p>The last segment of the path is the name of the type, and the
     * segments before it are the module it is written in. The type
     * arguments are dropped: {@code Stack<i32>} names the type
     * {@code Stack}, because the model holds no notion of a type
     * parameter.
     *
     * @param context the path as it was written
     * @return the name of the type, or null when the path names none
     */
    public static String read(RustParser.TypePathContext context) {
        if (context == null) {
            return null;
        }
        List<RustParser.TypePathSegmentContext> segments = context.typePathSegment();
        if (segments.isEmpty()) {
            return null;
        }
        return simpleName(segments.get(segments.size() - 1).getText());
    }

    /**
     * Reads the module a type is written in.
     *
     * <p>{@code helpers::Thing} names the module {@code helpers} and the
     * type {@code Thing}; a type that is written on its own names no module
     * at all.
     *
     * @param context the type as it was written
     * @return the module of the type, or null when it names none
     */
    public static String qualifier(RustParser.Type_Context context) {
        RustParser.TypePathContext path = pathOf(context);
        if (path == null) {
            // A promise names a trait, and the trait is written with the
            // module it belongs to.
            path = promisePath(context);
        }
        return qualifierOfPath(path);
    }

    /**
     * The module a path is written in.
     *
     * @param path the path as it was written
     * @return the module the path is written in, or null when it names none
     */
    private static String qualifierOfPath(RustParser.TypePathContext path) {
        if (path == null) {
            return null;
        }
        List<RustParser.TypePathSegmentContext> segments = path.typePathSegment();
        if (segments.size() < 2) {
            return null;
        }
        StringBuilder qualifier = new StringBuilder();
        for (int i = 0; i < segments.size() - 1; i++) {
            if (i > 0) {
                qualifier.append("::");
            }
            qualifier.append(simpleName(segments.get(i).getText()));
        }
        return qualifier.toString();
    }

    /**
     * The path a promise names, or null when it names none.
     *
     * <p>A promise names a trait, and the trait is written with a path of
     * its own.
     *
     * @param context the type as it was written
     * @return the path the promise names, or null when it names none
     */
    private static RustParser.TypePathContext promisePath(RustParser.Type_Context context) {
        if (context == null) {
            return null;
        }
        return promisePath(context.typeNoBounds());
    }

    /** The path a promise names, or null when it names none. */
    private static RustParser.TypePathContext promisePath(RustParser.TypeNoBoundsContext noBounds) {
        if (noBounds == null) {
            return null;
        }
        RustParser.TraitObjectTypeOneBoundContext object = noBounds.traitObjectTypeOneBound();
        if (object != null) {
            return pathOf(object.traitBound());
        }
        RustParser.ImplTraitTypeOneBoundContext impl = noBounds.implTraitTypeOneBound();
        if (impl != null) {
            return pathOf(impl.traitBound());
        }
        RustParser.ReferenceTypeContext reference = noBounds.referenceType();
        if (reference != null) {
            // A reference to a promise carries the promise.
            return promisePath(reference.typeNoBounds());
        }
        return null;
    }

    /**
     * Reads the name of a type out of a path.
     *
     * @param written the path as it was written
     * @return the name of the type, or null when the path names none
     */
    public static String simpleName(String written) {
        if (written == null) {
            return null;
        }
        String text = written.trim();
        int angle = text.indexOf('<');
        if (angle >= 0) {
            text = text.substring(0, angle);
        }
        int paren = text.indexOf('(');
        if (paren >= 0) {
            // The name of a type that is written with a list of arguments
            // stands in front of the list: a function pointer is named by
            // the trait that is written before the list.
            text = text.substring(0, paren);
        }
        int colon = text.lastIndexOf("::");
        if (colon >= 0) {
            text = text.substring(colon + 2);
        }
        text = text.trim();
        if (text.startsWith("r#")) {
            // A raw identifier is the name itself: the marker is not part
            // of it.
            text = text.substring(2);
        }
        return text.isEmpty() ? null : text;
    }

    /**
     * The path a type names, or null when it names none.
     *
     * <p>The grammar of Rust reads a plain type name as a trait object whose
     * {@code dyn} is left out, because the keyword is optional: a type that
     * is written on its own and a type that is written after a {@code dyn}
     * are the same shape of tree. The path is therefore looked for in the
     * tree, and the keyword tells the two apart.
     *
     * <p>A type that is written after a {@code dyn} or after an
     * {@code impl} names a promise and not a type, and it has no path.
     *
     * @param context the type as it was written
     * @return the path the type names, or null when it names none
     */
    private static RustParser.TypePathContext pathOf(RustParser.Type_Context context) {
        if (context == null) {
            return null;
        }
        RustParser.TypeNoBoundsContext noBounds = context.typeNoBounds();
        if (noBounds != null) {
            return pathOf(noBounds);
        }
        // An impl Trait or a dyn Trait names a promise.
        return null;
    }

    /** The path a type names, or null when it names none. */
    private static RustParser.TypePathContext pathOf(RustParser.TypeNoBoundsContext context) {
        RustParser.TypePathContext path = context.typePath();
        if (path != null) {
            return path;
        }
        RustParser.TraitObjectTypeOneBoundContext promise = context.traitObjectTypeOneBound();
        if (promise != null) {
            if (promise.KW_DYN() != null) {
                // A dyn Trait names a promise and not a type.
                return null;
            }
            return pathOf(promise.traitBound());
        }
        RustParser.ImplTraitTypeOneBoundContext impl = context.implTraitTypeOneBound();
        if (impl != null) {
            // An impl Trait names a promise and not a type.
            return null;
        }
        RustParser.ReferenceTypeContext reference = context.referenceType();
        if (reference != null) {
            return pathOf(reference.typeNoBounds());
        }
        RustParser.RawPointerTypeContext pointer = context.rawPointerType();
        if (pointer != null) {
            return pathOf(pointer.typeNoBounds());
        }
        RustParser.SliceTypeContext slice = context.sliceType();
        if (slice != null) {
            return pathOf(slice.type_());
        }
        RustParser.ArrayTypeContext array = context.arrayType();
        if (array != null) {
            return pathOf(array.type_());
        }
        RustParser.ParenthesizedTypeContext parenthesized = context.parenthesizedType();
        if (parenthesized != null) {
            return pathOf(parenthesized.type_());
        }
        RustParser.TupleTypeContext tuple = context.tupleType();
        if (tuple != null) {
            for (RustParser.Type_Context element : tuple.type_()) {
                RustParser.TypePathContext elementPath = pathOf(element);
                if (elementPath != null) {
                    return elementPath;
                }
            }
        }
        return null;
    }

    /** The path a promise names, or null when it names none. */
    private static RustParser.TypePathContext pathOf(RustParser.TraitBoundContext context) {
        if (context == null) {
            return null;
        }
        return context.typePath();
    }
}
