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

package io.github.maijunsec.archanalyzer.typescript;

import io.github.maijunsec.archanalyzer.core.frontend.ParseRequest;
import io.github.maijunsec.archanalyzer.core.model.BehaviouralNode;
import io.github.maijunsec.archanalyzer.core.model.ModelExporter;
import io.github.maijunsec.archanalyzer.core.model.ModelImporter;
import io.github.maijunsec.archanalyzer.core.model.PackageNode;
import io.github.maijunsec.archanalyzer.core.model.StructuralNode;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import io.github.maijunsec.archanalyzer.core.model.Visibility;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The model that the extractor writes survives the trip through the form the
 * core reads.
 *
 * <p>The extractor writes the model in the language-neutral form of the core
 * and the core reads it. Nothing may be lost on the way, because a frontend
 * that is written in another language is only as good as the contract it
 * keeps: every measure of every entity has to come back exactly as it was
 * written.
 */
class TypeScriptModelRoundTripTest {

    private static final Path SAMPLE = Path.of("src", "test", "resources", "sample");

    private SystemModel model() {
        return new TypeScriptFrontend().parse(ParseRequest.ofSources(List.of(SAMPLE)));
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
            assertEquals(type.simpleName(), other.simpleName());
            assertEquals(type.members().size(), other.members().size());
            assertEquals(type.fields().size(), other.fields().size());
            assertEquals(type.superTypes().size(), other.superTypes().size());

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
                assertEquals(member.visibility(), twin.visibility(),
                        "the visibility of " + member.fqn());
                assertEquals(member.returnTypeFqn(), twin.returnTypeFqn(),
                        "the returned type of " + member.fqn());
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

        // The functions of a file belong to the package of the file, and
        // they are entities of the model as well.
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
                assertEquals(member.visibility(), twin.visibility(),
                        "the visibility of " + member.fqn());
                assertEquals(member.returnTypeFqn(), twin.returnTypeFqn(),
                        "the returned type of " + member.fqn());
                assertEquals(member.parameterTypes(), twin.parameterTypes(),
                        "the parameters of " + member.fqn());
                assertEquals(member.sourceLineHashes(), twin.sourceLineHashes(),
                        "the line hashes of " + member.fqn());
            }
        }
    }

    @Test
    @DisplayName("the visibility and the returned type survive the trip")
    void keepsTheVisibilityAndTheReturnedType() {
        SystemModel original = model();
        SystemModel reloaded = ModelImporter.importModel(ModelExporter.export(original));

        // The member that states the public keyword is still public.
        BehaviouralNode register = reloaded.typeByFqn("shop.OrderService").orElseThrow()
                .memberByFqn("shop.OrderService.register(2)");
        assertEquals(Visibility.PUBLIC, register.visibility());

        // The member that states the private keyword is still private.
        BehaviouralNode increment = reloaded.typeByFqn("healthy.Counter").orElseThrow()
                .memberByFqn("healthy.Counter.increment(0)");
        assertEquals(Visibility.PRIVATE, increment.visibility());

        // The type that a member gives back is still the type it gives back.
        BehaviouralNode buildCustomer = reloaded.packageByFqn("_root").orElseThrow()
                .members().stream()
                .filter(candidate -> candidate.fqn().equals("_root.buildCustomer(2)"))
                .findFirst().orElseThrow();
        assertEquals("shop.Customer", buildCustomer.returnTypeFqn());
    }
}
