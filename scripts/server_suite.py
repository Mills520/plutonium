#!/usr/bin/env python3
# SPDX-License-Identifier: LGPL-3.0-only
"""Run isolated, headless Minecraft server checks and fixed-workload baselines."""

import argparse
import hashlib
import json
import os
from pathlib import Path
import platform
import secrets
import shutil
import socket
import statistics
import struct
import subprocess
import threading
import time
import urllib.request

GAME = "26.4.1"
LOADER = "0.20.1"
INSTALLER = "1.1.2"
API = "0.170.1+26.4.1"
SEED = 872341991
FABRIC_LAUNCHER = f"fabric-server-{GAME}-{LOADER}-{INSTALLER}.jar"
FABRIC_LAUNCHER_SHA256 = "5365b199724555828813b4f4853d69540abbb09a9ab77df35f0c8ec0d22c8437"


def download(url, destination, digest, algorithm="sha256"):
    if not digest:
        raise ValueError("A download checksum is required")
    if destination.exists() and hashlib.new(algorithm, destination.read_bytes()).hexdigest() == digest:
        return
    destination.parent.mkdir(parents=True, exist_ok=True)
    temporary = destination.with_suffix(destination.suffix + ".part")
    with urllib.request.urlopen(url, timeout=60) as source, temporary.open("wb") as target:
        shutil.copyfileobj(source, target)
    if hashlib.new(algorithm, temporary.read_bytes()).hexdigest() != digest:
        temporary.unlink()
        raise RuntimeError("Download checksum mismatch")
    temporary.replace(destination)


def create_output(directory):
    try:
        directory.mkdir(parents=True)
    except FileExistsError as error:
        raise ValueError("Output directory already exists; choose a fresh path to avoid mixing evidence") from error


def prepare(cache):
    with urllib.request.urlopen("https://piston-meta.mojang.com/mc/game/version_manifest_v2.json", timeout=30) as response:
        manifest = json.load(response)
    version = next(v for v in manifest["versions"] if v["id"] == GAME)
    with urllib.request.urlopen(version["url"], timeout=30) as response:
        payload = response.read()
    if hashlib.sha1(payload).hexdigest() != version["sha1"]:
        raise RuntimeError("Minecraft version metadata checksum mismatch")
    server = json.loads(payload)["downloads"]["server"]
    download(server["url"], cache / "server.jar", server["sha1"], "sha1")
    download(f"https://meta.fabricmc.net/v2/versions/loader/{GAME}/{LOADER}/{INSTALLER}/server/jar",
             cache / FABRIC_LAUNCHER, FABRIC_LAUNCHER_SHA256)
    api_url = f"https://maven.fabricmc.net/net/fabricmc/fabric-api/fabric-api/{API}/fabric-api-{API}.jar"
    with urllib.request.urlopen(api_url + ".sha256", timeout=30) as response:
        checksum = response.read().decode().strip().split()[0]
    download(api_url, cache / "fabric-api.jar", checksum)
    return {name: hashlib.sha256((cache / name).read_bytes()).hexdigest()
            for name in ("server.jar", FABRIC_LAUNCHER, "fabric-api.jar")}


def read_exact(connection, length):
    chunks = []
    while length:
        chunk = connection.recv(length)
        if not chunk:
            raise ConnectionError("Connection closed before a complete packet")
        chunks.append(chunk)
        length -= len(chunk)
    return b"".join(chunks)


class Rcon:
    """Bounded RCON transport for the suite's short command responses."""

    def __init__(self, port, password):
        self.connection = socket.create_connection(("127.0.0.1", port), timeout=30)
        self.request_id = 1
        try:
            self.send(3, password)
            while True:
                request_id, kind, _ = self.receive()
                if request_id == -1:
                    raise RuntimeError("RCON authentication failed")
                if kind == 2 and request_id == self.request_id:
                    break
        except BaseException:
            self.connection.close()
            raise

    def send(self, kind, text):
        payload = struct.pack("<ii", self.request_id, kind) + text.encode() + b"\x00\x00"
        if len(payload) + 4 > 1400:
            raise ValueError("Command exceeds the suite's conservative RCON request limit")
        self.connection.sendall(struct.pack("<i", len(payload)) + payload)

    def receive(self):
        length, = struct.unpack("<i", read_exact(self.connection, 4))
        if not 10 <= length <= 1024 * 1024:
            raise RuntimeError("Invalid RCON packet size")
        packet = read_exact(self.connection, length)
        if packet[-2:] != b"\x00\x00":
            raise RuntimeError("Invalid RCON packet terminator")
        request_id, kind = struct.unpack("<ii", packet[:8])
        return request_id, kind, packet[8:-2].decode("utf-8", errors="replace")

    def command(self, text):
        self.request_id += 1
        self.send(2, text)
        request_id, kind, response = self.receive()
        if request_id != self.request_id or kind != 0:
            raise RuntimeError("Unexpected RCON response")
        return response

    def close(self):
        self.connection.close()


def varint(value):
    value &= 0xffffffff
    result = bytearray()
    while True:
        byte = value & 127
        value >>= 7
        result.append(byte | (128 if value else 0))
        if not value:
            return bytes(result)


def read_varint(connection):
    result = 0
    for shift in range(0, 35, 7):
        byte = read_exact(connection, 1)[0]
        result |= (byte & 127) << shift
        if not byte & 128:
            return result
    raise RuntimeError("VarInt exceeds five bytes")


def status_ping(port):
    with socket.create_connection(("127.0.0.1", port), timeout=10) as connection:
        host = b"127.0.0.1"
        handshake = b"\x00" + varint(0) + varint(len(host)) + host + struct.pack(">H", port) + b"\x01"
        connection.sendall(varint(len(handshake)) + handshake + b"\x01\x00")
        length = read_varint(connection)
        if not 1 <= length <= 1024 * 1024:
            raise RuntimeError("Invalid status packet size")
        import io
        packet = io.BytesIO(read_exact(connection, length))
        class Stream:
            def recv(self, count):
                return packet.read(count)
        stream = Stream()
        if read_varint(stream) != 0:
            raise RuntimeError("Unexpected status packet ID")
        status = json.loads(read_exact(stream, read_varint(stream)))
        if status["version"]["name"] != GAME:
            raise RuntimeError("Unexpected Minecraft version in status response")
        payload = struct.pack(">q", time.monotonic_ns())
        start = time.perf_counter()
        connection.sendall(b"\x09\x01" + payload)
        if read_varint(connection) != 9 or read_exact(connection, 9) != b"\x01" + payload:
            raise RuntimeError("Status ping echo mismatch")
        return {"version": status["version"], "loopback_ping_ms": (time.perf_counter() - start) * 1000}


def unused_port():
    with socket.socket() as connection:
        connection.bind(("127.0.0.1", 0))
        return connection.getsockname()[1]


class Server:
    def __init__(self, java, directory, launcher, rcon_port, password, log):
        self.java, self.directory, self.launcher = java, directory, launcher
        self.rcon_port, self.password, self.log = rcon_port, password, log
        self.process = self.rcon = None

    def __enter__(self):
        self.directory.mkdir(parents=True, exist_ok=True)
        self.log.parent.mkdir(parents=True, exist_ok=True)
        self.log_stream = self.log.open("w", encoding="utf-8")
        started = time.perf_counter()
        self.process = subprocess.Popen([self.java, "-Xms512M", "-Xmx2G", "-jar", str(self.launcher), "nogui"],
                                        cwd=self.directory, stdout=subprocess.PIPE, stderr=subprocess.STDOUT,
                                        text=True, encoding="utf-8", errors="replace")
        def record():
            for line in self.process.stdout:
                self.log_stream.write(line)
                self.log_stream.flush()
        self.reader = threading.Thread(target=record, daemon=True)
        self.reader.start()
        deadline = time.monotonic() + 240
        try:
            while time.monotonic() < deadline:
                if self.process.poll() is not None:
                    raise RuntimeError("Server stopped during startup: " + self.log.read_text()[-4000:])
                try:
                    self.rcon = Rcon(self.rcon_port, self.password)
                    self.rcon.command("list")
                    self.startup_seconds = time.perf_counter() - started
                    return self
                except (OSError, ConnectionError):
                    if self.rcon is not None:
                        self.rcon.close()
                        self.rcon = None
                    time.sleep(0.5)
            raise TimeoutError("Server startup timed out")
        except BaseException:
            try:
                self.close()
            except Exception:
                pass
            raise

    def __exit__(self, exception_type, *_):
        if exception_type is None:
            self.close()
        else:
            try:
                self.close()
            except Exception:
                pass

    def close(self):
        if self.process is not None:
            if self.process.poll() is None and self.rcon is not None:
                try:
                    self.rcon.command("stop")
                except (OSError, ConnectionError):
                    pass
            try:
                self.process.wait(timeout=40)
            except subprocess.TimeoutExpired:
                self.process.terminate()
                try:
                    self.process.wait(timeout=8)
                except subprocess.TimeoutExpired:
                    self.process.kill()
                    self.process.wait()
                raise RuntimeError("Server required forced shutdown")
            finally:
                if self.rcon is not None:
                    self.rcon.close()
                self.reader.join(timeout=3)
                self.process.stdout.close()
                self.log_stream.close()
            if self.process.returncode:
                raise RuntimeError(f"Server exited with {self.process.returncode}: {self.log}")

    def command(self, command):
        return self.rcon.command(command)

    def wait_loaded(self, x, z, side):
        conditions = [f"if loaded {x + 16 * dx} 64 {z + 16 * dz}"
                      for dx in range(side) for dz in range(side)]
        # Minecraft's RCON input buffer is small; keep each readiness query bounded.
        commands = ["execute " + " ".join(conditions[i:i + 16]) + " run seed"
                    for i in range(0, len(conditions), 16)]
        deadline = time.monotonic() + 180
        while time.monotonic() < deadline:
            if all(str(SEED) in self.command(command) for command in commands):
                return
            time.sleep(0.2)
        raise TimeoutError("Target chunks did not become fully loaded")


def run_profile(args, cache, profile, repeat, jar):
    name = f"{profile}-{repeat}"
    directory = args.output / "worlds" / name
    if directory.exists():
        raise RuntimeError("Fresh-world path already exists; choose a new output directory")
    directory.mkdir(parents=True)
    port, rcon_port = unused_port(), unused_port()
    while port == rcon_port:
        rcon_port = unused_port()
    password = secrets.token_urlsafe(24)
    properties = {"server-ip": "127.0.0.1", "server-port": port, "enable-rcon": "true",
                  "rcon.port": rcon_port, "rcon.password": password, "online-mode": "false",
                  "enable-status": "true", "view-distance": 4, "simulation-distance": 4,
                  "level-seed": SEED, "spawn-protection": 0, "max-tick-time": 120000,
                  "pause-when-empty-seconds": 0, "sync-chunk-writes": "true"}
    (directory / "server.properties").write_text("".join(f"{key}={value}\n" for key, value in properties.items()))
    (directory / "eula.txt").write_text("eula=true\n")
    for folder in ("libraries", "versions"):
        shared = cache / folder
        shared.mkdir(exist_ok=True)
        (directory / folder).symlink_to(shared, target_is_directory=True)
    launcher = cache / "server.jar"
    if profile != "vanilla":
        launcher = cache / FABRIC_LAUNCHER
        (directory / "fabric-server-launcher.properties").write_text(f"serverJar={cache / 'server.jar'}\n")
        mods = directory / "mods"
        mods.mkdir()
        shutil.copy2(cache / "fabric-api.jar", mods / "fabric-api.jar")
        if profile == "plutonium":
            shutil.copy2(jar, mods / "plutonium.jar")
    log = args.output / "logs" / f"{name}.log"
    result = {"profile": profile, "repeat": repeat, "seed": SEED, "target_chunks": 64}
    with Server(args.java, directory, launcher, rcon_port, password, log) as server:
        if profile != "vanilla" and f"Loading Minecraft {GAME} with Fabric Loader {LOADER}" not in log.read_text():
            raise RuntimeError("Observed Fabric Loader does not match the pinned runtime")
        result["startup_seconds"] = server.startup_seconds
        result["status_ping"] = status_ping(port)
        server.command("forceload add 8000 8000 8016 8016")
        server.wait_loaded(8000, 8000, 2)
        time.sleep(1)
        response = server.command("jfr start")
        if "profiling started" not in response:
            raise RuntimeError("JFR recording did not start: " + response)
        start = time.perf_counter()
        server.command("forceload add 16000 16000 16112 16112")
        server.wait_loaded(16000, 16000, 8)
        result["generation_seconds"] = time.perf_counter() - start
        if "profiling stopped" not in server.command("jfr stop"):
            raise RuntimeError("JFR recording did not stop")
        server.command("setblock 16000 200 16000 minecraft:gold_block")
        start = time.perf_counter()
        if "Saved" not in server.command("save-all flush"):
            raise RuntimeError("World save failed")
        result["save_seconds"] = time.perf_counter() - start
        status_path = Path(f"/proc/{server.process.pid}/status")
        if status_path.exists():
            result["peak_rss_kib"] = next(int(line.split()[1]) for line in status_path.read_text().splitlines()
                                          if line.startswith("VmHWM:"))
    if profile == "plutonium":
        config_file = directory / "config/plutonium.json"
        config_before = config_file.read_bytes()
        config = json.loads(config_before)
        if config["experimental"] or any(config["modules"].values()):
            raise RuntimeError("Unexpected active configuration preferences")
        if "Plutonium foundation initialized" not in log.read_text():
            raise RuntimeError("Plutonium initializer was not observed")
        result["initializer_verified"] = True
        if repeat == 1:
            reload_log = args.output / "logs" / f"{name}-reload.log"
            with Server(args.java, directory, launcher, rcon_port, password, reload_log) as server:
                server.wait_loaded(16000, 16000, 8)
                response = server.command("execute if block 16000 200 16000 minecraft:gold_block run seed")
                if str(SEED) not in response:
                    raise RuntimeError("Saved block did not survive world reload")
            if config_file.read_bytes() != config_before:
                raise RuntimeError("Existing configuration changed on reload")
            result["save_reload_verified"] = True
    recordings = list((directory / "debug").glob("*.jfr"))
    if not recordings:
        raise RuntimeError("JFR recording missing")
    profile_directory = args.output / "profiles"
    profile_directory.mkdir(exist_ok=True)
    for index, recording in enumerate(recordings):
        shutil.copy2(recording, profile_directory / f"{name}-{index}.jfr")
    print(json.dumps(result), flush=True)
    return result


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--java", default="java")
    parser.add_argument("--jar", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--cache", type=Path, help="Optional reusable downloaded runtime directory")
    parser.add_argument("--profiles", nargs="+", choices=["vanilla", "fabric", "plutonium"],
                        default=["vanilla", "fabric", "plutonium"])
    parser.add_argument("--repeats", type=int, choices=range(1, 6), default=3)
    parser.add_argument("--accept-eula", action="store_true", help="Accept Minecraft EULA for isolated test worlds")
    args = parser.parse_args()
    if not args.accept_eula:
        parser.error("The server suite requires --accept-eula (https://www.minecraft.net/eula)")
    args.output = args.output.resolve()
    args.jar = args.jar.resolve()
    try:
        create_output(args.output)
    except ValueError as error:
        parser.error(str(error))
    cache = args.cache.resolve() if args.cache else args.output / "runtime"
    cache.mkdir(parents=True, exist_ok=True)
    provenance = prepare(cache)
    results = []
    environment = {"platform": platform.platform(), "machine": platform.machine(), "logical_cpus": os.cpu_count(),
                   "java": subprocess.check_output([args.java, "-version"], stderr=subprocess.STDOUT, text=True).strip(),
                   "git_sha": os.environ.get("GITHUB_SHA", "local"), "game": GAME, "loader": LOADER,
                   "installer": INSTALLER,
                   "fabric_api": API, "jar_sha256": hashlib.sha256(args.jar.read_bytes()).hexdigest(),
                   "downloads_sha256": provenance, "heap": "-Xms512M -Xmx2G", "poll_interval_seconds": 0.2}
    try:
        for repeat in range(1, args.repeats + 1):
            offset = (repeat - 1) % len(args.profiles)
            profiles = args.profiles[offset:] + args.profiles[:offset]
            for profile in profiles:
                results.append(run_profile(args, cache, profile, repeat, args.jar))
                (args.output / "results.json").write_text(json.dumps({"environment": environment, "runs": results}, indent=2))
    finally:
        (args.output / "results.json").write_text(json.dumps({"environment": environment, "runs": results}, indent=2))
    summary = {profile: {"generation_seconds_median": statistics.median(r["generation_seconds"] for r in results if r["profile"] == profile),
                         "generation_seconds_min": min(r["generation_seconds"] for r in results if r["profile"] == profile),
                         "generation_seconds_max": max(r["generation_seconds"] for r in results if r["profile"] == profile)}
               for profile in args.profiles}
    (args.output / "summary.json").write_text(json.dumps(summary, indent=2))
    print(json.dumps({"summary": summary}), flush=True)


if __name__ == "__main__":
    main()
