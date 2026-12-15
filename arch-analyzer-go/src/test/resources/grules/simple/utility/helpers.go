package utility

// Helpers holds only helpers.
//
// Three members and no attribute: nom = 3 and noa = 0. The criterion of the
// rule is nom >= 3 and noa == 0.
type Helpers struct {
}

// One returns one.
func (h *Helpers) One() int {
	return 1
}

// Two returns two.
func (h *Helpers) Two() int {
	return 2
}

// Three returns three.
func (h *Helpers) Three() int {
	return 3
}
