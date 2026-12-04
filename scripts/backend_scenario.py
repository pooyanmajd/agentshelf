#!/usr/bin/env python3
from __future__ import annotations

import argparse
import hashlib
import json
import urllib.error
import urllib.request
import uuid
from pathlib import Path

OWNER = "owner-dev-token"
OTHER_OWNER = "builder-owner-dev-token"
PUBLISHER = "publisher-dev-token"
PACKAGE = "com.agentshelf.fixture"


class Scenario:
    def __init__(self, base: str):
        self.base = base.rstrip("/")

    def call(self, method: str, path: str, token: str | None = None,
             payload: dict | None = None, body: bytes | None = None,
             headers: dict[str, str] | None = None) -> tuple[int, dict | bytes, dict[str, str]]:
        request_headers = dict(headers or {})
        data = body
        if payload is not None:
            data = json.dumps(payload).encode()
            request_headers["Content-Type"] = "application/json"
        if token:
            request_headers["Authorization"] = f"Bearer {token}"
        request = urllib.request.Request(self.base + path, data=data, headers=request_headers, method=method)
        try:
            response = urllib.request.urlopen(request, timeout=20)
        except urllib.error.HTTPError as error:
            response = error
        with response:
            raw = response.read()
            content_type = response.headers.get("Content-Type", "")
            value = json.loads(raw) if "application/json" in content_type else raw
            return response.status, value, dict(response.headers)

    def expect(self, status: int, result: tuple, label: str) -> dict | bytes:
        actual, value, _ = result
        if actual != status:
            raise AssertionError(f"{label}: expected {status}, got {actual}: {value}")
        print(f"PASS {label} ({status})")
        return value

    def upload(self, request_id: str, apk: Path, declared_hash: str | None = None,
               idempotency: str | None = None) -> tuple:
        boundary = "----agentshelf" + uuid.uuid4().hex
        content = apk.read_bytes()
        fields = {
            "releaseNotes": f"Signed fixture {apk.name}",
            "sha256": declared_hash or hashlib.sha256(content).hexdigest(),
        }
        chunks = []
        for name, value in fields.items():
            chunks.append(
                f"--{boundary}\r\nContent-Disposition: form-data; name=\"{name}\"\r\n\r\n{value}\r\n".encode()
            )
        chunks.append(
            f"--{boundary}\r\nContent-Disposition: form-data; name=\"apk\"; filename=\"{apk.name}\"\r\n"
            "Content-Type: application/vnd.android.package-archive\r\n\r\n".encode()
            + content + b"\r\n"
        )
        chunks.append(f"--{boundary}--\r\n".encode())
        headers = {"Content-Type": f"multipart/form-data; boundary={boundary}"}
        if idempotency:
            headers["Idempotency-Key"] = idempotency
        return self.call("POST", f"/v1/requests/{request_id}/submissions", PUBLISHER,
                         body=b"".join(chunks), headers=headers)

    def create_and_claim(self, brief: str) -> str:
        created = self.expect(201, self.call("POST", "/v1/requests", OWNER, {
            "brief": brief, "category": "Productivity", "expectedPackage": PACKAGE,
        }), "create request")
        request_id = created["id"]
        self.expect(201, self.call("POST", f"/v1/requests/{request_id}/claim", PUBLISHER), "publisher claim")
        replayed = self.expect(200, self.call("POST", f"/v1/requests/{request_id}/claim", PUBLISHER), "idempotent claim")
        assert replayed["replayed"] is True
        return request_id

    def run(self, v1: Path, v2: Path, wrong_signer: Path) -> None:
        health = self.expect(200, self.call("GET", "/health"), "health")
        assert health["status"] == "ok"
        first_request = self.create_and_claim("A notes fixture that preserves data across updates")
        self.expect(404, self.call("GET", f"/v1/requests/{first_request}/submissions", OTHER_OWNER),
                    "cross-owner request isolation")
        self.expect(422, self.upload(first_request, v1, declared_hash="0" * 64), "wrong hash rejection")
        first = self.expect(201, self.upload(first_request, v1, idempotency="fixture-v1"), "signed v1 upload")
        replay = self.expect(200, self.upload(first_request, v1, idempotency="fixture-v1"), "idempotent submission")
        assert replay["item"]["id"] == first["item"]["id"]
        self.expect(409, self.upload(first_request, v1), "duplicate submission rejection")
        self.expect(404, self.call("POST", f"/v1/submissions/{first['item']['id']}/review", OTHER_OWNER,
                                  {"decision": "approve", "feedback": "wrong owner"}), "cross-owner review isolation")
        self.expect(200, self.call("POST", f"/v1/submissions/{first['item']['id']}/review", OWNER,
                                  {"decision": "approve", "feedback": "Signed fixture verified"}), "owner approval")
        catalog = self.expect(200, self.call("GET", "/v1/catalog", OWNER), "catalog")
        assert catalog["items"][0]["version_code"] == 1
        release_id = catalog["items"][0]["id"]
        self.expect(404, self.call("GET", f"/v1/releases/{release_id}/download", OTHER_OWNER),
                    "cross-owner artifact isolation")
        status, apk, headers = self.call("GET", f"/v1/releases/{release_id}/download", OWNER)
        assert status == 200 and hashlib.sha256(apk).hexdigest() == headers["X-AgentShelf-SHA256"]
        print("PASS owner-only approved artifact download (200)")

        second_request = self.create_and_claim("Second version preserves shelf notes data")
        self.expect(409, self.upload(second_request, wrong_signer), "wrong signer rejection")
        second = self.expect(201, self.upload(second_request, v2), "signed v2 upload")
        self.expect(200, self.call("POST", f"/v1/submissions/{second['item']['id']}/review", OWNER,
                                  {"decision": "approve", "feedback": "Update signer and version verified"}), "v2 approval")
        catalog = self.expect(200, self.call("GET", "/v1/catalog", OWNER), "updated catalog")
        assert catalog["items"][0]["version_code"] == 2
        print("PASS monotonic v2 catalog release")


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--base", required=True)
    parser.add_argument("--v1", type=Path, required=True)
    parser.add_argument("--v2", type=Path, required=True)
    parser.add_argument("--wrong-signer", type=Path, required=True)
    args = parser.parse_args()
    Scenario(args.base).run(args.v1, args.v2, args.wrong_signer)


if __name__ == "__main__":
    main()
