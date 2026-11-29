"""Check behavior clause identifiers and the validated backlog dependency graph."""

from graphlib import CycleError, TopologicalSorter
from pathlib import Path
from posixpath import normpath
import re
import sys


FENCE = re.compile(r"^\s*(`{3,}|~{3,})(.*)$")
SECTION = re.compile(r"^ {0,3}(#{1,2})\s+(.*?)(?:\s+#+)?\s*$")
CLAUSE = re.compile(r"^\s*[-+*]\s+\*\*([A-Z][A-Z0-9-]*-[0-9]+)\*\*(?:\s|$)")


def behavior_clauses(path):
    in_behavior = False
    fence = ""
    for number, line in enumerate(path.read_text(encoding="utf-8").splitlines(), start=1):
        marker = FENCE.match(line)
        if fence:
            if (marker and marker[1].startswith(fence) and not marker[2].strip()):
                fence = ""
            continue
        if marker:
            fence = marker[1]
            continue
        section = SECTION.match(line)
        if section:
            in_behavior = section[1] == "##" and section[2] == "Behavior"
        if in_behavior and (clause := CLAUSE.match(line)):
            yield clause[1], f"{path}:{number}"


def duplicate_clauses():
    definitions = {}
    for path in sorted(Path("docs/agents/specs").glob("*.md")):
        if path.name == "index.md":
            continue
        for clause_id, location in behavior_clauses(path):
            first = definitions.setdefault(clause_id, location)
            if first != location:
                yield f"{location}: duplicate behavior clause ID {clause_id} (also {first})"


def backlog_cycle(edges):
    graph = TopologicalSorter()
    for line in edges:
        if line.strip():
            note, dependency = line.rstrip("\n").split("\t")
            graph.add(note, normpath(dependency))
    try:
        graph.prepare()
    except CycleError as error:
        # graphlib follows dependents. Show the chain in blocked-by order.
        return "backlog dependency cycle: " + " -> ".join(reversed(error.args[1]))
    return None


if __name__ == "__main__":
    errors = list(duplicate_clauses())
    cycle = backlog_cycle(sys.stdin)
    if cycle:
        errors.append(cycle)
    for error in errors:
        print(f"FAIL: {error}", file=sys.stderr)
    sys.exit(bool(errors))
