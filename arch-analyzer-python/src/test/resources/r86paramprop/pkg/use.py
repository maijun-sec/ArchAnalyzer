from .helper import setup
from .holder import Holder


class Runner:

    def run(self):
        holder = Holder()
        setup(holder)
        return holder.calls
