# MessMate AI — application flows

## Sign-in and profile completion

1. A user signs in with Google or Email/Password, or creates an Email/Password account.
2. The app loads the existing Firebase profile and fixed member roster.
3. If profile completion is missing, Home is not shown.
4. The user supplies full name, phone, email and selects their existing fixed member entry. The Google account photo URL is optional.
5. That member entry is connected to the Firebase Auth UID. The same UID can link the other sign-in provider from Settings.
6. Forgot Password sends a Firebase password-reset email.

## First Admin and monthly Admin rotation

1. The first completed member account sees **Make me the first Admin** while no Admin has been selected.
2. The first successful selection becomes the single current Admin. Other attempts see that an Admin already exists.
3. In Settings, the current Admin chooses one active member with a linked account as next month's Admin.
4. At the effective month boundary, app refresh or the periodic WorkManager task applies the handover in one Firestore transaction and records the Admin history.
5. The former Admin's role changes to Member automatically because role is derived from the root `currentAdminUid`.
6. If no next Admin was selected, the current Admin remains in place and the month-end reminder persists until a successor is selected.

## Attendance and meal requests

- Admin selects month, date, member, meal and one of Present / Absent / Not Recorded.
- A member can see attendance and send a cancellation request.
- A request is stored separately and shown to Admin. Sending or rejecting it does not change attendance.
- Admin approval writes the matching meal attendance as Absent and marks the request Approved.

## Market and monthly accounts

- Every market item is a separate record; same-date purchases remain separate rows.
- Each row stores date, item, quantity, unit, unit price, payer and note. Its total is calculated as quantity × unit price.
- Market cost is allocated by the meal rate. Payer credit is presented separately.
- Other expenses can be equal, custom or individual. The person who paid receives a separate credit.
- Member payments are separate records and reduce the member's net payable.
- Reports show weighted meals, meal rate, meal cost, gas, rent, other shares, payments, payer credits and net payable.

## Month close and correction

- Admin reviews all monthly records and closes a month.
- The app saves a statement snapshot for every active member and marks the month closed.
- Open-month add/edit/delete actions are disabled for a closed month.
- Admin must supply a reason to reopen. Reclosing saves fresh statement snapshots; month events retain the close/reopen history.

## Private messaging

- There is one persistent thread per member ID, not per Admin UID.
- Member app opens only that member's thread with the current Admin.
- Admin inbox selects among the member threads and displays unread counts per member.
- The app Messages tab shows an unread badge; opening the thread marks messages as read.
- Each message includes sender, time and read receipt. Threads and history remain after Admin handover.

## Offline-first behavior

- The app caches shared documents in Room and stores unsent operations in a Room pending queue.
- A local write appears in the app immediately. When connectivity returns, queued writes are flushed in order and Firestore listeners refresh the shared view.
- Stable document IDs prevent ordinary retries from creating duplicate rows.
- A sync count appears in the app bar; Sync can also be started manually.

## Admin offline command helper

- The offline parser recognizes supported Bangla/English market-item and attendance commands.
- It shows extracted data as a draft.
- Nothing is written until Admin confirms the draft.
- Calculation questions use the deterministic Kotlin accounting engine. No online AI service or API key is included.
