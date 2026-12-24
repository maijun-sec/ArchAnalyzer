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

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Writes the model in the MSE format.
 *
 * <p>MSE is the format of the FAMIX metamodel: the model of a system as a
 * list of nodes, and every node holding the measures of the entity it
 * stands for. It is the format inFamix writes and the format the
 * polymetric views read, so a model written here can be opened by the
 * tools that were written for that ecosystem.
 *
 * <p>The format is narrow. A node is a type name, a list of attributes and
 * the values of those attributes, and a value is a number, a name in
 * quotes, or a reference to another node. The grammar of the format is
 * strict about the characters a name may hold, so every name that is
 * written here is cleaned first, and the order of the nodes is the order
 * the readers of the format need: the packages before the classes, the
 * classes before the methods, the methods before the accesses.
 *
 * <p>The measures that are written are the ones the readers of the format
 * know: the coupling, the size and the cohesion of a class, and the size
 * and the complexity of a method. A measure that the run does not hold is
 * left out rather than guessed.
 *
 * <p>The free functions of a package belong to no type, and the readers of
 * the format need every method to belong to one. Every package that holds
 * free functions therefore gets a class of its own, and the free functions
 * are the members of that class.
 */
public final class MseWriter {

    /** The name of the source language node of the languages that are known. */
    private static final Map<String, String> SOURCE_LANGUAGES = Map.of(
            "java", "JavaSourceLanguage",
            "python", "PythonSourceLanguage");

    /** The measures of a class that are written, in the order they are written in. */
    private static final List<String> CLASS_MEASURES = List.of(
            "CBO", "CPFD", "DIT", "LCC", "LCOM", "NOA", "NOM", "NOPUBM", "RFC", "TCC", "WOC");

    /** The measures of a method, from the id of the run to the name of the format. */
    private static final Map<String, String> METHOD_MEASURES = new LinkedHashMap<>();

    static {
        METHOD_MEASURES.put("LOC", "LOC");
        METHOD_MEASURES.put("CYCLO", "CYCLO");
        METHOD_MEASURES.put("ATFD", "ATFD");
        METHOD_MEASURES.put("MAX_NESTING", "MAXNESTING");
        METHOD_MEASURES.put("NPARAM", "NOPAR");
    }

    /** The name of the package that holds the entities that belong to no package. */
    private static final String UNKNOWN_PACKAGE = "_unknown_package_";

    /** The name of the file that holds the entities that belong to no file. */
    private static final String UNKNOWN_FILE = "_unknown_path";

    /** The character a path of a file uses to separate its parts. */
    private static final char SEPARATOR = 92;

    private SystemModel model;
    private Map<String, Map<String, Double>> measures = Map.of();
    private final StringBuilder out = new StringBuilder();

    /** The id of the file anchor of every file of the model. */
    private final Map<String, Integer> anchors = new LinkedHashMap<>();
    /** The id of the namespace of every package of the model. */
    private final Map<String, Integer> namespaces = new LinkedHashMap<>();
    /** The id of the package of every package of the model. */
    private final Map<String, Integer> packages = new LinkedHashMap<>();
    /** The id of the class of every type of the model. */
    private final Map<String, Integer> classes = new LinkedHashMap<>();
    /** The id of the class that holds the free functions of every package. */
    private final Map<String, Integer> freeFunctionClasses = new LinkedHashMap<>();
    /** The id of the method of every member of the model. */
    private final Map<String, Integer> methods = new LinkedHashMap<>();
    /** The signature of every member of the model. */
    private final Map<String, String> signatures = new LinkedHashMap<>();
    /** The id of the attribute of every field of the model. */
    private final Map<String, Integer> attributes = new LinkedHashMap<>();

    private int lastId;
    private int packageCount;
    private int classCount;
    private int methodCount;
    private int attributeCount;
    private int inheritanceCount;
    private int accessCount;
    private int invocationCount;

    /**
     * The id of the next node.
     *
     * @return the id, which no other node holds
     */
    private int nextId() {
        return ++lastId;
    }

    /**
     * The name of the class that holds the free functions of a package.
     *
     * @param pkg the package
     * @return the name of the class
     */
    private static String freeFunctionClassName(PackageNode pkg) {
        return pkg.members().isEmpty()
                ? pkg.fqn() + " (package scope)"
                : pkg.fqn() + " (free functions)";
    }

    /** A writer of the MSE format. */
    public MseWriter() {
    }

    /**
     * What one export holds.
     *
     * @param packages     the packages of the export
     * @param classes      the classes of the export
     * @param methods      the methods of the export
     * @param attributes   the attributes of the export
     * @param inheritances the inheritance relations of the export
     * @param accesses     the data accesses of the export
     * @param invocations  the calls of the export
     */
    public record Summary(int packages,
                          int classes,
                          int methods,
                          int attributes,
                          int inheritances,
                          int accesses,
                          int invocations) {
    }

    /**
     * Writes the model in the MSE format.
     *
     * @param model    the model to write
     * @param measures the measures of the run, keyed by the name of the entity
     * @param file     the file to write
     * @return what the export holds
     * @throws IOException when the file cannot be written
     */
    public Summary write(SystemModel model,
                         Map<String, Map<String, Double>> measures,
                         Path file) throws IOException {
        render(model, measures);
        String mse = out.toString();
        Path parent = file.toAbsolutePath().getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        Files.writeString(file, mse, StandardCharsets.UTF_8);
        return summary();
    }

    /**
     * The model in the MSE format, as text.
     *
     * @param model    the model to write
     * @param measures the measures of the run, keyed by the name of the entity
     * @return the text of the export
     */
    public static String toMse(SystemModel model, Map<String, Map<String, Double>> measures) {
        MseWriter writer = new MseWriter();
        writer.render(model, measures);
        return writer.out.toString();
    }

    /** What the export holds. */
    private Summary summary() {
        return new Summary(packageCount, classCount, methodCount, attributeCount,
                inheritanceCount, accessCount, invocationCount);
    }

    /** The whole export. */
    private void render(SystemModel model, Map<String, Map<String, Double>> measures) {
        this.model = model;
        this.measures = measures == null ? Map.of() : measures;
        out.append("(\n");
        languageNodes();
        packages();
        anchors();
        classes();
        attributes();
        methods();
        inheritances();
        accesses();
        invocations();
        out.append(")\n");
    }

    /** The source language node of every language of the model. */
    private void languageNodes() {
        for (String language : languages()) {
            out.append("(FAMIX.")
               .append(SOURCE_LANGUAGES.getOrDefault(language, "SourceLanguage"))
               .append(")\n\n");
        }
    }

    /** The languages the model holds. */
    private List<String> languages() {
        List<String> declared = model.languages();
        if (!declared.isEmpty()) {
            return declared;
        }
        String language = model.language();
        if (language == null || language.isBlank()) {
            return List.of("unknown");
        }
        return List.of(language);
    }

    /** The language of the model, when it holds one. */
    private String language() {
        List<String> declared = languages();
        return declared.isEmpty() ? "unknown" : declared.get(0);
    }

    /** The namespace and the package of every package of the model. */
    private void packages() {
        List<PackageNode> ordered = orderedPackages();
        for (PackageNode pkg : ordered) {
            int id = nextId();
            namespaces.put(pkg.fqn(), id);
            out.append("(FAMIX.Namespace (id: ").append(id).append(")\n");
            out.append("\t(name '").append(clean(namespaceName(pkg))).append("')\n");
            out.append(")\n\n");
        }
        for (PackageNode pkg : ordered) {
            int id = nextId();
            packages.put(pkg.fqn(), id);
            out.append("(FAMIX.Package (id: ").append(id).append(")\n");
            out.append("\t(name '").append(clean(packageName(pkg))).append("')\n");
            out.append(")\n\n");
            packageCount++;
        }
    }

    /**
     * The packages of the model, the deepest last.
     *
     * <p>The order matters: the readers of the format build the tree of the
     * packages from the names, and a package that is written before the
     * package it holds would take the place of that one.
     */
    private List<PackageNode> orderedPackages() {
        List<PackageNode> ordered = new ArrayList<>(model.packages());
        ordered.sort(Comparator
                .comparingInt((PackageNode pkg) -> pathOf(pkg).size())
                .thenComparing(PackageNode::fqn));
        return ordered;
    }

    /**
     * The path of a package, without the language it belongs to.
     *
     * <p>A model that holds several languages gives every language a
     * namespace of its own, and that namespace is not part of the path of
     * the package: the language is written in front of the path instead.
     */
    private List<String> pathOf(PackageNode pkg) {
        List<String> segments = new ArrayList<>();
        for (String segment : pkg.fqn().split("[.]|::")) {
            if (!segment.isEmpty()) {
                segments.add(segment);
            }
        }
        List<String> namespaces = model.languages();
        if (!namespaces.isEmpty() && segments.size() > 1
                && namespaces.contains(segments.get(0))) {
            segments.remove(0);
        }
        return segments;
    }

    /** The name of the namespace of a package. */
    private String namespaceName(PackageNode pkg) {
        return String.join("::", pathOf(pkg));
    }

    /** The name of the package of a package. */
    private String packageName(PackageNode pkg) {
        return languageOf(pkg) + "::" + namespaceName(pkg);
    }

    /** The language a package belongs to. */
    private String languageOf(PackageNode pkg) {
        List<String> namespaces = model.languages();
        if (!namespaces.isEmpty()) {
            for (String segment : pkg.fqn().split("[.]|::")) {
                if (namespaces.contains(segment)) {
                    return segment;
                }
            }
        }
        return language();
    }

    /** The file anchor of every file of the model. */
    private void anchors() {
        int id = nextId();
        anchors.put(UNKNOWN_FILE, id);
        out.append("(FAMIX.FileAnchor (id: ").append(id).append(")\n");
        out.append("\t(fileName '").append(UNKNOWN_FILE).append("')\n");
        out.append(")\n\n");
        for (String file : files()) {
            id = nextId();
            anchors.put(file, id);
            out.append("(FAMIX.FileAnchor (id: ").append(id).append(")\n");
            out.append("\t(fileName '").append(clean(fileName(file))).append("')\n");
            out.append(")\n\n");
        }
    }

    /** The files the entities of the model stand in. */
    private Set<String> files() {
        Set<String> files = new LinkedHashSet<>();
        for (TypeNode type : model.types()) {
            add(files, type.sourceFile());
            for (BehaviouralNode member : type.members()) {
                add(files, member.sourceFile());
            }
            for (StructuralNode field : type.fields()) {
                add(files, field.sourceFile());
            }
        }
        for (PackageNode pkg : model.packages()) {
            add(files, pkg.sourceFile());
            for (BehaviouralNode member : pkg.members()) {
                add(files, member.sourceFile());
            }
        }
        return files;
    }

    /** Adds a file to the set, when it is known. */
    private static void add(Set<String> files, String file) {
        if (file != null && !file.isBlank()) {
            files.add(file);
        }
    }

    /** The name of a file, the way the format writes it. */
    private static String fileName(String file) {
        return file.replace(SEPARATOR, '/');
    }

    /** The id of the file anchor of a file. */
    private Integer anchorOf(String file) {
        Integer id = anchors.get(file == null ? UNKNOWN_FILE : file);
        return id == null ? anchors.get(UNKNOWN_FILE) : id;
    }

    /** The class of every type of the model, and of every package that holds free functions. */
    private void classes() {
        for (TypeNode type : model.types()) {
            writeClass(type);
        }
        for (PackageNode pkg : model.packages()) {
            if (!pkg.members().isEmpty() || !pkg.fields().isEmpty()) {
                writeFreeFunctionClass(pkg);
            }
        }
    }

    /** The class of a type. */
    private void writeClass(TypeNode type) {
        PackageNode owner = type.owningPackage();
        int id = nextId();
        classes.put(type.fqn(), id);
        classCount++;
        out.append("(FAMIX.Class (id: ").append(id).append(")\n");
        out.append("\t(sourceAnchor (ref: ").append(anchorOf(type.sourceFile())).append("))\n");
        out.append("\t(parentPackage (ref: ").append(packageIdOf(owner)).append("))\n");
        Integer namespace = owner == null ? null : namespaces.get(owner.fqn());
        if (namespace != null) {
            out.append("\t(container (ref: ").append(namespace).append("))\n");
        }
        out.append("\t(name '").append(clean(type.simpleName())).append("')\n");
        if (type.isAbstract()) {
            out.append("\t(isAbstract true)\n");
        }
        writeMeasures(CLASS_MEASURES, type.fqn());
        out.append(")\n\n");
    }

    /**
     * The class that holds the free functions of a package.
     *
     * <p>The readers of the format need every method to belong to a class,
     * and a free function belongs to a package. The class is named after
     * the package it stands for, and it holds the measures of the free
     * functions it holds.
     */
    private void writeFreeFunctionClass(PackageNode pkg) {
        int id = nextId();
        freeFunctionClasses.put(pkg.fqn(), id);
        classCount++;
        out.append("(FAMIX.Class (id: ").append(id).append(")\n");
        out.append("\t(sourceAnchor (ref: ").append(anchorOf(pkg.sourceFile())).append("))\n");
        out.append("\t(parentPackage (ref: ").append(packageIdOf(pkg)).append("))\n");
        Integer namespace = namespaces.get(pkg.fqn());
        if (namespace != null) {
            out.append("\t(container (ref: ").append(namespace).append("))\n");
        }
        out.append("\t(name '").append(clean(freeFunctionClassName(pkg)))
           .append("')\n");
        out.append("\t(CBO ").append(number(coupledTypes(pkg))).append(")\n");
        out.append("\t(NOA ").append(number(pkg.fields().size())).append(")\n");
        out.append("\t(NOM ").append(number(pkg.members().size())).append(")\n");
        out.append("\t(NOPUBM ").append(number(publicMembers(pkg))).append(")\n");
        int complexity = 0;
        for (BehaviouralNode member : pkg.members()) {
            complexity += member.cyclomaticComplexity();
        }
        out.append("\t(WOC ").append(number(complexity)).append(")\n");
        out.append(")\n\n");
    }

    /**
     * The types the free functions of a package are coupled to.
     *
     * @param pkg the package
     * @return the number of the types
     */
    private static int coupledTypes(PackageNode pkg) {
        Set<String> coupled = new LinkedHashSet<>();
        for (BehaviouralNode member : pkg.members()) {
            coupled.addAll(member.calledTypes());
            coupled.addAll(member.foreignDataProviders());
        }
        return coupled.size();
    }

    /** The free functions of a package that are visible to the outside. */
    private static int publicMembers(PackageNode pkg) {
        int count = 0;
        for (BehaviouralNode member : pkg.members()) {
            if (member.isPublic()) {
                count++;
            }
        }
        return count;
    }

    /** The id of the package an entity belongs to. */
    private Integer packageIdOf(PackageNode owner) {
        if (owner == null) {
            return unknownPackage();
        }
        Integer id = packages.get(owner.fqn());
        return id == null ? unknownPackage() : id;
    }

    /**
     * The package that holds the entities that belong to no package.
     *
     * <p>The name is not the one of the format itself: a package with that
     * name is left out by the readers of the format, and a class that
     * belongs to it would be lost.
     */
    private Integer unknownPackage() {
        Integer id = packages.get(UNKNOWN_PACKAGE);
        if (id != null) {
            return id;
        }
        id = nextId();
        packages.put(UNKNOWN_PACKAGE, id);
        out.append("(FAMIX.Package (id: ").append(id).append(")\n");
        out.append("\t(name '").append(clean(language() + "::" + UNKNOWN_PACKAGE))
           .append("')\n");
        out.append(")\n\n");
        packageCount++;
        return id;
    }

    /** The attribute of every field of the model. */
    private void attributes() {
        for (TypeNode type : model.types()) {
            for (StructuralNode field : type.fields()) {
                writeAttribute(field, classes.get(type.fqn()));
            }
        }
        for (PackageNode pkg : model.packages()) {
            for (StructuralNode field : pkg.fields()) {
                writeAttribute(field, freeFunctionClass(pkg));
            }
        }
    }

    /** The attribute of a field. */
    private void writeAttribute(StructuralNode field, Integer parentType) {
        int id = nextId();
        attributes.put(key(field), id);
        attributeCount++;
        out.append("(FAMIX.Attribute (id: ").append(id).append(")\n");
        out.append("\t(name '").append(clean(field.simpleName())).append("')\n");
        out.append("\t(parentType (ref: ").append(parentType).append("))\n");
        Integer declared = field.typeFqn() == null ? null : classes.get(field.typeFqn());
        out.append("\t(declaredType (ref: ")
           .append(declared == null ? parentType : declared).append("))\n");
        out.append("\t(").append(visibility(field.visibility())).append(")\n");
        out.append(")\n\n");
    }

    /** The key a field is known by: the type that declares it and its name. */
    private static String key(StructuralNode field) {
        TypeNode owner = field.owner();
        if (owner == null) {
            return field.fqn();
        }
        return owner.fqn() + "#" + field.simpleName();
    }

    /** The method of every member of the model. */
    private void methods() {
        for (TypeNode type : model.types()) {
            for (BehaviouralNode member : type.members()) {
                writeMethod(member, classes.get(type.fqn()));
            }
        }
        for (PackageNode pkg : model.packages()) {
            for (BehaviouralNode member : pkg.members()) {
                writeMethod(member, freeFunctionClass(pkg));
            }
        }
    }

    /** The method of a member. */
    private void writeMethod(BehaviouralNode member, Integer parentType) {
        int id = nextId();
        methods.put(member.fqn(), id);
        methodCount++;
        out.append("(FAMIX.Method (id: ").append(id).append(")\n");
        out.append("\t(sourceAnchor (ref: ").append(anchorOf(member.sourceFile())).append("))\n");
        out.append("\t(parentType (ref: ").append(parentType).append("))\n");
        out.append("\t(declaredType (ref: ").append(parentType).append("))\n");
        out.append("\t(name '").append(clean(member.simpleName())).append("')\n");
        String signature = signature(member);
        signatures.put(member.fqn(), signature);
        out.append("\t(signature '").append(clean(signature)).append("')\n");
        out.append("\t(").append(visibility(member.visibility())).append(")\n");
        writeMethodMeasures(member.fqn());
        out.append(")\n\n");
    }

    /** The signature of a member, the way the format writes it. */
    private static String signature(BehaviouralNode member) {
        List<String> parameters = new ArrayList<>();
        for (String type : member.parameterTypes()) {
            parameters.add(simpleName(type));
        }
        return member.simpleName() + "(" + String.join(", ", parameters) + ")";
    }

    /** The name of a type, without the package that holds it. */
    private static String simpleName(String fqn) {
        if (fqn == null || fqn.isEmpty()) {
            return "";
        }
        int dot = fqn.lastIndexOf('.');
        int colon = fqn.lastIndexOf("::");
        int cut = Math.max(dot, colon);
        if (cut < 0) {
            return fqn;
        }
        return colon > dot ? fqn.substring(cut + 2) : fqn.substring(cut + 1);
    }

    /** The inheritance of every type of the model. */
    private void inheritances() {
        for (TypeNode type : model.types()) {
            for (TypeNode superType : type.superTypes()) {
                Integer subclass = classes.get(type.fqn());
                Integer superclass = classes.get(superType.fqn());
                if (subclass == null || superclass == null) {
                    continue;
                }
                int id = nextId();
                out.append("(FAMIX.Inheritance (id: ").append(id).append(")\n");
                out.append("\t(subclass (ref: ").append(subclass).append("))\n");
                out.append("\t(superclass (ref: ").append(superclass).append("))\n");
                out.append(")\n\n");
                inheritanceCount++;
            }
        }
    }

    /** The access of every data access of the model. */
    private void accesses() {
        for (BehaviouralNode member : members()) {
            Integer accessor = methods.get(member.fqn());
            if (accessor == null) {
                continue;
            }
            for (String key : member.accessesOwnData()) {
                writeAccess(key, accessor);
            }
            for (String key : member.accessesForeignData()) {
                writeAccess(key, accessor);
            }
        }
    }

    /** The access to an attribute. */
    private void writeAccess(String key, int accessor) {
        Integer variable = attributes.get(key);
        if (variable == null) {
            return;
        }
        out.append("(FAMIX.Access\n");
        out.append("\t(variable (ref: ").append(variable).append("))\n");
        out.append("\t(accessor (ref: ").append(accessor).append("))\n");
        out.append(")\n\n");
        accessCount++;
    }

    /** The invocation of every call of the model. */
    private void invocations() {
        for (BehaviouralNode member : members()) {
            Integer sender = methods.get(member.fqn());
            if (sender == null) {
                continue;
            }
            for (String target : member.calledMethods()) {
                Integer candidate = methods.get(target);
                if (candidate == null) {
                    continue;
                }
                out.append("(FAMIX.Invocation\n");
                out.append("\t(sender (ref: ").append(sender).append("))\n");
                out.append("\t(candidates (ref: ").append(candidate).append("))\n");
                String signature = signatures.get(target);
                out.append("\t(signature '").append(clean(signature == null ? "" : signature))
                   .append("')\n");
                out.append(")\n\n");
                invocationCount++;
            }
        }
    }

    /** The members of the model: the members of the types and the free functions. */
    private List<BehaviouralNode> members() {
        List<BehaviouralNode> members = new ArrayList<>();
        for (TypeNode type : model.types()) {
            members.addAll(type.members());
        }
        for (PackageNode pkg : model.packages()) {
            members.addAll(pkg.members());
        }
        return members;
    }

    /** The id of the class that holds the free functions of a package. */
    private Integer freeFunctionClass(PackageNode pkg) {
        return freeFunctionClasses.get(pkg.fqn());
    }

    /** The measures of an entity, in the names of the format. */
    private void writeMeasures(List<String> ids, String fqn) {
        Map<String, Double> values = measures.get(fqn);
        if (values == null) {
            return;
        }
        for (String id : ids) {
            Double value = values.get(id);
            if (value == null || value.isNaN() || value.isInfinite()) {
                continue;
            }
            out.append("\t(").append(id).append(" ").append(number(value)).append(")\n");
        }
    }

    /** The measures of a member, in the names of the format. */
    private void writeMethodMeasures(String fqn) {
        Map<String, Double> values = measures.get(fqn);
        if (values == null) {
            return;
        }
        for (Map.Entry<String, String> entry : METHOD_MEASURES.entrySet()) {
            Double value = values.get(entry.getKey());
            if (value == null || value.isNaN() || value.isInfinite()) {
                continue;
            }
            out.append("\t(").append(entry.getValue()).append(" ").append(number(value))
               .append(")\n");
        }
    }

    /** A measure, the way the format writes it. */
    private static String number(double value) {
        return String.format(Locale.ROOT, "%.2f", value);
    }

    /** The attribute of a member that says how visible it is. */
    private static String visibility(Visibility visibility) {
        return switch (visibility) {
            case PUBLIC -> "isPublic true";
            case PROTECTED -> "isProtected true";
            case PRIVATE -> "isPrivate true";
            case PACKAGE -> "isPackage true";
        };
    }

    /**
     * A name, cleaned of the characters the grammar of the format does not
     * allow in a name.
     */
    private static String clean(String name) {
        if (name == null) {
            return "";
        }
        StringBuilder cleaned = new StringBuilder();
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            boolean allowed = c != '\'' && c != '"' && c != '\t' && c != '\n' && c != '\r';
            cleaned.append(allowed ? c : '_');
        }
        return cleaned.toString();
    }
}
