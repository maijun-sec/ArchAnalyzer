package stock

// Part is one part of the stock.
type Part struct {
	Code  string
	Count int
}

// Find reads a part.
func Find(code string) (Part, error) {
	return Part{Code: code}, nil
}
