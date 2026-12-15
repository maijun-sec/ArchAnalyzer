package diverge

// Target is what five clients ask for different things.
//
// nom = 8 and client_classes = 5. The criterion of the rule is nom >= 8 and
// client_classes >= 5.
type Target struct {
}

// Member1 returns 1.
func (t *Target) Member1() int {
	return 1
}

// Member2 returns 2.
func (t *Target) Member2() int {
	return 2
}

// Member3 returns 3.
func (t *Target) Member3() int {
	return 3
}

// Member4 returns 4.
func (t *Target) Member4() int {
	return 4
}

// Member5 returns 5.
func (t *Target) Member5() int {
	return 5
}

// Member6 returns 6.
func (t *Target) Member6() int {
	return 6
}

// Member7 returns 7.
func (t *Target) Member7() int {
	return 7
}

// Member8 returns 8.
func (t *Target) Member8() int {
	return 8
}
