package diverge

// Client4 asks the diverging type for one thing.
type Client4 struct {
}

// Ask asks for one thing.
func (c *Client4) Ask(target *Target) int {
	return target.Member4()
}
