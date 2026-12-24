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

package io.github.maijunsec.archanalyzer.core.inheritance;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The geometry of the inheritance map.
 *
 * <p>The drawing is computed on the server, so the page is the same in
 * every browser. The tests pin down the rules of the layout: the rows of
 * the drawing are the depths of the inheritance tree, the types of a row
 * never overlap, and the edges are drawn between the places that the
 * drawing holds.
 */
class InheritanceLayoutTest {

    @Test
    @DisplayName("the rows of the drawing are the depths of the types")
    void theRowsOfTheDrawingAreTheDepthsOfTheTypes() {
        InheritanceLayout.Drawing drawing = draw();

        assertEquals(5, drawing.nodes().size(), "the map holds five types");
        assertEquals(2, drawing.layers(), "the drawing has two rows");
        assertEquals(box(drawing, "Shape").y(), box(drawing, "Drawable").y(),
                "the shape and the drawable have a depth of one and stand in one row");
        assertTrue(box(drawing, "Circle").y() > box(drawing, "Shape").y(),
                "the circle stands under the shape");
        assertEquals(box(drawing, "Circle").y(), box(drawing, "Square").y(),
                "the circle and the square have the same depth and stand in one row");
        assertEquals(box(drawing, "Circle").y(), box(drawing, "Printable").y(),
                "the printable has the same depth as the circle");
    }

    @Test
    @DisplayName("the types of a row never overlap")
    void theTypesOfARowNeverOverlap() {
        InheritanceLayout.Drawing drawing = draw();

        List<InheritanceLayout.NodeBox> row = new ArrayList<>();
        for (InheritanceLayout.NodeBox node : drawing.nodes()) {
            if (node.depth() == 2) {
                row.add(node);
            }
        }
        assertEquals(3, row.size(), "three types stand in the second row");
        row.sort(Comparator.comparingDouble(InheritanceLayout.NodeBox::x));
        for (int i = 1; i < row.size(); i++) {
            InheritanceLayout.NodeBox left = row.get(i - 1);
            InheritanceLayout.NodeBox right = row.get(i);
            assertTrue(left.x() + left.width() <= right.x(),
                    "the types " + left.name() + " and " + right.name()
                            + " stand next to each other and do not overlap");
        }
    }

    @Test
    @DisplayName("the edges are drawn between the places of the types")
    void theEdgesAreDrawnBetweenThePlacesOfTheTypes() {
        InheritanceLayout.Drawing drawing = draw();

        InheritanceLayout.EdgeLine edge = edge(drawing, "com.example.core.Shape",
                "com.example.core.Circle");
        InheritanceLayout.NodeBox shape = box(drawing, "Shape");
        InheritanceLayout.NodeBox circle = box(drawing, "Circle");
        assertEquals(shape.x() + shape.width() / 2, edge.x1(),
                "the edge starts at the middle of the bottom of the shape");
        assertEquals(shape.y() + shape.height(), edge.y1(),
                "the edge starts at the bottom of the shape");
        assertEquals(circle.x() + circle.width() / 2, edge.x2(),
                "the edge ends at the middle of the top of the circle");
        assertEquals(circle.y(), edge.y2(), "the edge ends at the top of the circle");
    }

    @Test
    @DisplayName("the promise is an edge of its own kind")
    void thePromiseIsAnEdgeOfItsOwnKind() {
        InheritanceLayout.Drawing drawing = draw();

        InheritanceLayout.EdgeLine edge = edge(drawing, "com.example.core.Drawable",
                "com.example.core.Circle");
        assertEquals(InheritanceMap.EdgeKind.IMPLEMENTS, edge.kind(),
                "the circle keeps the promise of the drawable");
        assertEquals(5, drawing.edges().size(), "the map holds five edges");
    }

    @Test
    @DisplayName("the drawing of nothing is empty")
    void theDrawingOfNothingIsEmpty() {
        InheritanceLayout.Drawing drawing = InheritanceLayout.draw(InheritanceMap.empty());

        assertTrue(drawing.nodes().isEmpty(), "there is no type");
        assertTrue(drawing.edges().isEmpty(), "there is no edge");
        assertEquals(0, drawing.width(), "the drawing has no width");
        assertEquals(0, drawing.layers(), "the drawing has no row");
    }

    /** The drawing of the fixture. */
    private static InheritanceLayout.Drawing draw() {
        return InheritanceLayout.draw(InheritanceMap.of(InheritanceFixture.clean()));
    }

    /** The box of a type of the fixture. */
    private static InheritanceLayout.NodeBox box(InheritanceLayout.Drawing drawing,
                                                 String name) {
        for (InheritanceLayout.NodeBox node : drawing.nodes()) {
            if (node.name().equals(name)) {
                return node;
            }
        }
        throw new AssertionError("no box for " + name);
    }

    /** The edge between two types of the fixture. */
    private static InheritanceLayout.EdgeLine edge(InheritanceLayout.Drawing drawing,
                                                   String from,
                                                   String to) {
        for (InheritanceLayout.EdgeLine edge : drawing.edges()) {
            if (edge.from().equals(from) && edge.to().equals(to)) {
                return edge;
            }
        }
        throw new AssertionError("no edge from " + from + " to " + to);
    }
}
