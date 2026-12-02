# Roadmap – Feature-Ideen vom 22.11.2026

Reihenfolge so gewählt, dass jeder Schritt auf dem vorherigen aufbaut. Jeder Schritt = Android **und** Web,
neue Funktion → Antwort in `assets/bot.json`, neue gespeicherte Felder → `readFrom`/`toJson`/`importJson` (beide Plattformen).

**Grundsatz Motivation:** positive Verstärkung, keine Schuld-/Verlustangst-Mechanik (kein „Du hast versagt“,
Ruhetage nie bestrafen). Kein Vergleich mit anderen Menschen / Bevölkerungsstatistiken (bewusst verworfen).

## Phase 0 – Aufräumen
0. ✅ **Bot-Fehler „einen“ ≈ „Eisen“** (erledigt 22.11.2026: Supplement-Suche `has(…, strict = true)` = Wörter unter 6 Buchstaben nur exakt; FAQ-Stichwörter „einen satz“/„satz ein“).

## Phase 1 – Ziele + Erfolgserlebnisse (Grundlage für alles Weitere)
1. ✅ (22.11.2026, Karte auf der Startseite statt im Profil-Dialog) **Langfristige Ziele im Profil.** Typen: Kraft (Übung + kg, über 1RM/Rekord), Ausdauer (Cardio-Übung + Minuten am Stück),
   Körpergewicht (Ziel-kg, Startwert merken), Gewohnheit („Ausdauer erhöhen“ = Cardio-Minuten/Woche,
   „gesund bleiben“ = Wochenziel-Quote + alle Muskelgruppen). JSON `goals`. Fortschritt in % als Karte auf der Startseite.
2. ✅ (22.11.2026) **Erfolgs-Berechnung** (eine gemeinsame Funktion, z. B. `achievements(session)`): Rekorde, bester Vergleich mit
   letztem Mal (Volumen, Sätze, Gewicht), x. Training der Woche, Muskel nach Pause wieder dabei, Ziel-Fortschritt.
   Liefert immer mindestens einen Erfolg. Wird von 3, 5, 7 und 10 wiederverwendet.
3. ✅ (22.11.2026) **Feier im SummaryScreen (Peak-End):** Konfetti (selbst gezeichnet: Compose-Canvas / CSS) + Vibration bei Rekorden,
   Erfolge aus 2 groß oben, Bezug zum Ziel („Noch 7,5 kg bis 100 kg – vor 3 Monaten waren es noch 20“).
4. ✅ (22.11.2026) **Meilensteine auf der Startseite:** nächste erreichbare Schritte („noch 2,5 kg bis 100 kg Kniebeuge“,
   „noch 1 Training bis Wochenziel“), bevorzugt passend zum Ziel.
5. ✅ (22.11.2026) **Der Morgen danach:** Zeile auf der Startseite zum letzten Training („Gestern: 12 Sätze, Rekord bei Rudern 💪“);
   Erinnerung mit Vorfreude statt Pflicht („Heute Beine – letztes Mal 90 kg, schaffst du 92,5?“ über `Progression.kt`);
   Neuanfang-Effekt (Montag / Monatsanfang / Neujahr: „Neue Woche, neues Ziel“).

## Phase 2 – Belohnungssystem
6. ✅ (22.11.2026) **Level-System:** Punkte für Trainings/Sätze/Ziel-Fortschritt → Level + Balken (Startseite/Profil), rückwirkend
   aus vorhandenen Daten berechnet, Level-Aufstieg wird im Summary gefeiert (nutzt 3).
7. ✅ (22.11.2026) **Abzeichen:** Übersicht (alle sichtbar außer „geheimen“), rückwirkend berechnet. Meilensteine (10./50./100. Training,
   1 t an einem Tag, Ziel erreicht) + seltene Überraschungen (Frühaufsteher < 7 Uhr, alle Muskelgruppen in einer Woche …).
   Neues Abzeichen im Summary (nutzt 2 + 3).
8. ✅ (22.11.2026) **Serie mit Joker:** Serie bleibt wochenbasiert, 1 Joker pro Monat (Urlaub/krank), damit sie nicht an einer Woche zerbricht.
9. ✅ Sprüche umgesetzt 22.11.2026 (Quotes.kt / quotes.js: 22 Sprüche, Auswahl nach Training, pro Training fest, ~5 % selten mit ✨). **OFFEN – Bilder (macht der Nutzer per KI, wenn er kann):** Spezialbilder für die seltenen Sprüche (Meerschweinchen mit goldener Gurke 🌟, vornehmes Meerschweinchen mit Zylinder 🎩) und Level-Optik (ab Level 5 Stirnband, 10 Hantel, 20 Gürtel/Kraftpose, 30 Eisen-Look, 40 Muskel-Meerschwein, 50 Krone) im Stil des App-Icons; danach in QuoteBubble / LevelCard einbauen. **Meerschweinchen:** zufällige Sprüche im Summary (Pool DE/EN, selten Spezialbild); Optik ändert sich mit dem Level
   (Stirnband, Hantel …). Braucht Bilder → zusammen mit den Übungsbildern per KI erzeugen.
10. ✅ (22.11.2026) **Identität im Rückblick:** „9 von 10 Wochen Ziel geschafft – das ist Routine“, Statistik über dich
    (Lieblingsübung, typische Trainingszeit, stärkste Muskelgruppe) in `Review.kt`.

## Phase 3 – Training verbessern
11. ✅ (22.11.2026; Scheibenrechner danach auf Wunsch wieder entfernt, Aufwärm-Rampe am 02.12.2026 ebenfalls) **Scheibenrechner** (Zielgewicht → Scheiben pro Seite; Stange + vorhandene Scheiben in den Einstellungen; in `SetInput`
    bei Langhantel) + **Aufwärm-Rampe** (aus Arbeitsgewicht 2–3 Aufwärmsätze, z. B. 40 % × 10, 60 % × 5, 80 % × 2).
12. ✅ (22.11.2026, als RIR 0–4+) **RPE/RIR pro Satz** (optional) → genauerer 💡-Vorschlag in `Progression.kt`; **%-Tabelle zum 1RM** im Reiter Fortschritt.
13. ✅ (22.11.2026) **Supersätze:** zwei Übungen im Workout verbinden, im Training automatischer Wechsel nach jedem Satz, Pause erst nach dem Paar.
14. ✅ (22.11.2026, ein globaler Block statt pro Workout) **Mehrwöchige Programme:** Blöcke (z. B. 4 Wochen Aufbau + 1 Woche Deload mit automatisch reduzierten Zielen),
    Erweiterung von `Plan.kt`; Deload-Hinweis kann RPE (12) und Erholungs-Check nutzen.

## Phase 4 – Körper + Auswertung
15. ✅ (22.11.2026) **Körpermaße** (Taille, Arm, Brust …) als weitere Kurven im Tab „Körper“ + **Körperfett/Muskelmasse** aus Health Connect.
    Passt auch als Zieltyp in 1 (z. B. Taillenumfang).
16. ❌ (gestrichen) **Relative Kraft** (eigener Rekord × Körpergewicht, nur für dich, kein Vergleich mit anderen).
17. ✅ (23.11.2026) **Jahresrückblick („Wrapped“):** Gesamtvolumen, häufigste Übung, größter Rekord-Sprung, längste Serie, erreichte Ziele,
    Abzeichen + Level des Jahres (nutzt 1–10 und `Review.kt`).

## Phase 5 – Große Brocken (❌ am 23.11.2026 gestrichen)
18. **Homescreen-Widget** (klassische `RemoteViews`, ohne Glance): Wochenziel, Serie, Level, „Heute dran“ + Schnellstart.
19. **Workout teilen per QR-Code** (offline, ohne `INTERNET`; QR-Erzeugung ohne Bibliothek selbst schreiben).
20. **Fortschrittsfotos** lokal in `filesDir`, Vorher/Nachher-Schieberegler (Backup-Frage klären, nicht ins JSON).
21. **Ernährung** aus Health Connect lesen (Eiweiß, kcal-Bilanz) statt eigenem Tagebuch.

## Phase 6 – Ernährung (besprochen 02.12.2026, Ziel: abnehmen, kcal + Eiweiß täglich tracken)
Entscheidungen: im Tab „Körper“ (kein eigener Tab), nur kcal + Eiweiß (keine KH/Fett), Einträge nach Frühstück/Mittag/Abend/Snacks,
Mahlzeit-Vorlagen aus Zutaten, Barcode-Scan nur in Android (Bibliothek dafür ausnahmsweise erlaubt), Web nur Suche/EAN eintippen.
23. ✅ (02.12.2026) **Ernährungstagebuch offline:** Lebensmittel (pro 100 g, Portion), Vorlagen, Tagebuch mit Kopie der Nährwerte,
    Schnelleintrag, Tagesziele mit Vorschlag, Karte im Tab Körper + Startseite, Bot-Antwort (Nutrition.kt, nutrition.js).
24. ✅ (02.12.2026, Suche über search.openfoodfacts.org mit Land der App-Sprache, Werte per EAN nachgeladen; OpenFoodFacts.kt / off.js) **Open Food Facts:** Suche nach Name und eingetipptem EAN (`world.openfoodfacts.org/api/v2/product/<ean>` bzw. Suche),
    Treffer als `Food` lokal speichern (danach offline, Werte änderbar). Erste Netzwerk-Funktion → `INTERNET`-Berechtigung,
    eigener User-Agent „GymTracker/<version>“, nur Suchbegriff/EAN wird gesendet; Android `HttpURLConnection` + `org.json`, Web `fetch` (CORS erlaubt).
25. ✅ (02.12.2026, BarcodeScan.kt, R8-Keep-Regeln in app/proguard-rules.pro) **Barcode-Scanner (nur Android):** Kamera → EAN → Schritt 24. Vermutlich Google Code Scanner (`play-services-code-scanner`,
    keine Kamera-Berechtigung nötig) als bewusste Ausnahme von „keine Dependencies“.
26. ✅ (02.12.2026) Runder ＋ mit Vorlage / einzelnem Lebensmittel / nur kcal; **Bilanz & Trend** (Balance.kt / balance.js): gegessen vs. Verbrauch der letzten 7 Tage, geglätteter Gewichtstrend, Tempo, Prognose fürs Gewichtsziel.
27. Ideen danach: Wochen-Bilanz im Rückblick (gegessen vs. Grundumsatz + Training), Ernährung nach Health Connect schreiben
    (`NutritionRecord`), persönliche Bot-Antworten („wie viel Eiweiß heute?“), echter Verbrauch aus Gewichtsverlauf + Essen
    (nach 2–3 Wochen Daten: Verbrauch = gegessen − Trendänderung × 7.700, Tagesziele automatisch anpassen), Eiweiß-Serie + Abzeichen,
    „wie gestern“ / Mahlzeit kopieren, Vorlage aus dem heutigen Essen.

Weiterhin separat geplant (siehe CLAUDE.md): KI-Coach, weitere Health-Connect-Ideen, Play-Store-Veröffentlichung.

## Backlog (noch nicht eingeplant)
22. **Übungskacheln selbst anordnen** (besprochen 23.11.2026; Tab „Übungen“, bisher Kategorie-Überschriften + alphabetisch, `ExerciseGrid` in HomeScreen.kt / home.js).
    `store.exercises` hat schon eine gespeicherte Reihenfolge → für eigene Anordnung kein neues Feld nötig. Ideen, vom kleinsten Aufwand an:
    - *Sortier-Umschalter* (Chips A–Z · Zuletzt trainiert · Am häufigsten · Eigene), Wahl in `settings` im JSON (gilt auch im Web).
    - *Anheften ⭐* über das Kachel-Menü → Abschnitt „Favoriten“ ganz oben (JSON `pinned` nur wenn nicht leer).
    - *Drag & Drop* im Modus „Anordnen“ (gedrückt halten ist schon das Menü): innerhalb der Kategorie, optional Kategorien selbst
      umsortieren (`groupOrder`); bei aktivem Filter/Suche gesperrt. Ohne Bibliothek: `detectDragGestures` + Treffer über
      `gridState.layoutInfo.visibleItemsInfo`, Auto-Scroll wie in WorkoutScreens.kt; Web: `enableDrag` aufs Raster erweitern.
    - Empfehlung: erst Umschalter + Anheften, Drag & Drop als „Eigene“ nachziehen. Eigene Ordner verworfen (überschneidet sich mit Workouts).

### Ideen aus der Analyse von FitnessOnline (02.12.2026)
Nur Ideen übernehmen, keine Inhalte (Texte, Datenbank, Icons sind urheberrechtlich geschützt).
Bereits vorhanden und daher nicht aufgenommen: Supersätze, Alternativen, Favoriten, Heatmap, Körpermaße, Puls, Ernährung.

*Training*
28. **Pause pro Übung** (bisher nur global `restSeconds`), z. B. Kniebeuge 3 min, Seitheben 60 s; Standard = globaler Wert.
29. **Satzschema / Wdh.-Ziel pro Übung im Workout:** „Konstant“ (3 × 10) oder „Pyramide“ (12/10/8 mit steigendem Gewicht), Ziel-Wdh. je Satz
    (bisher nur Ziel-Sätze, `repsGoal` aus dem Verlauf geschätzt).
30. **Frühere Ergebnisse antippen = Felder füllen / „Letzten Satz wiederholen“** (Felder bleiben standardmäßig leer, nur auf Wunsch).
31. **Einseitige Übungen im Training:** Timer/Eingabe „Arm 1 / Arm 2“ bzw. „Bein 1 / Bein 2“, Hinweis „Wdh. pro Arm eintragen“.
32. **Geschätzte Workout-Dauer** („~ 55 min“) in der Workout-Liste aus Ziel-Sätzen × (Ø-Satzdauer aus Verlauf + Pause).
33. **Schalter „Automatisch zur nächsten Übung“**, sobald das Satzziel einer Übung erreicht ist (wie bei Supersätzen schon).

*Auswertung*
34. **Tatsächliche Ø-Pause zwischen Sätzen** aus den Zeitstempeln (Summary + Rückblick), passt zu „⚠ Pause evtl. zu kurz“.
35. **„Anspruchsvollste Übungen“:** wo die Wdh. am häufigsten unter dem Ziel lagen (Rückblick).
36. **„Top-Übungen nach Fortschritt“:** Arbeitsgewicht in % vom Start bis heute (Rückblick / Jahresrückblick).
37. **Ø Ruhetage zwischen Trainings** + **Trainings-Zeitfenster als Diagramm** (Text gibt es schon in „Über dich“).
38. **Muskelverteilung pro Übung in %** (Torte/Balken aus den Wiki-Stufen) – fraglich, ob es neben der Heatmap etwas bringt.

*Plan & Erinnerung*
39. **Zyklischer Trainingsplan:** „N Tage Training, M Tage Pause“ unabhängig vom Wochentag, als Alternative zu `Workout.days`.
40. **Erinnerung „Körpermaße aktualisieren“** (z. B. alle 4 Wochen, nur Android).
41. **Startseiten-Karten anordnen/ausblenden** („Übersicht bearbeiten“ mit Ziehgriff; Startseite ist inzwischen lang).

*Körper*
42. **Weitere Maße:** Nacken, Schultern, Unterarm, Wade, Handgelenk + **links/rechts getrennt** (Erweiterung von `MeasureType`).

*Wissen / Ernährung*
43. **Wissensartikel** (Wiki-Reiter oder bot.json): Stagnation, Muskelkater, Pausen, Split-Training, Drop-Satz, negative Wdh.,
    Training bei Krankheit, Atmung, Grund- vs. Isolationsübungen … – Texte selbst schreiben.
44. **Sicherheitshinweise pro Übung** („⚠ Achtung“, getrennt von den Tipps), z. B. bei axialer Belastung der Wirbelsäule.
45. **Katalog-Filter „Zuhause / Studio / Draußen“ und „ohne Geräte“** (Gruppierung über vorhandenes `Equipment`).
46. **Tags für Mahlzeit-Vorlagen:** proteinreich, schnell, vegetarisch … (Filter im Picker).

*Teilen*
47. **Trainingsbericht als Bild teilen** (Story-Format 9:16, Kennzahlen + Erfolge; Canvas → PNG → Share-Intent, offline, ohne Bibliothek;
    Web: `<canvas>` + Web Share API).

*3D-Körperfigur* (besprochen 02.12.2026, Entscheidung offen). FitnessOnline nutzt `man.glb`/`woman.glb` (Muskeln als einzelne Meshes,
L/R getrennt, 3 Detailstufen, Heatmap über Textur-Masken) mit Google Filament – Modelle **nicht übernehmbar** (Urheberrecht, keine Lizenz)
und Filament/three.js wären große Dependencies. Optionen:
48. **A) 2D-Figur ausbauen** (klein, empfohlen): Seitenansicht und/oder weicher Dreh-Übergang vorne ↔ hinten in `BodyFigure` / bodymap.js.
49. **B) „Falsches 3D“** (mittel): Figur aus 8–12 Winkeln, Wischen = Drehteller; Muskelflächen je Winkel als Pfade (viel Zeichenarbeit).
50. **C) Echtes 3D ohne Bibliothek** (groß): eigenes Meerschweinchen-Modell (Blender, Muskeln als eigene Meshes), selbst gerendert mit
    OpenGL ES (Android) bzw. WebGL (Web): eigener glb-Leser, Shader, Drehen per Geste – getrennt für beide Plattformen.
51. **D) Freies Modell + Engine** (mittel): frei lizenziertes Anatomie-Modell (z. B. Z-Anatomy, CC-BY-SA) – Mensch statt Meerschweinchen,
    sehr detailliert, braucht trotzdem eine Engine (= Ausnahme von „keine Dependencies“).

*Muskel-Daten*
52. **Abgleich unserer Muskel-Zuordnung mit FitnessOnline** (besprochen 02.12.2026): deren Handbuch-DB
    (`fitnessonline-src/app/src/main/assets/db/handbook_de.db`, Tabelle `exercises`, 787 Übungen) hat je Übung
    `analytics_muscles_values` (Einzelmuskel-ID → % relativ zum Hauptmuskel, IDs = `muscle_XX`-Texte) und
    `analytics_pie_chart_values` (Gruppen-Verteilung in %). Nur als **Prüfliste für uns**: Skript vergleicht unsere
    `primary`/`secondary`/`regions` (assets/wiki/*.json) und listet Übungen, bei denen bei uns ein Muskel ganz fehlt →
    mit eigenem Fachwissen prüfen und ergänzen (wie Muskel-Review in 1.27). **Nichts aus deren DB übernehmen**
    (EU-Datenbankherstellerrecht); deren Gewichtung ist eigen (z. B. Kniebeuge: Gesäß 100 %, Quadrizeps ~45 %).

*Weitere Ideen aus der FitnessOnline-Handbuch-DB* (02.12.2026; nur Ideen, keine Inhalte übernehmen)
53. **Kategorie „Dehnen / Mobilität“** (dort 46 Dehnübungen, bei uns keine Kategorie): eigene Zeitübungen (`TIMED_CATALOG`),
    neue `MuscleGroup` (enum + `MUSCLE_GROUPS` in core.js + `defaultMotion()`), Wiki-Einträge; passt zu 43 („Warum Dehnen?“).
54. **Katalog-Lücken prüfen:** Geräte TRX, Medizinball, Gymnastikball, Plyo-Box, Springseil, Gravitron (Namensabgleich reicht,
    Übungsnamen sind keine geschützten Daten); neue Übungen nach den Regeln in CLAUDE.md (CATALOG + MOTION_OF + Wiki).
55. **Ausführung als nummerierte Schritte** im Wiki (`how` als Liste statt Fließtext) – im Training leichter lesbar; Android + Web + gen-data.
56. **Supplement-Wiki erweitern** (bisher 18): z. B. Kollagen, Glucosamin/Chondroitin, Casein, Melatonin, Omega-3, Citrullin, MSM –
    Texte selbst schreiben, Evidenz-Stufe angeben. Anabolika/Peptide („Apotheke“ dort) bewusst **nicht**.
57. **Timer-Ton wählbar** (nur Android): Systemtöne über `RingtoneManager` (ohne Bibliothek), Auswahl in den Pausen-Einstellungen.

*Übungsbilder & Videos* (02.12.2026; FitnessOnline hat 1.148 kleine 3D-Vorschaubilder mit rot markierten Muskeln in `assets/icons/`,
große Fotos/Videos nur als Links auf ihren Server – nichts davon übernehmbar oder verlinkbar)
58. **Hervorgehobene Muskeln im Übungsbild:** Stil-Block in `docs/bild-prompts.md` um „trainierte Muskeln leicht rötlich hervorgehoben“
    ergänzen, oder kleine Heatmap-Figur (`musclesOf`) als Ecke über dem Bild (`ExerciseImage` / Web gleich).
59. **Mini-Animation aus zwei Bildern:** Start- + Endposition je Übung (KI), im Wiki/Training im Wechsel überblendet – ohne Video/Bibliothek,
    aber doppelte Bildanzahl (Schlüssel z. B. `<bild-schlüssel>-2.jpg`, Import-Skripte erweitern).
60. **Knopf „Video ansehen“:** öffnet per Intent (`ACTION_VIEW`) eine YouTube-Suche nach dem Übungsnamen (übersetzt, + „Ausführung“/„form“)
    – keine `INTERNET`-Berechtigung nötig, App sendet nichts selbst; Web als normaler Link (`target=_blank`). Im Wiki-Blatt + Übungs-Info.

*Letzte Ideen aus der FitnessOnline-Analyse* (02.12.2026)
61. **Ergebnis-Foto zum Teilen („Selfie-Bericht“):** Foto (System-Picker ohne Berechtigung bzw. Kamera-Intent) + Trainingswerte als Overlay,
    Zuschneiden/Drehen/Spiegeln, Format 3:4 / 9:16 – größere Variante von 47.
62. **Dauerhafte Benachrichtigung während des Trainings** (nur Android): „Training läuft · 34:12 · Übung 3/6“ in Leiste + Sperrbildschirm
    (Foreground-Service oder laufende Benachrichtigung mit Chronometer, wie `RestTimer.kt`), antippen = zurück ins Training.
63. **„Training überspringen“ im Plan:** bei fester Reihenfolge (A → B → C) zum nächsten Workout weiterspringen, übersprungenes bleibt offen
    (Ergänzung zu `planPick`).
64. **Schalter für Sprüche:** Meerschweinchen-Sprüche im Summary (`QuoteBubble`) in den Einstellungen abschaltbar.
65. **Textgröße in der App** unabhängig vom System (z. B. 90–130 %, über `LocalDensity.fontScale` / Web CSS-Variable), Einstellung „Darstellung“.
66. **Körpermaße mit Foto:** optional Foto(s) je Mess-Eintrag (lokal in `filesDir`, nicht im JSON – Backup-Frage klären);
    kleinere Variante der gestrichenen Fortschrittsfotos (Phase 5, Punkt 20).

*Technik / Programmierweise* (02.12.2026, aus der FitnessOnline-Analyse; alles ohne zusätzliche Dependencies)
67. **Debug-Menü (nur Debug-Build, `BuildConfig.DEBUG`)** – Favorit: **Uhr verstellen** (zentrale `now()`-Funktion statt verstreuter
    `System.currentTimeMillis()`/`Calendar.getInstance()`, Web gleich), **Testdaten erzeugen** (z. B. 6 Monate Trainings, Gewicht, Ernährung
    statt JSON per `sed`), Erinnerung/Pausen-Benachrichtigung sofort auslösen, `Hints` zurücksetzen. Im Release nicht enthalten.
68. **Feature-Schalter:** halbfertige Funktionen hinter `object Features { var x = false }` (im Debug-Menü umschaltbar), damit Releases möglich bleiben.
69. **„Actions“ pro Bildschirm (MVI):** `sealed class Action` + eine `onAction(action)` je großem Bildschirm (wie Redux-Reducer) –
    nur bei ohnehin anstehendem Umbau, z. B. `TrainingScreen.kt`.
70. **Startseite als Liste von Karten-Bausteinen** (ID + gespeicherte Reihenfolge/Sichtbarkeit) – technische Grundlage für 41.
71. **`FileProvider` zum Teilen von Bildern** (in `androidx.core` enthalten, `res/xml/file_paths.xml`) – Voraussetzung für 47 und 61.
72. **App-Sprache aus den Android-Einstellungen** (Android 13+, `locales_config.xml` + `LocaleManager`): beim Start auslesen und
    `appLanguage` setzen bzw. bei Änderung in der App zurückschreiben – geringe Priorität.

*Gewichte & Eingabe* (02.12.2026, letzte Punkte aus der FitnessOnline-Analyse)
73. **Startgewicht-Empfehlung für neue Übungen** (vor dem ersten Verlauf): aus Profil (Geschlecht, Alter), Körpergewicht und
    Erfahrungslevel (74) mit Faustwerten je Grundübung (z. B. Bankdrücken Anfänger ≈ 0,5 × Körpergewicht), auf Scheiben gerundet
    (`roundPlate`); Anzeige wie der 💡-Vorschlag in `Progression.kt`.
74. **Erfahrungslevel im Profil** (Ohne Erfahrung / Anfänger / Fortgeschritten / Experte / Profi mit Kurzbeschreibung, JSON `profile.level`
    nur wenn gesetzt) – für 73 und den Workout-Assistenten (Anzahl Übungen/Sätze).
75. **Eingabe-Hinweis pro Gerät** unter `SetInput` (kleine graue Zeile aus `Equipment`): „Gewicht einer Hantel“, „Stange mitzählen“,
    „nur Zusatzscheiben, Schlitten nicht mitzählen“, „Wdh. pro Arm“ – für vergleichbare Einträge (Rekorde, Volumen).
76. **Satz-Vorgabe als % vom Maximalgewicht** („70 % 1RM“ → kg aus dem 1RM, gerundet) – Verbindung von 1RM-Tabelle und Satzschema (29).
77. **Dieselbe Übung mehrmals im Workout** (z. B. Bankdrücken schwer am Anfang, leicht am Ende) – **großer Umbau**: Übungsname ist
    Schlüssel (`targets`, `links`, Pager, `sessionWorkout` entfernt Doppelte absichtlich); nur der Vollständigkeit halber notiert.

*UX-Ideen aus der FitnessOnline-Analyse* (02.12.2026; Favoriten: 78, 80, 88, 84)
Training
78. **Automatischer Wechsel mit Countdown + „Abbrechen“:** nach dem letzten Satz einer Übung bzw. im Supersatz kleiner Kreis ~3 s
    („Weiter zur nächsten Übung“ / „Supersatz: weiter zur ersten Übung“), abbrechbar – statt sofortigem Sprung (`supersetNext`); zu 33.
79. **Fortschrittsbalken oben im Training** („Workout zu 45 % erledigt“, aus `goalCompletion`), dünn unter der Titelzeile.
80. **„Das war die letzte Übung. Training beenden?“** einmalig, sobald alle Ziel-Sätze erreicht sind (nicht bei Ziel 0 / freiem Training).
81. **Schalter „Keine Pause“** im Pausen-Editor (Bauch, Zirkel) – zu 28.
82. **Einstellung „Bei Ablauf des Timers“:** Ton / Vibration / beides / lautlos (eigener lautloser Benachrichtigungskanal) – zu 57.
Erklären
83. **Kurze Feature-Einführung pro Bildschirm:** beim ersten Öffnen Bottom-Sheet mit 4–8 Seiten (Titel + 1 Satz) für Workout-Liste,
    Training, Ernährung; über ❔ wieder aufrufbar (merken wie `Hints`, gerätegebunden).
84. **Jede Kennzahl erklärbar:** einheitlich „Kennzahl antippen = Erklärung in einem Satz“ (Rekord, Fortschritt seit Beginn, Δ zum letzten Mal,
    Volumen, kcal …) statt ⓘ nur an manchen Stellen.
85. **Leere Zustände prüfen:** überall Titel + „erscheint, sobald …“ + Knopf zur passenden Aktion (Durchgang durch alle Listen/Karten, Android + Web).
Startseite / Auswertung
86. **Übung auf der Startseite anheften:** „📌 Auf Startseite“ im Übungsdetail → Karte mit Fortschrittskurve (`ExerciseProgress`) – zu 41/70.
87. **Muskelauswertung:** Umschalter „Liste / Diagramm“ + Schalter „Muskelnamen anzeigen“ auf der Figur.
Motivation ohne Druck
88. **Pause-Modus (Urlaub/krank):** Schalter; solange an: keine Erinnerungen, Serie eingefroren, Wochenziel zählt nicht als verpasst
    (für längere Pausen als der Joker; JSON z. B. `pauses` = [{ from, to }] damit es rückwirkend in Serie/Abzeichen/Wrapped stimmt).
Prüfen
89. **Einheitliche Ansprache in den Übersetzungen** (FR/IT/ES/TR: du vs. Sie, tu/vous …) – dort wechselt es ständig; Regel in `docs/uebersetzen.md`.
Bewusst nicht übernehmen: Sperren/Bevormundung (12-h-Sperre, Überspringen-Limit, Abo-Sperren), viele Rückfrage-Dialoge (bei uns Undo),
Bewertungs-Nachfragen.

*Berechnungen* (02.12.2026; bei FitnessOnline rechnet der Server kcal und Berichte – Formel nicht in der App, App liefert nur
Summen, Ø-Pause, Erfüllung in % und Werte der Uhr; unsere lokale MET/Keytel-Berechnung ist transparenter)
90. **Schritte während des Trainings** (nur Android): `StepsRecord` aus Health Connect im Trainingszeitraum (neue Erlaubnis READ_STEPS),
    Kennzahl im Summary v. a. bei Cardio/Zirkel; passt zur HC-Idee „Schritte/Tagesaktivität“. Speichern wie `hr` an der `TrainingSession`.
91. **Erfüllung über Wiederholungen statt nur Sätze:** `goalCompletion` optional aus erreichten vs. Ziel-Wdh. (nur bei Übungen mit
    Wdh.-Ziel, sonst wie bisher Sätze) – setzt 29 (Satzschema / Wdh.-Ziel pro Übung) voraus.

*Sinnvolle Zusatz-Infos für den Nutzer* (02.12.2026, angeregt durch die FitnessOnline-Analyse)
92. **Mess-Anleitung pro Körpermaß** in der Maße-Karte (graue Zeile je `MeasureType`): z. B. „Taille: Höhe Bauchnabel, morgens, ausgeatmet“,
    „Arm: dickste Stelle, angespannt“ – vergleichbarere Messungen.
93. **„Δ zur letzten Messung“** zusätzlich zu „Δ seit Beginn“ bei Maßen (und prüfen: Gewicht, Übungsfortschritt).
94. **BMI + FFMI** im Tab Körper (Größe aus Profil, Gewicht, Körperfett): FFMI = fettfreie Masse / Größe² (+ Korrektur 6,1 × (1,8 − Größe)),
    nur wenn Körperfett vorhanden; kurze Einordnung per ⓘ, keine Bewertung/Kritik.
95. **Grund- vs. Isolationsübung kennzeichnen:** Etikett im Übungs-Info-Reiter + Anteil im Workout-Überblick („4 Grund-, 3 Isolationsübungen“);
    Feld je Grundübung im Wiki-JSON (gen-data prüft).
96. **Sättigungs-/Eiweiß-Ampel bei Lebensmitteln:** kcal pro Gramm (niedrig = sättigend bei wenig kcal) und Eiweiß pro 100 kcal
    (Magerquark ≈ 18 g, Nüsse ≈ 3 g) aus den gespeicherten Werten, Farbpunkt in `IngredientPage` und `FoodDialog` (Android + Web).
97. **„Trainingstage“ getrennt von „Trainings“** im Rückblick/Jahresrückblick (mehrere Trainings an einem Tag = 1 Trainingstag).
