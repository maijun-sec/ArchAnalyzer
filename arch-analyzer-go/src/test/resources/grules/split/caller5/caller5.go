package caller5

import "example.com/project/center"

// CallerFive is the fifth of the five packages that use the schizophrenic module.
//
// The package depends on one package and no package depends on it, so its
// instability is one: the criterion of the stable abstraction principle does not
// hold.
//
// The member calls two members of the module, so it is no pure delegation
// and the criterion of the middle man does not hold.

type CallerFive struct {
}

// Fetch calls the module.
func (c *CallerFive) Fetch(cen *center.Center, contract center.CenterContract) int {
	return contract.Contract() + cen.Count()
}
