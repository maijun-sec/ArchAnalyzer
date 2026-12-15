package client3

import "example.com/project/stable"

// Client3 is a package that depends on the stable one.
type Client3 struct {
}

// Use calls the stable one.
func (c *Client3) Use(stable *stable.Stable) int {
	return stable.One()
}
