package clump

// Carrier carries both groups in one signature.
//
// It carries the pair Name and Ratio whole and the pair Name and Size whole,
// so clump_params = 2. The criterion of the rule is clump_params >= 2.
type Carrier struct {
}

// Carry takes the three types at once.
func (c *Carrier) Carry(name *Name, ratio *Ratio, size *Size) int {
	return 0
}
