package core

import "example.com/project/config"

// Base is the base of the hierarchy: it holds the state that the middle reads.
type Base struct {
	// Total is the state of the base.
	Total int
}

// Value reads the state of the base.
func (b *Base) Value(amount int) int {
	return b.Total + amount
}

// Middle is the middle: it reads the state of its ancestor.
type Middle struct {
	Base
}

// Use reads the state of the ancestor.
func (m *Middle) Use(amount int) int {
	return m.Total + amount
}

// Same is what the two twins do. Go has no class inheritance, so the promise
// is what makes the twins siblings.
type Same interface {
	Same(amount int) int
}

// TwinOne is the first of the two twins: they write the same lines.
type TwinOne struct {
	Base
}

// Same is the body that the other twin writes as well.
func (t *TwinOne) Same(amount int) int {
	left := amount + 1
	right := amount + 2
	sum := left + right
	total := sum + amount
	return total
}

// TwinTwo is the second of the two twins.
type TwinTwo struct {
	Base
}

// Same is the body that the other twin writes as well.
func (t *TwinTwo) Same(amount int) int {
	left := amount + 1
	right := amount + 2
	sum := left + right
	total := sum + amount
	return total
}

// Registry is the registry: three types read its state.
type Registry struct {
	// Count is the state that three types read.
	Count int
}

// Next hands the registry over.
func (r *Registry) Next() *Registry {
	return r
}

// Read reads the state of the registry.
func (r *Registry) Read() int {
	return r.Count
}

// ReaderOne is the first reader of the shared state.
type ReaderOne struct {
}

// Read reads the state of the registry.
func (r *ReaderOne) Read(registry *Registry, settings config.Settings) int {
	return registry.Count
}

// ReaderTwo is the second reader of the shared state.
type ReaderTwo struct {
}

// Read reads the state of the registry.
func (r *ReaderTwo) Read(registry *Registry, settings config.Settings) int {
	return registry.Count
}

// ReaderThree is the third reader of the shared state.
type ReaderThree struct {
}

// Read reads the state of the registry.
func (r *ReaderThree) Read(registry *Registry, settings config.Settings) int {
	return registry.Count
}

// Chain is the chain: a call made on the result of another call.
type Chain struct {
}

// Run is the chain of calls.
func (c *Chain) Run(registry *Registry) int {
	return registry.Next().Read()
}

// Reader is the reader of the data of the other package.
type Reader struct {
}

// Read reads the rate of the settings and the budget of the other package.
func (r *Reader) Read(settings config.Settings) int {
	return settings.Rate + config.Budget
}

// Helper is a function at the scope of the package.
func Helper(amount int) int {
	return amount + 1
}
