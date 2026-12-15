package core

// Total is the counter of the module.
var Total int

// Base is the base of the hierarchy.
type Base struct {
	seed int
}

// Value reads the state of the base.
func (b *Base) Value() int {
	return b.seed
}

// Middle is the middle of the hierarchy: it embeds the base.
type Middle struct {
	Base
}

// Twice doubles the value of the base.
func (m *Middle) Twice() int {
	return m.Value() * 2
}

// Leaf is the leaf of the hierarchy: it embeds the middle.
type Leaf struct {
	Middle
}

// Quad quadruples the value of the base.
func (l *Leaf) Quad() int {
	return l.Twice() * 2
}

// Contract is a contract.
type Contract interface {
	Contract() int
}

// ContractImpl keeps the contract.
type ContractImpl struct{}

// Contract keeps the contract.
func (c *ContractImpl) Contract() int {
	return 7
}

// Color is an enumeration.
type Color int

const (
	// Red is the first colour.
	Red Color = iota
	// Green is the second colour.
	Green
	// Blue is the third colour.
	Blue
)

// Counter counts.
type Counter struct{}

// Bump counts one more.
func (c *Counter) Bump() int {
	Total = Total + 1
	return Total
}

// Recur recurses.
type Recur struct{}

// Fact is the factorial: the member calls itself.
func (r *Recur) Fact(n int) int {
	if n <= 1 {
		return 1
	}
	return n * r.Fact(n-1)
}

// Twin holds two members with the same body.
type Twin struct{}

// One is the first one.
func (t *Twin) One() int {
	a := 1
	b := 2
	c := 3
	d := 4
	e := 5
	return a + b + c + d + e
}

// Two is the second one: the same body as the first one.
func (t *Twin) Two() int {
	a := 1
	b := 2
	c := 3
	d := 4
	e := 5
	return a + b + c + d + e
}