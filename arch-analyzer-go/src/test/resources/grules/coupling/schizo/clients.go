package schizo

// SchizoClientTwo is the second client of the schizophrenic type: it calls
// the three members that the first client leaves alone.
type SchizoClientTwo struct {
}

// Use calls three of the members.
func (s *SchizoClientTwo) Use() int {
	schizophrenic := &Schizophrenic{}
	result := 0
	result = result + schizophrenic.ToEight(&HelperEight{})
	result = result + schizophrenic.ToNine(&HelperNine{})
	result = result + schizophrenic.ToTen(&HelperTen{})
	return result
}

// SchizoClientThree is the third client of the schizophrenic type: it calls
// the last member that the first two clients leave alone.
type SchizoClientThree struct {
}

// Use calls the last member.
func (s *SchizoClientThree) Use() int {
	schizophrenic := &Schizophrenic{}
	result := 0
	result = result + schizophrenic.ToEleven(&HelperEleven{})
	return result
}
