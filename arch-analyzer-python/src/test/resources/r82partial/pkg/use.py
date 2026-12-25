from .spawn import spawn_all


class Runner:

    def run(self):
        process = spawn_all()
        process.stdin.write("hello")
        return process.returncode
