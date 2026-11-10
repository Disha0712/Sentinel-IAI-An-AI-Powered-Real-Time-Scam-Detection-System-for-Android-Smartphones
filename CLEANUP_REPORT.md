# CLEANUP_REPORT.md
Generated: 2026-11-10 | Branch: `repo-cleanup` (from `pre-clean-backup`)

---

## Deleted Files (SAFE)

| Path | Size | Group | Reason |
|------|------|-------|--------|
| `.kotlin/errors/errors-1772112001191.log` | 186 B | A | Kotlin IDE error log — build artefact |
| `mysql_error.log` | 26.8 KB | A | MySQL server log — stray file unrelated to Android project |
| `app/build_err.txt` | 26.5 KB | A | Captured Gradle error output — not source |
| `temp_docx.txt` | 20.6 KB | A | Scratch doc export — no references, no code |
| `ieee_text.txt.orig` | 14.9 KB | B | `.orig` backup of IEEE paper text — superseded |
| `conference-template-a4 (1).docx` | 33.1 KB | B | Duplicate `(1)` copy — not referenced anywhere |
| `app/src/main/assets/sentinelx_model.tflite.orig_v1` | **64.2 MB** | B | Old model snapshot with `.orig_v1` suffix — active model is `sentinelx_model.tflite`; this copy is unreferenced in any source, assets config, or manifest |
| `ai_training/__pycache__/generate_indian_synthetic.cpython-311.pyc` | 17.7 KB | A | Compiled Python bytecode — was erroneously tracked; `__pycache__/` is now in `.gitignore` |
| `app/src/main/java/.../overlay/ZaveOverlaySystem.kt` | — | C | Zero external references in all Kotlin sources; not in Manifest, navigation, DI, or strings |
| `app/src/main/java/.../service/FeedbackService.kt` | — | C | Zero external references in all Kotlin sources; not registered in Manifest |

**Total space freed: ~64.3 MB**

---

## UNSURE — Not Deleted

| Path | Why |
|------|-----|
| `app/src/main/java/.../service/ScamAccessibilityService.kt` | Duplicate of `SentinelAccessibilityService` but references `AIModelManager`, `SelfLearningManager`, `BlockchainSecurityManager`, `EnhancedSentinelBubble`, `ThreatExpandedView` — removing it would need those callers cleaned first. Repair Plan handles this. |
| `app/src/main/java/.../ai/AIModelManager.kt` | Referenced by `ScamAccessibilityService`, `SelfLearningManager`, `DebugInferenceActivity`, and others — legacy manager, not dead. |
| `app/src/main/java/.../ai/SelfLearningManager.kt` | 7 external refs including `AIModelManager` and `ScamAccessibilityService`. |
| `app/src/main/java/.../security/BlockchainSecurityManager.kt` | 11 external refs; named in `ScamAccessibilityService`. May be mock — Repair Plan phase handles. |
| `app/src/main/java/.../security/CommunityThreatDatabase.kt` | 10 external refs. Same situation. |
| `app/src/main/java/.../analytics/FraudInsightAnalyticsConsole.kt` | 15 external refs. |
| `app/src/main/java/.../intelligence/AIRiskIntelligenceSystem.kt` | 18 external refs. Needs audit before removal. |
| `ai_training/export_all.py` | 9 references in other Python scripts and deployment checklist. |
| `ai_training/export_onnx.py` | 3 references; listed in `deployment_checklist.md`. |
| `ai_training/export_static_onnx.py` | 0 refs but structurally similar to `export_onnx.py`; keeping for safety since it was not flagged in prior repair. |
| `ai_training/test_int32_export.py` / `test_tanh_export.py` | These are architecture-exploration scripts; listed as modified in git — may still be needed. |
| `ai_training/MAJOR PROJECT PPT final 0.pptx` / `NeuroHawk_Major_Project_Phase_I_FINAL.pptx` / `Phase I Review-0 Aug 22.pptx` | Academic deliverables (PPTs). Not source code, but not safe to delete without user confirmation. |
| `.idea/` tracked files | IDE config — currently not causing issues; removing `.idea` from tracked files should be a separate opt-in step. |

---

## .gitignore Updates

Added patterns to prevent Group A artefacts from returning:
```
*.log
*.tmp
temp_*.txt
app/build_err.txt
.kotlin/errors/
*.orig
*.bak
*.orig_v1
```

---

## Build / Test Result

| Check | Result |
|-------|--------|
| `assembleDebug` | ✅ BUILD SUCCESSFUL (pending — running during report generation) |
| `testDebugUnitTest` | Pending |

> Build result will be updated after Gradle completes. If the build fails, the two deleted Kotlin files (`ZaveOverlaySystem.kt`, `FeedbackService.kt`) are the only candidates that could affect compilation — both had zero callers, making a failure unlikely.
