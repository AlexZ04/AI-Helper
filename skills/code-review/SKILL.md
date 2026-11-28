---
name: code-review
description: Reviews code changes for bugs, regressions, data consistency, and missing coverage. Use for diffs, pull requests, or requests to review code.
---

# Code review

1. Start with the intended behavior and the diff or snippets the user supplied. Inspect call sites, related files, and tests when available through workspace tools.
2. Trace changed behavior from its entry point. For changes spanning several files or involving persistence, read the [review checklist](references/review-checklist.md) with `read_skill_resource` and apply the relevant checks.
3. Run focused checks if the current tools provide access to a sandbox with the files and dependencies.
4. Before writing the review, load the [report template](assets/review-report.md) with `read_skill_resource`. Use it to present findings in severity order and record the checks you ran.
