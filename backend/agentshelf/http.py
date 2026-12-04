from __future__ import annotations

import json
import hashlib
import os
import re
from email import policy
from email.parser import BytesParser
from http import HTTPStatus
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from typing import Any
from urllib.parse import urlparse

from .apk import ApkValidationError, MAX_APK_BYTES, validate_apk
from .store import Store

MAX_BODY_BYTES = MAX_APK_BYTES + 2 * 1024 * 1024
MAX_JSON_BODY_BYTES = 64 * 1024
PACKAGE_NAME = re.compile(r"[A-Za-z][A-Za-z0-9_]*(\.[A-Za-z][A-Za-z0-9_]*)+")


class ApiError(Exception):
    def __init__(self, status: int, code: str, message: str):
        super().__init__(message)
        self.status = status
        self.code = code
        self.message = message


def public_submission(row: dict[str, Any]) -> dict[str, Any]:
    hidden = {"apk_path", "publisher_id"}
    return {key: value for key, value in row.items() if key not in hidden}


def public_release(row: dict[str, Any]) -> dict[str, Any]:
    hidden = {"apk_path", "submission_id"}
    return {key: value for key, value in row.items() if key not in hidden}


def parse_multipart(content_type: str, body: bytes) -> tuple[dict[str, str], bytes | None]:
    if not content_type.startswith("multipart/form-data"):
        raise ApiError(415, "unsupported_media", "Expected multipart/form-data")
    message = BytesParser(policy=policy.default).parsebytes(
        f"Content-Type: {content_type}\r\nMIME-Version: 1.0\r\n\r\n".encode() + body
    )
    if not message.is_multipart():
        raise ApiError(400, "invalid_multipart", "Malformed multipart body")
    fields: dict[str, str] = {}
    apk: bytes | None = None
    for part in message.iter_parts():
        name = part.get_param("name", header="content-disposition")
        payload = part.get_payload(decode=True) or b""
        if name == "apk":
            apk = payload
        elif name:
            try:
                fields[name] = payload.decode("utf-8")
            except UnicodeDecodeError as exc:
                raise ApiError(400, "invalid_multipart", f"Field {name} is not UTF-8") from exc
    return fields, apk


class AgentShelfHandler(BaseHTTPRequestHandler):
    server: "AgentShelfServer"
    protocol_version = "HTTP/1.1"

    def log_message(self, fmt: str, *args: Any) -> None:
        if not self.server.quiet:
            super().log_message(fmt, *args)

    def _json(self, status: int, payload: dict[str, Any] | list[Any]) -> None:
        body = json.dumps(payload, separators=(",", ":")).encode()
        self.send_response(status)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Content-Length", str(len(body)))
        self.send_header("Cache-Control", "no-store")
        self.send_header("X-Content-Type-Options", "nosniff")
        self.end_headers()
        self.wfile.write(body)

    def _error(self, error: ApiError) -> None:
        self._json(error.status, {"error": {"code": error.code, "message": error.message}})

    def _body(self, limit: int = MAX_BODY_BYTES) -> bytes:
        try:
            length = int(self.headers.get("Content-Length", "0"))
        except ValueError as exc:
            raise ApiError(400, "invalid_length", "Invalid Content-Length") from exc
        if length < 0:
            raise ApiError(400, "invalid_length", "Invalid Content-Length")
        if length > limit:
            raise ApiError(413, "too_large", "Request body is too large")
        return self.rfile.read(length)

    def _json_body(self) -> dict[str, Any]:
        try:
            value = json.loads(self._body(MAX_JSON_BODY_BYTES) or b"{}")
        except json.JSONDecodeError as exc:
            raise ApiError(400, "invalid_json", "Request body is not valid JSON") from exc
        if not isinstance(value, dict):
            raise ApiError(400, "invalid_json", "Expected a JSON object")
        return value

    def _principal(self) -> tuple[str, dict[str, Any]]:
        auth = self.headers.get("Authorization", "")
        if not auth.startswith("Bearer "):
            raise ApiError(401, "authentication_required", "Bearer token required")
        token = auth[7:].strip()
        if not token:
            raise ApiError(401, "authentication_required", "Bearer token required")
        owner = self.server.store.owner_for_token(token)
        if owner:
            return "owner", owner
        publisher = self.server.store.publisher_for_token(token)
        if publisher:
            return "publisher", publisher
        raise ApiError(401, "invalid_token", "Token is invalid or revoked")

    def _owner(self) -> dict[str, Any]:
        role, principal = self._principal()
        if role != "owner":
            raise ApiError(403, "owner_required", "Owner token required")
        return principal

    def _publisher(self) -> dict[str, Any]:
        role, principal = self._principal()
        if role != "publisher":
            raise ApiError(403, "publisher_required", "Publisher token required")
        return principal

    def do_GET(self) -> None:
        try:
            path = urlparse(self.path).path
            if path == "/health":
                return self._json(200, {"status": "ok"})
            if path == "/v1/requests":
                owner = self._owner()
                return self._json(200, {"items": self.server.store.list_requests(owner["id"])})
            if path == "/v1/publisher/jobs":
                publisher = self._publisher()
                if "claim" not in publisher["scope"].split():
                    raise ApiError(403, "insufficient_scope", "Publisher token lacks claim scope")
                return self._json(200, {"items": self.server.store.publisher_jobs(publisher["id"])})
            if path == "/v1/reviews/pending":
                owner = self._owner()
                return self._json(200, {"items": [
                    public_submission(item) for item in self.server.store.pending_submissions(owner["id"])
                ]})
            if path == "/v1/catalog":
                owner = self._owner()
                return self._json(200, {"items": [
                    public_release(item) for item in self.server.store.catalog(owner["id"])
                ]})
            if path == "/v1/audit":
                owner = self._owner()
                return self._json(200, {"items": self.server.store.audit_events(owner["id"])})
            request_match = re.fullmatch(r"/v1/requests/([^/]+)/submissions", path)
            if request_match:
                owner = self._owner()
                try:
                    rows = self.server.store.submissions_for_request(request_match.group(1), owner["id"])
                except KeyError as exc:
                    raise ApiError(404, "not_found", "Request not found") from exc
                return self._json(200, {"items": [public_submission(row) for row in rows]})
            release_match = re.fullmatch(r"/v1/releases/([^/]+)/download", path)
            if release_match:
                owner = self._owner()
                try:
                    release = self.server.store.release_for_download(release_match.group(1), owner["id"])
                except KeyError as exc:
                    raise ApiError(404, "not_found", "Release not found") from exc
                apk = Path(release["apk_path"])
                if not apk.exists():
                    raise ApiError(410, "artifact_missing", "Release artifact is unavailable")
                data = apk.read_bytes()
                self.send_response(200)
                self.send_header("Content-Type", "application/vnd.android.package-archive")
                self.send_header("Content-Length", str(len(data)))
                self.send_header("Content-Disposition", f'attachment; filename="{release["package_name"]}-{release["version_code"]}.apk"')
                self.send_header("X-AgentShelf-SHA256", release["sha256"])
                self.send_header("X-AgentShelf-Package", release["package_name"])
                self.send_header("Cache-Control", "private, no-store")
                self.end_headers()
                self.wfile.write(data)
                return
            raise ApiError(404, "not_found", "Route not found")
        except ApiError as error:
            self._error(error)
        except Exception:
            self._json(500, {"error": {"code": "internal_error", "message": "Internal server error"}})

    def do_POST(self) -> None:
        try:
            path = urlparse(self.path).path
            if path == "/v1/requests":
                owner = self._owner()
                payload = self._json_body()
                brief = str(payload.get("brief", "")).strip()
                if not brief:
                    raise ApiError(400, "invalid_request", "A brief is required")
                if len(brief) > 1000:
                    raise ApiError(400, "invalid_request", "The brief must be 1000 characters or fewer")
                category = str(payload["category"]).strip() if payload.get("category") else None
                expected_package = str(payload["expectedPackage"]).strip() if payload.get("expectedPackage") else None
                if category and len(category) > 80:
                    raise ApiError(400, "invalid_request", "The category must be 80 characters or fewer")
                if expected_package and (
                    len(expected_package) > 255 or not PACKAGE_NAME.fullmatch(expected_package)
                ):
                    raise ApiError(400, "invalid_request", "expectedPackage is not a valid Android package name")
                return self._json(201, self.server.store.create_request(owner["id"], brief, category, expected_package))
            claim_match = re.fullmatch(r"/v1/requests/([^/]+)/claim", path)
            if claim_match:
                publisher = self._publisher()
                try:
                    request, replayed = self.server.store.claim(claim_match.group(1), publisher)
                except KeyError as exc:
                    raise ApiError(404, "not_found", "Request not found") from exc
                except PermissionError as exc:
                    raise ApiError(403, "insufficient_scope", str(exc)) from exc
                except ValueError as exc:
                    raise ApiError(409, "claim_conflict", str(exc)) from exc
                return self._json(200 if replayed else 201, {"item": request, "replayed": replayed})
            cancel_match = re.fullmatch(r"/v1/requests/([^/]+)/cancel", path)
            if cancel_match:
                owner = self._owner()
                try:
                    request = self.server.store.cancel_request(cancel_match.group(1), owner["id"])
                except KeyError as exc:
                    raise ApiError(404, "not_found", "Request not found") from exc
                except ValueError as exc:
                    raise ApiError(409, "cannot_cancel", str(exc)) from exc
                return self._json(200, request)
            submit_match = re.fullmatch(r"/v1/requests/([^/]+)/submissions", path)
            if submit_match:
                publisher = self._publisher()
                fields, apk_bytes = parse_multipart(self.headers.get("Content-Type", ""), self._body())
                if apk_bytes is None:
                    raise ApiError(400, "missing_apk", "An apk file field is required")
                if fields.get("sha256") and fields["sha256"].lower() != hashlib.sha256(apk_bytes).hexdigest():
                    raise ApiError(422, "digest_mismatch", "Declared SHA-256 does not match the uploaded APK")
                release_notes = fields.get("releaseNotes", "").strip()
                if len(release_notes) > 4000:
                    raise ApiError(400, "invalid_submission", "Release notes must be 4000 characters or fewer")
                idempotency_key = self.headers.get("Idempotency-Key")
                if idempotency_key is not None:
                    idempotency_key = idempotency_key.strip() or None
                if idempotency_key and len(idempotency_key) > 200:
                    raise ApiError(400, "invalid_submission", "Idempotency-Key must be 200 characters or fewer")
                try:
                    metadata = validate_apk(apk_bytes)
                    row, replayed = self.server.store.save_submission(
                        submit_match.group(1), publisher, metadata, apk_bytes,
                        release_notes, idempotency_key,
                    )
                except ApkValidationError as exc:
                    raise ApiError(422, "invalid_apk", str(exc)) from exc
                except KeyError as exc:
                    raise ApiError(404, "not_found", "Request not found") from exc
                except PermissionError as exc:
                    raise ApiError(403, "not_claimed", str(exc)) from exc
                except ValueError as exc:
                    raise ApiError(409, "submission_conflict", str(exc)) from exc
                return self._json(200 if replayed else 201, {"item": public_submission(row), "replayed": replayed})
            token_match = re.fullmatch(r"/v1/publishers/([^/]+)/tokens", path)
            if token_match:
                owner = self._owner()
                payload = self._json_body()
                scope = str(payload.get("scope", "claim submit"))
                try:
                    token, row = self.server.store.mint_publisher_token(owner["id"], token_match.group(1), scope)
                except KeyError as exc:
                    raise ApiError(404, "not_found", "Publisher not found") from exc
                except ValueError as exc:
                    raise ApiError(400, "invalid_scope", str(exc)) from exc
                return self._json(201, {"token": token, "item": row})
            review_match = re.fullmatch(r"/v1/submissions/([^/]+)/review", path)
            if review_match:
                owner = self._owner()
                payload = self._json_body()
                decision = str(payload.get("decision", ""))
                feedback = str(payload.get("feedback", "")).strip()
                if decision in ("reject", "needs_changes") and not feedback:
                    raise ApiError(400, "feedback_required", "Feedback is required for this decision")
                if len(feedback) > 2000:
                    raise ApiError(400, "invalid_review", "Feedback must be 2000 characters or fewer")
                try:
                    row = self.server.store.review(review_match.group(1), owner["id"], decision, feedback)
                except KeyError as exc:
                    raise ApiError(404, "not_found", "Submission not found") from exc
                except ValueError as exc:
                    raise ApiError(409, "review_conflict", str(exc)) from exc
                return self._json(200, public_submission(row))
            raise ApiError(404, "not_found", "Route not found")
        except ApiError as error:
            self._error(error)
        except Exception:
            self._json(500, {"error": {"code": "internal_error", "message": "Internal server error"}})

    def do_DELETE(self) -> None:
        try:
            path = urlparse(self.path).path
            revoke_match = re.fullmatch(r"/v1/publisher/tokens/([^/]+)", path)
            if revoke_match:
                owner = self._owner()
                try:
                    row = self.server.store.revoke_publisher_token(owner["id"], revoke_match.group(1))
                except KeyError as exc:
                    raise ApiError(404, "not_found", "Token not found") from exc
                return self._json(200, row)
            raise ApiError(404, "not_found", "Route not found")
        except ApiError as error:
            self._error(error)
        except Exception:
            self._json(500, {"error": {"code": "internal_error", "message": "Internal server error"}})


class AgentShelfServer(ThreadingHTTPServer):
    def __init__(self, address: tuple[str, int], store: Store, quiet: bool = False):
        self.store = store
        self.quiet = quiet
        super().__init__(address, AgentShelfHandler)


def create_server(host: str, port: int, data_dir: Path, quiet: bool = False,
                  seed_dev: bool = False) -> AgentShelfServer:
    store = Store(data_dir / "agentshelf.sqlite3", data_dir / "artifacts")
    if seed_dev:
        store.seed_dev()
    return AgentShelfServer((host, port), store, quiet)
