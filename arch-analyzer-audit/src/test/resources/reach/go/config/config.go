package config

// Budget is the global variable of the program: the other package reads it.
var Budget = 10

// Settings are the settings of the program: the other package reads its state.
type Settings struct {
	// Rate is the rate that the other package reads.
	Rate int
}
