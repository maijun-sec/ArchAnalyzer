package unstable

import (
	"example.com/project/p1"
	"example.com/project/p2"
)

// Unstable is the unstable package: it depends on two packages and one
// package depends on it.
type Unstable struct {
}

// One calls the first one.
func (u *Unstable) One() int {
	return (&p1.One{}).One()
}

// Two calls the second one.
func (u *Unstable) Two() int {
	return (&p2.Two{}).Two()
}
