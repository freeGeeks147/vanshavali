# Vanshavali (वंशावली): family lineage app for Indian families

An Android app for recording your family over generations: parents, grandparents, and further back,
with the details Indian families care about: **gotra**, **mool gaon** (native place) and **kuldevta / kuldevi**.

Each phone has its own private tree that works offline. With **Family sharing**, relatives sign in
with their mobile number and build one tree together: everyone sees the same tree, changes sync live,
and it still works without internet. Switching sharing on needs a one-time Firebase setup:
[`docs/FIREBASE_SETUP.md`](docs/FIREBASE_SETUP.md).
[`docs/PRODUCT_PLAN.md`](docs/PRODUCT_PLAN.md) describes how it can grow into a wider platform.

## What it does

| Feature | Details |
|---|---|
| Today in our family | Home screen shows the coming week: birthdays, wedding anniversaries, remembrance days, **punyatithi by tithi**, and each ancestor's **shraddh day in Pitru Paksha**; one tap sends wishes on WhatsApp. A morning notification on those days, and two days before a punyatithi or shraddh |
| Hindu calendar | Tithi, paksha and lunar month (with adhik maas) worked out from the sun and moon (`core/calendar/Panchang.kt`); months named the North Indian (purnimanta) or South/West (amanta) way. A tithi of passing can be recorded, or is worked out from the date of passing |
| Question of the day | One small question each day that grows the tree ("Do you know Nanaji's father's name?"), with a button to ask the family on WhatsApp |
| You in the tree | Mark yourself once (or it is found by your mobile number), and every person shows how they are related to you: *Chacha, Bua, Mama…* |
| Family members | Name, surname, gender, birth/death year (approximate is fine), birthday, date and tithi of passing, mobile number, living or late, gotra, native place, kuldevta, notes |
| Easy entry | From anyone's page: *Add father / mother / spouse / son / daughter / brother / sister*, or link two people who are already in the app |
| Gotra inheritance | Type the gotra once on the eldest male ancestor; everyone in that line inherits it. A married woman's page also shows her husband's gotra |
| Family tree | Graphical tree of descendants (from the eldest forefather) or of ancestors, with zoom; tap a box to open that person |
| Relationship finder | Pick any two people and it tells you what they call each other, in Hindi and English: *Chacha / Tau* (by age), *Bua, Mama, Mausi, Jeth / Devar, Jethani / Devrani, Nanad, Sala, Sadhu, Samdhi, Chachera / Mamera / Phuphera / Mausera bhai…* |
| Gotra check | For a proposed match: same gotra, the 3-gotra or 4-gotra custom (own, mother's, dadi's, nani's), and close blood relation (sapinda limits as in the Hindu Marriage Act, simplified). Works from the tree or with typed-in gotras for someone outside the family. Shown as information, not a ruling |
| Backup | Save the whole family to a file; restore on a new phone, or add a relative's backup to your tree |
| GEDCOM export | Standard genealogy format (FamilySearch, MyHeritage, Gramps…), optionally hiding living people |
| Family sharing | Mobile-number OTP login. Add a relative's mobile number and tap *Invite on WhatsApp*: when they sign in with that number they join automatically, already linked to their place in the tree. Invite codes also work. Roles: owner, can edit, can only view; live sync with offline support |
| Languages | English and Hindi (follows the phone's language) |

## Install on a phone without a computer

Every push to `main` is built by GitHub (`.github/workflows/build-apk.yml`), published on the
repository's **Releases** page. Relatives install from the public page **https://vanshavali-3dc0a.web.app**
(the link the app's WhatsApp invitations send), served by Firebase Hosting. Its download button
fetches `vanshavali.apk` from the latest GitHub release, which only works for people outside the
repository when the repository (or a release copy of it) is public.

## Run it from Android Studio

You need [Android Studio](https://developer.android.com/studio) (Ladybug 2024.2 or newer). It is free, and it installs the Android SDK for you.

1. Open Android Studio, choose **Open**, and select this folder (`vanshavali`).
2. Wait for "Gradle sync" to finish. The first time, it downloads the build tools and libraries, which takes several minutes.
3. On your phone, enable **Developer options → USB debugging**, then connect it by USB.
   (Or create an emulator in **Device Manager**.)
4. Press the green **Run ▶** button.

To build an installable APK file: **Build → Build App Bundle(s) / APK(s) → Build APK(s)**,
or from a terminal in this folder:

```bash
./gradlew assembleDebug
```

The APK appears in `app/build/outputs/apk/debug/`.

The app needs Android 8.0 or newer.

## Project layout

```
core/   Pure Kotlin: no Android code, fully unit-tested
  model/     Person, Marriage
  graph/     FamilyGraph (parents, children, siblings, ancestors, cycle checks), Relatives (add/link rules)
  kinship/   RelationshipFinder + KinshipTerms (Hindi and English relationship names)
  gotra/     GotraNames (spelling-tolerant matching: Bharadwaj = Bhardwaj = भारद्वाज), GotraAdvisor
  layout/    TreeLayouter (positions boxes in the tree without overlaps)
  edit/      FamilyEditor: every user action as a ChangeSet that either store applies atomically
  calendar/  Panchang (tithi from sun and moon), FamilyCalendar (birthdays, punyatithi, Pitru Paksha), TreeQuestions
  io/        Backup (JSON) and GedcomExporter
app/    Android app (Kotlin, Jetpack Compose, Material 3, Room database)
  data/      FamilyStore (where a tree lives), Room database for the phone's own tree, repository
  cloud/     Firebase: sign-in, families, invites, members, and the Firestore-backed shared tree
  ui/        ViewModels, navigation, theme, screens
tools/gen_strings.py   Generates the English + Hindi strings.xml from one table
firestore.rules        Cloud security rules for Firestore
web/                   Install page for relatives (Firebase Hosting)
docs/FIREBASE_SETUP.md Switching on family sharing
docs/PRODUCT_PLAN.md   Vision, roadmap, privacy and legal notes
```

Keeping the logic in `core/` means it can later be reused by a server, or by an iOS app through Kotlin Multiplatform.

## Tests

```bash
./gradlew :core:test
```

There are 36 unit tests, built around a sample three-family tree. They cover relationship terms
(Chacha vs Tau, Jethani vs Devrani…), gotra inheritance and spelling variants, the 3- and 4-gotra
customs, sapinda limits, tree layout (no overlapping boxes), editing rules, backup round-trips and GEDCOM output.

## Editing text or adding a language

All screen text is in `tools/gen_strings.py`. Edit it there, then run:

```bash
python3 tools/gen_strings.py
```

To add a language (for example Marathi, `values-mr`), add a column to the table and a folder entry at the bottom of the script.

## Notes for developers

- New people get random 53-bit ids, so several phones can add to one shared family without clashes.
- Add a Room migration for every schema change of the phone database (the schema is exported to `app/schemas/`).
- Builds are signed with `app/signing/vanshavali-release.p12`; its password comes from the
  `VANSHAVALI_KEYSTORE_PASSWORD` environment variable (a GitHub secret in CI). Without it, the default debug key is used.
- See *Privacy* in `docs/PRODUCT_PLAN.md`: data about living relatives needs careful handling under India's DPDP Act.
