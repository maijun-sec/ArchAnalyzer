package diverge

// Client5 asks the diverging type for one thing.
type Client5 struct {
}

// Ask asks for one thing.
func (c *Client5) Ask(target *Target) int {
	return target.Member5()
}
