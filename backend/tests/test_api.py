from __future__ import annotations

import hashlib
import sqlite3
import tempfile
import unittest
import uuid
from pathlib import Path

from agentshelf.http import parse_multipart
from agentshelf.store import Store

SIGNER = "a" * 64


class StoreAcceptanceTest(unittest.TestCase):
    def setUp(self) -> None:
        self.temp = tempfile.TemporaryDirectory()
        self.store = Store(Path(self.temp.name) / "test.sqlite3", Path(self.temp.name) / "artifacts")
        self.store.seed_dev()
        self.owner = self.store.owner_for_token("owner-dev-token")
        self.other_owner = self.store.owner_for_token("builder-owner-dev-token")
        self.publisher = self.store.publisher_for_token("publisher-dev-token")
        assert self.owner and self.other_owner and self.publisher
        self.package = f"com.agentshelf.fixture.{uuid.uuid4().hex[:8]}"

    def tearDown(self) -> None:
        self.temp.cleanup()

    def create(self) -> dict:
        return self.store.create_request(self.owner["id"], "A small notes app", "Productivity", self.package)

    def claim(self, request_id: str) -> None:
        self.store.claim(request_id, self.publisher)

    def metadata(self, version: int, signer: str = SIGNER) -> dict:
        return {
            "package_name": self.package,
            "version_code": version,
            "version_name": str(version),
            "app_label": "Shelf Notes",
            "permissions": [],
            "signer_sha256": signer,
        }

    def submit(self, request_id: str, apk: bytes, version: int = 1,
               signer: str = SIGNER, idempotency: str | None = None):
        return self.store.save_submission(
            request_id, self.publisher, self.metadata(version, signer), apk, f"Version {version}", idempotency
        )

    def test_walking_skeleton_and_cross_owner_isolation(self) -> None:
        request = self.create()
        self.claim(request["id"])
        submission, replayed = self.submit(request["id"], b"apk-v1")
        self.assertFalse(replayed)
        self.store.review(submission["id"], self.owner["id"], "approve", "Verified")
        catalog = self.store.catalog(self.owner["id"])
        self.assertEqual(1, len(catalog))
        release = catalog[0]
        self.assertEqual(self.package, release["package_name"])
        with self.assertRaises(KeyError):
            self.store.release_for_download(release["id"], self.other_owner["id"])
        with self.assertRaises(KeyError):
            self.store.submissions_for_request(request["id"], self.other_owner["id"])

    def test_duplicate_and_idempotent_submission(self) -> None:
        request = self.create()
        self.claim(request["id"])
        first, replayed = self.submit(request["id"], b"same", idempotency="submit-1")
        self.assertFalse(replayed)
        same, replayed = self.submit(request["id"], b"same", idempotency="submit-1")
        self.assertTrue(replayed)
        self.assertEqual(first["id"], same["id"])
        with self.assertRaisesRegex(ValueError, "Duplicate"):
            self.submit(request["id"], b"same")
        with self.assertRaisesRegex(ValueError, "different submission"):
            self.submit(request["id"], b"different", idempotency="submit-1")

        other = self.create()
        self.claim(other["id"])
        with self.assertRaisesRegex(ValueError, "different submission"):
            self.submit(other["id"], b"same", idempotency="submit-1")

    def test_wrong_signer_and_non_monotonic_version_rejected(self) -> None:
        first = self.create()
        self.claim(first["id"])
        submitted, _ = self.submit(first["id"], b"v1", version=1)
        self.store.review(submitted["id"], self.owner["id"], "approve", "Verified")
        second = self.create()
        self.claim(second["id"])
        with self.assertRaisesRegex(ValueError, "Unexpected signer"):
            self.submit(second["id"], b"v2-wrong", version=2, signer="b" * 64)
        with self.assertRaisesRegex(ValueError, "versionCode"):
            self.submit(second["id"], b"v2-low", version=1)

    def test_claim_conflict_cancel_and_revocation(self) -> None:
        request = self.create()
        self.claim(request["id"])
        claimed, replayed = self.store.claim(request["id"], self.publisher)
        self.assertTrue(replayed)
        cancelled = self.store.cancel_request(request["id"], self.owner["id"])
        self.assertEqual("cancelled", cancelled["status"])
        self.assertNotIn(request["id"], {job["id"] for job in self.store.publisher_jobs(self.publisher["id"])})
        self.assertIsNone(self.store.publisher_for_token("not-a-token"))

    def test_publisher_token_rotation_and_revocation(self) -> None:
        token, row = self.store.mint_publisher_token(self.other_owner["id"], self.publisher["id"], "submit")
        self.assertNotIn("token_hash", row)
        self.assertIsNotNone(self.store.publisher_for_token(token))
        revoked = self.store.revoke_publisher_token(self.other_owner["id"], row["id"])
        self.assertNotIn("token_hash", revoked)
        self.assertIsNotNone(revoked["revoked_at"])
        self.assertIsNone(self.store.publisher_for_token(token))
        with self.assertRaises(KeyError):
            self.store.revoke_publisher_token(self.owner["id"], row["id"])

    def test_multipart_parser_and_private_artifact(self) -> None:
        boundary = "test-boundary"
        body = (
            f"--{boundary}\r\nContent-Disposition: form-data; name=\"releaseNotes\"\r\n\r\nFirst release\r\n"
            f"--{boundary}\r\nContent-Disposition: form-data; name=\"apk\"; filename=\"fixture.apk\"\r\n"
            "Content-Type: application/vnd.android.package-archive\r\n\r\nAPK\r\n"
            f"--{boundary}--\r\n"
        ).encode()
        fields, apk = parse_multipart(f"multipart/form-data; boundary={boundary}", body)
        self.assertEqual("First release", fields["releaseNotes"])
        self.assertEqual(b"APK", apk)
        request = self.create()
        self.claim(request["id"])
        submission, _ = self.submit(request["id"], b"private-apk")
        artifact = Path(submission["apk_path"])
        self.assertEqual(hashlib.sha256(b"private-apk").hexdigest(), submission["sha256"])
        self.assertEqual(0o600, artifact.stat().st_mode & 0o777)
        self.assertEqual(0o700, Path(self.temp.name).stat().st_mode & 0o777)
        self.assertEqual(0o600, Path(self.temp.name, "test.sqlite3").stat().st_mode & 0o777)

    def test_unassigned_owner_jobs_are_private(self) -> None:
        request = self.create()
        with self.store.connect() as conn:
            conn.execute("DELETE FROM publisher_owners WHERE owner_id=?", (self.owner["id"],))
        self.assertNotIn(request["id"], [j["id"] for j in self.store.publisher_jobs(self.publisher["id"])])
        with self.assertRaises(KeyError):
            self.claim(request["id"])

    def test_approval_rechecks_pending_release_against_latest(self) -> None:
        older, newer = self.create(), self.create()
        self.claim(older["id"])
        self.claim(newer["id"])
        v1, _ = self.submit(older["id"], b"old release", version=1)
        v2, _ = self.submit(newer["id"], b"new release", version=2)
        self.store.review(v2["id"], self.owner["id"], "approve", "")
        with self.assertRaisesRegex(ValueError, "versionCode"):
            self.store.review(v1["id"], self.owner["id"], "approve", "")
        self.assertEqual([2], [r["version_code"] for r in self.store.catalog(self.owner["id"])])

    def test_release_pinning_is_scoped_to_each_owner(self) -> None:
        first = self.create()
        self.claim(first["id"])
        first_submission, _ = self.submit(first["id"], b"owner-one", version=1, signer="a" * 64)
        self.store.review(first_submission["id"], self.owner["id"], "approve", "Verified")

        second = self.store.create_request(
            self.other_owner["id"], "Same package for another owner", "Productivity", self.package
        )
        self.claim(second["id"])
        second_submission, _ = self.submit(second["id"], b"owner-two", version=1, signer="b" * 64)
        self.store.review(second_submission["id"], self.other_owner["id"], "approve", "Verified independently")

        self.assertEqual("a" * 64, self.store.catalog(self.owner["id"])[0]["signer_sha256"])
        self.assertEqual("b" * 64, self.store.catalog(self.other_owner["id"])[0]["signer_sha256"])

    def test_existing_release_table_is_migrated_to_owner_scoped_uniqueness(self) -> None:
        request = self.create()
        self.claim(request["id"])
        submission, _ = self.submit(request["id"], b"legacy-release", version=1)
        self.store.review(submission["id"], self.owner["id"], "approve", "Verified")

        database = Path(self.temp.name, "test.sqlite3")
        with sqlite3.connect(database) as conn:
            conn.execute("ALTER TABLE releases RENAME TO releases_current")
            conn.execute(
                """CREATE TABLE releases (
                   id TEXT PRIMARY KEY,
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
                   UNIQUE(package_name, version_code)
                )"""
            )
            conn.execute(
                """INSERT INTO releases(
                     id,request_id,submission_id,package_name,version_code,version_name,
                     apk_path,sha256,signer_sha256,release_notes,approved_at)
                   SELECT id,request_id,submission_id,package_name,version_code,version_name,
                     apk_path,sha256,signer_sha256,release_notes,approved_at
                   FROM releases_current"""
            )
            conn.execute("DROP TABLE releases_current")

        migrated = Store(database, Path(self.temp.name, "artifacts"))
        release = migrated.catalog(self.owner["id"])[0]
        self.assertEqual(self.owner["id"], release["owner_id"])


if __name__ == "__main__":
    unittest.main()
