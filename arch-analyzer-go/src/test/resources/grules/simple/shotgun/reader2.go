package shotgun

// Reader2 reads two attributes of the shared one.
type Reader2 struct {
}

// Read reads the two attributes.
func (r *Reader2) Read(shared *Shared) int {
	return shared.First + shared.Second
}
