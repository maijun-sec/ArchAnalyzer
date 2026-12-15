package shotgun

// Reader1 reads two attributes of the shared one.
type Reader1 struct {
}

// Read reads the two attributes.
func (r *Reader1) Read(shared *Shared) int {
	return shared.First + shared.Second
}
