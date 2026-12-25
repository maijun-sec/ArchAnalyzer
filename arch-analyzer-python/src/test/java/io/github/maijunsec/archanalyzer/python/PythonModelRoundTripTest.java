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

package io.github.maijunsec.archanalyzer.python;

import io.github.maijunsec.archanalyzer.core.frontend.CommentStyle;
import io.github.maijunsec.archanalyzer.core.frontend.ParseRequest;
import io.github.maijunsec.archanalyzer.core.model.BehaviouralNode;
import io.github.maijunsec.archanalyzer.core.model.ModelExporter;
import io.github.maijunsec.archanalyzer.core.model.ModelImporter;
import io.github.maijunsec.archanalyzer.core.model.ModelJson;
import io.github.maijunsec.archanalyzer.core.model.PackageNode;
import io.github.maijunsec.archanalyzer.core.model.Relation;
import io.github.maijunsec.archanalyzer.core.model.RelationKind;
import io.github.maijunsec.archanalyzer.core.model.StructuralNode;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import io.github.maijunsec.archanalyzer.core.model.Visibility;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The model that the Python frontend writes survives the trip through the
 * form the core reads.
 *
 * <p>The frontend writes the model in the language-neutral form of the core
 * and the core reads it. Nothing may be lost on the way, because a frontend
 * that is written in another language is only as good as the contract it
 * keeps: every measure of every entity has to come back exactly as it was
 * written.
 *
 * <p>Two samples are used. The first one is the sample of the other tests
 * of the frontend, a shop with six classes: it is rich enough to carry
 * accesses, calls and references of every kind. The second one is a small
 * project of its own that carries the conventions of Python: a base class,
 * an abstract class, a property, a static method and names that are private
 * or protected. The conventions have to survive as well, because they are
 * what tells a Python model from a Java one.
 */
class PythonModelRoundTripTest {

    /** The sample of the other tests of the frontend: a shop with six classes. */
    private static final Path SAMPLE = Path.of("src", "test", "resources", "sample");

    /** A project that carries the conventions of Python. */
    private static final Path CONVENTIONS = Path.of("src", "test", "resources", "roundtrip");

    /** A project that carries global variables in three packages. */
    private static final Path GLOBALS = Path.of("src", "test", "resources", "globals");

    private SystemModel model(Path root) {
        return new PythonFrontend().parse(ParseRequest.ofSources(List.of(root)));
    }

    @Test
    @DisplayName("every entity keeps its measures through the language-neutral form")
    void everyMeasureSurvives() {
        SystemModel original = model(SAMPLE);
        SystemModel reloaded = ModelImporter.importModel(ModelExporter.export(original));

        assertSameModel(original, reloaded);

        // The numbers of the sample, so that a model that loses an entity is
        // not mistaken for a model that is equal to the one it came from.
        assertEquals(3, reloaded.packages().size());
        assertEquals(6, reloaded.types().size());
        assertEquals(21, reloaded.types().stream().mapToInt(type -> type.members().size()).sum());
        assertEquals(2, reloaded.packageByFqn("_root").orElseThrow().members().size());
        assertEquals(147, reloaded.relations().size());
        assertEquals(32, count(reloaded, RelationKind.REFER));
        assertEquals(5, count(reloaded, RelationKind.CALL));
        assertEquals(110, count(reloaded, RelationKind.ACCESS));
        assertEquals(0, count(reloaded, RelationKind.INHERIT));
        assertEquals(148, reloaded.totalReferences());
        assertEquals(0, reloaded.unresolvedReferences());
    }

    @Test
    @DisplayName("the model survives the file it is written to")
    void theModelSurvivesTheFile(@TempDir Path directory) throws IOException {
        SystemModel original = model(SAMPLE);
        Path file = directory.resolve("model.json");
        ModelExporter.write(original, file);
        assertTrue(Files.isRegularFile(file), "the model was not written to the file");

        SystemModel reloaded = ModelImporter.read(file);

        assertSameModel(original, reloaded);
        assertEquals(147, reloaded.relations().size());
        assertEquals(148, reloaded.totalReferences());
        assertEquals(0, reloaded.unresolvedReferences());
    }

    @Test
    @DisplayName("the conventions of Python survive the language-neutral form")
    void theConventionsSurvive() {
        SystemModel original = model(CONVENTIONS);
        SystemModel reloaded = ModelImporter.importModel(ModelExporter.export(original));

        assertSameModel(original, reloaded);

        // Two packages, three classes and eighteen edges.
        assertEquals(2, reloaded.packages().size());
        assertEquals(3, reloaded.types().size());
        assertEquals(18, reloaded.relations().size());
        assertEquals(1, count(reloaded, RelationKind.INHERIT));
        assertEquals(3, count(reloaded, RelationKind.REFER));
        assertEquals(4, count(reloaded, RelationKind.CALL));
        assertEquals(10, count(reloaded, RelationKind.ACCESS));
        // The eighteen edges and one more reference: the value that the
        // body of "describe_chain" returns is the variable "first", and
        // the variable is a base of the widgets - the same edge, counted
        // once as the type of the variable and once as the type that the
        // call returns.
        assertEquals(19, reloaded.totalReferences());
        assertEquals(0, reloaded.unresolvedReferences());

        // The base class of a class is a supertype of it, and the class is a
        // subtype of its base.
        TypeNode widget = reloaded.typeByFqn("core.Widget").orElseThrow();
        assertEquals(List.of("core.Base"), fqns(widget.superTypes()));
        assertEquals(List.of(), fqns(widget.subTypes()));
        assertEquals(List.of("core.Widget"),
                fqns(reloaded.typeByFqn("core.Base").orElseThrow().subTypes()));

        // A class whose method is abstract is an abstract class.
        assertTrue(reloaded.typeByFqn("core.Drawable").orElseThrow().isAbstract());
        assertFalse(reloaded.typeByFqn("core.Widget").orElseThrow().isAbstract());

        // A property is an accessor.
        BehaviouralNode label = member(widget, "core.Widget.label(0)");
        assertTrue(label.isAccessor());
        assertFalse(member(widget, "core.Widget.resize(1)").isAccessor());

        // A method that takes no receiver is a static one.
        assertTrue(member(widget, "core.Widget.build(1)").isStatic());
        assertFalse(member(widget, "core.Widget.to_base(0)").isStatic());

        // The name of a member and of an attribute tells how visible it is.
        assertEquals(Visibility.PROTECTED,
                member(widget, "core.Widget._internal(0)").visibility());
        assertEquals(Visibility.PUBLIC, member(widget, "core.Widget.to_base(0)").visibility());
        assertEquals(Visibility.PRIVATE, field(widget, "__secret").visibility());
        assertEquals(Visibility.PROTECTED, field(widget, "_label").visibility());
        assertEquals(Visibility.PUBLIC, field(widget, "name").visibility());

        // The type a member returns is a dependency of the member.
        assertEquals("core.Base", member(widget, "core.Widget.to_base(0)").returnTypeFqn());
        assertEquals("core.Widget",
                reloaded.packageByFqn("_root").orElseThrow().members().stream()
                        .filter(candidate -> candidate.fqn().equals("tools::build_widget(1)"))
                        .findFirst().orElseThrow()
                        .returnTypeFqn());

        // The chain of the calls of a member.
        assertEquals(List.of(List.of("to_base", "describe")),
                member(widget, "core.Widget.describe_chain(0)").callChains());

        // The members that reach an attribute are the accessors of it.
        assertEquals(Set.of("core.Widget.__init__(2)", "core.Widget._internal(0)"),
                field(widget, "__secret").accessors());
        assertEquals(Set.of("core.Widget.__init__(2)", "core.Widget.label(0)"),
                field(widget, "_label").accessors());

        // The variables of a module belong to the package of the module.
        PackageNode root = reloaded.packageByFqn("_root").orElseThrow();
        assertEquals(2, root.fields().size());
        assertEquals("VERSION", root.fields().get(0).simpleName());
        assertEquals(Visibility.PROTECTED, root.fields().get(1).visibility());
    }

    @Test
    @DisplayName("the accesses to global data survive the language-neutral form")
    void theGlobalAccessesSurvive() {
        SystemModel original = model(GLOBALS);
        SystemModel reloaded = ModelImporter.importModel(ModelExporter.export(original));

        assertSameModel(original, reloaded);

        // The three edges of the sample: a member of the shop reads the
        // variable of the configuration, a member of the shop reads the
        // variable of its own package, and a function of the root reads the
        // variable of the root.
        assertEquals(3, count(reloaded, RelationKind.GLOBAL_ACCESS));
        assertEquals(List.of("GLOBAL_ACCESS|settings::attempts(0)|settings::RETRIES",
                        "GLOBAL_ACCESS|shop.Budget.remaining(0)|shop.orders::BUDGET",
                        "GLOBAL_ACCESS|shop.Order.check(0)|config.limits::LIMIT"),
                relations(reloaded).stream()
                        .filter(edge -> edge.startsWith("GLOBAL_ACCESS")).toList());
    }

    @Test
    @DisplayName("the contract carries every field of every entity")
    void theContractCarriesEveryField() {
        ModelJson.Document document = ModelExporter.export(model(CONVENTIONS));

        assertEquals(ModelJson.VERSION, document.version());
        assertEquals("python-analysis", document.name());
        assertEquals(CommentStyle.C_LIKE, document.commentStyle());
        assertEquals(2, document.packages().size());
        assertEquals(3, document.types().size());
        assertEquals(18, document.relations().size());
        assertEquals(19, document.references().total());
        assertEquals(0, document.references().unresolved());

        for (ModelJson.PackageDto dto : document.packages()) {
            assertNotNull(dto.fqn());
            assertNotNull(dto.simpleName());
            assertNotNull(dto.kind());
            assertNotNull(dto.sourceFile());
            assertNotNull(dto.attributes());
            assertNotNull(dto.members());
        }

        for (ModelJson.TypeDto dto : document.types()) {
            assertNotNull(dto.fqn());
            assertNotNull(dto.simpleName());
            assertNotNull(dto.kind());
            assertNotNull(dto.packageFqn());
            assertNotNull(dto.sourceFile());
            assertNotNull(dto.supertypes());
            assertNotNull(dto.attributes());
            assertNotNull(dto.members());
            assertTrue(dto.startLine() > 0, "the start of " + dto.fqn());
            assertTrue(dto.endLine() >= dto.startLine(), "the end of " + dto.fqn());
        }

        for (ModelJson.MemberDto dto : members(document)) {
            assertNotNull(dto.fqn());
            assertNotNull(dto.simpleName());
            assertNotNull(dto.sourceFile());
            assertNotNull(dto.visibility());
            assertNotNull(dto.parameterTypes());
            assertNotNull(dto.dataAccesses());
            assertNotNull(dto.calledMethods());
            assertNotNull(dto.calledTypes());
            assertNotNull(dto.referencedTypes());
            assertNotNull(dto.callChains());
            assertNotNull(dto.sourceLineHashes());
            assertTrue(dto.complexity() > 0, "the complexity of " + dto.fqn());
            assertTrue(dto.loc() > 0, "the length of " + dto.fqn());
            assertTrue(dto.nloc() > 0, "the code lines of " + dto.fqn());
            assertTrue(dto.maxNesting() >= 0, "the nesting of " + dto.fqn());
            assertTrue(dto.startLine() > 0, "the start of " + dto.fqn());
            assertTrue(dto.endLine() >= dto.startLine(), "the end of " + dto.fqn());
        }

        for (ModelJson.AttributeDto dto : attributes(document)) {
            assertNotNull(dto.fqn());
            assertNotNull(dto.simpleName());
            assertNotNull(dto.sourceFile());
            assertNotNull(dto.accessors());
            assertNotNull(dto.visibility());
        }

        for (ModelJson.RelationDto dto : document.relations()) {
            assertNotNull(dto.kind());
            assertNotNull(dto.from());
            assertNotNull(dto.to());
        }
    }

    // ---- the comparison of the two models ----------------------------------

    /**
     * The two models are the same model.
     *
     * <p>Every entity is compared with the entity that carries the same
     * qualified name, and every measure of it with the measure of its twin.
     * The edges are compared with their kind, because an edge that changed
     * its kind says something different about the system.
     */
    private void assertSameModel(SystemModel original, SystemModel reloaded) {
        assertEquals(original.name(), reloaded.name());
        assertEquals(original.language(), reloaded.language());
        assertEquals(original.commentStyle(), reloaded.commentStyle());

        assertEquals(original.packages().size(), reloaded.packages().size());
        assertEquals(original.types().size(), reloaded.types().size());
        assertEquals(original.relations().size(), reloaded.relations().size());
        assertEquals(original.totalReferences(), reloaded.totalReferences());
        assertEquals(original.unresolvedReferences(), reloaded.unresolvedReferences());
        assertEquals(original.resolutionRatio(), reloaded.resolutionRatio(), 1e-9);

        for (PackageNode pkg : original.packages()) {
            PackageNode other = reloaded.packageByFqn(pkg.fqn()).orElseThrow();
            assertEquals(pkg.simpleName(), other.simpleName());
            assertEquals(pkg.kind(), other.kind());
            assertEquals(pkg.sourceFile(), other.sourceFile());
            assertEquals(pkg.startLine(), other.startLine());
            assertEquals(pkg.endLine(), other.endLine());
            assertEquals(pkg.members().size(), other.members().size());
            assertEquals(pkg.fields().size(), other.fields().size());

            for (BehaviouralNode member : pkg.members()) {
                BehaviouralNode twin = other.members().stream()
                        .filter(candidate -> candidate.fqn().equals(member.fqn()))
                        .findFirst().orElseThrow();
                assertSameMember(member, twin);
            }
            for (StructuralNode field : pkg.fields()) {
                StructuralNode twin = other.fields().stream()
                        .filter(candidate -> candidate.fqn().equals(field.fqn()))
                        .findFirst().orElseThrow();
                assertSameField(field, twin);
            }
        }

        for (TypeNode type : original.types()) {
            TypeNode other = reloaded.typeByFqn(type.fqn()).orElseThrow();
            assertEquals(type.simpleName(), other.simpleName());
            assertEquals(type.kind(), other.kind());
            assertEquals(type.isAbstract(), other.isAbstract());
            assertEquals(type.sourceFile(), other.sourceFile());
            assertEquals(type.startLine(), other.startLine());
            assertEquals(type.endLine(), other.endLine());
            assertEquals(type.owningPackage().fqn(), other.owningPackage().fqn());
            assertEquals(fqns(type.superTypes()), fqns(other.superTypes()));
            assertEquals(fqns(type.subTypes()), fqns(other.subTypes()));
            assertEquals(type.members().size(), other.members().size());
            assertEquals(type.fields().size(), other.fields().size());

            for (BehaviouralNode member : type.members()) {
                assertSameMember(member, other.memberByFqn(member.fqn()));
            }
            for (StructuralNode field : type.fields()) {
                StructuralNode twin = other.fields().stream()
                        .filter(candidate -> candidate.fqn().equals(field.fqn()))
                        .findFirst().orElseThrow();
                assertSameField(field, twin);
            }
        }

        assertEquals(relations(original), relations(reloaded));
    }

    /** Two members of the model are the same member. */
    private void assertSameMember(BehaviouralNode member, BehaviouralNode twin) {
        assertNotNull(twin, "the member " + member.fqn() + " is missing");
        assertEquals(member.simpleName(), twin.simpleName());
        assertEquals(member.sourceFile(), twin.sourceFile());
        assertEquals(member.startLine(), twin.startLine());
        assertEquals(member.endLine(), twin.endLine());
        assertEquals(member.visibility(), twin.visibility());
        assertEquals(member.isPublic(), twin.isPublic());
        assertEquals(member.isStatic(), twin.isStatic());
        assertEquals(member.isConstructor(), twin.isConstructor());
        assertEquals(member.isAccessor(), twin.isAccessor());
        assertEquals(member.cyclomaticComplexity(), twin.cyclomaticComplexity(),
                "the complexity of " + member.fqn());
        assertEquals(member.loc(), twin.loc(), "the length of " + member.fqn());
        assertEquals(member.nloc(), twin.nloc(), "the code lines of " + member.fqn());
        assertEquals(member.maxNestingDepth(), twin.maxNestingDepth(),
                "the nesting of " + member.fqn());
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
        assertEquals(member.foreignDataDirect(), twin.foreignDataDirect(),
                "the foreign data reached directly by " + member.fqn());
        assertEquals(member.foreignDataViaAccessor(), twin.foreignDataViaAccessor(),
                "the foreign data reached through an accessor by " + member.fqn());
    }

    /** Two attributes of the model are the same attribute. */
    private void assertSameField(StructuralNode field, StructuralNode twin) {
        assertNotNull(twin, "the attribute " + field.fqn() + " is missing");
        assertEquals(field.simpleName(), twin.simpleName());
        assertEquals(field.sourceFile(), twin.sourceFile());
        assertEquals(field.startLine(), twin.startLine());
        assertEquals(field.endLine(), twin.endLine());
        assertEquals(field.visibility(), twin.visibility());
        assertEquals(field.isStatic(), twin.isStatic());
        assertEquals(field.typeFqn(), twin.typeFqn());
        assertEquals(field.accessors(), twin.accessors(),
                "the accessors of " + field.fqn());
    }

    // ---- helpers ------------------------------------------------------------

    /** The edges of the model, with their kind. */
    private static List<String> relations(SystemModel model) {
        List<String> edges = new ArrayList<>();
        for (Relation relation : model.relations()) {
            edges.add(relation.kind() + "|" + relation.source().fqn()
                    + "|" + relation.target().fqn());
        }
        edges.sort(String::compareTo);
        return edges;
    }

    /** How many edges of the model have the given kind. */
    private static int count(SystemModel model, RelationKind kind) {
        return (int) model.relations().stream().filter(r -> r.kind() == kind).count();
    }

    /** The qualified names of the given types, in a stable order. */
    private static List<String> fqns(Set<TypeNode> types) {
        return types.stream().map(TypeNode::fqn).sorted().toList();
    }

    /** The member of a type with the given qualified name. */
    private static BehaviouralNode member(TypeNode type, String fqn) {
        BehaviouralNode member = type.memberByFqn(fqn);
        assertNotNull(member, "the member " + fqn + " is missing");
        return member;
    }

    /** The attribute of a type with the given simple name. */
    private static StructuralNode field(TypeNode type, String simpleName) {
        return type.fields().stream()
                .filter(candidate -> candidate.simpleName().equals(simpleName))
                .findFirst().orElseThrow();
    }

    /** Every member of the contract, of the packages and of the types. */
    private static List<ModelJson.MemberDto> members(ModelJson.Document document) {
        List<ModelJson.MemberDto> out = new ArrayList<>();
        for (ModelJson.PackageDto pkg : document.packages()) {
            out.addAll(pkg.members());
        }
        for (ModelJson.TypeDto type : document.types()) {
            out.addAll(type.members());
        }
        return out;
    }

    /** Every attribute of the contract, of the packages and of the types. */
    private static List<ModelJson.AttributeDto> attributes(ModelJson.Document document) {
        List<ModelJson.AttributeDto> out = new ArrayList<>();
        for (ModelJson.PackageDto pkg : document.packages()) {
            out.addAll(pkg.attributes());
        }
        for (ModelJson.TypeDto type : document.types()) {
            out.addAll(type.attributes());
        }
        return out;
    }
}