package clump

// SourceTwo carries the two groups, once each.
//
// The pair Name and Ratio travels together in three signatures and so does
// the pair Name and Size, so there are two groups.
type SourceTwo struct {
}

// Take takes the pair Name and Ratio.
func (s *SourceTwo) Take(name *Name, ratio *Ratio) int {
	return 0
}

// Give takes the pair Name and Size.
func (s *SourceTwo) Give(name *Name, size *Size) int {
	return 0
}
