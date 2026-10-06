---
name: ralph-loop
description: >-
  Ralph Loop for Antigravity — runs the AI agent in a safe, iterative loop,
  executing one task per session until all tasks in PRD.md are complete.
  Has mandatory stopping conditions to prevent infinite loops.
  Use when user asks to "run ralph loop", "run agent loop", or "iterate until done".
trigger: model_decision
---

# Ralph Loop Skill

## Overview

The **Ralph Loop** (inspired by Geoffrey Huntley's "Ralph Wiggum" methodology)
solves two fundamental problems with AI coding agents:

1. **Context window limits** — long sessions degrade quality
2. **Constant oversight** — requiring the user to restart the agent after every task

The loop externalises memory to files (`PRD.md`, `progress.txt`) and uses
short, focused agent sessions instead of one giant session.

---

## Files Used

| File | Role |
|------|------|
| `PRD.md` | The complete task list (what to build) |
| `progress.txt` | Tracks which tasks are done, in-progress, or failed |
| `.agents/scripts/ralph-loop.ps1` | The loop runner script |

---

## Loop Protocol (Agent Instructions)

When invoked as part of the Ralph Loop, the agent MUST follow this exact sequence:

### Step 1: Read State
```
READ PRD.md → understand all tasks
READ progress.txt → find the next PENDING task
```

### Step 2: Execute One Task
- Implement ONLY the next pending task
- Do NOT attempt multiple tasks in one session
- Run validation/tests if applicable

### Step 3: Update Progress
After completing the task, update `progress.txt`:
```
✅ Task N: [description] — completed YYYY-MM-DD
```

### Step 4: Commit
```bash
git add -A
git commit -m "feat: complete task N — [description]"
```

### Step 5: Report & Stop
- Report what was done
- State what the NEXT task will be
- **STOP.** The loop script will restart a new session for the next task.

---

## MANDATORY Stopping Conditions

The agent MUST stop (and NOT continue looping) when:

| Condition | Action |
|-----------|--------|
| All tasks in PRD.md are ✅ | Report "All tasks complete. Loop finished." and stop |
| A task fails after 2 retries | Mark as ❌ FAILED in progress.txt, stop loop |
| User explicitly says "stop loop" | Immediately stop |
| 3 consecutive git commits with no progress | Stop and report stall |
| Build is broken and cannot be fixed | Stop and report error |

---

## Running the Loop

### Via PowerShell Script
```powershell
# Run loop (will iterate automatically)
.\.agents\scripts\ralph-loop.ps1

# Run with a max iteration cap (safety)
.\.agents\scripts\ralph-loop.ps1 -MaxIterations 10

# Dry run (shows what would be done)
.\.agents\scripts\ralph-loop.ps1 -DryRun
```

### Via Antigravity IDE (Manual Mode)
Since Antigravity does not yet have a native "loop" scheduler, the recommended
approach is:
1. Ask: *"Run one Ralph Loop iteration — read PRD.md and progress.txt, complete the next pending task, commit, and stop."*
2. After the agent stops, repeat the prompt for the next iteration.
3. Use the PowerShell script for fully automated looping.

---

## Creating PRD.md

```markdown
# PRD: [Project Name]

## Tasks

- [ ] Task 1: Set up project structure
- [ ] Task 2: Implement authentication
- [ ] Task 3: Build API endpoints
- [ ] Task 4: Add unit tests
- [ ] Task 5: Write documentation
```

## Creating progress.txt

```
RALPH LOOP PROGRESS
===================
Project: [name]
Started: YYYY-MM-DD
Last Updated: YYYY-MM-DD

COMPLETED:
(none yet)

PENDING:
- Task 1: Set up project structure
- Task 2: Implement authentication
...

FAILED:
(none)
```

---

## Safety Notes

- The loop script has a hard cap of **20 iterations** by default (configurable)
- Each iteration commits changes to git — full history is preserved
- If `progress.txt` is missing, the loop will NOT start and will ask you to create it
- The loop will NEVER push to remote without explicit user permission
