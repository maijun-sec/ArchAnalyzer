package io.github.maijunsec.archanalyzer.java;

import io.github.maijunsec.archanalyzer.core.frontend.ParseRequest;
import io.github.maijunsec.archanalyzer.core.model.BehaviouralNode;
import io.github.maijunsec.archanalyzer.core.model.Relation;
import io.github.maijunsec.archanalyzer.core.model.RelationKind;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.model.TypeNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The identity of a member carries the types of its parameters.
 *
 * <p>Two methods of the same name and the same number of parameters are two
 * members of their own, and the call that names one of them has to land on
 * that one. The name of the member alone would let the two of them share one
 * identity, and every call would land on the one that was registered last:
 * the call graph would be well formed and wrong.
 *
 * <p>The sample holds a printer with four methods of one parameter, a
 * formatter with two methods of two parameters that take the same types in
 * another order, and a box with two constructors of one parameter.
 */
class JavaOverloadIdentityTest {

    private static final Path OVERLOADS = Path.of("src", "test", "resources", "overloads");

    private static SystemModel model() {
        return new JavaParserFrontend().parse(ParseRequest.ofSources(List.of(OVERLOADS)));
    }

    @Test
    @DisplayName("four methods of the same name and the same arity are four members")
    void theOverloadsAreMembersOfTheirOwn() {
        TypeNode printer = model().typeByFqn("com.example.overloads.Printer").orElseThrow();
        assertEquals(new TreeSet<>(List.of(
                        "com.example.overloads.Printer.print(int)",
                        "com.example.overloads.Printer.print(long)",
                        "com.example.overloads.Printer.print(java.lang.Object)",
                        "com.example.overloads.Printer.print(java.lang.String)")),
                membersNamed(printer, "print"),
                "the members of the printer");
    }

    @Test
    @DisplayName("the order of the parameter types is part of the identity")
    void theOrderOfTheTypesIsPartOfTheIdentity() {
        TypeNode formatter = model().typeByFqn("com.example.overloads.Formatter").orElseThrow();
        assertEquals(new TreeSet<>(List.of(
                        "com.example.overloads.Formatter.format(java.lang.Object,java.lang.String)",
                        "com.example.overloads.Formatter.format(java.lang.String,java.lang.Object)")),
                membersNamed(formatter, "format"),
                "the members of the formatter");
    }

    @Test
    @DisplayName("two constructors of the same name and the same arity are two members")
    void theConstructorsAreMembersOfTheirOwn() {
        TypeNode box = model().typeByFqn("com.example.overloads.Box").orElseThrow();
        assertEquals(new TreeSet<>(List.of(
                        "com.example.overloads.Box.Box(int)",
                        "com.example.overloads.Box.Box(java.lang.String)")),
                membersNamed(box, "Box"),
                "the constructors of the box");
    }

    @Test
    @DisplayName("the call lands on the overload it names")
    void theCallLandsOnTheOverloadItNames() {
        SystemModel model = model();
        String caller = "com.example.overloads.Caller.run()";
        for (String target : List.of(
                "com.example.overloads.Printer.print(int)",
                "com.example.overloads.Printer.print(long)",
                "com.example.overloads.Printer.print(java.lang.String)",
                "com.example.overloads.Printer.print(java.lang.Object)",
                "com.example.overloads.Formatter.format(java.lang.String,java.lang.Object)",
                "com.example.overloads.Formatter.format(java.lang.Object,java.lang.String)",
                "com.example.overloads.Box.Box(int)",
                "com.example.overloads.Box.Box(java.lang.String)")) {
            assertTrue(hasRelation(model, RelationKind.CALL, caller, target),
                    "the call to " + target + " is missing");
        }
    }

    @Test
    @DisplayName("the arguments of the call name the overload it reaches")
    void theArgumentsNameTheOverload() {
        SystemModel model = model();
        assertTrue(hasRelation(model, RelationKind.CALL,
                        "com.example.overloads.Caller.run()",
                        "com.example.overloads.Holder.hold(int[])"),
                "the call does not reach the overload the arguments name");
    }

    private static Set<String> membersNamed(TypeNode type, String name) {
        Set<String> names = new TreeSet<>();
        for (BehaviouralNode member : type.members()) {
            if (member.simpleName().equals(name)) {
                names.add(member.fqn());
            }
        }
        return names;
    }

    private static boolean hasRelation(SystemModel model, RelationKind kind,
                                       String source, String target) {
        for (Relation relation : model.relations()) {
            if (relation.kind() == kind
                    && relation.source().fqn().equals(source)
                    && relation.target().fqn().equals(target)) {
                return true;
            }
        }
        return false;
    }
}
