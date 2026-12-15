package left

import "example.com/project/right"

// Left is one half of a cycle.
//
// This package depends on the other one and the other one depends on
// this one, so the package graph holds a cycle of two packages.
type Left struct {
	counter int
}

// Use calls the other half.
func (l *Left) Use(right *right.Right) int {
	l.counter = l.counter + 1
	return right.Value(l.counter)
}

// Value returns the value of the left half.
func (l *Left) Value(argument int) int {
	return argument + l.counter
}
