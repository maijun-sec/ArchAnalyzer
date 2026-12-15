package sibling

// SiblingTwo writes the same ten lines as its sibling.
//
// The two types are of the same length, so the line of the declaration is
// the same as well: eleven lines of each of them belong to the block.
type SiblingTwo struct {
	Base
	base int
}

// Compute writes the block of ten lines.
func (s *SiblingTwo) Compute(start int) int {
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
