"""Backlog initiatives: recursive discovery and dependency validation."""

import importlib.util
from pathlib import Path
import subprocess
import tempfile
import unittest
from unittest.mock import patch


ROOT = Path(__file__).resolve().parents[2]
SPEC = importlib.util.spec_from_file_location("backlog", ROOT / "scripts/backlog.py")
BACKLOG = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(BACKLOG)


class BacklogInitiativeTest(unittest.TestCase):
    def setUp(self):
        self.temporary = tempfile.TemporaryDirectory()
        self.addCleanup(self.temporary.cleanup)
        self.root = Path(self.temporary.name)
        self.backlog = self.root / "docs/agents/backlog"
        for directory in ("scripts", "docs/agents/specs", "docs/agents/adr",
                          "docs/agents/plans", "docs/agents/backlog/initiative"):
            (self.root / directory).mkdir(parents=True, exist_ok=True)
        for name in ("AGENTS.md", "zensical.toml", "scripts/sync-agent-config.py",
                     "docs/agents/specs/index.md", "docs/agents/plans/README.md"):
            (self.root / name).write_text("")
        subprocess.run(["git", "init", str(self.root)], check=True, capture_output=True)
        (self.root / "scripts/check-no-plans.sh").write_text(
            (ROOT / "scripts/check-no-plans.sh").read_text())
        (self.root / "scripts/check-docs.sh").write_text(
            (ROOT / "scripts/check-docs.sh").read_text())
        (self.root / "scripts/check-docs-structure.py").write_text(
            (ROOT / "scripts/check-docs-structure.py").read_text())
        (self.backlog / "README.md").write_text("# Backlog\n")
        (self.backlog / "initiative/README.md").write_text("# Temporary roadmap\n")

    def note(self, name, blockers="[]"):
        (self.backlog / f"{name}.md").write_text(
            "---\ntitle: Work\nkind: idea\narea: events\nadded: 2026-11-11\n"
            f"status: later\nsize: M\nblocked-by: {blockers}\n---\n")

    def check(self):
        return subprocess.run(["bash", "scripts/check-docs.sh"], cwd=self.root,
                              text=True, capture_output=True)

    def spec(self, name, body):
        specs = self.root / "docs/agents/specs"
        (specs / f"{name}.md").write_text(
            f"---\nid: SPEC-{name.upper()}\ntitle: Test\nstatus: implemented\n"
            f"audience: [developer]\nmodules: []\n---\n{body}")
        with (specs / "index.md").open("a") as index:
            index.write(f"- [{name}]({name}.md)\n")

    # RELEASE-009
    def test_rejects_duplicate_behavior_clause_ids_within_and_across_specs(self):
        for second in ("first", "second"):
            with self.subTest(second=second):
                self.spec("first", "## Behavior\n- **EXAMPLE-001** First definition\n")
                if second == "first":
                    first = self.root / "docs/agents/specs/first.md"
                    with first.open("a") as spec:
                        spec.write("### Details\n- **EXAMPLE-001** Another definition\n")
                    location = "first.md:11"
                else:
                    self.spec("second", "## Behavior\n- **EXAMPLE-001** Another definition\n")
                    location = "second.md:9"
                result = self.check()
                self.assertNotEqual(result.returncode, 0)
                self.assertIn(
                    f"docs/agents/specs/{location}: duplicate behavior clause ID EXAMPLE-001 "
                    "(also docs/agents/specs/first.md:9)", result.stderr)

    # RELEASE-009
    def test_allows_repeated_acceptance_citations_and_ignores_fenced_examples(self):
        self.spec("example", """## Behavior
- **EXAMPLE-001** Defined here

````markdown
```
- **EXAMPLE-001** In a fenced example
````

## Acceptance
- **EXAMPLE-001** Given the first scenario
- **EXAMPLE-001** Given the second scenario
""")
        result = self.check()
        self.assertEqual(result.returncode, 0, result.stdout + result.stderr)

    def test_checks_root_and_legacy_untracked_plans(self):
        valid = ("---\nslug: test\nbranch: docs/test\nimpact: INTERNAL\n"
                 "specs: []\nsource: none\n---\n")
        for name in ("PLAN.md", "docs/agents/plans/test.md", "docs/agents/projects/test.md"):
            path = self.root / name
            path.parent.mkdir(parents=True, exist_ok=True)
            for content, diagnostic in ((valid, None), ("# Missing keys\n", "missing frontmatter"),
                                        (valid.replace("INTERNAL", "INVALID"), "impact must be"),
                                        (valid.replace("source: none", "source: missing.md"),
                                         "does not exist")):
                with self.subTest(name=name, diagnostic=diagnostic):
                    path.write_text(content)
                    result = self.check()
                    if diagnostic is None:
                        self.assertEqual(result.returncode, 0, result.stdout + result.stderr)
                    else:
                        self.assertNotEqual(result.returncode, 0)
                        self.assertIn(diagnostic, result.stderr)
            path.unlink()

    def test_checks_with_empty_or_absent_plan_directories(self):
        (self.root / "docs/agents/plans/README.md").unlink()
        for present in (True, False):
            with self.subTest(present=present):
                if not present:
                    (self.root / "docs/agents/plans").rmdir()
                result = self.check()
                self.assertEqual(result.returncode, 0, result.stdout + result.stderr)

    def test_accepts_migrated_plan_source_for_same_nested_note(self):
        self.note("initiative/task")
        plan = self.root / "PLAN.md"
        content = ("---\nslug: test\nbranch: docs/test\nimpact: INTERNAL\n"
                   "specs: []\nsource: docs/agents/inbox/initiative/task.md\n---\n")
        plan.write_text(content)
        result = self.check()
        self.assertNotEqual(result.returncode, 0)
        self.assertIn("source 'docs/agents/inbox/initiative/task.md' does not exist", result.stderr)

        plan.write_text(content.replace("docs/agents/inbox/", "docs/agents/backlog/"))
        result = self.check()
        self.assertEqual(result.returncode, 0, result.stdout + result.stderr)

    def test_discovers_flat_and_nested_notes_with_backlog_relative_identifiers(self):
        self.note("prerequisite")
        self.note("initiative/task", "[prerequisite]")
        with patch.object(BACKLOG, "BACKLOG", self.backlog):
            notes = BACKLOG.load_notes()
        self.assertEqual([note["slug"] for note in notes],
                         ["initiative/task", "prerequisite"])
        self.assertEqual(notes[0]["blocked-by"], ["prerequisite"])

    # RELEASE-009
    def test_validates_acyclic_nested_dependencies_with_a_shared_prerequisite(self):
        self.note("prerequisite")
        self.note("initiative/first", "[prerequisite]")
        self.note("initiative/second", "[initiative/first, prerequisite]")
        result = self.check()
        self.assertEqual(result.returncode, 0, result.stdout + result.stderr)

    # RELEASE-009
    def test_rejects_backlog_note_blocked_by_itself(self):
        self.note("initiative/task", "[initiative/task]")
        result = self.check()
        self.assertNotEqual(result.returncode, 0)
        self.assertIn("backlog dependency cycle: initiative/task -> initiative/task", result.stderr)

    # RELEASE-009
    def test_rejects_cross_directory_backlog_dependency_cycle(self):
        self.note("initiative/first", "[standalone]")
        self.note("standalone", "[initiative/second]")
        self.note("initiative/second", "[initiative/first]")
        result = self.check()
        self.assertNotEqual(result.returncode, 0)
        self.assertIn("backlog dependency cycle: initiative/first -> standalone "
                      "-> initiative/second -> initiative/first", result.stderr)

    def test_rejects_missing_dependency_in_nested_note(self):
        self.note("initiative/task", "[initiative/missing]")
        result = self.check()
        self.assertNotEqual(result.returncode, 0)
        self.assertIn("blocked-by 'initiative/missing'", result.stderr)

    def test_rejects_missing_frontmatter_in_nested_note(self):
        (self.backlog / "initiative/task.md").write_text("# Missing triage\n")
        result = self.check()
        self.assertNotEqual(result.returncode, 0)
        self.assertIn("missing frontmatter 'title'", result.stderr)
