package dup

// Other writes the block of the copier of the other file.
//
// The block of five lines is written here as well, so the code of the two
// types is a copy and paste.
type Other struct {
	seed int
}

// Third writes the block once.
func (o *Other) Third(start int) int {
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
