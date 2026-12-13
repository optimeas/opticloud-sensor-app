#!/usr/bin/env python3
# SPDX-License-Identifier: MIT
"""Checks an optiCLOUD server against the interfaces optiCLOUD Sensor uses.

It goes through the steps of the app as this specification describes them: sign-in (sign-in.md), project and device,
binding, favorites and dashboards (favorites.md), a note (journal.md), renewing the session, and the device connection
over MQTT with its messages (connection.md, messages.md). At the end it reads back through the REST interface what it
sent as a device, because a server can acknowledge data that it then does not store.

It creates a device "optiCLOUD Sensor Check <time>" of the type "optiCLOUD Sensor App" in the project of the session
and deletes it at the end; with --keep the device stays. With --note it also writes a note to the device; notes
cannot be deleted one by one.

Usage:
  check-server.py https://opticloud.example.com user@example.com [--tenant NAME] [--project NAME] [--keep] [--note]

The password is read from the environment variable OPTICLOUD_PASSWORD, from the macOS keychain with --keychain SERVICE,
or asked for. A code for two-factor sign-in is asked for. The script prints no password, token, or access token.

Needs Python 3.9 or newer and nothing else. The exit code is 0 when every step passed, 1 when a step failed, and 2
when the check could not start (wrong arguments, no password, sign-in refused).

Besides the interfaces of the app, it uses these interfaces of optiCLOUD to look at the result:
- GET /api/plugins/telemetry/DEVICE/<id>/values/timeseries?keys=…&startTs=…&endTs=…&limit=… for the telemetry
- GET /api/plugins/telemetry/DEVICE/<id>/values/attributes/CLIENT_SCOPE for the client attributes
- GET /api/ruleChains?limit=…&page=… to tell whether the tenant has a rule chain when data is missing
- DELETE /api/device/<id> to remove its device
"""

import argparse
import base64
import getpass
import json
import os
import socket
import ssl
import struct
import subprocess
import sys
import time
import urllib.error
import urllib.parse
import urllib.request
import uuid

DEVICE_TYPE = "optiCLOUD Sensor App"
BINDING_KEY = "sensorAppInstallation"
MQTT_PORT = 8883
TOPIC = "v2/json/devices/me/"
SUBSCRIPTIONS = [TOPIC + "attributes", TOPIC + "attributes/response/+", TOPIC + "rpc/request/+"]
ANSWER_TIMEOUT = 10
READ_BACK_TIMEOUT = 20


class CheckFailed(Exception):
    pass


def stop(message):
    """Ends the check before it could start."""
    print(message, file=sys.stderr)
    sys.exit(2)


# MARK: REST

class Server:
    def __init__(self, address):
        self.address = address.rstrip("/")
        self.token = None
        self.refresh_token = None

    def request(self, method, path, body=None, query=None, session=True):
        url = self.address + path
        if query:
            url += "?" + urllib.parse.urlencode(query)
        data = json.dumps(body).encode() if body is not None else None
        req = urllib.request.Request(url, data=data, method=method)
        req.add_header("Accept", "application/json")
        if data is not None:
            req.add_header("Content-Type", "application/json")
        if session and self.token:
            req.add_header("X-Authorization", "Bearer " + self.token)
        try:
            with urllib.request.urlopen(req, timeout=30) as resp:
                text = resp.read().decode()
                return resp.status, json.loads(text) if text.strip() else None
        except urllib.error.HTTPError as error:
            text = error.read().decode(errors="replace")
            try:
                return error.code, json.loads(text)
            except ValueError:
                return error.code, text[:200]

    def expect(self, method, path, body=None, query=None, session=True):
        status, answer = self.request(method, path, body, query, session)
        if not 200 <= status < 300:
            raise CheckFailed(f"{method} {path}: status {status}: {describe_error(answer)}")
        return answer

    def take_tokens(self, answer):
        if not isinstance(answer, dict) or not answer.get("token") or not answer.get("refreshToken"):
            raise CheckFailed("the answer has no token pair")
        self.token, self.refresh_token = answer["token"], answer["refreshToken"]

    def claims(self):
        payload = self.token.split(".")[1]
        return json.loads(base64.urlsafe_b64decode(payload + "=" * (-len(payload) % 4)))


def describe_error(answer):
    if isinstance(answer, dict):
        parts = [str(answer.get(k)) for k in ("errorCode", "message") if answer.get(k) is not None]
        return " ".join(parts) or json.dumps(answer)[:200]
    return str(answer)[:200]


def entity_id(value):
    """An identifier is an object with the member id, or a plain string (sign-in.md)."""
    return value["id"] if isinstance(value, dict) else value


# MARK: MQTT 3.1.1, as much as the app uses

def encode_string(text):
    data = text.encode()
    return struct.pack("!H", len(data)) + data


def encode_length(length):
    out = bytearray()
    while True:
        byte, length = length % 128, length // 128
        out.append(byte | (0x80 if length else 0))
        if not length:
            return bytes(out)


class Device:
    def __init__(self, host, port, access_token):
        context = ssl.create_default_context()
        raw = socket.create_connection((host, port), timeout=ANSWER_TIMEOUT)
        self.sock = context.wrap_socket(raw, server_hostname=host)
        self.packet_id = 0
        self.received = []
        client_id = str(uuid.uuid4())
        # Clean session, user name only, keep alive 60 seconds (connection.md).
        body = encode_string("MQTT") + bytes([4, 0x82]) + struct.pack("!H", 60)
        body += encode_string(client_id) + encode_string(access_token)
        self.send(0x10, body)
        kind, payload = self.read()
        if kind != 0x20 or len(payload) < 2:
            raise CheckFailed("no CONNACK")
        if payload[1] != 0:
            reasons = {4: "bad user name or password", 5: "not authorized", 3: "server unavailable"}
            raise CheckFailed("connect refused: " + reasons.get(payload[1], f"code {payload[1]}"))

    def send(self, header, body):
        self.sock.sendall(bytes([header]) + encode_length(len(body)) + body)

    def read_exactly(self, count):
        data = b""
        while len(data) < count:
            chunk = self.sock.recv(count - len(data))
            if not chunk:
                raise CheckFailed("the server closed the connection")
            data += chunk
        return data

    def read(self):
        """Reads one packet and returns its type and body; the flags of the header go to last_flags."""
        header = self.read_exactly(1)[0]
        length, shift = 0, 0
        while True:
            byte = self.read_exactly(1)[0]
            length += (byte & 0x7F) << shift
            shift += 7
            if not byte & 0x80:
                break
        self.last_flags = header & 0x0F
        return header & 0xF0, self.read_exactly(length)

    def next_id(self):
        self.packet_id = self.packet_id % 65535 + 1
        return self.packet_id

    def wait_for(self, kind, packet_id=None, timeout=ANSWER_TIMEOUT):
        """Reads packets until one of this kind (and identifier) arrives; keeps publishes from the server."""
        deadline = time.monotonic() + timeout
        while True:
            remaining = deadline - time.monotonic()
            if remaining <= 0:
                raise CheckFailed(f"no answer within {timeout} seconds")
            self.sock.settimeout(remaining)
            try:
                got, body = self.read()
            except socket.timeout:
                raise CheckFailed(f"no answer within {timeout} seconds")
            if got == 0x30:
                self.take_publish(body)
                continue
            if got == kind and (packet_id is None or struct.unpack("!H", body[:2])[0] == packet_id):
                return body

    def take_publish(self, body):
        qos = (self.last_flags >> 1) & 0x03
        length = struct.unpack("!H", body[:2])[0]
        topic = body[2:2 + length].decode()
        rest = body[2 + length:]
        if qos:
            self.send(0x40, rest[:2])
            rest = rest[2:]
        self.received.append((topic, rest))

    def subscribe(self, filters):
        packet_id = self.next_id()
        body = struct.pack("!H", packet_id) + b"".join(encode_string(f) + bytes([1]) for f in filters)
        self.send(0x82, body)
        codes = self.wait_for(0x90, packet_id)[2:]
        refused = [f for f, code in zip(filters, codes) if code == 0x80]
        if refused:
            raise CheckFailed("subscription refused: " + ", ".join(refused))

    def publish(self, topic, payload):
        """Publishes with QoS 1 and waits for the PUBACK (messages.md)."""
        packet_id = self.next_id()
        data = json.dumps(payload, separators=(",", ":")).encode()
        self.send(0x32, encode_string(topic) + struct.pack("!H", packet_id) + data)
        self.wait_for(0x40, packet_id)

    def wait_for_message(self, topic, timeout=ANSWER_TIMEOUT):
        deadline = time.monotonic() + timeout
        while True:
            for item in self.received:
                if item[0] == topic:
                    self.received.remove(item)
                    return json.loads(item[1].decode())
            remaining = deadline - time.monotonic()
            if remaining <= 0:
                raise CheckFailed(f"nothing on {topic} within {timeout} seconds")
            self.sock.settimeout(remaining)
            try:
                got, body = self.read()
            except socket.timeout:
                continue
            if got == 0x30:
                self.take_publish(body)

    def close(self):
        try:
            self.send(0xE0, b"")
            self.sock.close()
        except OSError:
            pass


# MARK: The check

class Check:
    def __init__(self):
        self.failures = 0

    def step(self, name, action):
        try:
            result = action()
        except CheckFailed as error:
            self.failures += 1
            print(f"FAIL  {name}: {error}")
            return None
        except (OSError, ValueError, KeyError, TypeError, IndexError) as error:
            self.failures += 1
            print(f"FAIL  {name}: {type(error).__name__}: {error}")
            return None
        print(f"OK    {name}")
        return result if result is not None else True


def note(text):
    print(f"      {text}")


def read_password(args):
    if os.environ.get("OPTICLOUD_PASSWORD"):
        return os.environ["OPTICLOUD_PASSWORD"]
    if args.keychain:
        result = subprocess.run(
            ["security", "find-generic-password", "-s", args.keychain, "-a", args.email, "-w"],
            capture_output=True, text=True,
        )
        if result.returncode != 0:
            stop(f"No password for {args.email} in the keychain item {args.keychain}.")
        return result.stdout.rstrip("\n")
    try:
        return getpass.getpass(f"Password for {args.email}: ")
    except EOFError:
        stop("No password: set OPTICLOUD_PASSWORD or use --keychain.")


def sign_in(server, args, password):
    status, roles = server.request("POST", "/api/noauth/authorization",
                                   {"username": args.email, "password": password}, session=False)
    if status != 200:
        stop(f"Sign-in refused: status {status}: {describe_error(roles)}")
    usable = [r for r in roles if r.get("enabled") and r.get("tenant")]
    print(f"OK    roles: {len(roles)}, usable: " + ", ".join(r["tenant"]["name"] for r in usable))
    if args.tenant:
        usable = [r for r in usable if r["tenant"]["name"] == args.tenant]
    if len(usable) != 1:
        stop("Choose one tenant with --tenant." if usable else "No usable role in this tenant.")
    role = usable[0]
    answer = server.expect("POST", "/api/auth/login",
                           {"username": args.email, "password": password,
                            "authorityId": entity_id(role["authorityId"])}, session=False)
    if answer.get("twoFactorRequired"):
        try:
            code = input(f"Code sent to {answer.get('twoFactorEmail')}: ").strip()
        except EOFError:
            stop("Two-factor sign-in needs a code; run the check in a terminal.")
        answer = server.expect("POST", "/api/noauth/2fa/verify",
                               {"twoFactorToken": answer["twoFactorToken"], "code": code}, session=False)
    server.take_tokens(answer)
    print(f"OK    signed in to tenant {role['tenant']['name']} as {role.get('authority')}")


def find_project(projects, name):
    for project in projects:
        if project.get("name") == name:
            return project
        found = find_project(project.get("children") or [], name)
        if found:
            return found
    return None


def main():
    parser = argparse.ArgumentParser(description="Checks an optiCLOUD server against the interfaces of optiCLOUD Sensor.")
    parser.add_argument("address", help="address of the web application, https://…")
    parser.add_argument("email", help="e-mail address of the user")
    parser.add_argument("--tenant", help="name of the tenant, when the user has several")
    parser.add_argument("--project", help="name of the project; default: the default project of the role")
    parser.add_argument("--keychain", metavar="SERVICE", help="read the password from this macOS keychain item")
    parser.add_argument("--keep", action="store_true", help="keep the device that the check creates")
    parser.add_argument("--note", action="store_true", help="also write a note to the device")
    args = parser.parse_args()
    if not args.address.startswith("https://"):
        stop("The address must start with https://.")

    server = Server(args.address)
    check = Check()
    sign_in(server, args, read_password(args))

    claims = server.claims()
    user_id = claims.get("userId")
    check.step("roles of the session", lambda: server.expect("GET", f"/api/auth/user/{user_id}/authorities"))
    projects = check.step("enabled projects", lambda: server.expect("GET", "/api/projects/enabled")) or []
    if args.project:
        project = find_project(projects, args.project)
        if not project:
            stop(f"No project {args.project}.")
        check.step("select project", lambda: server.take_tokens(
            server.expect("POST", f"/api/auth/selectProject/{entity_id(project['id'])}")))
        claims = server.claims()
    project_id = claims.get("projectId")
    note(f"project of the session: {project_id}")

    def list_devices():
        answer = server.expect("GET", "/api/devices", query={"projectId": project_id, "limit": 100, "page": 0})
        note(f"{len(answer['data'])} device(s) on the first page, hasNext {answer['hasNext']}")
    check.step("list devices", list_devices)

    name = f"optiCLOUD Sensor Check {time.strftime('%Y-%m-%d %H:%M:%S')}"
    device = check.step("create device", lambda: server.expect("POST", "/api/devices",
                                                               {"name": name, "type": DEVICE_TYPE}))
    if not device:
        return finish(check)
    device_id = entity_id(device["id"])
    note(f"{name} ({device_id}), type {device.get('type')}")

    try:
        run_device_steps(server, check, device_id, args, claims)
    finally:
        if args.keep:
            note(f"device kept: {name}")
        else:
            check.step("delete device", lambda: server.expect("DELETE", f"/api/device/{device_id}"))
    return finish(check)


def run_device_steps(server, check, device_id, args, claims):
    def read_credentials():
        answer = server.expect("GET", f"/api/device/{device_id}/credentials")
        if answer.get("credentialsType") != "ACCESS_TOKEN" or not answer.get("credentialsId"):
            raise CheckFailed(f"credentials of type {answer.get('credentialsType')}, not an access token")
        if answer.get("enabled") is False:
            raise CheckFailed("the device is blocked")
        return answer["credentialsId"]
    access_token = check.step("read access token", read_credentials)

    installation = str(uuid.uuid4())
    shared_path = f"/api/plugins/telemetry/DEVICE/{device_id}/values/attributes/SHARED_SCOPE"
    check.step("read shared attributes", lambda: server.expect("GET", shared_path))
    check.step("bind: write shared attribute", lambda: server.expect(
        "POST", f"/api/plugins/telemetry/DEVICE/{device_id}/attributes/SHARED_SCOPE", {BINDING_KEY: installation}))

    def binding_stored():
        if not any(a.get("key") == BINDING_KEY and a.get("value") == installation
                   for a in server.expect("GET", shared_path)):
            raise CheckFailed("the binding was not stored")
    check.step("binding stored", binding_stored)

    check.step("user with favorites", lambda: server.expect("GET", "/api/auth/user"))

    def dashboards():
        answer = server.expect("GET", "/api/dashboards",
                               query={"projectId": claims.get("projectId"), "limit": 100, "page": 0})
        note(f"{len(answer['data'])} dashboard(s)")
        if answer["data"]:
            server.expect("GET", f"/api/dashboard/info/{entity_id(answer['data'][0]['id'])}")
    check.step("dashboards", dashboards)

    if args.note:
        saved_at = int(time.time() * 1000)
        body = {
            "entityId": {"entityType": "DEVICE", "id": device_id},
            "tenantId": {"entityType": "TENANT", "id": claims.get("tenantId")},
            "projectId": {"entityType": "PROJECT", "id": claims.get("projectId")},
            "authorityDataId": {"entityType": "AUTHORITY_DATA", "id": claims.get("authorityDataId")},
            "name": "Server check",
            "text": "Written by check-server.py.",
            "status": "CREATED",
            "priority": "MEDIUM",
            "additionalInfo": {"source": DEVICE_TYPE, "savedAt": saved_at},
        }
        check.step("write note", lambda: server.expect("POST", "/api/notes", body))

    check.step("renew session", lambda: server.take_tokens(
        server.expect("POST", "/api/auth/token", {"refreshToken": server.refresh_token}, session=False)))

    if access_token:
        run_mqtt_steps(server, check, device_id, access_token, installation)


def run_mqtt_steps(server, check, device_id, access_token, installation):
    host = urllib.parse.urlparse(server.address).hostname
    now = int(time.time() * 1000)
    # An old sample, as from the offline queue, and current ones of every value type (messages.md, Telemetry).
    samples = [{"ts": now - 3_600_000, "values": {"checkNumber": 0}}]
    samples += [{"ts": now - 3000 + i * 1000, "values": {"checkNumber": i + 1, "checkFlag": i % 2 == 0,
                                                         "checkText": f"sample {i + 1}"}} for i in range(3)]
    client_attributes = {"appVersion": "check-server", "os": "check", "transmitting": False, "sendRate": 1}

    device = check.step(f"MQTT connect to {host}:{MQTT_PORT}", lambda: Device(host, MQTT_PORT, access_token))
    if not device:
        return
    try:
        check.step("subscribe", lambda: device.subscribe(SUBSCRIPTIONS))

        def request_binding():
            device.publish(TOPIC + "attributes/request/1",
                           {"sharedKeys": f"{BINDING_KEY},sendRate,sensors,dashboard"})
            answer = device.wait_for_message(TOPIC + "attributes/response/1")
            if (answer.get("shared") or {}).get(BINDING_KEY) != installation:
                raise CheckFailed(f"the answer does not hold the binding: {json.dumps(answer)[:200]}")
        check.step("attribute request answered with the binding", request_binding)
        check.step("publish client attributes", lambda: device.publish(TOPIC + "attributes", client_attributes))
        check.step("publish telemetry (4 samples, one an hour old)",
                   lambda: device.publish(TOPIC + "telemetry", samples))
    finally:
        device.close()

    def telemetry_stored():
        query = {"keys": "checkNumber,checkFlag,checkText", "startTs": now - 7_200_000, "endTs": now + 60_000,
                 "limit": 100}
        deadline = time.monotonic() + READ_BACK_TIMEOUT
        while True:
            answer = server.expect("GET", f"/api/plugins/telemetry/DEVICE/{device_id}/values/timeseries",
                                   query=query) or {}
            stamps = {int(p["ts"]) for p in answer.get("checkNumber", [])}
            if {s["ts"] for s in samples} <= stamps and answer.get("checkFlag") and answer.get("checkText"):
                return
            if time.monotonic() > deadline:
                found = ", ".join(f"{k}: {len(v)}" for k, v in answer.items()) or "nothing"
                raise CheckFailed(f"after {READ_BACK_TIMEOUT} seconds the server has {found} of 4 samples")
            time.sleep(2)
    stored = check.step("telemetry stored, also the old sample", telemetry_stored)

    def attributes_stored():
        deadline = time.monotonic() + READ_BACK_TIMEOUT
        while True:
            answer = server.expect("GET", f"/api/plugins/telemetry/DEVICE/{device_id}/values/attributes/CLIENT_SCOPE")
            keys = {a.get("key") for a in answer}
            if set(client_attributes) <= keys:
                return
            if time.monotonic() > deadline:
                raise CheckFailed(f"after {READ_BACK_TIMEOUT} seconds the client attributes are {sorted(keys)}")
            time.sleep(2)
    stored = check.step("client attributes stored", attributes_stored) and stored

    if not stored:
        status, chains = server.request("GET", "/api/ruleChains", query={"limit": 50, "page": 0})
        if status == 200 and isinstance(chains, list):
            roots = [c for c in chains if c.get("root")]
            note(f"the tenant has {len(chains)} rule chain(s), {len(roots)} of them root")
            if not roots:
                note("without a root rule chain optiCLOUD stores nothing that devices send")


def finish(check):
    print("ALL OK" if not check.failures else f"{check.failures} FAILED")
    return 0 if not check.failures else 1


if __name__ == "__main__":
    sys.exit(main())
