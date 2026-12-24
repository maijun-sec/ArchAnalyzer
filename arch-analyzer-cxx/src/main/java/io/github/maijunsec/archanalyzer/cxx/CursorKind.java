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

package io.github.maijunsec.archanalyzer.cxx;

/**
 * The cursor kinds of libclang.
 *
 * <p>The numbers are the values of the enumeration {@code CXCursorKind} of
 * {@code clang-c/Index.h}. They are used instead of the names of the kinds,
 * because the library spells some of them in prose: the base class specifier
 * is called "C++ base class specifier" rather than "CXXBaseSpecifier", and a
 * spelling like that is not an identifier to build a program on.
 *
 * <p>The values were read from the library that is used, by asking it for the
 * name of every kind it knows.
 */
public final class CursorKind {

    private CursorKind() {
    }

    /** A class. */
    public static final int CLASS_DECL = 4;
    /** A structure. */
    public static final int STRUCT_DECL = 2;
    /** A union. */
    public static final int UNION_DECL = 3;
    /** An enumeration. */
    public static final int ENUM_DECL = 5;
    /** A constant of an enumeration. */
    public static final int ENUM_CONSTANT_DECL = 7;
    /** A field of a class or a structure. */
    public static final int FIELD_DECL = 6;
    /** A function that is not a member of a class. */
    public static final int FUNCTION_DECL = 8;
    /** A variable that is not a member of a class. */
    public static final int VAR_DECL = 9;
    /** A parameter of a function. */
    public static final int PARM_DECL = 10;
    /** A member function of a class. */
    public static final int CXX_METHOD = 21;
    /** A namespace. */
    public static final int NAMESPACE = 22;
    /** A constructor. */
    public static final int CXX_CONSTRUCTOR = 24;
    /** A destructor. */
    public static final int CXX_DESTRUCTOR = 25;
    /** A conversion operator. */
    public static final int CXX_CONVERSION = 26;
    /** A class template. */
    public static final int CLASS_TEMPLATE = 31;
    /** A partial specialization of a class template. */
    public static final int CLASS_TEMPLATE_PARTIAL_SPECIALIZATION = 32;
    /** A function template. */
    public static final int FUNCTION_TEMPLATE = 30;
    /** A type parameter of a template. */
    public static final int TEMPLATE_TYPE_PARAMETER = 27;
    /** A value parameter of a template. */
    public static final int NON_TYPE_TEMPLATE_PARAMETER = 28;
    /** An access specifier. */
    public static final int CXX_ACCESS_SPECIFIER = 39;
    /** A mention of a type. */
    public static final int TYPE_REF = 43;
    /** A base class of a class. */
    public static final int CXX_BASE_SPECIFIER = 44;
    /** The root of a translation unit. */
    public static final int TRANSLATION_UNIT = 350;
    /** An expression whose value clang uses in a way it does not expose. */
    public static final int UNEXPOSED_EXPR = 100;
    /** A reference to a declaration. */
    public static final int DECL_REF_EXPR = 101;
    /** A reference to a member. */
    public static final int MEMBER_REF_EXPR = 102;
    /** A call. */
    public static final int CALL_EXPR = 103;
    /** A binary operator. */
    public static final int BINARY_OPERATOR = 114;
    /** A conditional expression. */
    public static final int CONDITIONAL_OPERATOR = 116;
    /** A block. */
    public static final int COMPOUND_STMT = 202;
    /** A case of a switch. */
    public static final int CASE_STMT = 203;
    /** The default case of a switch. */
    public static final int DEFAULT_STMT = 204;
    /** An if statement. */
    public static final int IF_STMT = 205;
    /** A switch statement. */
    public static final int SWITCH_STMT = 206;
    /** A while loop. */
    public static final int WHILE_STMT = 207;
    /** A do loop. */
    public static final int DO_STMT = 208;
    /** A for loop. */
    public static final int FOR_STMT = 209;
    /** A catch clause. */
    public static final int CXX_CATCH_STMT = 223;
    /** A try block. */
    public static final int CXX_TRY_STMT = 224;
    /** A for loop over a range. */
    public static final int CXX_FOR_RANGE_STMT = 225;
}
