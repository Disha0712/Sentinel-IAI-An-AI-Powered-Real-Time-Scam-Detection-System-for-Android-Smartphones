---
name: gsd-core
description: >-
  GSD Core (Get Shit Done / Git. Ship. Done) — structured task workflow for
  AI coding agents. Activates a PRD-driven, commit-by-commit development loop.
  Use when the user asks to "run GSD", "use GSD workflow", or "work through the PRD".
trigger: model_decision
---

# GSD Core Skill

## What is GSD Core?

**GSD Core** (`@opengsd/gsd-core`) is a structured workflow methodology for AI
coding agents. It enforces a disciplined, PRD-driven development loop:

> Read task → Implement one chunk → Commit → Update progress → Repeat

It is especially valuable for large, multi-session projects where context
window limits and session resets would otherwise cause the agent to lose track
of what has been done.

---

## Project Setup

GSD Core is installed globally on this machine:
```
npm install -g @opengsd/gsd-core --ignore-engines
```

**Note:** GSD Core v1.16.0 officially requires Node ≥ 24. It is installed here
with `--ignore-engines` on Node v22.21.1. Monitor for any runtime issues and
upgrade Node to v24 LTS when convenient.

---

## Core Files

| File | Purpose |
|------|---------|
| `PRD.md` | Product Requirements Document — the "source of truth" for what to build |
| `progress.txt` | Tracks completed tasks and what remains |
| `.agents/rules/gsd-workflow.md` | Always-on rule enforcing GSD workflow conventions |

---

## Workflow

### 1. Initialise a Session

Before starting work, check:
- `PRD.md` — understand the full scope
- `progress.txt` — identify the next incomplete task

### 2. Work in Chunks

Each session should:
1. Pick the **next uncompleted task** from `PRD.md`
2. Implement it fully
3. Run relevant tests / verification
4. Commit with a descriptive message: `git commit -m "feat: [task description]"`
5. Mark the task as ✅ in `progress.txt`
6. Move to the next task

### 3. Stopping Conditions

Stop (do not loop infinitely) when:
- All tasks in `PRD.md` are marked ✅
- A build/test error cannot be resolved in the current session
- The user explicitly says to stop

---

## CLI Commands

Once installed globally (`npm install -g @opengsd/gsd-core --ignore-engines`),
GSD Core provides:

```bash
# Run the interactive installer to configure for a specific AI runtime
npx @opengsd/gsd-core@latest

# Check version
gsd --version  # or: npx @opengsd/gsd-core --version
```

---

## Integration with Antigravity

This skill is loaded on-demand when GSD workflow is needed.
The always-on rule at `.agents/rules/gsd-workflow.md` enforces:
- Always reading `PRD.md` at the start of a task
- Always updating `progress.txt` after completing a chunk
- Always committing changes before declaring a task done

---

## Verification

To verify installation:
```powershell
npm list -g @opengsd/gsd-core
```

Expected output:
```
C:\Users\prajw\AppData\Roaming\npm
└── @opengsd/gsd-core@1.16.0
```
