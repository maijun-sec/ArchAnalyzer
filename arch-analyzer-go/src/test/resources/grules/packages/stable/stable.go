package stable

import "example.com/project/unstable"

// Stable is the stable package: it depends on the unstable one and three
// packages depend on it.
type Stable struct {
	unstable *unstable.Unstable
}

// One calls the unstable one.
func (s *Stable) One() int {
	return s.unstable.One()
}
