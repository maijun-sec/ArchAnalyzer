package io.archanalyzer.audit;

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
}
