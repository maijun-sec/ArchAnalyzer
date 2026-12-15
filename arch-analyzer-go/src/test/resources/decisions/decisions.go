// The constructs that are decision points.
//
// Go has no ternary expression and no try block, so the sample holds the
// branch, the switch and the select instead.
package decisions

// Guarded takes the branch and the short circuit.
func Guarded(value int, other int) int {
	if value > 0 && other > 0 {
		return value
	}
	return other
}

// Counted takes the two cases of the switch and the default.
func Counted(value int) int {
	switch value {
	case 1:
		return 10
	case 2:
		return 20
	default:
		return 0
	}
}

// Selected takes the two clauses of the select.
func Selected(first chan int, second chan int) int {
	select {
	case value := <-first:
		return value
	case value := <-second:
		return value
	}
}
