package intensive

// First is one of the three types whose operations the method of the other file calls.
type First struct {
}

// One is the first operation.
func (f *First) One() int {
	return 1
}

// Two is the second operation.
func (f *First) Two() int {
	return 2
}

// Three is the third operation.
func (f *First) Three() int {
	return 3
}

// Four is the fourth operation.
func (f *First) Four() int {
	return 4
}

// Second is one of the three types whose operations the method of the other file calls.
type Second struct {
}

// One is the first operation.
func (s *Second) One() int {
	return 1
}

// Two is the second operation.
func (s *Second) Two() int {
	return 2
}

// Three is the third operation.
func (s *Second) Three() int {
	return 3
}

// Four is the fourth operation.
func (s *Second) Four() int {
	return 4
}

// Third is one of the three types whose operations the method of the other file calls.
type Third struct {
}

// One is the first operation.
func (t *Third) One() int {
	return 1
}

// Two is the second operation.
func (t *Third) Two() int {
	return 2
}

// Three is the third operation.
func (t *Third) Three() int {
	return 3
}

// Four is the fourth operation.
func (t *Third) Four() int {
	return 4
}

// Sparse is a type with three operations only.
type Sparse struct {
}

// One is the first operation.
func (s *Sparse) One() int {
	return 1
}

// Two is the second operation.
func (s *Sparse) Two() int {
	return 2
}

// Three is the third operation.
func (s *Sparse) Three() int {
	return 3
}
