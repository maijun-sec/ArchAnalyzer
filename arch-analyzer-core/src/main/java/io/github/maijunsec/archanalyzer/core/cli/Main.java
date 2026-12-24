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

package io.github.maijunsec.archanalyzer.core.cli;

import io.github.maijunsec.archanalyzer.core.accuracy.AccuracyAudit;
import io.github.maijunsec.archanalyzer.core.analysis.AnalysisResult;
import io.github.maijunsec.archanalyzer.core.analysis.Analyzer;
import io.github.maijunsec.archanalyzer.core.architecture.ArchitectureConfig;
import io.github.maijunsec.archanalyzer.core.architecture.DependencyGraph;
import io.github.maijunsec.archanalyzer.core.architecture.DesignTopology;
import io.github.maijunsec.archanalyzer.core.architecture.ServiceTopology;
import io.github.maijunsec.archanalyzer.core.city.City;
import io.github.maijunsec.archanalyzer.core.detection.AdaptiveBaseline;
import io.github.maijunsec.archanalyzer.core.detection.Baseline;
import io.github.maijunsec.archanalyzer.core.detection.BaselineLoader;
import io.github.maijunsec.archanalyzer.core.detection.FlawInstance;
import io.github.maijunsec.archanalyzer.core.detection.Rule;
import io.github.maijunsec.archanalyzer.core.detection.RuleLoader;
import io.github.maijunsec.archanalyzer.core.frontend.FrontendRegistry;
import io.github.maijunsec.archanalyzer.core.frontend.ParseRequest;
import io.github.maijunsec.archanalyzer.core.frontend.SourceExclusions;
import io.github.maijunsec.archanalyzer.core.frontend.SourceFrontend;
import io.github.maijunsec.archanalyzer.core.impact.ChangeImpact;
import io.github.maijunsec.archanalyzer.core.impact.GitDiff;
import io.github.maijunsec.archanalyzer.core.insight.InsightJsonWriter;
import io.github.maijunsec.archanalyzer.core.insight.InsightQuery;
import io.github.maijunsec.archanalyzer.core.insight.InsightQueryEngine;
import io.github.maijunsec.archanalyzer.core.insight.InsightQueryParser;
import io.github.maijunsec.archanalyzer.core.insight.InsightResult;
import io.github.maijunsec.archanalyzer.core.model.ModelExporter;
import io.github.maijunsec.archanalyzer.core.model.ModelImporter;
import io.github.maijunsec.archanalyzer.core.model.ModelMerger;
import io.github.maijunsec.archanalyzer.core.model.ModelJson;
import io.github.maijunsec.archanalyzer.core.model.MseWriter;
import io.github.maijunsec.archanalyzer.core.metrics.MetricContext;
import io.github.maijunsec.archanalyzer.core.model.SystemModel;
import io.github.maijunsec.archanalyzer.core.quality.QualityModel;
import io.github.maijunsec.archanalyzer.core.quality.QualityModelLoader;
import io.github.maijunsec.archanalyzer.core.trend.Snapshot;
import io.github.maijunsec.archanalyzer.core.trend.SnapshotComparison;
import io.github.maijunsec.archanalyzer.core.trend.SnapshotIO;
import io.github.maijunsec.archanalyzer.core.report.AccuracyHtmlWriter;
import io.github.maijunsec.archanalyzer.core.report.AccuracyReportWriter;
import io.github.maijunsec.archanalyzer.core.report.CityHtmlWriter;
import io.github.maijunsec.archanalyzer.core.report.DependencyGraphHtmlWriter;
import io.github.maijunsec.archanalyzer.core.report.HtmlReportWriter;
import io.github.maijunsec.archanalyzer.core.report.InheritanceHtmlWriter;
import io.github.maijunsec.archanalyzer.core.report.ReportFacts;
import io.github.maijunsec.archanalyzer.core.report.ReportWriter;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Command line entry point.
 *
 * <p>The entry point lives in the core, because it knows nothing about a
 * language: the frontends are found through the service loader, and every
 * frontend brings the rules that fit its language.
 *
 * <pre>
 *   arch-analyzer analyze -s &lt;source-root&gt; [-o &lt;output.json&gt;] [--html &lt;output.html&gt;]
 *                       [--rules &lt;file&gt;] [--lang &lt;ids&gt;] [--mse &lt;file&gt;]
 *                       [--compile-commands &lt;file&gt;]
 *                       [--baseline &lt;academic|adaptive|file&gt;] [--quality-model &lt;file&gt;] [--architecture-only]
 *                       [--snapshot &lt;file&gt;] [--save-snapshot &lt;file&gt;] [--only-new]
 *                       [--fail-on &lt;severity&gt;] [--max-findings &lt;n&gt;]
 *   arch-analyzer audit -s &lt;source-root&gt; [--lang &lt;id&gt;] [-o &lt;accuracy.json&gt;]
 *                       [--html &lt;accuracy.html&gt;] [--probe &lt;n&gt;]
 *   arch-analyzer frontends
 * </pre>
 */
public final class Main {

    /** How many rows of the answer of a question are printed. */
    private static final int INSIGHT_PRINT_LIMIT = 200;

    public static void main(String[] args) {
        if (args.length == 0) {
            printUsage();
            System.exit(2);
        }

        String command = args[0];
        switch (command) {
            case "analyze" -> System.exit(runAnalyze(args));
            case "audit" -> System.exit(runAudit(args));
            case "dump-model" -> System.exit(runDumpModel(args));
            case "frontends" -> {
                System.out.println("Registered frontends:");
                System.out.println(FrontendRegistry.describe());
            }
            case "--help", "-h", "help" -> printUsage();
            default -> {
                System.err.println("Unknown command: " + command);
                printUsage();
                System.exit(2);
            }
        }
    }

    /**
     * Writes the model of a project in its language-neutral form.
     *
     * <p>This is the other half of the contract: a frontend that is not
     * written in Java writes the same form, and the two can then be compared
     * entity by entity and metric by metric.
     */
    private static int runDumpModel(String[] args) {
        Path sourceRoot = null;
        Path output = null;
        Path compileDatabase = null;
        String language = null;
        Set<String> excludes = new LinkedHashSet<>();

        for (int i = 1; i < args.length; i++) {
            switch (args[i]) {
                case "-s", "--source" -> sourceRoot = Path.of(args[++i]);
                case "-o", "--output" -> output = Path.of(args[++i]);
                case "--compile-commands" -> compileDatabase = Path.of(args[++i]);
                case "--lang" -> language = args[++i];
                case "--exclude" -> excludes.add(args[++i]);
                default -> {
                    System.err.println("Unknown option: " + args[i]);
                    printUsage();
                    return 2;
                }
            }
        }

        if (sourceRoot == null) {
            System.err.println("Missing --source");
            printUsage();
            return 2;
        }
        SourceFrontend frontend = FrontendRegistry.resolve(language).orElse(null);
        if (frontend == null) {
            System.err.println("No frontend available. Registered:");
            System.err.println(FrontendRegistry.describe());
            return 2;
        }

        try {
            SystemModel model = frontend.parse(new ParseRequest(
                    List.of(sourceRoot), List.of(), compileDatabase, null,
                    SourceExclusions.withDefaults(excludes)));
            // The frontend knows the language it read; the model keeps it, so
            // that the model that is written out can be read and analyzed
            // again without being told what it is.
            model.setLanguage(frontend.languageId(), frontend.commentStyle());
            ModelJson.Document exported = ModelExporter.export(model);
            ModelJson.Document document = new ModelJson.Document(
                    exported.version(),
                    exported.name(),
                    frontend.languageId(),
                    frontend.commentStyle(),
                    exported.packages(),
                    exported.types(),
                    exported.relations(),
                    exported.references());
            Path file = output != null ? output : Path.of("model.json");
            ModelJson.write(document, file);
            System.out.println("Model written to " + file.toAbsolutePath());
            return 0;
        } catch (Exception ex) {
            System.err.println("Could not write the model: " + ex.getMessage());
            return 1;
        }
    }

    /**
     * Reports how far the numbers of an analysis can be trusted.
     *
     * <p>The audit is about the analysis and not about the code: it says how
     * many of the references the frontend looked for were found, where the
     * ones that were not found stand, and which measures rest on which kind
     * of reference. It is the answer to "can I trust these numbers".
     */
    private static int runAudit(String[] args) {
        Path sourceRoot = null;
        Path output = null;
        Path htmlOutput = null;
        Path modelFile = null;
        Path compileDatabase = null;
        String language = null;
        int probe = AccuracyAudit.DEFAULT_PROBE_SAMPLE;
        Set<String> excludes = new LinkedHashSet<>();

        for (int i = 1; i < args.length; i++) {
            switch (args[i]) {
                case "-s", "--source" -> sourceRoot = Path.of(args[++i]);
                case "-o", "--output" -> output = Path.of(args[++i]);
                case "--html" -> htmlOutput = Path.of(args[++i]);
                case "--lang" -> language = args[++i];
                case "--model" -> modelFile = Path.of(args[++i]);
                case "--compile-commands" -> compileDatabase = Path.of(args[++i]);
                case "--exclude" -> excludes.add(args[++i]);
                case "--probe" -> probe = Integer.parseInt(args[++i]);
                default -> {
                    System.err.println("Unknown option: " + args[i]);
                    printUsage();
                    return 2;
                }
            }
        }

        if (sourceRoot == null && modelFile == null) {
            System.err.println("Missing --source or --model");
            printUsage();
            return 2;
        }
        if (sourceRoot != null && modelFile != null) {
            System.err.println("Give either --source or --model, not both");
            return 2;
        }

        try {
            SystemModel model;
            if (modelFile != null) {
                model = ModelImporter.importModel(ModelJson.read(modelFile));
            } else {
                SourceFrontend frontend = FrontendRegistry.resolve(language).orElse(null);
                if (frontend == null) {
                    System.err.println("No frontend available. Registered:");
                    System.err.println(FrontendRegistry.describe());
                    return 2;
                }
                model = frontend.parse(new ParseRequest(
                        List.of(sourceRoot), List.of(), compileDatabase, null,
                        SourceExclusions.withDefaults(excludes)));
                model.setLanguage(frontend.languageId(), frontend.commentStyle());
            }

            AccuracyAudit audit = AccuracyAudit.of(model, Analyzer.defaultMetrics(), probe);

            if (output != null) {
                new AccuracyReportWriter().write(audit, output);
                System.out.println("Accuracy audit written to " + output.toAbsolutePath());
            }
            if (htmlOutput != null) {
                new AccuracyHtmlWriter().write(audit, htmlOutput);
                System.out.println("Accuracy audit written to " + htmlOutput.toAbsolutePath());
            }

            printAudit(audit);
            return 0;
        } catch (Exception ex) {
            System.err.println("The audit failed: " + ex.getMessage());
            ex.printStackTrace(System.err);
            return 1;
        }
    }

    /**
     * The audit, on the console.
     *
     * <p>The console is where the question is asked most often, so the
     * answer has to be there: the verdict, the resolution of every kind of
     * reference, and the measures that could not be computed at all.
     */
    private static void printAudit(AccuracyAudit audit) {
        System.out.println();
        System.out.println("=== Accuracy audit ===");
        System.out.println("Verdict: " + audit.verdict().state());
        for (String finding : audit.verdict().findings()) {
            System.out.println("  - " + finding);
        }
        System.out.println();
        System.out.printf("%-22s %8s %10s %12s %10s%n",
                "Kind of reference", "total", "resolved", "unresolved", "ratio");
        for (AccuracyAudit.ReferenceAccuracy accuracy : audit.referenceAccuracy()) {
            System.out.printf("%-22s %8d %10d %12d %9.1f%%%n",
                    accuracy.kind().label(),
                    accuracy.total(),
                    accuracy.resolved(),
                    accuracy.unresolved(),
                    accuracy.ratio() * 100);
        }
        System.out.println();
        System.out.println("Unresolved references listed: " + audit.unresolvedReferences().size()
                + (audit.model().unresolvedSampleOverflow() > 0
                    ? " (and " + audit.model().unresolvedSampleOverflow() + " more)" : ""));

        long unusable = audit.metricAccuracy().stream()
                .filter(m -> m.entities() > 0 && m.computed() == 0)
                .count();
        long partial = audit.metricAccuracy().stream()
                .filter(m -> m.entities() > 0 && m.computed() > 0 && m.computed() < m.entities())
                .count();
        long resting = audit.metricAccuracy().stream()
                .filter(m -> m.resolution().values().stream().anyMatch(ratio -> ratio < 1.0))
                .count();
        long unmeasured = audit.metricAccuracy().stream()
                .filter(m -> !m.unmeasuredDependencies().isEmpty())
                .count();
        System.out.println("Measures that could not be computed for any entity: " + unusable);
        System.out.println("Measures that could not be computed for every entity: " + partial);
        System.out.println("Measures that rest on an unresolved kind of reference: " + resting);
        System.out.println("Measures that rest on a kind of reference the frontend never counted: "
                + unmeasured);
        System.out.println();
    }

    /**
     * Runs the analyze command and returns the exit code.
     *
     * <p>The method is visible to the tests of this package: they need the
     * exit code, and a test cannot let the command end the JVM.
     */
    static int runAnalyze(String[] args) {
        Path sourceRoot = null;
        Path output = null;
        Path htmlOutput = null;
        Path depsHtmlOutput = null;
        String depsLevelOption = null;
        Path cityOutput = null;
        String cityLevelOption = null;
        String cityHeightOption = null;
        String cityWidthOption = null;
        String cityColourOption = null;
        String cityOrderOption = null;
        Path inheritanceOutput = null;
        Path mseOutput = null;
        Path rulesFile = null;
        Path compileDatabase = null;
        Path modelFile = null;
        String language = null;
        String baselineOption = null;
        String qualityModelOption = null;
        String failOnOption = null;
        String maxFindingsOption = null;
        String snapshotOption = null;
        String saveSnapshotOption = null;
        String queryOption = null;
        Path queryOutput = null;
        String impactOption = null;
        boolean onlyNew = false;
        boolean failOnHigh = false;
        boolean architectureOnly = false;
        Set<String> excludes = new LinkedHashSet<>();

        for (int i = 1; i < args.length; i++) {
            switch (args[i]) {
                case "-s", "--source" -> sourceRoot = Path.of(args[++i]);
                case "-o", "--output" -> output = Path.of(args[++i]);
                case "--html" -> htmlOutput = Path.of(args[++i]);
                case "--deps-html" -> depsHtmlOutput = Path.of(args[++i]);
                case "--deps-level" -> depsLevelOption = args[++i];
                case "--city" -> cityOutput = Path.of(args[++i]);
                case "--city-level", "--city-height", "--city-width",
                     "--city-color", "--city-order" -> {
                    // An option without a value is a mistake of the command
                    // line, and a mistake of the command line is found
                    // before the work is done.
                    if (++i >= args.length) {
                        System.err.println("Missing value for " + args[i - 1]);
                        printUsage();
                        return 2;
                    }
                    switch (args[i - 1]) {
                        case "--city-level" -> cityLevelOption = args[i];
                        case "--city-height" -> cityHeightOption = args[i];
                        case "--city-width" -> cityWidthOption = args[i];
                        case "--city-color" -> cityColourOption = args[i];
                        case "--city-order" -> cityOrderOption = args[i];
                    }
                }
                case "--inheritance" -> inheritanceOutput = Path.of(args[++i]);
                case "--mse" -> mseOutput = Path.of(args[++i]);
                case "--query" -> queryOption = args[++i];
                case "--query-output" -> queryOutput = Path.of(args[++i]);
                case "--impact" -> impactOption = args[++i];
                case "--rules" -> rulesFile = Path.of(args[++i]);
                case "--baseline" -> baselineOption = args[++i];
                case "--quality-model" -> qualityModelOption = args[++i];
                case "--snapshot" -> snapshotOption = args[++i];
                case "--save-snapshot" -> saveSnapshotOption = args[++i];
                case "--only-new" -> onlyNew = true;
                case "--compile-commands" -> compileDatabase = Path.of(args[++i]);
                case "--model" -> modelFile = Path.of(args[++i]);
                case "--lang" -> language = args[++i];
                case "--exclude" -> excludes.add(args[++i]);
                case "--fail-on-high" -> failOnHigh = true;
                case "--architecture-only" -> architectureOnly = true;
                case "--fail-on" -> {
                    if (++i >= args.length) {
                        System.err.println("Missing value for --fail-on");
                        printUsage();
                        return 2;
                    }
                    failOnOption = args[i];
                }
                case "--max-findings" -> {
                    if (++i >= args.length) {
                        System.err.println("Missing value for --max-findings");
                        printUsage();
                        return 2;
                    }
                    maxFindingsOption = args[i];
                }
                default -> {
                    System.err.println("Unknown option: " + args[i]);
                    printUsage();
                    return 2;
                }
            }
        }

        // The gate is read before the analysis starts: a gate that names a
        // severity nobody knows is a mistake of the command line, and a
        // mistake of the command line is found before the work is done.
        FailGate gate;
        try {
            gate = FailGate.of(failOnOption, maxFindingsOption);
        } catch (IllegalArgumentException ex) {
            System.err.println("Invalid gate: " + ex.getMessage());
            printUsage();
            return 2;
        }

        if (sourceRoot == null && modelFile == null) {
            System.err.println("Missing --source or --model");
            printUsage();
            return 2;
        }
        if (sourceRoot != null && modelFile != null) {
            System.err.println("Give either --source or --model, not both");
            return 2;
        }
        if (sourceRoot != null && !Files.isDirectory(sourceRoot)) {
            System.err.println("Source root is not a directory: " + sourceRoot);
            return 2;
        }
        if (modelFile != null && !Files.isRegularFile(modelFile)) {
            System.err.println("Model file is not a file: " + modelFile);
            return 2;
        }
        if (onlyNew && snapshotOption == null) {
            System.err.println("--only-new needs --snapshot: there is nothing to compare with");
            printUsage();
            return 2;
        }

        // The level of the dependency map is read before the work starts: a
        // level nobody knows is a mistake of the command line, and a
        // mistake of the command line is found before the work is done.
        DependencyGraph.Level depsLevel = DependencyGraph.Level.PACKAGE;
        if (depsLevelOption != null) {
            try {
                depsLevel = DependencyGraph.Level.parse(depsLevelOption);
            } catch (IllegalArgumentException ex) {
                System.err.println("Invalid dependency level: " + ex.getMessage());
                printUsage();
                return 2;
            }
        }

        // The level of the city is read the same way: a level nobody knows
        // is a mistake of the command line, and it is found before the work
        // is done.
        City.Level cityLevel = City.Level.PACKAGE;

        // The measures the channels of the city are bound to are read the
        // same way: a measure nobody knows must cost nothing.
        City.Channels cityChannels;
        try {
            cityChannels = new City.Channels(
                    cityMeasure(cityHeightOption, "the height", "LOC"),
                    cityMeasure(cityWidthOption, "the width", "members"),
                    cityMeasure(cityColourOption, "the colour", "defects"),
                    cityMeasure(cityOrderOption, "the order", "LOC"));
        } catch (IllegalArgumentException ex) {
            System.err.println("Invalid city measure: " + ex.getMessage());
            printUsage();
            return 2;
        }
        if (cityLevelOption != null) {
            try {
                cityLevel = City.Level.parse(cityLevelOption);
            } catch (IllegalArgumentException ex) {
                System.err.println("Invalid city level: " + ex.getMessage());
                printUsage();
                return 2;
            }
        }

        try {
            SystemModel model;
            SourceFrontend frontend = null;
            List<SourceFrontend> frontends = new ArrayList<>();
            if (modelFile != null) {
                // A model that a frontend of another language wrote. The
                // rules still come from the frontend of that language.
                ModelJson.Document document = ModelJson.read(modelFile);
                model = ModelImporter.importModel(document);
                if (language == null) {
                    language = document.language();
                }
                // A model of several languages keeps the rules of every one
                // of them, so that a model that was written out is measured
                // the way the run that wrote it measured it.
                frontends = frontendsOf(language);
            } else {
                try {
                    frontends = resolveFrontends(language);
                } catch (IllegalArgumentException ex) {
                    System.err.println("No frontend available: " + ex.getMessage());
                    System.err.println("Registered:");
                    System.err.println(FrontendRegistry.describe());
                    return 2;
                }
                if (frontends.isEmpty()) {
                    System.err.println("No frontend available. Registered:");
                    System.err.println(FrontendRegistry.describe());
                    return 2;
                }
                // A run may cover several languages: the models of the
                // frontends are merged into one model, and the analysis
                // measures the whole system at once.
                List<SystemModel> models = new ArrayList<>();
                for (SourceFrontend found : frontends) {
                    SystemModel parsed = found.parse(new ParseRequest(
                            List.of(sourceRoot), List.of(), compileDatabase, null,
                            SourceExclusions.withDefaults(excludes)));
                    parsed.setLanguage(found.languageId(), found.commentStyle());
                    models.add(parsed);
                }
                frontend = frontends.get(0);
                model = ModelMerger.merge(models);
            }

            // The baseline is resolved after the model, because the adaptive
            // baseline is computed from the distribution of the project.
            Baseline baseline = baseline(model, baselineOption);

            // The quality model says how the design properties roll up into
            // the quality attributes. It is read from a file, so that the
            // policy of the quality index is not written into the code.
            QualityModel qualityModel = qualityModel(qualityModelOption);

            // The architecture layer and the design flaw rules are two
            // separate layers. The architecture layer reads the shape of the
            // dependency graph and is configured by the architecture file;
            // the design flaws come from the rule set of the language. The
            // architecture-only mode runs the first one and leaves the
            // second one out.
            List<Rule> rules = new ArrayList<>();
            if (!architectureOnly) {
                if (rulesFile != null) {
                    rules.addAll(RuleLoader.load(rulesFile, baseline));
                } else if (frontends.size() > 1) {
                    // A run that covers several languages uses the rules of
                    // every one of them, and every rule is applied to the
                    // entities of its own language: the thresholds of a
                    // criterion follow the conventions of the language the
                    // rule was written for, and the conventions of one
                    // language are not the conventions of another one.
                    for (SourceFrontend found : frontends) {
                        for (Rule rule : found.defaultRules(baseline)) {
                            rules.add(rule.withLanguage(found.languageId()));
                        }
                    }
                } else {
                    if (frontend == null) {
                        frontend = FrontendRegistry.resolve(language).orElse(null);
                    }
                    if (frontend != null) {
                        rules.addAll(frontend.defaultRules(baseline));
                    }
                    if (rules.isEmpty()) {
                        rules.addAll(RuleLoader.loadResource("/rules/class-flaws.yml", baseline));
                        rules.addAll(RuleLoader.loadResource("/rules/method-flaws.yml", baseline));
                        rules.addAll(RuleLoader.loadResource("/rules/package-flaws.yml", baseline));
                    }
                }
            }

            ArchitectureConfig architectureConfig = architectureConfig(rulesFile);
            AnalysisResult result = new Analyzer(rules, qualityModel,
                    Analyzer.defaultMetrics(), architectureConfig, baseline).analyze(model);
            // The services and the databases are not in the model of the
            // language: only the project knows that a group of packages is
            // a service, so it declares that, and the report and the map
            // are drawn from the declaration.
            ServiceTopology topology = ServiceTopology.of(result.model(), architectureConfig);
            // The design of the project is declared the same way, and the
            // report says what the code does against it.
            DesignTopology design = DesignTopology.of(result.model(), architectureConfig.design());

            // The reach of a change: the diff of a commit range, the
            // entities in the files it touched, and everything that uses
            // them.
            ChangeImpact impact = null;
            if (impactOption != null) {
                try {
                    List<String> changed = GitDiff.changedFiles(
                            sourceRoot == null ? Path.of(".") : sourceRoot,
                            impactOption);
                    impact = ChangeImpact.of(result.model(), changed);
                } catch (IllegalArgumentException ex) {
                    System.err.println("Could not read the changes: " + ex.getMessage());
                    return 2;
                }
            }
            ReportFacts facts = new ReportFacts(topology, design, impact);

            // The historical baseline: the snapshot of an earlier run. The
            // team keeps the file next to its code, and the comparison says
            // what is new since then.
            if (saveSnapshotOption != null) {
                Path file = Path.of(saveSnapshotOption);
                SnapshotIO.write(Snapshot.of(result), file);
                System.out.println("Snapshot written to " + file.toAbsolutePath());
            }
            if (snapshotOption != null) {
                Path file = Path.of(snapshotOption);
                if (!Files.isRegularFile(file)) {
                    System.err.println("No such snapshot file: " + snapshotOption);
                    return 2;
                }
                Snapshot snapshot = SnapshotIO.read(file);
                SnapshotComparison comparison =
                        SnapshotComparison.of(snapshot, snapshotOption, result);
                // The comparison travels with the result, and the
                // findings are narrowed afterwards - otherwise the report
                // would not say what the new findings are.
                result = result.withSnapshotComparison(comparison);
                if (onlyNew) {
                    result = result.withFlaws(comparison.newFindings());
                }
                System.out.printf(
                        "Compared with %s: %d new, %d fixed, QDI %+.2f per KLOC%n",
                        snapshotOption, comparison.newFindings().size(),
                        comparison.fixedFindings().size(), comparison.qdiDelta());
                if (!comparison.sameThresholds()) {
                    System.out.println("Warning: the thresholds of the snapshot and of "
                            + "this run are not the same - the difference is not only the code.");
                }
            }

            if (output != null) {
                new ReportWriter().write(result, output, facts);
                System.out.println("Report written to " + output.toAbsolutePath());
            }
            // The model in the format of the FAMIX metamodel: the format
            // inFamix writes and the polymetric views read.
            if (mseOutput != null) {
                MseWriter.Summary summary =
                        new MseWriter().write(result.model(), result.metrics(), mseOutput);
                System.out.println("MSE written to " + mseOutput.toAbsolutePath()
                        + " (" + summary.classes() + " classes, "
                        + summary.methods() + " methods)");
            }
            // The dependency map is written first, so that the report of
            // the run can point at it.
            String graphLink = "";
            if (depsHtmlOutput != null) {
                new DependencyGraphHtmlWriter().write(result, depsHtmlOutput,
                        depsLevel, topology);
                System.out.println("Dependency map written to " + depsHtmlOutput.toAbsolutePath());
                if (htmlOutput != null) {
                    graphLink = relativeLink(htmlOutput, depsHtmlOutput);
                }
            }
            // The city is written before the report, so that the report of
            // the run can point at it as well.
            String cityLink = "";
            if (cityOutput != null) {
                new CityHtmlWriter().write(result, cityOutput, cityLevel, cityChannels);
                System.out.println("City written to " + cityOutput.toAbsolutePath());
                if (htmlOutput != null) {
                    cityLink = relativeLink(htmlOutput, cityOutput);
                }
            }
            // The inheritance is written before the report as well, so
            // that the report of the run can point at it too.
            String inheritanceLink = "";
            if (inheritanceOutput != null) {
                new InheritanceHtmlWriter().write(result, inheritanceOutput);
                System.out.println("Inheritance written to "
                        + inheritanceOutput.toAbsolutePath());
                if (htmlOutput != null) {
                    inheritanceLink = relativeLink(htmlOutput, inheritanceOutput);
                }
            }
            if (htmlOutput != null) {
                new HtmlReportWriter(graphLink, depsLevel, facts, cityLink, inheritanceLink)
                        .write(result, htmlOutput);
                System.out.println("HTML report written to " + htmlOutput.toAbsolutePath());
            }

            // A question that nobody thought of in advance is answered here.
            if (queryOption != null) {
                InsightResult insight;
                try {
                    InsightQuery query = InsightQueryParser.parse(queryOption);
                    insight = InsightQueryEngine.run(result, query);
                } catch (IllegalArgumentException wrong) {
                    System.err.println("Invalid query: " + wrong.getMessage());
                    return 2;
                }
                printInsight(insight);
                if (queryOutput != null) {
                    new InsightJsonWriter().write(insight, queryOutput);
                    System.out.println("Insight written to " + queryOutput.toAbsolutePath());
                }
            }

            // The reach of a change is asked for after the analysis, because
            // the model of the run is what the change is read against.
            if (impact != null) {
                printImpact(impact);
            }

            if (gate.isActive()) {
                System.out.println("Gate: exit 1 when " + gate.conditions() + ".");
            }

            printSummary(result, architectureOnly);

            // The gate of the command line and the gate that was always
            // there are the same kind of thing: a run that breaks one of
            // them does not pass.
            boolean failed = false;
            if (failOnHigh) {
                failed = result.flaws().stream()
                        .anyMatch(f -> f.severity().rank() >= 3);
            }
            for (String reason : gate.failures(result.flaws())) {
                System.out.println("Gate: FAILED - " + reason + ".");
                failed = true;
            }
            return failed ? 1 : 0;
        } catch (Exception ex) {
            System.err.println("Analysis failed: " + ex.getMessage());
            ex.printStackTrace(System.err);
            return 1;
        }
    }

    /**
     * Prints the answer of a question about the analysis.
     *
     * <p>The answer can hold thousands of rows, so only the first ones are
     * printed; the JSON file of the answer holds all of them.
     */
    /**
     * Prints the reach of a change.
     *
     * @param impact what a range of commits reaches
     */
    private static void printImpact(ChangeImpact impact) {
        System.out.println();
        System.out.println("Impact of the change:");
        System.out.println("  Changed files: " + impact.changedFiles().size());
        System.out.println("  Changed entities: " + impact.changed().size());
        System.out.println("  Impacted entities: " + impact.impacted().size());
        System.out.println("  Packages reached: " + impact.packages());
        System.out.println("  Longest reach: " + impact.maxDistance() + " steps");
    }

    private static void printInsight(InsightResult insight) {
        int printed = Math.min(insight.count(), INSIGHT_PRINT_LIMIT);
        System.out.println();
        System.out.println("Insight: " + insight.query());
        System.out.println("Matches: " + insight.count());
        if (insight.count() == 0) {
            return;
        }
        System.out.println();
        int[] widths = new int[insight.columns().size()];
        for (int i = 0; i < widths.length; i++) {
            String column = insight.columns().get(i);
            int width = column.length();
            for (int row = 0; row < printed; row++) {
                width = Math.max(width, insight.rows().get(row)
                        .getOrDefault(column, "").length());
            }
            widths[i] = width;
        }
        for (int i = 0; i < widths.length; i++) {
            System.out.print(pad(insight.columns().get(i), widths[i], i == widths.length - 1));
        }
        System.out.println();
        for (int row = 0; row < printed; row++) {
            var values = insight.rows().get(row);
            for (int i = 0; i < widths.length; i++) {
                System.out.print(pad(values.getOrDefault(insight.columns().get(i), ""),
                        widths[i], i == widths.length - 1));
            }
            System.out.println();
        }
        if (insight.count() > printed) {
            System.out.println("... and " + (insight.count() - printed) + " more");
        }
    }

    /** One cell of the table of the answer. */
    private static String pad(String value, int width, boolean last) {
        return last ? value : String.format("%-" + width + "s  ", value);
    }

    /**
     * The baseline the thresholds come from.
     *
     * <p>"academic" is the set of numbers the literature gives, and it ships
     * with the tool. "adaptive" takes them from the distribution of the
     * project under analysis, which is what the mechanism analysis asks for.
     * Anything else is read as the path of a baseline file, so that a team
     * can run its own calibration.
     *
     * @param model  the model of the project under analysis
     * @param option what the command line asked for, or null for the default
     * @return the baseline the thresholds are resolved against
     */
    private static Baseline baseline(SystemModel model, String option) throws IOException {
        Baseline academic = BaselineLoader.bundled();
        if (option == null) {
            return academic;
        }
        String name = option.trim().toLowerCase(Locale.ROOT);
        if (name.equals(BaselineLoader.ACADEMIC)) {
            return academic;
        }
        if (name.equals("adaptive") || name.equals(AdaptiveBaseline.NAME)) {
            MetricContext context = new MetricContext(model);
            return AdaptiveBaseline.from(model, context, Analyzer.defaultMetrics(), academic);
        }
        Path file = Path.of(option);
        if (!Files.isRegularFile(file)) {
            throw new IllegalArgumentException("no such baseline file: " + option);
        }
        return BaselineLoader.load(file);
    }

    /**
     * The quality model the quality index is aggregated with.
     *
     * <p>The model that ships with the tool is the default. A file of its own
     * can be named, so that a team can weigh the quality attributes the way
     * its own process does; the report then says which file was in effect.
     *
     * @param option what the command line asked for, or null for the default
     * @return the quality model of the run
     */
    private static QualityModel qualityModel(String option) throws IOException {
        if (option == null) {
            return QualityModelLoader.bundled();
        }
        Path file = Path.of(option);
        if (!Files.isRegularFile(file)) {
            throw new IllegalArgumentException("no such quality model file: " + option);
        }
        return QualityModelLoader.load(file);
    }

    /**
     * The architecture layer configuration.
     *
     * <p>When the analysis runs with a custom rule file, the architecture
     * configuration is taken from the companion file next to it, so that a team
     * that ships its own rule set ships its own thresholds too.
     */
    private static ArchitectureConfig architectureConfig(Path rulesFile) {
        try {
            if (rulesFile != null) {
                Path sibling = rulesFile.resolveSibling("architecture.yml");
                if (Files.isRegularFile(sibling)) {
                    return ArchitectureConfig.load(sibling);
                }
            }
            return ArchitectureConfig.loadResource("/rules/architecture.yml");
        } catch (Exception ex) {
            System.err.println("Could not read the architecture configuration: " + ex.getMessage());
            return ArchitectureConfig.defaults();
        }
    }

    private static void printSummary(AnalysisResult result, boolean architectureOnly) {
        var p = result.pyramid();
        System.out.println();
        System.out.println("=== ArchAnalyzer summary ===");
        if (architectureOnly) {
            System.out.println("Mode: architecture only (the architecture layer, no design flaws)");
        }
        System.out.printf("Packages: %d   Types: %d   Methods: %d   LOC: %d%n",
                p.packages(), p.classes(), p.methods(), p.linesOfCode());
        System.out.printf("Model completeness: %.1f%% resolved (%d unresolved of %d)%n",
                result.model().resolutionRatio() * 100,
                result.model().unresolvedReferences(),
                result.model().totalReferences());
        System.out.printf("QDI: total=%.2f  normalized=%.2f per KLOC%n",
                result.qdi().total(), result.qdi().normalized());
        if (!result.baseline().name().isBlank()) {
            System.out.printf("Thresholds: %s (%d constants)%n",
                    result.baseline().name(), result.baseline().constants().size());
        }
        if (!result.qualityModel().name().isBlank()) {
            System.out.printf("Quality model: %s (%s)%n",
                    result.qualityModel().name(), result.qualityModel().source());
        }
        System.out.println();

        if (result.flaws().isEmpty()) {
            System.out.println(architectureOnly
                    ? "No architecture flaws detected."
                    : "No design flaws detected.");
            return;
        }

        System.out.println("Detected flaws:");
        int index = 1;
        for (FlawInstance flaw : result.flaws()) {
            System.out.printf("%3d. [%-8s] %-42s %s%n",
                    index++, flaw.severity(), flaw.name(), flaw.location());
            if (!flaw.trace().isEmpty()) {
                for (var decision : flaw.trace()) {
                    System.out.printf("       %s %s (actual %s, threshold %s)%n",
                            decision.passed() ? "[ok]" : "[--]",
                            decision.condition(),
                            decision.actualValue(),
                            decision.threshold());
                }
            }
        }
    }

    /**
     * The link from one report to another, written the way a browser reads
     * it.
     *
     * @param from the report that holds the link
     * @param to   the report the link points at
     * @return the path of the second report, relative to the first one
     */
    private static String relativeLink(Path from, Path to) {
        try {
            Path directory = from.toAbsolutePath().getParent();
            Path target = to.toAbsolutePath();
            if (directory == null) {
                return target.toString().replace('\\', '/');
            }
            return directory.relativize(target).toString().replace('\\', '/');
        } catch (Exception ex) {
            return to.toString().replace('\\', '/');
        }
    }

    /**
     * The frontends of the run.
     *
     * <p>A run may cover several languages: the ids are separated by
     * commas, and the models of the frontends are merged into one model,
     * so that the analysis measures the whole system at once.
     *
     * @param languages the ids of the languages, null when the reader did
     *                  not name any
     * @return the frontends, one per language
     * @throws IllegalArgumentException when a language nobody knows is named
     */
    private static List<SourceFrontend> resolveFrontends(String languages) {
        List<SourceFrontend> frontends = new ArrayList<>();
        if (languages == null || languages.isBlank()) {
            FrontendRegistry.resolve(null).ifPresent(frontends::add);
            return frontends;
        }
        for (String id : languages.split(",")) {
            String wanted = id.trim();
            if (wanted.isEmpty()) {
                continue;
            }
            SourceFrontend frontend = FrontendRegistry.find(wanted).orElse(null);
            if (frontend == null) {
                throw new IllegalArgumentException("no frontend for the language: " + wanted);
            }
            frontends.add(frontend);
        }
        return frontends;
    }

    /**
     * The frontends of the languages of a model.
     *
     * <p>A model of several languages names them all, and a language nobody
     * knows is left out: a model is read even when the frontend of its
     * language is not on the path, and the rules of the core are used then.
     *
     * @param languages the ids of the languages
     * @return the frontends of the languages that are known
     */
    private static List<SourceFrontend> frontendsOf(String languages) {
        List<SourceFrontend> frontends = new ArrayList<>();
        if (languages == null || languages.isBlank()) {
            return frontends;
        }
        for (String id : languages.split("[+,]")) {
            String wanted = id.trim();
            if (wanted.isEmpty()) {
                continue;
            }
            FrontendRegistry.find(wanted).ifPresent(frontends::add);
        }
        return frontends;
    }

    /**
     * The measure a channel of the city is bound to.
     *
     * <p>A measure nobody knows is a mistake of the command line, and a
     * mistake of the command line is found before the work is done.
     *
     * @param given    the measure of the command line, null when the reader
     *                 did not name one
     * @param channel  the name of the channel, for the message
     * @param fallback the measure the channel is bound to by default
     * @return the measure the channel is bound to
     */
    private static String cityMeasure(String given, String channel, String fallback) {
        if (given == null || given.isBlank()) {
            return fallback;
        }
        String wanted = given.trim();
        if (!City.isOffered(wanted)) {
            throw new IllegalArgumentException("the measure '" + wanted + "' of "
                    + channel + " of the city is not one of the measures of the run (known: "
                    + String.join(", ", City.offeredMeasures()) + ")");
        }
        return wanted;
    }

    private static void printUsage() {
        System.out.println("""
                ArchAnalyzer - architecture and design quality analyzer

                Usage:
                  arch-analyzer analyze -s <source-root> [options]
                  arch-analyzer analyze --model <model.json> [options]
                  arch-analyzer audit -s <source-root> [options]
                  arch-analyzer dump-model -s <source-root> --lang <id> -o <model.json>
                  arch-analyzer frontends

                Options:
                  -s, --source <dir>    source root to analyze (required)
                  -o, --output <file>   write the JSON report here
                      --html <file>   write the HTML report here
                      --deps-html <file>  write the dependency map as a page of its own
                      --deps-level <x>  the level of the dependency map: "package", "type",
                                       "service" or "container"
                      --city <file>   write the city of the system as a page of its own
                      --city-level <x>  the level of the city: "package" or "type"
                      --city-height <measure>  the measure that is the height of a building (LOC by default)
                      --city-width <measure>   the measure that is the width of a building (members by default)
                      --city-color <measure>   the measure that is the colour of a building (defects by default)
                      --city-order <measure>   the measure that orders the buildings of a district (LOC by default)
                      --inheritance <file>  write the inheritance of the system as a page of its own
                      --mse <file>   write the model in the MSE format of the FAMIX metamodel,
                                       the format inFamix writes and the polymetric views read
                      --query <text>    ask a question about the analysis and print the answer
                      --query-output <file>  write the answer of the question as JSON
                      --impact <range>  the reach of a change: the range of commits to read
                      --rules <file>    load detection strategies from this YAML file
                      --baseline <x>    thresholds: "academic", "adaptive", or the path of a baseline YAML file
                      --quality-model <file>  the YAML file that maps the design properties onto the
                                       quality attributes and weighs them
                      --snapshot <file>    the snapshot of an earlier run to compare with
                      --save-snapshot <file>  write the snapshot of this run (the historical baseline)
                      --only-new          report only the findings that are new since the snapshot
                                       (needs --snapshot; with --fail-on it is the gate the
                                       mechanism analysis recommends)
                      --lang <ids>      force the frontends of the run: one id (e.g. java, cxx) or
                                       several, separated by commas (e.g. java,typescript); the models of
                                       the languages are merged into one model
                      --model <file>    analyze a model that a frontend of another language wrote
                      --exclude <path>  skip this path fragment (repeatable)
                      --fail-on-high    exit with code 1 if a HIGH or CRITICAL flaw is found
                      --fail-on <sev>   exit with code 1 if a flaw of this severity or worse is found
                        (HIGH, CRITICAL, MEDIUM, LOW, ANY; HIGH is --fail-on-high)
                      --max-findings <n>  exit with code 1 if more than n findings are produced
                          (0 fails on every finding)
                      --architecture-only  run only the architecture layer, no design flaws
                      --probe <n>       entities per measure to look at when measuring what a measure
                                       depends on (0 skips it)
                """);
    }
}
