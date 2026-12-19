package config

// Budget is the global variable of the program: the other package reads it.
var Budget = 10

// Settings are the settings of the program: the other package reads its state.
type Settings struct {
	// Rate is the rate that the other package reads.
	Rate int
}

// TwinThree is the third twin: the two packages write the same lines.
type TwinThree struct {
	Total int
}

// Same is the body that the other twin writes as well.
func (t *TwinThree) Same(amount int) int {
	left := amount + 1
	right := amount + 2
	sum := left + right
	total := sum + amount
	return total
}
