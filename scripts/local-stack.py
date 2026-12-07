#!/usr/bin/env python3
"""Run the InvoiceWatcher development stack in this Linux checkout."""

import argparse
from contextlib import contextmanager, suppress
import errno
import fcntl
import hashlib
import json
import os
from pathlib import Path
import secrets
import signal
import socket
import subprocess
import sys
import tempfile
import time
from urllib.error import URLError
from urllib.request import build_opener, ProxyHandler


ROOT = Path(__file__).resolve().parents[1]
STACK_CONFIG = Path("config/local-stack")
SLOTS = (9000, 9100, 9200, 9300, 9400, 9500)
OFFSETS = {"frontend": 0, "backend": 1, "producer": 2, "kafka": 3, "h2": 4, "jdwp": 5}
TAG = "INVOICE_WATCHER_LOCAL_STACK_TOKEN"
START_TIMEOUT = 600
HTTP = build_opener(ProxyHandler({}))


class StackError(Exception):
    pass


class StopRequested(Exception):
    pass


def ports_for(start):
    return {name: start + offset for name, offset in OFFSETS.items()}


def wait_for(check, seconds):
    deadline = time.monotonic() + seconds
    while True:
        if result := check():
            return result
        if time.monotonic() >= deadline:
            return None
        time.sleep(0.25)


@contextmanager
def lock(path):
    path.parent.mkdir(parents=True, exist_ok=True)
    with path.open("a") as handle:
        fcntl.flock(handle, fcntl.LOCK_EX)
        yield


def read_json(path):
    try:
        return json.loads(path.read_text())
    except FileNotFoundError:
        return None


def write_json(path, value):
    with tempfile.NamedTemporaryFile(mode="w", dir=path.parent, delete=False) as handle:
        json.dump(value, handle)
    os.replace(handle.name, path)


def unavailable_ports(start):
    occupied = []
    for port in ports_for(start).values():
        for family, address in ((socket.AF_INET, "127.0.0.1"), (socket.AF_INET6, "::1")):
            try:
                with socket.socket(family, socket.SOCK_STREAM) as listener:
                    # Connections in TIME_WAIT should not prevent reuse after a clean stop.
                    listener.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
                    if family == socket.AF_INET6:
                        listener.setsockopt(socket.IPPROTO_IPV6, socket.IPV6_V6ONLY, 1)
                    listener.bind((address, port))
                    listener.listen()
            except OSError as error:
                if family == socket.AF_INET6 and error.errno in (errno.EAFNOSUPPORT, errno.EADDRNOTAVAIL):
                    continue
                occupied.append(port)
                break
    return occupied


def select_slot(registry, requested):
    reserved = {read_json(path)["slot"] for path in registry.glob("*.json")}
    for start in (requested,) if requested is not None else SLOTS:
        if start in reserved:
            if requested is not None:
                raise StackError(f"Slot {start} is already reserved by another checkout.")
            continue
        occupied = unavailable_ports(start)
        if not occupied:
            return start
        if requested is not None:
            raise StackError(f"Slot {start} has occupied ports {', '.join(map(str, occupied))}.")
    raise StackError("No port slot is available. All six slots are reserved or occupied.")


def tagged_processes(token):
    owner = f"{TAG}={token}".encode()
    for process in Path("/proc").iterdir():
        if not process.name.isdecimal() or int(process.name) == os.getpid():
            continue
        try:
            if owner in (process / "environ").read_bytes().split(b"\0"):
                yield process
        except (FileNotFoundError, ProcessLookupError, PermissionError):
            continue


def signal_processes(token, sig):
    owner = f"{TAG}={token}".encode()
    for process in tagged_processes(token):
        try:
            descriptor = os.pidfd_open(int(process.name))
        except ProcessLookupError:
            continue
        try:
            # Open the descriptor before checking the tag again to avoid signalling a reused PID.
            if owner in (process / "environ").read_bytes().split(b"\0"):
                signal.pidfd_send_signal(descriptor, sig)
        except (FileNotFoundError, ProcessLookupError, PermissionError):
            pass
        finally:
            os.close(descriptor)


def host_process_ports(token):
    listeners = {}
    for table in (Path("/proc/net/tcp"), Path("/proc/net/tcp6")):
        for line in table.read_text().splitlines()[1:]:
            fields = line.split()
            if fields[3] == "0A":
                listeners[fields[9]] = int(fields[1].split(":")[1], 16)
    owned = set()
    for process in tagged_processes(token):
        try:
            for descriptor in (process / "fd").iterdir():
                with suppress(FileNotFoundError, ProcessLookupError):
                    target = os.readlink(descriptor)
                    if target.startswith("socket:[") and (inode := target[8:-1]) in listeners:
                        owned.add(listeners[inode])
        except (FileNotFoundError, ProcessLookupError):
            continue
    return owned


def responds(service, port):
    try:
        if service in ("backend", "producer", "frontend"):
            path = "/" if service == "frontend" else "/actuator/health/readiness"
            with HTTP.open(f"http://127.0.0.1:{port}{path}", timeout=0.5) as response:
                return service == "frontend" or json.load(response)["status"] == "UP"
        with socket.create_connection(("127.0.0.1", port), timeout=0.5):
            return True
    except (OSError, URLError, ValueError, KeyError):
        return False


class Stack:
    def __init__(self, root):
        self.root = root
        common = subprocess.check_output(
            ["git", "-C", root, "rev-parse", "--path-format=absolute", "--git-common-dir"],
            text=True,
        ).strip()
        owner = hashlib.sha256(os.fsencode(root)).hexdigest()[:20]
        self.registry = Path(common) / "invoice-watcher-local-stack"
        self.reservation = self.registry / f"{owner}.json"
        self.project = f"iw-local-{owner}"
        self.directory = root / ".gradle/local-stack"
        self.logs = self.directory / "logs"
        self.logs.mkdir(parents=True, exist_ok=True)
        self.progress = self.directory / "status.json"

    def record(self, state, phase, **details):
        write_json(self.progress, {"token": state["token"], "phase": phase, **details})

    def status(self, state):
        result = read_json(self.progress)
        if result and result["token"] == state["token"]:
            return result
        return {"phase": "starting"}

    def control(self, state, command):
        try:
            with socket.socket(socket.AF_UNIX) as control:
                control.settimeout(0.5)
                control.connect(state["socket"])
                control.sendall(command)
                return control.recv(1) == b"1"
        except OSError:
            return False

    def compose(self, state, *args):
        env = os.environ | {"IW_LOCAL_KAFKA_PORT": str(ports_for(state["slot"])["kafka"])}
        env.pop(TAG, None)
        command = [
            "docker", "compose", "--env-file", "/dev/null", "-p", self.project,
            "-f", str(STACK_CONFIG / "kafka.yml"),
            "-f", str(STACK_CONFIG / "kafka-local-stack.yml"), *args,
        ]
        return command, env

    def kafka_marker(self, state):
        return self.registry / f"{state['token']}.kafka"

    def run(self, state, label, command, *, env=None, cwd=None, stdin=subprocess.DEVNULL,
            timeout=90, background=False):
        with (self.logs / f"{label}.log").open("ab") as output:
            process = subprocess.Popen(
                command, cwd=cwd or self.root, env=(env or os.environ) | {TAG: state["token"]},
                stdin=stdin, stdout=output, stderr=subprocess.STDOUT,
            )
            if background:
                return process
            if process.wait(timeout=timeout) != 0:
                raise StackError(f"{label} failed. See {self.logs / (label + '.log')}.")

    def prepare(self, state, ports):
        proxy_path = self.root / "frontend/build/local-stack-proxy.json"
        proxy_path.parent.mkdir(parents=True, exist_ok=True)
        proxy = read_json(self.root / "frontend/proxy.json")
        for route in proxy.values():
            route["target"] = f"http://127.0.0.1:{ports['backend']}"
        write_json(proxy_path, proxy)
        self.run(state, "build", [
            "./gradlew", "--no-daemon",
            ":apps:user-registration-backend-app:localStackJar",
            ":apps:mail-producer-app:localStackJar",
            ":apps:user-registration-frontend-app:localStackFrontend",
            f"-PfrontendPort={ports['frontend']}", "-PfrontendProxyConfig=build/local-stack-proxy.json",
        ], timeout=START_TIMEOUT - 120)

    def start_services(self, state):
        ports = ports_for(state["slot"])
        self.prepare(state, ports)
        command, env = self.compose(state, "config", "--format", "json")
        config = json.loads(subprocess.check_output(command, cwd=self.root, env=env, timeout=20))
        mappings = config["services"]["kafka"]["ports"]
        if (config["name"] != self.project or len(mappings) != 1
                or str(mappings[0]["published"]) != str(ports["kafka"])
                or mappings[0]["host_ip"] != "127.0.0.1"):
            raise StackError("Kafka Compose configuration does not match the selected slot.")
        self.kafka_marker(state).touch()
        command, env = self.compose(state, "up", "-d", "kafka")
        self.run(state, "kafka-setup", command, env=env)

        java_home = os.environ.get("JAVA_HOME")
        java = str(Path(java_home) / "bin/java") if java_home else "java"
        backend_jar = self.app_jar("user-registration-backend-app")
        h2_main = ["-cp", backend_jar, "org.springframework.boot.loader.launch.PropertiesLauncher"]
        h2_data = self.directory / "h2"
        h2_data.mkdir(exist_ok=True)
        jdbc = f"jdbc:h2:tcp://127.0.0.1:{ports['h2']}/./invoice-watcher"
        h2 = self.run(state, "h2", [
            java, "-Dh2.bindAddress=127.0.0.1", "-Dloader.main=org.h2.tools.Server", *h2_main,
            "-tcp", "-tcpPort", str(ports["h2"]), "-ifNotExists", "-baseDir", h2_data,
        ], background=True)
        if not wait_for(lambda: h2.poll() is None and responds("h2", ports["h2"]), 15):
            raise StackError("H2 did not start. See the h2 log.")
        initializer = "com.guslarz.invoicewatcher.dao.userconfiguration.jpa.LocalH2SchemaInitializer"
        self.run(state, "h2-init", [
            java, f"-Dloader.main={initializer}", *h2_main, jdbc, "--if-empty",
        ])
        command, env = self.compose(
            state, "run", "--rm", "-T", "--entrypoint", "/bin/bash", "kafka-topics", "-s",
        )
        # Feed the existing policy as stdin so private checkouts work with the container's UID.
        with (self.root / STACK_CONFIG / "prepare-kafka-topics.sh").open("rb") as policy:
            self.run(state, "kafka-setup", command, env=env, stdin=policy, timeout=120)

        backend = self.start_app(state, "backend", "user-registration-backend-app", java, ports, jdbc)
        producer = self.start_app(state, "producer", "mail-producer-app", java, ports, jdbc)
        manifest = read_json(self.root / "apps/user-registration-frontend-app/build/local-stack/frontend.json")
        frontend = self.run(
            state, "frontend", manifest["command"], cwd=self.root / "frontend",
            env=os.environ | {"PATH": manifest["nodeBin"] + os.pathsep + os.environ.get("PATH", "")},
            background=True,
        )
        children = {"h2": h2, "backend": backend, "producer": producer, "frontend": frontend}

        def ready():
            for service, child in children.items():
                if child.poll() is not None:
                    raise StackError(f"{service} exited during startup. See the {service} log.")
            return all(responds(service, ports[service]) for service in children)

        if not wait_for(ready, 90):
            raise StackError("The stack did not become ready. See the service logs.")
        expected = set(ports.values()) - {ports["kafka"]}
        if not state["debug"]:
            expected.remove(ports["jdwp"])
        actual = host_process_ports(state["token"])
        if actual != expected:
            raise StackError(f"Host listeners are {sorted(actual)} but expected {sorted(expected)}.")
        if not responds("kafka", ports["kafka"]):
            raise StackError(f"Kafka's published port {ports['kafka']} did not respond.")
        return children

    def app_jar(self, module):
        return self.root / "apps" / module / "build/local-stack/app.jar"

    def start_app(self, state, service, module, java, ports, jdbc):
        port = ports[service]
        private_config = self.root / "apps" / module / "src/main/resources/application-local.yml"
        override = self.directory / f"{service}.yml"
        jar = self.app_jar(module)
        dao = "invoice-watcher.user-configuration.dao"
        args = [
            "--spring.profiles.active=local",
            f"--spring.config.additional-location=optional:{private_config.as_uri()},optional:{override.as_uri()}",
            "--server.address=127.0.0.1", f"--server.port={port}",
            f"--management.server.port={port}",
            "--management.endpoint.health.probes.enabled=true",
            f"--{dao}.mode=jpa", f"--{dao}.jpa.ddl-auto=validate",
            f"--{dao}.jpa.dialect=org.hibernate.dialect.H2Dialect",
            f"--{dao}.jpa.data-source.basic.driver=org.h2.Driver",
            f"--{dao}.jpa.data-source.basic.url={jdbc}",
            f"--{dao}.jpa.data-source.basic.username=sa", f"--{dao}.jpa.data-source.basic.password=",
        ]
        vm_options = []
        if service == "backend":
            args += [
                f"--invoice-watcher.user-registration.public-base-url=http://localhost:{ports['frontend']}",
                "--invoice-watcher.user-registration.secure-cookies=false",
            ]
            if state["debug"]:
                jdwp = ports["jdwp"]
                vm_options.append(f"-agentlib:jdwp=transport=dt_socket,server=y,suspend=n,address=127.0.0.1:{jdwp}")
        else:
            attachments = self.directory / "attachments"
            attachments.mkdir(exist_ok=True)
            args += [
                "--invoice-watcher.event-producer.mode=kafka",
                f"--invoice-watcher.event-producer.kafka.bootstrap-servers=127.0.0.1:{ports['kafka']}",
                "--invoice-watcher.mail-producer.task.topic=all-mails",
                "--invoice-watcher.attachment-storage.mode=filesystem",
                f"--invoice-watcher.attachment-storage.filesystem.directory={attachments}",
                "--invoice-watcher.mail-attachment.dao.mode=jpa",
                "--invoice-watcher.mail-attachment.dao.jpa.ddl-auto=update",
                "--invoice-watcher.mail-attachment.dao.jpa.dialect=org.hibernate.dialect.H2Dialect",
                f"--invoice-watcher.mail-attachment.dao.jpa.data-source.basic.url=jdbc:h2:file:{self.directory / 'mail-attachments'}",
                "--invoice-watcher.mail-attachment.dao.jpa.data-source.basic.username=sa",
                "--invoice-watcher.mail-attachment.dao.jpa.data-source.basic.driver=org.h2.Driver",
            ]
        workdir = self.directory / service
        workdir.mkdir(exist_ok=True)
        return self.run(state, service, [java, *vm_options, "-jar", jar, *args], cwd=workdir, background=True)

    def cleanup(self, state):
        with lock(self.directory / "cleanup.lock"):
            if read_json(self.reservation) != state:
                return
            token = state["token"]
            for sig, timeout in ((signal.SIGTERM, 8), (signal.SIGKILL, 3)):
                def stopped():
                    signal_processes(token, sig)
                    return next(tagged_processes(token), None) is None

                if wait_for(stopped, timeout):
                    break
            else:
                raise StackError("Host processes still belong to the stack. The slot is retained.")
            kafka = self.kafka_marker(state)
            if kafka.exists():
                command, env = self.compose(state, "logs", "--no-color", "kafka")
                with (self.logs / "kafka.log").open("wb") as output:
                    with suppress(OSError, subprocess.TimeoutExpired):
                        subprocess.run(command, cwd=self.root, env=env, stdout=output, stderr=output,
                                       timeout=15, check=False)
                command, env = self.compose(state, "down")
                with (self.logs / "kafka-setup.log").open("ab") as output:
                    subprocess.run(command, cwd=self.root, env=env, timeout=60, check=True,
                                   stdout=output, stderr=subprocess.STDOUT)
                kafka.unlink()
            with lock(self.registry / "slots.lock"):
                self.reservation.unlink()
            control = Path(state["socket"])
            control.unlink(missing_ok=True)
            with suppress(FileNotFoundError):
                control.parent.rmdir()

    def supervise(self, token):
        state = read_json(self.reservation)
        if state is None or state["token"] != token or os.environ.get(TAG) != token:
            raise StackError("Local stack reservation does not match this supervisor.")

        def interrupted(*_):
            raise StopRequested()

        signal.signal(signal.SIGTERM, interrupted)
        error = None
        try:
            with socket.socket(socket.AF_UNIX) as control:
                control.bind(state["socket"])
                control.listen()
                children = self.start_services(state)
                self.record(state, "ready")
                control.settimeout(1)
                while all(child.poll() is None for child in children.values()):
                    try:
                        connection, _ = control.accept()
                    except TimeoutError:
                        continue
                    with connection:
                        connection.settimeout(0.5)
                        with suppress(OSError):
                            command = connection.recv(1)
                            if command in (b"s", b"r"):
                                connection.sendall(b"1")
                                if command == b"s":
                                    raise StopRequested()
                raise StackError("A service exited. See the service logs.")
        except StopRequested:
            pass
        except (StackError, OSError, subprocess.SubprocessError, ValueError) as failure:
            error = str(failure)
        finally:
            signal.signal(signal.SIGTERM, signal.SIG_IGN)
            self.record(state, "stopping")
            try:
                self.cleanup(state)
            except (StackError, OSError, subprocess.SubprocessError) as failure:
                error = f"{error + '; ' if error else ''}Cleanup incomplete: {failure}"
            self.record(state, "failed" if error else "stopped", error=error)
        return 1 if error else 0

    def up(self, requested, debug):
        with lock(self.directory / "commands.lock"):
            with lock(self.registry / "slots.lock"):
                state = read_json(self.reservation)
                if state:
                    if requested is not None and state["slot"] != requested:
                        raise StackError(f"This checkout already holds slot {state['slot']}.")
                    if debug and not state["debug"]:
                        raise StackError("The ready stack has JDWP disabled. Stop it to enable JDWP.")
                    if self.status(state)["phase"] != "ready" or not self.control(state, b"r"):
                        raise StackError("This checkout holds a slot without a ready supervisor. Run down.")
                    return self.show_status()
                slot = select_slot(self.registry, requested)
                token = secrets.token_hex(16)
                sockdir = Path(tempfile.mkdtemp(prefix="iw-stack-", dir="/tmp"))
                state = {"slot": slot, "debug": debug, "token": token, "socket": str(sockdir / "s")}
                write_json(self.reservation, state)
            for log in self.logs.glob("*.log"):
                log.unlink()
            with (self.logs / "supervisor.log").open("wb") as output:
                try:
                    process = subprocess.Popen(
                        [sys.executable, __file__, "_supervise", token],
                        env=os.environ | {TAG: token}, stdin=subprocess.DEVNULL,
                        stdout=output, stderr=subprocess.STDOUT, start_new_session=True,
                    )
                except OSError:
                    self.cleanup(state)
                    raise
            print(f"Starting slot {slot}. Logs are in {self.logs}.", flush=True)
            try:
                result = wait_for(
                    lambda: process.poll() is not None or self.status(state)["phase"] == "ready",
                    START_TIMEOUT,
                )
                if result and process.poll() is None:
                    return self.show_status()
                if not result:
                    raise StackError("Startup timed out.")
            except (KeyboardInterrupt, StackError):
                process.terminate()
                process.wait(timeout=100)
                raise
            error = self.status(state).get("error") or "Supervisor exited during startup. See the supervisor log."
            raise StackError(error)

    def down(self):
        with lock(self.directory / "commands.lock"):
            state = read_json(self.reservation)
            if state is None:
                print("Local stack is stopped.")
                return
            if self.control(state, b"s") and wait_for(lambda: not self.reservation.exists(), 100):
                print(f"Stopped slot {state['slot']}.")
                return
            self.cleanup(state)
            print(f"Stopped slot {state['slot']}.")

    def show_status(self):
        state = read_json(self.reservation)
        if not state:
            print("Local stack is stopped.")
            return
        phase = self.status(state)["phase"]
        online = phase == "ready" and self.control(state, b"r")
        if phase == "ready" and not online:
            phase = "supervisor unavailable"
        print(f"Slot {state['slot']} ({phase})")
        for service, port in ports_for(state["slot"]).items():
            if service == "jdwp":
                status = "disabled" if not state["debug"] else (
                    "ready" if online and port in host_process_ports(state["token"]) else "unavailable"
                )
            else:
                status = "ready" if online and responds(service, port) else "unavailable"
            scheme = "http://" if service in ("frontend", "backend", "producer") else ""
            print(f"{service:9} {scheme}localhost:{port}  {status}")

    def show_logs(self, service):
        state = read_json(self.reservation)
        names = [service] if service else sorted({path.stem for path in self.logs.glob("*.log")} | {"kafka"})
        for name in names:
            if name == "kafka" and state and self.kafka_marker(state).exists():
                print("==> kafka", flush=True)
                command, env = self.compose(state, "logs", "--no-color", "kafka")
                subprocess.run(command, cwd=self.root, env=env, check=True, timeout=15)
                continue
            path = self.logs / f"{name}.log"
            if path.exists():
                print(f"==> {name}", flush=True)
                with path.open("rb") as source:
                    while chunk := source.read(65536):
                        sys.stdout.buffer.write(chunk)
                sys.stdout.flush()
            elif service:
                raise StackError(f"No {name} log is available for this checkout.")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    commands = parser.add_subparsers(dest="command", required=True)
    up = commands.add_parser("up")
    up.add_argument("--slot", type=int, choices=SLOTS, metavar="START_PORT")
    up.add_argument("--debug", action="store_true")
    commands.add_parser("down")
    commands.add_parser("status")
    logs = commands.add_parser("logs")
    logs.add_argument("service", nargs="?", choices=[
        "frontend", "backend", "producer", "kafka", "h2", "h2-init", "kafka-setup", "build", "supervisor",
    ])
    if len(sys.argv) == 3 and sys.argv[1] == "_supervise" and os.environ.get(TAG) == sys.argv[2]:
        return Stack(ROOT).supervise(sys.argv[2])
    args = parser.parse_args()
    stack = Stack(ROOT)
    if args.command == "up":
        stack.up(args.slot, args.debug)
    elif args.command == "down":
        stack.down()
    elif args.command == "status":
        stack.show_status()
    else:
        stack.show_logs(args.service)
    return 0


if __name__ == "__main__":
    os.umask(0o077)
    try:
        sys.exit(main())
    except (StackError, OSError, subprocess.SubprocessError, ValueError) as error:
        print(f"Local stack: {error}", file=sys.stderr)
        sys.exit(1)
    except KeyboardInterrupt:
        sys.exit(130)
