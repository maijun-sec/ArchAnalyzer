from __future__ import annotations

from shop.models import Invoice, Order


def amount_of(paper: Invoice | Order) -> int:
    # The guard says that the paper is an order, and the body reads the
    # total of an order.
    if isinstance(paper, Order):
        return paper.total
    return len(paper.number)


def label_of(paper: Order | Invoice) -> str:
    # The guard says that the paper is not an order, and the else reads
    # the number of an invoice.
    if isinstance(paper, Order):
        return ""
    else:
        return paper.number


def amount_after_guard(paper: Invoice | Order) -> int:
    # The guard leaves the function when the paper is not an order, and
    # the code that follows works with an order.
    if not isinstance(paper, Order):
        raise ValueError("not an order")
    return paper.total


def amount_of_a_duck(paper: Invoice | Order) -> int:
    # The guard says that the paper has the attribute at run time, and
    # the model holds no field for an attribute that the source creates
    # at run time.
    if hasattr(paper, "total"):
        return paper.total
    return 0
