package client1

import "example.com/project/stable"

// Client1 is a package that depends on the stable one.
type Client1 struct {
}

// Use calls the stable one.
func (c *Client1) Use(stable *stable.Stable) int {
	return stable.One()
}
