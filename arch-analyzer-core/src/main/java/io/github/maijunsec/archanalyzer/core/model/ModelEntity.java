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
 * A node in the language-agnostic intermediate model.
 *
 * <p>This hierarchy deliberately mirrors the FAMIX metamodel rather than any concrete
 * language's AST, so that a Java frontend (JavaParser) and a C/C++ frontend (libclang)
 * can project onto exactly the same structure. Everything a metric or detection
 * strategy needs must be reachable from these four kinds of entity.
 */
public sealed interface ModelEntity
        permits TypeNode, PackageNode, BehaviouralNode, StructuralNode, SystemEntity {

    /** Fully qualified name; unique within a {@link SystemModel}. */
    String fqn();

    /** Simple (unqualified) name. */
    String simpleName();

    /** Absolute path of the source file this entity was declared in, or null if synthetic. */
    String sourceFile();

    /** 1-based start line, or -1 when unknown. */
    int startLine();

    /** 1-based end line, or -1 when unknown. */
    int endLine();

    /** The package (or namespace/directory) that lexically contains this entity. */
    PackageNode owningPackage();
}
