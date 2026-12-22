package caller1

import "example.com/project/center"

// CallerOne is the first of the five packages that use the schizophrenic module.
//
// The package depends on one package and no package depends on it, so its
// instability is one: the criterion of the stable abstraction principle does not
// hold.
//
// The member calls two members of the module, so it is no pure delegation
// and the criterion of the middle man does not hold.

type CallerOne struct {
}

// Use calls the module.
func (c *CallerOne) Use(cen *center.Center, contract center.CenterContract) int {
	return contract.Contract() + cen.Count()
}
