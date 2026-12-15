package core

// Holder is the type with the accessor: it reads its own state and nothing else.
type Holder struct {
	// Value is the state of the type.
	Value int
}

// GetValue reads the state of the type: it is an accessor.
func (h *Holder) GetValue() int {
	return h.Value
}

// Helper is the type that holds the data that the other package reads.
type Helper struct {
	// One is the first attribute that the readers read.
	One int

	// Two is the second attribute that the readers read.
	Two int

	// Three is the third attribute that the readers read.
	Three int
}

// Counter is the second type of the pair of parameters that travel together.
type Counter struct {
	// Count is the state of the counter.
	Count int
}

// Sketch is the type that is abstract in the language that has abstract classes.
type Sketch struct {
	// Mark is the state of the sketch.
	Mark int
}

// Alias is the type that is an alias in the language that has type aliases.
type Alias struct {
	// Value is the state of the alias.
	Value int
}
