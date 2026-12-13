"""The helpers of the shop."""


def total(products: list) -> float:
    """The total price of the products of the list."""
    amount = 0.0
    for product in products:
        amount = amount + product.price
    return amount
