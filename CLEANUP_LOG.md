# CLEANUP_LOG.md — NeuroHawk Dead Code Audit
## Status: PHASE 0 audit complete, cleanup NOT yet executed

**Last updated:** 2026-10-17  
**Audited by:** Antigravity agent session 42bb3128  
**Policy:** Delete confirmed-dead packages (user policy: option b)  

> [!IMPORTANT]
> The cleanup pass was NOT included in the phase table in previous PROGRESS.md versions.
> This is now tracked explicitly. No files have been deleted yet.

---

## Audit Findings

### CONFIRMED DEAD — safe to delete (no live call sites)

| File | Evidence of non-use | Risk |
|---|---|---|
| `core/SystemCoordinator.kt` | Zero import references in any active file. Not referenced in Manifest, DI, nav graph, or tests. | Low |
| `core/AccessMonitoringKeeper.kt` | Zero import references found. | Low |
| `core/ContextualTriggerManager.kt` | Zero import references found. | Low |
| `core/EnergyLifecycleOptimizer.kt` | Zero import references found. | Low |
| `analytics/FraudInsightAnalytics.kt` | Zero import references. Not wired into any Composable or ViewModel. | Low |
| `detectors/LinkSafetyDetector.kt` | Zero import references. UrlIntelligenceEngine supersedes this. | Low |
| `detectors/OTPScamDetector.kt` | Zero import references. UTE.checkOtpTheft() supersedes this. | Low |
| `intelligence/models/ContentAnalyzer.kt` | Zero import references. | Low |
| `intelligence/models/RiskAnalyzer.kt` | `analyzeLinks()` is dead. `analyzeText()` may be called from AIRiskIntelligenceSystem — **verify first**. | Medium |
| `intelligence/processors/LinkAnalyzer.kt` | URL analysis superseded by UrlIntelligenceEngine. | Low |
| `intelligence/processors/MessageProcessor.kt` | Zero import references. | Low |
| `intelligence/processors/ThreatCorrelator.kt` | Zero import references. | Low |
| `intelligence/models/ThreatContext.kt` | Only used by dead processors above. | Low |

### LIVE — must preserve

| File | Live usage |
|---|---|
| `intelligence/AIRiskIntelligenceSystem.kt` | Used by Chat path (ChatViewModel). Do NOT delete until Chat migrates to UTE. |
| `intelligence/VisionScreeen.kt` | Referenced from navigation? — verify before delete. |

### PARTIALLY LIVE — migrate before delete

| File | Status |
|---|---|
| `intelligence/models/RiskAnalyzer.kt` | `analyzeLinks()` dead. `analyzeText()` may be live via AIRiskIntelligenceSystem. Migrate, then delete. |

---

## Cleanup Execution Status

| Step | Status | Notes |
|---|---|---|
| Verify all import references | ⏳ Pending | Need grep sweep |
| Delete confirmed-dead files | ⏳ NOT STARTED | Awaiting verification |
| Migrate AIRiskIntelligenceSystem → UTE | ⏳ NOT STARTED | Chat path migration |
| Verify VisionScreeen.kt | ⏳ NOT STARTED | Check nav graph |
| Build after cleanup | ⏳ NOT STARTED | Required — verify no regressions |
| Commit cleanup | ⏳ NOT STARTED | Commit message: "cleanup: remove confirmed-dead modules" |

---

## Stop Condition

> Per user rules: STOP and ask before large-scale deletion when live-vs-dead is unclear.
>
> The `intelligence/` package will NOT be bulk-deleted until AIRiskIntelligenceSystem
> is confirmed as fully migrated or confirmed dead. This is a destructive, irreversible
> operation requiring explicit confirmation.

The cleanup pass will run as **Phase 7** (after Phases 2–6 are complete and the build is stable).
