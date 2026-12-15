package middleman

// Forwarder only forwards.
//
// Both members call exactly one method of another type and touch no data:
// delegations = 2 and nom = 2. The criterion of the rule is nom >= 2 and
// delegations >= nom - 1.
type Forwarder struct {
}

// First forwards to the target.
func (f *Forwarder) First(target *Target) int {
	return target.One()
}

// Second forwards to the target.
func (f *Forwarder) Second(target *Target) int {
	return target.Two()
}

// Target is what the forwarder forwards to.
type Target struct {
}

// One returns one.
func (t *Target) One() int {
	return 1
}

// Two returns two.
func (t *Target) Two() int {
	return 2
}
