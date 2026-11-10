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

## Build / Test Result (Phase 1)

| Check | Result |
|-------|--------|
| `assembleDebug` | ✅ BUILD SUCCESSFUL (52s) |
| `testDebugUnitTest` | ✅ BUILD SUCCESSFUL (20s) |

---

## Cleanup Phase 2: Papers & Leftover Docs

### Deleted Files (36 files — 6.28 MB freed)

#### Papers & Slides (13 files — 6.03 MB)
| Path | Size | Reason |
|------|------|--------|
| `SentinelX_Antigravity_Instructions.docx` | 21.4 KB | Project paper draft / instructions |
| `SentinelX_IEEE_Paper.docx` | 49.3 KB | Project paper draft |
| `SentinelX_IEEE_Paper_TwoCol.docx` | 49.3 KB | Project paper draft |
| `SentinelX_Project_Report.docx` | 54.1 KB | Project report draft |
| `Sentinel_IAI_IEEE_Paper.docx` | 26.2 KB | Project paper draft |
| `Sentinel_IAI_IEEE_Paper_Corrected.docx` | 52.2 KB | Project paper draft |
| `Sentinel_IAI_Minor_Project_Report.docx` | 53.8 KB | Academic project report draft |
| `Sentinel_IAI_Report_Content.docx` | 47.9 KB | Project report draft |
| `Sentinel_Minor_Project_Report_Formatted.docx` | 52.3 KB | Academic project report draft |
| `ieee.docx` | 26.3 KB | IEEE template/draft |
| `ai_training/MAJOR PROJECT PPT final 0.pptx` | 983.7 KB | Presentation slides |
| `ai_training/NeuroHawk_Major_Project_Phase_I_FINAL.pptx` | 3.21 MB | Presentation slides |
| `ai_training/Phase I Review-0 Aug 22.pptx` | 1.70 MB | Presentation slides |

#### Extra Paper Text & Build Logs (23 files — 254 KB)
| Path | Size | Reason |
|------|------|--------|
| `ieee_extracted.txt` | 15.3 KB | Extracted paper text |
| `ieee_text.txt` | 11.4 KB | Extracted paper text |
| `template_extracted.txt` | 0 B | Empty template dump |
| `template_raw.txt` | 3.0 KB | Template text extract |
| `template_text.txt` | 16.3 KB | Template text extract |
| `build_log.txt` | 8.5 KB | Captured Gradle log |
| `build_log2.txt` | 10.4 KB | Captured Gradle log |
| `build_log3.txt` | 2.9 KB | Captured Gradle log |
| `build_output.txt` | 38.9 KB | Captured build output |
| `build_result.txt` | 13.3 KB | Captured build output |
| `build_result2.txt` | 5.4 KB | Captured build output |
| `build_result3.txt` | 7.1 KB | Captured build output |
| `compile_errors.txt` | 0 B | Empty error dump |
| `errors.txt` | 8.2 KB | Captured build error log |
| `neurohawk_antigravity_agent_prompt_1.md` | 30.0 KB | Prompt dump |
| `report_content.md` | 37.1 KB | Report draft text |
| `CLEANUP_LOG.md` | 3.3 KB | Legacy agent audit log |
| `PROGRESS.md` | 14.6 KB | Legacy agent session notes |
| `DATA_PROVENANCE.md` | 6.5 KB | Legacy audit doc |
| `DEVELOPER_TOOLS_SETUP.md` | 12.0 KB | Legacy IDE setup guide |
| `UI_UX_AUDIT.md` | 11.1 KB | Phase 0 audit report |
| `ai_training/README.md` | 1.4 KB | Legacy synthetic pipeline doc |
| `ai_training/deployment_checklist.md` | 3.4 KB | Legacy testing checklist |

**Space freed in Phase 2:** ~6.28 MB (6,582,821 bytes)  
**Combined total space freed (Phase 1 + 2):** **~70.58 MB**

---

### Kept Files (Phase 2)

| Path | Reason |
|------|--------|
| `STATE.md` | Explicit KEEP list (project status) |
| `PROJECT_REPAIR_PLAN.md` | Explicit KEEP list (repair roadmap) |
| `IMPLEMENTATION_REPORT.md` | Explicit KEEP list (technical results) |
| `CLEANUP_REPORT.md` | Explicit KEEP list (cleanup tracking) |
| `progress.txt` | Loaded at runtime by `.agents/scripts/ralph-loop.ps1` |
| `.agents/rules/gsd-workflow.md` | Active agent rule configuration |
| `.agents/skills/gsd-core/SKILL.md` | Active agent skill definition |
| `.agents/skills/ralph-loop/SKILL.md` | Active agent skill definition |
| `app/src/main/assets/vocab.txt` | Tokenizer vocabulary under assets |
| `app/src/main/assets/AI_MODELS_README.txt` | Asset documentation under assets |
| `ai_training/requirements.txt` | Explicit KEEP list (Python requirements) |
| `ai_training/evaluation/phase2/fp_diagnosis_summary.txt` | Benchmark artifact under `ai_training/evaluation` |
| `ai_training/evaluation/results/*.txt` (9 files) | Benchmark test sets & logs under `ai_training/evaluation` |

---

### Build & Test Verification (Phase 2)

| Check | Result |
|-------|--------|
| `./gradlew assembleDebug` | ✅ BUILD SUCCESSFUL (21s) |
| `./gradlew testDebugUnitTest` | ✅ BUILD SUCCESSFUL (29/29 tasks passed) |


