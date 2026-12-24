"""The tests of the invoices."""
from shop.helper import build


class InvoiceTests:
    """The tests of the invoice, written as a mixin."""

    def test_invoice(self):
        """Checks the invoice."""
        self.assertEqual(2, 2)


class InvoiceChecks(InvoiceTests):
    """The checks of the invoice: a mixin that derives from another one."""


Built = build(InvoiceChecks)
