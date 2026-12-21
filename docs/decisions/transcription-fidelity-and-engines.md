# Faithful transcription and provisional engine strategy

Status: fidelity/rewording policy explicitly approved by owner; engine strategy and
release order provisional. Routing, OpenCC and audio thinking configuration are future
work, not implemented by this record. Recorded from owner handoff on 2026-10-20.

## Objective and constraints

Accurately transcribe conversational Hong Kong Cantonese, English technical speech
and mixed speech. Preserve exact wording, particles, colloquial grammar and spoken
English. Cantonese output should be Hong Kong Traditional Chinese with sensible
punctuation. Speech containing a question or instruction must remain transcript
content. Stylistic elegance must not displace fidelity.

Target a full usable result within about 10 seconds after recording stops, ideally
faster. Minimize cost where fidelity is comparable. Historical Cantonese usage was
fewer than 20 requests/day; free quotas and model availability require fresh checks.

## Selected approach and alternatives

Use one ASR/audio-plus-instruction request by default. Keep optional AI rewording
separate and disabled for the owner's preferred use. Historical cleanup-LLM trials
answered questions, followed dictated instructions or rewrote content, so an automatic
second generative cleanup call is rejected as the default.

### 2026-12-19 · Bilingual phone trial

The owner approved [#39](https://github.com/jack-chung/dictate-keyboard/issues/39)
after the [12-clip comparison](https://github.com/jack-chung/dictate-keyboard/issues/13).
Gemini Transcribe 1 preserved more conversational Cantonese and mixed wording than
Groq Auto in that sample. Only one mixed clip accounted for the advantage of
two hints over Gemini Auto. Both Gemini configurations made a meaning-changing
error. Adoption depends on further phone testing.

On the custom phone, choose Gemini under AI providers for transcription, set
the model to `gemini-transcribe-1`, then enable **Gemini verbatim · English and
Cantonese** under Recording. The switch defaults off. Regular batch dictation
uses the Interactions API with verbatim mode, `store=false` and both `en-US`
and `yue-Hant-HK` hints, regardless of keyboard language. Google may still
select another language. Google's applicable data-use terms still apply.

The trial skips spoken commands and defaults to verbatim insertion, including
after cloud fallback. Under Recording, selective cleanup (#46) can send text
once to the configured Groq rewording account for fresh non-sensitive bilingual
dictation containing Han characters or “I mean”. This local heuristic can include
Chinese names and miss romanized Cantonese. Enable Rewording and set only the
cleanup prompt to auto-apply. Explicit prompts take precedence. Ordinary English
skips this call. Uncertain edits, unavailable cleanup or a four-second timeout
leave the transcription intact. History keeps the raw version when an edit lands
under the existing retention settings. Disable the switch to restore verbatim mode.

Choose a backup under AI providers → Transcription → Fallback.
The same provider selection applies when Gemini cannot be reached. Custom phone
users can also opt in to one fallback attempt for temporary server errors
(HTTP 500, 502, 503 or 504) across batch providers (#42). Both services may
receive and charge for that audio. Changing the destination requires fresh
consent for server errors. The retired Groq switch grants no such consent.
For bilingual cloud fallback and server errors, use the configured fallback
model with English (default), Cantonese or automatic detection where supported.
These routes require fresh, non-sensitive keyboard or floating input. Quota,
authentication failures and read timeouts do not trigger a second cloud upload.
AI providers → Transcription errors shows up to 20 local events including
fallback outcomes (#43). Clear these separately from transcript history.

Tapped prompts remain available. Switch back to Groq to use
the previous workflow. Test ordinary floating dictation with Gboard set to
English, including mixed phrases, questions, and pauses both inside and
between sentences. Measure stop-to-insertion time and check the actual route.
Live streaming, long-form dictation and file imports are outside the trial.

### Earlier provisional engines

| Use | Intended engine | Reason and limit |
| --- | --- | --- |
| English | Groq Whisper Large V3 | Fast, economical candidate; validate technical vocabulary |
| Cantonese (Hong Kong) | Gemini Flash native audio, LOW thinking | Best observed fidelity/latency compromise in limited historical trials |
| Offline fallback | SenseVoice Small with deterministic OpenCC `s2hk` | Offline script conversion without another LLM; cannot restore missing speech |

These are intended configurations, not automatic production language routing.
The historical Gemini model label `gemini-3.8-flash` is reported evidence, not a
freshly verified catalog ID or API compatibility guarantee. Benchmark limitations
and numbers are retained in [project context](../PROJECT_CONTEXT.md).

Separate releases first add deterministic conversion, then native audio thinking
control, then quota fallback, profiles and language routing. Discuss evidence-based
changes to this order with the owner before changing the plan.

## Compatibility and acceptance

- Preserve legacy behavior when new settings are absent and profiles do not exist.
- Keep the Groq `yue-HK`/`yue-CN` mapping scoped to the official endpoint and the two
  supported Whisper models; no global Cantonese remapping is approved.
- Thinking control belongs to native Gemini audio transcription, independently of
  Rewording AI. Inspect model-dependent GenerateContent/Interactions and alternate
  chat-completion paths; the single-call UI label alone is insufficient evidence.
- Verify serialized requests, exact prompt semantics, appropriate API support and
  full-result latency. Compare raw ASR and deterministic conversion separately.
- Test representative Cantonese/mixed technical speech, adversarial dictated
  questions/instructions, English, already-Traditional output and quota failures.

## Unresolved work

Reverify model IDs, supported thinking values, pricing and quotas; broaden the corpus
and repetitions. Evaluate OpenCC dependency size, license, Android compatibility,
runtime cost and appropriate conversion eligibility before implementation. Daily
exhaustion versus transient rate limits needs provider evidence and bounded policy.
No new live API benchmark or feature implementation was authorized for onboarding.
