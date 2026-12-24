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

package io.github.maijunsec.archanalyzer.rust;

import io.github.maijunsec.archanalyzer.core.frontend.ParseRequest;
import io.github.maijunsec.archanalyzer.core.model.BehaviouralNode;
import io.github.maijunsec.archanalyzer.core.model.ModelExporter;
import io.github.maijunsec.archanalyzer.core.model.ModelImporter;
import io.github.maijunsec.archanalyzer.core.model.PackageNode;
import io.github.maijunsec.archanalyzer.core.model.RelationKind;
import io.github.maijunsec.archanalyzer.core.model.StructuralNode;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The model that the Rust frontend writes survives the trip through the form
 * the core reads.
 *
 * <p>The frontend writes the model in the language-neutral form of the core
 * and the core reads it. Nothing may be lost on the way, because a frontend
 * that is written in another language is only as good as the contract it
 * keeps: every measure of every entity has to come back exactly as it was
 * written.
 *
 * <p>The sample of the frontend holds the four kinds of type of Rust - a
 * structure, an enumeration, a promise and a union - the free functions of
 * the two modules and the static of the crate root, so the trip covers the
 * kinds, the members, the attributes and the globals.
 */
class RustModelRoundTripTest {

    /** The sample program. */
    private static final Path SAMPLE =
            Path.of("src", "test", "resources", "rust", "simple");

    /** The model of the sample program. */
    private SystemModel model() {
        return new RustFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
    }

    @Test
    @DisplayName("every entity keeps its measures through the language-neutral form")
    void everyMeasureSurvives() {
        SystemModel original = model();
        SystemModel reloaded = ModelImporter.importModel(ModelExporter.export(original));

        assertEquals(original.types().size(), reloaded.types().size());
        assertEquals(original.packages().size(), reloaded.packages().size());
        assertEquals(original.relations().size(), reloaded.relations().size());
        assertEquals(original.totalReferences(), reloaded.totalReferences());
        assertEquals(original.unresolvedReferences(), reloaded.unresolvedReferences());

        for (TypeNode type : original.types()) {
            TypeNode other = reloaded.typeByFqn(type.fqn()).orElseThrow();
            assertEquals(type.kind(), other.kind());
            assertEquals(type.isAbstract(), other.isAbstract());
            assertEquals(type.isExported(), other.isExported());
            assertEquals(type.simpleName(), other.simpleName());
            assertEquals(type.members().size(), other.members().size());
            assertEquals(type.fields().size(), other.fields().size());
            assertEquals(type.superTypes().size(), other.superTypes().size());
            assertEquals(type.unusedImports(), other.unusedImports());

            for (BehaviouralNode member : type.members()) {
                BehaviouralNode twin = other.memberByFqn(member.fqn());
                assertEquals(member.cyclomaticComplexity(), twin.cyclomaticComplexity(),
                        "the complexity of " + member.fqn());
                assertEquals(member.loc(), twin.loc(), "the length of " + member.fqn());
                assertEquals(member.nloc(), twin.nloc(), "the code lines of " + member.fqn());
                assertEquals(member.maxNestingDepth(), twin.maxNestingDepth(),
                        "the nesting of " + member.fqn());
                assertEquals(member.isConstructor(), twin.isConstructor());
                assertEquals(member.isStatic(), twin.isStatic());
                assertEquals(member.isPublic(), twin.isPublic());
                assertEquals(member.isAccessor(), twin.isAccessor());
                assertEquals(member.parameterTypes(), twin.parameterTypes(),
                        "the parameters of " + member.fqn());
                assertEquals(member.calledMethods(), twin.calledMethods(),
                        "the calls of " + member.fqn());
                assertEquals(member.calledTypes(), twin.calledTypes(),
                        "the called types of " + member.fqn());
                assertEquals(member.referencedTypes(), twin.referencedTypes(),
                        "the referenced types of " + member.fqn());
                assertEquals(member.callChains(), twin.callChains(),
                        "the call chains of " + member.fqn());
                assertEquals(member.sourceLineHashes(), twin.sourceLineHashes(),
                        "the line hashes of " + member.fqn());
                assertEquals(member.accessesOwnData(), twin.accessesOwnData(),
                        "the own data of " + member.fqn());
                assertEquals(member.accessesForeignData(), twin.accessesForeignData(),
                        "the foreign data of " + member.fqn());
                assertEquals(member.visibility(), twin.visibility(),
                        "the visibility of " + member.fqn());
                assertEquals(member.returnTypeFqn(), twin.returnTypeFqn(),
                        "the returned type of " + member.fqn());
            }

            for (StructuralNode field : type.fields()) {
                StructuralNode twin = other.fields().stream()
                        .filter(candidate -> candidate.fqn().equals(field.fqn()))
                        .findFirst().orElseThrow();
                assertEquals(field.isStatic(), twin.isStatic());
                assertEquals(field.typeFqn(), twin.typeFqn());
                assertEquals(field.accessors(), twin.accessors());
                assertEquals(field.visibility(), twin.visibility(),
                        "the visibility of " + field.fqn());
            }
        }

        // The free functions of a package belong to the package of the file,
        // and they are entities of the model as well.
        for (PackageNode pkg : original.packages()) {
            PackageNode other = reloaded.packageByFqn(pkg.fqn()).orElseThrow();
            assertEquals(pkg.members().size(), other.members().size());
            assertEquals(pkg.fields().size(), other.fields().size());
            for (BehaviouralNode member : pkg.members()) {
                BehaviouralNode twin = other.members().stream()
                        .filter(candidate -> candidate.fqn().equals(member.fqn()))
                        .findFirst().orElseThrow();
                assertEquals(member.cyclomaticComplexity(), twin.cyclomaticComplexity(),
                        "the complexity of " + member.fqn());
                assertEquals(member.loc(), twin.loc(), "the length of " + member.fqn());
                assertEquals(member.nloc(), twin.nloc(), "the code lines of " + member.fqn());
                assertEquals(member.parameterTypes(), twin.parameterTypes(),
                        "the parameters of " + member.fqn());
                assertEquals(member.calledMethods(), twin.calledMethods(),
                        "the calls of " + member.fqn());
                assertEquals(member.sourceLineHashes(), twin.sourceLineHashes(),
                        "the line hashes of " + member.fqn());
                assertEquals(member.visibility(), twin.visibility(),
                        "the visibility of " + member.fqn());
            }
            // The static of the crate root is a global variable of its
            // module.
            for (StructuralNode field : pkg.fields()) {
                StructuralNode twin = other.fields().stream()
                        .filter(candidate -> candidate.fqn().equals(field.fqn()))
                        .findFirst().orElseThrow();
                assertEquals(field.typeFqn(), twin.typeFqn());
                assertEquals(field.visibility(), twin.visibility(),
                        "the visibility of " + field.fqn());
            }
        }
    }

    @Test
    @DisplayName("the edges of the model survive the language-neutral form")
    void theEdgesSurvive() {
        SystemModel original = model();
        SystemModel reloaded = ModelImporter.importModel(ModelExporter.export(original));

        // The reading of the two attributes of the structure, the call of
        // the member that computes the norm, the keeping of the promise and
        // the reading of the static of the module.
        assertEquals(List.of(
                "ACCESS simple.Point.norm(0) -> simple.Point.x",
                "ACCESS simple.Point.norm(0) -> simple.Point.y",
                "ACCESS simple.Stack.len(0) -> simple.Stack.items",
                "ACCESS simple.Stack.push(1) -> simple.Stack.items",
                "CALL simple.Point.start(0) -> simple.Point.norm(0)",
                "CALL simple.countdown(1) -> simple.countdown(1)",
                "CALL simple.hello(0) -> simple.helpers.greeting(1)",
                "CALL simple.twice_with_a_macro(1) -> simple.double(0)",
                "GLOBAL_ACCESS simple.starts(0) -> simple.STARTS",
                "INHERIT simple.Point -> simple.Startable",
                "REFER simple.Point.new(2) -> simple.Point",
                "REFER simple.size_of(1) -> simple.State"),
                edgesOf(reloaded), "the edges of the model");
    }

    /** The edges of the model, as "KIND from -> to". */
    private static List<String> edgesOf(SystemModel model) {
        return model.relations().stream()
                .map(relation -> relation.kind() + " " + relation.source().fqn()
                        + " -> " + relation.target().fqn())
                .sorted()
                .toList();
    }
}