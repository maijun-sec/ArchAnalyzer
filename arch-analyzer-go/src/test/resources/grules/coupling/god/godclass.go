package god

import "example.com/project/capsules"

// GodClass reads the attributes of five unrelated types in every member.
//
// It reads ten attributes of five unrelated types in every one of its
// seventeen members, and it owns no attribute of its own: afd = 10 and
// tcc = 0. Every member decides three times, so the weighted count of the
// methods is sixty-eight. The criterion of the god class is
// wmc >= 47 and afd > 2 and tcc < 0.333, and the criterion of the god
// class of inFusion is woc > 65 and tcc < 0.333 and cpfd >= 3; the
// capsules live in another package, so cpfd = 5.
type GodClass struct {
}

// Member1 reads the ten attributes of the five capsules.
func (g *GodClass) Member1(first *capsules.First, second *capsules.Second,
	third *capsules.Third, fourth *capsules.Fourth, fifth *capsules.Fifth) int {
	result := first.One + first.Two + second.One + second.Two 		+ third.One + third.Two + fourth.One + fourth.Two + fifth.One + fifth.Two
	if result > 0 {
		result = result + 1
	}
	if result > 1 {
		result = result + 1
	}
	if result > 2 {
		result = result + 1
	}
	return result
}

// Member2 reads the ten attributes of the five capsules.
func (g *GodClass) Member2(first *capsules.First, second *capsules.Second,
	third *capsules.Third, fourth *capsules.Fourth, fifth *capsules.Fifth) int {
	result := first.One + first.Two + second.One + second.Two 		+ third.One + third.Two + fourth.One + fourth.Two + fifth.One + fifth.Two
	if result > 0 {
		result = result + 1
	}
	if result > 1 {
		result = result + 1
	}
	if result > 2 {
		result = result + 1
	}
	return result
}

// Member3 reads the ten attributes of the five capsules.
func (g *GodClass) Member3(first *capsules.First, second *capsules.Second,
	third *capsules.Third, fourth *capsules.Fourth, fifth *capsules.Fifth) int {
	result := first.One + first.Two + second.One + second.Two 		+ third.One + third.Two + fourth.One + fourth.Two + fifth.One + fifth.Two
	if result > 0 {
		result = result + 1
	}
	if result > 1 {
		result = result + 1
	}
	if result > 2 {
		result = result + 1
	}
	return result
}

// Member4 reads the ten attributes of the five capsules.
func (g *GodClass) Member4(first *capsules.First, second *capsules.Second,
	third *capsules.Third, fourth *capsules.Fourth, fifth *capsules.Fifth) int {
	result := first.One + first.Two + second.One + second.Two 		+ third.One + third.Two + fourth.One + fourth.Two + fifth.One + fifth.Two
	if result > 0 {
		result = result + 1
	}
	if result > 1 {
		result = result + 1
	}
	if result > 2 {
		result = result + 1
	}
	return result
}

// Member5 reads the ten attributes of the five capsules.
func (g *GodClass) Member5(first *capsules.First, second *capsules.Second,
	third *capsules.Third, fourth *capsules.Fourth, fifth *capsules.Fifth) int {
	result := first.One + first.Two + second.One + second.Two 		+ third.One + third.Two + fourth.One + fourth.Two + fifth.One + fifth.Two
	if result > 0 {
		result = result + 1
	}
	if result > 1 {
		result = result + 1
	}
	if result > 2 {
		result = result + 1
	}
	return result
}

// Member6 reads the ten attributes of the five capsules.
func (g *GodClass) Member6(first *capsules.First, second *capsules.Second,
	third *capsules.Third, fourth *capsules.Fourth, fifth *capsules.Fifth) int {
	result := first.One + first.Two + second.One + second.Two 		+ third.One + third.Two + fourth.One + fourth.Two + fifth.One + fifth.Two
	if result > 0 {
		result = result + 1
	}
	if result > 1 {
		result = result + 1
	}
	if result > 2 {
		result = result + 1
	}
	return result
}

// Member7 reads the ten attributes of the five capsules.
func (g *GodClass) Member7(first *capsules.First, second *capsules.Second,
	third *capsules.Third, fourth *capsules.Fourth, fifth *capsules.Fifth) int {
	result := first.One + first.Two + second.One + second.Two 		+ third.One + third.Two + fourth.One + fourth.Two + fifth.One + fifth.Two
	if result > 0 {
		result = result + 1
	}
	if result > 1 {
		result = result + 1
	}
	if result > 2 {
		result = result + 1
	}
	return result
}

// Member8 reads the ten attributes of the five capsules.
func (g *GodClass) Member8(first *capsules.First, second *capsules.Second,
	third *capsules.Third, fourth *capsules.Fourth, fifth *capsules.Fifth) int {
	result := first.One + first.Two + second.One + second.Two 		+ third.One + third.Two + fourth.One + fourth.Two + fifth.One + fifth.Two
	if result > 0 {
		result = result + 1
	}
	if result > 1 {
		result = result + 1
	}
	if result > 2 {
		result = result + 1
	}
	return result
}

// Member9 reads the ten attributes of the five capsules.
func (g *GodClass) Member9(first *capsules.First, second *capsules.Second,
	third *capsules.Third, fourth *capsules.Fourth, fifth *capsules.Fifth) int {
	result := first.One + first.Two + second.One + second.Two 		+ third.One + third.Two + fourth.One + fourth.Two + fifth.One + fifth.Two
	if result > 0 {
		result = result + 1
	}
	if result > 1 {
		result = result + 1
	}
	if result > 2 {
		result = result + 1
	}
	return result
}

// Member10 reads the ten attributes of the five capsules.
func (g *GodClass) Member10(first *capsules.First, second *capsules.Second,
	third *capsules.Third, fourth *capsules.Fourth, fifth *capsules.Fifth) int {
	result := first.One + first.Two + second.One + second.Two 		+ third.One + third.Two + fourth.One + fourth.Two + fifth.One + fifth.Two
	if result > 0 {
		result = result + 1
	}
	if result > 1 {
		result = result + 1
	}
	if result > 2 {
		result = result + 1
	}
	return result
}

// Member11 reads the ten attributes of the five capsules.
func (g *GodClass) Member11(first *capsules.First, second *capsules.Second,
	third *capsules.Third, fourth *capsules.Fourth, fifth *capsules.Fifth) int {
	result := first.One + first.Two + second.One + second.Two 		+ third.One + third.Two + fourth.One + fourth.Two + fifth.One + fifth.Two
	if result > 0 {
		result = result + 1
	}
	if result > 1 {
		result = result + 1
	}
	if result > 2 {
		result = result + 1
	}
	return result
}

// Member12 reads the ten attributes of the five capsules.
func (g *GodClass) Member12(first *capsules.First, second *capsules.Second,
	third *capsules.Third, fourth *capsules.Fourth, fifth *capsules.Fifth) int {
	result := first.One + first.Two + second.One + second.Two 		+ third.One + third.Two + fourth.One + fourth.Two + fifth.One + fifth.Two
	if result > 0 {
		result = result + 1
	}
	if result > 1 {
		result = result + 1
	}
	if result > 2 {
		result = result + 1
	}
	return result
}

// Member13 reads the ten attributes of the five capsules.
func (g *GodClass) Member13(first *capsules.First, second *capsules.Second,
	third *capsules.Third, fourth *capsules.Fourth, fifth *capsules.Fifth) int {
	result := first.One + first.Two + second.One + second.Two 		+ third.One + third.Two + fourth.One + fourth.Two + fifth.One + fifth.Two
	if result > 0 {
		result = result + 1
	}
	if result > 1 {
		result = result + 1
	}
	if result > 2 {
		result = result + 1
	}
	return result
}

// Member14 reads the ten attributes of the five capsules.
func (g *GodClass) Member14(first *capsules.First, second *capsules.Second,
	third *capsules.Third, fourth *capsules.Fourth, fifth *capsules.Fifth) int {
	result := first.One + first.Two + second.One + second.Two 		+ third.One + third.Two + fourth.One + fourth.Two + fifth.One + fifth.Two
	if result > 0 {
		result = result + 1
	}
	if result > 1 {
		result = result + 1
	}
	if result > 2 {
		result = result + 1
	}
	return result
}

// Member15 reads the ten attributes of the five capsules.
func (g *GodClass) Member15(first *capsules.First, second *capsules.Second,
	third *capsules.Third, fourth *capsules.Fourth, fifth *capsules.Fifth) int {
	result := first.One + first.Two + second.One + second.Two 		+ third.One + third.Two + fourth.One + fourth.Two + fifth.One + fifth.Two
	if result > 0 {
		result = result + 1
	}
	if result > 1 {
		result = result + 1
	}
	if result > 2 {
		result = result + 1
	}
	return result
}

// Member16 reads the ten attributes of the five capsules.
func (g *GodClass) Member16(first *capsules.First, second *capsules.Second,
	third *capsules.Third, fourth *capsules.Fourth, fifth *capsules.Fifth) int {
	result := first.One + first.Two + second.One + second.Two 		+ third.One + third.Two + fourth.One + fourth.Two + fifth.One + fifth.Two
	if result > 0 {
		result = result + 1
	}
	if result > 1 {
		result = result + 1
	}
	if result > 2 {
		result = result + 1
	}
	return result
}

// Member17 reads the ten attributes of the five capsules.
func (g *GodClass) Member17(first *capsules.First, second *capsules.Second,
	third *capsules.Third, fourth *capsules.Fourth, fifth *capsules.Fifth) int {
	result := first.One + first.Two + second.One + second.Two 		+ third.One + third.Two + fourth.One + fourth.Two + fifth.One + fifth.Two
	if result > 0 {
		result = result + 1
	}
	if result > 1 {
		result = result + 1
	}
	if result > 2 {
		result = result + 1
	}
	return result
}
