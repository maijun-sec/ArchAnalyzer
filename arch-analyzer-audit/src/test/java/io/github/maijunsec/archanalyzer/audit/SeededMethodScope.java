package io.github.maijunsec.archanalyzer.audit;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * The eight rules of the method scope, one package each.
 *
 * <p>Every package of this scope holds one defect and nothing else, so a
 * rule that reports more than the planted defect is wrong.
 *
 * <p>The names of the local variables of the packages are of a different
 * length each, on purpose: the signature of a line of code keeps the
 * length of its identifiers, so two packages whose variables have the same
 * length would write blocks that look the same, and the duplication
 * criteria would find them in each other.
 */
final class SeededMethodScope {

    private SeededMethodScope() {
    }

    /** Writes the eight packages of the method scope. */
    static void write(SeededCorpus corpus) throws IOException {
        longMethod(corpus);
        longParameterList(corpus);
        complexMethod(corpus);
        deepNesting(corpus);
        blobOperation(corpus);
        messageChains(corpus);
        featureEnvy(corpus);
        intensiveCoupling(corpus);
    }

    /**
     * A method that is longer than eighty lines and that decides nothing.
     *
     * <p>The statements of the method repeat on purpose: a copy that one
     * method writes twice is not a duplication, because the criterion of the
     * tool counts a block that two members write.
     */
    private static void longMethod(SeededCorpus corpus) throws IOException {
        List<String> body = new ArrayList<>();
        body.add("/** A type with a method that is longer than eighty lines. */");
        body.add("public class Lengthy {");
        body.add("");
        body.add("    /** The long method. */");
        body.add("    public int run(int running) {");
        String[] forms = {
            "        running = running + 1;",
            "        running = running - 1;",
            "        running = running * 2;",
            "        running = running / 1;",
            "        running = running % 3;"};
        for (int index = 0; index < 85; index++) {
            body.add(forms[index % forms.length]);
        }
        body.add("        return running;");
        body.add("    }");
        body.add("}");
        corpus.write("seed.method.lengthy", "Lengthy", body);
        corpus.expectMethod("LONG_METHOD", "seed.method.lengthy.Lengthy", "run", "int");
    }

    /** A method with six parameters. */
    private static void longParameterList(SeededCorpus corpus) throws IOException {
        corpus.write("seed.method.params", "ManyParameters",
                "/** A type with a method of six parameters. */",
                "public class ManyParameters {",
                "",
                "    /** The method with the six parameters. */",
                "    public int combine(int one, int two, int three, int four,",
                "            int five, int six) {",
                "        return one + two + three + four + five + six;",
                "    }",
                "}");
        corpus.expectMethod("LONG_PARAMETER_LIST", "seed.method.params.ManyParameters",
                "combine", "int", "int", "int", "int", "int", "int");
    }

    /**
     * A method that decides twenty-two times and that stays short, so that
     * it is a complex method and not a blob operation.
     */
    private static void complexMethod(SeededCorpus corpus) throws IOException {
        List<String> body = new ArrayList<>();
        body.add("/** A type with a method that decides twenty-two times. */");
        body.add("public class ComplexMethod {");
        body.add("");
        body.add("    /** The complex method. */");
        body.add("    public int complex(int result) {");
        body.add("        int gain = 0;");
        for (int index = 1; index <= 21; index++) {
            body.add("        if (result > " + index + ") gain = gain + 1;");
        }
        body.add("        return gain;");
        body.add("    }");
        body.add("}");
        corpus.write("seed.method.complex", "ComplexMethod", body);
        corpus.expectMethod("COMPLEX_METHOD", "seed.method.complex.ComplexMethod",
                "complex", "int");
    }

    /** A method that nests four levels deep. */
    private static void deepNesting(SeededCorpus corpus) throws IOException {
        corpus.write("seed.method.nesting", "DeepMethod",
                "/** A type with a method that nests four levels deep. */",
                "public class DeepMethod {",
                "",
                "    /** The nested method. */",
                "    public int nested(int tally) {",
                "        if (tally > 0) {",
                "            if (tally > 1) {",
                "                if (tally > 2) {",
                "                    if (tally > 3) {",
                "                        return tally;",
                "                    }",
                "                }",
                "            }",
                "        }",
                "        return 0;",
                "    }",
                "}");
        corpus.expectMethod("DEEP_NESTING", "seed.method.nesting.DeepMethod", "nested", "int");
    }
    /**
     * A method that is long and that decides a lot: a blob operation.
     *
     * <p>The method is kept under forty lines, so that the blob operation
     * is found and the long method of the same language is not.
     */
    private static void blobOperation(SeededCorpus corpus) throws IOException {
        List<String> body = new ArrayList<>();
        body.add("/** A type with a method that is long and that decides a lot. */");
        body.add("public class BlobMethod {");
        body.add("");
        body.add("    /** The blob operation. */");
        body.add("    public int blob(int total) {");
        for (int index = 1; index <= 12; index++) {
            body.add("        if (total > " + index + ") {");
            body.add("            total = total + " + index + ";");
            body.add("        }");
        }
        body.add("        total = total + 13;");
        body.add("        total = total + 14;");
        body.add("        total = total + 15;");
        body.add("        return total;");
        body.add("    }");
        body.add("}");
        corpus.write("seed.method.blob", "BlobMethod", body);
        corpus.expectMethod("BLOB_OPERATION", "seed.method.blob.BlobMethod", "blob", "int");
    }

    /** A method that walks a chain of five calls. */
    private static void messageChains(SeededCorpus corpus) throws IOException {
        corpus.write("seed.method.chain", "Chained",
                "/** The type the chain of calls walks over. */",
                "class Leaf {",
                "",
                "    /** The next link of the chain. */",
                "    public Leaf next() {",
                "        return this;",
                "    }",
                "",
                "    /** The end of the chain. */",
                "    public int value() {",
                "        return 1;",
                "    }",
                "}",
                "",
                "/** A type with a method that walks a chain of calls. */",
                "public class Chained {",
                "",
                "    /** The leaf the chain walks over. */",
                "    private final Leaf leaf = new Leaf();",
                "",
                "    /** The chain of the calls. */",
                "    public int length() {",
                "        return leaf.next().next().next().next().next().value();",
                "    }",
                "}");
        corpus.expectMethod("MESSAGE_CHAINS", "seed.method.chain.Chained", "length");
    }

    /**
     * A method that reads six attributes of another type and none of its
     * own.
     */
    private static void featureEnvy(SeededCorpus corpus) throws IOException {
        corpus.write("seed.method.envy", "Envious",
                "/** The bag of the attributes. */",
                "class Bag {",
                "",
                "    /** The first attribute. */",
                "    int one;",
                "",
                "    /** The second attribute. */",
                "    int two;",
                "",
                "    /** The third attribute. */",
                "    int three;",
                "",
                "    /** The fourth attribute. */",
                "    int four;",
                "",
                "    /** The fifth attribute. */",
                "    int five;",
                "",
                "    /** The sixth attribute. */",
                "    int six;",
                "}",
                "",
                "/**",
                " * A type with a method that reads six attributes of another type",
                " * and none of its own.",
                " */",
                "public class Envious {",
                "",
                "    /** The method that envies the data of the bag. */",
                "    public int total(Bag bag) {",
                "        return bag.one + bag.two + bag.three + bag.four + bag.five + bag.six;",
                "    }",
                "}");
        corpus.expectMethod("FEATURE_ENVY", "seed.method.envy.Envious", "total", "seed.method.envy.Bag");
    }

    /** A method that calls the twelve operations of three types. */
    private static void intensiveCoupling(SeededCorpus corpus) throws IOException {
        List<String> body = new ArrayList<>();
        String[] names = {"First", "Second", "Third"};
        for (int type = 0; type < names.length; type++) {
            body.add("/** The type number " + (type + 1) + " of the calls. */");
            body.add("class " + names[type] + " {");
            for (int index = 1; index <= 4; index++) {
                body.add("");
                body.add("    /** The operation number " + index + ". */");
                body.add("    public int operation" + index + "() {");
                body.add("        return " + (index + type * 10) + ";");
                body.add("    }");
            }
            body.add("}");
            body.add("");
        }
        body.add("/**");
        body.add(" * A type with a method that calls the twelve operations of three");
        body.add(" * types.");
        body.add(" *");
        body.add(" * The calls concentrate in three types, and there are more than");
        body.add(" * ten of them.");
        body.add(" */");
        body.add("public class Intensive {");
        body.add("");
        body.add("    /** The method with the twelve calls. */");
        body.add("    public int total(First first, Second second, Third third) {");
        StringBuilder call = new StringBuilder("        return ");
        for (int type = 0; type < names.length; type++) {
            for (int index = 1; index <= 4; index++) {
                if (type > 0 || index > 1) {
                    call.append(" + ");
                }
                call.append(names[type].toLowerCase()).append(".operation").append(index).append("()");
            }
        }
        call.append(";");
        body.add(call.toString());
        body.add("    }");
        body.add("}");
        corpus.write("seed.method.intensive", "Intensive", body);
        corpus.expectMethod("INTENSIVE_COUPLING", "seed.method.intensive.Intensive",
                "total", "seed.method.intensive.First", "seed.method.intensive.Second",
                "seed.method.intensive.Third");
    }
}
