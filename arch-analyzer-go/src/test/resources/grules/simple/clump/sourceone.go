package clump

// SourceOne carries the two groups, once each.
//
// The pair Name and Ratio travels together in three signatures and so does
// the pair Name and Size, so there are two groups.
type SourceOne struct {
}

// Take takes the pair Name and Ratio.
func (s *SourceOne) Take(name *Name, ratio *Ratio) int {
	return 0
}

// Give takes the pair Name and Size.
func (s *SourceOne) Give(name *Name, size *Size) int {
	return 0
}
