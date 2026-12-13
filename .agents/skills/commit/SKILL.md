---
name: commit
description: Prepare a Conventional Commit for Metronome. Use when asked to commit changes or draft a commit subject or squash-merge PR title.
---

# Commit changes

1. Inspect `git status --short` and `git diff --cached`. Stage only the files in scope if asked to commit. Review the staged diff before committing.
2. Write `type(scope): description` with an optional scope and a short description of what changes. Use `feat` for new functionality, `fix` for a bug fix, and `perf` for a performance improvement. For other changes, choose the matching type: `build`, `chore`, `ci`, `docs`, `refactor`, `revert`, `style`, or `test`.
3. For a breaking change, add `!` before `:` (for example, `feat(audio)!: change playback controls`). Explain what breaks and how to migrate in a `BREAKING CHANGE:` footer when committing, or in the PR description when drafting a squash-merge PR.
4. Commit only when asked. If the `.githooks/commit-msg` validator rejects the message, fix it instead of bypassing the hook. Use the same subject format for PR titles.
