package dup

// Copier writes the same block of five lines twice.
//
// The block is written in one member of this type and in one member of
// another type of the same package, so the duplication crosses the types
// and the criterion of the rule is dup_lines >= 10.
type Copier struct {
	seed int
}

// First writes the block once.
func (c *Copier) First(start int) int {
	one := start + 1
	two := one + 1
	three := two + 1
	four := three + 1
	five := four + 1
	six := five + 1
	seven := six + 1
	eight := seven + 1
	return eight
}

// Second writes the same block again.
func (c *Copier) Second(start int) int {
	one := start + 1
	two := one + 1
	three := two + 1
	four := three + 1
	five := four + 1
	six := five + 1
	seven := six + 1
	eight := seven + 1
	return eight
}
