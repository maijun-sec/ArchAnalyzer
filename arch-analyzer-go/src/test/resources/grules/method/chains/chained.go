package chains

// Leaf is the type the chain of calls walks over.
type Leaf struct {
	value int
}

// Next returns the leaf itself.
func (l *Leaf) Next() *Leaf {
	return l
}

// Value returns the value of the leaf.
func (l *Leaf) Value() int {
	return l.value
}

// Chained walks a chain of six calls.
//
// The reading of the attribute is not a link of the chain: the chain is
// built of the calls alone, so chain_length = 6, and the criterion of the
// rule is chain_length >= 5.
type Chained struct {
	leaf *Leaf
}

// Length walks the chain.
func (c *Chained) Length() int {
	return c.leaf.Next().Next().Next().Next().Next().Value()
}
