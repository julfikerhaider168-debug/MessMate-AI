# Firestore schema

All shared data is stored below `messes/messmate-main`. Every signed-in app loads the same mess data source. Admin/Member presentation is selected in the app using `messes/messmate-main.currentAdminUid` and the signed-in UID. There is no separate Firebase Admin account.

## Root document

`messes/messmate-main` (`MessConfig`)

- `messId`, `currentMonthId`
- `currentAdminUid`, `currentAdminMemberId`
- `nextAdminUid`, `nextAdminMemberId`, `nextAdminEffectiveMonth`
- `gasPerPerson`, `gasByMonth`
- `adminReminderForMonth` (keeps the month-end Admin selection reminder visible until a next Admin is selected), `initialized`

## Collections

| Collection | Document ID | Important fields |
|---|---|---|
| `users` | Firebase Auth UID | `uid`, `memberId`, `fullName`, `phone`, `email`, `photoUrl`, `completed` |
| `members` | Fixed member ID | `id`, `name`, `order`, `uid`, `active`, `rent`, `rentByMonth`, `phone`, `email`, `photoUrl` |
| `attendance` | `YYYY-MM-DD_memberId_MEAL` | `id`, `monthId`, `date`, `memberId`, `meal`, `status`, `updatedAt` |
| `market_expenses` | generated UUID | `id`, `monthId`, `date`, `item`, `quantity`, `unit`, `unitPrice`, `paidBy`, `note`, `updatedAt` |
| `other_expenses` | generated UUID | `id`, `monthId`, `title`, `amount`, `mode`, `shares`, `paidBy`, `date`, `note` |
| `payments` | generated UUID | `id`, `monthId`, `memberId`, `amount`, `date`, `method`, `note` |
| `meal_requests` | generated UUID | `id`, `memberId`, `requesterUid`, `date`, `meal`, `reason`, `status`, `reviewedBy`, `reviewedAt` |
| `monthly_records` | `YYYY-MM` | `id`, `closed`, `closedAt`, `closedBy`, `reopenedAt`, `reopenReason` |
| `monthly_bills` | `YYYY-MM_memberId` | all `BillStatement` calculated fields, including every credit and `netPayable` |
| `admin_history` | generated UUID | `fromUid`, `fromMemberId`, `toUid`, `toMemberId`, `effectiveMonth`, `changedAt` |
| `month_events` | generated UUID | `monthId`, `type` (`CLOSED`/`REOPENED`), `reason`, `actorUid`, `createdAt` |
| `audit_logs` | generated UUID | `action`, `collection`, `documentId`, `actorUid`, `createdAt` |

## Private chat paths

One persistent thread per fixed member:

`messes/messmate-main/chats/{memberId}/messages/{messageId}`

A message stores `memberId`, `senderUid`, `senderName`, `body`, `type`, `createdAt`, `readBy`, and optional `requestId`. Admin inbox switches between the eight threads. A member opens only their own thread in the app. Because the thread ID is the member ID and is not the Admin UID, history survives monthly Admin handover.

Meal cancellation requests are also stored in `meal_requests`. Sending a request never changes attendance. Approval writes the corresponding `ABSENT` attendance record and marks the request approved; rejection changes only the request status.

## Local storage

Room stores `cached_documents` and `pending_operations`. Each queued operation has a stable document ID and is retried after connectivity returns. Firestore snapshot listeners refresh the shared collections and message thread. `_version`, `_updatedAt`, and `_updatedBy` metadata are added as writes are flushed.

## Stable identity and account linking
- Every Firebase Auth UID maps to exactly one fixed `members/{memberId}` document; do not create a second member entry for the same person.
- `users/{uid}` stores profile completion data. Google and Email/Password providers may be linked to the same UID.
- `currentAdminUid` and `currentAdminMemberId` in the root mess document determine the current UI role.
- `nextAdminUid`, `nextAdminMemberId`, and `nextAdminEffectiveMonth` store one pending handover. A missing next Admin means the current Admin remains in place.

## Month snapshots
- `monthly_records/{YYYY-MM}` records open/closed state and reopen reason.
- `monthly_bills/{YYYY-MM_memberId}` is a frozen per-member statement written when a month is closed.
- Rent and gas overrides are keyed by `YYYY-MM`, so later changes do not rewrite previous months.

## Messages and requests
- `chats/{memberId}/messages/{messageId}` is the stable private thread. It is keyed by the member, not the current Admin, so it survives Admin rotation.
- `meal_requests/{requestId}` tracks pending/approved/rejected requests separately. Approval creates an `ABSENT` attendance record; submitting or rejecting a request does not change attendance.
