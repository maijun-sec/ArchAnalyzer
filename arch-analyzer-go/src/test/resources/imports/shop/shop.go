package shop

import "example.com/project/config"

// Order is one order of the shop.
type Order struct {
	Total float64
}

// Check tells whether the order fits into the limit of the project.
func (o *Order) Check() bool {
	return o.Total <= config.Limit
}
