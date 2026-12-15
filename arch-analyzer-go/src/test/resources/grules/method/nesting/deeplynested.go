package nesting

// DeeplyNested holds a method with four levels of nesting.
//
// max_nesting = 4, and the criterion of the rule is max_nesting >= 3.
type DeeplyNested struct {
}

// Nested nests four levels deep.
func (d *DeeplyNested) Nested(value int) int {
	if value > 0 {
		if value > 1 {
			if value > 2 {
				if value > 3 {
					return 4
				}
			}
		}
	}
	return 0
}
