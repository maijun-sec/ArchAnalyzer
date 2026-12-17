from collections import deque

from shop.models import Event


class Queue:
    """A queue of events."""

    def __init__(self):
        self.events: deque[Event] = deque()

    def take(self):
        return self.events.popleft()

    def put(self, event):
        self.events.append(event)
