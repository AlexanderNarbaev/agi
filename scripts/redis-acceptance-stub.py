#!/usr/bin/env python3
"""CRJ-01-EA.1 — a TEST DOUBLE for Redis, for the packaged-restart acceptance control.

WHAT THIS IS
The packaged application of chain A opens a Redis connection at start-up (the
`NeuronCacheService` bean connects eagerly). The acceptance control J has to
start the PACKAGED application, kill it with a real SIGKILL and start a NEW
process against the SAME database — and on a machine without a Redis server
the application cannot start at all, so the control cannot be executed.

This script is the smallest thing that makes the application start: a RESP
server that answers the handful of commands the start-up path issues and does
nothing else.

WHAT THIS IS NOT
It is NOT a Redis. It stores nothing, it expires nothing, and it answers GET
with an empty reply. It is a HARNESS DEPENDENCY, and any evidence produced
against it must say so: the durable state under test — the cases, the
dispositions, the occurrence standings, the model revisions and the idempotency
registry — lives in SQLite and is unaffected by this double. Nothing that the
control claims is claimed about Redis.

HOW TO USE
    python3 scripts/redis-acceptance-stub.py --port 6379 &
"""
import argparse
import socket
import socketserver
import sys
import threading

ENCODING = "utf-8"


class Handler(socketserver.StreamRequestHandler):
    """One connection: read commands, answer them, never store anything."""

    def handle(self):
        buffer = b""
        while True:
            try:
                chunk = self.request.recv(4096)
            except OSError:
                return
            if not chunk:
                return
            buffer += chunk
            while True:
                command = self._read_command(buffer)
                if command is None:
                    break
                buffer = command[1]
                self._answer(command[0])

    def _read_command(self, buffer):
        """Read one RESP array command; returns (arguments, rest) or None."""
        if not buffer.startswith(b"*"):
            return None
        end = buffer.find(b"\r\n")
        if end < 0:
            return None
        try:
            count = int(buffer[1:end])
        except ValueError:
            return None
        position = end + 2
        arguments = []
        for _ in range(count):
            if position >= len(buffer) or buffer[position:position + 1] != b"$":
                return None
            length_end = buffer.find(b"\r\n", position)
            if length_end < 0:
                return None
            try:
                length = int(buffer[position + 1:length_end])
            except ValueError:
                return None
            start = length_end + 2
            if len(buffer) < start + length + 2:
                return None
            arguments.append(buffer[start:start + length].decode(ENCODING))
            position = start + length + 2
        return arguments, buffer[position:]

    def _answer(self, arguments):
        if not arguments:
            return
        name = arguments[0].upper()
        if name == "PING":
            self._write(b"+PONG\r\n")
        elif name in ("SET", "SETEX", "DEL", "FLUSHALL", "FLUSHDB"):
            self._write(b"+OK\r\n")
        elif name in ("GET", "HGET"):
            # An empty reply: the double stores nothing, so nothing is found.
            self._write(b"$-1\r\n")
        elif name == "INFO":
            self._write(b"$0\r\n\r\n")
        elif name in ("CLIENT", "CONFIG", "SELECT"):
            self._write(b"+OK\r\n")
        elif name == "QUIT":
            self._write(b"+OK\r\n")
        else:
            # HELLO and anything else: an error, which a client reads as
            # "this command is not supported" and falls back from.
            self._write(b"-ERR unknown command '" + name.encode(ENCODING) + b"'\r\n")

    def _write(self, payload):
        try:
            self.request.sendall(payload)
        except OSError:
            pass


class Server(socketserver.ThreadingTCPServer):
    allow_reuse_address = True
    daemon_threads = True


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--port", type=int, default=6379)
    parser.add_argument("--port-file", help="Create this new file with the bound port after listen")
    arguments = parser.parse_args()
    server = Server(("127.0.0.1", arguments.port), Handler)
    try:
        port = server.server_address[1]
        if arguments.port_file:
            with open(arguments.port_file, "x", encoding="ascii") as output:
                print(port, file=output)
        print("the Redis test double listens on 127.0.0.1:%d" % port, flush=True)
        server.serve_forever()
    except KeyboardInterrupt:
        pass
    finally:
        server.server_close()


if __name__ == "__main__":
    sys.exit(main())
