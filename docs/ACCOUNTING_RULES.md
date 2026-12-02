# MessMate AI — Accounting specification

## 1. Attendance and meal weights

| Meal | Weight |
|---|---:|
| Breakfast | 0.5 |
| Lunch | 1.0 |
| Dinner | 0.5 |
| Full day | 2.0 |

Every member/date/meal combination has one attendance record with exactly one status: `PRESENT`, `ABSENT`, or `NOT_RECORDED`. Only `PRESENT` contributes to the meal count. `ABSENT` and `NOT_RECORDED` both contribute zero but are never merged into one state.

## 2. Market expense and meal rate

Each market purchase is an independent record. `lineTotal = quantity × unitPrice`.

For a month:

`marketTotal = sum(all lineTotal values in that month)`

`totalWeightedMeals = sum(weight of each PRESENT attendance record in that month)`

`mealRate = marketTotal / totalWeightedMeals` when weighted meals are greater than zero; otherwise `mealRate = 0`.

`memberMealCost = memberWeightedMeals × mealRate`.

The internal meal-rate division retains full precision; the UI displays currency to two decimal places. Per-member monetary totals are rounded half-up to two decimals. Quantities are stored as decimal values and each row remains individually editable/deletable while the month is open.

## 3. Gas and rent

- Gas defaults to ৳500 per active member per month. The Admin can change the monthly value.
- Rent is configured separately for each member.
- Current and past month values are kept in month-keyed maps so changing this month's rent/gas does not rewrite a prior month's statement.
- A newly entered base rent/gas value carries forward to future months unless changed again.

## 4. Other expenses

Each expense has title, date, month, amount, payer, note and one sharing mode:

- `EQUAL`: split across active members. Any fractional-paisa remainder is assigned to the last member in fixed member order, so the sum of shares exactly equals the expense amount.
- `CUSTOM`: Admin enters a share for each member; entered shares must sum to the expense amount within ৳0.02.
- `INDIVIDUAL`: amount is assigned only to the specified member(s); entered shares must sum to the expense amount within ৳0.02.

## 5. Credits and payments

Member total cost:

`totalCost = mealCost + gas + rent + otherExpenseShare`

Credits are tracked separately:

- `marketPaidCredit`: sum of market item totals paid by the member.
- `otherPaidCredit`: sum of other-expense totals paid by the member.
- `cashPayments`: sum of payments recorded for the member.

`netPayable = totalCost - cashPayments - marketPaidCredit - otherPaidCredit`

Positive net means the member owes the mess. Negative net means the member has a credit. Market purchases are already included in the common meal-rate cost; payer credit is a settlement adjustment and must not be deducted from market cost twice. The same rule applies to other-expense payer credit.

## 6. Month close and correction

1. Admin reviews attendance, market entries, other expenses and payments.
2. Closing a month writes one `monthly_bills` snapshot per active member and a closed `monthly_records` document.
3. Open-month CRUD operations are blocked for a closed month.
4. Reopen requires a non-empty reason. Reclosing writes a new snapshot and close timestamp.
5. Reports for a closed month use the saved bill snapshots, not recalculated live totals.

11. Individual meal costs are allocated to currency cents using a largest-remainder method. This guarantees the sum of all active members’ meal costs equals the market total exactly while keeping each share proportional to weighted meals.

11. Equal sharing divides the exact cent total across active members; any remainder cents are assigned in the fixed member order.
12. Custom sharing requires the member allocations to add up exactly to the expense total. Individual sharing assigns the entire expense to exactly one member.
13. The payer credit for a shared market/other expense is recorded separately from each member's allocated cost. Cash payments are separate again.
