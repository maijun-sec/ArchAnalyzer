package io.github.maijunsec.archanalyzer.audit;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * The three rules of the package scope.
 *
 * <p>The packages of this scope are the only ones of the corpus that depend
 * on each other, because the criteria of the package scope are about the
 * dependencies between the packages.
 */
final class SeededPackageScope {

    private SeededPackageScope() {
    }

    /** Writes the packages of the package scope. */
    static void write(SeededCorpus corpus) throws IOException {
        sapBreaker(corpus);
        sapBreaker(corpus);
        externalDuplication(corpus);
        modules(corpus);
    }

    /**
     * A chain of four packages.
     *
     * <p>The base of the chain is concrete and three packages lean on it, so
     * it is stable and concrete at the same time, which is what breaks the
     * stable abstractions principle. The unstable package leans on a package
     * that is at least as unstable as it is, which is what breaks the stable
     * dependencies principle. The other two packages of the chain hold no
     * defect of their own.
     */
    private static void sapBreaker(SeededCorpus corpus) throws IOException {
        corpus.write("seed.arch.base", "Base",
                "/** The base that the provider leans on. */",
                "public class Base {",
                "    /** The value the base hands out. */",
                "    public static int current;",
                "}");
        corpus.write("seed.arch.provider", "Provider",
                "import seed.arch.base.Base;",
                "",
                "/** The contract of the provider. */",
                "public interface ProviderContract {",
                "}",
                "",
                "/** The provider that the unstable service leans on. */",
                "public class Provider implements ProviderContract {",
                "    /** The operation that the service leans on. */",
                "    public static int compute() {",
                "        return Base.current;",
                "    }",
                "}");
        corpus.write("seed.arch.unstable", "Unstable",
                "import seed.arch.provider.Provider;",
                "",
                "/** The contract of the unstable service. */",
                "public interface UnstableContract {",
                "}",
                "",
                "/**",
                " * A service that leans on a package that is at least as unstable",
                " * as it is itself.",
                " */",
                "public class Unstable implements UnstableContract {",
                "    /** The operation that the consumer leans on. */",
                "    public static int handle() {",
                "        return Provider.compute();",
                "    }",
                "}");
        corpus.write("seed.arch.consumer", "Consumer",
                "import seed.arch.unstable.Unstable;",
                "",
                "/** The consumer of the unstable service. */",
                "public class Consumer {",
                "    /** The use of the service. */",
                "    public static int run() {",
                "        return Unstable.handle();",
                "    }",
                "}");
        corpus.expectPackage("SAP_BREAKER", "seed.arch.base");
        corpus.expectPackage("UNSTABLE_DEPENDENCIES", "seed.arch.unstable");
    }

    /** Two types of two packages that write the same block. */
    private static void externalDuplication(SeededCorpus corpus) throws IOException {
        List<String> block = new ArrayList<>();
        block.add("    /** The block that the other package writes as well. */");
        block.add("    public int block(int value) {");
        block.add("        int subtotal = value;");
        for (int index = 1; index <= 12; index++) {
            block.add("        subtotal = subtotal + " + index + ";");
        }
        block.add("        return subtotal;");
        block.add("    }");
        List<String> alpha = new ArrayList<>();
        alpha.add("/** The first type that writes the block. */");
        alpha.add("public class Alpha {");
        alpha.addAll(block);
        alpha.add("}");
        List<String> beta = new ArrayList<>();
        beta.add("/** The second type that writes the same block. */");
        beta.add("public class Beta {");
        beta.addAll(block);
        beta.add("}");
        corpus.write("seed.ext.alpha", "Alpha", alpha);
        corpus.write("seed.ext.beta", "Beta", beta);
        corpus.expectPackage("SIGNIFICANT_EXTERNAL_DUPLICATION", "seed.ext.alpha");
        corpus.expectPackage("SIGNIFICANT_EXTERNAL_DUPLICATION", "seed.ext.beta");
        corpus.expectType("DUPLICATED_CODE", "seed.ext.alpha.Alpha");
        corpus.expectType("DUPLICATED_CODE", "seed.ext.beta.Beta");
    }

    /**
     * The three criteria of the module scope.
     *
     * <p>The module of this tool is the package of the model, and the three
     * packages below hold the three defects of the module scope: a module
     * that carries too much behaviour, a module that carries too much code
     * and a module that holds data and no behaviour.
     */
    private static void modules(SeededCorpus corpus) throws IOException {
        godModule(corpus);
        blobModule(corpus);
        dataModule(corpus);
    }

    /**
     * A module that carries the behaviour of ten god classes.
     *
     * <p>The module holds forty-eight types, and every one of them has a
     * method of a complexity of ten, so the complexity of the module is four
     * hundred and eighty and the criterion of the god module fires on it.
     * The code of the module stays under a thousand lines, so that the
     * criterion of the blob module does not fire on the same package.
     *
     * <p>The variable of a type has a length of its own, so that no two types
     * of the module write the same block: a criterion that is planted for
     * another defect must not fire here.
     */
    private static void godModule(SeededCorpus corpus) throws IOException {
        for (int index = 1; index <= 48; index++) {
            String name = "v".repeat(index);
            List<String> body = new ArrayList<>();
            body.add("/** A type of the god module. */");
            body.add("public class God" + index + " {");
            body.add("");
            body.add("    /** The method that carries the complexity of the type. */");
            body.add("    public int run(int running) {");
            body.add("        int " + name + " = running;");
            for (int branch = 0; branch < 9; branch++) {
                body.add("        if (" + name + " > " + branch + ") { " + name + " = " + name + " + 1; }");
            }
            body.add("        return " + name + ";");
            body.add("    }");
            body.add("}");
            corpus.write("seed.mod.god", "God" + index, body);
        }
        corpus.expectPackage("GOD_MODULE", "seed.mod.god");
    }

    /**
     * A module that carries the code of a blob class.
     *
     * <p>The module holds fourteen types, and every one of them has a method
     * of seventy-nine lines, so the module carries more than a thousand lines
     * of code. The complexity of the module stays under the bound of the god
     * module, so that the two criteria do not fire on the same package, and
     * every method of it stays under the bounds of the criteria of the method
     * scope.
     */
    private static void blobModule(SeededCorpus corpus) throws IOException {
        for (int index = 1; index <= 14; index++) {
            String name = "v".repeat(50 + index);
            List<String> body = new ArrayList<>();
            body.add("/** A type of the blob module. */");
            body.add("public class Blob" + index + " {");
            body.add("");
            body.add("    /** The method that carries the code of the module. */");
            body.add("    public int run(int running) {");
            body.add("        int " + name + " = running;");
            for (int step = 0; step < 68; step++) {
                body.add("        " + name + " = " + name + " + 1;");
            }
            for (int branch = 0; branch < 7; branch++) {
                body.add("        if (" + name + " > " + branch + ") { " + name + " = " + name + " + 1; }");
            }
            body.add("        return " + name + ";");
            body.add("    }");
            body.add("}");
            corpus.write("seed.mod.blob", "Blob" + index, body);
        }
        corpus.expectPackage("BLOB_MODULE", "seed.mod.blob");
    }

    /**
     * A module that holds data and no behaviour.
     *
     * <p>The module holds a type of five constants and no method at all. The
     * constants are private, so that the criterion of the exposed state does
     * not fire on the type: a criterion that is planted for another defect
     * must not fire here.
     */
    private static void dataModule(SeededCorpus corpus) throws IOException {
        List<String> body = new ArrayList<>();
        body.add("/** The constants of the data module. */");
        body.add("public class Constants {");
        body.add("");
        for (int index = 1; index <= 5; index++) {
            body.add("    /** The constant number " + index + ". */");
            body.add("    private static final int CONSTANT_" + index + " = " + index + ";");
            body.add("");
        }
        body.add("}");
        corpus.write("seed.mod.data", "Constants", body);
        corpus.expectPackage("DATA_MODULE", "seed.mod.data");
    }
}

