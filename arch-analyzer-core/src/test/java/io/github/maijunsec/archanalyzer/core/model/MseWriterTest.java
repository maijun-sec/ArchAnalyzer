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

import io.github.maijunsec.archanalyzer.core.frontend.CommentStyle;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The export of the model in the MSE format.
 *
 * <p>MSE is the format of the FAMIX metamodel: the model of a system as a
 * list of nodes, and every node holding the measures of the entity it
 * stands for. It is the format inFamix writes and the format the
 * polymetric views read, so the file that is written here has to be a file
 * that format accepts.
 *
 * <p>The parser of the test is written after the grammar of the format and
 * not after the writer, so that a file the writer wrote is a file the
 * format reads. The grammar is narrow: a node is a type name, a list of
 * attributes and the values of those attributes, and a value is a number,
 * a name in quotes or a reference to another node.
 */
class MseWriterTest {

    @Test
    @DisplayName("the file holds the model of the system")
    void theFileHoldsTheModelOfTheSystem() {
        List<MseGrammar.Node> nodes = parse(model(), Map.of());

        assertEquals(1, count(nodes, "JavaSourceLanguage"),
                "the file names the language of the model");
        assertEquals(2, count(nodes, "Namespace"),
                "the file holds a namespace for every package of the model");
        assertEquals(2, count(nodes, "Package"),
                "the file holds a package for every package of the model");
        assertEquals(4, count(nodes, "Class"),
                "the file holds a class for every type of the model, and one for the free functions");
        assertEquals(3, count(nodes, "Method"),
                "the file holds a method for every member of the model");
        assertEquals(1, count(nodes, "Attribute"),
                "the file holds an attribute for every field of the model");
        assertEquals(1, count(nodes, "Inheritance"),
                "the file holds the inheritance of the model");
    }

    @Test
    @DisplayName("the names of the packages carry the language of the model")
    void theNamesOfThePackagesCarryTheLanguageOfTheModel() {
        List<MseGrammar.Node> nodes = parse(model(), Map.of());

        List<String> packages = new ArrayList<>();
        for (MseGrammar.Node node : nodes) {
            if (node.type().equals("Package")) {
                packages.add(node.text("name"));
            }
        }
        assertEquals(List.of("java::com::example", "java::com::example::util"), packages,
                "the packages of the model are the packages of the file");
    }

    @Test
    @DisplayName("every method belongs to a class of the file")
    void everyMethodBelongsToAClassOfTheFile() {
        List<MseGrammar.Node> nodes = parse(model(), Map.of());

        int methods = 0;
        for (MseGrammar.Node node : nodes) {
            if (node.type().equals("Method")) {
                methods++;
                assertTrue(classIds(nodes).containsKey(node.ref("parentType")),
                        "the method belongs to a class of the file");
                assertEquals(node.ref("parentType"), node.ref("declaredType"),
                        "the method is declared by the class it belongs to");
            }
            if (node.type().equals("Class")) {
                assertTrue(packageIds(nodes).containsKey(node.ref("parentPackage")),
                        "the class belongs to a package of the file");
                assertTrue(anchorIds(nodes).containsKey(node.ref("sourceAnchor")),
                        "the class stands in a file of the file");
            }
            if (node.type().equals("Inheritance")) {
                assertTrue(classIds(nodes).containsKey(node.ref("subclass")),
                        "the inheritance names a class of the file");
                assertTrue(classIds(nodes).containsKey(node.ref("superclass")),
                        "the inheritance names the class it inherits from");
            }
        }
        assertEquals(3, methods, "the methods of the file are the methods of the model");
    }

    @Test
    @DisplayName("the free functions of a package are the members of a class")
    void theFreeFunctionsOfAPackageAreTheMembersOfAClass() {
        List<MseGrammar.Node> nodes = parse(model(), Map.of());

        MseGrammar.Node freeFunctions = null;
        for (MseGrammar.Node node : nodes) {
            if (node.type().equals("Class")
                    && node.text("name").equals("com.example.util (free functions)")) {
                freeFunctions = node;
            }
        }
        assertNotNull(freeFunctions, "the package of the free functions has a class");
        assertEquals(1.0, freeFunctions.measure("NOM"),
                "the class holds the free functions of the package");
    }

    @Test
    @DisplayName("the measures of the run are the measures of the file")
    void theMeasuresOfTheRunAreTheMeasuresOfTheFile() {
        List<MseGrammar.Node> nodes = parse(model(), measures());

        MseGrammar.Node service = classOf(nodes, "Service");
        assertNotNull(service, "the file holds the class of the type");
        assertEquals(1.0, service.measure("NOM"), "the file holds the number of methods");
        assertEquals(1.0, service.measure("NOA"), "the file holds the number of attributes");
        assertEquals(2.0, service.measure("CBO"), "the file holds the coupling of the class");
        assertEquals(1.0, service.measure("NOPUBM"), "the file holds the number of public methods");
        assertTrue(service.measure("DIT") == null,
                "the file holds no measure that the run does not hold");

        MseGrammar.Node handle = methodOf(nodes, "handle");
        assertNotNull(handle, "the file holds the method of the member");
        assertEquals(12.0, handle.measure("LOC"), "the file holds the size of the method");
        assertEquals(2.0, handle.measure("CYCLO"), "the file holds the complexity of the method");
        assertEquals(1.0, handle.measure("ATFD"), "the file holds the foreign data of the method");
        assertEquals(1.0, handle.measure("MAXNESTING"),
                "the file holds the nesting of the method under the name of the format");
        assertEquals(2.0, handle.measure("NOPAR"),
                "the file holds the parameters of the method under the name of the format");
        assertTrue(handle.measure("MAX_NESTING") == null,
                "the file holds no measure under the name of the run");
    }

    @Test
    @DisplayName("a name that the grammar does not accept is cleaned")
    void aNameThatTheGrammarDoesNotAcceptIsCleaned() {
        List<MseGrammar.Node> nodes = parse(model(), Map.of());

        MseGrammar.Node odd = classOf(nodes, "Odd_Name");
        assertNotNull(odd, "the file holds the class of the type");
        assertEquals("Odd_Name", odd.text("name"),
                "the character the grammar does not accept is cleaned");
    }

    @Test
    @DisplayName("every node of the file has an id of its own")
    void everyNodeOfTheFileHasAnIdOfItsOwn() {
        List<MseGrammar.Node> nodes = parse(model(), Map.of());

        Map<String, String> ids = new LinkedHashMap<>();
        for (MseGrammar.Node node : nodes) {
            String id = node.id();
            if (id == null) {
                continue;
            }
            assertTrue(ids.put(id, node.type()) == null,
                    "the id of a node belongs to no other node");
        }
        assertEquals(16, ids.size(), "the file holds the nodes of the model");
    }

    /** The model the tests write. */
    private static SystemModel model() {
        SystemModel model = new SystemModel("sample", "java", CommentStyle.C_LIKE);

        PackageNode core = new PackageNode("com.example", "example",
                PackageNode.Kind.PACKAGE, null, "src/com/example/Service.java", 1, 20);
        PackageNode util = new PackageNode("com.example.util", "util",
                PackageNode.Kind.PACKAGE, core, "src/com/example/util/Helper.java", 1, 5);
        model.addPackage(core);
        model.addPackage(util);

        TypeNode service = new TypeNode("com.example.Service", "Service",
                TypeKind.CLASS, false, core, "src/com/example/Service.java", 1, 10);
        model.addType(service);
        core.addType(service);

        BehaviouralNode handle = new BehaviouralNode("com.example.Service.handle", "handle",
                service, core, "src/com/example/Service.java", 3, 6, 2, 12, 9, false, false, true);
        handle.addParameterType("int");
        handle.addParameterType("java.lang.String");
        service.addMember(handle);

        StructuralNode name = new StructuralNode("com.example.Service.name", "name",
                service, core, "src/com/example/Service.java", 2, 2, false);
        name.setTypeFqn("java.lang.String");
        service.addField(name);

        TypeNode repository = new TypeNode("com.example.Repository", "Repository",
                TypeKind.CLASS, false, core, "src/com/example/Service.java", 12, 20);
        model.addType(repository);
        core.addType(repository);
        repository.addSuperType(service);

        BehaviouralNode save = new BehaviouralNode("com.example.Repository.save", "save",
                repository, core, "src/com/example/Service.java", 14, 18, 1, 5, 4, false, false, true);
        repository.addMember(save);

        BehaviouralNode helper = new BehaviouralNode("com.example.util.helper", "helper",
                null, util, "src/com/example/util/Helper.java", 2, 4, 1, 3, 2, false, false, true);
        util.addMember(helper);

        // A name that the grammar of the format does not accept.
        TypeNode odd = new TypeNode("com.example.Odd'Name", "Odd'Name",
                TypeKind.CLASS, false, core, "src/com/example/Service.java", 22, 24);
        model.addType(odd);
        core.addType(odd);
        return model;
    }

    /** The measures the run holds. */
    private static Map<String, Map<String, Double>> measures() {
        Map<String, Map<String, Double>> measures = new LinkedHashMap<>();
        measures.put("com.example.Service",
                Map.of("NOM", 1.0, "NOA", 1.0, "CBO", 2.0, "NOPUBM", 1.0, "WOC", 2.0));
        measures.put("com.example.Service.handle",
                Map.of("LOC", 12.0, "CYCLO", 2.0, "ATFD", 1.0, "MAX_NESTING", 1.0, "NPARAM", 2.0));
        return measures;
    }

    /** The file of a model, read with the grammar of the format. */
    private static List<MseGrammar.Node> parse(SystemModel model,
                                                Map<String, Map<String, Double>> measures) {
        return new MseGrammar(MseWriter.toMse(model, measures)).parse();
    }

    /** The nodes of a kind. */
    private static int count(List<MseGrammar.Node> nodes, String type) {
        int count = 0;
        for (MseGrammar.Node node : nodes) {
            if (node.type().equals(type)) {
                count++;
            }
        }
        return count;
    }

    /** The class of a name. */
    private static MseGrammar.Node classOf(List<MseGrammar.Node> nodes, String name) {
        for (MseGrammar.Node node : nodes) {
            if (node.type().equals("Class") && node.text("name").equals(name)) {
                return node;
            }
        }
        return null;
    }

    /** The method of a name. */
    private static MseGrammar.Node methodOf(List<MseGrammar.Node> nodes, String name) {
        for (MseGrammar.Node node : nodes) {
            if (node.type().equals("Method") && node.text("name").equals(name)) {
                return node;
            }
        }
        return null;
    }

    /** The ids of the classes of the file. */
    private static Map<Integer, String> classIds(List<MseGrammar.Node> nodes) {
        Map<Integer, String> ids = new LinkedHashMap<>();
        for (MseGrammar.Node node : nodes) {
            if (node.type().equals("Class")) {
                ids.put(node.number("id"), node.text("name"));
            }
        }
        return ids;
    }

    /** The ids of the packages of the file. */
    private static Map<Integer, String> packageIds(List<MseGrammar.Node> nodes) {
        Map<Integer, String> ids = new LinkedHashMap<>();
        for (MseGrammar.Node node : nodes) {
            if (node.type().equals("Package")) {
                ids.put(node.number("id"), node.text("name"));
            }
        }
        return ids;
    }

    /** The ids of the file anchors of the file. */
    private static Map<Integer, String> anchorIds(List<MseGrammar.Node> nodes) {
        Map<Integer, String> ids = new LinkedHashMap<>();
        for (MseGrammar.Node node : nodes) {
            if (node.type().equals("FileAnchor")) {
                ids.put(node.number("id"), node.text("fileName"));
            }
        }
        return ids;
    }

    /**
     * A parser of the MSE format, written after the grammar of the format.
     *
     * <p>The grammar is the one of the format itself:
     *
     * <pre>
     *   start = open nodes:node* close
     *   node = open type:famixtype attrs:attr* close
     *   famixtype = "FAMIX." typename:chars
     *   ref = open "ref:" id:int close
     *   attr = open name:name values:value* close
     *   value = chars / string / ref
     *   string = del str:([^'" \t \n \r] / [ ])* del
     *   name = chars:[^:()'" \t \n \r]+[:]?
     *   chars = char+
     *   char = [^()'" \t \n \r]
     *   int = digits:[0-9]+
     * </pre>
     */
    private static final class MseGrammar {

        private final String text;
        private int pos;

        MseGrammar(String text) {
            this.text = text;
        }

        /** The nodes of the file. */
        List<Node> parse() {
            space();
            expect('(');
            space();
            List<Node> nodes = new ArrayList<>();
            while (peek() == '(') {
                nodes.add(node());
            }
            space();
            expect(')');
            space();
            if (pos != text.length()) {
                throw new IllegalStateException(
                        "the grammar accepts no text after the file at " + pos);
            }
            return nodes;
        }

        /** A node of the file. */
        private Node node() {
            expect('(');
            space();
            expectText("FAMIX.");
            String type = chars();
            space();
            Map<String, List<Value>> attributes = new LinkedHashMap<>();
            while (peek() == '(') {
                Map.Entry<String, List<Value>> attribute = attribute();
                attributes.put(attribute.getKey(), attribute.getValue());
            }
            space();
            expect(')');
            space();
            return new Node(type, attributes);
        }

        /** An attribute of a node. */
        private Map.Entry<String, List<Value>> attribute() {
            expect('(');
            space();
            String name = name();
            space();
            List<Value> values = new ArrayList<>();
            while (peek() != ')') {
                values.add(value());
                space();
            }
            expect(')');
            space();
            return Map.entry(name, values);
        }

        /** A value of an attribute. */
        private Value value() {
            char c = peek();
            if (c == '(') {
                return ref();
            }
            if (c == '\'' || c == '"') {
                return new Value(string(), null);
            }
            return new Value(chars(), null);
        }

        /** A reference to another node. */
        private Value ref() {
            expect('(');
            expectText("ref:");
            space();
            int start = pos;
            while (pos < text.length() && Character.isDigit(text.charAt(pos))) {
                pos++;
            }
            if (pos == start) {
                throw new IllegalStateException("the grammar expects a number at " + pos);
            }
            int id = Integer.parseInt(text.substring(start, pos));
            space();
            expect(')');
            return new Value(null, id);
        }

        /** A name in quotes. */
        private String string() {
            char quote = text.charAt(pos);
            pos++;
            int start = pos;
            while (pos < text.length() && text.charAt(pos) != quote) {
                char c = text.charAt(pos);
                if (c == '\t' || c == '\n' || c == '\r' || c == '\'' || c == '"') {
                    throw new IllegalStateException(
                            "the grammar accepts no such character in a name at " + pos);
                }
                pos++;
            }
            if (pos >= text.length()) {
                throw new IllegalStateException("the name is not closed at " + pos);
            }
            String value = text.substring(start, pos);
            pos++;
            return value;
        }

        /** A name of an attribute. */
        private String name() {
            int start = pos;
            while (pos < text.length() && isNameChar(text.charAt(pos))) {
                pos++;
            }
            if (pos == start) {
                throw new IllegalStateException("the grammar expects a name at " + pos);
            }
            String value = text.substring(start, pos);
            if (pos < text.length() && text.charAt(pos) == ':') {
                pos++;
            }
            return value;
        }

        /** A name of a type or a value. */
        private String chars() {
            int start = pos;
            while (pos < text.length() && isChar(text.charAt(pos))) {
                pos++;
            }
            if (pos == start) {
                throw new IllegalStateException("the grammar expects a name at " + pos);
            }
            return text.substring(start, pos);
        }

        /** Whether a character may stand in a name. */
        private boolean isChar(char c) {
            return c != '(' && c != ')' && c != '\'' && c != '"'
                    && c != ' ' && c != '\t' && c != '\n' && c != '\r';
        }

        /** Whether a character may stand in the name of an attribute. */
        private boolean isNameChar(char c) {
            return isChar(c) && c != ':';
        }

        /** The whitespace of the format. */
        private void space() {
            while (pos < text.length() && isSpace(text.charAt(pos))) {
                pos++;
            }
        }

        /** Whether a character is whitespace. */
        private boolean isSpace(char c) {
            return c == ' ' || c == '\t' || c == '\n' || c == '\r';
        }

        /** The character at the position of the parser. */
        private char peek() {
            return pos < text.length() ? text.charAt(pos) : '\n';
        }

        /** A character the grammar expects. */
        private void expect(char c) {
            if (pos >= text.length() || text.charAt(pos) != c) {
                throw new IllegalStateException(
                        "the grammar expects '" + c + "' at " + pos);
            }
            pos++;
        }

        /** A text the grammar expects. */
        private void expectText(String expected) {
            if (!text.startsWith(expected, pos)) {
                throw new IllegalStateException(
                        "the grammar expects '" + expected + "' at " + pos);
            }
            pos += expected.length();
        }

        /** A value of an attribute: a name or a reference. */
        record Value(String text, Integer ref) {
        }

        /** A node of the file. */
        record Node(String type, Map<String, List<Value>> attributes) {

            /** The id of the node. */
            String id() {
                List<Value> values = attributes.get("id");
                return values == null || values.isEmpty() ? null : values.get(0).text();
            }

            /** The id of the node as a number. */
            int number(String name) {
                List<Value> values = attributes.get(name);
                if (values == null || values.isEmpty()) {
                    throw new IllegalStateException("the node holds no " + name);
                }
                return Integer.parseInt(values.get(0).text());
            }

            /** The name the attribute holds. */
            String text(String name) {
                List<Value> values = attributes.get(name);
                if (values == null || values.isEmpty()) {
                    return null;
                }
                return values.get(0).text();
            }

            /** The node the attribute points at. */
            Integer ref(String name) {
                List<Value> values = attributes.get(name);
                if (values == null || values.isEmpty()) {
                    return null;
                }
                return values.get(0).ref();
            }

            /** The measure the attribute holds. */
            Double measure(String name) {
                List<Value> values = attributes.get(name);
                if (values == null || values.isEmpty()) {
                    return null;
                }
                return Double.parseDouble(values.get(0).text());
            }
        }
    }
}
