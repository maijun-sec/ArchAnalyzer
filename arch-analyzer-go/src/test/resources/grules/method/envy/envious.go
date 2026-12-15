package envy

// Envious cares more about the bag than about its own type.
//
// It reads six attributes of another type and none of its own: atfd = 6,
// fdp = 1 and laa = 0. The criterion of the rule is fdp <= 5 and
// atfd > 5 and laa < 0.333.
type Envious struct {
}

// Total adds up the attributes of the bag.
func (e *Envious) Total(bag *Bag) int {
	return bag.One + bag.Two + bag.Three + bag.Four + bag.Five + bag.Six
}
