---
number: 0138
title: "The project's own text names a role plainly, and the hooks warn about the word it avoids"
status: Accepted
component: repo
area: process
date: 2026-12-12
---

# 0138 — The project's own text names a role plainly, and the hooks warn about the word it avoids

## Context

`AGENTS.md` called the person directing the project by a role noun, the one for whoever owns the
repository: its section on working together was named after that role, two of its lines said what
that person does and lacks, and the rule against attributing a choice to someone quoted the noun in
its possessive. The same noun had spread from there into the tree: the KDoc of `RawWriter` and
`SegmentCapture` for whatever calls them, a parameter of `BeatBeep.showPast`, two test variables,
decisions `0012` and `0014`, and an observation.

It names nobody in particular, so in an instruction it reads as a person the reader should defer to,
and in code it hides which side of a call is meant. Where a role matters there is a plain word for
it: the caller, the copyright holder, the user, whoever directs the work. The word also has uses the
project cannot change: licence texts that third parties wrote, and Android's own type names, such as
`ActivityResultRegistryOwner`, which hold it only inside a longer name.

## Decision

- **`AGENTS.md` names the role plainly.** Its section is "Working on this project"; its lines say
  that agents implement, that design and verification are decided by whoever directs the work, and
  that every diff is read before it lands; the reader of a diff is who has no ground truth to check
  against; and a decision's status says whether it was accepted.
- **A bullet under "What committed artefacts may not contain"** says never to call the person
  directing the project by that noun, nor to use the word in the project's own text or names, and to
  say what was decided or seen, or name the role plainly. Third-party legal text and third-party API
  names are the exceptions.
- **Every use in the tree goes**: "the caller" in `RawWriter` and `SegmentCapture`, `screen` for
  `BeatBeep.showPast`'s parameter, plain names for the test variables, "the copyright holder" in
  `0014`, the endpoint described without its placeholder in `0012`, and the observation worded around
  the user id it measured.
- **The hooks warn, and never block.** `.githooks/pre-commit` lists every line a commit adds that
  holds the word whole, in any case, with its file and line number, outside `THIRD_PARTY_NOTICES.md`,
  `docs/licenses/`, `LICENSE`, `.githooks/` and the `AGENTS.md` bullet that states the rule;
  `.githooks/commit-msg` warns about a subject that holds it. Both let the commit through. The hooks
  write the word bracketed in their patterns, so they do not hold it themselves.

## Rejected

**Rejecting the commit.** A third-party name or a quotation can need the word, and a hook that blocks
would have to grow exceptions for each, or be bypassed, which then hides every other check it makes.
A warning at the moment of committing is where the word is cheapest to take out.

**The written rule alone.** The word reached the tree from `AGENTS.md` itself, through agents that
copied the instruction file's own wording; `docs/rules/decisions.md` asks for enforcement where a
written rule did not hold (decision `0002`).

**Matching the word anywhere in a longer one.** Android's `…RegistryOwner` types and words such as
"ownership" would be listed in every commit that touches them, and a warning that always fires is
not read.

## Consequences

- `git grep -n -i -w` for the word finds the licence texts and the `AGENTS.md` bullet that states the
  rule, and nothing else.
- A commit that adds the word is warned about once, at commit time; nothing in CI checks it, so a
  commit made without the hooks installed can still bring it in.
- The pre-commit hook reads the staged diff, so a line staged without the word but changed in the
  working tree afterwards is judged as staged, which is what is committed.
