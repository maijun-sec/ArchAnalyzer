package diverge

// Client2 asks the diverging type for one thing.
type Client2 struct {
}

// Ask asks for one thing.
func (c *Client2) Ask(target *Target) int {
	return target.Member2()
}
