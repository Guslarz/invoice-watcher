# Ponytail

## Setup

Clone the pinned release next to the InvoiceWatcher worktrees to make the skill available across them.

```sh
git clone --depth 1 --branch v5.3.3 https://github.com/DietrichGebert/ponytail.git ../ponytail-v5.3.3
git -C ../ponytail-v5.3.3 rev-parse HEAD
```

The expected commit is `7801d061243d7b753bad0e0b3c057cd250b11755`.
[Ponytail v5.3.3](https://github.com/DietrichGebert/ponytail/releases/tag/v5.3.3)

## During work

`AGENTS.md` defines when to use Ponytail across planning and implementation workflows. When the
session offers the pinned native mode, activate it if needed with `/ponytail` in Claude Code or
OpenCode and `$ponytail:ponytail` in Codex. Orca uses the hosted backend's invocation when its
catalogue exposes it.

For the repository's local fallback, use the sibling checkout above or a checkout path supplied
by the developer. Read the core skill from the pinned commit before choosing a design or editing.

```sh
git -C ../ponytail-v5.3.3 show 7801d061243d7b753bad0e0b3c057cd250b11755:skills/ponytail/SKILL.md
```

If neither the pinned mode nor the checkout is available, continue with the shared rule in
`AGENTS.md`. Repository specs, tests and approval gates take precedence. The local route reads
the skill text and needs only Git and access to the checkout.

## Pilot evidence

The pilot reviewed `MimeBodyReader` and its caller and tests at InvoiceWatcher revision
`3983d07cbe8221c2c6059a12e963b407a5f13412`. The ordinary review found a repeated test for HTML
and retained the distinct multipart rules. The Ponytail review also replaced the nested loop over a
child's `Content-ID` headers with a standard-library membership check. Both changes were accepted.
A shared stream traversal was rejected because related containers have a root-selection rule and
alternatives have an HTML preference. The production reader shrank by two lines. The tests cover
selection of a root whose second header matches, excluded parts, the empty-versus-absent distinction,
and decoding failures. Both reviews used the same session and the same code revision.

Codex CLI 0.169.0 installed the pinned native plugin in a disposable profile via a local
marketplace and exposed the enabled `ponytail:ponytail-review` skill through `skills/list`. The
pilot applied the identical pinned review skill text explicitly in its Codex session. Claude Code
and OpenCode V2 have upstream native plugins. Native plugin invocation with a model, Claude Code,
OpenCode V2 and Orca catalogue exposure were outside the live smoke test.
[Pinned upstream installation guide](https://github.com/DietrichGebert/ponytail/blob/7801d061243d7b753bad0e0b3c057cd250b11755/INSTALL.md)

The published GitHub SBOM had no Ponytail entry before the pilot. The supplemental snapshot now
declares the exact GitHub commit as a direct development dependency. Check its presence in the
published SBOM after the first submission from `master`.
