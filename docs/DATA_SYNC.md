# Local data and synchronization design

## Local tables

`cached_documents` stores the last known JSON representation of a Firestore document, keyed by collection path and document ID.

`pending_operations` stores write/delete operations with:
- unique operation ID,
- Firestore collection path and document ID,
- serialized document data,
- delete flag,
- monotonically increasing queue timestamp,
- merge-only flag for partial root-config updates.

## Write lifecycle

1. Validate the action in the ViewModel.
2. Save the local document immediately to Room.
3. Enqueue the stable document operation.
4. Attempt to flush the queue. If offline, the pending operation remains.
5. On connectivity change, manual Sync or periodic WorkManager execution, retry pending operations in queue order.
6. After remote snapshots arrive, merge the server data with Room cache and pending writes, then publish it to Compose state.

## Version metadata

A flushed document receives `_version`, `_updatedAt` and `_updatedBy` fields. Writes use stable document IDs and Firestore transactions so a retry updates the same record rather than creating another row.

## Root config merge

Gas settings are queued as a narrow field patch rather than a full stale `MessConfig` document. This prevents a delayed offline gas edit from overwriting a newer Admin handover or month state.

## Known operational limits

- A first-time profile/member link and Admin handover require an online Firestore transaction.
- An offline queued write is locally visible before the server confirms it; the pending counter remains visible until it is flushed.
- Real-device airplane-mode, reconnect and multi-device conflict tests are part of `QA_TEST_PLAN.md` and must be completed against the new Firebase project.
