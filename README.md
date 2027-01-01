# Pickacall

**The parent picks who can call.** An Android app for a child's phone: only people on the parent's list can call or text the phone, and only they can be called or texted from it. It checks calls from any phone app, and it is also the phone's SMS app.

No internet permission, no ads, no accounts.

![Drawings of the app](design/screens.png)

*Drawings, not screenshots. The names and numbers are made up.*

## Read this before you trust it

- **Emergency calls have NOT been tested.** The code always allows 000, 112, 106 and 911, and any other number Android says is an emergency number. After an emergency call, everyone can ring or text in for an hour. None of this has been tried for real. Never ring an emergency number to test it. Make sure the child has another way to get help.
- **Calls and texts have only been tested on two phones, on one Australian network:** a Samsung Galaxy S10e (SM-G970F) with LineageOS 24.0 (Android 17), and a Google Pixel 5 with iodéOS 8. The locks have only been tested on the S10e.
- **It is made for Australian numbers.** See "Other countries" below.
- **If something goes wrong, it lets the call or text through.** This is on purpose. The log shows it.
- **It does not cover other apps.** Calls and messages inside WhatsApp, games and so on must be handled another way, for example with Family Link.
- **It is a guardrail, not a safe.** Without the locks below, anyone holding the phone can switch it off in Settings.
- **No warranty of any kind.** It was made for one child and shared as it is. You use it at your own risk, and you must test it yourself on your child's phone. See "Test it yourself" below.

## Why it exists

Google's Family Link should do this job already. Google still says it does, but for many parents, us included, the setting is not there.

**Where it should be:** Family Link > choose your child > **Controls** > **Contacts, calls & text** > **Allowed calls & texts**. There should be three choices: Anyone, Contacts I add & limited groups, and Only contacts I add.

**What Google still publishes** (read on 1 January 2027):

- The help page [Set up your child's contacts](https://support.google.com/families/answer/15843584?hl=en) gives those steps. About "Only contacts I add" it says:

  > "This limits your child's calls and texts to contacts that you add"

  We found nothing on the page saying that the setting may be missing.
- The article [Google Family Link brings new supervision tools for parents](https://blog.google/technology/families/family-link-updates-february-2025/), 12 February 2025, said that approving a child's contacts for calls and texts would reach Android phones in the following months.

**What parents report:** the setting is missing or has disappeared ([June 2025](https://support.google.com/fi/thread/347905869), [November 2025](https://support.google.com/fi/thread/387154321)). Both threads are locked, and we found no fix in them. We do not know why it is missing. It does work for some people.

**Look there first.** If you have the setting, use it: you probably do not need this app.

## What it does

- **Pickacall**, behind a parent PIN: the list, the on/off switch, and a log of what was blocked.
- **Texts**, for the child, without a PIN: texts and photos with approved people. The child can choose a picture for each person, can send a failed message again, and can delete messages; the log then shows how many, whose and when, but not the words.
- **Forgot PIN**: sends a one-time code by text to two parent phones. Do not enter the number of the child's own phone.

Good to know:

- Hidden numbers are blocked. Some doctors, hospitals and schools hide theirs.
- Texts from companies are blocked, login codes included. The parent can read blocked texts in the log.
- Videos and voice messages do not open. A group message shows under the sender's name, and a reply goes only to that person.
- RCS chat is not supported. Turn it off in Google Messages first.

## Use it as a starting point

This is the app we made for our own family, shared as a template. Copy it, change it and make it fit your child, your phone and your country. If you share your version, the licence asks you to share its code too.

The code still uses the app's first name, `approvedcalls`, in its package name. Change it if you make your own version.

## Install it

You need:

- Android 13 or later, with USB debugging on.
- A Windows computer with PowerShell 7, and [Google's platform tools](https://developer.android.com/tools/releases/platform-tools) in `C:\platform-tools`.

Steps:

1. Download this project (Code > Download ZIP) and unpack it. Download `Pickacall.apk` from **Releases** and put it in the same folder. Or build it yourself, see below.
2. Compare the file with the SHA-256 in the release notes: `Get-FileHash .\Pickacall.apk`
3. If your phone is not a Galaxy S10e, read "Other phones" below first. **Outside Australia, do not use the ready-made file:** change the code first, see "Other countries".
4. Run `.\install.ps1`. It installs the app and makes it the call checker and the SMS app. If Windows refuses to run it, read the scripts first, then run `Unblock-File .\*.ps1`.
5. Open Pickacall, choose a PIN, add people, and turn the switch on.
6. Do every test in the next part.

Use the computer, not a tap on the file. Android limits apps installed outside a store, above all SMS apps, and Google is [bringing in more checks](https://developer.android.com/developer-verification/guides). Google says installing from a computer (ADB) will keep working.

## Test it yourself

Please test at least as much as we did, on the child's own phone, before the child uses it. You need a second phone, and a third one that is not on the list. **Never ring an emergency number as a test.**

With the switch on:

- [ ] Someone on the list rings the phone: it rings, with sound both ways
- [ ] The phone rings someone on the list: it works, with sound both ways
- [ ] Someone not on the list rings: it does not ring, and the log shows it
- [ ] The phone rings a number not on the list: it is stopped, and the log shows it
- [ ] The same two tests with a number that is saved in Contacts but not on the list
- [ ] A hidden number rings: it does not ring
- [ ] A text and a photo each way with someone on the list
- [ ] A text from a number not on the list: Texts does not show it, and the log does
- [ ] Texts refuses to write to a number not on the list
- [ ] Restart the phone, then repeat the calls
- [ ] Leave the phone alone for an hour or more, then ring it
- [ ] Forgot PIN: both parent phones get the code, and later the text that the PIN was changed

If you use the locks:

- [ ] `check.ps1` shows every line OK, before and after a restart
- [ ] In Settings, try to uninstall, disable and force stop the app, clear its data, and change its permissions, the default SMS app and the call checker. All must fail
- [ ] `unlock.ps1` works, so you know the way back

Test again after every Android or app update.

**What we have not tested:** emergency calls, calls and texts on any other phone or phone company, and the locks on any phone but the S10e.

We did our call, text and Forgot PIN tests while the app was still called Approved Calls. The blocking code is the same in Pickacall. The public 1.7.3 files were also tried on a Pixel 5 running iodéOS 8 (based on LineageOS; Android 17, microG), after changing `$model` in `common.ps1`: `install.ps1` worked, and texts, photos and calls worked both ways with a number on the list and were blocked without it. "Send again" and Forgot PIN were not tried there; they were tried on the S10e, as was everything else. `lock.ps1`, `unlock.ps1` and `check.ps1` have small changes that have not been run on a phone.

## Build it yourself

You need Windows, PowerShell 7 and a JDK (only version 11 was tried).

1. Download these two files from `https://dl.google.com/android/repository/` and unpack them:

   | File | Size in bytes | SHA1 | Unpack to |
   |---|---|---|---|
   | build-tools_r34-windows.zip | 58,253,258 | 62cfde1b6fcc3ad12a4d2ba1b537e752768bfd47 | `sdk\build-tools` |
   | platform-33-ext3_r03.zip | 67,334,237 | 394bc86d8d3452aa4d419b67743025a6fb2cd9d0 | `sdk\platform` |

   `aapt2.exe` must end up directly in `sdk\build-tools`, and `android.jar` directly in `sdk\platform`.
2. Run `.\build.ps1 -Jdk 'C:\path\to\your\jdk\bin'`. It tests, builds and signs `Pickacall.apk`.

The first build makes a signing key in `pickacall-key` in your user folder. Keep it private and keep a copy. Without it you cannot update the app without removing it first, which erases the list. The downloaded `Pickacall.apk` is signed with our key, not yours, so switching from the download to your own build, or back, also means removing the app first.

## Lock it (optional)

The locks stop the app being switched off or removed in Settings. They need **Rooted debugging**, which LineageOS has in Developer options. Most phones do not have it.

They also need these settings in **Family Link**: Google Messages, Messaging and Contacts blocked, and Add/Remove user off.

While the locks are on, no app can be uninstalled, disabled or force stopped in Settings.

| Script | What it does |
|---|---|
| `lock.ps1` | Sets the locks and checks them |
| `unlock.ps1` | Removes them |
| `check.ps1` | Reads the locks and changes nothing. Run it after every restart |
| `layout.ps1` | Lists the sizes of the parts on a screen, to find squashed ones |

Turn Rooted debugging off when you finish.

## Other phones

The scripts stop on any phone that is not an SM-G970F. To try another one, change `$model` in `common.ps1`. Nobody has checked that the locks hold there, so test every one by hand.

## Other countries

Change these before you use it outside Australia, and run the tests again:

- `core/CallRules.java`: the emergency numbers. **999 is not in the list.** Android's own list should also cover it, but that has not been tested.
- `core/PhoneNumbers.java`: how local numbers are written. Until this is changed, numbers without a country code will not match, so approved people can be blocked.
- `MainActivity.java`: Forgot PIN accepts only Australian mobiles.

## Licence

[GPL-3.0](LICENSE). Written with the help of an AI assistant (Claude).

There is no warranty, as sections 15 and 16 of the licence say.

Not connected with Google, Samsung or LineageOS.
