# MessMate AI — Acceptance test scenarios

Use two or more Android accounts on separate devices where possible. Replace the sample values with actual mess figures during final acceptance.

## Authentication and profiles

1. Create an Email/Password account. Confirm profile completion is required before Home.
2. Sign out, sign in with Google, complete the same member profile, then link Email/Password. Confirm the linked providers belong to the same Firebase UID.
3. Reset password and sign in using the new password.
4. Confirm an already-linked member cannot be selected by another account in Profile Completion.

## Admin rotation

1. With an empty Mess config, complete a member profile and select **Make me the first Admin**.
2. Confirm Admin screens and edit actions appear for that account.
3. Link another member account, select it as next Admin and verify the effective month.
4. On/after the effective month, open the app. Confirm the next member becomes Admin and the former Admin receives Member UI.
5. Confirm the Admin history contains the handover. Repeat without scheduling a successor and verify the old Admin remains current and the reminder remains visible.

## Accounting example

Use two active members A and B for a controlled test:

- A: Breakfast PRESENT and Lunch PRESENT = 1.5 weighted meals.
- B: Dinner PRESENT = 0.5 weighted meals.
- Market: one item ৳200, paid by A.
- Other expense: ৳100 equal share, paid by A.
- Gas: ৳500/person.
- Rent: A ৳1,000, B ৳900.
- Payment: A pays ৳20.

Expected:

- Total weighted meals = 2.0.
- Meal rate = ৳100.
- A meal cost = ৳150; B meal cost = ৳50.
- Other share = ৳50 each.
- A market credit = ৳200; A other expense credit = ৳100; A cash payment = ৳20.
- A net payable = ৳1,380.
- B net payable = ৳1,500.

Then change A's next-month rent and gas. Confirm the previous month's snapshot stays unchanged.

## Attendance and requests

1. Save each of PRESENT, ABSENT and NOT_RECORDED. Verify only PRESENT counts.
2. Send a member meal cancellation request. Confirm attendance does not change.
3. Reject the request; attendance remains unchanged.
4. Send another request and approve it; corresponding attendance becomes ABSENT.
5. Confirm a closed month is read-only and reopening requires a reason.

## Market, other expenses and payments

1. Add two different market items on the same date. Verify two separate rows and correct totals.
2. Edit and delete a market row while the month is open.
3. Add an equal expense with an amount not evenly divisible by member count. Verify allocated shares sum exactly to the expense.
4. Add a custom expense with per-member allocations; the app must reject allocations that do not sum to the total.
5. Add an individual expense; the entire total must be assigned to exactly one selected member. The payer credit remains separate from the charged member's allocation.
6. Record a payment; confirm the member's net due decreases by exactly the payment amount.
7. Confirm payer credits are visible separately and do not double-count costs.

## Messaging and offline behavior

1. Send a message from a member. Confirm the current Admin sees it in that member's separate inbox thread.
2. Reply as Admin. Confirm only the matching member thread is displayed to that member.
3. Confirm the unread badge increases on the recipient's app and clears after opening the matching thread; verify the sender's own message is never counted as unread.
4. Send a message and create an allowed record while offline. Restart the app offline; confirm pending local data remains visible.
5. Restore connectivity. Confirm pending operations flush and remote snapshots update without duplicate rows.

## Month close and report

1. Try closing a month with market expenses but zero Present weighted meals. The app must block closing until attendance is corrected.
2. Resolve all pending meal-cancellation requests before closing.
3. Close a selected month. Confirm one bill snapshot per active member is saved.
4. Change the current month's rent/gas. Confirm closed-month values remain unchanged.
5. Reopen with a reason, correct an entry, and close again. Confirm the updated snapshot reflects the correction.
6. Share the CSV report and verify all statement columns are present.

## AI parser

1. Parse `চাল ৫ কেজি ৭০ টাকা`; verify quantity 5, unit কেজি, unit price ৳70 and total ৳350.
2. Parse `শাহীন দুপুরে খাবে না`; verify member Shahin, Lunch, ABSENT.
3. Confirm nothing is saved until the Admin taps the confirmation action.
4. Try an unsupported sentence; verify it returns a readable explanation and does not create a record.

## Firebase and build

1. Register the included Debug SHA-1 and SHA-256 in Firebase Project Settings for package `com.messmate.ai`.
2. Enable Google and Email/Password providers, download the refreshed `google-services.json`, and place it at `app/google-services.json`.
3. Run the GitHub Actions **Build Debug APK** workflow. Confirm both unit tests and `assembleDebug` complete successfully.
4. Install the APK, create/sign in with Email/Password, reset the password, then sign in with Google.
5. Link the second sign-in provider from Settings and confirm it remains the same member profile.

## Additional acceptance checks
- [ ] Profile completion loads existing member links before the member selector is shown.
- [ ] Bengali numerals such as `৫০০` parse as numeric 500 in money and quantity fields.
- [ ] Debug Google Sign-In works using the included Debug signing fingerprint and refreshed Firebase JSON.
- [ ] The Google Credential Manager prompt is called with an Activity-backed Context.
- [ ] Offline chat messages remain visible from the Room cache before reconnecting.
- [ ] A sent message is not marked as read by its sender; only the other participant marks it read.
- [ ] Periodic WorkManager task attempts pending sync before applying a due Admin handover.
- [ ] Spark plan configuration does not depend on Firebase Storage.
