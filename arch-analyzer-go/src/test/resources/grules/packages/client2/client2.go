package client2

import "example.com/project/stable"

// Client2 is a package that depends on the stable one.
type Client2 struct {
}

// Use calls the stable one.
func (c *Client2) Use(stable *stable.Stable) int {
	return stable.One()
}
