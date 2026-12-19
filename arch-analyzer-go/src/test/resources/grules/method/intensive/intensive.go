package intensive

// Intensive calls the twelve operations of three types.
//
// external_calls = 12 and external_types = 3. The criterion of the rule is
// external_calls > 10 and external_types <= 3: the method calls a large
// number of the operations of other types, and those calls concentrate in
// three classes.
type Intensive struct {
}

// Total adds up the operations of the three types.
func (i *Intensive) Total(first *First, second *Second, third *Third) int {
	return first.One() + first.Two() + first.Three() + first.Four() +
		second.One() + second.Two() + second.Three() + second.Four() +
		third.One() + third.Two() + third.Three() + third.Four()
}

// Sparse calls three operations of one type: too few calls to be an
// intensive coupling, even though they are of the same type.
func (i *Intensive) Sparse(sparse *Sparse) int {
	return sparse.One() + sparse.Two() + sparse.Three()
}
