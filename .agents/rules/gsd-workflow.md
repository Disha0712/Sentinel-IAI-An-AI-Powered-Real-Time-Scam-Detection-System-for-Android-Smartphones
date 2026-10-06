---
trigger: always_on
---

# GSD Core + Ralph Loop Workflow Rules

These rules apply to ALL agent sessions in this project.

## Task Tracking

- If `PRD.md` exists in the project root, ALWAYS read it at the start of any
  work session to understand the full scope of what needs to be done.
- If `progress.txt` exists, ALWAYS read it to understand what has been
  completed and what the next pending task is.
- NEVER start implementing a task without first checking these files.

## Commit Discipline

- After completing any meaningful unit of work, commit the changes:
  ```
  git add -A
  git commit -m "feat: [clear description of what was done]"
  ```
- Update `progress.txt` to mark the task as complete BEFORE committing.
- NEVER make commits on behalf of the user that push to remote without
  explicit user permission.

## Ralph Loop Safety

- When running inside a Ralph Loop iteration:
  - Complete ONLY ONE task per session.
  - After completing the task, STOP. Do not begin the next task.
  - Print "RALPH_LOOP_TASK_DONE: [task]" to signal completion to the loop runner.
  - If ALL tasks are complete, print "RALPH_LOOP_COMPLETE" and stop.

## Code Review (CodeRabbit)

- When making significant changes, remind the user to open a Pull Request so
  CodeRabbit can automatically review the changes.
- Do NOT submit pull requests or push branches without user approval.
