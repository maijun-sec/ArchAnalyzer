package shotgun

// Reader3 reads two attributes of the shared one.
type Reader3 struct {
}

// Read reads the two attributes.
func (r *Reader3) Read(shared *Shared) int {
	return shared.First + shared.Second
}
