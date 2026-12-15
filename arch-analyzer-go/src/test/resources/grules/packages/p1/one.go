package p1

// One is a concrete type that the unstable package depends on.
type One struct {
}

// One returns one.
func (o *One) One() int {
	return 1
}
