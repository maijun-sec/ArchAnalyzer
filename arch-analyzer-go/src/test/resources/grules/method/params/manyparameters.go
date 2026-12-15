package params

// ManyParameters holds a method with six parameters.
//
// nparam = 6, and the criterion of the rule is nparam > 4.
type ManyParameters struct {
}

// Combine adds up the six parameters.
func (m *ManyParameters) Combine(one int, two int, three int,
	four int, five int, six int) int {
	return one + two + three + four + five + six
}
