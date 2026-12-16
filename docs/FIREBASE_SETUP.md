# Switching on cloud sharing (Firebase)

Family sharing uses Google's **Firebase**: mobile-number login (OTP) and a cloud database (Firestore).
Setup takes about 15 minutes and is done once, in a web browser (a computer is easier, but a phone works).

Until this is done the app works as before: one private tree on each phone.

## 1. Create the Firebase project

1. Open <https://console.firebase.google.com> and sign in with your Google account.
2. **Create a project** → name it `Vanshavali` → you can switch **Google Analytics** off → **Create project**.

## 2. Register the Android app

1. On the project page, click the **Android** icon ("Add app").
2. **Android package name:** `com.vanshavali.app` (exactly this)
3. **App nickname:** `Vanshavali`
4. **Debug signing certificate SHA-1:**
   ```
   A5:AA:EB:1F:35:8E:78:BE:46:32:71:F2:18:48:A5:08:B9:85:05:95
   ```
5. **Register app**, then **Download google-services.json**. Keep this file; it is needed in step 6.
6. Click **Next** / **Continue to console** for the remaining steps (the code already does them).
7. Add the second fingerprint: ⚙ **Project settings** → scroll to **Your apps** → **Add fingerprint** →
   ```
   DD:EC:4A:09:D2:8E:76:69:B7:E7:D7:1F:62:6A:85:45:FE:C6:07:9B:2F:BA:D5:B0:51:47:BC:CA:DB:52:53:3A
   ```
   → **Save**.

These fingerprints identify the app's signing key (`app/signing/`). Firebase uses them to accept OTP logins only from the real app.

## 3. Switch on mobile-number login

1. Left menu: **Build → Authentication** → **Get started**.
2. **Sign-in method** tab → **Phone** → **Enable** → **Save**.
3. Optional, for free testing: on the same Phone page, open **Phone numbers for testing** and add, for example,
   `+91 99999 00001` with code `123456`. Logging in with that number uses the fixed code and sends no SMS.

**About SMS costs:** Google may require the pay-as-you-go **Blaze** plan before it sends real OTP SMS
(⚙ → **Usage and billing**). Each SMS costs a small amount, and test numbers stay free on every plan.
Check the current terms on Firebase's pricing page before going live.

## 4. Create the database

1. Left menu: **Build → Firestore Database** → **Create database**.
2. **Location:** `asia-south1 (Mumbai)`. This cannot be changed later.
3. Start in **production mode** → **Create**.
4. Open the **Rules** tab, delete what is there, paste the whole content of
   [`firestore.rules`](../firestore.rules) from this repository, and press **Publish**.

The rules make sure only members of a family can see its tree, only owners and editors can change it,
and nobody can join without an invite code.

## 5. Add the signing password to GitHub

So that every new version installs over the previous one (keeping its data), GitHub needs the
password of the app's signing key:

1. Open <https://github.com/freeGeeks147/vanshavali/settings/secrets/actions>
2. **New repository secret**
3. **Name:** `VANSHAVALI_KEYSTORE_PASSWORD`
4. **Secret:** the password you were given (it is not stored in this repository)
5. **Add secret**

Keep the password safe somewhere else too (for example in a password manager). It is needed for every
future version of the app, including a Play Store release.

## 6. Add google-services.json to the app

Put the downloaded `google-services.json` in the `app/` folder of this repository (next to
`build.gradle.kts`) and push. The next GitHub build includes cloud sharing.
This file identifies your Firebase project. It is not a password: what protects the data is the
security rules from step 4.

## Using it

On the phone: **menu ⋮ → Family sharing** → sign in with your mobile number → enter your name →
**Create family space** (tick "copy the people from this phone" to start from your existing tree).
Then **Create invite code** → **Share** on WhatsApp. Relatives install the app, open Family sharing,
sign in, tap **Join with invite code** and enter the code.

- Invite codes work for 7 days, for anyone who has them, so share them only with family.
- **Owner:** can edit and manages members. **Can edit:** adds and changes people. **Can only view:** reads the tree.
- The tree on "This phone only" stays separate and private; switch between trees on the Family sharing screen.
- Shared trees also work without internet; changes are sent when the phone is back online.

## If something goes wrong

| Problem | What to check |
|---|---|
| "Cloud sharing is not switched on" | `app/google-services.json` is missing from the build |
| OTP never arrives | Phone sign-in is enabled (step 3); real SMS may need the Blaze plan; try a test number |
| A browser "I'm not a robot" page opens at login | Normal for apps not installed from the Play Store |
| "This app is not authorized" at login | The SHA-1 and SHA-256 from step 2 are missing, or the build wasn't signed with the shared key (step 5) |
| "You don't have permission" | Rules not published (step 4), or you are a viewer in that family |
| A new version won't install over the old one | The old one was signed with a different key: back up, uninstall, install the new one (needed once after step 5) |
