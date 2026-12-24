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

import io.github.maijunsec.archanalyzer.core.frontend.FrontendException;

import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemoryLayout;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SegmentAllocator;
import java.lang.foreign.StructLayout;
import java.lang.foreign.SymbolLookup;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * The libclang C API, bound with the foreign function and memory API.
 *
 * <p>The foreign function API is used rather than a binding library because it
 * describes the ABI exactly. libclang passes and returns its structures by value,
 * and the layout of a structure on the stack or in a register is a property of the
 * platform's calling convention; spelling the structures out lets the runtime
 * apply the right convention instead of guessing it.
 *
 * <p>The structures are the ones from libclang's {@code clang-c/Index.h}:
 *
 * <pre>
 *   typedef struct { enum CXCursorKind kind; int xdata; const void *data[3]; } CXCursor;
 *   typedef struct { enum CXTypeKind kind; void *data[2]; } CXType;
 *   typedef struct { const void *data; unsigned private_flags; } CXString;
 *   typedef struct { const void *ptr_data[2]; unsigned int int_data; } CXSourceLocation;
 *   typedef struct { const void *ptr_data[2]; unsigned int int_data; } CXSourceRange;
 * </pre>
 *
 * <p>Every symbol this class binds exists in the exported table of libclang.
 * The names were taken from the PE export table of the vendored build rather
 * than from memory, because a few of the functions that the documentation
 * mentions do not exist as exports: {@code clang_getTypeKind} is not among them,
 * the type kind is the first word of the {@code CXType} structure itself.
 */
public final class LibClang implements AutoCloseable {

    /**
     * The word that holds a machine pointer.
     *
     * <p>The foreign function API requires every member of a structure to have the
     * same alignment, and an address layout is unbounded, so the structures of
     * libclang are described as sequences of machine words. The words have exactly
     * the size and the alignment of the C structures, and the fields are decoded
     * when they are read.
     */
    public static final ValueLayout.OfLong WORD = ValueLayout.JAVA_LONG;

    /** The kind and the payload of a cursor: four words. */
    public static final StructLayout CX_CURSOR = MemoryLayout.structLayout(
            WORD, WORD, WORD, WORD);

    /** The kind and the payload of a type: three words. */
    public static final StructLayout CX_TYPE = MemoryLayout.structLayout(
            WORD, WORD, WORD);

    /** An immutable string owned by libclang: two words. */
    public static final StructLayout CX_STRING = MemoryLayout.structLayout(
            WORD, WORD);

    /** A position in a source file: three words. */
    public static final StructLayout CX_SOURCE_LOCATION = MemoryLayout.structLayout(
            WORD, WORD, WORD);

    /** A region of a source file: three words. */
    public static final StructLayout CX_SOURCE_RANGE = MemoryLayout.structLayout(
            WORD, WORD, WORD);

    /**
     * A diagnostic in the layout of the upstream header: two pointers and one
     * integer word.
     *
     * <p>The build of libclang that is vendored here hands the diagnostic out
     * as a single pointer instead, so this layout is only used when the
     * binding finds that the build in use follows the header.
     */
    public static final StructLayout CX_DIAGNOSTIC = MemoryLayout.structLayout(
            WORD, WORD, WORD);

    /** The size of the buffer the probe for the diagnostic layout hands out. */
    private static final long PROBE_BUFFER_BYTES = 8192;

    /** The largest string that is read from the native library. */
    private static final long MAX_STRING_BYTES = 1L << 20;

    /**
     * A file whose content the parser reads from the memory and not from
     * the disk: a name, a content and the length of that content.
     *
     * <pre>
     *   typedef struct { const char *Filename; const char *Contents; size_t Length; } CXUnsavedFile;
     * </pre>
     */
    public static final StructLayout CX_UNSAVED_FILE = MemoryLayout.structLayout(
            WORD, WORD, WORD);

    /** A cursor kind, as libclang's enum. */
    public static final int CURSOR_KIND_STRUCT_DECL = 8;

    // ---- the bound functions -------------------------------------------------

    private final Arena arena;
    private final SymbolLookup lookup;
    private final Linker linker;

    private final MethodHandle createIndex;
    private final MethodHandle disposeIndex;
    private final MethodHandle parseTranslationUnit;
    private final MethodHandle disposeTranslationUnit;
    private final MethodHandle translationUnitCursor;
    private final MethodHandle visitChildren;
    private final MethodHandle cursorKind;
    private final MethodHandle cursorKindSpelling;
    private final MethodHandle cursorSpelling;
    private final MethodHandle cursorType;
    private final MethodHandle cursorResultType;
    private final MethodHandle cursorExtent;
    private final MethodHandle cursorLocationHandle;
    private final MethodHandle spellingLocationHandle;
    private final MethodHandle cursorSemanticParent;
    private final MethodHandle cursorLexicalParent;
    private final MethodHandle cursorReferenced;
    private final MethodHandle cursorIsNull;
    private final MethodHandle cursorAccessSpecifier;
    private final MethodHandle cursorLinkage;
    private final MethodHandle cursorBinaryOperatorKind;
    private final MethodHandle binaryOperatorKindSpelling;
    private final MethodHandle cursorNumArguments;
    private final MethodHandle cursorIsStatic;
    private final MethodHandle cursorStorageClass;
    private final MethodHandle cursorIsVirtual;
    private final MethodHandle recordIsAbstract;
    private final MethodHandle typeSpelling;
    private final MethodHandle typeKindSpelling;
    private final MethodHandle canonicalType;
    private final MethodHandle pointeeType;
    private final MethodHandle elementType;
    private final MethodHandle typeDeclaration;
    private final MethodHandle numArgTypes;
    private final MethodHandle templateCursorKind;
    private final MethodHandle argType;
    private final MethodHandle isConstQualified;
    private final MethodHandle cString;
    private final MethodHandle disposeString;
    private final MethodHandle expansionLocation;
    private final MethodHandle presumedLocation;
    private final MethodHandle rangeStart;
    private final MethodHandle rangeEnd;
    private final MethodHandle numDiagnostics;
    private DiagnosticMode diagnosticMode;
    private MethodHandle getDiagnostic;
    private MethodHandle disposeDiagnostic;
    private MethodHandle diagnosticSeverity;
    private MethodHandle diagnosticSpelling;
    private MethodHandle diagnosticLocation;
    private MethodHandle getInclusions;
    private MethodHandle getFileName;

    private LibClang(Arena arena, SymbolLookup lookup) {
        this.arena = arena;
        this.lookup = lookup;
        this.linker = Linker.nativeLinker();

        this.createIndex = handle("clang_createIndex",
                FunctionDescriptor.of(ValueLayout.ADDRESS, ValueLayout.JAVA_INT, ValueLayout.JAVA_INT));
        this.disposeIndex = handle("clang_disposeIndex",
                FunctionDescriptor.ofVoid(ValueLayout.ADDRESS));
        this.parseTranslationUnit = handle("clang_parseTranslationUnit",
                FunctionDescriptor.of(ValueLayout.ADDRESS,
                        ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.ADDRESS,
                        ValueLayout.JAVA_INT, ValueLayout.ADDRESS, ValueLayout.JAVA_INT,
                        ValueLayout.JAVA_INT));
        this.disposeTranslationUnit = handle("clang_disposeTranslationUnit",
                FunctionDescriptor.ofVoid(ValueLayout.ADDRESS));
        this.translationUnitCursor = handle("clang_getTranslationUnitCursor",
                FunctionDescriptor.of(CX_CURSOR, ValueLayout.ADDRESS));
        this.visitChildren = handle("clang_visitChildren",
                FunctionDescriptor.of(ValueLayout.JAVA_INT,
                        CX_CURSOR, ValueLayout.ADDRESS, ValueLayout.ADDRESS));
        this.cursorKind = handle("clang_getCursorKind",
                FunctionDescriptor.of(ValueLayout.JAVA_INT, CX_CURSOR));
        this.cursorKindSpelling = handle("clang_getCursorKindSpelling",
                FunctionDescriptor.of(CX_STRING, ValueLayout.JAVA_INT));
        this.cursorSpelling = handle("clang_getCursorSpelling",
                FunctionDescriptor.of(CX_STRING, CX_CURSOR));
        this.cursorType = handle("clang_getCursorType",
                FunctionDescriptor.of(CX_TYPE, CX_CURSOR));
        this.cursorResultType = handle("clang_getCursorResultType",
                FunctionDescriptor.of(CX_TYPE, CX_CURSOR));
        this.cursorExtent = handle("clang_getCursorExtent",
                FunctionDescriptor.of(CX_SOURCE_RANGE, CX_CURSOR));
        this.cursorLocationHandle = handle("clang_getCursorLocation",
                FunctionDescriptor.of(CX_SOURCE_LOCATION, CX_CURSOR));
        this.spellingLocationHandle = handle("clang_getSpellingLocation",
                FunctionDescriptor.of(CX_SOURCE_LOCATION, CX_SOURCE_RANGE));
        this.cursorSemanticParent = handle("clang_getCursorSemanticParent",
                FunctionDescriptor.of(CX_CURSOR, CX_CURSOR));
        this.cursorLexicalParent = handle("clang_getCursorLexicalParent",
                FunctionDescriptor.of(CX_CURSOR, CX_CURSOR));
        this.cursorReferenced = handle("clang_getCursorReferenced",
                FunctionDescriptor.of(CX_CURSOR, CX_CURSOR));
        this.cursorIsNull = handle("clang_Cursor_isNull",
                FunctionDescriptor.of(ValueLayout.JAVA_INT, CX_CURSOR));
        this.cursorAccessSpecifier = handle("clang_getCXXAccessSpecifier",
                FunctionDescriptor.of(ValueLayout.JAVA_INT, CX_CURSOR));
        this.cursorLinkage = handle("clang_getCursorLinkage",
                FunctionDescriptor.of(ValueLayout.JAVA_INT, CX_CURSOR));
        this.cursorBinaryOperatorKind = handle("clang_getCursorBinaryOperatorKind",
                FunctionDescriptor.of(ValueLayout.JAVA_INT, CX_CURSOR));
        this.binaryOperatorKindSpelling = handle("clang_getBinaryOperatorKindSpelling",
                FunctionDescriptor.of(CX_STRING, ValueLayout.JAVA_INT));
        this.cursorNumArguments = handle("clang_Cursor_getNumArguments",
                FunctionDescriptor.of(ValueLayout.JAVA_INT, CX_CURSOR));
        this.cursorIsStatic = handle("clang_CXXMethod_isStatic",
                FunctionDescriptor.of(ValueLayout.JAVA_INT, CX_CURSOR));
        this.cursorStorageClass = handle("clang_Cursor_getStorageClass",
                FunctionDescriptor.of(ValueLayout.JAVA_INT, CX_CURSOR));
        this.cursorIsVirtual = handle("clang_CXXMethod_isVirtual",
                FunctionDescriptor.of(ValueLayout.JAVA_INT, CX_CURSOR));
        this.recordIsAbstract = handle("clang_CXXRecord_isAbstract",
                FunctionDescriptor.of(ValueLayout.JAVA_INT, CX_CURSOR));
        this.typeSpelling = handle("clang_getTypeSpelling",
                FunctionDescriptor.of(CX_STRING, CX_TYPE));
        this.typeKindSpelling = handle("clang_getTypeKindSpelling",
                FunctionDescriptor.of(CX_STRING, ValueLayout.JAVA_INT));
        this.canonicalType = handle("clang_getCanonicalType",
                FunctionDescriptor.of(CX_TYPE, CX_TYPE));
        this.pointeeType = handle("clang_getPointeeType",
                FunctionDescriptor.of(CX_TYPE, CX_TYPE));
        this.elementType = handle("clang_getElementType",
                FunctionDescriptor.of(CX_TYPE, CX_TYPE));
        this.typeDeclaration = handle("clang_getTypeDeclaration",
                FunctionDescriptor.of(CX_CURSOR, CX_TYPE));
        this.numArgTypes = handle("clang_getNumArgTypes",
                FunctionDescriptor.of(ValueLayout.JAVA_INT, CX_TYPE));
        this.argType = handle("clang_getArgType",
                FunctionDescriptor.of(CX_TYPE, CX_TYPE, ValueLayout.JAVA_INT));
        this.templateCursorKind = handle("clang_getTemplateCursorKind",
                FunctionDescriptor.of(ValueLayout.JAVA_INT, CX_CURSOR));
        this.isConstQualified = handle("clang_isConstQualifiedType",
                FunctionDescriptor.of(ValueLayout.JAVA_INT, CX_TYPE));
        this.cString = handle("clang_getCString",
                FunctionDescriptor.of(ValueLayout.ADDRESS, CX_STRING));
        this.disposeString = handle("clang_disposeString",
                FunctionDescriptor.ofVoid(CX_STRING));

        this.expansionLocation = handle("clang_getExpansionLocation",
                FunctionDescriptor.ofVoid(ValueLayout.ADDRESS,
                        ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.ADDRESS,
                        ValueLayout.ADDRESS));
        this.presumedLocation = handle("clang_getPresumedLocation",
                FunctionDescriptor.ofVoid(ValueLayout.ADDRESS,
                        ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.ADDRESS));
        this.rangeStart = handle("clang_getRangeStart",
                FunctionDescriptor.of(CX_SOURCE_LOCATION, CX_SOURCE_RANGE));
        this.rangeEnd = handle("clang_getRangeEnd",
                FunctionDescriptor.of(CX_SOURCE_LOCATION, CX_SOURCE_RANGE));
        this.numDiagnostics = handle("clang_getNumDiagnostics",
                FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS));
        this.getInclusions = handle("clang_getInclusions",
                FunctionDescriptor.ofVoid(ValueLayout.ADDRESS,
                        ValueLayout.ADDRESS, ValueLayout.ADDRESS));
        this.getFileName = handle("clang_getFileName",
                FunctionDescriptor.of(CX_STRING, ValueLayout.ADDRESS));
    }

    /** Creates the binding for an already opened library. */
    public static LibClang open(Arena arena, SymbolLookup lookup) {
        return new LibClang(arena, lookup);
    }

    private MethodHandle handle(String symbol, FunctionDescriptor descriptor) {
        MemorySegment address = lookup.find(symbol)
                .orElseThrow(() -> new FrontendException("libclang does not export " + symbol));
        return linker.downcallHandle(address, descriptor);
    }

    /** The arena every segment of this binding lives in. */
    public Arena arena() {
        return arena;
    }

    @Override
    public void close() {
        arena.close();
    }

    // ---- low level structure access -----------------------------------------

    /** The kind of a cursor. */
    public static int kindOf(MemorySegment cursor) {
        return (int) (cursor.get(WORD, 0) & 0xFFFFFFFFL);
    }

    /** The kind of a type. It is the first word of the structure, not a function. */
    public static int kindOfType(MemorySegment type) {
        return (int) (type.get(WORD, 0) & 0xFFFFFFFFL);
    }

    /** The payload word of a cursor: zero is the declaration, one and two are extras. */
    public static MemorySegment dataOf(MemorySegment cursor, int index) {
        long value = cursor.get(WORD, 8L + index * 8L);
        return value == 0 ? MemorySegment.NULL : MemorySegment.ofAddress(value);
    }

    /** The payload word of a type. */
    public static MemorySegment dataOfType(MemorySegment type, int index) {
        long value = type.get(WORD, 8L + index * 8L);
        return value == 0 ? MemorySegment.NULL : MemorySegment.ofAddress(value);
    }

    // ---- typed convenience API ----------------------------------------------

    /**
     * A diagnostic reported by the parser.
     *
     * <p>The file is the one the diagnostic stands in, and it is not
     * always the file that was parsed: the diagnostic of a header is
     * reported when the translation unit that includes it is parsed.
     */
    public record Diagnostic(int severity, String message, String file, int line, int column) {
    }

    /**
     * The way a build of libclang hands out a diagnostic.
     *
     * <p>The upstream header describes the diagnostic as a structure of two
     * pointers and one integer. The build that is vendored here hands it out
     * as a single pointer instead. A binding that follows the header against
     * such a build reads an empty structure and hands a null pointer to the
     * library, which ends the process.
     */
    private enum DiagnosticMode {
        /** The diagnostic is a single pointer. */
        POINTER,
        /** The diagnostic is the structure of the upstream header. */
        STRUCTURE
    }

    /**
     * An allocator that hands out an empty buffer.
     *
     * <p>The buffer is backed by a larger empty region, because a build that
     * hands the diagnostic out as a pointer reads the buffer as if it were a
     * translation unit, and such a read reaches beyond the structure.
     */
    private static final class EmptyAllocator implements SegmentAllocator {
        private final Arena arena = Arena.global();

        @Override
        public MemorySegment allocate(long byteSize, long byteAlignment) {
            MemorySegment block = arena.allocate(Math.max(byteSize, PROBE_BUFFER_BYTES), 16);
            return block.asSlice(0, byteSize);
        }
    }

    /** Creates a clang index. */
    public MemorySegment createIndex() {
        try {
            return (MemorySegment) createIndex.invokeExact(0, 0);
        } catch (Throwable ex) {
            throw new FrontendException("clang_createIndex failed", ex);
        }
    }

    /** Releases a clang index. */
    public void disposeIndex(MemorySegment index) {
        try {
            disposeIndex.invokeExact(index);
        } catch (Throwable ex) {
            throw new FrontendException("clang_disposeIndex failed", ex);
        }
    }

    /** Parses one translation unit. */
    public MemorySegment parseTranslationUnit(MemorySegment index,
                                             String sourceFile,
                                             List<String> arguments) {
        // The arguments are passed as an array of pointers. The words are written
        // as plain longs: the coordinate of a value layout var handle is a byte
        // offset, not an element index, and the strings themselves are only byte
        // aligned, which an address layout would reject.
        MemorySegment argumentArray = arena.allocate(
                MemoryLayout.sequenceLayout((long) arguments.size(), ValueLayout.JAVA_LONG));
        for (int i = 0; i < arguments.size(); i++) {
            MemorySegment text = arena.allocateFrom(arguments.get(i));
            argumentArray.set(ValueLayout.JAVA_LONG, (long) i * 8L, text.address());
        }
        try {
            return (MemorySegment) parseTranslationUnit.invokeExact( 
                    index,
                    arena.allocateFrom(sourceFile),
                    argumentArray,
                    arguments.size(),
                    MemorySegment.NULL,
                    0,
                    0);
        } catch (Throwable ex) {
            throw new FrontendException("failed to parse " + sourceFile, ex);
        }
    }

    /**
     * Parses one translation unit whose content is given.
     *
     * <p>The parser reads the content of the file from the memory and not
     * from the disk, so that the file can be read as it is on the disk
     * and as it is changed at the same time. The name of the file stays
     * the name on the disk, so that everything the parser reports about
     * it stands where it stands on the disk.
     *
     * @param index       the index the parser works with
     * @param sourceFile  the name of the file
     * @param arguments   the arguments of the compiler
     * @param content     the content of the file, null to read it from the disk
     * @return the translation unit
     */
    public MemorySegment parseTranslationUnit(MemorySegment index,
                                             String sourceFile,
                                             List<String> arguments,
                                             String content) {
        MemorySegment argumentArray = arena.allocate(
                MemoryLayout.sequenceLayout((long) arguments.size(), ValueLayout.JAVA_LONG));
        for (int i = 0; i < arguments.size(); i++) {
            argumentArray.set(ValueLayout.JAVA_LONG, (long) i * 8L,
                    cString(arguments.get(i)).address());
        }
        MemorySegment unsaved = MemorySegment.NULL;
        int unsavedCount = 0;
        if (content != null) {
            unsavedCount = 1;
            unsaved = arena.allocate(CX_UNSAVED_FILE);
            unsaved.set(WORD, 0L, cString(sourceFile).address());
            unsaved.set(WORD, 8L, cString(content).address());
            unsaved.set(WORD, 16L, (long) content.getBytes(StandardCharsets.UTF_8).length);
        }
        try {
            return (MemorySegment) parseTranslationUnit.invokeExact(
                    index,
                    cString(sourceFile),
                    argumentArray,
                    arguments.size(),
                    unsaved,
                    unsavedCount,
                    0);
        } catch (Throwable ex) {
            throw new FrontendException("failed to parse " + sourceFile, ex);
        }
    }

    /**
     * A string in the memory of the native library, ended by a zero byte.
     *
     * <p>The strings that the parser reads are ended by a zero byte, and
     * the allocator of the foreign function API does not add one.
     */
    private MemorySegment cString(String text) {
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        MemorySegment segment = arena.allocate(bytes.length + 1L);
        MemorySegment.copy(bytes, 0, segment, ValueLayout.JAVA_BYTE, 0L, bytes.length);
        segment.set(ValueLayout.JAVA_BYTE, bytes.length, (byte) 0);
        return segment;
    }

    /** Releases a translation unit. */
    public void disposeTranslationUnit(MemorySegment unit) {
        try {
            disposeTranslationUnit.invokeExact(unit);
        } catch (Throwable ex) {
            throw new FrontendException("clang_disposeTranslationUnit failed", ex);
        }
    }

    /** The root cursor of a translation unit. */
    public MemorySegment translationUnitCursor(MemorySegment unit) {
        try {
            return callWithAllocator(translationUnitCursor, unit);
        } catch (Throwable ex) {
            throw new FrontendException("clang_getTranslationUnitCursor failed", ex);
        }
    }

    /**
     * The visitor libclang calls for every child of a cursor.
     */
    public interface Visitor {
        /**
         * @param cursor the child cursor
         * @param parent the parent cursor
         * @param data   the client data passed to the visit call
         * @return 1 to continue, 2 to recurse into the child, 0 to stop
         */
        int visit(MemorySegment cursor, MemorySegment parent, MemorySegment data);
    }

    /**
     * Builds the native stub that the visitor is called through.
     *
     * <p>The descriptor declares the two cursors as pointers. A cursor is four
     * machine words, and on every 64 bit ABI a structure that large is passed
     * in memory, that is, as a pointer to a copy that the caller owns. The stub
     * therefore receives pointers and hands the visitor the structures
     * themselves.
     */
    public MemorySegment visitorStub(Visitor visitor) {
        try {
            MethodHandle handle = MethodHandles.lookup()
                    .findVirtual(Visitor.class, "visit",
                            MethodType.methodType(int.class, MemorySegment.class,
                                    MemorySegment.class, MemorySegment.class))
                    .bindTo(new DereferencingVisitor(visitor));
            FunctionDescriptor descriptor = FunctionDescriptor.of(ValueLayout.JAVA_INT,
                    ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.ADDRESS);
            return linker.upcallStub(handle, descriptor, arena);
        } catch (Throwable ex) {
            throw new FrontendException("failed to create the visitor stub", ex);
        }
    }

    /** The structure behind a pointer that a native caller passed by reference. */
    public static MemorySegment structureAt(MemorySegment pointer) {
        if (pointer == null || pointer.equals(MemorySegment.NULL)) {
            return MemorySegment.NULL;
        }
        return pointer.reinterpret(CX_CURSOR.byteSize());
    }

    /** Turns the pointers of the native callback into the structures themselves. */
    private static final class DereferencingVisitor implements Visitor {
        private final Visitor delegate;

        DereferencingVisitor(Visitor delegate) {
            this.delegate = delegate;
        }

        @Override
        public int visit(MemorySegment cursorPointer,
                         MemorySegment parentPointer,
                         MemorySegment data) {
            return delegate.visit(structureAt(cursorPointer),
                    structureAt(parentPointer), data);
        }
    }

    /**
     * The visitor libclang calls for every file that a translation unit
     * includes.
     */
    public interface InclusionVisitor {
        /**
         * @param file   the file that is included
         * @param stack  the places where the file is included
         * @param length the number of those places
         * @param data   the client data passed to the call
         */
        void included(MemorySegment file, MemorySegment stack, int length, MemorySegment data);
    }

    /**
     * Builds the native stub that the visitor is called through.
     *
     * <p>The descriptor is the one of libclang's own visitor: the file, the
     * stack of the places where it is included, the number of those places
     * and the client data. The file is a pointer, for libclang passes it as
     * one, and the name of it is read with the call of the library.
     */
    public MemorySegment inclusionStub(InclusionVisitor visitor) {
        try {
            MethodHandle handle = MethodHandles.lookup()
                    .findVirtual(InclusionVisitor.class, "included",
                            MethodType.methodType(void.class, MemorySegment.class,
                                    MemorySegment.class, int.class, MemorySegment.class))
                    .bindTo(visitor);
            FunctionDescriptor descriptor = FunctionDescriptor.ofVoid(
                    ValueLayout.ADDRESS, ValueLayout.ADDRESS,
                    ValueLayout.JAVA_INT, ValueLayout.ADDRESS);
            return linker.upcallStub(handle, descriptor, arena);
        } catch (Throwable ex) {
            throw new FrontendException("failed to create the inclusion stub", ex);
        }
    }

    /**
     * The files that a translation unit includes.
     *
     * <p>The parser reports every file that it read, and the headers of the
     * project among them. That tells the frontend which translation unit a
     * header belongs to, and so with which flags the header has to be parsed.
     *
     * @param unit the translation unit
     * @return the paths of the files that it includes
     */
    public Set<String> inclusionsOf(MemorySegment unit) {
        Set<String> paths = new LinkedHashSet<>();
        MemorySegment stub = inclusionStub((file, stack, length, data) -> {
            try {
                paths.add(takeString(callWithAllocator(getFileName, file)));
            } catch (Throwable ex) {
                // An exception that leaves a callback of the native library
                // takes the process with it, so the file is left out
                // instead.
            }
        });
        try {
            getInclusions.invokeExact(unit, stub, MemorySegment.NULL);
        } catch (Throwable ex) {
            throw new FrontendException("clang_getInclusions failed", ex);
        }
        paths.remove("");
        return paths;
    }

    /** Visits the children of a cursor. */
    public int visitChildren(MemorySegment cursor, MemorySegment stub) {
        try {
            return (int) visitChildren.invokeExact(cursor, stub, MemorySegment.NULL);
        } catch (Throwable ex) {
            throw new FrontendException("clang_visitChildren failed", ex);
        }
    }

    /** The kind of a cursor. */
    public int cursorKind(MemorySegment cursor) {
        try {
            return (int) cursorKind.invokeExact(cursor);
        } catch (Throwable ex) {
            throw new FrontendException("clang_getCursorKind failed", ex);
        }
    }

    /**
     * The raw structure behind a string valued call.
     *
     * <p>It exists for diagnostics: it shows what the native library actually
     * returned, so that a binding problem can be told apart from a data
     * problem.
     */
    public MemorySegment rawCursorKindSpelling(int kind) {
        try {
            return callWithAllocator(cursorKindSpelling, kind);
        } catch (Throwable ex) {
            throw new FrontendException("clang_getCursorKindSpelling failed", ex);
        }
    }

    /** The name of a cursor kind, for example "ClassDecl". */
    public String cursorKindSpelling(int kind) {
        try {
            return takeString(callWithAllocator(cursorKindSpelling, kind));
        } catch (Throwable ex) {
            throw new FrontendException("clang_getCursorKindSpelling failed", ex);
        }
    }

    /** The name of a cursor, for example "Order". */
    public String cursorSpelling(MemorySegment cursor) {
        try {
            return takeString(callWithAllocator(cursorSpelling, cursor));
        } catch (Throwable ex) {
            throw new FrontendException("clang_getCursorSpelling failed", ex);
        }
    }

    /** The type of a cursor. */
    public MemorySegment cursorType(MemorySegment cursor) {
        try {
            return callWithAllocator(cursorType, cursor);
        } catch (Throwable ex) {
            throw new FrontendException("clang_getCursorType failed", ex);
        }
    }

    /** The result type of a cursor. */
    public MemorySegment cursorResultType(MemorySegment cursor) {
        try {
            return callWithAllocator(cursorResultType, cursor);
        } catch (Throwable ex) {
            throw new FrontendException("clang_getCursorResultType failed", ex);
        }
    }

    /** The semantic parent of a cursor: the namespace or class it belongs to. */
    public MemorySegment cursorSemanticParent(MemorySegment cursor) {
        try {
            return callWithAllocator(cursorSemanticParent, cursor);
        } catch (Throwable ex) {
            throw new FrontendException("clang_getCursorSemanticParent failed", ex);
        }
    }

    /** The lexical parent of a cursor. */
    public MemorySegment cursorLexicalParent(MemorySegment cursor) {
        try {
            return callWithAllocator(cursorLexicalParent, cursor);
        } catch (Throwable ex) {
            throw new FrontendException("clang_getCursorLexicalParent failed", ex);
        }
    }

    /** The declaration a cursor refers to, or a null cursor. */
    public MemorySegment cursorReferenced(MemorySegment cursor) {
        try {
            return callWithAllocator(cursorReferenced, cursor);
        } catch (Throwable ex) {
            throw new FrontendException("clang_getCursorReferenced failed", ex);
        }
    }

    /** Whether the cursor is the null cursor. */
    public boolean cursorIsNull(MemorySegment cursor) {
        try {
            return ((int) cursorIsNull.invokeExact(cursor)) != 0;
        } catch (Throwable ex) {
            throw new FrontendException("clang_Cursor_isNull failed", ex);
        }
    }

    /**
     * The access specifier of a member: 1 public, 2 protected, 3 private,
     * 0 when the cursor has no access specifier at all.
     */
    public int cursorAccessSpecifier(MemorySegment cursor) {
        try {
            return (int) cursorAccessSpecifier.invokeExact(cursor);
        } catch (Throwable ex) {
            throw new FrontendException("clang_getCXXAccessSpecifier failed", ex);
        }
    }

    /** The linkage of a declaration: 1 none, 2 internal, 3 external. */
    public int cursorLinkage(MemorySegment cursor) {
        try {
            return (int) cursorLinkage.invokeExact(cursor);
        } catch (Throwable ex) {
            throw new FrontendException("clang_getCursorLinkage failed", ex);
        }
    }

    /** The kind of a binary operator, used to recognise the short circuit ones. */
    public int cursorBinaryOperatorKind(MemorySegment cursor) {
        try {
            return (int) cursorBinaryOperatorKind.invokeExact(cursor);
        } catch (Throwable ex) {
            throw new FrontendException("clang_getCursorBinaryOperatorKind failed", ex);
        }
    }

    /** The name of a binary operator, for example "&&". */
    public String binaryOperatorSpelling(int kind) {
        try {
            return takeString(callWithAllocator(binaryOperatorKindSpelling, kind));
        } catch (Throwable ex) {
            throw new FrontendException("clang_getBinaryOperatorKindSpelling failed", ex);
        }
    }

    /** The number of parameters of a function or method cursor. */
    public int cursorNumArguments(MemorySegment cursor) {
        try {
            return (int) cursorNumArguments.invokeExact(cursor);
        } catch (Throwable ex) {
            throw new FrontendException("clang_Cursor_getNumArguments failed", ex);
        }
    }

    /** Whether a method is static. */
    public boolean cursorIsStatic(MemorySegment cursor) {
        try {
            return ((int) cursorIsStatic.invokeExact(cursor)) != 0;
        } catch (Throwable ex) {
            throw new FrontendException("clang_CXXMethod_isStatic failed", ex);
        }
    }

    /**
     * The storage class of a declaration.
     *
     * <p>{@code clang_CXXMethod_isStatic} answers for the methods of a class
     * only: it asks the declaration whether it is a static method, and a
     * static data member is not a method. The storage class is the question
     * that every declaration can answer.
     */
    public int cursorStorageClass(MemorySegment cursor) {
        try {
            return (int) cursorStorageClass.invokeExact(cursor);
        } catch (Throwable ex) {
            throw new FrontendException("clang_Cursor_getStorageClass failed", ex);
        }
    }

    /** Whether a method is virtual. */
    public boolean cursorIsVirtual(MemorySegment cursor) {
        try {
            return ((int) cursorIsVirtual.invokeExact(cursor)) != 0;
        } catch (Throwable ex) {
            throw new FrontendException("clang_CXXMethod_isVirtual failed", ex);
        }
    }

    /** Whether a record is abstract. */
    public boolean recordIsAbstract(MemorySegment cursor) {
        try {
            return ((int) recordIsAbstract.invokeExact(cursor)) != 0;
        } catch (Throwable ex) {
            throw new FrontendException("clang_CXXRecord_isAbstract failed", ex);
        }
    }

    /** The name of a type, for example "std::vector&lt;int&gt;". */
    public String typeSpelling(MemorySegment type) {
        try {
            return takeString(callWithAllocator(typeSpelling, type));
        } catch (Throwable ex) {
            throw new FrontendException("clang_getTypeSpelling failed", ex);
        }
    }

    /** The name of a type kind, for example "Record". */
    public String typeKindSpelling(int kind) {
        try {
            return takeString(callWithAllocator(typeKindSpelling, kind));
        } catch (Throwable ex) {
            throw new FrontendException("clang_getTypeKindSpelling failed", ex);
        }
    }

    /** The canonical form of a type. */
    public MemorySegment canonicalType(MemorySegment type) {
        try {
            return callWithAllocator(canonicalType, type);
        } catch (Throwable ex) {
            throw new FrontendException("clang_getCanonicalType failed", ex);
        }
    }

    /** The type a pointer or reference points at. */
    public MemorySegment pointeeType(MemorySegment type) {
        try {
            return callWithAllocator(pointeeType, type);
        } catch (Throwable ex) {
            throw new FrontendException("clang_getPointeeType failed", ex);
        }
    }

    /** The element type of an array or of a container. */
    public MemorySegment elementType(MemorySegment type) {
        try {
            return callWithAllocator(elementType, type);
        } catch (Throwable ex) {
            throw new FrontendException("clang_getElementType failed", ex);
        }
    }

    /** The declaration of a type. */
    public MemorySegment typeDeclaration(MemorySegment type) {
        try {
            return callWithAllocator(typeDeclaration, type);
        } catch (Throwable ex) {
            throw new FrontendException("clang_getTypeDeclaration failed", ex);
        }
    }

    /** The number of parameter types of a function type. */
    public int typeNumArgs(MemorySegment type) {
        try {
            return (int) numArgTypes.invokeExact(type);
        } catch (Throwable ex) {
            throw new FrontendException("clang_getNumArgTypes failed", ex);
        }
    }


    /**
     * The kind of the declaration that a template stands for.
     *
     * <p>A class template and a function template are cursors of their own,
     * and this is the kind of the declaration that the template declares: a
     * class for a class template, a function for a function template. It is
     * also what tells a class template from a struct template, which the
     * cursor of the template itself does not: both of them are a
     * {@code CXCursor_ClassTemplate}.
     *
     * @param cursor the cursor of the template
     * @return the kind of the templated declaration
     */
    public int templateCursorKind(MemorySegment cursor) {
        try {
            return (int) templateCursorKind.invokeExact(cursor);
        } catch (Throwable ex) {
            throw new FrontendException("clang_getTemplateCursorKind failed", ex);
        }
    }

    /** One parameter type of a function type. */
    public MemorySegment typeArg(MemorySegment type, int index) {
        try {
            return callWithAllocator(argType, type, index);
        } catch (Throwable ex) {
            throw new FrontendException("clang_getArgType failed", ex);
        }
    }

    /** Whether a type is const qualified. */
    public boolean typeIsConst(MemorySegment type) {
        try {
            return ((int) isConstQualified.invokeExact(type)) != 0;
        } catch (Throwable ex) {
            throw new FrontendException("clang_isConstQualifiedType failed", ex);
        }
    }

    /** The location of a cursor, as the raw structure. */
    public MemorySegment cursorLocation(MemorySegment cursor) {
        try {
            return callWithAllocator(cursorLocationHandle, cursor);
        } catch (Throwable ex) {
            throw new FrontendException("clang_getCursorLocation failed", ex);
        }
    }

    /** The spelling location of a cursor, as the raw structure. */
    public MemorySegment spellingLocation(MemorySegment cursor) {
        try {
            MemorySegment range = callWithAllocator(cursorExtent, cursor);
            return callWithAllocator(spellingLocationHandle, range);
        } catch (Throwable ex) {
            throw new FrontendException("clang_getSpellingLocation failed", ex);
        }
    }

    /** The first line of a cursor's extent. */
    public int cursorStartLine(MemorySegment cursor) {
        return cursorLocation(cursor, true).line();
    }

    /** The last line of a cursor's extent. */
    public int cursorEndLine(MemorySegment cursor) {
        return cursorLocation(cursor, false).line();
    }

    /**
     * The extent of a cursor: the lines and the columns it stands in.
     *
     * <p>The columns are what tells two expressions of the same line apart.
     * The nested calls of {@code a.b().c()} all begin at the same place, and
     * only the column of their end tells the inner call from the outer one.
     *
     * @param cursor the cursor to measure
     * @return the first line, the first column, the last line and the last
     *         column of the cursor
     */
    public int[] cursorExtentOf(MemorySegment cursor) {
        MemorySegment range = callWithAllocator(cursorExtent, cursor);
        int[] start = expansionOf(callWithAllocator(rangeStart, range));
        int[] end = expansionOf(callWithAllocator(rangeEnd, range));
        return new int[] {start[0], start[1], end[0], end[1]};
    }

    /** The line and the column of a raw source position. */
    private int[] expansionOf(MemorySegment raw) {
        try {
            MemorySegment fileOut = arena.allocate(ValueLayout.ADDRESS);
            MemorySegment lineOut = arena.allocate(ValueLayout.JAVA_INT);
            MemorySegment columnOut = arena.allocate(ValueLayout.JAVA_INT);
            MemorySegment offsetOut = arena.allocate(ValueLayout.JAVA_INT);
            expansionLocation.invokeExact(raw, fileOut, lineOut, columnOut, offsetOut);
            return new int[] {
                lineOut.get(ValueLayout.JAVA_INT, 0),
                columnOut.get(ValueLayout.JAVA_INT, 0)
            };
        } catch (Throwable ex) {
            throw new FrontendException("failed to resolve the location of a cursor", ex);
        }
    }

    /**
     * A stable identity of a cursor.
     *
     * <p>The identity is the address of the node the cursor points at, which
     * lets the frontend link a cursor to the declaration it belongs to.
     */
    public long cursorId(MemorySegment cursor) {
        return LibClang.dataOf(cursor, 0).address();
    }

    /**
     * The identity of the file a cursor belongs to.
     *
     * <p>The name of the file is not read, because the native library does not
     * hand it out safely on this platform. The identity is enough to tell the
     * file of the translation unit apart from the files it includes.
     */
    public long cursorFileId(MemorySegment cursor) {
        try {
            MemorySegment range = callWithAllocator(cursorExtent, cursor);
            MemorySegment raw = callWithAllocator(rangeStart, range);
            MemorySegment fileOut = arena.allocate(ValueLayout.ADDRESS);
            MemorySegment lineOut = arena.allocate(ValueLayout.JAVA_INT);
            MemorySegment columnOut = arena.allocate(ValueLayout.JAVA_INT);
            MemorySegment offsetOut = arena.allocate(ValueLayout.JAVA_INT);
            expansionLocation.invokeExact(raw, fileOut, lineOut, columnOut, offsetOut);
            MemorySegment file = (MemorySegment) ValueLayout.ADDRESS.varHandle().get(fileOut, 0L);
            return file.address();
        } catch (Throwable ex) {
            throw new FrontendException("failed to resolve the file of a cursor", ex);
        }
    }

    /**
     * The path of the file that a cursor stands in.
     *
     * <p>The name of the file is read with the presumed location of the
     * cursor. The name of the file itself cannot be read on this platform:
     * the function that hands it out faults inside the native library, and
     * the presumed location goes around that function.
     *
     * <p>The path is the one that the parser knows the file by, which is
     * an absolute path. It is null when the cursor stands nowhere, which
     * happens for a declaration that the language does not give a place to.
     *
     * @param cursor the cursor to locate
     * @return the path of the file, or null when there is none
     */
    public String cursorFilePath(MemorySegment cursor) {
        try {
            MemorySegment location = callWithAllocator(cursorLocationHandle, cursor);
            // The name is handed out as a structure of two words, and the
            // buffer that receives it has to be of that size.
            MemorySegment nameOut = arena.allocate(CX_STRING);
            MemorySegment lineOut = arena.allocate(ValueLayout.JAVA_INT);
            MemorySegment columnOut = arena.allocate(ValueLayout.JAVA_INT);
            presumedLocation.invokeExact(location, nameOut, lineOut, columnOut);
            String path = takeString(nameOut);
            return path == null || path.isBlank() ? null : path;
        } catch (Throwable ex) {
            throw new FrontendException("failed to resolve the file of a cursor", ex);
        }
    }

    /** A resolved source position. */
    public record Location(int line, int column) {
    }

    private Location cursorLocation(MemorySegment cursor, boolean start) {
        try {
            MemorySegment range = callWithAllocator(cursorExtent, cursor);
            MemorySegment raw = start
                    ? callWithAllocator(rangeStart, range)
                    : callWithAllocator(rangeEnd, range);
            MemorySegment fileOut = arena.allocate(ValueLayout.ADDRESS);
            MemorySegment lineOut = arena.allocate(ValueLayout.JAVA_INT);
            MemorySegment columnOut = arena.allocate(ValueLayout.JAVA_INT);
            MemorySegment offsetOut = arena.allocate(ValueLayout.JAVA_INT);
            expansionLocation.invokeExact(raw, fileOut, lineOut, columnOut, offsetOut);
            int line = lineOut.get(ValueLayout.JAVA_INT, 0);
            int column = columnOut.get(ValueLayout.JAVA_INT, 0);
            // The name of the file is not read here. The native library hands
            // out a file handle that cannot be dereferenced safely on this
            // platform, and the identity of the file is enough to tell the
            // file of the translation unit apart from the files it includes.
            return new Location(line, column);
        } catch (Throwable ex) {
            throw new FrontendException("failed to resolve the location of a cursor", ex);
        }
    }

    /** The diagnostics of a translation unit. */
    public List<Diagnostic> diagnostics(MemorySegment unit) {
        List<Diagnostic> out = new ArrayList<>();
        int count = diagnosticCount(unit);
        if (count <= 0) {
            return out;
        }
        DiagnosticMode mode = resolveDiagnosticMode(unit);
        for (int i = 0; i < count; i++) {
            out.add(mode == DiagnosticMode.POINTER
                    ? pointerDiagnostic(unit, i)
                    : structureDiagnostic(unit, i));
        }
        return out;
    }

    /** The number of diagnostics of a translation unit. */
    public int diagnosticCount(MemorySegment unit) {
        try {
            return (int) numDiagnostics.invokeExact(unit);
        } catch (Throwable ex) {
            throw new FrontendException("clang_getNumDiagnostics failed", ex);
        }
    }

    /**
     * Finds out how the build in use hands out a diagnostic.
     *
     * <p>The first diagnostic of the translation unit is asked for with the
     * layout of the upstream header. A build that follows the header fills
     * the buffer with the diagnostic. A build that hands out a pointer reads
     * the buffer as if it were a translation unit; the buffer is empty, so
     * the library finds nothing to report and leaves the buffer alone.
     */
    private DiagnosticMode resolveDiagnosticMode(MemorySegment unit) {
        if (diagnosticMode != null) {
            return diagnosticMode;
        }
        boolean structure = false;
        try {
            MethodHandle probe = handle("clang_getDiagnostic",
                    FunctionDescriptor.of(CX_DIAGNOSTIC, ValueLayout.ADDRESS, ValueLayout.JAVA_INT));
            MemorySegment diagnostic = (MemorySegment) probe.invokeWithArguments(
                    new EmptyAllocator(), unit, 0);
            for (int i = 0; i < CX_DIAGNOSTIC.byteSize() / 8; i++) {
                if (diagnostic.get(WORD, (long) i * 8L) != 0) {
                    structure = true;
                    break;
                }
            }
            if (structure) {
                try {
                    handle("clang_disposeDiagnostic", FunctionDescriptor.ofVoid(CX_DIAGNOSTIC))
                            .invokeExact(diagnostic);
                } catch (Throwable ignored) {
                    // The diagnostic is released by the library with the unit.
                }
            }
        } catch (Throwable ex) {
            structure = false;
        }
        diagnosticMode = structure ? DiagnosticMode.STRUCTURE : DiagnosticMode.POINTER;
        bindDiagnostics(diagnosticMode);
        return diagnosticMode;
    }

    /** Binds the diagnostic functions for the way the build hands them out. */
    private void bindDiagnostics(DiagnosticMode mode) {
        if (mode == DiagnosticMode.POINTER) {
            this.getDiagnostic = handle("clang_getDiagnostic",
                    FunctionDescriptor.of(ValueLayout.JAVA_LONG, ValueLayout.ADDRESS, ValueLayout.JAVA_INT));
            this.diagnosticSeverity = handle("clang_getDiagnosticSeverity",
                    FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.JAVA_LONG));
            this.diagnosticSpelling = handle("clang_getDiagnosticSpelling",
                    FunctionDescriptor.of(CX_STRING, ValueLayout.JAVA_LONG));
            this.diagnosticLocation = handle("clang_getDiagnosticLocation",
                    FunctionDescriptor.of(CX_SOURCE_LOCATION, ValueLayout.JAVA_LONG));
            this.disposeDiagnostic = handle("clang_disposeDiagnostic",
                    FunctionDescriptor.ofVoid(ValueLayout.JAVA_LONG));
        } else {
            this.getDiagnostic = handle("clang_getDiagnostic",
                    FunctionDescriptor.of(CX_DIAGNOSTIC, ValueLayout.ADDRESS, ValueLayout.JAVA_INT));
            this.diagnosticSeverity = handle("clang_getDiagnosticSeverity",
                    FunctionDescriptor.of(ValueLayout.JAVA_INT, CX_DIAGNOSTIC));
            this.diagnosticSpelling = handle("clang_getDiagnosticSpelling",
                    FunctionDescriptor.of(CX_STRING, CX_DIAGNOSTIC));
            this.diagnosticLocation = handle("clang_getDiagnosticLocation",
                    FunctionDescriptor.of(CX_SOURCE_LOCATION, CX_DIAGNOSTIC));
            this.disposeDiagnostic = handle("clang_disposeDiagnostic",
                    FunctionDescriptor.ofVoid(CX_DIAGNOSTIC));
        }
    }

    /** Reads a diagnostic from a build that hands it out as a pointer. */
    private Diagnostic pointerDiagnostic(MemorySegment unit, int index) {
        try {
            long value = (long) getDiagnostic.invokeExact(unit, index);
            int severity = (int) diagnosticSeverity.invokeExact(value);
            String message = takeString(callWithAllocator(diagnosticSpelling, value));
            MemorySegment location = callWithAllocator(diagnosticLocation, value);
            Position position = positionOf(location);
            disposeDiagnostic.invokeExact(value);
            return new Diagnostic(severity, message, position.file(),
                    position.line(), position.column());
        } catch (Throwable ex) {
            throw new FrontendException("failed to read a diagnostic", ex);
        }
    }

    /** Reads a diagnostic from a build that hands it out as a structure. */
    private Diagnostic structureDiagnostic(MemorySegment unit, int index) {
        try {
            MemorySegment diagnostic = callWithAllocator(getDiagnostic, unit, index);
            int severity = (int) diagnosticSeverity.invokeExact(diagnostic);
            String message = takeString(callWithAllocator(diagnosticSpelling, diagnostic));
            MemorySegment location = callWithAllocator(diagnosticLocation, diagnostic);
            Position position = positionOf(location);
            disposeDiagnostic.invokeExact(diagnostic);
            return new Diagnostic(severity, message, position.file(),
                    position.line(), position.column());
        } catch (Throwable ex) {
            throw new FrontendException("failed to read a diagnostic", ex);
        }
    }

    /** The place a source location stands in. */
    private record Position(String file, int line, int column) {
    }

    /**
     * The place of a source location.
     *
     * <p>The name of the file is read with the presumed location, for the
     * name of the file itself cannot be read safely on this platform. The
     * presumed location is the place as it is written in the source, which
     * is the place that a reader of a diagnostic expects to see.
     */
    private Position positionOf(MemorySegment location) {
        try {
            MemorySegment nameOut = arena.allocate(CX_STRING);
            MemorySegment lineOut = arena.allocate(ValueLayout.JAVA_INT);
            MemorySegment columnOut = arena.allocate(ValueLayout.JAVA_INT);
            presumedLocation.invokeExact(location, nameOut, lineOut, columnOut);
            String file = takeString(nameOut);
            int line = lineOut.get(ValueLayout.JAVA_INT, 0);
            int column = columnOut.get(ValueLayout.JAVA_INT, 0);
            return new Position(file == null || file.isBlank() ? null : file, line, column);
        } catch (Throwable ex) {
            throw new FrontendException("failed to resolve the position of a diagnostic", ex);
        }
    }

    /**
     * Calls a function that returns a structure by value.
     *
     * <p>The foreign linker passes the buffer that receives such a structure
     * through an extra allocator argument, so every structure returning call
     * has to supply one.
     */
    private MemorySegment callWithAllocator(MethodHandle handle, Object... arguments) {
        Object[] full = new Object[arguments.length + 1];
        full[0] = arena;
        System.arraycopy(arguments, 0, full, 1, arguments.length);
        try {
            return (MemorySegment) handle.invokeWithArguments(full);
        } catch (Throwable ex) {
            throw new FrontendException("a libclang call failed", ex);
        }
    }

    // ---- raw diagnostics ----------------------------------------------------

    /** The extent of a cursor, as the raw structure. */
    public MemorySegment rawExtent(MemorySegment cursor) {
        try {
            return callWithAllocator(cursorExtent, cursor);
        } catch (Throwable ex) {
            throw new FrontendException("clang_getCursorExtent failed", ex);
        }
    }

    /** The start of an extent, as the raw structure. */
    public MemorySegment rawRangeStart(MemorySegment range) {
        try {
            return callWithAllocator(rangeStart, range);
        } catch (Throwable ex) {
            throw new FrontendException("clang_getRangeStart failed", ex);
        }
    }

    /** The end of an extent, as the raw structure. */
    public MemorySegment rawRangeEnd(MemorySegment range) {
        try {
            return callWithAllocator(rangeEnd, range);
        } catch (Throwable ex) {
            throw new FrontendException("clang_getRangeEnd failed", ex);
        }
    }

    /** A description of a location, without dereferencing the file pointer. */
    public String rawExpansion(MemorySegment location) {
        try {
            MemorySegment fileOut = arena.allocate(ValueLayout.ADDRESS);
            MemorySegment lineOut = arena.allocate(ValueLayout.JAVA_INT);
            MemorySegment columnOut = arena.allocate(ValueLayout.JAVA_INT);
            MemorySegment offsetOut = arena.allocate(ValueLayout.JAVA_INT);
            expansionLocation.invokeExact(location, fileOut, lineOut, columnOut, offsetOut);
            MemorySegment file = (MemorySegment) ValueLayout.ADDRESS.varHandle().get(fileOut, 0L);
            return "file=0x" + Long.toHexString(file.address())
                    + " line=" + lineOut.get(ValueLayout.JAVA_INT, 0)
                    + " column=" + columnOut.get(ValueLayout.JAVA_INT, 0)
                    + " offset=" + offsetOut.get(ValueLayout.JAVA_INT, 0);
        } catch (Throwable ex) {
            throw new FrontendException("clang_getExpansionLocation failed", ex);
        }
    }

    /** The words of a raw structure, for diagnostics. */
    public static String words(MemorySegment segment) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i * 8L < segment.byteSize(); i++) {
            sb.append(" word").append(i).append("=0x")
              .append(Long.toHexString(segment.get(WORD, (long) i * 8L)));
        }
        return sb.toString();
    }

    /** The file that a location belongs to, without reading the name. */
    public MemorySegment rawFile(MemorySegment location) {
        try {
            MemorySegment fileOut = arena.allocate(ValueLayout.ADDRESS);
            MemorySegment lineOut = arena.allocate(ValueLayout.JAVA_INT);
            MemorySegment columnOut = arena.allocate(ValueLayout.JAVA_INT);
            MemorySegment offsetOut = arena.allocate(ValueLayout.JAVA_INT);
            expansionLocation.invokeExact(location, fileOut, lineOut, columnOut, offsetOut);
            return (MemorySegment) ValueLayout.ADDRESS.varHandle().get(fileOut, 0L);
        } catch (Throwable ex) {
            throw new FrontendException("clang_getExpansionLocation failed", ex);
        }
    }

    // ---- string helpers -----------------------------------------------------

    /**
     * The text of a string structure.
     *
     * <p>The structure is not released, so the caller keeps ownership of it.
     */
    public String cStringOf(MemorySegment cxString) {
        try {
            MemorySegment pointer = (MemorySegment) cString.invokeExact(cxString);
            return pointer.equals(MemorySegment.NULL) ? "" : readCString(pointer);
        } catch (Throwable ex) {
            throw new FrontendException("clang_getCString failed", ex);
        }
    }

    /**
     * Reads a CXString and releases it.
     *
     * <p>A CXString owns its buffer, so it has to be disposed even when the
     * caller only wants to look at the text.
     */
    private String takeString(MemorySegment cxString) {
        try {
            MemorySegment pointer = (MemorySegment) cString.invokeExact(cxString);
            String text = pointer.equals(MemorySegment.NULL) ? "" : readCString(pointer);
            disposeString.invokeExact(cxString);
            return text;
        } catch (Throwable ex) {
            throw new FrontendException("failed to read a string from libclang", ex);
        }
    }

    /**
     * Reads a null terminated string.
     *
     * <p>The segment that the pointer names has no known length, so it is
     * reinterpreted with a generous bound and the bytes are read until the
     * terminator.
     */
    private String readCString(MemorySegment pointer) {
        MemorySegment text = MemorySegment.ofAddress(pointer.address())
                .reinterpret(MAX_STRING_BYTES);
        byte[] bytes = new byte[(int) MAX_STRING_BYTES];
        int length = 0;
        while (length < bytes.length && text.get(ValueLayout.JAVA_BYTE, length) != 0) {
            bytes[length] = text.get(ValueLayout.JAVA_BYTE, length);
            length++;
        }
        return new String(bytes, 0, length, StandardCharsets.UTF_8);
    }

}
