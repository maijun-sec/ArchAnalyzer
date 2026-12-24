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

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.annotation.JsonCreator;
import io.github.maijunsec.archanalyzer.core.frontend.CommentStyle;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * The language-neutral form of the intermediate model.
 *
 * <p>The core does not care which language a system is written in, and it
 * should not care which language the frontend that read that system is
 * written in either. This is the contract that makes that true: a frontend
 * of any language writes the model in this form, and the core reads it.
 *
 * <p>The form carries everything the metric engine needs and nothing it does
 * not:
 *
 * <ul>
 *   <li>the packages, the types, their attributes and their members;</li>
 *   <li>the four kinds of relation between them (ACCESS, CALL, REFER, INHERIT),
 *       which is where the coupling, the cohesion and the package graph come
 *       from;</li>
 *   <li>the sizes and the complexity of every member, which only the frontend
 *       can measure because only the frontend sees the source text;</li>
 *   <li>the data accesses, the calls and the call chains of every member;</li>
 *   <li>the comment style of the language, because the size of a member and
 *       the shape of its lines depend on what counts as a comment;</li>
 *   <li>the visibility of the members and of the attributes, because how much
 *       of a type is visible from the outside is a measure of its
 *       encapsulation;</li>
 *   <li>the type that a member returns, because a returned type is a
 *       dependency of the member just as much as a parameter type is.</li>
 * </ul>
 *
 * <p>What is deliberately <em>not</em> here: the type hierarchy is given as
 * the names of the supertypes rather than as a graph of its own, and the
 * "own data" of a member is not given either. Both are derived when the model
 * is loaded, so that every frontend produces the same model for the same code.
 */
public final class ModelJson {

    /**
     * The version of the contract.
     *
     * <p>Version 2 adds the visibility of the members and of the attributes,
     * the type that a member returns, and the imports of the file of a type
     * that nothing in the file uses. The last one is optional: a file that
     * does not state it says nothing about its imports, so it is read as a
     * type that has none. A file of version 1 is still read: the levels it
     * does not state are derived from what it does state.
     *
     * <p>Version 3 adds the accesses to global data: the edges of the kind
     * GLOBAL_ACCESS, which say which member reads which global variable. A
     * file of version 2 is still read: it holds no such edge, so the model
     * it produces simply says nothing about the accesses to global data.
     *
     * <p>Version 4 adds the fact that a type is exposed to the other modules:
     * the export statement of the language says it, and only the frontend
     * that reads the language can know it. A file of version 3 is still
     * read: it does not state the fact, so the types it holds are read as
     * types that are not exposed.
     */
    public static final int VERSION = 5;

    private ModelJson() {
    }

    /** The whole model. */
    public record Document(int version,
                           String name,
                           String language,
                           CommentStyle commentStyle,
                           List<PackageDto> packages,
                           List<TypeDto> types,
                           List<RelationDto> relations,
                           ReferencesDto references) {
        public Document {
            packages = packages == null ? List.of() : List.copyOf(packages);
            types = types == null ? List.of() : List.copyOf(types);
            relations = relations == null ? List.of() : List.copyOf(relations);
        }
    }

    /**
     * A package, a namespace or a directory.
     *
     * <p>The packages that hold no type of their own carry their free
     * functions and their global variables, which is where the code of C,
     * C++ and of a script belongs when it is not inside a type.
     */
    public record PackageDto(String fqn,
                              String simpleName,
                              String kind,
                              String parent,
                              String sourceFile,
                              int startLine,
                              int endLine,
                              List<AttributeDto> attributes,
                              List<MemberDto> members,
                              List<String> imports) {
        public PackageDto {
            attributes = attributes == null ? List.of() : List.copyOf(attributes);
            members = members == null ? List.of() : List.copyOf(members);
            imports = imports == null ? List.of() : List.copyOf(imports);
        }
    }

    /** A type, with the state it holds and the behaviour it offers. */
    public record TypeDto(String fqn,
                           String simpleName,
                           String kind,
                           boolean isAbstract,
                           String packageFqn,
                           String sourceFile,
                           int startLine,
                           int endLine,
                           List<String> supertypes,
                           List<AttributeDto> attributes,
                           List<MemberDto> members,
                           List<String> unusedImports,
                           boolean exported) {
        public TypeDto {
            supertypes = supertypes == null ? List.of() : List.copyOf(supertypes);
            attributes = attributes == null ? List.of() : List.copyOf(attributes);
            members = members == null ? List.of() : List.copyOf(members);
            unusedImports = unusedImports == null ? List.of() : List.copyOf(unusedImports);
        }

        /**
         * A type without unused imports.
         *
         * <p>A file written before the imports were recorded says nothing
         * about them, so it is read as a type that has none.
         */
        public TypeDto(String fqn,
                       String simpleName,
                       String kind,
                       boolean isAbstract,
                       String packageFqn,
                       String sourceFile,
                       int startLine,
                       int endLine,
                       List<String> supertypes,
                       List<AttributeDto> attributes,
                       List<MemberDto> members) {
            this(fqn, simpleName, kind, isAbstract, packageFqn, sourceFile,
                    startLine, endLine, supertypes, attributes, members, List.of(), false);
        }
    }

    /** A field, a property or a global variable. */
    public record AttributeDto(String fqn,
                                String simpleName,
                                String ownerFqn,
                                String packageFqn,
                                String sourceFile,
                                int startLine,
                                int endLine,
                                boolean isStatic,
                                String typeFqn,
                                List<String> accessors,
                                String visibility) {
        public AttributeDto {
            accessors = accessors == null ? List.of() : List.copyOf(accessors);
        }
    }

    /** A method, a constructor or a free function. */
    public record MemberDto(String fqn,
                            String simpleName,
                            String ownerFqn,
                            String packageFqn,
                            String sourceFile,
                            int startLine,
                            int endLine,
                            int complexity,
                            int loc,
                            int nloc,
                            int maxNesting,
                            boolean isConstructor,
                            boolean isStatic,
                            boolean isPublic,
                            boolean isAccessor,
                            List<String> parameterTypes,
                            List<DataAccessDto> dataAccesses,
                            List<String> calledMethods,
                            List<String> calledTypes,
                            List<String> referencedTypes,
                            List<List<String>> callChains,
                            List<String> sourceLineHashes,
                            String returnTypeFqn,
                            String visibility) {
        public MemberDto {
            // A parameter whose type is not known is a null entry: the list
            // keeps the arity of the signature, and a null says "unknown"
            // where an empty string would say "a type with no name".
            parameterTypes = parameterTypes == null ? List.of()
                    : java.util.Collections.unmodifiableList(
                            new java.util.ArrayList<>(parameterTypes));
            dataAccesses = dataAccesses == null ? List.of() : List.copyOf(dataAccesses);
            calledMethods = calledMethods == null ? List.of() : List.copyOf(calledMethods);
            calledTypes = calledTypes == null ? List.of() : List.copyOf(calledTypes);
            referencedTypes = referencedTypes == null ? List.of() : List.copyOf(referencedTypes);
            callChains = callChains == null ? List.of() : List.copyOf(callChains);
            sourceLineHashes = sourceLineHashes == null ? List.of() : List.copyOf(sourceLineHashes);
        }
    }

    /**
     * A read of the data of a type.
     *
     * @param provider    the type that holds the attribute
     * @param attribute   the attribute that is read
     * @param viaAccessor whether the data was reached through an accessor
     *                    rather than by touching the attribute itself
     */
    public record DataAccessDto(String provider, String attribute, boolean viaAccessor) {
    }

    /** An edge between two entities of the model. */
    public record RelationDto(String kind, String from, String to) {
    }

    /**
     * How many references were looked for, and how many were not found.
     *
     * <p>The counts per kind are there because the four kinds are resolved in
     * different ways and fail in different ways. A file of version 2 that
     * states only the two figures is still read: the kind of the references
     * is then not known.
     *
     * @param total             how many references were looked for
     * @param unresolved        how many of them were not found
     * @param byKind            the counts per kind of reference
     * @param unresolvedSamples the references that were not found
     */
    public record ReferencesDto(int total,
                                int unresolved,
                                List<ReferenceCountDto> byKind,
                                List<UnresolvedReferenceDto> unresolvedSamples) {
        @JsonCreator
        public ReferencesDto {
            byKind = byKind == null ? List.of() : List.copyOf(byKind);
            unresolvedSamples = unresolvedSamples == null ? List.of() : List.copyOf(unresolvedSamples);
        }

        /** The two figures alone, for a file that states no kind. */
        public ReferencesDto(int total, int unresolved) {
            this(total, unresolved, List.of(), List.of());
        }
    }

    /** The counts of one kind of reference. */
    public record ReferenceCountDto(String kind, int total, int resolved, int unresolved) {
    }

    /**
     * One reference that was looked for and not found.
     *
     * @param kind   the kind of the reference
     * @param file   the file the reference stands in
     * @param line   the line the reference stands on
     * @param symbol the name that was looked for
     * @param reason what the frontend wrote; the model derives the wording
     *               of the gap from the kind of the reference, so this is
     *               the name of the kind for the frontends that speak in
     *               codes
     */
    public record UnresolvedReferenceDto(String kind,
                                          String file,
                                          int line,
                                          String symbol,
                                          String reason) {
    }

    /** Reads a model from a file. */
    public static Document read(Path file) throws IOException {
        String json = Files.readString(file, StandardCharsets.UTF_8);
        return mapper().readValue(json, Document.class);
    }

    /** Writes a model to a file. */
    public static void write(Document document, Path file) throws IOException {
        if (file.getParent() != null) {
            Files.createDirectories(file.getParent());
        }
        Files.writeString(file, mapper().writeValueAsString(document), StandardCharsets.UTF_8);
    }

    private static ObjectMapper mapper() {
        return new ObjectMapper().enable(SerializationFeature.INDENT_OUTPUT);
    }
}
