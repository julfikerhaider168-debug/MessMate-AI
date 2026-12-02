# Requirements acceptance tracker

Legend: **Source** means implementation exists in this project. **External QA** means it still needs the new Firebase project, GitHub build, and phone/device verification before it can be marked fully accepted.

## App and authentication

- [x] Native Android app, Kotlin, Jetpack Compose, Material 3
- [x] Package `com.messmate.ai`
- [x] Email/Password sign-up, sign-in and password reset
- [x] Google Credential Manager flow → Firebase Auth credential
- [x] Link Email/Password provider to a Google-created UID
- [x] Mandatory profile completion: full name, phone, email from Auth, fixed member selection
- [x] Optional Google-account profile photo URL (custom upload omitted for Spark compatibility)
- [x] Dark/Light color schemes and persisted theme preference
- [x] Reduce Motion preference and Low Performance Mode for remote profile imagery
- [ ] External QA: Firebase provider setup, OAuth web client config, SHA registration, account linking on device

## Members and Admin rotation

- [x] Eight fixed members in the exact requested order
- [x] One dynamic current Admin UID stored in the shared Mess config
- [x] First Admin can be selected inside the app; no fixed Firebase-console Admin account
- [x] Initial Admin assignment is written to Admin history
- [x] Admin and Member screen actions filtered by current signed-in UID
- [x] Next-month Admin selection from linked member accounts
- [x] Effective-month handover updates current Admin and app role on refresh/open
- [x] Periodic WorkManager check applies a due handover even when app is not actively on screen (subject to Android scheduler/network availability)
- [x] Admin history records handovers
- [x] If no next Admin is selected, current Admin remains current
- [x] Persistent in-app reminder while the current Admin has not selected the next Admin
- [ ] External QA: multi-account handover across two physical devices and month boundary

## Meal and accounting engine

- [x] Breakfast 0.5 / Lunch 1.0 / Dinner 0.5 / full day 2.0
- [x] `PRESENT`, `ABSENT`, and `NOT_RECORDED` kept distinct
- [x] Only PRESENT weighted attendance enters meal rate
- [x] Meal rate = market total / weighted meals, with zero-denominator handling
- [x] Market-cost cents are allocated by largest remainder so all member meal costs sum exactly to the market total
- [x] Member meal cost = weighted meals × meal rate
- [x] Item-by-item market records with date, quantity, unit, unit price, total, payer and note
- [x] Separate market payer credit without double-subtracting market expense
- [x] Gas default ৳500/person/month with monthly overrides
- [x] Per-member rent with month-specific historical overrides
- [x] Other expense equal/custom/individual allocation
- [x] Other expense payer credit tracked separately
- [x] Member payment records reduce net payable
- [x] Per-member net payable/credit calculation and shareable UTF-8 CSV file export
- [x] Month close snapshots, month locking, reason-required reopen, reclose snapshots
- [x] Historical month selectors for Attendance, Market, Expenses and Reports
- [x] Domain tests for calculation weights, absent/not-recorded, rate, zero meals, credits, shares and historical rent/gas
- [ ] External QA: compare all eight members' statements against a real month ledger supplied by the mess

## Messages and meal requests

- [x] Separate persistent conversation per member
- [x] Admin inbox with member-thread selector
- [x] Member chat to current Admin thread
- [x] Live message listener, readBy receipts and offline send queue
- [x] Per-thread unread counts in Admin inbox and app Messages tab badge
- [x] Meal cancellation request appears in chat and structured request list
- [x] Request does not modify attendance until Admin approval
- [x] Member can see Pending / Approved / Rejected status for their own meal requests
- [x] Admin approval marks corresponding meal ABSENT; rejection does not alter attendance
- [ ] External QA: multi-device message delivery and offline/online replay
- [ ] External QA: unread counter and read receipt consistency across two devices

## Offline-first data

- [x] Room document cache
- [x] Room pending-operation queue
- [x] Firestore snapshot listeners for shared collections and current chat
- [x] Connectivity callback retries queued writes
- [x] Stable document IDs, update version metadata, audit-log entries for management writes
- [ ] External QA: airplane-mode entry creation, reconnect, conflict/replay behavior and app restart

## Offline Admin assistant (online AI excluded)

- [x] Admin-only Offline AI workspace
- [x] Bangla/English market-item parser (item, quantity, unit, unit price)
- [x] Bangla member-name + meal + attendance command parser
- [x] Query helpers for meal rate, market total, weighted meals and member statement
- [x] Parser produces a draft; Admin confirms before saving
- [ ] External QA: parser coverage against the actual phrases used in the mess

## Build and release

- [x] GitHub Actions Debug APK workflow and artifact upload
- [x] GitHub Actions Release APK workflow with private signing secrets
- [x] Stable Debug keystore included; fingerprints are recorded in README
- [x] Firestore rules file + firebase.json
- [ ] External QA: Debug APK successfully built by GitHub Actions after adding new `app/google-services.json`
- [ ] External QA: install, login, Google login, database sync and full device acceptance

## Explicitly excluded from first release

- [x] Online AI service/API integration is not included.
