"""The entry point of the shop."""

from shop.models import Customer
from shop.services import OrderService


def build_customer(name: str, email: str) -> Customer:
    """Builds a customer of the shop."""
    return Customer(name, email)


def register_all(orders: list, customers: list) -> int:
    """Registers every order of the list and counts the ones that were taken."""
    service = OrderService(orders, customers)
    taken = 0
    for order in orders:
        customer = build_customer("anonymous", "anonymous@example.org")
        accepted = service.register(order, customer)
        if accepted:
            taken += 1
    return taken
