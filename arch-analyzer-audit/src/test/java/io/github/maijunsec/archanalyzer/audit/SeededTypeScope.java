package io.github.maijunsec.archanalyzer.audit;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * The twenty-one rules of the type scope, one package each.
 *
 * <p>Every package of this scope holds one defect and nothing else, so a
 * rule that reports more than the planted defect is wrong. The one
 * exception is the type of the shotgun surgery: it hands out its three
 * attributes as well, so the truth names it for the exposed state too.
 */
final class SeededTypeScope {

    private SeededTypeScope() {
    }

    /** Writes the twenty packages of the type scope. */
    static void write(SeededCorpus corpus) throws IOException {
        dataClass(corpus);
        utilityClass(corpus);
        middleMan(corpus);
        refusedBequest(corpus);
        traditionBreaker(corpus);
        distortedHierarchy(corpus);
        schizophrenicClass(corpus);
        underutilizedInterface(corpus);
        dataClumps(corpus);
        unnecessaryCoupling(corpus);
        excessiveCoupling(corpus);
        speculativeGenerality(corpus);
        divergentChange(corpus);
        shotgunSurgery(corpus);
        duplicatedCode(corpus);
        siblingDuplication(corpus);
        internalDuplication(corpus);
        godClass(corpus);
        godClassInfusion(corpus);
        blobClass(corpus);
        exposedState(corpus);
    }

    /** A type with four attributes, four accessors and one other member. */
    private static void dataClass(SeededCorpus corpus) throws IOException {
        corpus.write("seed.type.data", "DataCarrier",
                "/** A type with four attributes and four accessors. */",
                "public class DataCarrier {",
                "    /** The width. */",
                "    private final int width;",
                "    /** The height. */",
                "    private final int height;",
                "    /** The depth. */",
                "    private final int depth;",
                "    /** The weight. */",
                "    private final int weight;",
                "    /** The accessor of the width. */",
                "    public int getWidth() {",
                "        return width;",
                "    }",
                "    /** The accessor of the height. */",
                "    public int getHeight() {",
                "        return height;",
                "    }",
                "    /** The accessor of the depth. */",
                "    public int getDepth() {",
                "        return depth;",
                "    }",
                "    /** The accessor of the weight. */",
                "    public int getWeight() {",
                "        return weight;",
                "    }",
                "    /** A member that is not an accessor: it reads three attributes. */",
                "    public int getVolume() {",
                "        return width * height * depth;",
                "    }",
                "}");
        corpus.expectType("DATA_CLASS", "seed.type.data.DataCarrier");
    }

    /** A type of nothing but static members and no state. */
    private static void utilityClass(SeededCorpus corpus) throws IOException {
        corpus.write("seed.type.utility", "Helpers",
                "/** Three static members and no state at all. */",
                "public class Helpers {",
                "    /** The first helper. */",
                "    public static int add(int left, int right) {",
                "        return left + right;",
                "    }",
                "    /** The second helper. */",
                "    public static int subtract(int left, int right) {",
                "        return left - right;",
                "    }",
                "    /** The third helper. */",
                "    public static int multiply(int left, int right) {",
                "        return left * right;",
                "    }",
                "}");
        corpus.expectType("UTILITY_CLASS", "seed.type.utility.Helpers");
    }

    /** A type whose members all hand their work on to another type. */
    private static void middleMan(SeededCorpus corpus) throws IOException {
        corpus.write("seed.type.middleman", "Forwarder",
                "/** The type that does the work. */",
                "class Target {",
                "    /** The first operation. */",
                "    public int first(int value) {",
                "        return value + 1;",
                "    }",
                "    /** The second operation. */",
                "    public int second(int value) {",
                "        return value + 2;",
                "    }",
                "}",
                "/** Every member of it hands its work on to the target. */",
                "public class Forwarder {",
                "    /** The first delegation. */",
                "    public int first(Target target, int value) {",
                "        return target.first(value);",
                "    }",
                "    /** The second delegation. */",
                "    public int second(Target target, int value) {",
                "        return target.second(value);",
                "    }",
                "}");
        corpus.expectType("MIDDLE_MAN", "seed.type.middleman.Forwarder");
    }

    /** A child that uses nothing of the state of its parent. */
    private static void refusedBequest(SeededCorpus corpus) throws IOException {
        corpus.write("seed.type.refused", "Refuser",
                "/** The parent with a field and an operation. */",
                "class RichParent {",
                "    /** The field of the parent. */",
                "    protected int value;",
                "    /** The operation of the parent. */",
                "    public int read() {",
                "        return value;",
                "    }",
                "}",
                "/**",
                " * A child that uses nothing of its parent: it inherits a field",
                " * and an operation and it touches neither of them.",
                " */",
                "public class Refuser extends RichParent {",
                "    /** An operation of its own. */",
                "    public int own() {",
                "        return 1;",
                "    }",
                "}");
        corpus.expectType("REFUSED_BEQUEST", "seed.type.refused.Refuser");
    }

    /** A child that only takes the behaviour of its parent over. */
    private static void traditionBreaker(SeededCorpus corpus) throws IOException {
        corpus.write("seed.type.tradition", "Child",
                "/** The parent with one operation. */",
                "class Parent {",
                "    /** The operation of the parent. */",
                "    public void work() {",
                "    }",
                "}",
                "/** A child that only takes the behaviour over. */",
                "public class Child extends Parent {",
                "    @Override",
                "    public void work() {",
                "    }",
                "}");
        corpus.expectType("TRADITION_BREAKER", "seed.type.tradition.Child");
    }

    /** A hierarchy that is deeper than six levels. */
    private static void distortedHierarchy(SeededCorpus corpus) throws IOException {
        List<String> body = new ArrayList<>();
        body.add("/** The root of the chain. */");
        body.add("class Level0 {");
        body.add("}");
        for (int level = 1; level <= 6; level++) {
            body.add("");
            body.add("/** One level deeper than the one before. */");
            body.add("class Level" + level + " extends Level" + (level - 1) + " {");
            body.add("}");
        }
        corpus.write("seed.type.deep", "Levels", body);
        corpus.expectType("DISTORTED_HIERARCHY", "seed.type.deep.Level6");
    }
    /**
     * A type that keeps two promises at the same time and that three clients
     * use.
     */
    private static void schizophrenicClass(SeededCorpus corpus) throws IOException {
        corpus.write("seed.type.schizo", "Schizophrenic",
                "/** The first promise. */",
                "interface First {",
                "    /** The first operation of the promise. */",
                "    void first();",
                "}",
                "/** The second promise. */",
                "interface Second {",
                "    /** The second operation of the promise. */",
                "    void second();",
                "}",
                "/**",
                " * A type that keeps two promises at the same time and that three",
                " * clients use.",
                " *",
                " * None of its members shares an attribute with another one, so the",
                " * class is not cohesive at all.",
                " */",
                "public class Schizophrenic implements First, Second {",
                "    /** The first operation. */",
                "    public void first() {",
                "    }",
                "    /** The second operation. */",
                "    public void second() {",
                "    }",
                "}",
                "/** The first client. */",
                "class ClientOne {",
                "    /** The use of the type. */",
                "    public void use(Schizophrenic target) {",
                "        target.first();",
                "    }",
                "}",
                "/** The second client. */",
                "class ClientTwo {",
                "    /** The use of the type. */",
                "    public void use(Schizophrenic target) {",
                "        target.second();",
                "    }",
                "}",
                "/** The third client. */",
                "class ClientThree {",
                "    /** The use of the type. */",
                "    public void use(Schizophrenic target) {",
                "        target.first();",
                "        target.second();",
                "    }",
                "}");
        corpus.expectType("SCHIZOPHRENIC_CLASS", "seed.type.schizo.Schizophrenic");
    }

    /** A promise that nobody uses. */
    private static void underutilizedInterface(SeededCorpus corpus) throws IOException {
        corpus.write("seed.type.lonely", "Lonely",
                "/** A promise that nobody uses. */",
                "public interface Lonely {",
                "    /** The operation of the promise. */",
                "    int operation();",
                "}");
        corpus.expectType("UNDERUTILIZED_INTERFACE", "seed.type.lonely.Lonely");
    }

    /**
     * Three types that carry the same two groups of parameters, and a type
     * that carries both groups in one signature.
     */
    private static void dataClumps(SeededCorpus corpus) throws IOException {
        List<String> body = new ArrayList<>();
        body.add("/** The first type of the first group. */");
        body.add("class Name {");
        body.add("}");
        body.add("/** The second type of the first group. */");
        body.add("class Ratio {");
        body.add("}");
        body.add("/** The type of the second group. */");
        body.add("class Size {");
        body.add("}");
        String[] sources = {"One", "Two", "Three"};
        for (int source = 0; source < sources.length; source++) {
            body.add("/** A type that carries the two groups. */");
            body.add("class ClumpSource" + sources[source] + " {");
            body.add("    /** The first carrier. */");
            body.add("    public void take(Name name, Ratio ratio) {");
            body.add("    }");
            body.add("    /** The second carrier. */");
            body.add("    public void give(Name name, Size size) {");
            body.add("    }");
            body.add("}");
        }
        body.add("/** A type that carries both groups in one signature. */");
        body.add("public class ClumpCarrier {");
        body.add("    /** The carrier of both groups. */");
        body.add("    public void carry(Name name, Ratio ratio, Size size) {");
        body.add("    }");
        body.add("}");
        corpus.write("seed.type.clump", "ClumpCarrier", body);
        corpus.expectType("DATA_CLUMPS", "seed.type.clump.ClumpCarrier");
        corpus.expectType("DATA_CLUMPS", "seed.type.clump.ClumpSourceOne");
        corpus.expectType("DATA_CLUMPS", "seed.type.clump.ClumpSourceTwo");
        corpus.expectType("DATA_CLUMPS", "seed.type.clump.ClumpSourceThree");
    }

    /** A type that imports a library it never uses. */
    private static void unnecessaryCoupling(SeededCorpus corpus) throws IOException {
        corpus.write("seed.type.unused", "Holder",
                "import java.util.ArrayList;",
                "import java.util.List;",
                "import java.util.Map;",
                "",
                "/** A type that imports three libraries and uses two of them. */",
                "public class Holder {",
                "    /** The list that is used. */",
                "    private final List<String> names = new ArrayList<>();",
                "    /** The accessor of the list. */",
                "    public List<String> names() {",
                "        return names;",
                "    }",
                "}");
        corpus.expectType("UNNECESSARY_COUPLING", "seed.type.unused.Holder");
    }

    /** A type that is coupled to more than twenty other types. */
    private static void excessiveCoupling(SeededCorpus corpus) throws IOException {
        List<String> body = new ArrayList<>();
        for (int index = 1; index <= 21; index++) {
            body.add("/** The provider number " + index + ". */");
            body.add("class Provider" + index + " {");
            body.add("    /** The value the provider hands out. */");
            body.add("    static int value;");
            body.add("}");
        }
        body.add("");
        body.add("/** A type that is coupled to twenty-one other types. */");
        body.add("public class Coupled {");
        body.add("    /** The read of the values of the providers. */");
        body.add("    public int total() {");
        StringBuilder read = new StringBuilder("        return ");
        for (int index = 1; index <= 21; index++) {
            if (index > 1) {
                read.append(" + ");
            }
            read.append("Provider").append(index).append(".value");
        }
        read.append(";");
        body.add(read.toString());
        body.add("    }");
        body.add("}");
        corpus.write("seed.type.coupled", "Coupled", body);
        corpus.expectType("EXCESSIVE_COUPLING", "seed.type.coupled.Coupled");
    }
    /** A type with eight members, five of which nobody calls. */
    private static void speculativeGenerality(SeededCorpus corpus) throws IOException {
        List<String> body = new ArrayList<>();
        body.add("/**");
        body.add(" * A type with eight members, five of which nobody calls.");
        body.add(" *");
        body.add(" * The three members that are called are the ones the clients need.");
        body.add(" */");
        body.add("public class Speculative {");
        for (int index = 1; index <= 8; index++) {
            body.add("");
            body.add("    /** The member number " + index + ". */");
            body.add("    public int member" + index + "(int value) {");
            body.add("        return value + " + index + ";");
            body.add("    }");
        }
        body.add("}");
        body.add("");
        body.add("/** The client that calls three of the members. */");
        body.add("class Client {");
        body.add("    /** The use of the type. */");
        body.add("    public int use(Speculative target, int value) {");
        body.add("        return target.member1(value) + target.member2(value) + target.member3(value);");
        body.add("    }");
        body.add("}");
        corpus.write("seed.type.speculative", "Speculative", body);
        corpus.expectType("SPECULATIVE_GENERALITY", "seed.type.speculative.Speculative");
    }

    /** A type with eight members that six clients use. */
    private static void divergentChange(SeededCorpus corpus) throws IOException {
        List<String> body = new ArrayList<>();
        body.add("/**");
        body.add(" * A type with eight members that six clients use.");
        body.add(" *");
        body.add(" * Every client needs it for another reason, so the type changes");
        body.add(" * for six different reasons.");
        body.add(" */");
        body.add("public class Divergent {");
        for (int index = 1; index <= 8; index++) {
            body.add("");
            body.add("    /** The member number " + index + ". */");
            body.add("    public int member" + index + "(int value) {");
            body.add("        return value + " + index + ";");
            body.add("    }");
        }
        body.add("}");
        for (int client = 1; client <= 6; client++) {
            body.add("");
            body.add("/** The client number " + client + ". */");
            body.add("class Client" + client + " {");
            body.add("    /** The use of the type. */");
            body.add("    public int use(Divergent target, int value) {");
            body.add("        return target.member" + client + "(value);");
            body.add("    }");
            body.add("}");
        }
        corpus.write("seed.type.diverge", "Divergent", body);
        corpus.expectType("DIVERGENT_CHANGE", "seed.type.diverge.Divergent");
    }

    /** A type with three attributes, two of which three other types read. */
    private static void shotgunSurgery(SeededCorpus corpus) throws IOException {
        List<String> body = new ArrayList<>();
        body.add("/**");
        body.add(" * A type with three attributes, two of which three other types read.");
        body.add(" */");
        body.add("public class Shared {");
        String[] names = {"alpha", "beta", "gamma"};
        for (String name : names) {
            body.add("    /** The attribute " + name + ". */");
            body.add("    public int " + name + ";");
        }
        body.add("}");
        String[] readers = {"One", "Two", "Three"};
        for (int reader = 0; reader < readers.length; reader++) {
            body.add("");
            body.add("/** A reader of the two attributes. */");
            body.add("class Reader" + readers[reader] + " {");
            body.add("    /** The read of the two attributes. */");
            body.add("    public int read(Shared shared) {");
            body.add("        return shared.alpha + shared.beta;");
            body.add("    }");
            body.add("}");
        }
        corpus.write("seed.type.shotgun", "Shared", body);
        corpus.expectType("SHOTGUN_SURGERY", "seed.type.shotgun.Shared");
        // The type hands out its three attributes and it has no behaviour at
        // all, so it is an exposed state as well. The truth says so.
        corpus.expectType("EXPOSED_STATE", "seed.type.shotgun.Shared");
    }

    /** Two types of one package that write the same block. */
    private static void duplicatedCode(SeededCorpus corpus) throws IOException {
        List<String> block = new ArrayList<>();
        block.add("    /** The block that the other type writes as well. */");
        block.add("    public int block(int value) {");
        block.add("        int aggregate = value;");
        for (int index = 1; index <= 12; index++) {
            block.add("        aggregate = aggregate + " + index + ";");
        }
        block.add("        return aggregate;");
        block.add("    }");
        List<String> first = new ArrayList<>();
        first.add("/** The first type that writes the block. */");
        first.add("class First {");
        first.addAll(block);
        first.add("}");
        List<String> second = new ArrayList<>();
        second.add("/** The second type that writes the same block. */");
        second.add("class Second {");
        second.addAll(block);
        second.add("}");
        corpus.write("seed.type.copy", "First", first);
        corpus.write("seed.type.copy", "Second", second);
        corpus.expectType("DUPLICATED_CODE", "seed.type.copy.First");
        corpus.expectType("DUPLICATED_CODE", "seed.type.copy.Second");
    }

    /** Two siblings that write the same block. */
    private static void siblingDuplication(SeededCorpus corpus) throws IOException {
        List<String> block = new ArrayList<>();
        block.add("    /** The block that the other sibling writes as well. */");
        block.add("    public int block(int value) {");
        block.add("        int accumulate = value;");
        for (int index = 1; index <= 12; index++) {
            block.add("        accumulate = accumulate + " + index + ";");
        }
        block.add("        return accumulate;");
        block.add("    }");
        List<String> body = new ArrayList<>();
        body.add("/** The parent of the two siblings. */");
        body.add("class Parent {");
        body.add("}");
        body.add("");
        body.add("/** The first sibling. */");
        body.add("class FirstSibling extends Parent {");
        body.addAll(block);
        body.add("}");
        body.add("");
        body.add("/** The second sibling. */");
        body.add("class SecondSibling extends Parent {");
        body.addAll(block);
        body.add("}");
        corpus.write("seed.type.siblings", "Siblings", body);
        corpus.expectType("SIGNIFICANT_SIBLING_DUPLICATION", "seed.type.siblings.FirstSibling");
        corpus.expectType("SIGNIFICANT_SIBLING_DUPLICATION", "seed.type.siblings.SecondSibling");
        corpus.expectType("DUPLICATED_CODE", "seed.type.siblings.FirstSibling");
        corpus.expectType("DUPLICATED_CODE", "seed.type.siblings.SecondSibling");
    }

    /** One type that writes the same block in two of its members. */
    private static void internalDuplication(SeededCorpus corpus) throws IOException {
        List<String> block = new ArrayList<>();
        block.add("        int intermediate = value;");
        for (int index = 1; index <= 12; index++) {
            block.add("        intermediate = intermediate + " + index + ";");
        }
        block.add("        return intermediate;");
        List<String> body = new ArrayList<>();
        body.add("/** A type that writes the same block twice. */");
        body.add("public class Twice {");
        body.add("    /** The copy number 1 of the block. */");
        body.add("    public int block1(int value) {");
        body.addAll(block);
        body.add("    }");
        body.add("");
        body.add("    /** The copy number 2 of the block. */");
        body.add("    public int block2(int value) {");
        body.addAll(block);
        body.add("    }");
        body.add("}");
        corpus.write("seed.type.twice", "Twice", body);
        corpus.expectType("SIGNIFICANT_INTERNAL_DUPLICATION", "seed.type.twice.Twice");
    }

    /**
     * A type with forty-eight members that reach into six other types of
     * their own package.
     *
     * <p>The class is a god class: its weight is above forty-seven, the
     * average of the foreign data of its members is six, and none of its
     * members shares an attribute with another one, so the class is not a
     * cohesive one. The members reach into six types, so they are not the
     * feature envy of the method either, because the envy needs five types
     * at the most.
     */
    private static void godClass(SeededCorpus corpus) throws IOException {
        List<String> body = new ArrayList<>();
        String[] providers = {"Alpha", "Beta", "Gamma", "Delta", "Epsilon", "Zeta"};
        for (String provider : providers) {
            body.add("/** The type the god class reads. */");
            body.add("class " + provider + " {");
            body.add("    /** The attribute the god class reads. */");
            body.add("    static int value;");
            body.add("}");
            body.add("");
        }
        body.add("/**");
        body.add(" * A type with forty-eight members that reach into six other types");
        body.add(" * of their own package.");
        body.add(" *");
        body.add(" * The weight of the class is above forty-seven and the average of");
        body.add(" * the foreign data of its members is six, and none of its members");
        body.add(" * shares an attribute with another one, so the class is a god class");
        body.add(" * and not a cohesive one.");
        body.add(" */");
        body.add("public class GodClass {");
        for (int index = 1; index <= 48; index++) {
            body.add("");
            body.add("    /** The member number " + index + ". */");
            body.add("    public int member" + index + "() {");
            StringBuilder read = new StringBuilder("        return ");
            if (index > 1) {
                read.append("member").append(index - 1).append("() + ");
            }
            for (String provider : providers) {
                if (read.length() > "        return ".length()) {
                    read.append(" + ");
                }
                read.append(provider).append(".value");
            }
            read.append(";");
            body.add(read.toString());
            body.add("    }");
        }
        body.add("}");
        corpus.write("seed.type.god", "GodClass", body);
        corpus.expectType("GOD_CLASS", "seed.type.god.GodClass");
    }

    /**
     * A type that gets its data from three unrelated classes of three other
     * packages.
     *
     * <p>The weight of the type is above sixty-five, the type is not
     * cohesive at all, and three classes of other packages hand it their
     * data, so it is the god class of the inFusion form.
     */
    private static void godClassInfusion(SeededCorpus corpus) throws IOException {
        String[] providers = {"Alpha", "Beta", "Gamma"};
        for (String provider : providers) {
            List<String> capsule = new ArrayList<>();
            capsule.add("/** The capsule number "
                    + (provider.equals("Alpha") ? 1 : provider.equals("Beta") ? 2 : 3)
                    + " of the foreign data. */");
            capsule.add("public abstract class " + provider + " {");
            capsule.add("    /** The value the capsule hands out. */");
            capsule.add("    public static int value;");
            capsule.add("}");
            corpus.write("seed.data", provider, capsule);
        }
        // The three capsules hold data and no behaviour, so the package is a
        // data module as well. The truth says so.
        corpus.expectPackage("DATA_MODULE", "seed.data");
        List<String> body = new ArrayList<>();
        body.add("import seed.data.Alpha;");
        body.add("import seed.data.Beta;");
        body.add("import seed.data.Gamma;");
        body.add("");
        body.add("/**");
        body.add(" * A type that gets its data from three unrelated classes of three");
        body.add(" * other packages.");
        body.add(" *");
        body.add(" * The weight of the type is above sixty-five and the type is not");
        body.add(" * cohesive at all, and three classes of other packages hand it their");
        body.add(" * data, so it is the god class of the inFusion form.");
        body.add(" */");
        body.add("public class Infused {");
        for (int index = 1; index <= 66; index++) {
            body.add("");
            body.add("    /** The member number " + index + ". */");
            body.add("    public int member" + index + "() {");
            StringBuilder read = new StringBuilder("        return ");
            if (index > 1) {
                read.append("member").append(index - 1).append("() + ");
            }
            for (String provider : providers) {
                if (read.length() > "        return ".length()) {
                    read.append(" + ");
                }
                read.append(provider).append(".value");
            }
            read.append(";");
            body.add(read.toString());
            body.add("    }");
        }
        body.add("}");
        corpus.write("seed.type.infusion", "Infused", body);
        corpus.expectType("GOD_CLASS_INFUSION", "seed.type.infusion.Infused");
    }

    /**
     * A type of more than a thousand lines whose members decide a lot.
     *
     * <p>Every member is short and decides little, so the type is a blob and
     * none of its members is a blob operation. Every member reaches into
     * the data of another type, so none of them is a middle man either.
     */
    private static void blobClass(SeededCorpus corpus) throws IOException {
        List<String> body = new ArrayList<>();
        body.add("/** The type the blob class reaches into. */");
        body.add("class Provider {");
        body.add("    /** The value the provider hands out. */");
        body.add("    static int value;");
        body.add("}");
        body.add("");
        body.add("/**");
        body.add(" * A type of more than a thousand lines whose members decide a lot.");
        body.add(" *");
        body.add(" * Every member is short and decides little, so the type is a blob");
        body.add(" * and none of its members is a blob operation.");
        body.add(" */");
        body.add("public class Blob {");
        for (int index = 1; index <= 30; index++) {
            body.add("");
            body.add("    /** The member number " + index + ". */");
            body.add("    public int member" + index + "(int accumulator) {");
            body.add("        accumulator = accumulator + Provider.value;");
            for (int branch = 1; branch <= 3; branch++) {
                body.add("        if (accumulator > " + branch + ") {");
                body.add("            accumulator = accumulator + " + branch + ";");
                body.add("        }");
            }
            for (int filler = 4; filler <= 25; filler++) {
                body.add("        accumulator = accumulator + " + filler + ";");
            }
            if (index > 1) {
                body.add("        accumulator = accumulator + member" + (index - 1) + "(0);");
            }
            body.add("        return accumulator;");
            body.add("    }");
        }
        body.add("}");
        corpus.write("seed.type.blob", "Blob", body);
        corpus.expectType("BLOB_CLASS", "seed.type.blob.Blob");
        // The package that holds the blob class carries more than a blob class
        // carries, so it is a blob module as well. The truth says so.
        corpus.expectPackage("BLOB_MODULE", "seed.type.blob");
        corpus.expectType("SIGNIFICANT_INTERNAL_DUPLICATION", "seed.type.blob.Blob");
    }

    /**
     * A type that hands out every attribute it has.
     *
     * <p>It has 3 public attributes and no behaviour at all: every one
     * of them can be read and written from the outside, and there is not one
     * accessor that would keep the state of the type to itself.
     */
    private static void exposedState(SeededCorpus corpus) throws IOException {
        List<String> body = new ArrayList<>();
        body.add("/**");
        body.add(" * A type that hands out every attribute it has.");
        body.add(" *");
        body.add(" * It has no behaviour at all, so every one of its attributes can be");
        body.add(" * read and written from the outside.");
        body.add(" */");
        body.add("public class Exposed {");
        for (int index = 1; index <= 3; index++) {
            body.add("    /** The attribute number " + index + ". */");
            body.add("    public int attribute" + index + ";");
        }
        body.add("}");
        corpus.write("seed.type.exposed", "Exposed", body);
        corpus.expectType("EXPOSED_STATE", "seed.type.exposed.Exposed");
        // The package holds data and no behaviour at all, so it is a data
        // module as well. The truth says so.
        corpus.expectPackage("DATA_MODULE", "seed.type.exposed");
    }
}
