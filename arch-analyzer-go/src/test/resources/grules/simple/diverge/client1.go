package diverge

// Client1 asks the diverging type for one thing.
type Client1 struct {
}

// Ask asks for one thing.
func (c *Client1) Ask(target *Target) int {
	return target.Member1()
}
