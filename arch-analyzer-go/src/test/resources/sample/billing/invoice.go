package billing

// Invoice is what a customer owes.
type Invoice struct {
	Number   string
	Customer string
	Amount   float64
	Currency string
	Due      string
}

// Lines are the lines of an invoice.
type Lines struct {
	Items   []string
	Count   int
	Invoice string
}

// InvoiceWriter writes the invoices of the shop.
type InvoiceWriter struct {
	invoices []Invoice
}

// Write keeps an invoice.
func (w *InvoiceWriter) Write(i Invoice) {
	w.invoices = append(w.invoices, i)
}

// Total adds up the invoices.
func (w *InvoiceWriter) Total() float64 {
	sum := 0.0
	for _, i := range w.invoices {
		sum = sum + i.Amount
	}
	return sum
}
