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

package io.archanalyzer.core.report;

import io.archanalyzer.core.accuracy.AccuracyAudit;
import io.archanalyzer.core.model.ReferenceKind;
import io.archanalyzer.core.model.UnresolvedReference;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Writes the accuracy audit as a single self-contained HTML page.
 *
 * <p>The page answers three questions without any other tool:
 * <em>how far did the symbol resolution go</em>, <em>where did it not go</em>
 * and <em>which measures rest on what</em>. The tables can be filtered in the
 * browser, so that the one measure or the one file that matters is found
 * without a search through the file.
 */
public final class AccuracyHtmlWriter {

    private static final DateTimeFormatter STAMP =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss", Locale.ROOT);

    /** Writes the audit to a file. */
    public void write(AccuracyAudit audit, Path target) throws IOException {
        if (target.getParent() != null) {
            Files.createDirectories(target.getParent());
        }
        Files.writeString(target, toHtml(audit), StandardCharsets.UTF_8);
    }

    /** Renders the audit as an HTML page. */
    public String toHtml(AccuracyAudit audit) {
        StringBuilder html = new StringBuilder(1 << 15);
        html.append("<!DOCTYPE html>\n<html lang=\"zh-CN\">\n<head>\n");
        html.append("<meta charset=\"utf-8\">\n");
        html.append("<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">\n");
        html.append("<title>arch-analyzer 准确性核查 / Accuracy Audit · ")
                .append(escape(audit.model().name())).append("</title>\n");
        html.append("<style>").append(style()).append("</style>\n</head>\n<body>\n");

        header(html, audit);
        verdict(html, audit);
        resolution(html, audit);
        unresolved(html, audit);
        metrics(html, audit);

        html.append("<footer class=\"foot\">arch-analyzer 准确性核查 · 生成于 / Generated at ")
                .append(LocalDateTime.now().format(STAMP)).append("</footer>\n");
        html.append("</body>\n</html>\n");
        return html.toString();
    }

    // ---- sections -----------------------------------------------------------

    private void header(StringBuilder html, AccuracyAudit audit) {
        html.append("<header class=\"head\">\n<h1>arch-analyzer 准确性核查 / Accuracy Audit</h1>\n");
        html.append("<p class=\"sub\">系统 / System <code>").append(escape(audit.model().name()))
                .append("</code>");
        if (audit.model().language() != null) {
            html.append(" · 语言 / Language <code>").append(escape(audit.model().language()))
                    .append("</code>");
        }
        html.append("</p>\n");
        html.append("<nav class=\"toc\">");
        link(html, "verdict", "结论 / Verdict");
        link(html, "resolution", "解析准确性 / Resolution");
        link(html, "unresolved", "未解析引用 / Unresolved");
        link(html, "metrics", "指标可计算性 / Measures");
        html.append("</nav>\n</header>\n");
    }

    private void link(StringBuilder html, String id, String label) {
        html.append("<a href=\"#").append(id).append("\">").append(label).append("</a>");
    }

    private void verdict(StringBuilder html, AccuracyAudit audit) {
        String state = audit.verdict().state();
        html.append("<section id=\"verdict\">\n<h2>结论 / Verdict</h2>\n");
        html.append("<div class=\"banner ").append(state.toLowerCase(Locale.ROOT)).append("\">")
                .append("<strong>").append(escape(state)).append("</strong>")
                .append("<span>").append(escape(verdictText(state))).append("</span></div>\n");
        if (!audit.verdict().findings().isEmpty()) {
            html.append("<ul class=\"findings\">\n");
            for (String finding : audit.verdict().findings()) {
                html.append("<li>").append(escape(finding)).append("</li>\n");
            }
            html.append("</ul>\n");
        }
        html.append("</section>\n");
    }

    /** What the state of the verdict says, in one line. */
    private String verdictText(String state) {
        return switch (state) {
            case "COMPLETE" -> "每一类引用都解析成功，模型的结论建立在完整的引用之上。 / "
                    + "Every kind of reference was resolved; the conclusions rest on a complete set.";
            case "INCOMPLETE" -> "有引用没有解析出来，或者有度量依赖的引用类别前端根本没统计，"
                    + "依赖它的度量要打折看。 / Some references were not resolved, or a kind of reference "
                    + "that the measures rest on was never counted; the measures that rest on them are to "
                    + "be taken with care.";
            default -> "前端没有找过任何引用，模型的完整度无从判断。 / "
                    + "The frontend looked for no reference at all; the completeness of the model is unknown.";
        };
    }

    private void resolution(StringBuilder html, AccuracyAudit audit) {
        html.append("<section id=\"resolution\">\n<h2>解析准确性 / Resolution</h2>\n");
        html.append("<p class=\"note\">四类引用的解析方式不同，失败的方式也不同，"
                + "混在一起的比例说明不了问题。 / The four kinds of reference are resolved in different ways "
                + "and fail in different ways; a figure that mixes them says nothing.</p>\n");
        html.append("<table id=\"resolution-table\">\n<thead><tr>"
                + "<th>类别 / Kind</th><th>总数 / Total</th><th>已解析 / Resolved</th>"
                + "<th>未解析 / Unresolved</th><th>解析率 / Ratio</th></tr></thead>\n<tbody>\n");
        for (AccuracyAudit.ReferenceAccuracy accuracy : audit.referenceAccuracy()) {
            html.append("<tr><td>").append(escape(accuracy.kind().label()))
                    .append("</td><td class=\"n\">").append(accuracy.total())
                    .append("</td><td class=\"n\">").append(accuracy.resolved())
                    .append("</td><td class=\"n\">").append(accuracy.unresolved())
                    .append("</td><td class=\"n\">").append(pct(accuracy.ratio()))
                    .append("</td></tr>\n");
        }
        html.append("</tbody>\n</table>\n");
        List<String> unmeasured = unmeasuredKinds(audit);
        if (!unmeasured.isEmpty()) {
            html.append("<p class=\"warn\">有度量依赖的引用类别，前端根本没有统计，"
                    + "解析情况无从判断：").append(escape(String.join("、", unmeasured)))
                    .append("。 / The kinds of reference that the measures rest on and that the "
                            + "frontend never counted, so that nothing is known about their "
                            + "resolution: ").append(escape(String.join(", ", unmeasured)))
                    .append(".</p>\n");
        }
        html.append("</section>\n");
    }

    /** The kinds of reference the measures rest on that were never counted. */
    private List<String> unmeasuredKinds(AccuracyAudit audit) {
        List<String> labels = new ArrayList<>();
        for (AccuracyAudit.MetricAccuracy accuracy : audit.metricAccuracy()) {
            for (ReferenceKind kind : accuracy.unmeasuredDependencies()) {
                if (!labels.contains(kind.label())) {
                    labels.add(kind.label());
                }
            }
        }
        return labels;
    }

    /** The kinds of reference one measure rests on that were never counted. */
    private String unmeasuredKindsOf(AccuracyAudit.MetricAccuracy accuracy) {
        StringBuilder text = new StringBuilder();
        for (ReferenceKind kind : accuracy.unmeasuredDependencies()) {
            if (text.length() > 0) {
                text.append(", ");
            }
            text.append(kind.name());
        }
        return text.toString();
    }

    private void unresolved(StringBuilder html, AccuracyAudit audit) {
        List<UnresolvedReference> samples = audit.unresolvedReferences();
        html.append("<section id=\"unresolved\">\n<h2>未解析引用 / Unresolved references</h2>\n");
        if (samples.isEmpty()) {
            html.append("<p class=\"note\">没有留下未解析的引用记录。 / "
                    + "No unresolved reference was recorded.</p>\n</section>\n");
            return;
        }
        html.append("<p class=\"note\">列出了 ").append(samples.size()).append(" 处");
        if (audit.model().unresolvedSampleOverflow() > 0) {
            html.append("（另有 ").append(audit.model().unresolvedSampleOverflow())
                    .append(" 处未列出）");
        }
        html.append("。 / ").append(samples.size()).append(" listed");
        if (audit.model().unresolvedSampleOverflow() > 0) {
            html.append(" (and ").append(audit.model().unresolvedSampleOverflow()).append(" more)");
        }
        html.append(".</p>\n");

        Map<String, Integer> byFile = audit.unresolvedByFile();
        if (byFile.size() > 1) {
            html.append("<h3>按文件 / By file</h3>\n<ul class=\"files\">\n");
            for (Map.Entry<String, Integer> entry : byFile.entrySet()) {
                html.append("<li><code>").append(escape(entry.getKey())).append("</code> — ")
                        .append(entry.getValue()).append("</li>\n");
            }
            html.append("</ul>\n");
        }

        html.append("<table id=\"unresolved-table\">\n<thead><tr>"
                + "<th>位置 / Location</th><th>类别 / Kind</th><th>名字 / Symbol</th>"
                + "<th>原因 / Reason</th></tr></thead>\n<tbody>\n");
        for (UnresolvedReference sample : samples) {
            html.append("<tr><td><code>").append(escape(sample.location()))
                    .append("</code></td><td>")
                    .append(escape(sample.kind() == null ? "" : sample.kind().label()))
                    .append("</td><td><code>").append(escape(nullToEmpty(sample.symbol())))
                    .append("</code></td><td>").append(escape(nullToEmpty(sample.reason())))
                    .append("</td></tr>\n");
        }
        html.append("</tbody>\n</table>\n</section>\n");
    }

    private void metrics(StringBuilder html, AccuracyAudit audit) {
        html.append("<section id=\"metrics\">\n<h2>指标可计算性 / Measures</h2>\n");
        html.append("<p class=\"note\">「依赖」一列不是写死的，是量出来的：把某一类引用从模型里拿掉，"
                + "值变了的度量就是依赖这一类引用的度量。 / The \"depends on\" column is measured, not "
                + "declared: a measure whose value changes when a kind of reference is taken out of the "
                + "model is a measure that reads that kind.</p>\n");
        html.append("<p class=\"filter\"><label>过滤 / Filter <input id=\"q\" "
                + "placeholder=\"id、作用域、依赖 / id, scope, dependency\"></label></p>\n");
        html.append("<table id=\"metrics-table\">\n<thead><tr>"
                + "<th>度量 / Measure</th><th>作用域 / Scope</th><th>实体 / Entities</th>"
                + "<th>可算 / Computed</th><th>覆盖率 / Coverage</th><th>零值 / Zeros</th>"
                + "<th>最小 / Min</th><th>中位 / Median</th><th>最大 / Max</th>"
                + "<th>依赖 / Depends on</th><th>未统计 / Not counted</th>"
                + "<th>说明 / Note</th></tr></thead>\n<tbody>\n");
        for (AccuracyAudit.MetricAccuracy accuracy : audit.metricAccuracy()) {
            String kinds = new StringBuilder()
                    .append(accuracy.dependsOn().stream()
                            .map(ReferenceKind::name)
                            .reduce((a, b) -> a + ", " + b)
                            .orElse(""))
                    .toString();
            html.append("<tr><td><code>").append(escape(accuracy.id()))
                    .append("</code></td><td>").append(escape(accuracy.scope()))
                    .append("</td><td class=\"n\">").append(accuracy.entities())
                    .append("</td><td class=\"n\">").append(accuracy.computed())
                    .append("</td><td class=\"n\">").append(pct(accuracy.coverage()))
                    .append("</td><td class=\"n\">").append(accuracy.zeros())
                    .append("</td><td class=\"n\">").append(number(accuracy.min()))
                    .append("</td><td class=\"n\">").append(number(accuracy.median()))
                    .append("</td><td class=\"n\">").append(number(accuracy.max()))
                    .append("</td><td>").append(escape(kinds))
                    .append("</td><td>").append(escape(unmeasuredKindsOf(accuracy)))
                    .append("</td><td class=\"note-cell\">").append(escape(accuracy.note()))
                    .append("</td></tr>\n");
        }
        html.append("</tbody>\n</table>\n");
        html.append("<script>\n");
        html.append("var q = document.getElementById('q');\n");
        html.append("q.addEventListener('input', function () {\n");
        html.append("  var text = q.value.toLowerCase();\n");
        html.append("  var rows = document.querySelectorAll('#metrics-table tbody tr');\n");
        html.append("  for (var i = 0; i < rows.length; i++) {\n");
        html.append("    var hit = rows[i].textContent.toLowerCase().indexOf(text) >= 0;\n");
        html.append("    rows[i].style.display = hit ? '' : 'none';\n");
        html.append("  }\n");
        html.append("});\n");
        html.append("</script>\n");
        html.append("</section>\n");
    }

    // ---- helpers ------------------------------------------------------------

    private static String number(double value) {
        if (Double.isNaN(value)) {
            return "-";
        }
        if (value == Math.rint(value) && Math.abs(value) < 1e15) {
            return String.valueOf((long) value);
        }
        return String.format(Locale.ROOT, "%.3f", value);
    }

    private static String pct(double ratio) {
        return String.format(Locale.ROOT, "%.1f%%", ratio * 100);
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    private static String escape(String value) {
        if (value == null) {
            return "";
        }
        return value.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;");
    }

    private static String style() {
        return """
                :root { color-scheme: light dark; }
                body { font-family: -apple-system, "Segoe UI", "Noto Sans CJK SC", sans-serif;
                       margin: 0; padding: 0 1.5rem 3rem; line-height: 1.5; }
                .head { padding: 1.5rem 0 .5rem; border-bottom: 1px solid #8884; }
                h1 { font-size: 1.5rem; margin: 0 0 .25rem; }
                h2 { font-size: 1.15rem; margin: 2rem 0 .5rem; }
                h3 { font-size: 1rem; margin: 1.25rem 0 .35rem; }
                .sub, .note { color: #8888; font-size: .875rem; margin: .25rem 0 .75rem; }
                .toc { margin-top: .5rem; display: flex; gap: 1rem; flex-wrap: wrap; }
                .toc a { color: #4a7bd0; text-decoration: none; font-size: .875rem; }
                table { border-collapse: collapse; width: 100%; font-size: .8125rem; }
                th, td { border-bottom: 1px solid #8883; padding: .3rem .5rem; text-align: left;
                         vertical-align: top; }
                th { position: sticky; top: 0; background: Canvas; font-weight: 600; }
                td.n { text-align: right; font-variant-numeric: tabular-nums; }
                td.note-cell { color: #8888; max-width: 28rem; }
                .warn { border-left: .25rem solid #b26a00; padding: .5rem .75rem; margin: .75rem 0;
                        background: #b26a0014; border-radius: .25rem; font-size: .875rem; }
                code { font-family: ui-monospace, Consolas, monospace; font-size: .8125rem; }
                .banner { display: flex; gap: .75rem; align-items: baseline; padding: .75rem 1rem;
                          border-radius: .5rem; border: 1px solid #8884; }
                .banner.complete { border-color: #2e7d32; }
                .banner.incomplete { border-color: #b26a00; }
                .banner.unmeasured { border-color: #b71c1c; }
                .findings { margin: .5rem 0 0 1.25rem; font-size: .875rem; }
                .files { margin: .25rem 0 .75rem 1.25rem; font-size: .8125rem; }
                .filter input { padding: .3rem .5rem; width: 22rem; max-width: 100%; }
                .foot { margin-top: 2.5rem; color: #8888; font-size: .8125rem; }
                """;
    }
}
