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

import io.github.maijunsec.archanalyzer.go.antlr.GoParser;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Reads the types the Go source writes.
 *
 * <p>The grammar of Go writes a type in a handful of shapes, and each of them
 * is read here into the same {@link GoTypeRef}: a name, a pointer, a slice,
 * an array, a map, a channel, a function type, an anonymous interface and an
 * anonymous structure.
 *
 * <p>The reader never guesses. A type that the source does not write - the
 * type of a local variable that was given a value instead of a type - is not
 * read at all.
 */
final class GoTypeReader {

    /** The types the language itself declares, which belong to no package. */
    private static final Set<String> PREDECLARED = Set.of(
            "bool", "string", "int", "int8", "int16", "int32", "int64",
            "uint", "uint8", "uint16", "uint32", "uint64", "uintptr",
            "byte", "rune", "float32", "float64", "complex64", "complex128",
            "error", "any", "comparable");

    private GoTypeReader() {
    }

    /**
     * Whether a name is one of the types the language declares itself.
     *
     * <p>Such a type belongs to no package, and a reference to it is not a
     * reference the model could ever resolve.
     */
    static boolean isPredeclared(String name) {
        return name != null && PREDECLARED.contains(name);
    }

    /** Reads a type, or null when there is none. */
    static GoTypeRef read(GoParser.Type_Context context) {
        if (context == null) {
            return null;
        }
        GoParser.TypeNameContext name = context.typeName();
        if (name != null) {
            // The type arguments are recorded, but they never become part of
            // the name of the type: Stack[int] is the type Stack.
            return withTypeArguments(readName(name), context.typeArgs());
        }
        GoParser.TypeLitContext literal = context.typeLit();
        if (literal != null) {
            return readLiteral(literal);
        }
        // A type in parentheses: (T).
        return read(context.type_());
    }

    /** Reads a named type, which may be qualified with a package name. */
    static GoTypeRef read(GoParser.TypeNameContext context) {
        return context == null ? null : readName(context);
    }

    /**
     * Reads the field of a structure that embeds another one.
     *
     * <p>An embedded field carries the name of the type it embeds, and the
     * type may be a pointer.
     */
    static GoTypeRef readAnonymousField(GoParser.EmbeddedFieldContext context) {
        if (context == null) {
            return null;
        }
        // The name of an embedded field never carries the type arguments it
        // is written with: Stack[T] embeds the type Stack.
        GoTypeRef named = withTypeArguments(readName(context.typeName()),
                context.typeArgs());
        if (context.STAR() == null) {
            return named;
        }
        return GoTypeRef.composite(GoTypeRef.Kind.POINTER, context.getText(),
                named, null, null, null);
    }

    /** Reads a named type, which may be qualified with a package name. */
    private static GoTypeRef readName(GoParser.TypeNameContext context) {
        return context == null
                ? null
                : readName(context.qualifiedIdent(), context.IDENTIFIER(),
                        context.getText());
    }

    /**
     * Reads a named type out of the parts it is written with.
     *
     * <p>A name is either one identifier, or an identifier qualified with the
     * name of a package. The two shapes are shared by the name of a type and
     * by the name of an operand.
     */
    private static GoTypeRef readName(GoParser.QualifiedIdentContext qualified,
                                      org.antlr.v4.runtime.tree.TerminalNode identifier,
                                      String written) {
        if (qualified == null) {
            String name = text(identifier);
            if (name == null || name.isBlank()) {
                return null;
            }
            return GoTypeRef.named(name, null, name);
        }
        List<org.antlr.v4.runtime.tree.TerminalNode> parts = qualified.IDENTIFIER();
        if (parts.isEmpty()) {
            return null;
        }
        String name = parts.get(parts.size() - 1).getText();
        String qualifier = null;
        if (parts.size() > 1) {
            StringBuilder prefix = new StringBuilder();
            for (int i = 0; i < parts.size() - 1; i++) {
                if (i > 0) {
                    prefix.append('.');
                }
                prefix.append(parts.get(i).getText());
            }
            qualifier = prefix.toString();
        }
        return GoTypeRef.named(written, qualifier, name);
    }

    /**
     * Records the type arguments a type is written with.
     *
     * <p>The arguments are recorded, but they never become part of the name
     * of the type: the model has no notion of a type parameter, and
     * {@code Stack[int]} is the type {@code Stack}.
     */
    private static GoTypeRef withTypeArguments(GoTypeRef type,
                                               GoParser.TypeArgsContext arguments) {
        if (type == null || arguments == null) {
            return type;
        }
        GoParser.TypeListContext list = arguments.typeList();
        if (list == null) {
            return type;
        }
        List<String> names = new ArrayList<>();
        for (GoParser.Type_Context argument : list.type_()) {
            names.add(argument.getText());
        }
        return type.withTypeArguments(names);
    }

    /**
     * Reads the type an operand names.
     *
     * <p>An operand names a type in the ways a value is built from it: a
     * composite literal, a conversion, a call of a constructor. The name of
     * the operand is the name of the type, and the type arguments it is
     * written with are recorded: {@code NewStack[int]} names the type
     * {@code NewStack}.
     */
    static GoTypeRef readOperand(GoParser.OperandContext context) {
        if (context == null) {
            return null;
        }
        GoParser.OperandNameContext name = context.operandName();
        if (name == null) {
            return null;
        }
        return withTypeArguments(
                readName(name.qualifiedIdent(), name.IDENTIFIER(), name.getText()),
                context.typeArgs());
    }

    /** Reads a type of one of the composite shapes. */
    private static GoTypeRef readLiteral(GoParser.TypeLitContext context) {
        String text = context.getText();

        GoParser.PointerTypeContext pointer = context.pointerType();
        if (pointer != null) {
            return GoTypeRef.composite(GoTypeRef.Kind.POINTER, text,
                    read(pointer.type_()), null, null, null);
        }
        GoParser.SliceTypeContext slice = context.sliceType();
        if (slice != null) {
            return GoTypeRef.composite(GoTypeRef.Kind.SLICE, text,
                    read(slice.elementType().type_()), null, null, null);
        }
        GoParser.ArrayTypeContext array = context.arrayType();
        if (array != null) {
            return GoTypeRef.composite(GoTypeRef.Kind.ARRAY, text,
                    read(array.elementType().type_()), null, null, null);
        }
        GoParser.MapTypeContext map = context.mapType();
        if (map != null) {
            return GoTypeRef.composite(GoTypeRef.Kind.MAP, text,
                    null, read(map.type_()), read(map.elementType().type_()), null);
        }
        GoParser.ChannelTypeContext channel = context.channelType();
        if (channel != null) {
            return GoTypeRef.composite(GoTypeRef.Kind.CHAN, text,
                    read(channel.elementType().type_()), null, null, null);
        }
        GoParser.FunctionTypeContext function = context.functionType();
        if (function != null) {
            GoTypeRef resultType = readResult(function.signature().result());
            GoTypeRef parameterType = null;
            GoParser.ParametersContext parameters = function.signature().parameters();
            if (parameters != null && !parameters.parameterDecl().isEmpty()) {
                parameterType = read(parameters.parameterDecl().get(0).type_());
            }
            return GoTypeRef.composite(GoTypeRef.Kind.FUNC, text,
                    parameterType, null, null, resultType);
        }
        GoParser.InterfaceTypeContext iface = context.interfaceType();
        if (iface != null) {
            return GoTypeRef.composite(GoTypeRef.Kind.INTERFACE, text, null, null, null, null);
        }
        GoParser.StructTypeContext struct = context.structType();
        if (struct != null) {
            return GoTypeRef.composite(GoTypeRef.Kind.STRUCT, text, null, null, null, null);
        }
        return GoTypeRef.composite(GoTypeRef.Kind.NAMED, text, null, null, null, null);
    }

    /**
     * Reads the type a composite literal is written with.
     *
     * <p>A literal names its own type: {@code Order{...}}, {@code []Item{...}}
     * and {@code map[string]int{...}} all say what they build.
     */
    static GoTypeRef readLiteralType(GoParser.LiteralTypeContext context) {
        if (context == null) {
            return null;
        }
        String text = context.getText();
        GoParser.TypeNameContext name = context.typeName();
        if (name != null) {
            // The type arguments are recorded, but they never become part of
            // the name of the type: Stack[int] is the type Stack.
            return withTypeArguments(readName(name), context.typeArgs());
        }
        GoParser.SliceTypeContext slice = context.sliceType();
        if (slice != null) {
            return GoTypeRef.composite(GoTypeRef.Kind.SLICE, text,
                    read(slice.elementType().type_()), null, null, null);
        }
        GoParser.ArrayTypeContext array = context.arrayType();
        if (array != null) {
            return GoTypeRef.composite(GoTypeRef.Kind.ARRAY, text,
                    read(array.elementType().type_()), null, null, null);
        }
        GoParser.MapTypeContext map = context.mapType();
        if (map != null) {
            return GoTypeRef.composite(GoTypeRef.Kind.MAP, text,
                    null, read(map.type_()), read(map.elementType().type_()), null);
        }
        return GoTypeRef.composite(GoTypeRef.Kind.STRUCT, text, null, null, null, null);
    }

    /** Reads the result of a signature, which may be one type or a list. */
    static GoTypeRef readResult(GoParser.ResultContext context) {
        if (context == null) {
            return null;
        }
        GoTypeRef single = read(context.type_());
        if (single != null) {
            return single;
        }
        GoParser.ParametersContext parameters = context.parameters();
        if (parameters == null || parameters.parameterDecl().isEmpty()) {
            return null;
        }
        return read(parameters.parameterDecl().get(0).type_());
    }

    private static String text(org.antlr.v4.runtime.tree.TerminalNode node) {
        return node == null ? null : node.getText();
    }
}
