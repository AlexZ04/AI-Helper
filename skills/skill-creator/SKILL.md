---
name: skill-creator
description: Drafts and validates the text of a new SKILL.md. Use when the user requests a reusable skill, trigger description, or skill instructions.
---

# Skill creator

1. Identify the recurring task, when the skill should be chosen, available tools, and expected result. Ask about missing details only when they change the workflow.
2. Choose a unique, lowercase hyphenated name of at most 64 characters. Use it as the proposed directory name. Write a nonempty description of at most 1024 characters covering what the skill does and when it applies.
3. For a complete draft, load the [skill template](assets/skill-template.md) with `read_skill_resource`. Fill in the YAML frontmatter and write concise, actionable instructions. Refer to tools the agent actually has. Include a short example if it clarifies the workflow.
4. Return the suggested directory name and complete SKILL.md text in the reply. This workflow ends with a draft for the user to review.
