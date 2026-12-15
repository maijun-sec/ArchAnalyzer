package tradition

// Parent is the interface whose behaviour the child takes over.
type Parent interface {
	// Work does the work.
	Work()
}

// Child takes the behaviour of the parent over and adds none of its own.
//
// It holds one inherited member and no new one: noi = 1 and nnew = 0. The
// criterion of the rule is is_interface == 1 and noi >= 1 and nnew == 0.
type Child interface {
	Parent
}
