# Design rules

These rules govern the UI of every app for the Sidephone SP-01: the Signal client, the launcher and Clock. They describe the UX approved on 2026-12-30. Sections 8 and 9, and the parts about chats and messages, are only about the Signal client.

Mockups, private to the project owner: [Signal client](https://claude.ai/artifact/7oXYLnKerUHbzChnCifXqT), [Clock](https://claude.ai/artifact/Nm3JV57HKY2ZfhAd3mNrnc)

If a mockup and this file disagree, this file wins. Change this file before building something that breaks a rule.

## 1. Principles

1. **Readable first.** If content doesn't fit, show less of it. Never shrink text to make room.
2. **Every action has a key.** Everything can be done by touch, and also from the keypad. The one exception is Close and Send while writing on the T9.
3. **Keys are always labelled.** If a key does something on this screen, the screen shows it. The one exception is `7` and `9`, covered in section 6.
4. **One main action per screen.** Only that action is filled blue.
5. **Calm look.** Rounded cards, soft contrast and no decoration, somewhere between GNOME and iOS.

## 2. Screen and units

- The display is 480 × 640 px, 2.8 inches, about 286 ppi. Portrait only.
- Sizes in this file are physical pixels on that display. Convert them with `dp = px / (densityDpi / 160)`, using the density measured on the phone. Use `sp` for text.
- The mockups reserve 32 px for the system status bar. Use the real inset, and the real bottom inset if on-screen navigation buttons are on.
- If the height shrinks (larger system text, on-screen keyboard, navigation buttons), show fewer rows or messages. Do not scale the layout down.

## 3. Colour

Follow the phone's light or dark setting. There is no separate theme setting in the app.

| Token | Dark | Light | Use |
|---|---|---|---|
| `background` | `#1D1D20` | `#F1F1F4` | Behind everything |
| `card` | `#2E2E33` | `#FFFFFF` | Lists, received messages, buttons |
| `key` | `#45454C` | `#E2E2E8` | Key badges, highlighted row |
| `text` | `#EDEDF0` | `#2B2B30` | Main text and icons |
| `textMuted` | `#B4B4BD` | `#5E5E68` | Times, previews, hints |
| `divider` | `#3D3D44` | `#E4E4EA` | Lines between rows |
| `accent` | `#2B72D0` | `#2B6CC4` | Main action, unread count |
| `sent` | `#2B66B8` | `#2B6CC4` | Sent messages |
| `outline` | `#8DBBF5` | `#2B6CC4` | Selected message, matched letters |
| `danger` | `#FFA39C` | `#B3261E` | Delete |

- Text on `accent` and `sent` is white.
- Do not use pure black or pure white as a page background.
- Every text and background pair needs at least 4.5:1 contrast. The intended pairs above meet this, with one limit: in light mode, do not put `outline` text on `key`. Matched letters in a highlighted row use `text` at weight 600 instead.
- Never use colour alone to carry meaning. Unread chats also have a count and a bolder name.
- No gradients. The only translucent surfaces are controls over the camera or a photo: `#1D1D20` at 78%.

## 4. Type

Use **Inter**, bundled with the app. Weights are 400, 500 and 600.

| Role | Size / line height | Weight |
|---|---|---|
| Large digits: time being set, timer, stopwatch, ringing | 96, 112 or 128, line height 1.1 | 500 |
| Main screen title | 38 / 46 | 600 |
| Title beside a Back button | 30 / 36 | 600 |
| Text being written | 34 / 44 | 400 |
| Chat name, menu row | 31 / 38 | 500, or 600 if unread |
| Message | 30 / 38 | 400 |
| Button | 28 | 500 |
| Setup text | 28 / 38 | 400 |
| Chat preview | 25 / 36 | 400 |
| Time, date, status, key badge | 23 / 28 | 400, badge 600 |

- 23 px (2 mm) is the smallest text the app may draw.
- Message text is never cut off. Names, previews and quoted text may end in "…".
- Large digits do not grow with the system text size. Use the largest of the three sizes that fits.
- Use tabular figures for timers, codes and phone numbers.

## 5. Shape and spacing

- **Corners:** cards 28, message bubbles 26 with one 8 px corner on the sender's side, key badges 11. Buttons are full pills. Photos of people are circles.
- **Edges:** cards sit 12 px from the screen edge. Bubbles sit 14 px from it.
- **Gaps:** 12 px between messages, 10 px between buttons.
- **Dividers:** 2 px, between rows only.
- No shadows. Cards separate from the background by colour.
- Icons are 2 px rounded line icons on a 24-unit grid, drawn at 32 to 42 px. An icon without a visible label needs a content description.

**Touch areas** are larger than what is drawn. Bottom bar buttons are 64 px tall but respond across the full 88 px bar. Header buttons are 52 px tall but respond across the full 68 px header. No list row is shorter than 80 px.

## 6. Keys

The Classic T9 and Compact QWERTY keypads have their numbers in the same positions, so there is one set of shortcuts for both.

| Key | Always means | Where |
|---|---|---|
| `1`–`6` | Pick the item with that badge | Lists, menus, reactions |
| `5` | The main action, when items aren't numbered | Conversation: Message. Camera: shutter. Photo, voice note: Send |
| `7` / `9` | Back or forward through content | Chats: previous or next four. Conversation: older or newer message |
| `0` | Start something | Chats: Find. Conversation: Attach |
| `*` | Go back, cancel or erase | Everywhere except Chats and text fields |
| `#` | More, or confirm where digits are being entered | Chats, Conversation, Find, setup |

- `7` has no label on screen. In a conversation, neither does `9`. The key map in Settings must explain both.
- Never use the Call, Home, End or Recents keys. They belong to the phone.
- The system Back gesture and the QWERTY Back key always go back, also where `*` erases.
- **In a text field, every key belongs to the keyboard app.** The app takes no number, `*` or `#` shortcuts there. Close and Send are on screen.
- Find, phone number and code entry are not text fields. The app reads their keys itself, and `#` confirms. `*` erases while something is typed and goes back when it is empty. **Only the button `*` works for at that moment shows it**, and Erase is only there when there is something to erase. The Erase key never goes back. While a PIN is empty, `#` opens its options instead.
- On the QWERTY, `0` is Space, `*` is SYM and `#` is Shift, as printed. `O P` also works as `0`.
- The keyboard app gets keys only while a text field is open. At any other time the keypad reaches the app directly, because the keyboard app keeps SYM, Shift, Enter and Erase for itself.
- The QWERTY's arrow key moves down.
- Outside text fields, Enter does the same as `#` and Backspace the same as `*`, unless the screen has its own use for them. Enter never answers a question about something that cannot be undone.
- On the QWERTY, Enter sends while writing. In a conversation, it opens options for the selected message.
- If a keypad has arrows and Select, arrows move the selection and Select opens it. No feature may depend on them.
- Holding a key or pressing two together may only duplicate an action that is available another way.
- Changing keypads must not lose the draft, the selection or the scroll position.

**Key badges** are at least 32 × 34 px with a 23 px label. They sit on the right of a menu row or button, and on the lower right of a contact photo.

## 7. Components

**Header.** 68 px. Back button, then a 52 px photo if the screen is about a person, then the title. One line only.

**Bottom bar.** 88 px, at most three buttons. The widest is the most used. Side buttons may be icon only.

**Chat row.** 108 px, four per screen in one card.
- 78 px contact photo with the number badge.
- Name and time on the first line, preview and unread count on the second.
- With no photo, show the first initial on a soft colour that stays the same for that contact. Groups use the group photo, or two members' photos overlapped.
- Badge numbers belong to positions on screen, not to chats.
- Do not reorder rows while a key is down or a finger is on the list.

**Message bubble.** At most 420 px wide. Received on the left, sent on the right.
- One message is always selected, starting with the newest. It has a 3 px outline with a 3 px gap, and it alone shows its time and status.
- In groups, show the sender's name above the first message in each run.
- Photos show inside the bubble shape, up to 250 px wide.

**Menu.** One card with an icon, label and key badge per row, at most six rows. Delete uses `danger` and always asks for confirmation.

## 8. Screens

**Chats** is the start screen, newest first. It has no tabs, stories or banners.

**Conversation** opens at the newest message, or at the first unread one. When a message arrives while the user is reading older ones, do not scroll. Show a "New message" pill.

**Writing** shows the message being answered above the text field. Drafts save automatically and survive Close, Back and a restart.

**Find** matches names by key, so `6` `2` finds Maya and Nadia. On the QWERTY it matches the letters on each key. The best match is highlighted and `#` opens it. Results cover chats and contacts.

**Reactions** are six tiles laid out like keys `1`–`6`.

**Voice note** starts recording as soon as it opens, with a clear timer. Discard and Send are the only actions. If the app is interrupted, stop and keep the recording.

**Camera**
- The Sidephone has only a rear camera. There is no switch button, no setting for one and no selfie mode.
- The preview fills the screen. The only controls are Cancel and the shutter.
- A photo is never sent straight from the shutter. The next screen offers Retake, Add a caption and Send.

**Notifications** show the name and message by default, and respect Signal's privacy setting to hide either. Opening one goes to that conversation.

## 9. Setup and importing history

The Sidephone is the owner's only phone, so the app registers as the main device. Losing message history is the worst failure this app can cause.

1. Start by asking: bring chats from Signal, or start fresh. Bringing chats is the main action.
2. Before registering, explain how to make a backup in the Signal app, and say that Signal will be signed out.
3. After the number, find the backup and show its date and size. Warn if it is more than a day old. A code by text is only needed if the recovery key cannot sign in by itself.
4. Ask for the backup's recovery key. Test it on the backup before contacting Signal. **Offer Paste first**, because the key is far too long to type on a keypad.
5. Show progress with a count and allow the screen to turn off. If it fails, keep the backup and offer to try again.
6. When it finishes, show how many chats and messages arrived.

- Check that the backup can be opened before registering the number, if the restore process allows it.
- Never turn on this app's own backups in the folder the backup came from. Molly deletes older backups in its folder.
- Never delete the backup, and never tell the user to uninstall Signal until they have confirmed their chats are there.
- Never put the recovery key, PIN or code in logs, notifications or screenshots.
- Verification codes move on by themselves after the last digit. The human check, if Signal asks for one, opens full screen.

## 10. Waiting, empty and error states

- Show saved content immediately. Never block Chats or a conversation with a loading screen.
- Message status is a word, not only an icon: Sending, Sent, Delivered, Read, Not sent.
- A failed message stays in place in the conversation. Its first option is Try again.
- When offline, show one line under the header: "Offline. Messages send later."
- Empty screens say what to do next and show the key for it.

## 11. Words

- Short, plain and in sentence case. Buttons start with a verb where possible: "Take a photo", "Send".
- Say what happened and what to do next. No error codes on their own, no "Oops".
- Use the same name for the same thing everywhere: chat, message, voice note, photo.
- Do not call the app "Signal" or use Signal's logo. It is an independent client.

## 12. Accessibility and motion

- Every control works with TalkBack. The key badge is read after the label: "Find, key 0".
- The layout must work at 130% system text size. Titles, buttons and key badges grow by at most 10%, so they still fit their bars.
- Motion lasts 200 ms or less and only shows where something came from. With animations off in system settings, there is none.

## 13. Not in the first version

Voice and video calls, stories, stickers, GIF search, payments, video recording and linking other devices. Do not leave disabled buttons or "coming soon" labels for them. If a message contains something unsupported, say what it is in words.

## 14. Check on the phone before relying on it

- [ ] Display density, status bar height and bottom inset
- [x] The QWERTY letter keys: each sends only its first letter (Q E T U O, A D G J L, Z C B M), with scan code 0
- [x] Space works as `0`
- [ ] SYM, Shift, Enter, Erase and the arrow key, now that the keypad skips the keyboard app outside text fields. The keypad sends them as left Alt, left Shift, Enter, Backspace and left Ctrl
- [ ] Typing still works in Write after moving in and out of it
- [ ] The key codes of the whole T9 keypad
- [ ] Whether the T9 and QWERTY keyboard apps pass keys through outside text fields, and what they do with Enter
- [ ] Whether a hardware key could send a message on the T9
- [ ] Whether Paste works for the recovery key
- [ ] That a backup from the installed Signal version restores fully, tested before the owner's real number is moved
- [ ] Readability of 23 px text at arm's length, indoors and in sunlight

## 15. Checklist for every screen

- [ ] Works using only the T9 keypad, only the QWERTY keypad, and only touch, apart from Close and Send on the T9
- [ ] Key labels on screen match what the keys do
- [ ] No text under 23 px, and no message text cut off
- [ ] One blue main action at most
- [ ] Correct in light, dark and 130% text size
- [ ] Has its empty, waiting and error states
- [ ] Uses only the colours, sizes and corners in this file
