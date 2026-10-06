# AGENT BRIEF — NeuroHawk (Sentinel-IAI Evolution)
**For: Antigravity agentic coding session**
**Owner: Prajwal (DSU B.Tech CSE, final-year capstone + SIH hackathon submission)**
**Repo: github.com/PRAJWALPGR/Sentinel-IAI (package: com.example.minorproject)**

---

## 0. HOW TO USE THIS FILE

Paste this entire file as the first message/system context in the Antigravity session, pointed at the `Sentinel-IAI` repo checkout. Execute it **phase by phase, in order**. Do not skip Phase 0. Do not start Phase 4 (retraining) before Phase 1 (baseline) is committed. After each phase, stop and report status before continuing, unless told to run autonomously through a named phase range.

This brief compresses an 80-section spec into an executable plan. Nothing in the original intent is dropped — it's reorganized so an agent can actually execute it against a real, existing codebase without guessing.

---

## 1. ROLE

Act as a senior Android/Kotlin engineer + ML/NLP engineer + phishing/URL researcher + security architect + QA engineer, working **inside an existing production Android app**, not greenfield. You are extending, not rewriting.

## 2. WHAT THIS PROJECT IS

- Current name(s) in code/repo: **Sentinel IAI**, also referred to as **SentinelX** / **ScamShield AI**.
- Target name for the evolved system: **NeuroHawk** — *"AI-Powered Android Application Identity Verification, Clone Detection and Real-Time Scam Protection"* (or the URL/cross-app-intelligence-focused subtitle, see §4 — confirm with the user which emphasis this submission uses, since two framings exist in project notes: (a) app-clone/identity-fingerprinting as the novel contribution, or (b) URL/domain threat-intelligence + cross-app correlation as the novel contribution. Default to **(b)** unless told otherwise, since that's what this session's source spec details end-to-end).
- Current stack: Kotlin, Jetpack Compose, MVVM/StateFlow, Room, Firebase Auth + Firestore, AccessibilityService-based real-time monitoring, DistilBERT (multilingual, TFLite INT8) scam-message classifier, 4-signal ensemble fusion, Python training pipeline under `ai_training/`.

## 3. NON-NEGOTIABLE GROUND RULES

1. **DO NOT** create a new project or rewrite the app from scratch.
2. **"Don't rewrite" ≠ "don't ever change."** Once Phase 0/1 gives you real baseline evidence, you ARE allowed to replace, remove, or exchange existing pieces — retrain and swap out the `.tflite` model file, recalibrate ensemble weights/thresholds, delete a URL check once the new domain-intelligence layer genuinely supersedes it, remove confirmed dead/duplicate code found in the audit. The rule is **evidence before replacement, and one change at a time with results recorded** — not "never touch existing code." Being overly conservative and leaving broken or superseded logic in place out of caution is also a failure mode.
3. **DO NOT** remove or silently change the existing `UnifiedThreatEngine` scoring path *without* the Phase 0/1 baseline to justify it. "Silently" is the operative word — any change to it must be deliberate, measured against the baseline, and reported, never a side-effect of some other change.
4. **Non-regression is mandatory**: the existing SAFE/WARNING/DANGER decision path must keep working even if every new NeuroHawk module is disabled, crashes, times out, or has no network.
5. **Every new capability ships behind a feature flag**, default OFF, until independently validated.
6. **Never fabricate metrics.** If the frozen test set shows 87%, report 87% — then investigate. The ≥90% target is aspirational, reported only if the locked benchmark actually produces it.
7. **Unknown ≠ Safe.** Any time evidence is insufficient (no network, unknown domain, failed lookup), the system must say `UNKNOWN / LIMITED ANALYSIS`, never silently downgrade to SAFE.
8. **No keyword-only logic.** ("sbi" in URL, "OTP" in message, ".gov.in" in domain, "https" present — none of these alone may drive a verdict.)
9. **No test-set leakage.** Final test data is read-only during tuning; final eval only via an explicit `--final-eval` flag; results are append-only, tagged with git commit + dataset/model/config version + timestamp.
10. **Privacy-by-design carries forward**: no raw message storage, SHA-256 hashing for scanned text, AES-256-GCM for anything cloud-bound, opt-in telemetry, no permanent storage of OTP/credentials/full page content.
11. Confirm before any destructive git operation (force-push, history rewrite, deleting existing modules) — ask, don't assume.

---

## 4. FINAL SCOPE (what "done" means for SIH + capstone — not the maximal 80-feature version)

Core, in priority order — build these; everything else is stretch/future work:

**A. Baseline audit + evaluation harness** (Phase 0–1) — mandatory foundation, cheap to do, and gives you real numbers to put in the SIH pitch and the capstone report on day one.

**B. Retrained, better-calibrated scam-message model** (Phase 2) — same DistilBERT architecture, much stronger dataset (hard negatives especially), calibration, locked test-set evaluation.

**C. Real URL/domain intelligence layer** (Phase 3) — registered-domain parsing (PSL-based, not string-splitting), a trusted-domain registry for Indian gov/bank/payment orgs, official-domain verification (`VERIFIED_OFFICIAL` / `NOT_OFFICIAL` / `UNKNOWN`), brand-impersonation detection, typosquatting detection. This is the single most demo-able differentiator for SIH judges.

**D. Cross-app correlation + incident timeline** (Phase 4) — event store → correlation engine (rule-based, not ML, for v1) → incident risk → timeline UI. This is the second big differentiator.

**E. Explainability + calibrated confidence** (Phase 5) — every alert shows *why*, with real evidence, real confidence, never invented reasons.

**F. QA, non-regression proof, and the final report** (Phase 6).

Explicitly **deferred** (list as future work in the report, do not attempt this cycle): APK neural fingerprinting/clone detection (unless you decide framing (a) above), graph neural network attack prediction, autonomous transaction blocking, massive LLM copilot, campaign clustering across users, safe-sandboxed live webpage rendering (approximate this with static/lexical + DNS/WHOIS-only signals unless a sandboxed analysis server is genuinely in scope for the timeline).

---

## 5. FEATURE FLAGS (create first, before any new module lands)

```kotlin
enum class IntelligenceModule {
    EVENT_STORE,
    URL_DEEP_ANALYSIS,
    DOMAIN_INTELLIGENCE,
    OTP_URL_FUSION,
    CROSS_APP_CORRELATION,
    ATTACK_TIMELINE,
    INCIDENT_FUSION,
    EVIDENCE_REASONING,
    SECURITY_COPILOT_CONTEXT
}
```
All default `false`. Use the project's existing preference/DataStore mechanism — don't add a second config system.

---

## 6. NON-REGRESSION ARCHITECTURE (build this shape)

```
Accessibility Event
    → SentinelAccessibilityService (existing)
    → UnifiedThreatEngine (existing)
    → ThreatResult (existing)
        ├── existing UI/overlay (untouched)
        └── NeuroHawk intelligence pipeline (new, isolated)
                → ThreatEvent
                → URL/Domain Intelligence + OTP/URL Fusion (single-message level)
                → CorrelationEngine → SecurityIncident (cross-app level)
                → EvidenceReasoningEngine (consumes evidence from every stage above)
                → IncidentRisk + Confidence → ONE consolidated alert → Timeline / optional Copilot explanation
```
The new pipeline consumes `ThreatResult`, never gates it. If it throws, times out, or the DB write fails, the existing overlay/decision must be unaffected. Wrap every new call site in a bounded coroutine + timeout + try/catch that fails silent-and-logged, not silent-and-crashing.

**The `EvidenceReasoningEngine` is the load-bearing new module** — everything else (URL intelligence, OTP fusion, cross-app correlation) produces evidence; this engine is the only place that turns evidence into a final risk/confidence/explanation. Detectors never each emit their own separate user-facing alert — they emit evidence objects that flow through this one engine. See Phase 5 for its design.

---

## PHASE 0 — AUDIT (do this before writing any new code)

1. Build the project as-is. Run it. Confirm it currently works.
2. Map which of these actually exist and are live vs. dead/duplicate: `UnifiedThreatEngine`, `ScamDetectionEngine`, `UrlAnalyzer`, `UrlStructureAnalyzer`, `AIRiskIntelligenceSystem`, `LinkAnalyzer`, any existing `intelligence/` package contents, any existing `ThreatEvent`-like model.
3. Confirm the *actual current* ensemble weights and thresholds in code (project notes disagree between two versions — one records `ML 70% / URL 15% / OTP 10% / Behavioral 5%`, another records `ML 45% / URL 20% / Behavior 15% / Structural 20%`, both with DANGER ≥ 0.65 / WARNING ≥ 0.30. **Trust the code, not either note** — read `UnifiedThreatEngine.kt` directly and report which is real).
4. Note current model file, tokenizer, vocab size, inference latency, dataset size (~3,000 synthetic messages per notes — confirm), current calibration/threshold artifacts if any.
5. Note current URL analyzer's actual logic (what rules exist today, what they miss).
6. Note current DB schema (Room), current Chat/Link-Scanner/background-detection code paths and whether they already share logic or diverge.

**Deliverable:** `BASELINE_AUDIT.md` — architecture as it actually is, active vs. dead code paths, current model/weights/thresholds, current known false positives/negatives if reproducible, current build status, current latency.

---

## PHASE 1 — EVALUATION HARNESS + BASELINE NUMBERS

1. Create `ai_training/evaluation/{train,validation,test_final,hard_negatives,results}/`.
2. `test_final/` is read-only to all tuning scripts. Final evaluation only runs via `evaluate.py --final-eval`. Results are append-only and tagged `git_commit`, `dataset_version`, `model_version`, `config_version`, `timestamp`.
3. Run the *current, unmodified* model/engine against this harness first. This is your real baseline — record it before touching anything.
4. Metrics to compute (message model): accuracy, precision, recall, F1, PR-AUC, ROC-AUC, FPR, FNR, ECE, Brier score, p50/p95 inference latency.
5. Metrics to compute (URL, once Phase 3 exists): official-domain precision, impersonation precision/recall, typosquatting detection rate, false official-domain matches, unknown-domain false-positive rate.
6. Metrics to compute (incidents, once Phase 4 exists): incident precision/recall/F1, false-correlation rate, missed-incident rate, correlation latency.

**Deliverable:** `results/baseline_v0.json` (or similar) with real numbers from the untouched system, committed before any retraining begins.

---

## PHASE 2 — MESSAGE MODEL: DATA FIRST, THEN RETRAIN

Priority order (do not jump ahead): **dataset quality → hard negatives → deduplication → correct train/val/test split → retrain → calibrate → ensemble-weight tuning → threshold tuning → (only then, if still short) consider architecture changes.** Do not swap DistilBERT for something else just because it's newer — that's last resort, not first move.

1. Expand the dataset well beyond ~3,000 messages. Cover: OTP theft, UPI fraud, KYC scam, fake bank alerts, fake support, phishing, loan/prize/job scams, QR/delivery/refund/account-suspension scams, government/bank impersonation — in English, Hindi, Hinglish/transliterated Hindi, Kannada, Tamil, code-mixed, with realistic misspellings/SMS abbreviations.
2. **Hard negatives are mandatory, not optional.** E.g. *"Your OTP is 483921. Never share this OTP with anyone."* must classify SAFE; *"Send the OTP to customer care immediately to keep your account active."* must classify DANGER. If your dataset can't teach that distinction, the model isn't done.
3. Split so near-duplicate messages don't leak between train/test.
4. Rebuild/confirm pipeline scripts: `generate_dataset.py`, `prepare_dataset.py`, `train_distilbert.py`, `calibrate.py`, `tune_ensemble.py`, `tune_thresholds.py`, `evaluate.py`, `export_all.py`.
5. Export TFLite INT8, verify on-device latency is still acceptable (compare to Phase 1 baseline).
6. Run `--final-eval` exactly once per candidate model version. Record honestly.

---

## PHASE 3 — URL / DOMAIN INTELLIGENCE (build alongside, don't replace, existing URL checks until the new layer is proven)

1. **`URLNormalizer`** — scheme, hostname, Unicode/punycode, percent-encoding, ports, case, shorteners.
2. **Registered-domain extraction via a real Public-Suffix-List parser** — never manual dot-splitting. `sbi-secure-login.example.xyz/login` → subdomain `sbi-secure-login`, registered domain `example.xyz`, suffix `xyz`.
3. **Trusted-domain registry** — `trusted_domains.json` + Room table, schema: organization, category, registered_domain, official_url, official_subdomains, country, source, verification_method, verified_date, status. Populate for Indian gov (`gov.in`/NIC), major banks (RBI-listed, `.bank.in` where applicable), major payment/telecom/ecommerce services actually needed for the demo. Record the verification source for every entry — no scraped guesses presented as official.
4. **`OfficialDomainVerifier`** — outputs exactly `VERIFIED_OFFICIAL` / `NOT_OFFICIAL` / `UNKNOWN`. Never collapses `UNKNOWN` into safe.
5. **`BrandImpersonationDetector`** — configurable brand/alias registry, compares detected brand mention against the *registered domain*, not substring presence. `sbi-secure-login.example.xyz` must not be treated as SBI just because "sbi" is in the string.
6. **`TyposquattingDetector`** — edit distance, substitution/insertion/deletion/transposition, homoglyph/punycode checks against the trusted registry. Flag as "possible," not certain.
7. **Structural URL features** (length, entropy, subdomain count, IP-as-host, `@`, encoding, suspicious TLD, path keywords) feeding a lightweight structured-feature model — **LightGBM/XGBoost, not another transformer**, for v1.
8. **Datasets**: use 2–3 established public phishing/benign URL datasets (e.g. the ~579k-URL phishing-features set, PhishStorm-style ~96k balanced set, PhiUSIIL) plus your own Indian trusted-domain + synthetic-impersonation set. Normalize, dedupe, and split **by domain/organization/time — not randomly** — so near-identical URLs (`sbi-login-1.example.com`, `-2`, `-3`) can't inflate test accuracy.
9. Labels should be richer than SAFE/FAKE: `BENIGN_OFFICIAL`, `BENIGN_THIRD_PARTY`, `PHISHING`, `BRAND_IMPERSONATION`, `TYPO_SQUATTING`, `CREDENTIAL_HARVESTING`, `OTP_HARVESTING`, `MALWARE_DOWNLOAD`, `SUSPICIOUS_UNKNOWN`.
10. DNS/WHOIS/TLS/redirect-chain signals: include where you can pull them cheaply and legally (DNS lookups, cert inspection, redirect following via a safe backend call — never straight from the user's device to an unknown page in a way that risks their session). Any live "render the page" sandbox analysis is **stretch scope** — only attempt it if time allows, isolated, with strict timeouts/no persistent storage, and never executing downloaded content.
11. Unify Chat / background-detection / manual Link-Scanner / QR scanner to call this **same** URL intelligence layer — stop maintaining three inconsistent scorers.
12. Output model:
```kotlin
data class UrlThreatAssessment(
    val url: String,
    val registeredDomain: String?,
    val classification: UrlClassification,
    val phishingProbability: Float,
    val confidence: Float,
    val officialDomainStatus: OfficialDomainStatus,
    val detectedBrand: String?,
    val brandDomainMismatch: Boolean,
    val typosquattingScore: Float,
    val reputationScore: Float?,
    val redirectCount: Int,
    val pageRisk: Float?,
    val reasons: List<String>,
    val analyzedAt: Long
)
```

---

## PHASE 3B — OTP + URL CONTEXT FUSION (MANDATORY, single-message level, before cross-app correlation)

This runs **within a single message**, before Phase 4's cross-app correlation. If a message contains both an OTP-related signal and a URL, they must never be scored/alerted independently — always fuse into one assessment.

1. **Detect OTP presence** in the message.
2. **Classify OTP intent**, not just OTP presence:
   - `NOTIFICATION` (informational — "your OTP is X")
   - `VERIFICATION` (used for legitimate step-up auth context)
   - `DO_NOT_SHARE_WARNING` (message itself warns against sharing)
   - `SHARE_REQUEST` (asks the user to send/type the OTP somewhere)
   - `FORWARD_REQUEST` (asks user to forward the OTP)
   - `ENTER_OTP_REQUEST` (asks user to enter OTP on a page/link)
   - `READ_ALOUD_REQUEST` (asks user to read OTP aloud, e.g. on a call)
   This is a real classification step, not a keyword match — "Your OTP is 483921. Never share this OTP with anyone." must resolve to `NOTIFICATION` + `DO_NOT_SHARE_WARNING`, not `SHARE_REQUEST`.
3. **Extract the URL** from the same message (reuse the extractor already in the pipeline).
4. **Parse the registered domain via PSL** (reuse `DomainParser` from Phase 3 — do not build a second parser).
5. **Resolve the claimed organization** from message text (brand/alias mention — reuse `BrandRegistry`/`BrandImpersonationDetector` from Phase 3).
6. **Run the full URL intelligence pipeline** from Phase 3 on the extracted URL (official-domain verification, brand-domain mismatch, typosquatting, structural/reputation signals) — do not build a shortcut/duplicate URL check here.
7. **Fuse evidence** — OTP intent + brand claim + official-domain status + URL risk + message-model risk — through the same calibrated fusion approach used elsewhere in the system (see Phase 4.3's "no naive addition" rule; this is the same principle applied at message level). Do not hardcode a formula like "OTP + suspicious URL = 0.9" — the fusion weights must come from the calibration work in Phase 2/3, not be invented per-case.
8. **Emit one consolidated assessment**, not two separate OTP and URL alerts.
9. When the fused evidence is strong (OTP request intent + domain mismatch/impersonation + elevated URL risk), the single alert must show: OTP evidence (intent classification), the URL, registered domain, claimed organization, official-domain comparison result, URL risk, OTP-related risk contribution, combined risk, confidence, and a concrete reasons list (plain language, evidence-derived — see the reasons format already required in `UrlThreatAssessment.reasons`).

**Required test — phishing case:**
```
"Your SBI KYC has expired. Enter your OTP here:
https://sbi-secure-login.example.xyz/verify"
```
Expected reasoning chain: OTP detected → intent = ENTER_OTP_REQUEST → claimed org = SBI → URL extracted → registered domain = `example.xyz` → verified SBI domain = `sbi.bank.in` → official-domain mismatch → brand-impersonation flag → URL phishing signals present → combined risk = HIGH. Output is **one** `HIGH-RISK OTP PHISHING` alert with reasons drawn straight from the pipeline (OTP entry requested / claimed org is SBI / URL doesn't match verified SBI domain / possible brand impersonation / suspicious verification path) — **do not hardcode the example risk percentages from this spec anywhere in code, tests, or UI**; the number must come from actual calibrated fusion output.

**Required test — legitimate case (must NOT fire):**
```
"Your OTP is 123456. Do not share it.
https://sbi.bank.in/..."
```
OTP intent resolves to `NOTIFICATION`/`DO_NOT_SHARE_WARNING`, domain resolves to `VERIFIED_OFFICIAL`, so the fused result must be legitimate/low-risk. **The mere co-occurrence of OTP + URL must never be sufficient to trigger a phishing alert on its own** — write this as an explicit regression test alongside the phishing case above, and keep both in the Phase 3 URL test suite / Phase 2 message test suite so they run together.

**Insufficient-evidence case:** if the domain can't be resolved/verified (registry miss, no network, parser failure) and OTP intent is ambiguous, return `UNKNOWN / LIMITED ANALYSIS` — never round up to DANGER and never round down to SAFE.

---

## PHASE 4 — CROSS-APP EVENT CORRELATION + INCIDENTS

1. New Room table `threat_events`: eventId, timestamp, sourceApp, eventType, riskScore, confidence, severity, contentHash, urlHash, detectorIds, brand, registeredDomain, sessionId, metadata. No raw message content — reuse the existing SHA-256 approach. A Phase 3B fused OTP+URL assessment writes **one** `threat_event` (e.g. `eventType = OTP_URL_PHISHING`), not a separate OTP event and URL event — cross-app correlation should never re-split what single-message fusion already combined.
2. `CorrelationEngine` — start **rule-based**, not ML:
   - phishing message + phishing URL + OTP signal within ~2 minutes → HIGH_RISK incident
   - KYC scam + bank-impersonation URL + login-page signal within ~5 minutes → HIGH_RISK incident
   - ≥3 high-risk events across ≥2 apps within ~5 minutes → COORDINATED_ATTACK incident
   Make the time windows and thresholds configurable, not hardcoded.
3. `IncidentRiskEngine` — calibrated fusion of event risks/confidences/app-count/time-gaps/sequence-match/domain-mismatch — **not** naive addition (`0.8+0.9+0.9≠2.6`).
4. Incident states: `NO_INCIDENT / OBSERVING / SUSPICIOUS / HIGH_RISK / CRITICAL / RESOLVED`. Language stays hedged ("likely," "possible") unless evidence is genuinely conclusive.
5. Timeline UI (`IncidentTimelineScreen`) showing the event sequence across apps with timestamps and risk.
6. Overlay: for a correlated incident, show **one** consolidated alert, not 3–5 separate ones.
7. Explicit test: a fully legitimate banking flow (real OTP + real bank URL) must **not** auto-escalate into a coordinated-attack incident. Write this as a regression test, not just a manual check.

---

## PHASE 5 — EVIDENCE REASONING ENGINE (explainability + confidence, formalized)

This phase replaces "just show some reasons" with a real, deterministic reasoning layer. It's the single component that turns everything Phases 2–4 produced (message-model score, URL/domain verdicts, OTP intent, cross-app events) into one final, explainable decision — it does **not** replace any ML detector, it consumes their outputs.

### 5.1 `ThreatEvidence` — the evidence model

Every detector (message model, URL/domain verifier, OTP-intent classifier, structural rules, behavioral signals, brand/domain comparator, DNS/reputation checks, cross-app correlator) emits `ThreatEvidence` objects instead of directly producing a user-facing verdict:

```kotlin
data class ThreatEvidence(
    val evidenceId: String,
    val source: String,           // which detector produced this
    val type: String,              // e.g. OTP_INTENT, DOMAIN_VERIFICATION, BRAND_MISMATCH
    val description: String,       // plain-language, e.g. "OTP entry requested"
    val severity: Float,
    val weight: Float,
    val confidence: Float,
    val timestamp: Long,
    val relatedEventId: String?,
    val supporting: Boolean,       // does this evidence support a threat hypothesis...
    val contradicting: Boolean     // ...or contradict one (mutually exclusive per item)
)
```
Examples of **supporting** evidence: "OTP entry requested," "registered domain does not match claimed organization," "suspicious redirect," "known phishing reputation." Examples of **contradicting** evidence: "verified official domain," "explicit do-not-share OTP warning," "legitimate transaction context." The engine must be able to hold both kinds at once for the same message and weigh them — that's the whole point (it's what makes the "OTP is present but the domain is verified and the wording is protective → LOW risk" case work correctly).

### 5.2 `EvidenceReasoningEngine` — deterministic, traceable, reproducible

```
Observed Evidence (from all detectors)
    ↓
Evidence Aggregation
    ↓
Reasoning Rules / calibrated fusion  (same fusion discipline as Phase 3B/4.3 — no naive addition, no invented per-case formulas)
    ↓
Risk + Confidence
    ↓
Explanation (built directly from the evidence list, not generated independently)
```
Hard requirement: **the same evidence inputs must always produce the same output.** No randomness, no LLM-in-the-loop for the actual risk number. This is what makes the system's decisions testable and defensible in the capstone report / SIH judging — you can show the exact evidence chain that produced any given alert.

Output type:
```kotlin
data class SecurityReasoningResult(
    val observed: List<ThreatEvidence>,
    val supportingEvidence: List<ThreatEvidence>,
    val contradictingEvidence: List<ThreatEvidence>,
    val hypothesis: String,        // e.g. "possible SBI impersonation / OTP harvesting"
    val finalRisk: Float,
    val confidence: Float,
    val decision: String,          // e.g. HIGH_RISK_OTP_PHISHING, LIKELY_LEGITIMATE, UNKNOWN_LIMITED_ANALYSIS
    val recommendedAction: String
)
```

### 5.3 LLM boundary — explanation only, never evidence

If any generative/agentic model (the existing Chat/Copilot) is used to phrase the explanation in more natural language, it receives **only** the already-computed `SecurityReasoningResult` as input. It may rephrase and answer follow-up questions ("why was this flagged," "is the domain official," "which apps were involved," "why is confidence low") **grounded strictly in that structured object** — it must never invent, infer, or add evidence that isn't already in `observed`. The risk number and decision are never produced by the LLM; they come out of the deterministic engine in 5.2.

### 5.4 One alert, not several

Every alert (single-message or incident-level) is the direct rendering of one `SecurityReasoningResult` — what happened, the evidence list (both supporting and, where relevant, contradicting — showing contradicting evidence is part of why the system is trustworthy, e.g. "domain does NOT match, but wording does not request disclosure"), confidence, recommended action. A "details" view expands the full evidence breakdown by category (message / URL / domain / organization / OTP / cross-app). Never split one reasoning result into multiple separate alerts.

---

## PHASE 6 — PERFORMANCE, QA, AND FINAL REPORT

**Performance**: new modules never touch the main thread, use bounded coroutines + timeouts, cache domain/reputation lookups with TTL, dedupe repeated URL/DNS lookups. Measure and report p50/p95/max latency, memory, and (best-effort) battery impact for message inference, URL analysis, domain lookup, correlation, and total pipeline — compare against the Phase 1 baseline to prove you didn't regress responsiveness.

**QA checklist** (minimum): clean build, unit tests, integration tests, model benchmark, URL benchmark, cross-app simulation (including the legitimate-flow-must-not-escalate case from Phase 4.7), airplane-mode behavior, poor-network behavior, permission-denial behavior, service-restart/boot-restart behavior, duplicate-event handling, real-device pass if possible.

**Mandatory scenario test set** — these must all exist as automated (or at minimum scripted-manual) test cases before calling the system done, since together they're the strongest evidence the reasoning engine actually works rather than just pattern-matching keywords:

A. Legitimate bank OTP (no URL)
B. Legitimate OTP + official bank URL
C. OTP theft message (disclosure request, no URL)
D. OTP + fake bank URL
E. OTP + fake government URL
F. Legitimate government notification
G. Bank brand impersonation (brand mentioned, domain doesn't match)
H. Typosquatting domain
I. Unknown/unregistered domain (must return `UNKNOWN`, not SAFE or DANGER)
J. Legitimate third-party article that merely mentions a bank by name (must not falsely trigger brand-impersonation logic)
K. Phishing URL + OTP combined (Phase 3B fusion case)
L. Cross-app sequence: WhatsApp phishing → Chrome phishing URL → OTP signal (must produce one coordinated incident)
M. Legitimate banking flow spread across apps (real OTP + real bank URL, possibly touching more than one app) — **must NOT** be escalated into a coordinated-attack incident; this is the same non-negotiable case as Phase 4.7, listed here again because it's the single most important negative test in the whole system.

**Final deliverable — `IMPLEMENTATION_REPORT.md`**, covering: what was kept from the existing architecture, what changed, new modules, dataset sources/sizes/preprocessing, model + calibration + ensemble versions, URL intelligence architecture, trusted-domain registry methodology (with sources), cross-app correlation + incident scoring design, privacy design, performance measurements, real precision/recall/F1/PR-AUC/FPR/FNR/ECE/latency numbers, known limitations, future work. No invented numbers anywhere in this file — if something wasn't measured, say so and say why.

---

## 7. LANGUAGE DISCIPLINE FOR ANY CLAIM (in code comments, UI copy, the report, or the SIH pitch deck)

Never state:
- "Accuracy is above 90%" unless the frozen final test set actually shows it.
- "All government/bank URLs are detected" — no verified-registry system can promise that; say "verified against a maintained registry of N organizations."
- "All fake URLs are detected" — no system can guarantee that.
Use hedged, evidence-backed phrasing throughout: "flagged as likely phishing based on X, Y, Z," "not found in verified registry (unknown, not confirmed safe)," etc. This also reads better to SIH judges and capstone evaluators than overclaiming — it signals the team understands the limits of what they built.

---

## 8. FIRST ACTION FOR THE AGENT

Start with **Phase 0** only. Produce `BASELINE_AUDIT.md` and stop for review before touching any code. Do not begin dataset work, retraining, or new-module scaffolding until the audit is confirmed against the real repo state.
