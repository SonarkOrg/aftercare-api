# Front-desk roadmap — removing the secretaries' time-eating tasks, cheaply

Date: 2026-11-27. Status: proposed design, nothing implemented. Branch for all work: `claude/determined-cray-fucw4d`
in both repos. Subagents never commit or push; the lead verifies live and commits.

This file is the plan **after** the check-in work. It does not re-specify anything that
`docs/specs/checkin-and-patient-access-spec.md` (called "the check-in spec" below, sections cited as CI §n) covers:
arrivals and card capture (CI phase 1A), pre-visit (CI 1B), the patient account and portal (CI 2), sharing and
representatives (CI 3). Phases here are named **FD-1, FD-2, …** so they cannot be confused with 1A/1B/2/3.

Inputs: `docs/research/front-desk-pain-points.md` (cited "PP #n"), `docs/research/health-card-and-patient-access.md`,
the two 2026-11-26 task reports (secretary task inventory, cited "TI"; back-office burdens, cited "BO"; their key facts
are in the `CLAUDE.md` journal), the code as of 2026-11-27, and the check-in spec.

Tiers, as in the check-in spec: **[V]** verified from a primary source, **[S]** search snippet only, **[PO]** decision
owed by the privacy officer, **[CL]** by a clinician, **[OW]** by the owner. Time-cost tags: **QC-est** = Quebec
self-estimate (ministry "Analyse de profession — Secrétaire médicale" 2021, 15 participants, mostly hospital, sums to
about 110 %); **foreign** = measured outside Quebec; **vendor** = vendor or vendor-sponsored; **none** = no figure found.
**No time-and-motion study of Quebec or Canadian clinic clerical staff exists** (TI §5): every minute below must be
replaced by our own stopwatch pilot before it is used in marketing (§11).

Path abbreviations as in the check-in spec: `M/` = `aftercare-api/src/main/java/com/aftercare/aftercareapi/`,
`T/` = `aftercare-api/src/test/java/com/aftercare/aftercareapi/`, `R/` = `aftercare-api/src/main/resources/`,
`W/` = `fe-aftercare-web/src/app/`, `S/` = `fe-aftercare-web/src/styles/`.

## Contents

1. What the owner asked, and the honest answer
2. Task inventory (full table)
3. Ranking
4. Roadmap after check-in (phases, what was rejected or parked)
5. Design guardrails (apply to every phase)
6. FD-1 — Confirm, cancel, rebook by link; call only the non-responders; "work done" (implementable spec)
7. FD-2 — Earlier-slot list and automatic backfill of freed slots (implementable spec)
8. Staff workload check (FD-1 and FD-2)
9. Later phases FD-3 … FD-6 (outline only) and the quick win QW-1
10. What stays human by law
11. Privacy impact (EFVP) delta per phase, open questions, risks, measurement

---

## 1. What the owner asked, and the honest answer

The owner wants the product to remove **all** the time-eating tasks of clinic secretaries, "easily", at the lowest cost
to build and to run.

**All is not reachable, and the owner should hear it plainly.** The largest blocks of a Quebec medical secretary's
time are outside what an aftercare and front-desk tool can touch (TI §1.1, QC-est):

| Block | Share of time (QC-est) | Why we do not touch it |
|---|---|---|
| Transcribing dictation (27.1 %) and reviewing speech-recognition text (16.4 %) | about 40 % where dictation exists | Not our product; speech recognition shifts typing to proofreading and lowered productivity to 56–87 % of typing in a randomised trial (JAMIA 2003, foreign) |
| Supplies, sterilisation, room preparation (16.4 %) | more in small specialty clinics (one podiatry posting: 25 % clinical assistance) | Physical work |
| Building schedules, rooms, the agenda of record | part of 20.1 % | The DMÉ or the dental/physio suite owns it (MYLE, Medesync, Dentitek, ClinicMaster, Jane, Tecksoft are named in 16 Quebec postings, TI §2) |
| RAMQ claims (1.3 %) | small; mostly billing agencies | Accredited software or agency; physician liable [S] |

**What we can honestly remove** is the *communication-and-chasing layer* around those systems: confirmation calls,
cancellation voicemail, phone tag to rebook, calling down a list to fill a freed slot, re-keying intake, "is my form
ready?" calls, chasing documents and forms, and the arrival-time card mess (check-in spec). Positioning: **"we do not
replace your DMÉ or your billing agency; we remove the calls, the chasing and the re-typing around them."**

The cheapest way to do that, in build cost and running cost, is to reuse what exists: the `/q/{code}` access link,
the notification outbox with consent, quiet hours and caps, the reminder jobs, the day board, the dashboard
"needs attention" card, the arrivals screen (CI 1A), and rules-as-data questionnaires. FD-1 and FD-2 add **no new
permission, no new top-bar item, no new link kind, no new external service and no new screen** (§5).

---

## 2. Task inventory

Columns: **Effort** S ≤ 1 week, M 2–4 weeks, L > 1 month for one mid-level developer pair (backend + web).
**Run cost** is what the clinic or we pay per use: SMS is the only metered cost in this product. The Twilio Canada
price page (opened 2026-11-27, currency not stated on the page) lists **$0.0083 per segment + a carrier fee of
$0.0064–0.0087**, so about **1.5–1.7 ¢ per segment**, and $1.15 a month per long-code number. An e-mail costs nothing
measurable on an existing SMTP account. **Removes staff work?** "Yes" means it removes more steps than it adds;
"net" means it adds a click but removes a call. **Integration?** "none" means it works with no government or DMÉ
connection. **EFVP** = privacy weight: 0 no new personal information or purpose; 1 new fields or a new purpose for
existing data; 2 new categories of personal information (third parties, payment, documents of unknown content).

| # | Task | Time cost today | Evidence | Our answer | Effort | Run cost | Removes staff work? | Integration? | EFVP |
|---|---|---|---|---|---|---|---|---|---|
| 1 | Greet, verify identity, card and expiry, contact details | 30 s; **3–5 min** when the card is expired/missing or details stale; 13.8 % of time | Thesis pp. 88, 101 [V]; analysis op. 1.2 (QC-est); 15/16 postings | **Check-in spec** 1A (arrivals box, card capture) and 1B (patient confirms details and card expiry at home) | — (CI) | — | yes | none (no RAMQ eligibility check exists for us [S]) | CI |
| 2 | New-patient file creation and intake forms | none | analysis; 9/16 postings | **Exists** (pre-appointment questionnaire writes to the file) + CI 1A quick patient (3 fields instead of 8) | — | — | yes | none | — |
| 3 | Confirmation calls for the next day | **2 h a day** at one US surgery centre [S, AORN snippet]; "je fais les confirmations… je vide la boîte des annulations et la boîte vocale" (Thesis p. 87–88 [V]) | Kaiser RCT n = 54 066: 3-day + 1-day reminders 4.4 % missed vs 5.8 % / 5.3 % for one [V]; CMQ president asked for easy confirm/cancel/postpone [V, CTV] | **FD-1**: two reminders with one-tap confirm or cancel; the desk calls only "no answer" and "no way to remind" rows | M | 2 SMS × 2 segments worst case ≈ 6–7 ¢ per appointment; 0 when confirmed earlier or by e-mail | yes | none | 1 |
| 4 | Cancellations by phone and voicemail | part of 20.1 %; about 95 s per call (foreign, MGMA) | Thesis [V]; PP #4; Clalit A/B: wording raised advance cancellations 17.2 → 26 % [V] | **FD-1**: self-cancel on the link, with 10-minute undo; lands on the day board | M (in FD-1) | 0 | net (one "mirrored in agenda" click when the DMÉ is the agenda) | none | 1 |
| 5 | Phone tag to rebook a cancelled patient | none | PP #2 ("avoid making the patient call back", CISSS-BSL [V]) | **FD-1**: "cancel and ask for another date" → « À reprogrammer » filter, auto-cleared when a new appointment is booked | S (in FD-1) | 0 | yes | none | 0 |
| 6 | Fill a freed slot / wait lists | 21.4 calls per booked overdue patient (dental call centre, **vendor**); wait lists in analysis op. 3.3 (QC-est) | TI §3; PP #2 ("no" → "we will text you if something opens") | **FD-2**: "earlier if possible" list; one click (or automatic) offers the freed slot to 3 matching patients, first tap wins | M | 2 segments per offer ≈ 3–3.5 ¢ × up to 3 recipients per round | yes | none (DMÉ mirror click when it is the agenda) | 0–1 |
| 7 | No-show evidence for a missed-appointment fee | none | CMQ conditions: policy given beforehand and posted, 24 h cancellation allowed, reasonable amount, not force majeure, slot not reused, detailed invoice [V] | **FD-1 records the facts** (cancel time, notice in minutes, by whom; FD-2 records "slot refilled"); **FD-5** drafts an invoice a human approves; never auto-charge | S (facts) / M (invoice) | 0 | yes (no reconstruction from memory) | none | 1 (new purpose: billing evidence) [PO] |
| 8 | Pre-op instructions and the day-before call (surgery) | **≈ 15 min per patient** for pre-op + post-op calls, 56 % of a nurse FTE for 3 600 patients/yr (French university hospital, foreign); 5 min per callback | JMIR 2020 PMC7516679 [V]; AMBUPROG RCT: checklist did **not** reduce late cancellations (5.6 % vs 5.8 %) but surfaced tests not done 28 %, fasting questions 20 %, paperwork 17.3 % [V] | Patient side: **exists** (questionnaire + readiness flags + NEEDS_REVIEW) + **FD-1** date confirmation; escort and fasting acknowledgement are **questionnaire content** [CL]. Staff side (consent signed, tests received): **FD-3** | content S; FD-3 M | as #3 | yes (calls only to "not ready") | none | 2 if escort name/phone is collected (third party) [PO] |
| 9 | Day-1 and day-7 post-op follow-up calls | included in #8; 91 % SMS reply rate in nerve-block follow-up [S] | JMIR 2020 [V] | **Exists**: daily check-ins, alerts, missed check-in job. QW-1 removes the double entry of starting a follow-up after surgery | QW-1 S | existing | yes | none | 0 |
| 10 | Book post-op appointments at discharge | none | HPSJ posting (foreign); Bellevue snippet [S] | Parked in FD-6 (templates of follow-up visits); depends on the agenda question (§4.3) | M | 0 | yes if we are the agenda | DMÉ feed or double entry | 0 |
| 11 | Surgery file preparation: consents, quote, results gathered | none | Michel Pop, Bellevue, DSG snippets [S] | **FD-3** per-surgery checklist items with missing-item state; e-signature of consent/quote **rejected for now** (legal wording, [PO]) | M | 0 | net | none | 1 |
| 12 | Request outside results, summaries, prescriptions; chase them | part of 15.1 % (QC-est) | analysis op. 2.1 | **FD-3** "awaiting document" item with due date and ageing, one click to create from the patient file | M | 0 | net | none (fax-agnostic) | 1 |
| 13 | Outbound documents and fax: "is it sent?" interruptions | none; doctors ask for an immediate fax « par peur que cela reste 2-3 jours » (Thesis p. 91 [V]) | PP #8 | **FD-3** outbound log with a status the physician sees; never "no more fax" | M | 0 | net (1 click "sent" replaces an interruption) | none | 1 |
| 14 | Receive, scan, name and file incoming documents | 1–2 h a day for 3 providers (2003 letter, [S], old) | analysis op. 2.3; 4/16 postings | Patient-side upload through the link (**FD-3**); confirm-don't-type patient match for staff drops. OCR/auto-indexing **parked** (reads PHI at scale, [PO]) | M | storage only | yes for patient uploads | none (no fax gateway) | 2 (documents of unknown content) |
| 15 | Third-party forms (CNESST, SAAQ, insurers, absence notes): receive, route, chase, collect fee, hand over | none for secretaries; physician paperwork 199 h/yr (CFIB/CMA, advocacy survey) | analysis op. 1.3; Loi 68 removes many insurer forms from 2027-01-01 [V] | **FD-3** form request item: patient uploads the form on the link → "with physician" → "ready" (patient notified) → "handed over"; fee via FD-5. A form-filling engine is **rejected** (shrinking market) | M | 1 message when ready | yes ("is my form ready?" calls) | none | 2 (employer/insurer data) |
| 16 | Prescription-renewal requests | 2–3 min per touch (foreign, Sinsky 2012); 12 per physician per day (NEJM 2010 [S]) | Swinglehurst 2011: more than half are exceptions needing judgement [V, foreign] | **Parked**: most arrive from pharmacies by fax; a patient-side structured request in the message thread is possible later, routing is clinical [CL] | M | 0 | unclear | e-prescribing (Prescription Québec: 8 clinics [V]) — not planned | 1 |
| 17 | Route abnormal results; tell patients results are in | none | analysis op. 2.2 | **Rejected** for the desk: clinical. CI 2 portal shows released documents | — | — | — | — | — |
| 18 | Answer inbound "where is my…" calls | up to 20 patient calls per provider per day (foreign, AAFP); 95 s per call (foreign) | PP #2 | Each FD item ends with a patient-visible state (confirmed, cancelled, offer taken, form ready) so no call is needed; CI 2 portal | in each phase | 0 | yes | none | 0 |
| 19 | Book, move appointments (agenda of record) | 20.1 % (QC-est) | analysis op. 3.1 | **Not ours**; FD-1/FD-2 only react to patient choices. An appointment feed from the pilot clinic's system is **parked** until there is a pilot (§4.3) | L, vendor-dependent | — | would remove all double entry | DMÉ | 0 |
| 20 | Letters, referrals, file summaries from templates | none | 6/16 postings | **Parked**: overlaps the DMÉ; referral **tracking** is in FD-3 | M | 0 | unclear | CRDS accepts referrals only via a certified DMÉ or SAFIR Web since 2024-03-31 [V] → track, never transmit | 1 |
| 21 | Bill non-insured services, receipts, fee poster | none | analysis op. 1.5; 8/16 postings; only 25 % of 40 clinics had compliant fee posting (2017 survey, advocacy) | **FD-5**: clinic fee list → itemised receipt with the RAMQ-recourse mention + printable poster; hosted payment processor if ever (no card data here) | M | processor fees only if used | yes | none | 2 (payment records) |
| 22 | Expired or missing card: patient pays, form 4314, invoice | inside #1's 3–5 min | RAMQ page [S only]; Protecteur du citoyen [V] | Warning and clinic guidance text: **CI 1A/1B**. Receipt: **FD-5**. Pre-filled 4314 helper **parked** until a billing agent confirms the form and the rule | S–M | 0 | yes | RAMQ form only (paper) | 1 |
| 23 | RAMQ claims | 1.3 % (QC-est); 12/15 say secretaries do not do it | analysis task 7 | **Rejected** (agencies, accredited software) | — | — | — | RAMQ | — |
| 24 | Insurance eligibility and claims (dental, physio) | about 2 h a day (vendor) | BOCA, Kinatex postings | **Rejected** for the first market | — | — | — | insurer portals | — |
| 25 | Recall overdue patients (follow-up visits not booked) | 21.4 calls per booking (vendor) | DentistryIQ (vendor) | **FD-6**: recall message with a "please call / request a date" link; lands in the « À reprogrammer » filter | M | 1 message per recall | yes | none | 1 |
| 26 | Shared task list between doctors and desk; sticky notes | none | « Toutes les secrétaires ont accès à la liste de tâche. Les médecins voient aussi cette liste »; coloured sticky notes (Thesis pp. 98–101 [V]) | **FD-3** items carry an owner ("Dr X" or "accueil") and show on the patient file, the dashboard card and the arrivals row; no separate inbox | M (in FD-3) | 0 | net | none (double entry if the DMÉ task list is used: validate first) | 0 |
| 27 | Shared desk login / slow user switch | none | Medical Economics (one trade article) [S-level]; check-in spec §30 risk | **FD-4**: auto-lock + fast switch on a registered desk computer; required before the CI 2 patient access journal is shown | L | Auth0 plan dependent [unverified] | yes (seconds per switch) | Auth0 tenant settings | 1 (improves the audit; staff authentication data) |
| 28 | Desk work is invisible to doctors | n/a | Thesis main conclusion [V] | **FD-1** team-level "work done" counts on the Arrivals hero and the Reports page; never per person | S | 0 | n/a (recognition) | none | 0 (team aggregates only) |
| 29 | Train new colleagues (high turnover) | none | analysis 1.1; MGMA 2026 poll 29 % higher turnover (foreign) | Design rule §5: every FD feature works with defaults, no form-building | — | — | yes | — | — |
| 30 | Supplies, sterilisation, room prep, laundry, waste; open/close, cash | 16.4 % (QC-est); 25 % in one podiatry posting | TI | **Rejected** (physical work; an end-of-day payment total is FD-5 at most) | — | — | — | — | — |
| 31 | Transcription and review of speech-recognition text | 27.1 % + 16.4 % (QC-est); 4.5 min of work per dictated minute (foreign) | TI §3 | **Rejected** | — | — | — | — | — |
| 32 | SMS cost of every French message | 3 segments instead of 2 (verified in code, §6.6) | `NotificationTemplates` puts U+00A0 before `:`, which is outside the GSM-7 alphabet, forcing UCS-2 (70 characters per segment) | **FD-1** package C: plain space in SMS bodies only (screens keep Quebec typography) | S | **−33 % on French SMS** | n/a | none | 0 |

---

## 3. Ranking

Score = **time saved for staff** (1 low … 5 daily, high-volume, Quebec evidence) ÷ (**build effort** S 1, M 2, L 3 +
**compliance weight** 0–2, the EFVP column). Items already covered by the check-in spec or rejected are not ranked.

| Rank | Item (inventory #) | Time saved | Effort | Compliance | Score | Phase |
|---|---|---|---|---|---|---|
| 1 | SMS segment fix (32) | running cost, not time | 1 | 0 | — (free money) | FD-1 |
| 2 | Two reminders + one-tap confirm/cancel + call only non-responders (3, 4) | 5 | 2 | 0.5 | **2.0** | FD-1 |
| 3 | Rebook request with auto-clear (5) | 3 | 1 | 0 | **3.0** (rides on #2) | FD-1 |
| 4 | Surgery readiness as questionnaire content: escort, fasting acknowledgement (8) | 4 | 1 | 1 | **2.0** | with FD-1, gated [CL][PO] |
| 5 | Start the follow-up from the completed surgery row (9, QW-1) | 2 | 1 | 0 | **2.0** | QW-1, any time |
| 6 | No-show facts recorded (7, facts only) | 2 | 0.5 | 0.5 | **2.0** | FD-1 (columns), FD-2 (slot refilled) |
| 7 | Earlier-slot list + backfill offers (6) | 3 | 2 | 0 | **1.5** | FD-2 |
| 8 | "Work done" desk report (28) | 1 (indirect, recognition) | 1 | 0 | 1.0 | FD-1 (cheap because FD-1 creates the counters) |
| 9 | Recall of overdue follow-up visits (25) | 2 | 2 | 1 | 0.67 | FD-6 |
| 10 | Tracked items: forms, documents, referrals, staff-side surgery checklist, shared to-dos (11–15, 26) | 3 (no time data) | 3 | 2 | 0.6 | FD-3 (after pilot validation) |
| 11 | Fast user switch + auto-lock (27) | 2 | 3 | 1 | 0.5 (but an EFVP mitigation) | FD-4 |
| 12 | Fee list, receipts, poster, draft no-show invoice (7, 21, 22) | 2 | 2 | 2 | 0.5 | FD-5 (after a billing agent confirms) |

Why FD-1 and FD-2 first: they attack the daily, phone-heavy tasks with the best evidence (Thesis, Kaiser RCT, CMQ),
need no integration and no new category of personal information, reuse the link, outbox and boards almost entirely,
and their only running cost is SMS, which FD-1 itself makes 33 % cheaper in French.

---

## 4. Roadmap after check-in

### 4.1 Order

```
CI 1A arrivals ─▶ CI 1B pre-visit ─▶ FD-1 confirm/cancel/rebook + work done ─▶ FD-2 backfill
                                        └─ (content, no code) surgery readiness questions [CL][PO]
QW-1 follow-up from surgery row: any time after CI 1A
PILOT GATE: one partner clinic, stopwatch week before/after (§11.4), 3–5 secretary + nurse interviews
   ─▶ FD-3 tracked items (forms, documents, referrals, surgery checklist, shared to-dos)
   ─▶ FD-4 fast user switch + auto-lock  (must land before CI 2's access journal is switched on)
   ─▶ FD-5 fees and receipts (only for clinics that charge; billing agent confirmation first)
   ─▶ FD-6 recall of overdue follow-up visits
```

CI 2 (portal) and CI 3 (sharing) are independent of FD-1/FD-2; they are gated by the privacy officer, not by this file.

### 4.2 Phases in one line each

| Phase | Ships | Depends on | Patient-facing change | Switch (default) |
|---|---|---|---|---|
| **FD-1** | Attendance reminders (two, configurable), confirm / cancel / "cancel and ask for another date" on the link with 10-minute undo, desk "confirmed by phone", the « À appeler », « À reporter dans l'agenda » and « À reprogrammer » filters on the existing Appointments page and dashboard card, no-show facts, team "work done" counts, SMS segment fix | CI 1A, CI 1B | Confirm/cancel block on `/q/{code}` | `attendance_enabled` **off** |
| **FD-2** | « Plus tôt si possible » flag (patient or desk), offers of a freed slot to up to 3 matching patients, first tap wins, rolling batches, cascade, agenda-mirror chip | FD-1 | Offer card on `/q/{code}`; "earlier if possible" toggle | `waitlist_enabled` **off**; `auto_offer` off and only allowed when Aftercare is the agenda |
| FD-3 | Tracked items ("Suivis"): form requests, outbound documents, awaited documents, referrals, per-surgery checklist items, shared to-dos; patient upload on the link | pilot gate | Upload on the link; "your form is ready" | off; EFVP update first |
| FD-4 | Auto-lock after idle, fast switch on a registered desk computer | Auth0 tenant review | none | off |
| FD-5 | Clinic fee list, itemised receipt with the RAMQ-recourse mention, printable poster, draft missed-appointment invoice (human approves) | FD-1 facts; billing agent | Receipt in the patient's documents | off |
| FD-6 | Recall of follow-up visits not booked (e.g. 6-week post-op), with a request link | FD-1 rebook flow | Recall message | off |

### 4.3 Parked (needs a decision or a pilot) and rejected

| Item | Status | Why, and the no-integration version |
|---|---|---|
| Appointment feed from the clinic's DMÉ (MYLE, Medesync, Tecksoft…) | **Parked until the first pilot clinic** | It is the only way to meet "no double entry" for clinics whose agenda is elsewhere (TI conclusion 6). No-integration version used meanwhile: the `external_agenda` setting and the « À reporter dans l'agenda » chip (FD-1), so each patient-made change is mirrored with one click. Decide which system to integrate first by what the pilot uses. |
| Patient booking from free slots | Parked | Needs a slot model; `clinician` is free text today. FD-2 only moves an existing appointment into a freed one. |
| Waitlist for patients **without** an appointment | Parked | Needs a new link kind (CI D17 avoided that) and appointment creation from nothing; the same-day GMF demand (100 calls for 20 slots, PP #2) is RVSQ territory and not our first market. |
| Reply-by-SMS to confirm ("C" / "A") | **Rejected** | Needs an inbound webhook, a public endpoint and matching by phone number, which is shared within families; the link tap does the same; our footer says "do not reply". |
| AI phone answering / voice bot | Rejected | Adds to the call path; the Navig triage tool already lengthens calls (PP #7). |
| Pre-filled RAMQ form 4314 | Parked | Layout and the current rule are snippet-only [S]; ask a billing agent first (open item in PP). |
| E-signature of consent or quote | Parked | Consent is the surgeon's discussion (§10); wording and evidence value are legal/[PO]. |
| OCR or AI auto-indexing of faxes/scans | Parked | Reads PHI at scale; EFVP item; about 1–2 MB of OCR; output must be proofread. |
| Fax gateway, CRDS/SAFIR, DSQ, DSN, Prescription Québec connectors | Rejected | Closed, role-bound or in flux [V] (journal 2026-11-26 back-office entries). |
| Form-filling engine for CNESST/SAAQ/insurers | Rejected | Loi 68 removes many of these forms from 2027-01-01 [V]; track, do not fill. |
| Transcription, supplies, sterilisation, schedules of record, RAMQ billing, insurance eligibility | Rejected | §1. |
| Per-person productivity report | **Rejected** | Desk work must become visible, not surveilled; team-level only (§6.4). |

---

## 5. Design guardrails (apply to every phase; a package that breaks one is rejected at review)

1. **Nothing adds a screen, a field or a question to the call path or the arrival path.** The arrivals box (CI 1A) and
   the phone call stay as they are or get shorter. New information appears as a chip on a row staff already look at.
2. **No new inbox.** New states land in lists staff already watch: the Appointments day/week board (filters on it),
   the dashboard « À surveiller » card (`dashboard.attention`), the Arrivals rows (CI 1A), the patient file. There is
   no "approve these" queue and no pop-up stream; nothing is raised on screen while staff are with a patient.
3. **The patient does it first; staff handle exceptions.** Every feature is designed so most entries come from the
   patient (one tap) or from an action staff already take (booking a new appointment clears a rebook request).
4. **One click replaces a call, never adds one.** Where we add a click (« Reporté dans l'agenda », « Confirmé par
   téléphone »), it must replace a phone call, a voicemail or a paper note, and §8 counts it.
5. **Undo, never confirm** (CI D5) for desk actions; patients get a 10-minute undo for a cancellation.
6. **Defaults work on day one; every patient-facing feature is off until an administrator switches it on.** At most
   one settings card per phase, inside the existing Settings page.
7. **No health detail in a message.** Templates may only use `firstName`, `clinicName`, `link`, and the clinic phone
   sentences (existing whitelist). No date, time, type, specialty or clinician in an SMS or e-mail; those are on the
   link page.
8. **GSM-7 only in SMS template text** (§6.6): no U+00A0, no ê, ç, ô, î, â, û in SMS bodies. Screens keep Quebec
   typography.
9. **Never decide for a human what the law gives to a human** (§10): no auto-charge, no "insured / not insured", no
   clinical instruction text written by us.
10. **Every write is audited, every patient read by staff is audited** (CI §3.3 actors; `recordListView` for lists).
11. **Status = glyph + word** through `W/shared/status.ts`; v2 layout; glass rules with their fallback; no coloured
    left border; no hard-coded brand colour; WCAG AA; ≥ 44 px targets (48 px on patient pages); works at 390 px.
12. **Every string in fr-CA and en-CA**; public pages keep their own `*.i18n.ts` records and `.pq-*` classes (fe journal).
13. **Lazy everything** beyond `status.ts` and the core dictionary keys; report the build size in each package.
14. **No new external service, no WebSocket, no queue**: Spring `@Scheduled` jobs with `job_locks`, the existing outbox.

---

# FD-1 — Confirm, cancel, rebook by link; call only the non-responders; "work done"

## 6. FD-1 implementable spec

### 6.1 Decisions

| # | Decision | Why |
|---|---|---|
| F1 | Attendance is **columns on `appointments`** (`confirmed_at`, `cancelled_at`, …), not a new status and not a new table. | Same reason as CI D2: a status touches about 15 places. Cancellation keeps the existing `CANCELLED` status. |
| F2 | `appointments.confirmed_at` becomes the **single source** of "the patient confirmed". CI 1B's `appointment_previsits.attendance_confirmed_at` is backfilled into it and no longer written; CI 1B's `POST …/previsit/attendance` stays as an alias that calls `AttendanceService.confirm`. | One truth for the board, the arrivals notice `ATTENDANCE_CONFIRMED`, reminders and reports. Never edit a pushed migration: the old column stays, unused. |
| F3 | Confirm and cancel work at **L0** (link possession, CI §3.2). | Industry norm for reminder links; the patient already sees time and place at L0. Mitigations: 10-minute undo, audit, chip « Annulé par le patient (lien) », the desk sees it at once. [OW] may raise it to L1 later. |
| F4 | Two reminder stages (`first` default 72 h, `second` default 24 h before), **each skipped when already confirmed**. | Kaiser RCT: 3 d + 1 d is best [V]. Skipping confirmed patients halves the SMS bill for engaged patients; the RCT did not test skipping, so this is a cost trade-off and is measured (§11.4). |
| F5 | One reminder text that asks to confirm **or cancel**; the page also shows remaining pre-visit steps. The questionnaire reminder (`APPOINTMENT_REMINDER`) and the pre-visit nudge are not sent within 24 h after an attendance reminder for the same appointment. | Never two messages about one visit in a few hours; cap of 4 automated messages per patient per day still applies. |
| F6 | Self-cancel is allowed **until the start time**; "late" (less than `late_cancel_hours`, default 24, before) is recorded, and the clinic's own policy text (if entered) is shown before the patient confirms. Nothing is charged. | A late online cancellation beats a no-show (the slot may be refilled, FD-2). CMQ conditions need the facts, not a block [V]. |
| F7 | "Cancel and ask for another date" cancels the appointment and sets a rebook request with a closed-list preference (any, morning, afternoon). No free text. | Frees the slot now; no PHI in free text; the message thread exists for anything else. |
| F8 | A rebook request is **auto-resolved** when any new appointment is created for that patient after the request; « Réglé » (one click) covers the rest. | No new chore. |
| F9 | `external_agenda` (default **true**): every patient-made change gets « À reporter dans l'agenda » until staff click « Reporté ». When false (Aftercare is the agenda), no chip. | Most clinics keep the DMÉ agenda (16/16 postings name one); the chip is the honest no-integration version of a feed. |
| F10 | The desk can record "confirmed by phone" (one click) and undo it; it is optional. | Lets the non-responder filter empty itself; costs nothing when skipped. |
| F11 | The link of an appointment the **patient** cancelled stays **readable** (GET only, plus undo) until the end of the original business day, and shows « Annulé le … ». Everything else (questionnaire, messages) follows the CI rule (closed status = 404). | Avoids the "did my cancellation work?" call (PP #2 "must never"). |
| F12 | The "work done" report is **team-level** counts, readable with `APPOINTMENT_READ`; never by staff member. | Makes desk work visible (Thesis) without becoming surveillance; aggregates carry no patient data, so no audit row (like `metrics`). |
| F13 | SMS bodies replace U+00A0 by a plain space at render time; template SMS text is GSM-7 only (test). | Verified: every French SMS is 3 UCS-2 segments today instead of 2 GSM-7 (§6.6). |

### 6.2 Data model and migration

File: `R/db/migration/common/V{n}__fd1_attendance.sql`, where **n is the next free version when FD1-BE-0 starts**
(V11 if CI phases 2 and 3 have shipped with V9 and V10; V9 if FD-1 is built before CI phase 2 — then the lead
renumbers CI phase 2/3 migrations, which are not pushed yet). Portable subset (PostgreSQL + H2 PostgreSQL mode):

```sql
-- appointments: attendance facts (all nullable; existing rows stay null)
ALTER TABLE appointments ADD COLUMN confirmed_at TIMESTAMP(6) WITH TIME ZONE;
ALTER TABLE appointments ADD COLUMN confirmed_source VARCHAR(8);
ALTER TABLE appointments ADD CONSTRAINT appointments_confirmed_source_check
    CHECK (confirmed_source IN ('LINK', 'DESK', 'OFFER'));
ALTER TABLE appointments ADD COLUMN confirmed_by_name VARCHAR(255);
ALTER TABLE appointments ADD CONSTRAINT appointments_confirmed_shape_check CHECK (
    (confirmed_at IS NULL AND confirmed_source IS NULL) OR (confirmed_at IS NOT NULL AND confirmed_source IS NOT NULL));

ALTER TABLE appointments ADD COLUMN cancelled_at TIMESTAMP(6) WITH TIME ZONE;
ALTER TABLE appointments ADD COLUMN cancel_source VARCHAR(8);
ALTER TABLE appointments ADD CONSTRAINT appointments_cancel_source_check CHECK (cancel_source IN ('LINK', 'DESK'));
ALTER TABLE appointments ADD COLUMN cancelled_by_name VARCHAR(255);
ALTER TABLE appointments ADD COLUMN cancel_notice_minutes INTEGER;
ALTER TABLE appointments ADD COLUMN cancelled_from_status VARCHAR(32);   -- open status before a LINK cancellation, for undo

ALTER TABLE appointments ADD COLUMN rebook_requested_at TIMESTAMP(6) WITH TIME ZONE;
ALTER TABLE appointments ADD COLUMN rebook_preference VARCHAR(10);
ALTER TABLE appointments ADD CONSTRAINT appointments_rebook_preference_check
    CHECK (rebook_preference IN ('ANY', 'MORNING', 'AFTERNOON'));
ALTER TABLE appointments ADD COLUMN rebook_resolved_at TIMESTAMP(6) WITH TIME ZONE;
ALTER TABLE appointments ADD COLUMN rebook_resolved_by_name VARCHAR(255);
CREATE INDEX idx_appointments_rebook ON appointments (rebook_requested_at, rebook_resolved_at);

ALTER TABLE appointments ADD COLUMN agenda_change VARCHAR(10);
ALTER TABLE appointments ADD CONSTRAINT appointments_agenda_change_check CHECK (agenda_change IN ('CANCELLED', 'MOVED'));
ALTER TABLE appointments ADD COLUMN agenda_change_at TIMESTAMP(6) WITH TIME ZONE;
ALTER TABLE appointments ADD COLUMN agenda_previous_at TIMESTAMP(6) WITH TIME ZONE;   -- used by FD-2 (MOVED)
ALTER TABLE appointments ADD COLUMN agenda_synced_at TIMESTAMP(6) WITH TIME ZONE;
ALTER TABLE appointments ADD COLUMN agenda_synced_by_name VARCHAR(255);
CREATE INDEX idx_appointments_agenda ON appointments (agenda_change, agenda_synced_at);

-- one truth for "confirmed" (F2); portable correlated update
UPDATE appointments SET confirmed_at = (SELECT p.attendance_confirmed_at FROM appointment_previsits p
                                        WHERE p.appointment_id = appointments.id),
                        confirmed_source = 'LINK'
 WHERE EXISTS (SELECT 1 FROM appointment_previsits p
                WHERE p.appointment_id = appointments.id AND p.attendance_confirmed_at IS NOT NULL);

-- clinic settings (Java defaults equal these)
ALTER TABLE clinic_settings ADD COLUMN attendance_enabled BOOLEAN DEFAULT FALSE NOT NULL;
ALTER TABLE clinic_settings ADD COLUMN attendance_first_hours INTEGER DEFAULT 72;
ALTER TABLE clinic_settings ADD COLUMN attendance_second_hours INTEGER DEFAULT 24;
ALTER TABLE clinic_settings ADD COLUMN self_cancel_enabled BOOLEAN DEFAULT TRUE NOT NULL;
ALTER TABLE clinic_settings ADD COLUMN late_cancel_hours INTEGER DEFAULT 24 NOT NULL;
ALTER TABLE clinic_settings ADD COLUMN cancel_policy_fr VARCHAR(1000);
ALTER TABLE clinic_settings ADD COLUMN cancel_policy_en VARCHAR(1000);
ALTER TABLE clinic_settings ADD COLUMN external_agenda BOOLEAN DEFAULT TRUE NOT NULL;
ALTER TABLE clinic_settings ADD COLUMN attendance_updated_at TIMESTAMP(6) WITH TIME ZONE;
ALTER TABLE clinic_settings ADD COLUMN attendance_updated_by_sub VARCHAR(255);
ALTER TABLE clinic_settings ADD COLUMN attendance_updated_by_name VARCHAR(255);
```

Plus, in the same file, re-create the named constraints with **every value currently in the enums** (re-read the
latest migration first; do not trust a copied list) and:

- `audit_events_action_check` += `APPOINTMENT_CONFIRMED`, `APPOINTMENT_CONFIRMATION_UNDONE`, `APPOINTMENT_CANCELLED`,
  `APPOINTMENT_CANCEL_UNDONE`, `REBOOK_RESOLVED`, `AGENDA_SYNCED`, `ATTENDANCE_SETTINGS_UPDATED`;
- `audit_events_resource_type_check`: no change (`APPOINTMENT`, `CLINIC_SETTINGS` exist);
- `patient_activity_kind_check` += `APPOINTMENT_CONFIRMED`;
- `notification_outbox_template_key_check` += `ATTENDANCE_REMINDER`.

Entities: `Appointment` gets the 19 fields (`@Enumerated(STRING)` for `ConfirmedSource { LINK, DESK, OFFER }`,
`CancelSource { LINK, DESK }`, `RebookPreference { ANY, MORNING, AFTERNOON }`, `AgendaChange { CANCELLED, MOVED }`,
new enums in `M/Enums/`). `ClinicSettings` gets the 11 fields. `IntegrationTest.resetNotificationSettings` resets them
to the SQL defaults. `MigrationTests`: list to `"{n}"`.

Retention of the new appointment columns follows the appointment (no separate purge); flagged [PO] with the rest of the
appointment retention question.

### 6.3 Shared shapes

```jsonc
// AttendanceDTO — appended member "attendance" of AppointmentDTO and AppointmentDetailDTO (staff)
{ "confirmedAt": "2026-12-01T22:10:05Z", "confirmedSource": "LINK",   // LINK | DESK | OFFER, or null
  "confirmedByName": null,                                            // staff name for DESK
  "remindersSent": 1,                                                 // ATTENDANCE_REMINDER rows SENT for this appointment
  "reminderBlocked": null,                                            // NO_CONSENT | NO_CONTACT | DISABLED | null
  "cancelledAt": null, "cancelSource": null, "cancelledByName": null,
  "cancelNoticeMinutes": null, "lateCancel": false,
  "rebook": null,                // { "requestedAt": "…Z", "preference": "MORNING", "resolvedAt": null }
  "agenda": null,                // { "change": "CANCELLED", "since": "…Z", "previousScheduledAt": null } while not synced
  "unconfirmed": false }         // the §6.3.1 predicate; drives « À appeler »

// AttendancePublicDTO — appended member "attendance" of PublicSessionDTO (L0). null for FOLLOW_UP links and when
// attendance_enabled is false. No name, no contact value.
{ "state": "OPEN",                       // OPEN | CONFIRMED | CANCELLED
  "confirmedAt": null,
  "canCancel": true,                     // self_cancel_enabled and now < scheduledAt and status open and not arrived
  "late": false,                         // now > scheduledAt − late_cancel_hours
  "policyFr": null, "policyEn": null,    // clinic texts, shown before a cancellation (both or neither)
  "cancelledAt": null, "undoUntil": null,// undoUntil = cancelledAt + 10 min, only for a LINK cancellation still undoable
  "rebookRequested": false,
  "clinicPhone": "514-555-0100" }        // may be null

// AttentionDTO — GET /api/appointments/attention
{ "generatedAt": "2026-12-01T13:05:00Z",
  "counts": { "unconfirmed": 4, "agenda": 2, "rebook": 1 },
  "unconfirmed": [ /* AttentionRowDTO */ ], "agenda": [ /* … */ ], "rebook": [ /* … */ ] }

// AttentionRowDTO
{ "appointmentId": 91, "scheduledAt": "2026-12-02T09:30:00", "durationMinutes": 30, "type": "POST_OP_FOLLOWUP",
  "clinician": "Dr Bouchard", "location": "Salle 2", "status": "SCHEDULED",
  "patient": { /* DeskPatientDTO, CI §5.1 — never a NAM */ },
  "attendance": { /* AttendanceDTO */ } }
```

#### 6.3.1 Rules (pure, in `M/Services/AttendanceRules.java`, static, no Spring)

| Member | Rule |
|---|---|
| `noticeMinutes(scheduledAt, cancelledAt)` | whole minutes between them, floor, never negative (0 when after start) |
| `isLate(scheduledAt, at, lateHours)` | `at > scheduledAt − lateHours` (0 hours → never late) |
| `undoUntil(a)` | `cancelledAt + 10 min` when `cancel_source = LINK`, status `CANCELLED`, and `scheduledAt` is still in the future; else null |
| `unconfirmed(a, now, settings, remindersSent, blocked)` | open status, not arrived (CI `arrived_at` null), `confirmed_at` null, `scheduledAt` in `(now, now + window]` where `window = max(first, second)` hours, or the next business day when both are null; **and** (`remindersSent ≥ 1` **or** `blocked != null`). Before the first reminder went out, a row is not « À appeler ». |
| `reminderBlocked(patient, settings, channel availability)` | `DISABLED` when `attendance_enabled` is false or both stages are null; `NO_CONTACT` when the patient has no e-mail and no phone; `NO_CONSENT` when `contact_consent != GRANTED` (`NotificationService.enqueue` throws `NO_CONSENT`, journal 2026-11-27); else null |

### 6.4 API

All JSON; local date-times `yyyy-MM-dd'T'HH:mm:ss` America/Toronto; instants ISO-8601 `Z`. `Cache-Control: no-store` on
every public response.

#### 6.4.1 Public (under `/api/public/q/{code}/…`; per-code bucket; actor `patient:link:{linkId}`, name `Patient`)

Unknown, revoked or expired code → the existing uniform `404 NOT_FOUND` "Link is invalid or expired". A `FOLLOW_UP`
link or `attendance_enabled = false` → `409 ATTENDANCE_DISABLED` on the three `attendance/*` endpoints.

| Endpoint | Request | Success | Errors |
|---|---|---|---|
| `GET /api/public/q/{code}` (existing) | — | `PublicSessionDTO` + `attendance` (appended). For an appointment the patient cancelled (F11): `questionnaire: null`, `submitted` as stored, `attendance.state = "CANCELLED"` | 404 |
| `POST …/attendance/confirm` | none (ignored) | `200 AttendancePublicDTO`; first time only: `confirmed_at = now`, source `LINK`; audit `APPOINTMENT_CONFIRMED`, detail `source=LINK`; timeline `APPOINTMENT_CONFIRMED` (`Attendance confirmed` / `Présence confirmée`, actor type `PATIENT`). Second call: 200, nothing written | `409 INVALID_STATE` when closed or arrived; `409 ATTENDANCE_DISABLED` |
| `POST …/attendance/cancel` | `{ "rebook": false, "preference": null }` (`preference` only with `rebook: true`; default `ANY`) | `200 AttendancePublicDTO` (state `CANCELLED`, `undoUntil`). Writes, in one transaction with `findByIdForUpdate`: status `CANCELLED` through `AppointmentService.cancel(a, CancelSource.LINK, actor)` (§6.4.3), `rebook_*` when asked, `agenda_change = CANCELLED` when `external_agenda`. Already cancelled by link → 200 unchanged | `409 SELF_CANCEL_DISABLED` (setting off; UI shows the phone); `409 INVALID_STATE` (closed by staff, arrived, or `now ≥ scheduledAt`); `400 VALIDATION_FAILED` (`preference`) |
| `POST …/attendance/undo-cancel` | none | `200 AttendancePublicDTO` (state back to `CONFIRMED`: undo counts as a confirmation, source `LINK`). Restores `cancelled_from_status` (an open status: `SCHEDULED`, `READY` or `NEEDS_REVIEW`). Clears `cancelled_*`, `cancel_*`, `rebook_*`, `agenda_*`. Audit `APPOINTMENT_CANCEL_UNDONE` | `409 UNDO_EXPIRED` (after `undoUntil`, or FD-2 took the slot) |

`AppointmentService.linkReadable(a, now, zone)` (new, F11) = `linkUsable(a, now, zone)` **or** (`status = CANCELLED`
and `cancel_source = LINK` and `now` before the start of the day after the business date of `scheduledAt`). Only the
GET above and `undo-cancel` use it; every other public endpoint keeps `linkUsable`.

Changes to CI 1B: `POST …/previsit/attendance {attending: true}` calls `AttendanceService.confirm`; it now also works
when `previsit_enabled` is false **if** `attendance_enabled` is true (otherwise unchanged). `PrevisitRowDTO
.attendanceConfirmedAt` reads `appointments.confirmed_at`. The 1B "Je ne peux pas venir" panel becomes the FD-1 cancel
panel (§6.7.1) when `attendance.canCancel`, and keeps the phone-only panel otherwise.

#### 6.4.2 Staff

| Endpoint | Permission | Request → response | Notes |
|---|---|---|---|
| `GET /api/appointments/attention` | `APPOINTMENT_READ` | optional `kind=UNCONFIRMED\|AGENDA\|REBOOK` (absent = all three) → `200 AttentionDTO` | `unconfirmed`: §6.3.1 predicate, by `scheduledAt`. `agenda`: `agenda_change` not null and `agenda_synced_at` null, any date, oldest first. `rebook`: `rebook_requested_at` not null and `rebook_resolved_at` null, oldest first. Max 200 per group (`counts` are exact). One query per group + one batch for reminder counts (no N+1). Audit after the read: `recordListView(actor, patient ids, "list=attention")` (CI §4). Bad `kind` → 400. |
| `POST /api/appointments/{id}/confirmation` | `APPOINTMENT_WRITE` | — → `200 AppointmentDTO` | `confirmed_at = now`, source `DESK`, `confirmed_by_name`. Already confirmed → 200 unchanged. `409 INVALID_STATE` when closed. Audit `APPOINTMENT_CONFIRMED` detail `source=DESK`; timeline `APPOINTMENT_CONFIRMED` (staff actor, `Confirmed by phone` / `Présence confirmée par téléphone`). |
| `DELETE /api/appointments/{id}/confirmation` | `APPOINTMENT_WRITE` | — → `200 AppointmentDTO` | Only a `DESK` confirmation can be undone by staff (a patient's stays); otherwise `409 INVALID_STATE`. Audit `APPOINTMENT_CONFIRMATION_UNDONE`. |
| `POST /api/appointments/{id}/agenda-synced` | `APPOINTMENT_WRITE` | `{}` (FD-2 adds `"offer": true`) → `200 AppointmentDTO` | Sets `agenda_synced_at`, `agenda_synced_by_name`. Nothing pending → 200 unchanged. Audit `AGENDA_SYNCED`, detail `change=CANCELLED`. |
| `POST /api/appointments/{id}/rebook-resolved` | `APPOINTMENT_WRITE` | — → `200 AppointmentDTO` | Sets `rebook_resolved_at`, `rebook_resolved_by_name`. No open request → 200 unchanged. Audit `REBOOK_RESOLVED`, detail `by=desk`. |
| `GET /api/settings/attendance` | `SETTINGS_MANAGE` | → `AttendanceSettingsDTO` | |
| `PUT /api/settings/attendance` | `SETTINGS_MANAGE` | `AttendanceSettingsDTO` without `updated*` → stored DTO | Validation: `firstReminderHours` null or 24–168; `secondReminderHours` null or 2–72; when both set, `second < first`; `lateCancelHours` 0–72; policy texts both null or both non-blank, max 1000, plain text. Audit `ATTENDANCE_SETTINGS_UPDATED` / `CLINIC_SETTINGS`, detail = changed field names. |
| `GET /api/reports/desk` | `APPOINTMENT_READ` | `from`, `to` (dates, default the last 7 days ending today, max 366 days) → `200 DeskReportDTO` | Aggregates only; no audit row. |

```jsonc
// AttendanceSettingsDTO
{ "attendanceEnabled": false, "firstReminderHours": 72, "secondReminderHours": 24,
  "selfCancelEnabled": true, "lateCancelHours": 24, "cancelPolicyFr": null, "cancelPolicyEn": null,
  "externalAgenda": true, "updatedAt": null, "updatedByName": null }

// DeskReportDTO — team-level counts in [from, to]; a member is null when its feature is off or not yet built
{ "from": "2026-11-24", "to": "2026-11-30", "generatedAt": "…Z",
  "byPatients": { "confirmedByLink": 41, "cancelledByLink": 6, "lateCancelledByLink": 1, "rebookRequests": 2,
                  "previsitsCompleted": 18, "contactConfirmedAtHome": 12, "contactChangesProposed": 3,
                  "offersAccepted": null },
  "byDesk":     { "arrivalsRecorded": 120, "walkIns": 7, "confirmedByPhone": 5, "agendaMirrored": 6,
                  "contactChangesApplied": 3, "cardsCaptured": 9, "linksSent": 4 },
  "automatic":  { "remindersSent": 88, "remindersBlocked": 11, "offersSent": null, "slotsRefilled": null,
                  "minutesRefilled": null },
  "appointments": { "total": 140, "noShows": 3, "noShowRate": 0.021 } }
```

Sources (counts by business date of the event, America/Toronto): `appointments` columns for confirmations,
cancellations, rebook, agenda, arrivals (CI `arrived_at`, `arrival_source`, `walk_in`); `notification_outbox` for
reminders (status `SENT`) and links sent manually (`automated = false`); `audit_events` counts by action for
`PREVISIT_COMPLETED`, `CONTACT_CONFIRMED`, `CHANGE_REQUEST_SUBMITTED`/`APPLIED`, `HEALTH_NUMBER_SET` with detail
`source=desk` (CI). **The DTO has no staff name, sub or id anywhere** (test, F12).

#### 6.4.3 Changes to existing endpoints and services

| Where | Change |
|---|---|
| `AppointmentService.changeStatus(… CANCELLED …)` (desk) | goes through the new `cancel(a, CancelSource.DESK, actor)`: sets `cancelled_at`, `cancel_source = DESK`, `cancelled_by_name`, `cancel_notice_minutes`; no `agenda_change` (the desk is already in its agenda); audit `APPOINTMENT_CANCELLED` detail `source=DESK; from=<old status>; late=<bool>`. `COMPLETED` / `NO_SHOW` unchanged. |
| `AppointmentService.cancel` (shared) | also the new `outboxRepository.cancelPendingForAppointment(appointmentId, now)` (the existing `cancelPending` is per patient and channel) for that appointment's rows (reminders, nudges), the timeline row (existing `APPOINTMENT_STATUS_CHANGED`; patient actor text `Cancelled by the patient (link)` / `Annulé par le patient (lien)`), and for `LINK` the audit `APPOINTMENT_CANCELLED` detail `source=LINK; from=<old status>; late=<bool>; rebook=<bool>`. |
| `AppointmentService.create` and CI walk-in | after the insert: every unresolved rebook request of that patient gets `rebook_resolved_at = now`, `rebook_resolved_by_name` = creating staff name; audit `REBOOK_RESOLVED` detail `by=new-appointment`. |
| `AppointmentDTO`, `AppointmentDetailDTO` | append `AttendanceDTO attendance` (both records; they are separate, journal 2026-11-27). Built by `AttendanceViews` with one batch query for reminder counts per list. |
| `PublicSessionDTO` | append `AttendancePublicDTO attendance`. |
| `NotificationDispatcher.notApplicable` | `ATTENDANCE_REMINDER` not applicable when, at send time, the appointment is closed, arrived, or `confirmed_at` is set. |
| `AppointmentReminderJob`, CI `PrevisitNudgeJob` | skip an appointment that has an `ATTENDANCE_REMINDER` outbox row created in the last 24 h (F5). New repository method `existsByAppointmentIdAndTemplateAndCreatedAtAfter`. |
| Dashboard data (`/api/appointments/metrics`) | unchanged; the dashboard card calls `attention` for its counts (one request). |

### 6.5 Policy, audit, state machines

`AccessPolicy.RULES` and `T/security/AccessMatrix.ROWS`, same row at the same index, roles `ALL` except the settings
rows (`ADMIN_ONLY`):

| # | Method | Pattern | Permission | Insert directly after |
|---|---|---|---|---|
| 1 | GET | `/api/appointments/attention` | `APPOINTMENT_READ` | `GET /api/appointments/arrivals` (CI 1A row 5; so it is before `GET /api/appointments/*`) |
| 2 | POST | `/api/appointments/*/confirmation` | `APPOINTMENT_WRITE` | `DELETE /api/appointments/*/arrival` (CI 1A row 7) |
| 3 | DELETE | `/api/appointments/*/confirmation` | `APPOINTMENT_WRITE` | row 2 |
| 4 | POST | `/api/appointments/*/agenda-synced` | `APPOINTMENT_WRITE` | row 3 |
| 5 | POST | `/api/appointments/*/rebook-resolved` | `APPOINTMENT_WRITE` | row 4 |
| 6 | GET | `/api/settings/attendance` | `SETTINGS_MANAGE` | `PUT /api/settings/previsit` (CI 1B) |
| 7 | PUT | `/api/settings/attendance` | `SETTINGS_MANAGE` | row 6 |
| 8 | GET | `/api/reports/desk` | `APPOINTMENT_READ` | `GET /api/reports/summary` |

`AccessMatrixTests` (`{}` and `999999`) for an allowed role: row 1 → 200; rows 2–5 → 404; row 6 → 200; row 7 → 400
(`{}` lacks `attendanceEnabled`; declare it `@NotNull Boolean` so the body answers `VALIDATION_FAILED`); row 8 → 200. **No new permission**:
`MeControllerTests` unchanged. The web allow-list already covers `/appointments/*`, `/settings/*`, `/reports/*`
(21 entries unchanged). Explicit policy decision: RECEPTION may record a phone confirmation, mark agenda mirrored and
resolve rebook requests (same roles that may already cancel and edit appointments).

| Audit event | Resource | Written | Detail (closed vocabulary) |
|---|---|---|---|
| `APPOINTMENT_CONFIRMED` | `APPOINTMENT` | confirm by link, by desk | `source=LINK` / `source=DESK` |
| `APPOINTMENT_CONFIRMATION_UNDONE` | `APPOINTMENT` | desk undo | — |
| `APPOINTMENT_CANCELLED` | `APPOINTMENT` | any cancellation | `source=LINK\|DESK; from=<status>; late=<bool>; rebook=<bool>` |
| `APPOINTMENT_CANCEL_UNDONE` | `APPOINTMENT` | patient undo | `from=<restored status>` |
| `REBOOK_RESOLVED` | `APPOINTMENT` | auto or click | `by=new-appointment` / `by=desk` |
| `AGENDA_SYNCED` | `APPOINTMENT` | click | `change=CANCELLED\|MOVED` |
| `ATTENDANCE_SETTINGS_UPDATED` | `CLINIC_SETTINGS` | settings save | changed field names |
| `APPOINTMENT_LIST_VIEWED` (CI) | `APPOINTMENT` | `GET attention` | `list=attention` |

State machine (per appointment, beside `status` and CI arrival):

```
OPEN ──link confirm / desk confirm──▶ CONFIRMED ──desk undo (DESK only)──▶ OPEN
OPEN|CONFIRMED ──link cancel (before start)──▶ CANCELLED(LINK) ──undo ≤ 10 min, before start──▶ CONFIRMED
OPEN|CONFIRMED ──desk cancel (existing status action)──▶ CANCELLED(DESK)
CANCELLED(LINK) with external_agenda ──"Reporté"──▶ agenda synced
rebook requested ──new appointment for the patient | "Réglé"──▶ resolved
```

### 6.6 Notification templates and the SMS segment fix

Verified on 2026-11-27 with a GSM 03.38 table against `NotificationTemplates` and a 77-character link
(`https://app.example-clinique.ca/q/` + 43): the French `APPOINTMENT_LINK` SMS is 186 characters and, because of
the U+00A0 before each `:`, is encoded UCS-2 → **3 segments**; the same text with a plain space is GSM-7 →
**2 segments**. The CI 1B `PREVISIT_NUDGE` French text as written (174 characters with U+00A0) is also 3 segments.
English texts are already 2. Rule from FD-1 on:

- `NotificationTemplates.sms(...)` replaces U+00A0 and U+202F by U+0020 in the **rendered SMS body** (subjects and
  e-mail bodies unchanged). The template constants keep U+00A0 so e-mail keeps Quebec typography.
- New test: for every template and both languages, the SMS template text (placeholders removed) contains only GSM-7
  characters after that replacement. Names are substituted as they are; a first name or clinic name with ê/ç/î can
  still force UCS-2 (accepted; it is the person's name).
- Wording of new templates avoids ê, ç, ô, î, â, û in SMS text.

Templates (all **placeholders until the privacy officer and a Quebec translator sign off**; no date, time, type or
specialty; existing footer on e-mails):

| Template | SMS fr-CA | SMS en-CA | Subject fr-CA | Subject en-CA |
|---|---|---|---|---|
| `ATTENDANCE_REMINDER` (new) | `{clinicName} : Bonjour {firstName}, merci de confirmer votre rendez-vous, ou de l'annuler, en un clic : {link}` (185 characters with the sample link → GSM-7, 2 segments) | `{clinicName}: Hi {firstName}, please confirm or cancel your appointment in one tap: {link}` (165 → 2) | `{clinicName} – Confirmez votre rendez-vous` | `{clinicName} - Please confirm your appointment` |

`AttendanceReminderJob` (new, `M/Services/notifications/`, cron `0 */15 * * * *` Toronto, lock `attendance-reminder`,
`@ConditionalOnProperty aftercare.jobs.enabled`): when `attendance_enabled`; for each stage `s` in (first, second)
with hours `h` not null: candidates = open appointments, not arrived, `confirmed_at` null, `scheduled_at` in
`(now, now + h]`, `created_at` before `scheduled_at − h` (booked inside the window → skip, as the existing job does);
for stage 1 also skip when `scheduled_at ≤ now + second` (the second stage will cover it);
`notifications.enqueueAutomated(ATTENDANCE_REMINDER, patientId, null, appointmentId, "ATTENDANCE_REMINDER:" + s + ":" + id)`.
Quiet hours and the cap of 4 automated messages per patient per day apply unchanged. No message is sent for a
cancellation (the screen confirms it; F11).

### 6.7 Frontend

#### 6.7.1 Patient page `/q/:code` (existing `PatientQuestionnaireModule`)

New component `pq-attendance` (in the module), shown at the top of the page for `APPOINTMENT_INTAKE` when
`session.attendance` is not null; with CI 1B on, `pq-step-intro`'s two buttons are this component's buttons (the
intro keeps its other content). States:

| State | Content | Actions |
|---|---|---|
| `open` | Appointment date, time and place (already shown today) | « Oui, je serai là » (primary) · « Je ne peux pas venir » |
| `confirmed` | « Présence confirmée ✓ » + the time | small link « Je ne peux plus venir » |
| `cant-come` | When `late` and a policy text exists: the text (18 px, scrollable). Two radio cards: « Annuler mon rendez-vous » · « Annuler et demander une autre date » (then three radios: « N'importe quand », « Le matin », « L'après-midi »). When `canCancel` is false: « Appelez la clinique au {phone} » only | « Confirmer l'annulation » (primary) · « Retour » |
| `cancelled` | « Rendez-vous annulé le 1er déc. à 21 h 14. » + when `rebookRequested`: « La clinique vous proposera une autre date. » + clinic phone | « Annuler l'annulation » while `undoUntil` is in the future (shows the remaining minutes) |
| `error` | Every error has a next step and the clinic phone; `409 INVALID_STATE` → « Ce rendez-vous ne peut plus être modifié en ligne. Appelez la clinique au {phone}. » | « Réessayer » |

Rules: one primary button per screen; ≥ 48 px controls; 560 px column; 390 px single column; no `t` pipe and none of
the shared components that use it (`.pq-*` classes in `S/patient.css`); texts in a new record pair
`W/components/patient-questionnaire/patient-attendance.i18n.ts` (`ATTENDANCE_TEXT`, fr/en), added to
`W/i18n/dictionaries.spec.ts` `PAIRS`; dates through the fr-CA/en-CA formatters in America/Toronto. Services:
`PublicQuestionnaire.service.ts` gains `confirmAttendance(code)`, `cancelAttendance(code, body)`, `undoCancel(code)`;
`models/public-session.model.ts` gains `attendance`. The existing spec with a throwing `StaffAuth` is extended to the
three calls (no staff token on public paths).

#### 6.7.2 Staff screens (reuse; no new route, no new top-bar item)

| Where | Change |
|---|---|
| `W/shared/status.ts` | `attendanceChips(att: Attendance): ChipSpec[]` — `confirmed` « Présence confirmée » (good ✓); `unconfirmed` « Sans réponse » (neutral —); `reminderBlocked` « Aucun rappel possible » (warning ●); `cancelledByLink` « Annulé par le patient » (info ℹ); `late` « Annulé moins de {h} h avant » (warning ●); `agenda` « À reporter dans l'agenda » (warning ●); `rebook` « À reprogrammer » (info ℹ). Unknown values → no chip. |
| Appointments page (`appointments.component.*`, `appointment-board.ts`) | In the existing toolbar, after the Day / Week / Arrivals pill group, a second `.pill-group` of filters: « Tout » · « À appeler (n) » · « À reporter (n) » · « À reprogrammer (n) » (counts from one `attention` call; hidden pills when n = 0 and the filter is not active). A filter replaces the board body by the matching rows (same row markup, across days, grouped by date). Row chips from `attendanceChips`. Row actions (`*appCan="'APPOINTMENT_WRITE'"`, ghost buttons, no confirm dialog, undo toast): « Confirmé par téléphone » on `unconfirmed` rows; « Reporté » on `agenda` rows; « Réglé » on `rebook` rows; the existing « Nouveau rendez-vous » pre-filled with the patient on `rebook` rows (creating it auto-resolves). The clinic phone of the patient is not shown in the list (open the file, as today). |
| Appointment detail (`appointment-detail/**`) | An « Présence » block in the existing summary card: confirmation line (who/when), reminders sent, blocked reason, cancellation facts (time, notice « 26 h avant », source), rebook request, agenda state; the three actions above. |
| Dashboard (`dashboard/**`) | The existing « À surveiller » card (`#needs-attention-title`) gains up to three lines « 4 rendez-vous de demain sans réponse », « 2 changements à reporter dans l'agenda », « 1 patient à reprogrammer », each a link to `/appointments?filter=unconfirmed|agenda|rebook`. No new card. |
| Arrivals (CI 1A `front-desk/**`) | The hero sub-line gains, collapsed by default (`<details>`): « Cette semaine : 41 confirmations par les patients · 6 annulations en ligne · 120 arrivées » from `GET /api/reports/desk`; the CI notice `ATTENDANCE_CONFIRMED` now reads `attendance.confirmedAt`. |
| Reports (`reports/**`) | A card « Travail de l'accueil » with three columns « Fait par les patients », « Fait par l'accueil », « Envoyé automatiquement » (plain numbers, no per-person data, no chart library). |
| Settings (`settings/**`) | New card component `attendance-settings` in the existing notifications tab: switch « Rappels de présence », two hour fields (« Premier rappel (heures avant) » 72, « Second rappel » 24, empty = off), switch « Annulation en ligne », « Annulation tardive (heures) » 24, two policy text areas marked « Texte à valider par la clinique et le responsable de la protection des renseignements », switch « Notre agenda principal est un autre logiciel » (`externalAgenda`). |

i18n: core keys `chip.att.*` (7 chips), `appts.filter.*` (4), `appts.att.*` (block labels and 3 actions),
`dashboard.attention.att.*` (3), `api.error.ATTENDANCE_DISABLED|SELF_CANCEL_DISABLED|UNDO_EXPIRED`; pages keys
`settings.attendance.*`, `reports.desk.*`; frontDesk keys `fd.hero.week.*`; public `ATTENDANCE_TEXT`. French: « courriel »,
non-breaking space before `:`, `?`, `%`; no gendered participles on chips. `npm run i18n:check` 0 findings.

### 6.8 Work packages (disjoint file ownership)

**Shared files — one owner in FD-1** (a package never edits a file it does not own; it reports the need to the lead):

| Shared file | FD-1 owner |
|---|---|
| `M/config/security/AccessPolicy.java` + `T/security/AccessMatrix.java` | FD1-BE-0 |
| Flyway `V{n}`, `T/migration/MigrationTests.java`, `T/support/IntegrationTest.java` (reset) | FD1-BE-0 |
| Enums `AuditAction`, `ActivityKind`, `NotificationTemplate`, new `ConfirmedSource`, `CancelSource`, `RebookPreference`, `AgendaChange` | FD1-BE-0 |
| `M/Models/Appointment.java`, `M/Models/ClinicSettings.java` | FD1-BE-0 |
| `M/Services/notifications/NotificationTemplates.java` | FD1-BE-0 adds the four `ATTENDANCE_REMINDER` strings; then FD1-BE-C (segment fix) |
| `M/Services/AppointmentService.java`, `M/Models/Dto/AppointmentDTO.java`, `AppointmentDetailDTO.java` | FD1-BE-A |
| `M/Services/notifications/NotificationDispatcher.java`, `AppointmentReminderJob.java`, CI `PrevisitNudgeJob.java` | FD1-BE-C |
| `W/shared/status.ts`, `W/i18n/dict/core.*.ts`, `W/i18n/api-errors.ts`, `W/models/appointment.model.ts`, `W/Services/Appointment.service.ts`, `W/testing/fixtures.ts` | FD1-FE-0 |
| `W/i18n/dictionaries.spec.ts` | FD1-FE-A (`PAIRS` entry) |
| `W/i18n/dict/pages.*.ts`, `W/i18n/dict/front-desk.*.ts` | FD1-FE-C |

**FD1-BE-0 — backend contract (first).** Owns the shared rows above, plus: create `M/Models/Dto/AttendanceDTO.java`,
`AttendancePublicDTO.java`, `AttentionDTO.java`, `AttentionRowDTO.java`, `AttendanceSettingsDTO.java`,
`DeskReportDTO.java`, `CancelRequest.java`; create `M/Services/AttendanceRules.java` (§6.3.1) and
`M/Services/AttendanceViews.java` (builds `AttendanceDTO` lists with one batch reminder-count query; add
`NotificationOutboxRepository.countSentByAppointmentIds(template, ids)`,
`existsByAppointmentIdAndTemplateAndCreatedAtAfter` and `cancelPendingForAppointment`); create `T/Services/AttendanceRulesTests.java`.
Acceptance: `mvn test` green except `AccessPolicyCoverageTests` for the 8 new rows; migration runs on H2 and on
PostgreSQL 16 against a database with CI 1B rows and backfills `confirmed_at` from `appointment_previsits`; the rules
truth table (late at exactly 24 h is not late, 23 h 59 is; undo at 10 min 0 s is expired; unconfirmed before the first
reminder is false); `NotificationTemplatesTests` green with the new template.

**FD1-BE-A — patient actions and appointment service (after BE-0; parallel with B, C).** Owns: create
`M/controller/PublicAttendanceController.java`, `M/Services/AttendanceService.java` (`confirm`, `confirmByDesk`,
`undoDeskConfirmation`, `cancel`, `undoCancel` — all `@Transactional`, `findByIdForUpdate`); edit
`M/Services/AppointmentService.java` (`cancel`, `linkReadable`, `create` resolves rebook, `toDto` attendance),
`M/Models/Dto/AppointmentDTO.java`, `AppointmentDetailDTO.java`, `M/Models/Dto/PublicSessionDTO.java`,
`M/Services/PublicQuestionnaireService.java` (attendance member, cancelled read), CI `M/Services/PrevisitService.java`
(alias, F2), CI `M/Services/PrevisitStatus.java` (`rowView` reads `confirmed_at`), `M/Services/ActivityTexts.java`;
create `T/controller/PublicAttendanceTests.java`, `T/Services/AttendanceServiceTests.java`; edit
`T/controller/AppointmentControllerTests.java`, `T/controller/PublicQuestionnaireControllerTests.java`, CI
`T/controller/PublicPrevisitTests.java`, `T/Services/ActivityTextsTests.java`, `T/controller/ActivityFrenchTextsTests.java`.
Acceptance:
- Confirm twice → one audit row, one timeline row. Cancel → status `CANCELLED`, `cancel_source = LINK`,
  `cancel_notice_minutes` correct, pending outbox rows for that appointment `CANCELLED`, `agenda_change = CANCELLED`
  only when `external_agenda`; JSON has `undoUntil`. Undo at 9 min → status restored (READY stays READY), columns
  cleared, `confirmed_at` set; at 11 min → `409 UNDO_EXPIRED`.
- After a link cancellation `GET /api/public/q/{code}` answers 200 with `state = CANCELLED` until 00:00 the day after
  the appointment date and 404 after; `POST /api/public/q/{code}` (questionnaire) and `…/messages` answer 404 at once.
- A desk-cancelled appointment's link answers 404 (unchanged).
- `self_cancel_enabled = false` → 409 `SELF_CANCEL_DISABLED`; after start → 409 `INVALID_STATE`; arrived → 409.
- Creating a new appointment for a patient with an open rebook request resolves it (audit `by=new-appointment`).
- With CI 1B on and FD-1 off, every 1B test passes unchanged; with both on, `previsit/attendance` writes
  `appointments.confirmed_at`.
- No public response contains the last name, the date of birth, a contact value or a NAM (raw JSON assertion).

**FD1-BE-B — desk endpoints, settings, report (after BE-0; parallel).** Owns: create
`M/controller/AttendanceDeskController.java` (attention, confirmation POST/DELETE, agenda-synced, rebook-resolved),
`M/Services/AttentionService.java`, `M/Services/DeskReportService.java`, `M/Repositories/DeskReportRepository.java`
(JPQL/native counts); edit `M/controller/SettingsController.java`, `M/Services/ClinicSettingsService.java`,
`M/controller/ReportController.java`; create `T/controller/AttentionTests.java`, `AttendanceDeskTests.java`,
`AttendanceSettingsTests.java`, `DeskReportTests.java`. Uses `AttendanceService` from BE-A only through its
signatures in this section (code against them; the lead merges).
Acceptance: `attention` groups follow §6.3.1 and §6.4.2 for a fixture of 8 appointments created by the test
(assert only on ids the test created — the H2 test database is shared, journal 2026-11-27); a bounded number of SQL
statements for 50 rows; first call writes one `APPOINTMENT_LIST_VIEWED` per patient, repeated calls none; RECEPTION
gets 200 on all five appointment rows and 403 on both settings rows; settings validation table; `DeskReportDTO` JSON
contains no `Sub`, `byName`, staff id or patient field (raw JSON scan) and counts match the fixture.

**FD1-BE-C — reminders and SMS cost (after BE-0; parallel).** Owns: create
`M/Services/notifications/AttendanceReminderJob.java`; edit `NotificationTemplates.java` (U+00A0 → space in SMS
bodies), `NotificationDispatcher.java` (`notApplicable`), `AppointmentReminderJob.java` and CI `PrevisitNudgeJob.java`
(24-hour skip); create `T/Services/notifications/AttendanceReminderJobTests.java`, `SmsEncodingTests.java`; edit
`NotificationTemplatesTests.java`, `ReminderJobTests.java`, `NotificationDispatcherTests.java`, CI
`PrevisitNudgeJobTests.java`.
Acceptance: an appointment 70 h ahead created a week ago gets stage 1 once (dedupe); 23 h ahead gets stage 2 once; a
confirmed one gets neither; one booked 10 h ahead gets nothing; quiet hours delay it; the questionnaire reminder is not
enqueued within 24 h after an attendance reminder; a row that became confirmed between enqueue and send is `SKIPPED`;
`SmsEncodingTests`: every SMS template text in both languages is GSM-7 after the replacement, and the rendered French
`APPOINTMENT_LINK` with a 77-character link is ≤ 306 characters (2 segments); e-mail subjects still contain U+00A0.

**FD1-FE-0 — web contract (first).** Owns its shared rows above: `Attendance`, `AttentionRow`, `Attention` types in
`appointment.model.ts`; `AppointmentService.attention(kind?)`, `confirm(id)`, `unconfirm(id)`, `agendaSynced(id,
body?)`, `rebookResolved(id)` (+ spec); `attendanceChips` in `status.ts` (+ spec: unknown → none; glyph + word);
core keys; three API error keys; fixtures builders.
Acceptance: build under budget (report the number); `i18n:check` 0; unit tests green.

**FD1-FE-A — patient page (parallel).** Owns `W/components/patient-questionnaire/**`,
`W/Services/PublicQuestionnaire.service.ts` (+ spec), `W/models/public-session.model.ts`, `S/patient.css`,
`W/i18n/dictionaries.spec.ts` (`PAIRS` entry).
Acceptance: §6.7.1; with `attendance: null` the page is exactly as before (existing specs untouched); undo countdown
stops at 0 and the button disappears; no call asks `StaffAuth` for a token; French/English parity and Quebec
typography; screenshots at 390 × 844 and 1440 × 900 of every state in both languages; controls ≥ 48 px; AA contrast.

**FD1-FE-B — appointment screens and dashboard (parallel).** Owns `W/components/appointments/**` (except
`appointments-pages.module.ts` routes, unchanged), `W/components/appointment-detail/**`, `W/components/dashboard/**`.
Acceptance: §6.7.2 rows "Appointments page", "Appointment detail", "Dashboard"; the filter is reflected in
`?filter=` and survives reload; « Confirmé par téléphone » sends one request and the row leaves « À appeler » without a
reload; an undo toast (6 s) reverses it with `DELETE`; buttons hidden without `APPOINTMENT_WRITE` (component specs
with `providePermissions(role)`); no `window.confirm`; status glyph + word; no coloured left border; 390 px OK.
`DashboardComponent` is eager (fe journal 2026-11-27): its change counts toward the initial bundle — keep it to the
three lines and one service call, and report the initial-bundle size from the build warning text, not the exit code.

**FD1-FE-C — settings, reports, arrivals hero (parallel).** Owns `W/components/settings/**` (new
`attendance-settings` component and its placement), `W/Services/Settings.service.ts` (+ spec), `W/models/settings.model.ts`,
`W/components/reports/**`, `W/Services/Report.service.ts` (+ spec), `W/models/report.model.ts`,
`W/components/front-desk/arrivals/**` (hero line only), `W/i18n/dict/pages.*.ts`, `W/i18n/dict/front-desk.*.ts`.
Acceptance: settings card visible to ADMIN only; validation messages for every rule of §6.4.2; « Travail de
l'accueil » shows exactly the API numbers and no names; the hero line is collapsed by default and costs one request
per page load (not per poll).

**Integration gate (lead).** `mvn test` fully green including `AccessPolicyCoverageTests`; `npm run build` (budget),
`npm run i18n:check`, unit tests; database reset; the script of §6.9 in French and English at 1440 × 900 and 390 × 844;
grep the API log for a NAM and for a phone number pattern (none).

### 6.9 End-to-end script (FD-1)

Setup: reset the database, start API (`local`) and web; as ADMIN, Settings → notifications → « Rappels de présence »
on, first 72, second 24, « Annulation en ligne » on, policy texts « Texte d'essai » fr/en, « agenda principal est un
autre logiciel » on; e-mail channel on (the `LoggingSender` logs sends). Test data: as ADMIN create patient
« Zzz-Test Presence » (e-mail `zzz-test-presence@example.invalid`, consent granted in the file) with a
`POST_OP_FOLLOWUP` appointment **in two days at 10:00** (it gets a link; copy it from the appointment detail), and
patient « Zzz-Test Sansrappel » (e-mail `zzz-test-sansrappel@example.invalid`, consent left « sans réponse ») with an
appointment at the same time. Reminder timing itself (stages, booked-inside-window skip, quiet hours) is proven by the
FD1-BE-C tests, not by this script: an appointment booked inside a stage window never gets that stage, so a live check
would need a day of waiting.

| # | Who | Action | Expected |
|---|---|---|---|
| 1 | RECEPTION | Appointments → filter « À appeler » | « Zzz-Test Sansrappel » is listed with « Aucun rappel possible »; « Zzz-Test Presence » is not (no reminder sent yet) |
| 2 | RECEPTION | day board of that date | Zzz-Test Presence has no attendance chip; Sansrappel has « Aucun rappel possible » |
| 3 | Patient | open the link in a private window | confirm block; « Oui, je serai là » → « Présence confirmée ✓ » |
| 4 | RECEPTION | day board of that date | Zzz-Test Presence now has « Présence confirmée »; « Confirmé par téléphone » on Sansrappel's row in « À appeler » removes it from the filter, the toast's « Annuler » brings it back |
| 5 | Patient | « Je ne peux plus venir » → « Annuler et demander une autre date » → « Le matin » → confirm | the policy text was shown only if within 24 h; « Rendez-vous annulé le … »; « Annuler l'annulation » with minutes left |
| 6 | Patient | « Annuler l'annulation » | back to « Présence confirmée ✓ »; the board row is open again |
| 7 | Patient | cancel again (no rebook) and wait 11 minutes | undo button gone; reload shows the cancelled screen |
| 8 | RECEPTION | dashboard « À surveiller » | « 1 changement à reporter dans l'agenda » → link opens the « À reporter » filter |
| 9 | RECEPTION | « Reporté » | the row disappears; undo toast for 6 s |
| 10 | Patient | as step 5 with rebook on a second test appointment | row in « À reprogrammer »; RECEPTION creates a new appointment for the patient from the row → the row leaves the filter by itself |
| 11 | ADMIN | Reports → « Travail de l'accueil » | 1 confirmation, 2 cancellations by patients (1 with rebook), 1 agenda mirrored; no staff name anywhere |
| 12 | ADMIN | the patient's access log | rows « Patient » for confirm/cancel/undo with closed-vocabulary details; « Dev Reception » for « Reporté » and the list view |
| 13 | Patient | after midnight following the appointment date, open the link | « Lien invalide ou expiré » |

The test patient « Zzz-Test Presence » and its appointments stay in the local database; say so in the report.

---

# FD-2 — Earlier-slot list and automatic backfill

## 7. FD-2 implementable spec

### 7.1 Decisions

| # | Decision | Why |
|---|---|---|
| G1 | The list is « **Plus tôt si possible** »: a flag on an **existing open appointment** (`earlier_wanted_at`). Patients without an appointment are not on it (§4.3). | No new link kind, no appointment created from nothing, no slot model; matches "devancement" practice; the offer reuses the waiting appointment's own link. |
| G2 | A **freed slot** is a cancelled appointment's time, duration, type, specialty, clinician and location (or the old time of an appointment that moved earlier). | There is no slot model; a cancelled appointment is the best description of a real free slot. |
| G3 | Matching: same `type` and `specialty`; clinician equal (trimmed, case-insensitive) when both are set, otherwise any; location equal when both set; waiting `duration_minutes ≤` freed duration; waiting `scheduled_at ≥ slot start + 24 h`; open, not arrived; not the patient whose appointment freed the slot; the patient has no other open appointment overlapping the slot; order by `earlier_wanted_at`, then id. **`SURGERY` appointments are never offered or moved automatically** [CL]. | Simple, explainable rules; surgery needs pre-op preparation (tests, fasting, consent) a swap would break. |
| G4 | Offers go to **3 patients at once** (`offer_batch_size`, 1–10); **the first tap wins**; the others see « Cette place a déjà été prise. Vous restez sur la liste. » | One round usually fills it; a single-recipient chain is too slow for short notice. |
| G5 | An offer round lasts `offer_minutes` (default 120); a job then sends the next batch, up to 3 rounds, never when the slot starts within `min_notice_hours` (default 4). Offers created during quiet hours start their clock at the end of quiet hours. | Bounded messages and cost; no 3 a.m. texts. |
| G6 | Accepting moves the waiting appointment into the slot (time, duration, location, clinician of the slot), sets `confirmed_at` (source `OFFER`), removes it from the list, and marks `agenda_change = MOVED` with `agenda_previous_at` when `external_agenda`. Intake, link and questionnaire are kept (same type). | No double entry inside Aftercare; one mirror click for the DMÉ. |
| G7 | The old time of the moved appointment becomes a freed slot in turn (**cascade**), offered under the same rules. | Fills the chain naturally; stops when no one matches or notice is too short. |
| G8 | **Who starts an offer**: when `external_agenda` is true, a person clicks « Offrir la place (n) » — or « Reporté — offrir la place » in one click from the « À reporter » row. Automatic offers (`auto_offer`) are only allowed when Aftercare is the agenda (`external_agenda = false`); a patient cancellation then starts an offer **after its 10-minute undo window**. | Avoids offering a slot the desk just gave to a phone caller in the DMÉ. |
| G9 | The patient can join or leave the list from the link (toggle « Je pourrais venir plus tôt si une place se libère »), the desk with one click. | Zero staff work in the common case. |
| G10 | `slot_offers` rows record whether the freed slot was refilled. | CMQ's "time could not be used" condition is then a fact, not a memory (FD-5 uses it). |

### 7.2 Data model and migration

File: `R/db/migration/common/V{n+1}__fd2_earlier_slots.sql`:

```sql
ALTER TABLE appointments ADD COLUMN earlier_wanted_at TIMESTAMP(6) WITH TIME ZONE;
ALTER TABLE appointments ADD COLUMN earlier_source VARCHAR(8);
ALTER TABLE appointments ADD CONSTRAINT appointments_earlier_source_check CHECK (earlier_source IN ('LINK', 'DESK'));
ALTER TABLE appointments ADD CONSTRAINT appointments_earlier_shape_check CHECK (
    (earlier_wanted_at IS NULL AND earlier_source IS NULL) OR (earlier_wanted_at IS NOT NULL AND earlier_source IS NOT NULL));
CREATE INDEX idx_appointments_earlier ON appointments (earlier_wanted_at);

CREATE TABLE slot_offers (
    id BIGINT GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
    source_appointment_id BIGINT NOT NULL,          -- the cancelled appointment, or the one that moved earlier
    slot_start TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    duration_minutes INTEGER NOT NULL,
    type VARCHAR(32) NOT NULL,
    specialty VARCHAR(32) NOT NULL,
    clinician VARCHAR(255),
    location VARCHAR(255),
    status VARCHAR(10) NOT NULL,
    round INTEGER DEFAULT 1 NOT NULL,
    round_started_at TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    round_ends_at TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    created_at TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    created_by_sub VARCHAR(255) NOT NULL,            -- staff sub, or system:auto-offer
    created_by_name VARCHAR(255),
    taken_by_appointment_id BIGINT,
    taken_at TIMESTAMP(6) WITH TIME ZONE,
    closed_at TIMESTAMP(6) WITH TIME ZONE,
    closed_reason VARCHAR(16),
    version BIGINT DEFAULT 0 NOT NULL,
    CONSTRAINT slot_offers_status_check CHECK (status IN ('OPEN', 'TAKEN', 'EXHAUSTED', 'WITHDRAWN')),
    CONSTRAINT slot_offers_closed_reason_check CHECK (closed_reason IN ('TAKEN', 'NO_MATCH', 'TOO_LATE', 'ROUNDS', 'WITHDRAWN', 'SOURCE_REOPENED')),
    CONSTRAINT slot_offers_type_check CHECK (type <> 'SURGERY')
);
CREATE INDEX idx_slot_offers_status ON slot_offers (status, round_ends_at);
CREATE INDEX idx_slot_offers_source ON slot_offers (source_appointment_id);

CREATE TABLE slot_offer_recipients (
    id BIGINT GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
    offer_id BIGINT NOT NULL,
    appointment_id BIGINT NOT NULL,                  -- the waiting appointment
    patient_id BIGINT NOT NULL,
    round INTEGER NOT NULL,
    enqueued BOOLEAN DEFAULT FALSE NOT NULL,          -- false when the outbox refused (no consent, no contact)
    response VARCHAR(10),
    responded_at TIMESTAMP(6) WITH TIME ZONE,
    CONSTRAINT slot_offer_recipients_response_check CHECK (response IN ('ACCEPTED', 'DECLINED', 'TOO_LATE')),
    CONSTRAINT uk_slot_offer_recipient UNIQUE (offer_id, appointment_id)
);
CREATE INDEX idx_slot_offer_recipients_appointment ON slot_offer_recipients (appointment_id);

ALTER TABLE clinic_settings ADD COLUMN waitlist_enabled BOOLEAN DEFAULT FALSE NOT NULL;
ALTER TABLE clinic_settings ADD COLUMN waitlist_patient_join BOOLEAN DEFAULT TRUE NOT NULL;
ALTER TABLE clinic_settings ADD COLUMN auto_offer BOOLEAN DEFAULT FALSE NOT NULL;
ALTER TABLE clinic_settings ADD COLUMN offer_batch_size INTEGER DEFAULT 3 NOT NULL;
ALTER TABLE clinic_settings ADD COLUMN offer_minutes INTEGER DEFAULT 120 NOT NULL;
ALTER TABLE clinic_settings ADD COLUMN offer_min_notice_hours INTEGER DEFAULT 4 NOT NULL;
ALTER TABLE clinic_settings ADD COLUMN waitlist_updated_at TIMESTAMP(6) WITH TIME ZONE;
ALTER TABLE clinic_settings ADD COLUMN waitlist_updated_by_sub VARCHAR(255);
ALTER TABLE clinic_settings ADD COLUMN waitlist_updated_by_name VARCHAR(255);
```

Constraints re-created with every current value and: `audit_events_action_check` += `EARLIER_LIST_JOINED`,
`EARLIER_LIST_LEFT`, `SLOT_OFFER_CREATED`, `SLOT_OFFER_ACCEPTED`, `SLOT_OFFER_DECLINED`, `SLOT_OFFER_WITHDRAWN`,
`WAITLIST_SETTINGS_UPDATED`; `audit_events_resource_type_check` += `SLOT_OFFER`; `notification_outbox_template_key_check`
+= `SLOT_OFFER`. No new timeline kind (`APPOINTMENT_RESCHEDULED` exists). Entities `SlotOffer` (`@Version`),
`SlotOfferRecipient`; `Appointment` + 2 fields; `ClinicSettings` + 9; `IntegrationTest` reset; `MigrationTests` list.
`AppointmentService.delete` also deletes recipient rows of that appointment and withdraws offers it sourced.
Retention of closed offers: [PO]; until decided they are kept (they hold no contact value and no free text).

### 7.3 Shared shapes

```jsonc
// AttendanceDTO (FD-1) gains:
"earlier": { "wantedAt": "…Z", "source": "LINK" },          // or null
"offer": {                                                   // on a CANCELLED or moved-from appointment; else null
  "id": 14, "status": "OPEN", "round": 1, "roundEndsAt": "…Z", "recipients": 3,
  "candidates": 5,                                           // matches right now (also when no offer exists yet)
  "takenBy": { "appointmentId": 120, "patient": { /* DeskPatientDTO */ }, "takenAt": "…Z" } }
"movedFrom": { "previousScheduledAt": "2026-12-18T14:00:00", "offerId": 14 }   // on the appointment that moved

// AttendancePublicDTO (FD-1) gains:
"earlier": { "available": true, "wanted": false },          // available = waitlist_enabled && waitlist_patient_join && type != SURGERY && open
"offers": [ { "offerId": 14, "slotStart": "2026-12-02T09:30:00", "durationMinutes": 30, "location": "Salle 2",
              "state": "OPEN",                              // OPEN | TAKEN_BY_OTHER | EXPIRED | ACCEPTED | DECLINED
              "expiresAt": "…Z" } ]                         // only offers this appointment received, last 48 h
```

The public offer never names the clinician, the other recipients or the patient who cancelled.

### 7.4 API

#### 7.4.1 Public (per-code bucket; actor `patient:link:{linkId}`)

`409 WAITLIST_DISABLED` when `waitlist_enabled` is false; an offer id that this link's appointment did not receive →
uniform `404 NOT_FOUND`.

| Endpoint | Request | Success | Errors |
|---|---|---|---|
| `POST /api/public/q/{code}/earlier` | `{ "wanted": true }` | `200 AttendancePublicDTO`; sets/clears `earlier_wanted_at`, source `LINK`; audit `EARLIER_LIST_JOINED` / `LEFT` | `409 INVALID_STATE` (closed, `SURGERY`, `waitlist_patient_join` off); `400` |
| `POST /api/public/q/{code}/offers/{offerId}/accept` | none | `200 AttendancePublicDTO` with the appointment at its new time. One transaction: lock the offer (`findByIdForUpdate`), then the waiting appointment; check offer `OPEN`, recipient row exists with no response, `slot_start > now + 1 h`, waiting appointment still open and matching (§7.1 G3 re-checked); move it (G6) through `AppointmentService.moveIntoSlot(a, offer, actor)` (timeline `APPOINTMENT_RESCHEDULED`, `Moved earlier (freed slot)` / `Devancé (place libérée)`); offer `TAKEN`, `taken_*`, `closed_reason = TAKEN`; recipient `ACCEPTED`; the other recipients' pending outbox rows cancelled; after commit, the old time becomes a freed slot (G7: auto offer when allowed, otherwise the chip « Place libérée par devancement »). Audit `SLOT_OFFER_ACCEPTED` (resource `SLOT_OFFER`, id = offer id, patient = waiting patient, detail `round=1`) | `409 OFFER_UNAVAILABLE` (taken, exhausted, withdrawn, too late; the recipient row becomes `TOO_LATE`); `409 INVALID_STATE` (waiting appointment no longer open) |
| `POST /api/public/q/{code}/offers/{offerId}/decline` | none | `200`; recipient `DECLINED`; stays on the list; audit `SLOT_OFFER_DECLINED` | `409 OFFER_UNAVAILABLE` |

#### 7.4.2 Staff

| Endpoint | Permission | Request → response | Notes |
|---|---|---|---|
| `POST /api/appointments/{id}/earlier` | `APPOINTMENT_WRITE` | `{ "wanted": true }` → `200 AppointmentDTO` | Body checked first (`{}` → 400 `wanted is required`), then 404, then `409 INVALID_STATE` (closed or `SURGERY`). Source `DESK`. Audit `EARLIER_LIST_JOINED` / `LEFT`. |
| `POST /api/appointments/{id}/offers` | `APPOINTMENT_WRITE` | — → `201 SlotOfferDTO` | `{id}` is a `CANCELLED` appointment whose start is more than `min_notice_hours` ahead, or an appointment with `movedFrom` whose previous time is (then the slot is the previous time). `409 INVALID_STATE` otherwise or when an `OPEN` offer already exists for the source; `409 NO_CANDIDATES` with `details.candidates = 0` when nothing matches (nothing written). Sends round 1. Audit `SLOT_OFFER_CREATED`, detail `recipients=3; auto=false`. |
| `POST /api/appointments/{id}/offers/{offerId}/withdraw` | `APPOINTMENT_WRITE` | — → `200 SlotOfferDTO` | `OPEN` → `WITHDRAWN`, pending outbox rows cancelled. Not open → 200 unchanged. Audit `SLOT_OFFER_WITHDRAWN`. |
| `POST /api/appointments/{id}/agenda-synced` (FD-1) | `APPOINTMENT_WRITE` | `{ "offer": true }` | after marking synced, creates the offer as above in the same request; response `AppointmentDTO` with `attendance.offer`. With `offer` absent or false: FD-1 behaviour. |
| `GET` / `PUT /api/settings/waitlist` | `SETTINGS_MANAGE` | `WaitlistSettingsDTO` | Validation: `offerBatchSize` 1–10; `offerMinutes` 30–1440; `offerMinNoticeHours` 1–72; `autoOffer = true` with `externalAgenda = true` (FD-1 setting) → `400`, field `autoOffer`, message `requires Aftercare to be the main agenda`. Audit `WAITLIST_SETTINGS_UPDATED`. |

```jsonc
// SlotOfferDTO
{ "id": 14, "sourceAppointmentId": 91, "slotStart": "2026-12-02T09:30:00", "durationMinutes": 30,
  "status": "OPEN", "round": 1, "roundEndsAt": "…Z", "recipients": 3, "candidates": 5, "takenBy": null }
// WaitlistSettingsDTO
{ "waitlistEnabled": false, "patientCanJoin": true, "autoOffer": false, "batchSize": 3, "offerMinutes": 120,
  "minNoticeHours": 4, "updatedAt": null, "updatedByName": null }
```

If a cancelled source appointment is reopened (FD-1 patient undo), its `OPEN` offer is closed `SOURCE_REOPENED`
first; **undo is refused (`UNDO_EXPIRED`) once the offer is `TAKEN`**. Because offers on patient cancellations start
only after the undo window (G8), this conflict needs a desk-started offer inside the 10 minutes.

`GET /api/appointments/attention` gains the group `earlierFreed` (appointments with `movedFrom` whose old time is still
offerable and no offer yet) when `external_agenda` is true. `DeskReportDTO.automatic.offersSent`, `slotsRefilled`
(offers `TAKEN`), `minutesRefilled` (sum of their durations) and `byPatients.offersAccepted` are filled.

### 7.5 Offer engine

`M/Services/SlotOfferService.java` (all `@Transactional`; `OfferMatcher` is a pure predicate + one JPQL query):

1. `create(sourceId, actor, auto)`: build the slot (G2); `candidates = matcher.find(slot, limit = batchSize)`; none →
   `NO_CANDIDATES`; insert the offer (`round = 1`, `round_started_at = max(now, end of quiet hours if now is quiet)`,
   `round_ends_at = round_started_at + offer_minutes`); for each candidate insert a recipient row and
   `enqueueAutomated(SLOT_OFFER, patientId, null, waitingAppointmentId, "SLOT_OFFER:" + offerId + ":" + apptId)`
   (desk-started offers use `automated = false` through a new `enqueueManual` overload so a desk click at 16:00 is not
   held by quiet hours; the cap still counts); `enqueued = false` when the outbox refused → the next candidate is taken
   so a round reaches `batchSize` reachable patients when possible.
2. `SlotOfferJob` (cron `0 */5 * * * *` Toronto, lock `slot-offers`): for each `OPEN` offer with `round_ends_at < now`:
   slot start within `min_notice_hours` → `EXHAUSTED`/`TOO_LATE`; round 3 done → `EXHAUSTED`/`ROUNDS`; else next round
   with candidates not yet asked; none → `EXHAUSTED`/`NO_MATCH`. Also, when `auto_offer`: patient cancellations whose
   undo window ended in the last run and have no offer → `create(…, auto = true)` with actor `system:auto-offer`.
3. `NotificationDispatcher.notApplicable`: `SLOT_OFFER` is not applicable when no `OPEN` offer has an unanswered
   recipient row for that appointment at send time (no outbox change needed).
4. Concurrency: two accepts at once → the offer row lock serialises them; the second gets `OFFER_UNAVAILABLE`.

Template (placeholder wording until [PO] and a translator sign off; GSM-7 checked with the sample link):

| Template | SMS fr-CA | SMS en-CA | Subject fr-CA | Subject en-CA |
|---|---|---|---|---|
| `SLOT_OFFER` | `{clinicName} : Bonjour {firstName}, une place s'est libérée avant votre rendez-vous. Pour la voir et l'accepter : {link}` (195 → GSM-7, 2 segments) | `{clinicName}: Hi {firstName}, an earlier time is available. To see it and accept it: {link}` (166 → 2) | `{clinicName} – Une place plus tôt est disponible` | `{clinicName} - An earlier time is available` |

### 7.6 Policy and audit

| # | Method | Pattern | Permission | Insert directly after |
|---|---|---|---|---|
| 1 | POST | `/api/appointments/*/earlier` | `APPOINTMENT_WRITE` | FD-1 row 5 (`rebook-resolved`) |
| 2 | POST | `/api/appointments/*/offers` | `APPOINTMENT_WRITE` | row 1 |
| 3 | POST | `/api/appointments/*/offers/*/withdraw` | `APPOINTMENT_WRITE` | row 2 |
| 4 | GET | `/api/settings/waitlist` | `SETTINGS_MANAGE` | FD-1 row 7 |
| 5 | PUT | `/api/settings/waitlist` | `SETTINGS_MANAGE` | row 4 |

`AccessMatrixTests` for an allowed role: row 1 → 400 (body first), rows 2–3 → 404, row 4 → 200, row 5 → 400.
No new permission. Audit events as listed in §7.2 with resource `APPOINTMENT` (list membership) or `SLOT_OFFER`
(offers); details are closed vocabulary (`recipients=n; auto=bool; round=n; reason=…`).

State machine of an offer:

```
OPEN(round 1) ──first accept──▶ TAKEN
OPEN ──round ends, candidates left, notice ok, round < 3──▶ OPEN(round+1)
OPEN ──no candidate | too late | 3 rounds──▶ EXHAUSTED
OPEN ──desk withdraw | source reopened──▶ WITHDRAWN
```

### 7.7 Frontend

| Where | Change |
|---|---|
| Patient page (`pq-attendance`) | Toggle card « Je pourrais venir plus tôt si une place se libère » (when `earlier.available`); an offer card at the very top when `offers` has an `OPEN` item: « Une place s'est libérée : mardi 2 décembre à 9 h 30, Salle 2. Votre rendez-vous actuel est le 18 décembre. » with « Prendre cette place » (primary) and « Non merci »; after accept « C'est noté : votre rendez-vous est maintenant le mardi 2 décembre à 9 h 30. »; `TAKEN_BY_OTHER` « Cette place a déjà été prise. Vous restez sur la liste. »; expired « Cette offre est terminée. » Texts added to `ATTENDANCE_TEXT`. |
| `status.ts` | chips: `earlier` « Veut devancer » (info ℹ); `offerOpen` « Place offerte · {n} patients » (info ℹ); `offerTaken` « Place reprise » (good ✓); `offerExhausted` « Personne de disponible » (neutral —); `movedFrom` « Devancé » (info ℹ) |
| Appointments page / detail | On cancelled rows with `candidates > 0` and no offer: « Offrir la place ({n}) »; on « À reporter » rows: « Reporté — offrir la place » (one request, `agenda-synced {offer:true}`) beside « Reporté »; on rows with an open offer: « Retirer l'offre »; on open rows: « Plus tôt si possible » toggle in the row menu (`row-menu`). A new filter pill « Veulent devancer (n) » lists flagged appointments by date. |
| Settings | the FD-1 card gains a section « Liste de devancement »: switch, « Les patients peuvent s'inscrire », batch size, minutes, minimum notice, « Offrir automatiquement » (disabled with the explanation « Possible seulement si Aftercare est votre agenda principal » while `externalAgenda` is on). |
| Reports / Arrivals hero | the FD-1 numbers gain « places reprises » and « minutes reprises ». |

### 7.8 Work packages (disjoint)

Shared files — FD-2 owners: `AccessPolicy` + `AccessMatrix`, migration, `MigrationTests`, `IntegrationTest`, enums,
`Appointment`, `ClinicSettings`, `NotificationTemplates` (the four `SLOT_OFFER` strings) → **FD2-BE-0**;
`AppointmentService`, `AppointmentDTO`, `AppointmentDetailDTO`, `NotificationDispatcher` → **FD2-BE-A**;
`AttendanceDeskController`, `AttentionService`, `DeskReportService`, `SettingsController`, `ClinicSettingsService` →
**FD2-BE-B**; `status.ts`, core dictionaries, api-errors, `appointment.model.ts`, `Appointment.service.ts`,
`fixtures.ts` → **FD2-FE-0**; `dictionaries.spec.ts` → none (no new record; `ATTENDANCE_TEXT` grows).

- **FD2-BE-0 (first)**: migration; enums `EarlierSource`, `SlotOfferStatus`, `OfferClosedReason`, `OfferResponse`
  + additions to `AuditAction`, `AuditResource`, `NotificationTemplate`; entities `SlotOffer`, `SlotOfferRecipient`
  and their repositories; DTOs `SlotOfferDTO`, `WaitlistSettingsDTO`, `EarlierRequest`; `AttendanceDTO`/
  `AttendancePublicDTO` members; `M/Services/OfferMatcher.java` (+ `T/Services/OfferMatcherTests.java`: every G3 rule
  incl. `SURGERY` never, clinician case/trim, null clinician, duration, +24 h, overlap, same patient excluded).
- **FD2-BE-A**: create `M/Services/SlotOfferService.java`, `M/Services/jobs/SlotOfferJob.java`,
  `M/controller/PublicOfferController.java`; edit `AppointmentService` (`moveIntoSlot`, `delete` cleanup, `toDto`
  members), `AttendanceService` (undo checks the offer; earlier toggle), `PublicQuestionnaireService` (`offers`,
  `earlier`), `NotificationDispatcher`, `NotificationService` (`enqueueManual` overload); tests
  `T/Services/SlotOfferServiceTests.java`, `SlotOfferJobTests.java`, `T/controller/PublicOfferTests.java`.
  Acceptance: three matching patients get one outbox row each; the first accept moves the appointment (time,
  duration, location, clinician), sets `confirmed_source = OFFER`, clears the flag, sets `agenda_change = MOVED` with
  the previous time; the second accept → 409 and its recipient `TOO_LATE`; concurrent accepts in two threads → exactly
  one winner; a `SURGERY` appointment is never a candidate or a source (also blocked by the CHECK); the round job sends
  round 2 to new candidates only, stops at 3 rounds and inside `min_notice_hours`; quiet hours shift `round_ends_at`;
  the cascade creates an offer for the old time when `auto_offer`; the patient undo after a `TAKEN` offer → 409; no
  public JSON contains the other patients' data or the clinician.
- **FD2-BE-B**: edit `AttendanceDeskController` (earlier, offers, withdraw, `agenda-synced {offer}`),
  `AttentionService` (`earlierFreed` group), `DeskReportService` (four members), `SettingsController` +
  `ClinicSettingsService` (waitlist); tests `T/controller/OfferDeskTests.java`, `WaitlistSettingsTests.java`; edit
  `AttentionTests`, `DeskReportTests`. Acceptance: §7.4.2 table; `NO_CANDIDATES` writes nothing; RECEPTION 200 on rows
  1–3 and 403 on settings; `autoOffer` + `externalAgenda` → 400.
- **FD2-FE-0**: shared web rows above. **FD2-FE-A**: `W/components/patient-questionnaire/**`,
  `PublicQuestionnaire.service.ts`, `public-session.model.ts`, `S/patient.css`. **FD2-FE-B**:
  `W/components/appointments/**`, `appointment-detail/**`, `W/shared/row-menu/**` (only if a new menu item type is
  needed). **FD2-FE-C**: `settings/**`, `Settings.service.ts`, `settings.model.ts`, `reports/**`, `front-desk/arrivals/**`
  (hero numbers), `pages.*.ts`, `front-desk.*.ts`. Acceptance as FD-1, plus: one click « Reporté — offrir la place »
  sends one request and the row shows « Place offerte · 3 patients ».

### 7.9 End-to-end script (FD-2)

Setup: FD-1 setup, plus Settings → « Liste de devancement » on, batch 3, 120 min, notice 4 h, external agenda on.
As ADMIN create four test patients « Zzz-Test Devance A/B/C/D » (e-mails `zzz-test-devance-a@example.invalid` …,
consent granted), each with a `GENERAL_CONSULT` / same specialty / clinician « Dr Essai » appointment: A **in 3 days
10:00**; B, C, D **in 20 days**. Open B's and C's links and tick « Je pourrais venir plus tôt » ; flag D from the desk.

| # | Who | Action | Expected |
|---|---|---|---|
| 1 | Patient A | cancel on the link | A's row « Annulé par le patient · À reporter dans l'agenda »; no offer yet |
| 2 | RECEPTION | « Reporté — offrir la place » on A's row | row shows « Place offerte · 3 patients »; the log shows three `SLOT_OFFER` sends (B, C, D) |
| 3 | Patient C | open C's link | offer card with A's date and time, no name, no clinician |
| 4 | Patient C | « Prendre cette place » | « C'est noté : … »; C's appointment moved; C's row « Devancé · À reporter dans l'agenda » |
| 5 | Patient B | open B's link, « Prendre cette place » | « Cette place a déjà été prise. Vous restez sur la liste. » |
| 6 | RECEPTION | C's row | « Reporté » ; then « Offrir la place (2) » appears for C's old time (B and D still match) |
| 7 | ADMIN | Reports | 1 place reprise, 30 minutes reprises, offers sent 3 |
| 8 | ADMIN | Settings: try « Offrir automatiquement » | disabled with the explanation while the external agenda switch is on |
| 9 | ADMIN | C's access log | « Patient » rows for the list join and the accept; « Dev Reception » for the offer and the mirror |

The four test patients stay in the local database; say so in the report.

---

## 8. Staff workload check (FD-1 and FD-2)

"Before" = the product after CI 1A/1B. Minutes are **foreign/vendor estimates** (95 s per call, MGMA; 21.4 calls per
booked recall, vendor) and will be replaced by the pilot (§11.4).

| Staff step | Before | After |
|---|---|---|
| Next-day confirmations for N appointments | N calls (about 95 s each plus voicemail and call-backs); CI 1B removes those who tapped « Oui » in pre-visit | Calls only to rows in « À appeler » (no answer after the reminders) and « Aucun rappel possible »; 1 optional click « Confirmé par téléphone » each |
| Patient cancels | Answer the call or empty the voicemail, find the appointment, cancel in the DMÉ, open the appointment in Aftercare and cancel (3 clicks) | 0 in Aftercare; the DMÉ edit they would do anyway + 1 click « Reporté » (0 when Aftercare is the agenda) |
| Patient wants another date | Phone tag until a date is agreed | The row is in « À reprogrammer »; one planned outbound call; booking the new appointment clears it (0 extra clicks) |
| Fill a cancelled slot | Call down a paper list (vendor: about 21 calls per booking in dental recall), or the slot is lost | 1 click « Reporté — offrir la place » (0 with auto-offer when Aftercare is the agenda); the DMÉ move + 1 click « Reporté » when a patient takes it |
| Patient asks to come earlier | Sticky note / paper list | 0 (patient ticks it on the link) or 1 click in the row menu |
| Prove a late cancellation or that the slot was reused | Memory, notes | 0: timestamps, notice in hours, "slot refilled" are on the appointment |
| Show the doctors what the desk did | Invisible | 0: « Travail de l'accueil » and the Arrivals hero line are automatic |
| New things to watch | — | None: three filters on the Appointments page they already use, three lines in the dashboard card they already read, chips on existing rows |
| One-time cost | — | An administrator fills one settings card |

Steps **added**, and why accepted: « Reporté » (replaces the risk of a silent mismatch with the DMÉ; disappears once
an appointment feed exists), « Confirmé par téléphone » (optional; replaces a paper tick), « Reporté — offrir la
place » (replaces calling a list).

---

## 9. Later phases (outline only) and the quick win

### QW-1 — start the follow-up from the completed surgery row (S, web only)

On a `SURGERY` appointment row or detail with status `COMPLETED` and no active follow-up for the patient, a button
« Démarrer le suivi » (`*appCan="'CLINICAL_WRITE'"`) opens the existing follow-up form pre-filled with the
appointment's specialty and today's date as discharge date; saving uses the existing `POST /api/patients/{id}/follow-ups`.
No backend change, no new permission. Removes reopening the patient file and re-typing the specialty for every
surgery. The follow-up's questions and thresholds stay placeholders until a clinician validates them [CL].

### Surgery readiness — content, not code (with FD-1)

The existing pre-appointment questionnaire for `SURGERY` / `PRE_OP_CONSULT` can carry, as rules-as-data, the
AMBUPROG items that the product does not already cover [V]: escort named and available for 24 h (CISSS-CA guide [V]),
fasting instructions read and understood, medication list sent, health change since the consult. Readiness flags put
a non-ready patient into `NEEDS_REVIEW`, which the nurse already watches; FD-1 confirms the date. **Content and
thresholds are [CL]; collecting the escort's name and phone is third-party information [PO] (EFVP row).** The claim
to make is "the nurse calls only the patients who are not ready", never "fewer cancellations" (the RCT is null [V]).

### FD-3 — tracked items (« Suivis ») — only after the pilot gate

One generic model: `tracked_items(patient_id, appointment_id?, kind, status, owner (staff member or "desk"),
due_on, patient_visible, title from a closed list per kind, created/updated by)`; kinds `FORM_REQUEST`,
`DOCUMENT_OUT` (sent by fax/mail/e-mail, to whom, confirmed?), `DOCUMENT_AWAITED` (requested from a lab/hospital,
due date), `REFERRAL` (sent / acknowledged / prerequisite missing / appointment given / report received — tracking
only, transmission stays in the DMÉ or SAFIR [V]), `SURGERY_ITEM` (consent signed, tests received, quote accepted),
`TODO` (shared doctor/desk to-do). Lands as: a tab section on the patient file, the dashboard « À surveiller » card
(overdue only), a chip on the Arrivals row when the patient is expected and an item is ready to hand over ("form
ready"). Patient side: upload a form or document on the link (lands as `FORM_REQUEST` or attached document, staff
confirm the type), and a "your form is ready" message. Fee via FD-5. **Gate**: interviews with 3–5 secretaries and a
surgery coordinator confirm it replaces their DMÉ task list or paper instead of duplicating it; EFVP rows for
uploaded documents (unknown content), employer/insurer forms, and the documents' retention [PO]. Effort M–L.

### FD-4 — fast user switch and auto-lock

This is the web part of EFVP action **A-04** (idle lock) for risk **R-08** (shared desk accounts), plus a fast switch.
Auto-lock after a clinic-set idle time (default 10 min) that blanks PHI on screen; a « Changer d'utilisateur » that
keeps the desk computer registered and lets the next staff member unlock with a short personal PIN after one full
Auth0 sign-in per day; PIN hashed server-side with lockout; every switch audited. Required before the CI phase-2
access journal is shown to patients (CI §30: shared logins make `arrived_by` and the journal wrong). Needs a review of
the Auth0 tenant (session lifetime, MFA, plan cost [unverified]) and a security design of its own. Effort L.

### FD-5 — fees and receipts (only for clinics that charge non-insured services)

A clinic fee list (the clinic marks what is non-insured; the product never decides); itemised receipt with the
RAMQ-recourse mention, saved to the patient's documents; the same list printed as the waiting-room poster (only 25 %
of 40 sampled clinics posted fees compliantly, advocacy survey); a **draft** missed-appointment invoice from FD-1/FD-2
facts (policy acknowledged, notice in hours, slot refilled or not) that a person approves or discards. Guardrails:
never "file opening", "record copy" or "transfer" items (CMQ: access and copies are free [V]); no supplies tied to an
insured service; never auto-charge; payment, if ever, through a hosted processor so no card data touches us. Gates: a
billing agent confirms the 4314 path and the billing deadline [S]; [PO] for payment records. Effort M.

### FD-6 — recall of follow-up visits not booked

A per-type rule (e.g. post-op visit due 6 weeks after surgery) finds patients without a booked appointment and sends
one recall message with the link; « Je voudrais un rendez-vous » lands in the FD-1 « À reprogrammer » filter. Wording
and intervals [CL]. Effort M.

---

## 10. What stays human by law (the product records, reminds and routes; a person decides)

| Stays human | Who | Source |
|---|---|---|
| Informed consent to surgery (the discussion), pre-anaesthetic assessment, medication stop/continue and fasting instructions (content), fitness to proceed | Surgeon, anaesthetist, nurse | Professional practice; BO §5 |
| Any clinical response to an alert, a not-ready patient or a post-op red flag | Clinician | Product rule: clinical content is a placeholder until a clinician validates it |
| Interpreting results and deciding what and when a patient is told; individual documented holds | Physician | LRSSS art. 17 (individual holds) [V] |
| Content and signature of third-party forms (CNESST, SAAQ, insurers) | Physician | BO §3 |
| Whether a service is insured, fee amounts, charging a missed-appointment fee each time (force majeure, slot reused) | Physician / clinic | CMQ conditions [V]; LAM art. 22.0.0.1 posting/invoice [opened via survey citation; verify in LAM] |
| RAMQ claims (accredited software or agency; physician liable) | Physician / agency | RAMQ [S] |
| Referral content, priority and transmission (certified DMÉ or SAFIR Web only) | Physician / IPSPL | quebec.ca APSS page [V] |
| Matching an ambiguous document to a patient | Staff | BO §4 |
| Identity confirmation in person (the card is not photo ID for under-14s and by default 75+) | Staff | CI §3.2; A-29 r. 7.2 [V] |
| Parent access for a 14–17 only after consulting the minor; under-14 has no personal access | Organisme (clinic) | LRSSS art. 21, 23, 24 [V] |
| The EFVP itself: done and signed by each clinic (the vendor pre-fills; a vendor kit never replaces it) | Clinic, privacy officer | LRSSS art. 106; journal 2026-11-27 fact-checks |
| Retention periods, collection notice, consent and reminder wording, waiting-room display rules | Privacy officer | Hard rules |

---

## 11. Privacy impact, open questions, risks, measurement

### 11.1 EFVP delta (for the clinic's assessment; the vendor's pre-filled template gets these rows)

| Phase | New personal information | New purpose | Who sees it | Retention question [PO] | Audit coverage |
|---|---|---|---|---|---|
| FD-1 | Attendance facts on the appointment (confirmed, cancelled, when, by link or desk, notice minutes, rebook preference) | Appointment management (existing); **evidence for a missed-appointment policy** (new) | Staff with `APPOINTMENT_READ`; the patient on the link | Same as appointments | Every write; list reads of `attention` |
| FD-1 | Team-level counts | Make desk work visible | `APPOINTMENT_READ` | None (computed) | Not needed (aggregates, no person) |
| FD-2 | "Wants earlier" flag; offer rows (who was offered which slot, who accepted) | Fill freed slots | Staff; each patient sees only their own offers | Closed offers | Every write |
| Surgery content | Escort name and phone (a **third party**), fasting acknowledgement | Safe discharge | Clinicians, staff | Like intake answers | Existing intake audit |
| FD-3 | Uploaded documents of unknown content; employer/insurer forms | Forms and documents handling | Staff by kind | Documents | Must add reads of items and uploads |
| FD-4 | Desk device registration, PIN hashes, switch events | Truthful audit | Admin | Security logs | It **improves** the audit |
| FD-5 | Fees, receipts, payment status | Billing of non-insured services | Admin, desk | Accounting rules | Every write |

No FD-1/FD-2 message contains health information (template whitelist), and no new public field reveals a name, a
birth date, a contact value or a NAM.

**Change control** (`docs/compliance/efvp-produit.md` §12.2; reuse its ids, do not invent new ones): FD-1 triggers
items 1 (new columns), 4 (new public endpoints), 6 (a new switch), 8 (new message, changed SMS rendering); FD-2
triggers 1, 4, 6, 7 (automated matching and ordering of patients for an offer) and 8. Each phase therefore ships with a
"vie privée" release note, an EFVP delta for the clinics and at least 30 days before a clinic switches it on (§12.3).
Risks touched: **R-03** (a forwarded link can now also confirm or cancel — mitigated by undo, audit and the visible
chip; the impact rating should be re-scored), **R-04** (a wrong recipient also receives reminders and offers —
existing consent reset and A-17b/A-20 apply), **R-16** (the sending processor sees one more message type; same
whitelist), **R-08** (shared desk accounts make « Confirmé par téléphone » and « Reporté » attributions wrong — FD-4
implements the idle-lock part of **A-04** plus fast switching), **R-11** (new appointment columns and offer rows need
the **A-10** retention rules).

### 11.2 Open questions and the safe defaults chosen

| # | Owner | Question | Default |
|---|---|---|---|
| R1 | [OW] | Confirm/cancel at L0 (link possession) or require the birth date (L1)? | L0 with 10-minute undo and audit |
| R2 | [OW] | Second reminder also to patients who already confirmed? (Kaiser tested both reminders, not skipping) | Skip (cost) |
| R3 | [OW] | Do target clinics keep their agenda in a DMÉ? Which one does the first pilot use? | `external_agenda` on |
| R4 | [OW] | Offer order: first on the list, or clinic priority? | First on the list |
| R5 | [CL] | Which appointment types may be moved by offers? | All except `SURGERY` |
| R6 | [PO] | Cancellation-policy text and missed-appointment wording | No text, no mention |
| R7 | [PO] | Reminder and offer wording (placeholders in §6.6, §7.5) | Placeholders, marked |
| R8 | [PO] | Escort data in pre-op questionnaires | Not added until approved |
| R9 | [OW] | Twilio Canadian sender registration requirements and the currency of the price page | Unverified; check before production |

### 11.3 Risks

| Risk | Mitigation |
|---|---|
| Aftercare and the DMÉ disagree after a patient change | « À reporter dans l'agenda » until clicked; auto-offer only when Aftercare is the agenda; appointment feed parked for the pilot |
| A forwarded link cancels someone's appointment | 10-minute undo; desk sees « Annulé par le patient »; audit; R1 |
| A slot offered by us was already given away by phone | Desk-started offers when the agenda is external (G8) |
| Message fatigue / cost | Stages skipped when confirmed; 24-hour de-duplication with other reminders; cap 4/day; GSM-7 fix |
| Offers favour patients who are reachable by SMS | Desk can still call others; « Aucun rappel possible » chip |
| Moving an appointment breaks preparation | `SURGERY` excluded by rule and by a CHECK constraint; same type/specialty only |
| "Work done" becomes a surveillance tool | No per-person data in the API (test) |
| Claims of minutes saved without data | All minutes labelled foreign/vendor until the pilot |
| Migration numbering collides with CI phases 2/3 | `V{n}` chosen at start; lead renumbers unpushed migrations |

### 11.4 Measurement and the pilot gate

The only defensible time claim is our own: one partner clinic, one week of stopwatch timing of 6–8 tasks before and
after (confirmation calls, cancellation handling, rebook calls, filling a freed slot, expired-card cases, form
chasing), plus 3–5 interviews with secretaries and a nurse. From FD-1 on, `DeskReportDTO` gives the counts
(confirmations by patients, cancellations online, reminders blocked, slots refilled, minutes refilled, no-show rate)
that the clinic can compare with its own baseline. The owner has no pilot clinic yet (journal 2026-11-26); FD-3 and
later phases wait for one.
