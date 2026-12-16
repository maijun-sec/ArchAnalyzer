from guard.shop.models import Order as Purchase


def total_of(order: Purchase[int]) -> int:
    # The import names the module by the name it is installed under, and
    # the name in front of the type arguments is bound by it to a class of
    # the project.
    return order.total
