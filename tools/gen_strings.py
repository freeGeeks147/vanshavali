#!/usr/bin/env python3
"""Generates app/src/main/res/values{,-hi}/strings.xml from one table so both languages stay in sync.
Run from the repository root:  python3 tools/gen_strings.py"""
import os
from xml.sax.saxutils import escape

S = {
 # key: (English, Hindi)
 "app_name": ("Vanshavali", "वंशावली"),
 "back": ("Back", "वापस"),
 "more": ("More options", "और विकल्प"),
 "cancel": ("Cancel", "रद्द करें"),
 "save": ("Save", "सहेजें"),
 "edit": ("Edit", "बदलें"),
 "delete": ("Delete", "हटाएँ"),
 "search_hint": ("Search by name, gotra or village", "नाम, गोत्र या गाँव से खोजें"),
 "no_matches": ("No one found", "कोई नहीं मिला"),
 "tap_to_choose": ("Tap to choose", "चुनने के लिए दबाएँ"),
 "unknown_short": ("?", "?"),

 "welcome_title": ("Build your family's vanshavali", "अपने परिवार की वंशावली बनाएँ"),
 "welcome_body": ("Start with yourself, then add your parents, grandparents and as many generations back as you know. Gotra entered once on an elder flows down to everyone in the line.",
                  "पहले स्वयं को जोड़ें, फिर माता-पिता, दादा-दादी और जितनी पीढ़ियाँ आप जानते हैं। किसी बुज़ुर्ग पर एक बार गोत्र लिखें, वह पूरे वंश में अपने-आप आ जाएगा।"),
 "start_with_yourself": ("Start with yourself", "स्वयं से शुरू करें"),
 "restore_backup": ("Restore from backup", "बैकअप से वापस लाएँ"),
 "family_stats": ("%1$d people · %2$d generations", "%1$d सदस्य · %2$d पीढ़ियाँ"),
 "add_person": ("Add person", "सदस्य जोड़ें"),
 "relationship_finder": ("Relationship finder", "रिश्ता खोजें"),
 "gotra_check": ("Gotra check", "गोत्र मिलान"),
 "backup_export": ("Backup & export", "बैकअप और निर्यात"),

 "family_tree": ("Family tree", "वंश वृक्ष"),
 "ancestors": ("Ancestors", "पूर्वज"),
 "descendants": ("Descendants", "वंशज"),
 "find_relationship": ("Find relationship", "रिश्ता खोजें"),
 "parents": ("Parents", "माता-पिता"),
 "spouses": ("Spouse", "जीवनसाथी"),
 "children": ("Children", "संतान"),
 "siblings": ("Brothers & sisters", "भाई-बहन"),
 "add_relation": ("Add %1$s", "%1$s जोड़ें"),
 "add_relation_of": ("Add %1$s of %2$s", "%2$s के %1$s जोड़ें"),
 "link_existing": ("Link existing…", "मौजूदा सदस्य जोड़ें…"),
 "link_existing_as": ("Link existing: %1$s", "मौजूदा सदस्य जोड़ें: %1$s"),
 "remove_link": ("Remove this link", "यह संबंध हटाएँ"),
 "rel_father": ("father", "पिता"),
 "rel_mother": ("mother", "माता"),
 "rel_spouse": ("spouse", "जीवनसाथी"),
 "rel_son": ("son", "बेटा"),
 "rel_daughter": ("daughter", "बेटी"),
 "rel_brother": ("brother", "भाई"),
 "rel_sister": ("sister", "बहन"),
 "late_marker": ("Late (स्वर्गीय)", "स्वर्गीय"),
 "gotra": ("Gotra", "गोत्र"),
 "gotra_inherited": ("%1$s (from %2$s)", "%1$s (%2$s से)"),
 "married_gotra": ("Gotra after marriage", "विवाह के बाद गोत्र"),
 "not_recorded": ("Not recorded", "दर्ज नहीं"),
 "native_place": ("Native place (mool gaon)", "मूल गाँव / स्थान"),
 "native_place_hint": ("Village or town the family comes from", "जिस गाँव या कस्बे से परिवार आया"),
 "kuldevta": ("Kuldevta / Kuldevi", "कुलदेवता / कुलदेवी"),
 "notes": ("Notes", "टिप्पणी"),
 "paternal_line": ("Paternal line", "पितृ वंश"),
 "delete_title": ("Delete %1$s?", "%1$s को हटाएँ?"),
 "delete_body": ("Their children and spouse stay in the family, only the links to this person are removed.",
                 "उनकी संतान और जीवनसाथी परिवार में रहेंगे, केवल इस व्यक्ति से संबंध हटेंगे।"),

 "edit_person": ("Edit details", "विवरण बदलें"),
 "given_name": ("Name *", "नाम *"),
 "surname": ("Surname", "उपनाम"),
 "gender": ("Gender", "लिंग"),
 "male": ("Male", "पुरुष"),
 "female": ("Female", "स्त्री"),
 "unknown": ("Not known", "पता नहीं"),
 "living": ("Living", "जीवित"),
 "birth_year": ("Birth year", "जन्म वर्ष"),
 "death_year": ("Death year", "मृत्यु वर्ष"),
 "year_hint": ("An approximate year is fine. Leave blank if not known.", "अनुमानित वर्ष भी चलेगा। पता न हो तो खाली छोड़ें।"),
 "gotra_hint": ("Birth gotra (father's gotra)", "जन्म का गोत्र (पिता का गोत्र)"),
 "gotra_will_inherit": ("Leave blank to inherit %1$s from the father", "खाली छोड़ें तो पिता से %1$s गोत्र आएगा"),
 "err_name_required": ("Please enter a name", "कृपया नाम लिखें"),
 "placeholder_father": ("Father of %1$s", "%1$s के पिता"),

 "tree_hint": ("Tap anyone to open them. Scroll sideways for more.", "किसी पर भी दबाकर खोलें। और देखने के लिए स्क्रॉल करें।"),
 "from_eldest": ("From %1$s (eldest)", "%1$s से (सबसे बड़े)"),

 "relationship_intro": ("Choose two family members to see what they call each other.", "दो सदस्य चुनें और देखें कि वे एक-दूसरे के क्या लगते हैं।"),
 "person_a": ("First person", "पहला व्यक्ति"),
 "person_b": ("Second person", "दूसरा व्यक्ति"),
 "swap": ("Swap ⇅", "अदला-बदली ⇅"),
 "is_relation_of": ("%1$s is %2$s's", "%1$s, %2$s के/की"),
 "no_connection": ("No connection recorded between these two yet.", "इन दोनों के बीच अभी कोई संबंध दर्ज नहीं है।"),

 "gotra_intro": ("See what common customs say about a proposed match: same gotra, the 3- or 4-gotra rule, and close blood relation.",
                 "प्रस्तावित रिश्ते के बारे में प्रचलित रीतियाँ देखें: एक ही गोत्र, तीन या चार गोत्र का नियम, और नज़दीकी रक्त संबंध।"),
 "from_family_tree": ("From family tree", "वंश वृक्ष से"),
 "enter_gotras": ("Enter gotras", "गोत्र लिखें"),
 "custom_followed": ("Custom your family follows", "आपके परिवार की रीति"),
 "custom_same": ("Own gotra only", "केवल अपना गोत्र"),
 "custom_three": ("3 gotras", "तीन गोत्र"),
 "custom_four": ("4 gotras", "चार गोत्र"),
 "side_a": ("Boy's side", "वर पक्ष"),
 "side_b": ("Girl's side", "वधू पक्ष"),
 "role_own": ("Own gotra", "अपना गोत्र"),
 "role_mother": ("Mother's gotra", "माता का गोत्र"),
 "role_fathers_mother": ("Dadi's gotra", "दादी का गोत्र"),
 "role_mothers_mother": ("Nani's gotra", "नानी का गोत्र"),
 "results": ("Results", "परिणाम"),
 "finding_same": ("Same gotra (%1$s): a sagotra match.", "एक ही गोत्र (%1$s): सगोत्र रिश्ता।"),
 "finding_cross": ("%1$s's gotra (%2$s) is the same as %3$s's %4$s.", "%1$s का गोत्र (%2$s), %3$s के %4$s जैसा है।"),
 "finding_missing": ("%1$s: %2$s not recorded, so it could not be checked.", "%1$s: %2$s दर्ज नहीं, इसलिए जाँच नहीं हो सकी।"),
 "finding_sapinda_lineal": ("One is a direct ancestor of the other.", "एक व्यक्ति दूसरे का सीधा पूर्वज है।"),
 "finding_sapinda": ("Within sapinda limits. Nearest common ancestors: %1$s.", "सपिंड सीमा के भीतर। निकटतम साझा पूर्वज: %1$s।"),
 "finding_blood": ("Blood relatives beyond sapinda limits: %1$s is %2$s's %3$s.", "सपिंड सीमा के बाहर रक्त संबंध: %1$s, %2$s के %3$s हैं।"),
 "finding_none": ("No gotra or close blood-relation concerns under this custom.", "इस रीति के अनुसार गोत्र या नज़दीकी रक्त संबंध की कोई बाधा नहीं।"),
 "gotra_disclaimer": ("Customs differ between communities and regions; this is information, not a ruling. Under Indian law, same-gotra Hindu marriages are valid. The Hindu Marriage Act, 1955 prohibits marriages within sapinda limits (5 generations on the father's side, 3 on the mother's) unless custom permits; the check here is simplified and only as good as the data entered.",
                      "रीतियाँ समुदाय और क्षेत्र के अनुसार अलग होती हैं; यह केवल जानकारी है, निर्णय नहीं। भारतीय कानून में सगोत्र हिंदू विवाह मान्य है। हिंदू विवाह अधिनियम, 1955 सपिंड सीमा (पिता की ओर 5 पीढ़ी, माता की ओर 3) के भीतर विवाह को निषिद्ध करता है, जब तक रीति इसकी अनुमति न दे; यहाँ की जाँच सरल रूप में है और दर्ज जानकारी जितनी ही सही है।"),

 "privacy_note": ("Your family data is stored only on this phone. Nothing is uploaded. Save a backup regularly, and keep it somewhere safe, such as your own Google Drive.",
                  "आपके परिवार की जानकारी केवल इसी फ़ोन में रहती है, कहीं अपलोड नहीं होती। नियमित रूप से बैकअप बनाएँ और उसे सुरक्षित जगह, जैसे अपने Google Drive में रखें।"),
 "backup": ("Backup", "बैकअप"),
 "backup_explain": ("A backup file holds your whole family. Use it to move to a new phone, or share it with a relative who also uses Vanshavali.",
                    "बैकअप फ़ाइल में पूरा परिवार रहता है। नए फ़ोन पर ले जाने या Vanshavali इस्तेमाल करने वाले रिश्तेदार को भेजने के लिए इसका उपयोग करें।"),
 "save_backup": ("Save backup file", "बैकअप फ़ाइल सहेजें"),
 "add_from_backup": ("Add a relative's backup to my tree", "रिश्तेदार का बैकअप अपने वृक्ष में जोड़ें"),
 "restore_warning": ("This replaces everyone currently in the app with the people in the backup file.", "इससे ऐप में अभी मौजूद सभी सदस्य बैकअप फ़ाइल के सदस्यों से बदल जाएँगे।"),
 "choose_file": ("Choose file", "फ़ाइल चुनें"),
 "gedcom": ("GEDCOM export", "GEDCOM निर्यात"),
 "gedcom_explain": ("GEDCOM is the standard format used by genealogy websites and programs such as FamilySearch, MyHeritage and Gramps.",
                    "GEDCOM वंशावली वेबसाइटों और प्रोग्रामों (जैसे FamilySearch, MyHeritage, Gramps) का मानक फ़ॉर्मैट है।"),
 "hide_living": ("Hide names and details of living people", "जीवित लोगों के नाम और विवरण छिपाएँ"),
 "export_gedcom": ("Export GEDCOM file", "GEDCOM फ़ाइल निर्यात करें"),

 "msg_saved": ("Saved %1$s", "%1$s सहेजा गया"),
 "msg_deleted": ("Deleted %1$s", "%1$s हटाया गया"),
 "msg_linked": ("Linked", "संबंध जोड़ा गया"),
 "msg_unlinked": ("Link removed", "संबंध हटाया गया"),
 "msg_backup_saved": ("Backup saved", "बैकअप सहेजा गया"),
 "msg_gedcom_saved": ("GEDCOM file saved", "GEDCOM फ़ाइल सहेजी गई"),
 "msg_imported": ("Imported %1$d people", "%1$d सदस्य जोड़े गए"),
 "err_same_person": ("Can't link a person to themselves", "किसी व्यक्ति को स्वयं से नहीं जोड़ सकते"),
 "err_cycle": ("That would make someone their own ancestor", "इससे कोई अपना ही पूर्वज बन जाएगा"),
 "err_already_married": ("They are already recorded as married", "इनका विवाह पहले से दर्ज है"),
 "err_needs_parent": ("Add a parent first: brothers and sisters are linked through parents", "पहले माता या पिता जोड़ें: भाई-बहन माता-पिता के ज़रिए जुड़ते हैं"),
 "err_not_found": ("Person not found", "सदस्य नहीं मिला"),
 "err_bad_backup": ("That file is not a Vanshavali backup", "यह Vanshavali बैकअप फ़ाइल नहीं है"),
 "err_io": ("Could not read or write the file: %1$s", "फ़ाइल पढ़ी या लिखी नहीं जा सकी: %1$s"),
}

def android_escape(s):
    s = escape(s)
    return s.replace("\\", "\\\\").replace("'", "\\'").replace('"', '\\"')

root = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "app", "src", "main", "res")
for folder, idx in (("values", 0), ("values-hi", 1)):
    path = os.path.join(root, folder, "strings.xml")
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8") as f:
        f.write('<?xml version="1.0" encoding="utf-8"?>\n<!-- Generated by tools/gen_strings.py: edit that file, not this one. -->\n<resources>\n')
        for key, vals in S.items():
            attrs = ""
            f.write(f'    <string name="{key}"{attrs}>{android_escape(vals[idx])}</string>\n')
        f.write("</resources>\n")
print(f"wrote {len(S)} strings x 2 languages")
