package right

import "example.com/project/left"

// Right is the other half of the cycle.
//
// The two packages call each other, which is what a cycle of the package
// graph is made of.
type Right struct {
	counter int
}

// Use calls the other half.
func (r *Right) Use(left *left.Left) int {
	r.counter = r.counter + 1
	return left.Value(r.counter)
}

// Value returns the value of the right half.
func (r *Right) Value(argument int) int {
	result := argument
	result = result + r.counter
	return result
}
