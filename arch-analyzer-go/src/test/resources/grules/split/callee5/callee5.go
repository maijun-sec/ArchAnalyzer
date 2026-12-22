package callee5

// CalleeFive is the fifth of the five packages the schizophrenic module uses.
//
// The package holds one type and it is abstract, so its abstraction is one;
// it depends on no package and one package depends on it, so its
// instability is zero and the sum of the two is one: the criterion of the
// stable abstraction principle does not hold.

type CalleeFive interface {
	// Count is the member the module calls.
	Count() int
}
