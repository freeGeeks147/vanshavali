# Vanshavali: product plan

## 1. The opportunity

Indian families already keep lineage records, just not digitally or in one place:

- **Tirth purohits' bahi (vahi) registers.** Pandas at Haridwar, Kurukshetra, Pushkar, Gaya, Prayagraj
  and other tirths have recorded family visits for generations, indexed by village and clan. Families
  still go back to them to trace ancestors. This proves both the demand and the "search by native village" model.
- **Gotra, kuldevi and mool gaon** are asked about at every wedding, mundan and shraddh, yet often only one elder knows them.
- **Samaj directories and WhatsApp family groups** hold scattered pieces.

Global genealogy products (FamilySearch, MyHeritage, Ancestry) are built for Western records: census
data, surnames as lineage, no gotra, no Indian relationship terms, English-first. Matrimonial sites
use gotra only as a filter. **No widely used product treats the Indian family as its own model.**

## 2. Product principles

1. **Privacy first.** Lineage data can reveal caste and community. Living people are private to their
   family by default, and nothing is public unless a family chooses so.
2. **No caste field and no caste search.** This is a deliberate choice. The app connects people through
   shared ancestors and places, not through caste, so it cannot be used as a caste-filtering tool.
   Gotra is kept because families use it for ritual and marriage customs.
3. **Elders are the source.** Make it easy for an elder to talk while a grandchild types: voice input,
   large text, Hindi and other Indian languages.
4. **Offline-first, low-end friendly.** It should work on a ₹7,000 phone with patchy data.
5. **Inclusive.** Sikh and Jain families also use gotra. Muslim, Christian and other families use the tree
   without gotra fields. Gotra inheritance is patrilineal by default; matrilineal communities (e.g. in Kerala
   and Meghalaya) need it to be configurable.
6. **Information, not judgement.** Gotra and sapinda checks show what customs and the law say; the family decides.

## 3. Roadmap

### Phase 1: single-family app (this code)
Done: family entry, gotra inheritance, graphical tree, Hindi relationship finder, gotra check, backup, GEDCOM.

Next small steps:
- Photos per person; full dates, optionally with Hindu calendar tithi (useful for shraddh)
- Share the tree as an image or PDF (for WhatsApp; this is also the main growth channel)
- More languages: Marathi, Gujarati, Bengali, Punjabi, Tamil, Telugu, Kannada, Odia
- Voice entry ("Mere dada ka naam Ramprasad tha…")
- Regional relationship terms (Marathi *Kaka/Atya*, Bengali *Jethu/Pishi*, Tamil *Periyappa/Chithappa*…)

### Phase 2: accounts and family collaboration
- Done: login with mobile number OTP; cloud sync with offline support; invite codes shared on WhatsApp;
  roles per family space (owner, editor, viewer)
- Next: let each branch of the family be looked after by someone from that branch
- "Suggest an edit" with approval, plus full change history: lineage disputes are common, so every change must be traceable and reversible
- Per-person privacy: living people visible to family members only

### Phase 3: connecting families (the network effect)
- When two families' trees contain what looks like the same ancestor (similar name, same gotra,
  same native village, similar generation/years), suggest that they may be connected.
  **Both sides must confirm before trees are linked.**
- Opt-in discovery: "Families from village X with gotra Y who chose to be findable".
- Show the relationship between any two connected users, using the same finder as the app.

### Phase 4: heritage
- Digitising bahi records in partnership with tirth purohits (with their consent and a revenue share)
- Pitru paksha and shraddh reminders by tithi; family events
- Kuldevi temple information and visits
- Recorded oral histories from elders

## 4. Technology for the online version

- **App:** keep Kotlin + Jetpack Compose. The `core` module is plain Kotlin and can be shared with
  a server and, via Kotlin Multiplatform, with an iOS app later.
- **Backend:** for a fast start, Firebase (phone auth, Firestore, Storage). For the matching in Phase 3,
  a PostgreSQL database (recursive queries handle ancestor searches well; a graph database is not needed
  early) with a Kotlin (Ktor) or Node.js API. Host in an Indian region.
- **Data model changes:** person ids become UUIDs; each record belongs to a "family space"; edits
  are stored as an append-only history; conflicts are resolved as last-write-wins and remain visible in the history.
- **Matching:** start with simple rules (gotra via the existing spelling-tolerant `GotraNames.key`,
  native place, transliterated name similarity, birth decade). Add ML only if there is enough confirmed-match data.

## 5. Privacy and legal (get a lawyer to review before launch)

- **Digital Personal Data Protection Act, 2023** and its Rules: notice and consent in plain local language,
  verifiable parental consent for children's data, rights to access, correct and erase, a grievance officer,
  and breach reporting. Check the current state of the Rules and their phased deadlines when you build Phase 2.
- **Data about people who did not sign up** (relatives entered by others) is the hardest part. Mitigations:
  living people private by default, minimal data for them, an easy "remove me" request flow, and deceased
  ancestors handled more openly.
- **Not a legal record.** Make it clear in the app that the tree is not proof of lineage for property or succession.
- **Marriage checks:** same-gotra Hindu marriages are legally valid. Sapinda and "degrees of prohibited
  relationship" rules come from the Hindu Marriage Act, 1955, with exceptions for custom. Keep the wording informational.

## 6. Business model

- Core family tree: free, always.
- Paid extras: printed vanshavali charts and family-history books, large wall posters, extra photo and
  audio storage, "heritage" packages around weddings and pitru paksha.
- Partnerships: tirth purohits, community (samaj) associations, printing services.
- **Never:** selling data, or advertising targeted by caste or community.

## 7. Risks

| Risk | Mitigation |
|---|---|
| Used for caste profiling or discrimination | No caste field, no caste search, private by default, abuse reporting |
| Wrong or disputed lineage | Edit history, branch owners, "disputed" marker, no claim of legal validity |
| Elders find it hard to use | Voice input, Hindi-first, a "help an elder" mode with large text |
| Low trust in sharing family data | Offline-first start (this version), clear privacy promise, India hosting |
| Duplicate trees for the same family | Phase 3 matching, with confirmation by both sides |

## 8. Going to market

- Start with one region and community where lineage matters strongly (for example in Rajasthan, Haryana or
  Gujarat), with Hindi plus that region's language.
- Growth through sharing: tree images on WhatsApp, "invite your Chacha to add his branch".
- Time campaigns around **pitru paksha** and the wedding season.
- Work with samaj associations, which already maintain member directories.
