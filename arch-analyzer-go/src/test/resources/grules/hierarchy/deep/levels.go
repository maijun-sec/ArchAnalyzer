package deep

// Level0 is the root of the chain of the interfaces.
type Level0 interface {
	// Zero does nothing.
	Zero()
}

// Level1 embeds the interface below it.
type Level1 interface {
	Level0
	// One does nothing.
	One()
}

// Level2 embeds the interface below it.
//
// The depth of a type is the number of the interfaces it embeds on the way
// to the root, so the depth is three and the criterion of the distorted
// hierarchy is dit > 2.
type Level2 interface {
	Level1
	// Two does nothing.
	Two()
}

// Level3 embeds the interface below it: its depth is four.
type Level3 interface {
	Level2
	// Three does nothing.
	Three()
}

// Holder embeds the deepest interface of the chain.
type Holder struct {
	Level3
}
