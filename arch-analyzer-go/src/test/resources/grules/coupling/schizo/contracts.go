package schizo

// ContractOne is the first of the two contracts the schizophrenic type
// fulfils: it promises to forward the work to a helper.
type ContractOne interface {

	// ContractOne forwards the work to the helper number 1.
	ContractOne(helper *HelperOne) int
}

// ContractTwo is the second contract the schizophrenic type fulfils.
type ContractTwo interface {

	// ContractTwo forwards the work to the helper number 2.
	ContractTwo(helper *HelperTwo) int
}
