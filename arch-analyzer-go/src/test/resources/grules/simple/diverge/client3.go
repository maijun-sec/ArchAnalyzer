package diverge

// Client3 asks the diverging type for one thing.
type Client3 struct {
}

// Ask asks for one thing.
func (c *Client3) Ask(target *Target) int {
	return target.Member3()
}
