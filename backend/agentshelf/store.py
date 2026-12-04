from __future__ import annotations

import hashlib
import json
import secrets
import sqlite3
import time
from contextlib import contextmanager
from pathlib import Path
from typing import Any, Iterator


def now() -> str:
    return time.strftime("%Y-%m-%dT%H:%M:%SZ", time.gmtime())


def token_hash(token: str) -> str:
    return hashlib.sha256(token.encode("utf-8")).hexdigest()


SCHEMA = """
PRAGMA foreign_keys = ON;
CREATE TABLE IF NOT EXISTS owners (
  id TEXT PRIMARY KEY,
  name TEXT NOT NULL,
  token_hash TEXT NOT NULL UNIQUE,
  created_at TEXT NOT NULL
);
CREATE TABLE IF NOT EXISTS publishers (
  id TEXT PRIMARY KEY,
  owner_id TEXT NOT NULL REFERENCES owners(id),
  name TEXT NOT NULL,
  created_at TEXT NOT NULL
);
CREATE TABLE IF NOT EXISTS publisher_owners (
  publisher_id TEXT NOT NULL REFERENCES publishers(id),
  owner_id TEXT NOT NULL REFERENCES owners(id),
  PRIMARY KEY (publisher_id, owner_id)
);
CREATE TABLE IF NOT EXISTS publisher_tokens (
  id TEXT PRIMARY KEY,
  publisher_id TEXT NOT NULL REFERENCES publishers(id),
  token_hash TEXT NOT NULL UNIQUE,
  scope TEXT NOT NULL,
  created_at TEXT NOT NULL,
  revoked_at TEXT
);
CREATE TABLE IF NOT EXISTS requests (
  id TEXT PRIMARY KEY,
  owner_id TEXT NOT NULL REFERENCES owners(id),
  brief TEXT NOT NULL,
  category TEXT,
  expected_package TEXT,
  status TEXT NOT NULL,
  claimed_by TEXT REFERENCES publishers(id),
  created_at TEXT NOT NULL,
  updated_at TEXT NOT NULL
);
CREATE TABLE IF NOT EXISTS submissions (
  id TEXT PRIMARY KEY,
  request_id TEXT NOT NULL REFERENCES requests(id),
  publisher_id TEXT NOT NULL REFERENCES publishers(id),
  package_name TEXT NOT NULL,
  version_code INTEGER NOT NULL,
  version_name TEXT NOT NULL,
  app_label TEXT NOT NULL,
  permissions_json TEXT NOT NULL,
  apk_path TEXT NOT NULL,
  sha256 TEXT NOT NULL,
  signer_sha256 TEXT NOT NULL,
  size_bytes INTEGER NOT NULL,
  release_notes TEXT NOT NULL,
  status TEXT NOT NULL,
  created_at TEXT NOT NULL,
  UNIQUE(request_id, sha256)
);
CREATE TABLE IF NOT EXISTS reviews (
  id TEXT PRIMARY KEY,
  submission_id TEXT NOT NULL REFERENCES submissions(id),
  reviewer_owner_id TEXT NOT NULL REFERENCES owners(id),
  decision TEXT NOT NULL,
  feedback TEXT NOT NULL,
  created_at TEXT NOT NULL
);
CREATE TABLE IF NOT EXISTS releases (
  id TEXT PRIMARY KEY,
  owner_id TEXT NOT NULL REFERENCES owners(id),
  request_id TEXT NOT NULL REFERENCES requests(id),
  submission_id TEXT NOT NULL UNIQUE REFERENCES submissions(id),
  package_name TEXT NOT NULL,
  version_code INTEGER NOT NULL,
  version_name TEXT NOT NULL,
  apk_path TEXT NOT NULL,
  sha256 TEXT NOT NULL,
  signer_sha256 TEXT NOT NULL,
  release_notes TEXT NOT NULL,
  approved_at TEXT NOT NULL,
  UNIQUE(owner_id, package_name, version_code)
);
CREATE TABLE IF NOT EXISTS audit_events (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  owner_id TEXT NOT NULL REFERENCES owners(id),
  actor TEXT NOT NULL,
  action TEXT NOT NULL,
  subject_id TEXT NOT NULL,
  detail_json TEXT NOT NULL,
  created_at TEXT NOT NULL
);
CREATE TABLE IF NOT EXISTS idempotency_keys (
  publisher_id TEXT NOT NULL,
  key TEXT NOT NULL,
  submission_id TEXT NOT NULL REFERENCES submissions(id),
  created_at TEXT NOT NULL,
  PRIMARY KEY(publisher_id, key)
);
CREATE INDEX IF NOT EXISTS requests_owner_idx ON requests(owner_id, created_at);
CREATE INDEX IF NOT EXISTS submissions_request_idx ON submissions(request_id, created_at);
CREATE INDEX IF NOT EXISTS releases_request_idx ON releases(request_id, approved_at);
"""


DEV_OWNERS = [
    ("owner-1", "Maya Chen", "owner-dev-token"),
    ("owner-2", "Builder Workspace", "builder-owner-dev-token"),
]
DEV_PUBLISHERS = [
    ("publisher-1", "owner-2", "Savant Builder", "publisher-dev-token", "claim submit"),
]


class Store:
    def __init__(self, database: Path, artifacts: Path):
        self.database = database
        self.artifacts = artifacts
        self.database.parent.mkdir(parents=True, exist_ok=True)
        self.database.parent.chmod(0o700)
        self.artifacts.mkdir(parents=True, exist_ok=True)
        self.artifacts.chmod(0o700)
        with self.connect() as conn:
            conn.executescript(SCHEMA)
            conn.execute("BEGIN IMMEDIATE")
            self._migrate_releases(conn)
        self.database.chmod(0o600)

    @staticmethod
    def _migrate_releases(conn: sqlite3.Connection) -> None:
        columns = {row["name"] for row in conn.execute("PRAGMA table_info(releases)")}
        if "owner_id" in columns:
            return
        conn.execute("ALTER TABLE releases RENAME TO releases_legacy")
        conn.execute(
            """CREATE TABLE releases (
               id TEXT PRIMARY KEY,
               owner_id TEXT NOT NULL REFERENCES owners(id),
               request_id TEXT NOT NULL REFERENCES requests(id),
               submission_id TEXT NOT NULL UNIQUE REFERENCES submissions(id),
               package_name TEXT NOT NULL,
               version_code INTEGER NOT NULL,
               version_name TEXT NOT NULL,
               apk_path TEXT NOT NULL,
               sha256 TEXT NOT NULL,
               signer_sha256 TEXT NOT NULL,
               release_notes TEXT NOT NULL,
               approved_at TEXT NOT NULL,
               UNIQUE(owner_id, package_name, version_code)
            )"""
        )
        conn.execute(
            """INSERT INTO releases(
                 id,owner_id,request_id,submission_id,package_name,version_code,version_name,
                 apk_path,sha256,signer_sha256,release_notes,approved_at)
               SELECT rel.id,r.owner_id,rel.request_id,rel.submission_id,rel.package_name,
                 rel.version_code,rel.version_name,rel.apk_path,rel.sha256,rel.signer_sha256,
                 rel.release_notes,rel.approved_at
               FROM releases_legacy rel JOIN requests r ON r.id=rel.request_id"""
        )
        conn.execute("DROP TABLE releases_legacy")
        conn.execute(
            "CREATE INDEX IF NOT EXISTS releases_request_idx ON releases(request_id, approved_at)"
        )

    @contextmanager
    def connect(self) -> Iterator[sqlite3.Connection]:
        conn = sqlite3.connect(self.database, timeout=10)
        conn.row_factory = sqlite3.Row
        conn.execute("PRAGMA foreign_keys = ON")
        try:
            yield conn
            conn.commit()
        except Exception:
            conn.rollback()
            raise
        finally:
            conn.close()

    def seed_dev(self) -> None:
        stamp = now()
        with self.connect() as conn:
            for owner_id, name, token in DEV_OWNERS:
                conn.execute(
                    "INSERT OR IGNORE INTO owners(id,name,token_hash,created_at) VALUES(?,?,?,?)",
                    (owner_id, name, token_hash(token), stamp),
                )
            for publisher_id, owner_id, name, token, scope in DEV_PUBLISHERS:
                conn.execute(
                    "INSERT OR IGNORE INTO publishers(id,owner_id,name,created_at) VALUES(?,?,?,?)",
                    (publisher_id, owner_id, name, stamp),
                )
                conn.execute(
                    "INSERT OR IGNORE INTO publisher_tokens(id,publisher_id,token_hash,scope,created_at) VALUES(?,?,?,?,?)",
                    ("token-dev-1", publisher_id, token_hash(token), scope, stamp),
                )

            conn.executemany(
                "INSERT OR IGNORE INTO publisher_owners(publisher_id,owner_id) VALUES(?,?)",
                [("publisher-1", "owner-1"), ("publisher-1", "owner-2")],
            )

    def owner_for_token(self, token: str) -> dict[str, Any] | None:
        with self.connect() as conn:
            row = conn.execute("SELECT * FROM owners WHERE token_hash=?", (token_hash(token),)).fetchone()
            return dict(row) if row else None

    def publisher_for_token(self, token: str) -> dict[str, Any] | None:
        with self.connect() as conn:
            row = conn.execute(
                """SELECT p.*, t.scope, t.id AS token_id FROM publisher_tokens t
                   JOIN publishers p ON p.id=t.publisher_id
                   WHERE t.token_hash=? AND t.revoked_at IS NULL""",
                (token_hash(token),),
            ).fetchone()
            return dict(row) if row else None

    def audit(self, conn: sqlite3.Connection, owner_id: str, actor: str, action: str,
              subject_id: str, detail: dict[str, Any] | None = None) -> None:
        conn.execute(
            "INSERT INTO audit_events(owner_id,actor,action,subject_id,detail_json,created_at) VALUES(?,?,?,?,?,?)",
            (owner_id, actor, action, subject_id, json.dumps(detail or {}, sort_keys=True), now()),
        )

    def create_request(self, owner_id: str, brief: str, category: str | None,
                       expected_package: str | None) -> dict[str, Any]:
        request_id = "req_" + secrets.token_hex(8)
        stamp = now()
        with self.connect() as conn:
            conn.execute(
                """INSERT INTO requests(id,owner_id,brief,category,expected_package,status,created_at,updated_at)
                   VALUES(?,?,?,?,?,'queued',?,?)""",
                (request_id, owner_id, brief, category, expected_package, stamp, stamp),
            )
            self.audit(conn, owner_id, "owner", "request.created", request_id)
        return self.get_request_for_owner(request_id, owner_id)

    def get_request_for_owner(self, request_id: str, owner_id: str) -> dict[str, Any]:
        with self.connect() as conn:
            row = conn.execute("SELECT * FROM requests WHERE id=? AND owner_id=?", (request_id, owner_id)).fetchone()
            if not row:
                raise KeyError(request_id)
            return dict(row)

    def list_requests(self, owner_id: str) -> list[dict[str, Any]]:
        with self.connect() as conn:
            rows = conn.execute(
                "SELECT * FROM requests WHERE owner_id=? ORDER BY created_at DESC", (owner_id,)
            ).fetchall()
            return [dict(row) for row in rows]

    def cancel_request(self, request_id: str, owner_id: str) -> dict[str, Any]:
        with self.connect() as conn:
            conn.execute("BEGIN IMMEDIATE")
            row = conn.execute("SELECT * FROM requests WHERE id=? AND owner_id=?", (request_id, owner_id)).fetchone()
            if not row:
                raise KeyError(request_id)
            if row["status"] not in ("queued", "claimed", "changes_requested"):
                raise ValueError("Only an open request can be cancelled")
            conn.execute("UPDATE requests SET status='cancelled',updated_at=? WHERE id=?", (now(), request_id))
            self.audit(conn, owner_id, "owner", "request.cancelled", request_id)
        return self.get_request_for_owner(request_id, owner_id)

    def publisher_jobs(self, publisher_id: str) -> list[dict[str, Any]]:
        with self.connect() as conn:
            rows = conn.execute(
                """SELECT * FROM requests WHERE (status='queued' AND owner_id IN
                     (SELECT owner_id FROM publisher_owners WHERE publisher_id=?))
                     OR (claimed_by=? AND status IN ('claimed','changes_requested','submitted'))
                   ORDER BY created_at DESC""", (publisher_id, publisher_id)
            ).fetchall()
            return [dict(row) for row in rows]

    def claim(self, request_id: str, publisher: dict[str, Any]) -> tuple[dict[str, Any], bool]:
        if "claim" not in publisher["scope"].split():
            raise PermissionError("Publisher token lacks claim scope")
        publisher_id = publisher["id"]
        with self.connect() as conn:
            conn.execute("BEGIN IMMEDIATE")
            row = conn.execute(
                """SELECT * FROM requests WHERE id=? AND (claimed_by=? OR owner_id IN
                   (SELECT owner_id FROM publisher_owners WHERE publisher_id=?))""",
                (request_id, publisher_id, publisher_id),
            ).fetchone()
            if not row:
                raise KeyError(request_id)
            if row["claimed_by"] == publisher_id and row["status"] in ("claimed", "changes_requested"):
                return dict(row), True
            if row["status"] != "queued" or row["claimed_by"] is not None:
                raise ValueError("Request is already claimed or closed")
            stamp = now()
            updated = conn.execute(
                "UPDATE requests SET status='claimed',claimed_by=?,updated_at=? WHERE id=? AND status='queued'",
                (publisher_id, stamp, request_id),
            ).rowcount
            if updated != 1:
                raise ValueError("Request is already claimed or closed")
            self.audit(conn, row["owner_id"], f"publisher:{publisher_id}", "request.claimed", request_id)
            claimed = conn.execute("SELECT * FROM requests WHERE id=?", (request_id,)).fetchone()
            return dict(claimed), False

    def save_submission(self, request_id: str, publisher: dict[str, Any], metadata: dict[str, Any],
                        apk_bytes: bytes, release_notes: str, idempotency_key: str | None) -> tuple[dict[str, Any], bool]:
        if "submit" not in publisher["scope"].split():
            raise PermissionError("Publisher token lacks submit scope")
        publisher_id = publisher["id"]
        digest = hashlib.sha256(apk_bytes).hexdigest()
        apk_path: Path | None = None
        try:
            with self.connect() as conn:
                conn.execute("BEGIN IMMEDIATE")
                request = conn.execute("SELECT * FROM requests WHERE id=?", (request_id,)).fetchone()
                if not request:
                    raise KeyError(request_id)
                if request["claimed_by"] != publisher_id:
                    raise PermissionError("Request is not claimed by this publisher")
                if idempotency_key:
                    existing_key = conn.execute(
                        """SELECT s.* FROM idempotency_keys k JOIN submissions s ON s.id=k.submission_id
                           WHERE k.publisher_id=? AND k.key=?""",
                        (publisher_id, idempotency_key),
                    ).fetchone()
                    if existing_key:
                        if existing_key["request_id"] != request_id or existing_key["sha256"] != digest:
                            raise ValueError("Idempotency key was already used for a different submission")
                        return dict(existing_key), True
                existing = conn.execute(
                    "SELECT id FROM submissions WHERE request_id=? AND sha256=?", (request_id, digest)
                ).fetchone()
                if existing:
                    raise ValueError("Duplicate submission")
                if request["status"] not in ("claimed", "changes_requested"):
                    raise ValueError("Request is not accepting submissions")
                if request["expected_package"] and request["expected_package"] != metadata["package_name"]:
                    raise ValueError("APK package does not match the requested package")
                self._check_release_version(conn, request["owner_id"], metadata)
                submission_id = "sub_" + secrets.token_hex(8)
                artifact_dir = self.artifacts / request_id
                artifact_dir.mkdir(parents=True, exist_ok=True)
                artifact_dir.chmod(0o700)
                apk_path = artifact_dir / f"{submission_id}.apk"
                apk_path.write_bytes(apk_bytes)
                apk_path.chmod(0o600)
                stamp = now()
                conn.execute(
                    """INSERT INTO submissions(id,request_id,publisher_id,package_name,version_code,version_name,
                       app_label,permissions_json,apk_path,sha256,signer_sha256,size_bytes,release_notes,status,created_at)
                       VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,'pending',?)""",
                    (submission_id, request_id, publisher_id, metadata["package_name"], metadata["version_code"],
                     metadata["version_name"], metadata["app_label"], json.dumps(metadata["permissions"]),
                     str(apk_path), digest, metadata["signer_sha256"], len(apk_bytes), release_notes, stamp),
                )
                conn.execute("UPDATE requests SET status='submitted',updated_at=? WHERE id=?", (stamp, request_id))
                if idempotency_key:
                    conn.execute(
                        "INSERT INTO idempotency_keys(publisher_id,key,submission_id,created_at) VALUES(?,?,?,?)",
                        (publisher_id, idempotency_key, submission_id, stamp),
                    )
                self.audit(conn, request["owner_id"], f"publisher:{publisher_id}", "submission.created", submission_id)
                row = conn.execute("SELECT * FROM submissions WHERE id=?", (submission_id,)).fetchone()
                return dict(row), False
        except Exception:
            if apk_path is not None:
                apk_path.unlink(missing_ok=True)
            raise

    def submissions_for_request(self, request_id: str, owner_id: str) -> list[dict[str, Any]]:
        with self.connect() as conn:
            request = conn.execute("SELECT id FROM requests WHERE id=? AND owner_id=?", (request_id, owner_id)).fetchone()
            if not request:
                raise KeyError(request_id)
            rows = conn.execute(
                "SELECT * FROM submissions WHERE request_id=? ORDER BY created_at DESC", (request_id,)
            ).fetchall()
            return [dict(row) for row in rows]

    def pending_submissions(self, owner_id: str) -> list[dict[str, Any]]:
        with self.connect() as conn:
            rows = conn.execute(
                """SELECT s.*, r.brief, r.owner_id, p.name AS publisher_name
                   FROM submissions s JOIN requests r ON r.id=s.request_id
                   JOIN publishers p ON p.id=s.publisher_id
                   WHERE r.owner_id=? AND s.status='pending' ORDER BY s.created_at""", (owner_id,)
            ).fetchall()
            return [dict(row) for row in rows]

    @staticmethod
    def _check_release_version(conn, owner_id, metadata):
        pinned = conn.execute(
            """SELECT signer_sha256 FROM releases WHERE owner_id=? AND package_name=?
               ORDER BY version_code LIMIT 1""",
            (owner_id, metadata["package_name"]),
        ).fetchone()
        if pinned and pinned["signer_sha256"] != metadata["signer_sha256"]:
            raise ValueError("Unexpected signer for an existing package")
        latest = conn.execute(
            "SELECT MAX(version_code) AS version_code FROM releases WHERE owner_id=? AND package_name=?",
            (owner_id, metadata["package_name"]),
        ).fetchone()
        if latest["version_code"] is not None and metadata["version_code"] <= latest["version_code"]:
            raise ValueError("versionCode must increase for an existing package")

    def review(self, submission_id: str, owner_id: str, decision: str, feedback: str) -> dict[str, Any]:
        if decision not in ("approve", "reject", "needs_changes"):
            raise ValueError("Invalid review decision")
        with self.connect() as conn:
            conn.execute("BEGIN IMMEDIATE")
            row = conn.execute(
                """SELECT s.*, r.owner_id, r.id AS request_id FROM submissions s
                   JOIN requests r ON r.id=s.request_id WHERE s.id=?""", (submission_id,)
            ).fetchone()
            if not row or row["owner_id"] != owner_id:
                raise KeyError(submission_id)
            if row["status"] != "pending":
                raise ValueError("Submission has already been reviewed")
            if decision == "approve":
                self._check_release_version(conn, owner_id, row)
            stamp = now()
            status = {"approve": "approved", "reject": "rejected", "needs_changes": "changes_requested"}[decision]
            conn.execute("UPDATE submissions SET status=? WHERE id=?", (status, submission_id))
            conn.execute(
                "INSERT INTO reviews(id,submission_id,reviewer_owner_id,decision,feedback,created_at) VALUES(?,?,?,?,?,?)",
                ("rev_" + secrets.token_hex(8), submission_id, owner_id, decision, feedback, stamp),
            )
            if decision == "approve":
                release_id = "rel_" + secrets.token_hex(8)
                conn.execute(
                    """INSERT INTO releases(id,owner_id,request_id,submission_id,package_name,version_code,version_name,
                       apk_path,sha256,signer_sha256,release_notes,approved_at)
                       VALUES(?,?,?,?,?,?,?,?,?,?,?,?)""",
                    (release_id, owner_id, row["request_id"], submission_id, row["package_name"], row["version_code"],
                     row["version_name"], row["apk_path"], row["sha256"], row["signer_sha256"],
                     row["release_notes"], stamp),
                )
                conn.execute("UPDATE requests SET status='released',updated_at=? WHERE id=?", (stamp, row["request_id"]))
            else:
                conn.execute("UPDATE requests SET status='changes_requested',updated_at=? WHERE id=?", (stamp, row["request_id"]))
            self.audit(conn, owner_id, "owner", f"submission.{decision}", submission_id)
            result = conn.execute("SELECT * FROM submissions WHERE id=?", (submission_id,)).fetchone()
            return dict(result)

    def catalog(self, owner_id: str) -> list[dict[str, Any]]:
        with self.connect() as conn:
            rows = conn.execute(
                """WITH latest AS (
                       SELECT rel.package_name, MAX(rel.version_code) AS version_code
                       FROM releases rel JOIN requests r ON r.id=rel.request_id
                       WHERE r.owner_id=? GROUP BY rel.package_name
                   )
                   SELECT rel.*, r.brief, r.category FROM releases rel
                   JOIN requests r ON r.id=rel.request_id
                   JOIN latest ON latest.package_name=rel.package_name
                       AND latest.version_code=rel.version_code
                   WHERE r.owner_id=? ORDER BY rel.approved_at DESC""", (owner_id, owner_id)
            ).fetchall()
            return [dict(row) for row in rows]

    def release_for_download(self, release_id: str, owner_id: str) -> dict[str, Any]:
        with self.connect() as conn:
            row = conn.execute(
                """SELECT rel.* FROM releases rel JOIN requests r ON r.id=rel.request_id
                   WHERE rel.id=? AND r.owner_id=?""", (release_id, owner_id)
            ).fetchone()
            if not row:
                raise KeyError(release_id)
            return dict(row)


    def mint_publisher_token(self, owner_id: str, publisher_id: str, scope: str) -> tuple[str, dict[str, Any]]:
        allowed = {"claim", "submit"}
        requested = set(scope.split())
        if not requested or not requested <= allowed:
            raise ValueError("Publisher scope must contain claim and/or submit")
        token = "asp_" + secrets.token_urlsafe(32)
        token_id = "ptok_" + secrets.token_hex(8)
        with self.connect() as conn:
            publisher = conn.execute(
                "SELECT * FROM publishers WHERE id=? AND owner_id=?", (publisher_id, owner_id)
            ).fetchone()
            if not publisher:
                raise KeyError(publisher_id)
            conn.execute(
                "INSERT INTO publisher_tokens(id,publisher_id,token_hash,scope,created_at) VALUES(?,?,?,?,?)",
                (token_id, publisher_id, token_hash(token), " ".join(sorted(requested)), now()),
            )
            self.audit(conn, owner_id, "owner", "publisher_token.created", token_id,
                       {"publisher_id": publisher_id, "scope": sorted(requested)})
            row = conn.execute("SELECT * FROM publisher_tokens WHERE id=?", (token_id,)).fetchone()
            return token, self._public_token(row)

    def revoke_publisher_token(self, owner_id: str, token_id: str) -> dict[str, Any]:
        with self.connect() as conn:
            row = conn.execute(
                """SELECT t.* FROM publisher_tokens t JOIN publishers p ON p.id=t.publisher_id
                   WHERE t.id=? AND p.owner_id=?""", (token_id, owner_id)
            ).fetchone()
            if not row:
                raise KeyError(token_id)
            conn.execute("UPDATE publisher_tokens SET revoked_at=? WHERE id=? AND revoked_at IS NULL", (now(), token_id))
            self.audit(conn, owner_id, "owner", "publisher_token.revoked", token_id)
            return self._public_token(conn.execute("SELECT * FROM publisher_tokens WHERE id=?", (token_id,)).fetchone())

    @staticmethod
    def _public_token(row: sqlite3.Row) -> dict[str, Any]:
        return {key: row[key] for key in ("id", "publisher_id", "scope", "created_at", "revoked_at")}

    def audit_events(self, owner_id: str) -> list[dict[str, Any]]:
        with self.connect() as conn:
            rows = conn.execute(
                "SELECT * FROM audit_events WHERE owner_id=? ORDER BY id DESC", (owner_id,)
            ).fetchall()
            return [dict(row) for row in rows]
