from functools import partial

from .process import Process


def spawn(*args, **kw):
    return Process()


# A partial holds the function it wraps: the call of the partial is
# the call of the function.
spawn_all = partial(spawn, "-m", "asyncio")


class Runner:

    def run(self):
        process = spawn_all()
        process.stdin.write("hello")
        return process.returncode