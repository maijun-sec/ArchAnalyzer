package caller2

import "example.com/project/center"

// CallerTwo is the second of the five packages that use the schizophrenic module.
//
// The package depends on one package and no package depends on it, so its
// instability is one: the criterion of the stable abstraction principle does not
// hold.
//
// The member calls two members of the module, so it is no pure delegation
// and the criterion of the middle man does not hold.

type CallerTwo struct {
}

// Apply calls the module.
func (c *CallerTwo) Apply(cen *center.Center, contract center.CenterContract) int {
	return contract.Contract() + cen.Size()
}
