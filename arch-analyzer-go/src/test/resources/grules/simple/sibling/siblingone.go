package sibling

// SiblingOne writes the same ten lines as its sibling.
//
// The two types embed the same interface, so they are its children and
// their siblings: the duplication between them is the one of the siblings.
type SiblingOne struct {
	Base
	base int
}

// Compute writes the block of ten lines.
func (s *SiblingOne) Compute(start int) int {
	one := start + 1
	two := one + 1
	three := two + 1
	four := three + 1
	five := four + 1
	six := five + 1
	seven := six + 1
	eight := seven + 1
	nine := eight + 1
	return nine
}
