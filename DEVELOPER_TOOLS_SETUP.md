# Developer Tools Setup — Sentinel-IAI Project

> **Generated:** 2026-10-06  
> **Project:** Sentinel-IAI — AI-Powered Real-Time Scam Detection for Android  
> **Antigravity IDE Version:** 1.140.0

This document describes the four developer tools configured for this project,
how they work together, how to use them, and any manual steps you still need
to complete.

---

## Overview

| Tool | Type | Status | Version |
|------|------|--------|---------|
| **GSD Core** | npm global package + Antigravity skill | ✅ Installed | v1.16.0 |
| **Roo Code Nightly** | ~~VS Code extension~~ → **ZooCode** (replacement) | ✅ Installed | ZooCode v3.86.0 |
| **Ralph Loop for Antigravity** | Antigravity skill + PowerShell runner | ✅ Configured | N/A (script-based) |
| **CodeRabbit** | GitHub App + `.coderabbit.yaml` | ⚠️ Manual step required | N/A |

> **Why ZooCode instead of Roo Code Nightly?**  
> Roo Code (including Nightly builds) was officially shut down on May 15, 2026.
> ZooCode is the community-maintained successor, started by former Roo Code
> community members after the shutdown. Cline (`saoudrizwan.claude-dev` v4.1.22)
> is also installed as the upstream alternative.
> See: [Roo Code shutdown notice](https://marketplace.visualstudio.com/items?itemName=RooVeterinaryInc.roo-cline)

---

## 1. GSD Core (`@opengsd/gsd-core`)

### What it does
GSD Core ("Git. Ship. Done") is a structured, PRD-driven development workflow
for AI coding agents. It enforces disciplined, commit-by-commit progress and
externalises memory to `PRD.md` and `progress.txt`.

### Installation
```powershell
# Installed globally (already done):
npm install -g @opengsd/gsd-core --ignore-engines

# Verify:
npm list -g @opengsd/gsd-core
npx @opengsd/gsd-core --version
```

> **⚠️ Node version note:**  
> GSD Core v1.16.0 officially requires Node ≥ 24. Your system has Node v22.21.1.  
> It runs fine with `--ignore-engines`, but consider upgrading Node to v24 LTS  
> when convenient: https://nodejs.org/en/download

### How to use with Antigravity

1. **Create `PRD.md`** in your project root with your task list (see template below)
2. **Create `progress.txt`** to track progress (see template below)
3. **Tell Antigravity:** *"Use the GSD Core skill to work through PRD.md"*

The `gsd-core` skill is located at `.agents/skills/gsd-core/SKILL.md` and is
loaded on-demand by Antigravity when you ask it to use GSD.

### PRD.md Template
```markdown
# PRD: [Project Name]

## Goal
[One-sentence description of what to build]

## Tasks

- [ ] Task 1: [description]
- [ ] Task 2: [description]
- [ ] Task 3: [description]
```

### progress.txt Template
```
RALPH LOOP PROGRESS
===================
Project: [name]
Started: YYYY-MM-DD

COMPLETED:
(none yet)

PENDING:
- Task 1: [description]
- Task 2: [description]

FAILED:
(none)
```

### Available commands
```powershell
# Run the GSD installer (select your target AI runtime)
npx @opengsd/gsd-core@latest

# Run a project setup skill (inside Claude Code / compatible terminal)
/gsd-new-project

# Check installed version
npm list -g @opengsd/gsd-core
```

### Antigravity integration
- Skill: [`.agents/skills/gsd-core/SKILL.md`](.agents/skills/gsd-core/SKILL.md)
- Always-on rule: [`.agents/rules/gsd-workflow.md`](.agents/rules/gsd-workflow.md)
- The rule enforces reading `PRD.md` and updating `progress.txt` on every session

---

## 2. Roo Code Nightly → ZooCode (Community Fork)

### Status
Roo Code Nightly was **officially shut down in May 2026**. The recommended
replacement is **ZooCode**, the community-maintained fork.

### What is installed
| Extension | VS Code ID | Version |
|-----------|-----------|---------|
| ZooCode (Roo Code successor) | `ZooCodeOrganization.zoo-code` | v3.86.0 |
| Cline (upstream project) | `saoudrizwan.claude-dev` | v4.1.22 |

### How to use ZooCode with Antigravity

ZooCode is a VS Code extension providing an AI coding agent panel. To use it:

1. Open VS Code
2. Press `Ctrl+Shift+P` → search **"Zoo Code: Open"**
3. Configure your API provider (Anthropic, OpenAI, Gemini, etc.)
4. ZooCode will appear in the VS Code sidebar

**Antigravity integration:**  
ZooCode and Antigravity are complementary, not competing:
- Use **Antigravity** (this IDE) for complex agentic tasks, file management, MCP servers
- Use **ZooCode** in VS Code for quick edits and inline AI assistance

### Re-enabling old Roo Code settings (migration)
If you had Roo Code settings, ZooCode reads from the same configuration
directory structure. Your existing API keys will carry over automatically.

---

## 3. Ralph Loop for Antigravity

### What it does
The Ralph Loop runs the Antigravity agent in a safe, iterative loop — one task
per session — until all tasks in `PRD.md` are complete. It externalises session
memory to `progress.txt` to overcome context window limitations.

### Files
| File | Location | Purpose |
|------|----------|---------|
| Skill | `.agents/skills/ralph-loop/SKILL.md` | Agent instructions |
| Runner | `.agents/scripts/ralph-loop.ps1` | PowerShell loop controller |
| Rule | `.agents/rules/gsd-workflow.md` | Always-on loop protocol |

### How to run

**Option A — Manual single iteration (recommended for Antigravity IDE):**
```
Tell Antigravity: "Run one Ralph Loop iteration — read PRD.md and progress.txt,
complete the next pending task, commit, and stop."
```
Repeat for each task.

**Option B — Automated loop via PowerShell:**
```powershell
# Run up to 20 iterations (default)
.\.agents\scripts\ralph-loop.ps1

# Run with a custom cap
.\.agents\scripts\ralph-loop.ps1 -MaxIterations 5

# Dry run (preview only)
.\.agents\scripts\ralph-loop.ps1 -DryRun
```

> **⚠️ Note:** The PowerShell script calls `agy` CLI. Ensure the Antigravity
> CLI is in your PATH. The script will exit with an error if `agy` is not found.

### Safety stopping conditions
The loop ALWAYS stops when:
- All tasks in PRD.md are ✅ complete
- No new git commits made in 3 consecutive iterations (stall detection)
- Hard max iteration cap is reached (default 20, configurable up to 50)
- A `.ralph-stop` file exists in the project root
- A task fails after retries (marked ❌ in progress.txt)
- You tell the agent "stop loop"

### Emergency stop
```powershell
# Create a stop file to halt the loop at the next iteration
New-Item -ItemType File -Name ".ralph-stop" -Path "."
```

---

## 4. CodeRabbit

### What it does
CodeRabbit is an AI-powered automated code review tool. It runs as a **GitHub
App** and automatically reviews every Pull Request you open, providing:
- Line-by-line feedback
- Security vulnerability detection
- Best practice suggestions
- Project-specific review context (configured in `.coderabbit.yaml`)

### Configuration
The configuration file is at: [`.coderabbit.yaml`](.coderabbit.yaml)

It is configured for this project with:
- Auto-review on PRs targeting `main` and `develop` branches
- Kotlin-specific review focus (Android best practices, security, TFLite)
- Python-specific review focus (Firebase backend, credentials)
- Exclusion of binary files, build outputs, and logs

### ⚠️ MANUAL STEP REQUIRED — Install the GitHub App

CodeRabbit requires a one-time GitHub App installation. **No code changes have
been pushed on your behalf.** To activate CodeRabbit:

1. Visit: **https://github.com/marketplace/coderabbit**
2. Click **"Set up a free trial"** or **"Install"**
3. Select your account: **PRAJWALPGR**
4. Choose **"Only select repositories"** → pick `Sentinel-IAI-An-AI-Powered-Real-Time-Scam-Detection-System-for-Android-Smartphones`
5. Click **"Install & Authorize"**
6. Sign in with your GitHub credentials when prompted

After installation:
- CodeRabbit will automatically review every new Pull Request
- The `.coderabbit.yaml` file in this repo will be read by CodeRabbit to customise its behavior
- You can trigger a review by commenting `@coderabbitai review` on any PR

### Triggering a review
```
In any GitHub PR comment:
@coderabbitai review          → trigger full review
@coderabbitai summary         → get a PR summary
@coderabbitai help            → see all available commands
```

### Cost
CodeRabbit has a **free tier** for public repositories. Your repo is public
on GitHub, so you can use CodeRabbit at no cost.

---

## How These Tools Work Together

```
┌─────────────────────────────────────────────────────────────────┐
│                    DEVELOPMENT WORKFLOW                          │
│                                                                  │
│  1. PLAN ─────────────────────────────────────────────────────  │
│     Create PRD.md with task list                                 │
│     Create progress.txt                                          │
│                                                                  │
│  2. BUILD (choose one):                                          │
│     • Antigravity + GSD Core skill                               │
│       "Use GSD Core to work through PRD.md"                      │
│     • Antigravity + Ralph Loop                                   │
│       "Run one Ralph Loop iteration"                             │
│     • ZooCode in VS Code for quick inline edits                  │
│                                                                  │
│  3. COMMIT ────────────────────────────────────────────────────  │
│     Each task → git commit (enforced by gsd-workflow.md rule)   │
│                                                                  │
│  4. REVIEW ────────────────────────────────────────────────────  │
│     Open Pull Request on GitHub                                  │
│     CodeRabbit automatically reviews → add line comments         │
│     Fix issues in Antigravity or ZooCode                        │
│                                                                  │
│  5. MERGE ─────────────────────────────────────────────────────  │
│     After CodeRabbit approves → merge PR                         │
└─────────────────────────────────────────────────────────────────┘
```

---

## Files Created by This Setup

```
.agents/
├── rules/
│   └── gsd-workflow.md          ← Always-on workflow rules
├── scripts/
│   └── ralph-loop.ps1           ← Ralph Loop PowerShell runner
└── skills/
    ├── gsd-core/
    │   └── SKILL.md             ← GSD Core skill
    └── ralph-loop/
        └── SKILL.md             ← Ralph Loop skill

.coderabbit.yaml                 ← CodeRabbit configuration
DEVELOPER_TOOLS_SETUP.md         ← This file
```

---

## Remaining Manual Steps

| Step | Required? | Instructions |
|------|-----------|-------------|
| Install CodeRabbit GitHub App | **Yes** | See Section 4 above |
| Upgrade Node.js to v24 | Recommended | https://nodejs.org — GSD Core requires ≥24 |
| Configure ZooCode API key | If using ZooCode | Open ZooCode panel in VS Code → add API key |
| Configure Cline API key | If using Cline | Open Cline panel in VS Code → add API key |
| Create `PRD.md` | Before using GSD/Ralph | Use template in Section 1 |
| Create `progress.txt` | Before using Ralph Loop | Use template in Section 1 |
