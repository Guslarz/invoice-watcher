"""Contract checks for the local stack CLI on Linux."""

import importlib.util
from http.server import BaseHTTPRequestHandler, HTTPServer
import os
from pathlib import Path
import socket
import subprocess
import sys
import tempfile
import threading
import unittest
from unittest.mock import patch


SCRIPT = Path(__file__).resolve().parents[1] / "local-stack.py"
SPEC = importlib.util.spec_from_file_location("local_stack", SCRIPT)
local_stack = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(local_stack)


class LocalStackTests(unittest.TestCase):
    def setUp(self):
        temporary = tempfile.TemporaryDirectory()
        self.addCleanup(temporary.cleanup)
        self.root = Path(temporary.name)
        subprocess.run(["git", "init", "--quiet", self.root], check=True)
        self.stack = local_stack.Stack(self.root)

    def test_LOCAL_DEV_001_spring_readiness_uses_application_http_port(self):
        requests = []

        class Health(BaseHTTPRequestHandler):
            def do_GET(self):
                requests.append(self.path)
                self.send_response(200)
                self.end_headers()
                self.wfile.write(b'{"status":"UP"}')

            def log_message(self, *_):
                pass

        with HTTPServer(("127.0.0.1", 0), Health) as server:
            worker = threading.Thread(target=server.serve_forever)
            worker.start()
            try:
                port = server.server_port
                self.assertTrue(local_stack.responds("backend", port))
                self.assertTrue(local_stack.responds("producer", port))
            finally:
                server.shutdown()
                worker.join(timeout=5)

        self.assertEqual(requests, ["/actuator/health/readiness"] * 2)

    def test_LOCAL_DEV_002_starts_offsets_and_pool_exhaustion(self):
        expected = (9000, 9100, 9200, 9300, 9400, 9500)
        self.assertEqual(local_stack.SLOTS, expected)
        for start in expected:
            self.assertEqual(tuple(local_stack.ports_for(start).values()), tuple(range(start, start + 6)))
        invalid = subprocess.run(
            [sys.executable, SCRIPT, "up", "--slot", "9103"], capture_output=True, text=True,
        )
        self.assertEqual(invalid.returncode, 2)
        with local_stack.lock(self.stack.registry / "slots.lock"), patch.object(
            local_stack, "unavailable_ports", return_value=[],
        ):
            for index, start in enumerate(expected):
                self.assertEqual(local_stack.select_slot(self.stack.registry, None), start)
                local_stack.write_json(self.stack.registry / f"{index}.json", {"slot": start})
            with self.assertRaisesRegex(local_stack.StackError, "No port slot"):
                local_stack.select_slot(self.stack.registry, None)

    def test_LOCAL_DEV_003_shared_reservations_in_linked_worktrees(self):
        subprocess.run(
            ["git", "-C", self.root, "-c", "user.name=Test", "-c", "user.email=test@example.test",
             "commit", "--quiet", "--allow-empty", "-m", "Fixture"],
            check=True,
        )
        checkout = self.root / "linked"
        subprocess.run(
            ["git", "-C", self.root, "worktree", "add", "--quiet", "--detach", checkout], check=True,
        )
        other = local_stack.Stack(checkout)
        self.assertEqual(other.registry, self.stack.registry)
        self.assertNotEqual(other.project, self.stack.project)
        self.assertNotEqual(other.directory, self.stack.directory)
        barrier = threading.Barrier(2)
        selected = []

        def reserve(stack):
            barrier.wait(timeout=5)
            with local_stack.lock(stack.registry / "slots.lock"):
                start = local_stack.select_slot(stack.registry, None)
                local_stack.write_json(stack.reservation, {"slot": start})
                selected.append(start)

        with patch.object(local_stack, "unavailable_ports", return_value=[]):
            threads = [threading.Thread(target=reserve, args=(stack,)) for stack in (self.stack, other)]
            for thread in threads:
                thread.start()
            for thread in threads:
                thread.join(timeout=5)
            self.assertCountEqual(selected, [9000, 9100])
            with self.assertRaisesRegex(local_stack.StackError, "already reserved"):
                local_stack.select_slot(other.registry, 9000)

    def test_LOCAL_DEV_003_checks_actual_loopback_binding(self):
        with socket.socket(socket.AF_INET, socket.SOCK_STREAM) as listener:
            listener.bind(("127.0.0.1", 0))
            listener.listen()
            port = listener.getsockname()[1]
            with patch.object(local_stack, "ports_for", return_value={"frontend": port}):
                with self.assertRaisesRegex(local_stack.StackError, str(port)):
                    local_stack.select_slot(self.stack.registry, 9000)

    def test_LOCAL_DEV_003_checks_ipv6_loopback_binding(self):
        try:
            with socket.socket(socket.AF_INET6, socket.SOCK_STREAM) as listener:
                listener.setsockopt(socket.IPPROTO_IPV6, socket.IPV6_V6ONLY, 1)
                listener.bind(("::1", 0))
                listener.listen()
                port = listener.getsockname()[1]
                with patch.object(local_stack, "ports_for", return_value={"frontend": port}):
                    self.assertEqual(local_stack.unavailable_ports(9000), [port])
        except OSError as error:
            self.skipTest(f"IPv6 loopback unavailable: {error}")

    def test_LOCAL_DEV_004_compose_is_scoped_and_uses_slot_port(self):
        command, env = self.stack.compose({"slot": 9200}, "up", "-d", "kafka")
        project_flag = command.index("-p")
        self.assertEqual(command[project_flag + 1], self.stack.project)
        self.assertEqual(env["IW_LOCAL_KAFKA_PORT"], "9203")

    def test_LOCAL_DEV_005_logs_select_requested_service(self):
        (self.stack.logs / "frontend.log").write_text("test frontend output\n")
        (self.stack.logs / "backend.log").write_text("test backend output\n")
        cli = self.root / "scripts/local-stack.py"
        cli.parent.mkdir()
        cli.write_text(SCRIPT.read_text())
        result = subprocess.check_output(
            [sys.executable, cli, "logs", "frontend"], cwd="/", text=True,
        )
        self.assertIn("test frontend output", result)
        self.assertNotIn("test backend output", result)

    def test_LOCAL_DEV_006_and_LOCAL_DEV_007_owned_listeners_and_recovery(self):
        token = "local-stack-unit-test-" + str(os.getpid())
        code = """
import socket, time
server = socket.socket()
server.bind(("127.0.0.1", 0))
server.listen()
print(server.getsockname()[1], flush=True)
time.sleep(30)
"""
        with subprocess.Popen(
            [sys.executable, "-c", code], env=os.environ | {local_stack.TAG: token},
            stdout=subprocess.PIPE, text=True,
        ) as owned, subprocess.Popen(
            [sys.executable, "-c", code], stdout=subprocess.PIPE, text=True,
        ) as other:
            try:
                owned_port = int(owned.stdout.readline())
                other_port = int(other.stdout.readline())
                self.assertEqual(local_stack.host_process_ports(token), {owned_port})
                self.assertNotIn(other_port, local_stack.host_process_ports(token))
                sockdir = self.root / "control"
                sockdir.mkdir()
                state = {"slot": 9000, "token": token, "socket": str(sockdir / "s"), "debug": False}
                self.stack.registry.mkdir(exist_ok=True)
                local_stack.write_json(self.stack.reservation, state)
                self.stack.cleanup(state)
                self.assertNotEqual(owned.wait(timeout=5), 0)
                self.assertIsNone(other.poll())
                self.assertFalse(self.stack.reservation.exists())
            finally:
                for process in (owned, other):
                    if process.poll() is None:
                        process.terminate()


if __name__ == "__main__":
    unittest.main()
