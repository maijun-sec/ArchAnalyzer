package data

// Carrier holds data and nothing else.
//
// Three attributes and one ordinary member: noa = 3, nom = 1 and
// nom_nonacc = 1. The criterion of the rule is noa >= 3 and
// nom_nonacc <= 2 and wmc_sub <= 3.
type Carrier struct {
	First  int
	Second int
	Third  int
}

// Describe says how many things the carrier holds.
func (c *Carrier) Describe() int {
	return 3
}
