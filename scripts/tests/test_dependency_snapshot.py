"""Tests for RELEASE-008 (supplemental dependency snapshots)."""

import importlib.util
import json
import tempfile
from pathlib import Path
import unittest


SCRIPT = Path(__file__).resolve().parents[1] / "dependency-snapshot.py"
SPEC = importlib.util.spec_from_file_location("dependency_snapshot", SCRIPT)
snapshot = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(snapshot)


class DependencySnapshotTest(unittest.TestCase):
    def test_release_008_docker_stages_aliases_and_version_arguments(self):
        dockerfile = """ARG NODE_VERSION=24
ARG PLAYWRIGHT_VERSION
FROM --platform=$BUILDPLATFORM node:${NODE_VERSION}-bookworm-slim AS tools
FROM tools AS shared
FROM mcr.microsoft.com/playwright:v${PLAYWRIGHT_VERSION}-noble
FROM scratch
"""
        self.assertEqual(
            [snapshot.docker_purl(image) for image in snapshot.docker_bases(
                dockerfile, {"NODE_VERSION": "26.13.1", "PLAYWRIGHT_VERSION": "1.65.0"}
            )],
            [
                "pkg:docker/library/node@26.13.1-bookworm-slim",
                "pkg:docker/playwright@v1.65.0-noble?repository_url=mcr.microsoft.com",
            ],
        )
        digest = "a" * 64
        self.assertEqual(
            snapshot.docker_purl(f"registry.example:5000/owner/image:stable@sha256:{digest}"),
            f"pkg:docker/owner/image@sha256%3A{digest}?repository_url=registry.example%3A5000",
        )
        with self.assertRaisesRegex(ValueError, "unresolved"):
            snapshot.docker_purl("node:${NODE_VERSION}")

    def test_release_008_python_roles_and_manifest_duplicates(self):
        packages = snapshot.python_packages({"version": "1", "install": [
            {"metadata": {"name": "Zensical", "version": "1.0"}, "requested": True},
            {"metadata": {"name": "A_Package", "version": "2.0"}, "requested": False},
        ]})
        entries = [("config/docs/requirements-docs.txt", purl, role, "development") for purl, role in packages]
        data = snapshot.snapshot(entries + entries, "owner/repo", "a" * 40, "refs/heads/master", "1")
        self.assertNotEqual(data["job"]["correlator"], "dependency_submission-dependency-submission")
        self.assertEqual(set(data["manifests"]), {"config/docs/requirements-docs.txt"})
        manifest = data["manifests"]["config/docs/requirements-docs.txt"]
        self.assertEqual(manifest["file"]["source_location"], "config/docs/requirements-docs.txt")
        self.assertEqual(
            {name: value["relationship"] for name, value in manifest["resolved"].items()},
            {"pkg:pypi/zensical@1.0": "direct", "pkg:pypi/a-package@2.0": "indirect"},
        )

    def test_release_008_shared_fixture_images_preserve_versions_and_ignore_flags(self):
        with tempfile.TemporaryDirectory() as directory:
            resource = Path(directory) / "src/testFixtures/resources/testcontainers-images.properties"
            resource.parent.mkdir(parents=True)
            resource.write_text(
                "# Shared test image pins\n"
                "kafka.image=apache/kafka:4.3.1\n"
                "datastore.image=gcr.io/google.com/cloudsdktool/google-cloud-cli:578.0.0-emulators\n"
                "datastore.flags=--consistency=1 --no-store-on-disk --quiet\n"
            )
            entries = list(snapshot.source_dependencies([resource], "owner/repo"))
        self.assertEqual(entries, [
            (resource.as_posix(), "pkg:docker/apache/kafka@4.3.1", "direct", "development"),
            (resource.as_posix(),
             "pkg:docker/google.com/cloudsdktool/google-cloud-cli@578.0.0-emulators?repository_url=gcr.io",
             "direct", "development"),
        ])

    @unittest.skipUnless(importlib.util.find_spec("yaml"), "requires the docs Python environment")
    def test_release_008_current_sources(self):
        dependencies = {}
        for source, purl, _, scope in snapshot.source_dependencies(
            snapshot.tracked_files(), "Guslarz/invoice-watcher"
        ):
            dependencies.setdefault(source, {})[purl] = scope
        frontend_package = json.loads(Path("frontend/package.json").read_text())
        node = Path("frontend/.node-version").read_text().strip()
        playwright = frontend_package["devDependencies"]["@playwright/test"]
        self.assertEqual(dependencies["frontend/playwright.Dockerfile"], {
            f"pkg:docker/library/node@{node}-bookworm-slim": "development",
            f"pkg:docker/playwright@v{playwright}-noble?repository_url=mcr.microsoft.com": "development",
        })
        self.assertTrue(any(purl.startswith("pkg:docker/library/eclipse-temurin@")
                            for purl in dependencies["images/mail-producer-docker/src/Dockerfile"]))
        self.assertTrue(any(purl.startswith("pkg:docker/library/nginx@")
                            for purl in dependencies["images/user-registration-frontend-docker/src/Dockerfile"]))
        self.assertNotIn("deployments/k8s-apps/workloads/mail-producer/base/deployment.yml", dependencies)
        self.assertTrue(any(
            purl.startswith("pkg:docker/apache/kafka@")
            for purl in dependencies["deployments/k8s-apps/workloads/kafka/base/statefulset.yml"]
        ))
        fixtures = dependencies[
            "libs/testing/testcontainers/src/testFixtures/resources/testcontainers-images.properties"
        ]
        self.assertTrue(any("cloudsdktool/google-cloud-cli@" in purl for purl in fixtures))
        self.assertTrue(any(purl.startswith("pkg:docker/apache/kafka@") for purl in fixtures))
        self.assertEqual(set(fixtures.values()), {"development"})
        self.assertTrue(any(purl.startswith("pkg:githubactions/actions/setup-java@")
                            for purl in dependencies[".github/actions/setup-gradle/action.yml"]))

    @unittest.skipUnless(importlib.util.find_spec("yaml"), "requires the docs Python environment")
    def test_RELEASE_008_local_kafka_pin_and_review_path(self):
        compose = Path("config/local-stack/kafka.yml")
        overlay = compose.with_name("kafka-local-stack.yml")
        image = snapshot.yaml_documents(compose)[0]["services"]["kafka"]["image"]
        self.assertEqual(set(snapshot.source_dependencies([compose, overlay], "owner/repo")), {
            (compose.as_posix(), snapshot.docker_purl(image), "direct", "development"),
        })
        workflow = Path(".github/workflows/dependency-submission.yml")
        # PyYAML's YAML 1.1 rules parse the unquoted workflow key 'on' as True.
        triggers = snapshot.yaml_documents(workflow)[0][True]
        self.assertIn("config/local-stack/**", triggers["pull_request"]["paths"])

    def test_release_008_local_tool_commit_is_a_direct_development_dependency(self):
        source = Path(snapshot.LOCAL_TOOL_MANIFEST)
        ponytail = "pkg:github/dietrichgebert/ponytail@7801d061243d7b753bad0e0b3c057cd250b11755"
        self.assertIn((str(source), ponytail, "direct", "development"),
                      snapshot.source_dependencies([source], "Guslarz/invoice-watcher"))

    @unittest.skipUnless(importlib.util.find_spec("yaml"), "requires the docs Python environment")
    def test_release_008_workflow_submits_only_on_master_push(self):
        workflow, = snapshot.yaml_documents(Path(".github/workflows/dependency-submission.yml"))
        docs, = snapshot.yaml_documents(Path(".github/workflows/docs.yml"))
        triggers = workflow.get("on", workflow.get(True))
        jobs = workflow["jobs"]
        master_push = "github.event_name == 'push' && github.ref == 'refs/heads/master'"
        self.assertEqual(triggers["push"], {"branches": ["master"]})
        self.assertEqual(triggers["pull_request"]["branches"], ["master"])
        self.assertIn("scripts/dependency-snapshot.py", triggers["pull_request"]["paths"])
        self.assertIn("**/src/testFixtures/resources/testcontainers-images.properties",
                      triggers["pull_request"]["paths"])
        self.assertIn(snapshot.LOCAL_TOOL_MANIFEST, triggers["pull_request"]["paths"])
        self.assertEqual(workflow["permissions"], {"contents": "read"})
        self.assertEqual(jobs["dependency-submission"]["if"], master_push)
        self.assertNotIn("needs", jobs["dependency-submission"])
        review = jobs["supplemental-snapshot"]
        publish = jobs["submit-supplemental-snapshot"]
        self.assertNotIn("permissions", review)
        self.assertNotIn("needs", review)
        self.assertNotIn("dependency-graph/snapshots", str(review))
        self.assertEqual(publish["if"], master_push)
        self.assertEqual(publish["needs"], "supplemental-snapshot")
        self.assertEqual(publish["permissions"], {"contents": "write"})
        docs_python = next(step["with"]["python-version"] for step in docs["jobs"]["site"]["steps"]
                           if step.get("name") == "Setup Python")
        review_python = next(step["with"]["python-version"] for step in review["steps"]
                             if step.get("name") == "Setup Python")
        self.assertEqual(review_python, docs_python)


if __name__ == "__main__":
    unittest.main()
