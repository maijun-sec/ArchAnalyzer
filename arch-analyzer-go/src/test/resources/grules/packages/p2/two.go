package p2

// Two is a concrete type that the unstable package depends on.
type Two struct {
}

// Two returns two.
func (t *Two) Two() int {
	return 2
}
