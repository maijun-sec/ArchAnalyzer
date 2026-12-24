/**
 * The audit of the measures.
 *
 * <p>The module holds no product. It holds the program that is written in all eight
 * languages and the test that compares the value of every measure of the registry in
 * all eight of them, cell by cell: 202 cells and 1616 numbers.
 *
 * <p>The test has four cases. It compares the table with what the eight frontends
 * produce, it checks that every measure of the registry is in the table, it pins the
 * number of the cells that differ from Java per language, and it computes every
 * measure of every entity in every language, so that none of them throws or returns
 * a value that is not a number.
 *
 * <p>The document of the audit is {@code docs/en/metric-audit.md}, and the findings it
 * produced are written down in the gap list.
 */
package io.github.maijunsec.archanalyzer.audit;