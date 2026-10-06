#!/usr/bin/env pwsh
<#
.SYNOPSIS
    Ralph Loop for Antigravity — safe, iterative AI agent loop runner.

.DESCRIPTION
    Runs the Antigravity CLI (agy) in repeated short sessions, one task per
    session, using PRD.md and progress.txt as shared memory.

    Safety Features:
    - Hard cap on maximum iterations (default: 20)
    - Stops if no new git commits are made in 3 consecutive iterations
    - Stops if progress.txt is missing or malformed
    - Never pushes to remote automatically

.PARAMETER MaxIterations
    Maximum number of loop iterations. Default: 20. Hard max: 50.

.PARAMETER DryRun
    If set, prints what would be done without actually running the agent.

.PARAMETER ProjectDir
    Path to the project root. Defaults to current directory.

.EXAMPLE
    .\ralph-loop.ps1
    .\ralph-loop.ps1 -MaxIterations 5
    .\ralph-loop.ps1 -DryRun
    .\ralph-loop.ps1 -ProjectDir "C:\path\to\project" -MaxIterations 10
#>

param(
    [int]$MaxIterations = 20,
    [switch]$DryRun,
    [string]$ProjectDir = (Get-Location).Path
)

# ── Safety constants ──────────────────────────────────────────────────────────
$HARD_MAX_ITERATIONS = 50
$STALL_THRESHOLD     = 3      # Stop if no new commits in this many iterations
$LOOP_PROMPT         = @"
You are running ONE iteration of the Ralph Loop.

1. READ PRD.md to understand the full task list.
2. READ progress.txt to find the NEXT PENDING task.
3. If ALL tasks are marked complete (✅), print "RALPH_LOOP_COMPLETE" and STOP.
4. Implement ONLY the next single pending task.
5. Run any relevant tests or validation.
6. Update progress.txt to mark this task as ✅ with today's date.
7. Run: git add -A && git commit -m "feat: complete [task description]"
8. Print "RALPH_LOOP_TASK_DONE: [task description]"
9. STOP. Do not begin the next task.

CRITICAL: Do NOT push to remote. Do NOT start the next task. STOP after one task.
"@

# ── Validate inputs ───────────────────────────────────────────────────────────
if ($MaxIterations -gt $HARD_MAX_ITERATIONS) {
    Write-Warning "MaxIterations capped at hard maximum of $HARD_MAX_ITERATIONS."
    $MaxIterations = $HARD_MAX_ITERATIONS
}

Set-Location $ProjectDir

# ── Pre-flight checks ─────────────────────────────────────────────────────────
Write-Host "`n══════════════════════════════════════════" -ForegroundColor Cyan
Write-Host "  Ralph Loop for Antigravity" -ForegroundColor Cyan
Write-Host "  Project: $ProjectDir" -ForegroundColor Gray
Write-Host "  Max Iterations: $MaxIterations" -ForegroundColor Gray
if ($DryRun) { Write-Host "  Mode: DRY RUN" -ForegroundColor Yellow }
Write-Host "══════════════════════════════════════════`n" -ForegroundColor Cyan

if (-not (Test-Path "PRD.md")) {
    Write-Error "ERROR: PRD.md not found in $ProjectDir."
    Write-Host "Please create PRD.md with your task list before running the loop." -ForegroundColor Yellow
    exit 1
}

if (-not (Test-Path "progress.txt")) {
    Write-Error "ERROR: progress.txt not found in $ProjectDir."
    Write-Host "Please create progress.txt before running the loop." -ForegroundColor Yellow
    exit 1
}

# Check for agy CLI
$agyCli = Get-Command agy -ErrorAction SilentlyContinue
if (-not $agyCli) {
    Write-Error "ERROR: 'agy' CLI not found. Please ensure the Antigravity CLI is installed and in PATH."
    Write-Host "Install from: https://antigravity.google" -ForegroundColor Yellow
    exit 1
}

# ── Get initial commit hash ───────────────────────────────────────────────────
$lastCommitHash = git rev-parse HEAD 2>$null
$staleCount     = 0
$completed      = $false

# ── Main loop ─────────────────────────────────────────────────────────────────
for ($i = 1; $i -le $MaxIterations; $i++) {
    Write-Host "`n── Iteration $i / $MaxIterations ──────────────────────" -ForegroundColor Green

    # Check for manual stop file
    if (Test-Path ".ralph-stop") {
        Write-Host "Stop file '.ralph-stop' detected. Halting loop." -ForegroundColor Yellow
        Remove-Item ".ralph-stop" -Force
        break
    }

    # Check if all tasks complete (quick check on progress.txt)
    $progressContent = Get-Content "progress.txt" -Raw
    $pendingCount = ([regex]::Matches($progressContent, "(?m)^\s*-\s+Task")).Count
    $doneCount    = ([regex]::Matches($progressContent, "✅")).Count

    if ($pendingCount -eq 0 -and $doneCount -gt 0) {
        Write-Host "All tasks appear complete (found $doneCount ✅ markers, 0 pending)." -ForegroundColor Green
        $completed = $true
        break
    }

    Write-Host "Progress: $doneCount complete, running iteration..." -ForegroundColor Gray

    if ($DryRun) {
        Write-Host "[DRY RUN] Would run: agy --prompt `"<loop prompt>`"" -ForegroundColor Yellow
        Write-Host "[DRY RUN] Would check for new git commit after agent run." -ForegroundColor Yellow
        Start-Sleep -Seconds 1
    } else {
        # Run one agent session
        agy --prompt $LOOP_PROMPT
        $agentExitCode = $LASTEXITCODE
    }

    # Check if agent made a new commit
    $newCommitHash = git rev-parse HEAD 2>$null
    if ($newCommitHash -eq $lastCommitHash) {
        $staleCount++
        Write-Warning "No new commit detected in this iteration. Stale count: $staleCount / $STALL_THRESHOLD"
        if ($staleCount -ge $STALL_THRESHOLD) {
            Write-Error "STALL DETECTED: No new commits in $STALL_THRESHOLD consecutive iterations. Stopping loop."
            break
        }
    } else {
        $staleCount     = 0
        $lastCommitHash = $newCommitHash
        Write-Host "New commit: $newCommitHash" -ForegroundColor Green
    }

    # Check agent output for completion signal
    if (-not $DryRun -and $agentExitCode -ne 0) {
        Write-Warning "Agent exited with code $agentExitCode. Checking if tasks are complete..."
    }

    # Brief pause between iterations
    if ($i -lt $MaxIterations) {
        Write-Host "Pausing 3s before next iteration..." -ForegroundColor Gray
        Start-Sleep -Seconds 3
    }
}

# ── Summary ───────────────────────────────────────────────────────────────────
Write-Host "`n══════════════════════════════════════════" -ForegroundColor Cyan
if ($completed) {
    Write-Host "  RALPH LOOP COMPLETE ✅" -ForegroundColor Green
    Write-Host "  All tasks finished. Review progress.txt for details." -ForegroundColor Green
} else {
    Write-Host "  RALPH LOOP STOPPED" -ForegroundColor Yellow
    Write-Host "  Check progress.txt for current state." -ForegroundColor Yellow
}
Write-Host "  Git log (last 5 commits):" -ForegroundColor Gray
git log --oneline -5
Write-Host "══════════════════════════════════════════`n" -ForegroundColor Cyan
