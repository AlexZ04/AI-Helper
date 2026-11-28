---
name: java-development
description: Implements and changes Java code. Use for Java features, bug fixes, refactoring, Gradle builds, and test failures.
---

# Java development

1. Confirm the target and expected behavior. Start with the code, diff, or build log supplied by the user. Read relevant project instructions and nearby code when available through workspace tools.
2. Before writing or changing Java code, load the [code example](references/code-example.md) with `read_skill_resource`. Use it as a style reference for service structure, method naming, and formatting. Trace the normal entry point, callers, and relevant tests. Follow the target project's conventions for dependency injection, persistence, and error handling.
3. Propose the smallest complete change. Apply it only when the user requests edits and an available tool provides access to the target file. Otherwise, return a patch or a revised snippet. Preserve unrelated changes.
4. Review the diff. Run the relevant checks if the current tools provide access to a sandbox with the project and a suitable JDK. Report the observed result.
5. If important context is missing, ask for the relevant files or build output.
