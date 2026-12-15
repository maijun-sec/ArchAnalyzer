package embed

// Level1 is the root of the chain of the embeddings.
type Level1 struct {
	// A is the first attribute.
	A int
}

// Level2 embeds the type below it.
//
// The embedding of a type is an attribute of it and not an edge, so the
// depth of the hierarchy stays one however long the chain is.
type Level2 struct {
	Level1
	// B is the second attribute.
	B int
}

// Level3 embeds the type below it.
type Level3 struct {
	Level2
	// C is the third attribute.
	C int
}
