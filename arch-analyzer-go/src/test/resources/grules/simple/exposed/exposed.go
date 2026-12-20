package exposed

// Exposed hands out every attribute it has and has no behaviour.
//
// Twelve attributes and no method: noa = npa = 12 and nom = 0.
// The criterion of the rule of the exposed state is noa == npa and
// nom <= 2 and npa >= 5.
type Exposed struct {
	Alpha int
	Beta int
	Gamma int
	Delta int
	Epsilon int
	Zeta int
	Eta int
	Theta int
	Iota int
	Kappa int
	Lambda int
	Mu int
}
