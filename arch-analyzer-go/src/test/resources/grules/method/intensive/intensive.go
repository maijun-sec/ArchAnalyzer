package intensive

// Intensive reaches into three types and into twelve attributes.
//
// atfd = 12 and fdp = 3. The criterion of the rule is atfd > 10 and
// fdp <= 3, and the method is a feature envy as well, because it reads
// nothing of its own type.
type Intensive struct {
}

// Total adds up the attributes of the three types.
func (i *Intensive) Total(first *First, second *Second, third *Third) int {
	return first.One + first.Two + first.Three + first.Four 		+ second.One + second.Two + second.Three + second.Four 		+ third.One + third.Two + third.Three + third.Four
}
