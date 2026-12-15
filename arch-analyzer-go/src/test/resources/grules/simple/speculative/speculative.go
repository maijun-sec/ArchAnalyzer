package speculative

// Speculative has members that nobody calls.
//
// nom = 8 and unused_members = 8. The criterion of the rule is nom >= 8 and
// unused_members >= 5.
type Speculative struct {
}

// Member1 returns 1.
func (s *Speculative) Member1() int {
	return 1
}

// Member2 returns 2.
func (s *Speculative) Member2() int {
	return 2
}

// Member3 returns 3.
func (s *Speculative) Member3() int {
	return 3
}

// Member4 returns 4.
func (s *Speculative) Member4() int {
	return 4
}

// Member5 returns 5.
func (s *Speculative) Member5() int {
	return 5
}

// Member6 returns 6.
func (s *Speculative) Member6() int {
	return 6
}

// Member7 returns 7.
func (s *Speculative) Member7() int {
	return 7
}

// Member8 returns 8.
func (s *Speculative) Member8() int {
	return 8
}
