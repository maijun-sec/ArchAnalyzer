package iface

// Lonely is an interface that nobody uses.
//
// is_interface = 1, fanin = 0 and nom = 1. The criterion of the rule is
// is_interface == 1 and fanin == 0 and nom >= 1.
type Lonely interface {
	// Read reads something.
	Read() int
}
