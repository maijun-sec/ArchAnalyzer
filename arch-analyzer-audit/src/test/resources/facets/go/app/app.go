package app

import "example.com/project/core"

// ReaderOne is the first of the three readers: they take the same pair of parameters.
type ReaderOne struct {
}

// Read reads the state of the helper of the other package.
func (r *ReaderOne) Read(helper core.Helper, counter core.Counter) int {
	return helper.One + helper.Two + helper.Three
}

// ReaderTwo is the second of the three readers.
type ReaderTwo struct {
}

// Read reads the state of the helper of the other package.
func (r *ReaderTwo) Read(helper core.Helper, counter core.Counter) int {
	return helper.One + helper.Two + helper.Three
}

// ReaderThree is the third of the three readers.
type ReaderThree struct {
}

// Read reads the state of the helper of the other package.
func (r *ReaderThree) Read(helper core.Helper, counter core.Counter) int {
	return helper.One + helper.Two + helper.Three
}

// Caller is the caller that fills the parameters of the readers.
type Caller struct {
}

// Call calls the three readers with a helper and with a counter.
func (c *Caller) Call() int {
	helper := core.Helper{}
	counter := core.Counter{}
	one := ReaderOne{}
	two := ReaderTwo{}
	three := ReaderThree{}
	return one.Read(helper, counter) + two.Read(helper, counter) + three.Read(helper, counter)
}
