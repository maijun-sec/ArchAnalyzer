package clean

import "fmt"

// Point is a point of the plane.
type Point struct {
	X int
	Y int
}

// Distance returns the distance between two points.
func Distance(a Point, b Point) float64 {
	dx := a.X - b.X
	dy := a.Y - b.Y
	return float64(dx*dx + dy*dy)
}

// Shape is a shape that can be measured.
type Shape interface {
	Area() float64
}

// Rectangle is a rectangle.
type Rectangle struct {
	Width  float64
	Height float64
}

// Area returns the area of the rectangle.
func (r Rectangle) Area() float64 {
	return r.Width * r.Height
}

// Square is a square.
type Square struct {
	Side float64
}

// Area returns the area of the square.
func (s Square) Area() float64 {
	return s.Side * s.Side
}

// Perimeter returns the perimeter of the rectangle.
func (r Rectangle) Perimeter() float64 {
	return 2 * (r.Width + r.Height)
}

// Describe writes a line about a shape.
func Describe(s Shape) string {
	return fmt.Sprintf("area %.2f", s.Area())
}

// Sum adds the areas of the shapes.
func Sum(shapes []Shape) float64 {
	total := 0.0
	for _, s := range shapes {
		total = total + s.Area()
	}
	return total
}

// Measurer measures the shapes of a drawing.
type Measurer struct {
	unit string
}

// Total measures a list of shapes.
func (m Measurer) Total(shapes []Shape) float64 {
	total := 0.0
	for _, s := range shapes {
		total = total + s.Area()
	}
	return total
}

// Unit returns the unit the measurer works in.
func (m Measurer) Unit() string {
	return m.unit
}
