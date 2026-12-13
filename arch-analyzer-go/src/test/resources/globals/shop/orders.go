package shop

import "example.com/config"

// Budget is the money the shop has.
var Budget = 100.0

// Order is one order of the shop.
type Order struct {
	Total float64
}

// Check tells whether the order fits into the limit of the project.
func (o *Order) Check() bool {
	return o.Total <= config.Limit
}

// WithLimit is a body whose own local hides the variable of the project.
func (o *Order) WithLimit() float64 {
	Limit := o.Total
	return Limit
}

// Wallet is the money the shop has spent.
type Wallet struct {
	Spent float64
}

// Remaining tells the money that is left of the budget of the shop.
func (w *Wallet) Remaining() float64 {
	return Budget - w.Spent
}

// Spent is a body whose own parameter hides the variable of the shop.
func (w *Wallet) Spent(Budget float64) float64 {
	return Budget + w.Spent
}

// Total is the budget of the shop.
func Total() float64 {
	return Budget
}
