# Agent build status (1.6)

## What is present

- Chat Agent mode, tool loop, trace, cancel, selected-folder tools, bounded token/step limits, approval prompts and duplicate-call guard.
- Gemini/DeepSeek API worker routing when separately configured; web tabs remain available. API worker follow-up history is currently held in memory only, not across app restarts. Worker use can incur provider usage/cost. Token budget uses provider-reported usage after each request; one request can exceed the budget.
- Claude-specific response selector, bounded duplicate-send protection, and a read-only page-control inventory (Reader view in the Web AI menu). Page status and UI selectors are heuristics, not proof of login or delivery. Captcha/blocked and upload handoff pause for user attention.
- API provider keys are migrated from the old private preferences into AES-GCM encrypted storage backed by Android Keystore when that provider is loaded. Device/Keystore failures are not automatically recoverable; back up important data and keep your own keys separately.
- Drawer opens from the menu or a narrow left-edge swipe, rather than intercepting horizontal drags across the full page.

## Not yet implemented / not end-to-end

This is not the complete master prompt. No general page click/type/scroll/press tools, live mutation watcher, learned site profiles, complete health checklist or auto-relearning. No automatic image download, gallery saving, upload-completion verification, OCR/vision, password vault/login/logout automation or manual-step resume. No API-worker session persistence, skill/session archive or curator. Foreground service is not wired to the interactive chat agent. Permission modes/step-limit continuation, editable numeric budgets, full activity details and UI polish are incomplete. Existing filename rules cannot guarantee that files with innocent names contain no secrets; selected SAF providers control their own document boundaries. No guarantee that page labels contain no secret-like text. Do not use sensitive pages or files without review.

## Test on device

1. Swipe horizontally on a Web AI page and in chat; it should not open the drawer except at the 20dp left edge. Menu button and drawer closing should still work. Test Android system-back navigation too.
2. Open and sign in to Claude in a worker tab, ask it a simple question through Agent mode, then inspect the actual Claude tab and reply. If an error occurs, do not blindly retry: a message may already have been sent. Claude selectors are fixture-tested, not tested against a real signed-in site.
3. Configure Gemini and/or DeepSeek API provider keys in Settings; use Agent mode to list workers and ask an explicitly named API worker a small question and follow-up. Verify on the provider account that usage is reasonable. API worker replies/history are lost on process death.
4. In a Web AI tab, use the three-dot menu → Reader view · controls; check that control labels appear, and input values do not. Snapshot sent to a model always asks permission. Cross-origin frames and closed shadow roots cannot be inspected.
5. Configure a step limit and test Stop and repeated calls; test folder selection, file write/delete approvals and denied access. Confirm with a throwaway test file only.
6. Test API-key migration on a disposable installation before relying on it. Do not uninstall a previous installation without backing up its data. APK upgrade requires the same signing certificate.

Automated checks: Kotlin JVM unit tests and JS DOM fixtures in the APK workflow. They do not replace a real Android/device, WebView, account or live website test.

## Hermes reference

Reviewed the MIT-licensed [Hermes agent](https://github.com/NousResearch/hermes-agent), especially `run_agent.py`, `agent/browser_page_backend.py`, `agent/redact_approval_display.py`, and `agent/curator.py`. Useful ideas: explicit interruption/budget boundaries, never leak browser secrets through errors, display integrity for approvals, and reversible archival rather than silent deletion. This Android app does not contain or claim to implement Hermes's full skill/curator system.
