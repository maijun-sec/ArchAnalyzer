package cross

// Sample is the Go side of the pair of samples that the cross language test
// compares.
//
// The structure carries the same members, the same statements and the same
// control structures as its Java counterpart, so that every measure that does
// not depend on the conventions of a language has to come out equal. Go has
// no constructor, so the state starts at the zero value of the language.
//
// The sample is given a collaborator, calls into it and reads its state. That
// is the coupling the two languages have to count the same way.
type Sample struct {
	counter int
	other   int
}

// run adds two numbers and counts the state of the sample.
func (s *Sample) run(helper *Helper, first int, second int, third int) int {
	result := 0
	if first > 0 {
		if second > 0 {
			result = first + second
		} else {
			result = first - second
		}
	} else {
		result = 0
	}
	result = result + s.counter
	result = result + helper.add(third)
	result = result + helper.total
	return result
}

// step counts one more.
func (s *Sample) step() {
	s.counter = s.counter + 1
}

// Helper is the collaborator of the sample: the type the sample calls into and
// whose state it reads.
//
// It stands in the file of the sample, so that both sides of the pair hold the
// same two types in one file.
type Helper struct {
	total int
}

// add counts one more and returns the total.
func (h *Helper) add(amount int) int {
	h.total = h.total + amount
	return h.total
}
