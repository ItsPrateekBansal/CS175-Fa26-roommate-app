# RoomMate

CS 175 group project (Group 2): Aryan, Ananya, Prateek.

An Android app for roommates. Find a match, chat, split bills, rotate chores and share a grocery list.

## Requirements

- Android 10 (API 29) or newer. Target SDK 34.
- Internet connection (data is stored in Firebase).
- Notification permission (asked on first launch on Android 13+) for chat and chore
  reminders.

## Tech

- Java, XML layouts, view binding
- Firebase Auth and Firestore
- WorkManager for background chat and chore checks
- English and Spanish (`values-es`)

## Run

1. Open the folder in Android Studio.
2. Let Gradle sync.
3. Run the `app` configuration on an emulator or phone.

## Structure

```
app/src/main/java/edu/sjsu/cs175/roommate/
  MainActivity.java              bottom navigation, top menu, language picker
  auth/                          login, sign up, profile
  data/HouseholdRepository.java  create, join or leave a household
  data/model/                    Firestore document classes
  matching/MatchEngine.java      match scoring
  chat/                          chat IDs, notifications, hidden (deleted) chats
  chores/                        weekly rotation and chore reminders
  expenses/                      expense list, balances, settle up, add form
  ui/HouseholdFragment.java      landing screen
  ui/MatchesActivity.java        Matches screen (from "Find roommates")
  ui/ChatFragment.java           chat list
  ui/ChatActivity.java           one-to-one chat
  ui/ChoresFragment.java         chores calendar
  ui/GroceryFragment.java        shared grocery list
  ui/LeaseInfoActivity.java      lease tips and tenant rights
  ui/SwitchHouseholdDialog.java  "leave your current household?" confirmation
  ui/ListUpdates.java            updates only the list rows that changed
```

Bottom tabs: Household, Chat, Expenses, Chores, Grocery. Profile, Language, Lease Info
and Log out are in the top-right menu (⋮).

## Chores calendar

Select a date and add a weekly chore to create 1–52 dated assignments. Choose the
first assignee; later weeks rotate in the order of the household's `memberIds` at
creation time. Use Reassign to change an individual occurrence. Series are not
extended automatically. Tick an assignment to mark it complete. The whole screen
scrolls, so on short screens the calendar moves out of the way of the list. Signed-in users need a profile with `householdId`, a household
with members, and Firestore rules permitting household and chore access. Assignees
are shown by name. If someone leaves the household, their upcoming unfinished chores
are handed to the remaining members. Signed-out users are prompted to sign in.

## Household (landing screen)

The app opens on the Household tab, which replaced the Matches tab. It shows your
household's name, its join code (tap to copy) and its members. Tap a roommate's
name to open a chat with them (your own name isn't tappable). From there you can
**Find roommates** (opens the Matches screen), **Join with a code**, or **Create a new
household**. Joining or creating moves you out of your current household, so the app
first asks you to confirm, naming the household and its code. Entering the code of
the household you're already in does nothing.
**Leave household** takes you out without joining another one; if you were the last
member, the household is deleted. Your upcoming chores go to the remaining members.

## Chat

The Chat tab lists only people you have messaged, newest conversation first, with the
last message. With no chats yet it points you to Find roommates; start a chat from a
match. Long-press a message to select text and copy it.

Long-press a chat in the list to delete it. This only hides it for you: the time of the
last message is saved in `users/{uid}.hiddenChats.{chatId}`, so older messages stay
hidden and the other person keeps their copy. A newer message brings the chat back.
If the other person's profile no longer exists, they show as "Deleted user" and the
message box is turned off.

New-message notifications: while the app is open, a live listener notifies right away
(except for the chat on screen). When the app is closed, a background check runs about
every 15 minutes, so those can arrive up to ~15 minutes late. Instant notifications for a
closed app would need a server (Firebase Cloud Functions + FCM). Each chat remembers the
newest message already seen, so nothing is notified twice, and messages from before the
app was installed are ignored.

## Chore reminders

Once a day (and whenever the app opens) a background check looks for chores assigned
to the signed-in user that are not done and are due in the next 7 days. Each one gets
a "Your turn" notification when its week starts and another on the day it's due, with a
**Mark done** button; tapping the notification
opens the Chores tab. Android 13+ asks for notification permission on first launch.
Logging out stops the checks and clears reminders.

## Expenses: settling up and deleting

Each balance that involves you has a **Settle up** button. It records the payment as a
special expense (`splitType: "settlement"`), which clears that balance and shows in the list
as "Aryan paid you". Only the person who added an expense (`createdBy`, or the payer for
older ones) can delete it with a long-press.

## Language

The app is in English and Spanish. Choose **⋮ → Language** to pick System default,
English or Español; the choice is saved. On Android 13+ the same setting is also under
Settings → Apps → RoomMate → Language.

## Lease Info

Top-right menu → Lease Info: lease do's and don'ts, basic tenant rights and roommate tips.
General information only, not legal advice.

## Firestore data design

The app uses top-level collections. Every document ID is generated by Firestore,
except `users`, where the document ID is the Firebase Auth user UID.

| Collection | Purpose | Core fields |
| --- | --- | --- |
| `users/{uid}` | Profile, matching preferences and chats this user deleted | `displayName`, `email`, `householdId`, `budget`, `gender`, `sleepTime`, `cleanliness`, `smoking`, `pets`, `hiddenChats{chatId: Timestamp}` |
| `households/{householdId}` | Shared household membership | `name`, `createdBy`, `memberIds[]` |
| `messages/{messageId}` | One-to-one chat messages. `chatId` is the two user IDs, sorted and joined with `_` | `chatId`, `participantIds[]`, `senderId`, `text`, `createdAt` |
| `expenses/{expenseId}` | Shared bills, settlements and split metadata | `householdId`, `title`, `paidBy`, `amount`, `splitType`, `shares{uid: dollars}`, `createdBy`, `createdAt` |
| `chores/{choreId}` | Assigned chores and due dates | `householdId`, `title`, `assignedTo`, `dueAt`, `completed` |
| `groceries/{itemId}` | Shared grocery list | `householdId`, `name`, `addedBy`, `purchased`, `createdAt` |

All shared records carry `householdId`, which is the partition key for queries
and security rules. Timestamp fields are stored as Firestore `Timestamp` values.
The Java representations and canonical collection names live under
`app/src/main/java/edu/sjsu/cs175/roommate/data/`.

## Roommate matching

The Matches screen (Household → Find roommates) reads `users/{authUid}` profiles from
Firestore, excludes the signed-in user, and ranks candidates by the percentage of
comparable preferences that match. **Matching fields** chooses which fields count
(budget, sleep time, cleanliness, smoking, pets, gender); the choice is remembered.
Budget matches when values differ by at most 20% of the larger value; the other
fields match when their values are equal (text comparisons ignore case). Gender is
skipped when either person chose "Not shared". Tap a match to see which fields
matched and to start a chat or invite them to your household. Missing preferences are excluded from the score,
and candidates with no comparable preferences are omitted. Ties favor more
compared fields, then name and document ID.

## Households

Expenses, grocery and chores are shared per household. `users/{uid}.householdId`
links a user to their household, and the household document ID is the join code.

- Grocery, Chores and Expenses ask you to join or create a household if you
  aren't in one. Nothing creates a household automatically.
- Expenses shows the code (tap to copy). Roommates join with it from
  Expenses → "Join a different household". Joining moves the user out of their
  old household.
- `HouseholdRepository.leave` removes the user from their household and
  deletes it if they were the last member.

## Expense split

Each expense stores `shares`, a map of user ID to the dollars that person owes.
Equal splits are computed when the bill is added, so a roommate who joins later
is not charged for older bills. Balances and "who owes whom" are calculated in
`expenses/BalanceCalculator.java`, which works in cents to avoid rounding errors.
