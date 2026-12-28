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
27. Ideen danach: ✅ Wochen-Bilanz im Rückblick (03.12.2026: Zeilen „🍽 Ø gegessen · Ø verbraucht (N Tage erfasst) · davor Ø …“ und
    „⚖️ Bilanz … ≈ … kg · Ø Eiweiß“, Woche ab 4 / Monat ab 12 vollständig erfassten Tagen, neutral), Ernährung nach Health Connect schreiben
    (`NutritionRecord`), persönliche Bot-Antworten („wie viel Eiweiß heute?“), ✅ echter Verbrauch aus Gewichtsverlauf + Essen
    (03.12.2026, `measuredBurn` in Balance.kt: 28-Tage-Fenster, mind. 14 vollständige Tage ≥ 80 %, 3 Wiegungen über 10 Tage,
    Regressionsgerade, 70–140 % der Formel, mit Formel gemischt; Tagesziel nicht automatisch, sondern Vorschlag „Übernehmen / Später“
    höchstens 1× pro Woche, Schritt ±150 kcal, Undo; Zielvorschlag −500 bzw. +250 bei Gewichtsziel über dem Trend), Eiweiß-Serie + Abzeichen,
    ✅ „wie gestern“ / Mahlzeit kopieren, Vorlage aus dem heutigen Essen (03.12.2026: „Wie gestern“ nur bei leerer Mahlzeit, ⋮ je Mahlzeit
    = „Auf heute kopieren“ / „Als Vorlage speichern“, Schnelleinträge werden nicht übernommen).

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
**Quelle:** dekompiliertes APK von FitnessOnline 2.30 unter `C:\Users\derek\Documents\apps\fitnessonline\fitnessonline-src`
(Überblick: `ARCHITEKTUR.md` dort; UI-Texte: `app/src/main/res/values-de/strings.xml`; Handbuch-DB: `app/src/main/assets/db/handbook_de.db`,
lesbar mit `sqlite3` aus den Android Platform-Tools, z. B. `sqlite3 -readonly handbook_de.db ".schema"`).
**Rechtlich:** nur Ideen übernehmen – Texte, Datenbank-Inhalte, Bilder, Töne, 3D-Modelle sind geschützt.
Bereits vorhanden und daher nicht aufgenommen: Supersätze, Alternativen, Favoriten, Heatmap, Körpermaße, Puls, Ernährung, Workout duplizieren.

**Für jeden Punkt gilt (siehe CLAUDE.md):** Android **und** Web (`web/js/…`) umsetzen, sofern nicht „nur Android“ dabeisteht; UI-Texte über `tr()`
+ Übersetzungen FR/IT/ES/TR (`node web/tools/i18n.mjs`); neue JSON-Felder optional lesen (`opt…`), nur schreiben wenn gesetzt, bei Import leeren;
neue gerätegebundene Prefs in `backup_rules.xml`/`data_extraction_rules.xml` prüfen; Antwort in `assets/bot.json` ergänzen; Dateitabelle in
CLAUDE.md nachziehen; Punkt hier abhaken (✅ + Datum). **„Offen:“** = vor dem Umsetzen mit dem Nutzer klären.

**Plan (vom Nutzer bestätigt 03.12.2026)** – ausgerichtet an Weihnachten/Neujahr und an genug Ernährungsdaten (Tracking seit 02.12.):
1. **Release 1.28 (bis ~20.12.):** **67** Debug-Menü zuerst (Uhr verstellen: erster Jahresrückblick am 1.1., Neuanfang 1.–7. Januar und
   Abzeichen „1. Januar“ sonst erst live testbar; Umstellung auf `now()` als eigener Commit ohne andere Änderungen), dann **88** Pause-Modus
   (Feiertage, Serie soll nicht am Jahreswechsel brechen), schnelle Gewinne **97** Trainingstage, **34** Ø-Pause (beide gleich im ersten Wrapped),
   **64** Sprüche-Schalter, **92** Mess-Anleitung (**60** Video-Knopf am 03.12. auf Wunsch nach hinten gestellt → nach Paket 2).
2. **Release 1.29 (erste Januarhälfte), Trainingsablauf am Stück:** **28 + 81** Pause pro Übung / „Keine Pause“, **78 + 33** Auto-Wechsel mit
   Countdown, **80** „letzte Übung – beenden?“, **79** Fortschrittsbalken (alle in TrainingScreen.kt / `supersetNext` / `RestTimerEffect`).
   Dazu Ernährung aus 27: „wie gestern“ / Mahlzeit kopieren, Vorlage aus heutigem Essen, **96** Eiweiß-Ampel.
3. ✅ (umgesetzt 03.12.2026, erscheint von selbst, sobald genug Daten da sind) **Release 1.30 (ab Mitte/Ende Januar, wenn 3–4 Wochen Ernährungsdaten da sind):** echter Verbrauch aus Gewichtstrend + Essen mit
   automatisch angepassten Tageszielen, Wochen-Bilanz im Rückblick (beide aus 27).
4. **Danach, erst Fragen klären:** **29** Satzschema (dann 35, 76, 91 – alle ✅), **70 → 41 → 86** Startseite aus Bausteinen/anpassen/anheften, Inhaltsarbeit **43, 44, 95** (fachlich gegenlesen lassen), **84** Kennzahlen erklärbar, **75** Eingabe-Hinweis.
5. **Zurückgestellt:** 47 + 71 Bericht teilen (04.12.2026 auf Wunsch ans Ende gestellt, Plan stand: Vorschau mit Story/Quadrat, Heatmap, Spruch, Schalter „Gewichte zeigen“), 49–51 (3D), 77, 69, 98 (erst mit Play Store); 38, 72, 87 und 22 überschneiden sich mit Vorhandenem (Favoriten).
Offene Fragen vor Paket 2: 28 – Übungs-Pause nur im Workout oder auch im freien Training? 78 – Countdown 3 s okay?

#### Training
28. ✅ (03.12.2026; freies Training ändert weiter den Standard, Pausen-Kreis ändert im Workout nur die Übung + einmaliger Hinweis, Supersatz = Pause der letzten Übung, Einstellung auch im Ziel-Dialog der Workout-Liste) **Pause pro Übung.** Heute gibt es nur die globale Standard-Pause `store.restSeconds` (Einstellungen → Pausen-Timer, `RestSettings`;
    im Training `TrainingScreen.kt` ~Z. 146/519, Pausen-Kreis antippen = Länge ändern, Web `training.js`).
    Neu: eigene Pause je Übung im Workout, z. B. Kniebeuge 180 s, Seitheben 60 s; fehlt sie, gilt `restSeconds`.
    Daten: `Workout.rests: Map<String, Int>` (Sekunden), JSON `rests` nur wenn nicht leer (wie `targets`); in `sessionWorkout` beim Tausch mitnehmen.
    UI: in der Workout-Liste neben der Ziel-Pille (`TargetStepper`) bzw. in `WorkoutExercisePage`; im Training nutzt der Pausen-Kreis den Übungswert.
    Zusammen mit 81 („Keine Pause“ = 0). Offen: auch pro Übung global (ohne Workout), z. B. für freies Training?
29. ✅ (umgesetzt 03.12.2026, RepScheme.kt / repscheme.js: drei Arten Fest „5“ / Bereich „8-12“ / Pyramide „12,10,8“, kein Gewicht je Satz (→ 76), Pyramide legt die Ziel-Sätze fest, keine Schemata in Vorlagen, nicht im freien Training, nicht für Cardio/Zeitübungen; 💡: mehr Gewicht erst, wenn alle Sätze die Zahl bzw. Obergrenze schaffen, bei der Pyramide jeder Satz sein Ziel) **Satzschema / Wdh.-Ziel pro Übung.** Heute: nur Ziel-Sätze (`Workout.targets`, 0 = optional); das Wdh.-Ziel im Training (`repsGoal`,
    TrainingScreen.kt) wird aus dem Verlauf geschätzt. Neu: je Übung im Workout optional Wdh.-Bereich (z. B. 8–12) oder Pyramide
    (Wdh. je Satz, z. B. 12/10/8). Daten z. B. `Workout.reps: Map<String, String>` („8-12“ bzw. „12,10,8“), JSON `reps` nur wenn nicht leer.
    Nutzen: `repsGoal` nimmt dann das Ziel statt der Schätzung; `progressionSuggestion` (Progression.kt, doppelte Progression) nutzt den Bereich;
    Grundlage für 35, 76, 91. Offen: Eingabe-UI (Chips „Konstant / Pyramide“ + Zahlen) und ob das Gewicht je Satz mit vorgegeben wird (→ 76).
30. ✅ (04.12.2026, RepeatSet.kt; Chip „↻ Wie eben / Wie letztes Mal“ über den Feldern nur bei leeren Feldern, ↻ je Satz früherer Tage, füllt nur die Felder) **Frühere Ergebnisse antippen = Felder füllen.** Regel bisher: Eingabefelder in `SetInput` (ExerciseDetail.kt) sind leer und werden nach jedem
    Satz geleert (bewusste Entscheidung des Nutzers). Neu, nur auf ausdrücklichen Tipp: im Training einen Satz aus „heute“ oder aus dem Verlauf
    (`HistoryDayCard`) antippen → Gewicht + Wdh. landen in den Feldern (nicht sofort speichern). Achtung: heute öffnet Antippen eines Satzes den
    `EditSetDialog` → Offen: anderes Auslöser-Element (kleiner ↻-Knopf je Zeile oder „Wie letzter Satz“-Chip über den Feldern).
31. **Einseitige Übungen im Training.** Einseitige Katalog-Übungen erkennt man am Namen: „…, einarmig)“ / „…, einbeinig)“ bzw. „Einarmiges …“
    (Catalog.kt). Neu: Hilfsfunktion `isUnilateral(name)` (Android + core.js); bei Zeitübungen läuft die Stoppuhr in `SetInput` zweimal
    („Arm 1“ → „Arm 2“, Summe oder je Seite?), unter den Feldern Hinweis „Wdh. pro Arm eintragen“ (gehört zu 75).
    Offen: ein Satz pro Seite oder ein Satz für beide (bisher wird einfach eingetragen, was man tippt).
32. ✅ (04.12.2026, WorkoutDuration.kt; Ø der letzten 3 Trainings (5 min – 4 h), sonst Schätzung mit Pausen pro Übung, auf 5 min gerundet; Liste, Schnellstart, Karte im Überblick) **Geschätzte Workout-Dauer** („~ 55 min“) in der Workout-Liste (`WorkoutScreens.kt`, Karte je Workout; Web `workout.js`) und im Workout-Kopf.
    Rechnung: Summe Ziel-Sätze (Ziel 0 → Ø-Sätze dieser Übung aus den letzten Trainings, sonst 3) × (Ø-Satzdauer + Pause aus 28 bzw. `restSeconds`).
    Besser: Ø-Dauer der letzten 3 abgeschlossenen `TrainingSession` dieses Workouts (`end − start`), Schätzung nur ohne Verlauf.
33. ✅ (03.12.2026, mit 78: Standard an, nur beim Erreichen des Ziels – Aufwärm- und Extra-Sätze nie, Ziel 0 nie; nächste offene Übung ringsum, `AutoNext.kt`) **Schalter „Automatisch zur nächsten Übung“** (Einstellungen → Training, `SettingsScreen.kt` + Web `screens/settings.js`, JSON `settings.autoNext`):
    Ist das Satzziel (`Workout.targets`) einer Übung erreicht, springt der Pager zur nächsten offenen Übung. Supersätze machen das schon
    (`supersetNext`, Supersets.kt). Am besten zusammen mit 78 (Countdown mit „Abbrechen“). Ziel 0 = nie automatisch.

#### Auswertung
34. ✅ (03.12.2026; zusätzlich Abstände < 15 s ignoriert (nachgetragen); Summary-Kachel ab 3 Pausen, Rückblick-Zeile ab 10 mit eingestellter Pause, ohne Δ) **Tatsächliche Ø-Pause zwischen Sätzen.** Aus `GymSet.time` (Zeitpunkt des Eintragens): Abstand aufeinanderfolgender Sätze **derselben Übung**
    in einem Training; ignorieren: Abstände > 10 min, Übungswechsel, Supersatz-Gruppen (`supersetGroups`). Anzeige: Kennzahl „Ø Pause 1:45“
    im Summary (`SummaryScreen.kt`, `StatBox`) und im Rückblick (Review.kt). Funktion in Stats.kt (`sessionStats` erweitern) + stats.js.
35. ✅ (umgesetzt 03.12.2026: Abschnitt „🌱 Hier steckt noch Potenzial“ vor „Über dich“, `challengingExercises`; ohne Schema zählt die Schätzung von damals (`estimatedRepGoal`), Bereich = Untergrenze, ab 3 Trainingstagen der Übung → meist nur im Monat, antippen = Übung im Reiter Fortschritt) **„Anspruchsvollste Übungen“** im Rückblick (Review.kt / review.js): Übungen, bei denen die Wdh. der Arbeitssätze (`top()`) am häufigsten unter
    dem Ziel lagen. Ziel = Wdh.-Ziel aus 29, ohne 29 = `repsGoal` zum Zeitpunkt des Satzes. Max. 3, nur ab 3 Trainings der Übung im Zeitraum.
    Positiv formulieren („Hier steckt noch Potenzial“), nie als Kritik (Grundsatz oben).
36. **„Top-Übungen nach Fortschritt“** im Rückblick + Jahresrückblick (Wrapped.kt / wrapped.js): bestes Arbeitsgewicht (bzw. geschätztes 1RM über
    `oneRepMax`) am Ende vs. Anfang des Zeitraums in %, Top 3; Cardio/Zeit über Minuten/Sekunden. Ähnlich zu „größter Sprung“ in `yearReview`.
37. ✅ (04.12.2026, Review.kt; Zeile im Rückblick ab 3 Trainingstagen, neutral mit Wert davor; Balken unter „Über dich“, 90 Tage) **Ø Ruhetage zwischen Trainings** (Rückblick, z. B. „Ø 1,8 Tage Pause zwischen Trainings“) + **Trainings-Zeitfenster als Diagramm**
    (Balken morgens/mittags/nachmittags/abends/spätabends; die Text-Zeile dazu gibt es schon in `identityLines`, Review.kt).
38. **Muskelverteilung pro Übung in %** (Balken/Torte im Übungs-Info-Reiter, `MuscleSideCard` in ExerciseDetail.kt) aus den Wiki-Stufen
    (`musclesOf(name)`: primary 1 / secondary 0,5 bzw. `regions`). Offen: lohnt sich das neben der Figur? Eher niedrige Priorität.

#### Plan & Erinnerung
39. **Zyklischer Trainingsplan** als Alternative zu festen Wochentagen (`Workout.days`, Plan.kt): „N Tage Training, M Tage Pause“ ab Starttag,
    Workouts der Reihe nach (A → B → C). Daten z. B. `settings.cyclePlan` = { start, on, off } (nicht verwechseln mit `cycle` = Trainingsblock/Deload,
    Cycle.kt). `planPick` und `Reminder` (Plan.kt) müssen beide Modi kennen. Offen: global oder pro Workout; was passiert bei verpasstem Tag (verschieben?).
40. ✅ (04.12.2026, MeasureReminder.kt; Einstellungen → Training → „Erinnerungen“ (Seite umbenannt), Schalter + 1–12 Wochen, gleiche Uhrzeit wie die Trainings-Erinnerung, höchstens 1× je Zeitraum, nicht im Pause-Modus) **Erinnerung „Körpermaße aktualisieren“** (nur Android): alle N Wochen (Standard 4) nach der letzten Messung in `store.measures`
    eine Benachrichtigung über den bestehenden `Reminder`-Mechanismus (Plan.kt, AlarmManager, SharedPreferences gerätegebunden).
    Schalter in den Einstellungen (Training → Erinnerung bzw. bei den Maßen). Nur wenn schon mindestens eine Messung existiert.
41. ✅ (04.12.2026; Einstellungen → Darstellung → „Startseite anpassen“ + Knopf unten auf der Startseite, Griff + Schalter je Karte, auch das Wochenziel ausblendbar, alles aus = Hinweis-Karte, Karten mit Bedingung mit grauem Grund, `settings.homeHidden`; Einstellungs-Übersicht passt weiter auf einen Bildschirm, „Fortschritt zurücksetzen“ dafür in die Daten-Gruppe) **Startseiten-Karten anordnen/ausblenden.** Startseite = `DashboardTab.kt` (Reihenfolge siehe CLAUDE.md), Web `home.js`. Neu: Bildschirm
    „Startseite anpassen“ (⋮-Menü oder Knopf unten auf der Startseite) mit Liste aller Karten, Ziehgriff (Drag wie Sortiermodus in WorkoutScreens.kt
    bzw. `enableDrag` im Web) und Schalter je Karte. Daten: `settings.homeCards` = [IDs in Reihenfolge], `settings.homeHidden` = [IDs].
    Technische Grundlage: 70. Wochenziel-Karte nicht ausblendbar? → Offen.

#### Körper
42. ✅ (04.12.2026; 1a: Arm/Oberschenkel ohne Seite bleiben, links/rechts zusätzlich; 2a: Standard-6 + schon gemessene als Chips (umbrechend), Rest über „＋ Weitere“ nach Rumpf/Arme/Beine; zusätzlich Unterarm/Wade ohne Seite) **Weitere Maße** in `MeasureType` (Measures.kt, je mit Plausibilitätsbereich; Web `MEASURE_TYPES` in store.js): Nacken, Schultern, Unterarm,
    Wade, Handgelenk. **Links/rechts:** eigene Typen (`ARM_L`/`ARM_R` …) statt Feld – einfacher, alte `ARM`-Werte bleiben gültig.
    Offen: bisheriges `ARM`/`THIGH` behalten oder per Migration als „rechts“ deuten. Chips in `MeasuresCard` werden dann viele → gruppieren
    (Rumpf / Arme / Beine) oder nur benutzte + „Weitere…“.

#### Wissen / Ernährung
43. ✅ (04.12.2026, Knowledge.kt; 18 Artikel in 4 Gruppen, Reiter „Wissen“, „📚 Mehr dazu“ an RIR/Supersatz/Trainingsblock/Drop-Satz/Grundübung, Bot mit „Artikel öffnen“; **Texte vor Veröffentlichung fachlich gegenlesen lassen**) **Wissensartikel.** Neuer 4. Wiki-Reiter „Wissen“ (`WikiScreen` in Wiki.kt hat `tab` 0 Übungen / 1 Muskeln / 2 Supplements; Web `nav.wikiTab`)
    mit Artikeln aus neuer Datei `assets/knowledge.json` (Aufbau wie supplements.json: id, title/summary/text als [de, en], keys für Suche + Bot;
    gen-data erzeugt `web/js/knowledge-data.js`, Datei in `sw.js` eintragen). Themen: Stagnation, Muskelkater, Pausen zwischen Sätzen, Split-Training,
    Drop-Satz, negative Wdh., Training bei Krankheit, Atmung, Grund- vs. Isolationsübung, Warum Dehnen, Körpermaße richtig messen.
    Texte **selbst schreiben**; Bot findet sie über `keys` (wie `findSupplement` → `supplementAnswer`).
44. ✅ (04.12.2026, Safety.kt; 34 Übungen, Kasten im Wiki/Info, Zeile im Training bis 3 Arbeitssätze, Bot; **Texte vor Veröffentlichung fachlich gegenlesen lassen**) **Sicherheitshinweise pro Übung**: optionales Feld `warning` [de, en] je Grundübung in `assets/wiki/*.json` (gen-data prüft Feld), Anzeige als
    eigener Block „⚠ Achtung“ im Wiki-Blatt (`WikiSheet`) und Übungs-Info, getrennt von `tips`. Zuerst für Übungen mit Wirbelsäulenbelastung
    (Kniebeuge, Kreuzheben, Good Morning, Rudern vorgebeugt …). Inhalte fachlich gegenlesen lassen.
45. **Katalog-Filter „Zuhause / Studio / Draußen“ und „ohne Geräte“** in `FilterBar` (Filter.kt, Web filter.js). Ableitung aus `Equipment`
    (Model.kt): KOERPER/BAND/KURZHANTEL/KETTLEBELL = Zuhause möglich, alle = Studio, KOERPER + Lauf/Rad-Cardio = Draußen, KOERPER = ohne Geräte.
    Offen: als zusätzliche Chip-Reihe oder als Voreinstellung „Ich trainiere zuhause“ für Katalog + Workout-Assistent.
46. **Tags für Mahlzeit-Vorlagen** (`Meal`, Nutrition.kt / nutrition.js): feste Liste (proteinreich, schnell, vegetarisch, vegan, kalorienarm),
    JSON `tags` nur wenn nicht leer; Auswahl als Chips im `MealEditorScreen`, Filter-Chips im `FoodPickerScreen` bei Suche.
    „Proteinreich“ könnte automatisch aus `mealTotals` kommen (≥ 20 g Eiweiß bzw. ≥ 10 g/100 kcal) → Offen.

#### Teilen
47. ⏸ (04.12.2026 auf Wunsch ans Ende des Backlogs gestellt) **Trainingsbericht als Bild teilen**: Knopf „Teilen“ im Summary (`SummaryScreen.kt`). Android: Bild per `android.graphics.Canvas` auf ein
    Bitmap zeichnen (1080 × 1920, Story-Format): Workout-Name, Datum, Dauer, Sätze, Volumen (`fmtVol`), kcal, wichtigster Erfolg (`achievements`),
    App-Icon; als PNG in `cacheDir/share/` speichern, über `FileProvider` (71) + `Intent.ACTION_SEND` teilen. Web: `<canvas>` → `toBlob` →
    `navigator.share({ files })`, sonst Download. Keine Bibliothek, kein Netz.

#### 3D-Körperfigur (⏸ zurückgestellt 05.12.2026)
**Test 05.12.2026:** Modell per Blender-Skript (Blender 5.2 ist installiert, läuft headless mit eigenem Python) aus Ellipsoiden +
Voxel-Remesh, Muskeln als Wölbung der Oberfläche mit Region-ID je Punkt – technisch klappt das (alle Regionen aus `REGION_NAMES`,
Heatmap-Färbung je Region), optisch aber nicht gut genug (Schaufensterpuppe bzw. Beulen). Ein von einem anderen KI-Modell
geschriebenes Blender-Skript war noch schlechter (lose Ellipsoide). Fazit: per Skript kein schönes Modell; nur mit handmodelliertem
oder per Text-zu-3D-Generator erzeugtem Modell sinnvoll. Vom Nutzer zurückgestellt.

FitnessOnline nutzt `man.glb`/`woman.glb` (`assets/models/`; Muskeln als einzelne Meshes `id_XX L/R …`, 3 Detailstufen, Heatmap über
Textur-Masken `assets/textures/man/Level_mask_*`) mit Google Filament – Modelle **nicht übernehmbar** (Urheberrecht, keine Lizenz),
Filament/three.js wären große Dependencies. Unsere Figur: `BodyFigure`/`BODY_SHAPES` (BodyMap.kt), Web `bodymap.js`. Optionen:
48. **A) 2D-Figur ausbauen** (klein, empfohlen): Seitenansicht (neue Pfade in `BODY_SHAPES`) und/oder animierter Wechsel vorne ↔ hinten
    (horizontales Stauchen auf 0 und zurück = „Umdrehen“, `animateFloatAsState` bzw. CSS-Transform).
49. **B) „Falsches 3D“** (mittel): Figur aus 8–12 Winkeln, Wischen = Drehteller; je Winkel eigene Silhouette + Muskelpfade (sehr viel Zeichenarbeit).
50. **C) Echtes 3D ohne Bibliothek** (groß): eigenes Meerschweinchen-Modell (Blender, ein Mesh je Muskel-Region mit den IDs aus `REGION_NAMES`),
    Export als glb, selbst gerendert mit OpenGL ES 2/3 (`GLSurfaceView`, Android) bzw. WebGL (Web): glb-Leser, einfacher Shader mit Farbe je Region,
    Drehen/Zoomen per Geste, Antippen per Farb-Picking → `MuscleSheet`. Getrennt für beide Plattformen.
51. **D) Freies Modell + Engine** (mittel): frei lizenziertes Anatomie-Modell (z. B. Z-Anatomy, CC-BY-SA, Namensnennung + Weitergabe unter gleicher
    Lizenz!) – Mensch statt Meerschweinchen, braucht Engine (Ausnahme von „keine Dependencies“, mit dem Nutzer klären).

#### Muskel-Daten
52. ✅ (04.12.2026; auf Wunsch des Nutzers haben deren Werte Vorrang, umgerechnet in unsere Stufen statt Prozente: ≥ 60 % Hauptmuskel, 20–59 % Hilfsmuskel 0,6, 5–19 % leicht 0,3, < 5 % entfällt; je Region der höchste Wert ihrer Muskelköpfe; 148 Einträge (Grundübungen + Varianten) geändert, 44 Grundübungen ohne Gegenstück (v. a. Bauch-, Cardio- und Spezialübungen) unverändert; offensichtlich falscher Datensatz „Fliegende Schrägbank“ ersetzt; Muskel-Text im Wiki aus Haupt- + Hilfsmuskeln neu; Skript nur im Scratchpad) **Abgleich unserer Muskel-Zuordnung mit FitnessOnline**. Deren DB (Pfad siehe Quelle oben), Tabelle `exercises`
    (787 Übungen, `title` deutsch): `analytics_muscles_values` = JSON [{muscle_id, percentage}] (Einzelmuskel, % relativ zum Hauptmuskel = 100),
    `analytics_pie_chart_values` = Gruppen-Verteilung in %. Muskel-IDs → Namen über `muscle_<id>` in `values-de/strings.xml`
    (z. B. 58 Großer Gesäßmuskel, 66–69 Quadrizeps-Köpfe, 71–73 Beinbeuger, 78 Großer Anzieher).
    Vorgehen: Node-Skript im Scratchpad (nicht ins Repo): ID → unsere Muskel-IDs (`MUSCLES` in BodyMap.kt) von Hand zuordnen, Übungen per Name
    grob unseren Grundübungen zuordnen, dann melden: Muskel dort ≥ 30 %, bei uns weder primary/secondary noch Region. Ergebnisliste mit eigenem
    Fachwissen prüfen und `assets/wiki/*.json` ergänzen (wie Muskel-Review in 1.27), danach `node web/tools/gen-data.mjs`.
    **Nichts aus deren DB übernehmen** (EU-Datenbankherstellerrecht); deren Gewichtung ist eigen (Kniebeuge: Gesäß 100 %, Quadrizeps ~45 %).

#### Weitere Ideen aus der Handbuch-DB
53. ✅ (04.12.2026, mit Paket Dehnen & Mobilität aus 54: `MuscleGroup.DEHNEN` „Dehnen & Mobilität“, 41 Dehn-/Aufwärmübungen in 24 Grundübungen, `isStretch(name)` → immer Zeitübung (statt Einträgen in `TIMED_CATALOG`), neue `Motion.STRETCH`/`SIT_REACH`, Wiki `dehnen.json`. Entscheidung des Nutzers: zählt **nicht** fürs Wochenziel/Serie → `goalSessions()` (Stats.kt / stats.js) = Trainings ohne reine Dehn-Einheiten für Wochenziel-Karte, Serie, Erfolge, Abzeichen, Level-Wochen, Ziel „Regelmäßig“, Meilensteine, Sprüche, „Über dich“, Jahresrückblick; außerdem keine Rekorde/Vergleiche, keine Heatmap, nicht im Workout-Assistenten/Muskel-Übungslisten, kein 💡-Vorschlag; kcal mit `STRETCH_MET` 2,3; Health Connect als STRETCHING) **Kategorie „Dehnen / Mobilität“** (dort 46 Dehnübungen): neue `MuscleGroup.DEHNEN` (Model.kt; + `MUSCLE_GROUPS` in core.js + `defaultMotion()`
    in Pictograms.kt), ca. 15–25 eigene Dehnübungen als Zeitübungen (`TIMED_CATALOG`), je Eintrag in `CATALOG` + `MOTION_OF` (+ ggf. neue `Motion`),
    Wiki-Einträge in neuer `assets/wiki/dehnen.json`. Zählen nicht ins Volumen (Zeit). Offen: zählen Dehn-Einheiten fürs Wochenziel/Serie?
54. ✅ (04.12.2026 fertig, Entscheidung des Nutzers: **alle** Übungen aus deren DB abdecken, nur vorhandene Geräte (TRX = Schlingentrainer, Medizin-/Gymnastikball = Körpergewicht, Landmine/Hantelscheibe = Langhantel), Fast-Duplikate zusammenfassen, eigene Namen „Grundübung (Gerät, Zusatz)“, Muskeln neuer Grundübungen nach Regel 60/20/5 aus deren Daten, Varianten erben die Grundübung; Dehnen + Aufwärmen als neue Kategorie „Dehnen & Mobilität“ (= 53), zählt nicht fürs Wochenziel. Pakete nach deren Kategorie: ✅ Brust (20 neu, u. a. Svend Press), ✅ Rücken (22 neu, nur Varianten), ✅ Schultern (16 neu, davon 6 Grundübungen: Landmine Press, Hammer Curl mit Schulterdrücken, Front- und Seitheben, Außen-/Innenrotation, Lee-Haney-Rudern), ✅ Arme (14 neu, davon 2 Grundübungen: Zottman Curls, Handtrainer drücken), ✅ Beine/Gesäß (38 neu, davon 7 Grundübungen: Jefferson, Overhead, Sissy, Belt und Pendulum Squat, Froschsprünge, Kniende Kniebeuge), ✅ Bauch (11 neu, davon 3 Grundübungen: Hollow Body Hold, Toes-to-Bar, L-Hang), ✅ Ganzkörper/Cardio (49 neu, davon 14 Grundübungen: Reverse Plank, Bear Plank, Krabbengang, Entengang, Seitliche Sprünge, Hammerschläge, Schlitten schieben, Halo, High Pull, Stoßen / Clean & Jerk, Push Jerk, Rotationswurf, Liegeergometer, Treppensteiger; Aufwärmübungen → Paket Dehnen), ✅ Dehnen & Mobilität (41 neu, 24 Grundübungen, siehe 53); Katalog jetzt 707 Übungen) **Katalog-Lücken prüfen**: welche Übungen mit TRX, Medizinball, Gymnastikball, Plyo-Box, Springseil, Gravitron fehlen uns (Liste der Titel:
    `SELECT title FROM exercises` in deren DB, Namen sind frei). Neue Geräte ggf. als `Equipment`-Wert (+ core.js). Jede neue Übung nach den Regeln
    in CLAUDE.md („Neue Katalog-Übung“: CATALOG + MOTION_OF + Wiki + ggf. CARDIO_MET/TIMED_CATALOG, Bild-Prompt in docs/bild-prompts.md).
55. ✅ (schon vorhanden, festgestellt 04.12.2026: alle `how` sind Listen, Anzeige nummeriert in Wiki.kt und wiki.js) **Ausführung als nummerierte Schritte**: Wiki-Feld `how` darf zusätzlich eine Liste von [de, en]-Paaren sein (gen-data + `Wiki.kt`/wiki.js
    akzeptieren beides), Anzeige als 1., 2., 3. … im `WikiSheet` und Übungs-Info. Bestehende Texte schrittweise umstellen (Sätze → Schritte).
56. ✅ (04.12.2026: 14 neue Einträge → 32: Casein, Weight-Gainer, HMB, Arginin (aus Citrullin herausgelöst), Taurin, Nitrat/Rote Bete, Natron, Melatonin, Multivitamin, Vitamin C, Glucosamin & Chondroitin, MSM, Testo-Booster und Fatburner als Warn-Einträge (Evidenz 0, Fatburner-Stichwörter von L-Carnitin hierher); EAA bleibt im Eintrag „BCAA / EAA“; Stichwörter auch FR/IT/ES/TR; Texte nicht fachlich geprüft) **Supplement-Wiki erweitern** (`assets/supplements.json`, bisher 18; Aufbau siehe CLAUDE.md `SupplementWiki.kt`): Kollagen, Glucosamin/Chondroitin,
    Casein, Melatonin, Omega-3, Citrullin, MSM, Elektrolyte … – Texte selbst schreiben, `evidence` 0–3 ehrlich setzen, `keys` für Bot/Suche.
    Anabolika/Peptide (dort Rubrik „Apotheke“) bewusst **nicht**. Inhalte gegenlesen lassen.
57. ✅ (04.12.2026, mit 82 in RestAlert.kt; Android-Tonauswahl `ACTION_RINGTONE_PICKER`, Typ Benachrichtigung) **Timer-Ton wählbar** (nur Android): Auswahl über `RingtoneManager.ACTION_RINGTONE_PICKER` (Typ Benachrichtigung, ohne Bibliothek), URI in
    SharedPreferences (gerätegebunden); Ton spielt beim Pausen-Ende (`RestTimer.kt` „Pause vorbei“ + In-App-Ablauf `RestTimerEffect`).
    Ab Android 8 bestimmt der Benachrichtigungskanal den Ton → eigener Kanal je Ton oder Ton per `Ringtone.play()` selbst abspielen. Zusammen mit 82.

#### Übungsbilder & Videos
(FitnessOnline: 1.148 kleine 3D-Vorschaubilder mit rot markierten Muskeln in `assets/icons/`, große Fotos/Videos nur als Links auf ihren Server –
nichts davon übernehmbar oder verlinkbar.)
58. **Hervorgehobene Muskeln im Übungsbild:** Variante a) im Stil-Block von `docs/bild-prompts.md` „trainierte Muskeln leicht rötlich hervorgehoben“
    ergänzen (gilt für neu erzeugte Bilder); Variante b) kleine `MuscleMap`-Figur (aus `musclesOf`) als Ecke über `ExerciseImage`
    (ExerciseImages.kt; Web gleich). Offen: a, b oder beides.
59. **Mini-Animation aus zwei Bildern:** je Übung Start- und Endposition (KI-Bilder), Dateien `<bild-schlüssel>.jpg` + `<bild-schlüssel>-2.jpg`
    (`exerciseImageKey`), im Wiki/Übungsdetail alle ~1,5 s überblenden (`Crossfade` / CSS-Animation), nur wenn `-2` existiert.
    Import-Skripte (`tools/add-exercise-image.ps1`, `import-exercise-images.ps1`) und gen-data für das zweite Bild erweitern.
60. **Knopf „Video ansehen“** im Wiki-Blatt (`WikiSheet`) und Übungs-Info: öffnet `https://www.youtube.com/results?search_query=<Name + "Ausführung">`
    (Name übersetzt über `exName`, Zusatzwort je Sprache per `tr`) per `Intent(ACTION_VIEW)` – braucht keine Berechtigung, App sendet selbst nichts;
    Web: normaler Link `target=_blank rel=noopener`. Datenschutztext (HealthPrivacyActivity / docs/play-store.md) um einen Satz ergänzen.

#### Weitere Ideen
61. **Ergebnis-Foto zum Teilen („Selfie-Bericht“)**: Erweiterung von 47 – Hintergrund = eigenes Foto (Android `PickVisualMedia` = System-Picker
    ohne Berechtigung, oder Kamera per `ACTION_IMAGE_CAPTURE` in eine FileProvider-URI), Kennzahlen als Overlay, Verschieben/Zoomen, Format 3:4 / 9:16.
    Setzt 47 + 71 voraus.
62. ✅ (04.12.2026, RestTimer.kt; nur wenn die App im Hintergrund ist, „Training läuft · Workout“ + Dauer + „Übung 3/6 · Name“, in der Pause Countdown in derselben Benachrichtigung, antippen öffnet das Training auch minimiert; dabei gefunden: Android friert Apps im Hintergrund ein, „Pause vorbei“ kam deshalb nie → Pausen-Ende jetzt per exaktem Wecker `RestDoneReceiver`; Maß-Erinnerung hatte dieselbe Benachrichtigungs-ID wie die Pause → ID 3) **Dauerhafte Benachrichtigung während des Trainings** (nur Android): solange ein Training läuft (`GymApp.trainingWorkoutId` != null), laufende
    Benachrichtigung „Training läuft · 34:12 · Übung 3/6“ (Chronometer wie in `RestTimer.kt`, `setOngoing(true)`, Kanal „Training“), antippen →
    MainActivity öffnet das Training (`trainingOpen = true`); während der Pause zeigt die bestehende Pausen-Benachrichtigung den Countdown
    (zusammenlegen statt zwei Benachrichtigungen). Foreground-Service nicht nötig, solange nur angezeigt wird.
63. ✅ (04.12.2026, Skip.kt; für „Heute dran“ und „Weiter mit“, nur heute; keine Erinnerung, kein „verpasst“; Undo + Zeile „Heute übersprungen · rückgängig“) **„Training überspringen“ im Plan:** `planPick` (Plan.kt) schlägt „Heute dran“/„Als Nächstes“/„Weiter mit“ vor. Neu: auf der Schnellstart-Karte
    „Überspringen“ → nächstes Workout der Reihe wird vorgeschlagen; gemerkt als `settings.skipped` = { workoutId, day } (gilt nur für diesen Tag).
    Offen: nur für „Weiter mit“ (Reihenfolge) oder auch für feste Wochentage.
64. ✅ (03.12.2026; Einstellungs-Zeilen etwas enger, damit die Übersicht weiter auf einen Bildschirm passt) **Schalter für Sprüche**: Einstellungen → Darstellung „Meerschweinchen-Sprüche“ an/aus (JSON `settings.quotes = false` nur wenn aus);
    aus = `QuoteBubble` (Quotes.kt) im Summary nicht zeigen. Web gleich (quotes.js / summary).
65. **Textgröße in der App** (Einstellungen → Darstellung, Chips 90 / 100 / 115 / 130 %, JSON `settings.textScale`): Android in `MainActivity`
    `CompositionLocalProvider(LocalDensity provides Density(density, fontScale = system × Faktor))`; Web `--text-scale` am `:root`.
    Layouts mit festen Höhen (Kacheln, `CircleStat`) prüfen.
66. **Körpermaße mit Foto** (nur Android oder beide?): Foto je Mess-Eintrag (`PickVisualMedia`), gespeichert als JPEG in `filesDir/photos/<time>.jpg`,
    **nicht im JSON** (Export bleibt klein). Offen: Backup der Fotos (Auto-Backup-Ordner mitkopieren?), Web (IndexedDB?), Vorher/Nachher-Ansicht.
    Kleinere Variante der gestrichenen Fortschrittsfotos (Phase 5, Punkt 20) – mit dem Nutzer klären, ob jetzt gewollt.

#### Technik / Programmierweise (alles ohne zusätzliche Dependencies)
67. ✅ (03.12.2026, Debug.kt / screens/debug.js; gefunden damit: Rückblick-Karte zeigte „Über dich“ und „Dein Jahr“ nicht, wenn im Zeitraum kein Training war – am 1.1. nach Feiertagspause also kein Jahresrückblick, behoben) **Debug-Menü** (nur Debug-Build; `buildFeatures { buildConfig = true }` in app/build.gradle.kts, Eintrag im ⋮-Menü nur bei `BuildConfig.DEBUG`;
    Web: nur mit `?debug` in der URL). Inhalte:
    - **Uhr verstellen:** zentrale Funktion `now()` (z. B. in Format.kt: `var clockOffset = 0L; fun now() = System.currentTimeMillis() + clockOffset`)
      und alle `System.currentTimeMillis()`/`Calendar.getInstance()`-Aufrufe darauf umstellen (viele Funktionen haben schon `now`-Parameter,
      z. B. `review(…, now)`); Web gleich (`Date.now()` → `now()` in core.js). Danach im Menü Datum/Uhrzeit wählen.
    - **Testdaten erzeugen:** z. B. 6 Monate mit 3 Trainings/Woche aus den Workouts, steigende Gewichte, Körpergewicht, Ernährung – vorher Backup
      wie bei `resetProgress` (`gym_data_before_reset.json`) bzw. eigene Kopie.
    - Erinnerung und Pausen-Benachrichtigung sofort auslösen, `Hints` zurücksetzen, Cache (`store.memo`) leeren, aktuelle `revision` anzeigen.
68. **Feature-Schalter** für halbfertige Funktionen: `object Features { var name = false }` (Android) / `features` in core.js; im Debug-Menü (67)
    umschaltbar, im Release fest aus. Nur einführen, wenn eine Funktion wirklich über mehrere Releases entsteht.
69. **„Actions“ pro Bildschirm (MVI)**: großer Bildschirm bekommt `sealed interface XAction` + eine Funktion `onAction(a: XAction)`, die den Zustand
    ändert (wie ein Redux-Reducer in JS); UI ruft nur noch `onAction(...)` statt vieler Lambdas. Nur bei ohnehin anstehendem Umbau
    (Kandidat: `TrainingScreen.kt`), kein Selbstzweck.
70. ✅ (04.12.2026, HomeCards.kt / homecards.js; 10 Bausteine wie bisher, Reihenfolge in `settings.homeCards` (JSON, nur wenn abweichend), noch ohne Oberfläche – die kommt mit 41) **Startseite als Liste von Karten-Bausteinen**: in `DashboardTab.kt` je Karte ein Eintrag `HomeCard(id, title) { content }` in einer Liste,
    gerendert in der Reihenfolge aus `settings.homeCards` (fehlende IDs hinten anhängen, unbekannte ignorieren); Web `home.js` gleich.
    Grundlage für 41 und 86.
71. ⏸ (04.12.2026 mit 47 ans Ende gestellt) **`FileProvider` zum Teilen von Bildern**: `androidx.core.content.FileProvider` ist schon im Template (`androidx.core`); Eintrag `<provider>` im
    Manifest (authority `${applicationId}.files`) + `res/xml/file_paths.xml` (`<cache-path name="share" path="share/"/>`). Voraussetzung für 47/61/66.
72. **App-Sprache aus den Android-Einstellungen** (Android 13+): `res/xml/locales_config.xml` mit de, en, fr, it, es, tr + `android:localeConfig`
    im Manifest; beim Start `LocaleManager.applicationLocales` lesen → `appLanguage` setzen; bei Wahl in der App zurückschreiben.
    Achtung: unsere Sprache läuft über `tr()`/`appLanguage` (I18n.kt), nicht über Android-Ressourcen. Geringe Priorität.

#### Gewichte & Eingabe
73. **Startgewicht-Empfehlung für neue Übungen** (noch kein Verlauf): Tabelle Faustwerte je Grundübung als Faktor × Körpergewicht (`weightAt`) je
    Erfahrungslevel (74), z. B. Bankdrücken 0,4 / 0,6 / 0,8 / 1,0 / 1,2, Kniebeuge 0,5 …, Frauen × ~0,6–0,7 (Geschlecht aus `Profile`); Kurzhantel-Werte
    je Hand. Gerundet mit `roundPlate`. Anzeige wie der 💡-Vorschlag (`progressionSuggestion`, Progression.kt) mit Zusatz „Schätzung – lieber leichter
    starten“. Nur für Übungen in der Tabelle; Faustwerte selbst recherchieren (nicht aus FitnessOnline, die rechnen ohnehin serverseitig).
74. **Erfahrungslevel im Profil** (`Profile` in Stats.kt + `ProfileSettings`, Web core.js/settings.js): Ohne Erfahrung / Anfänger (< 1 Jahr) /
    Fortgeschritten (> 1 Jahr regelmäßig) / Experte (> 2 Jahre) / Profi (> 3 Jahre), JSON `profile.level` = 0–4 nur wenn gesetzt.
    Nutzer: 73 und Workout-Assistent (`WorkoutWizard.pick`: Anfänger weniger Übungen/Sätze).
75. ✅ (04.12.2026, InputHint.kt; Zeile auf Wunsch **über** den Feldern, nur bis 3 Arbeitssätze, Kurzhantel = eine Hantel, Langhantel mit „meist 20 kg“, Bot-Antwort) **Eingabe-Hinweis pro Gerät** unter den Feldern in `SetInput` (ExerciseDetail.kt; Web exercise.js), kleine graue Zeile aus `equipmentOf(name)`:
    KURZHANTEL „Gewicht einer Hantel“, LANGHANTEL „inkl. Stange“, MASCHINE „wie auf dem Gerät angezeigt“, KABEL „Gewicht am Stapel“,
    KOERPER „nur Zusatzgewicht (0 = ohne)“, einseitig (31) „Wdh. pro Arm/Bein“. Nur so lange zeigen, bis die Übung 3 Sätze hat (wie `Hints`)?
    → Offen. Beinpresse/Hackenschmidt: „nur Scheiben, Schlitten nicht mitzählen“ als Sonderfall je Grundübung.
76. ✅ (umgesetzt 03.12.2026: eigenes Feld `Workout.load`, 40–100 % in 5er-Schritten, Pyramide je Satz (Start 65/70/75 %), auch ohne Wdh.-Schema; 1RM = bestes Epley-1RM der letzten 90 Tage, sonst aller Zeiten; im Training antippbare Zeile „🎯 … ≈ … kg“ statt vorbelegtem Feld; 💡 nennt das Prozent-Gewicht; Deload wie bisher) **Satz-Vorgabe als % vom 1RM** („70 % 1RM“): Teil des Satzschemas (29) – statt Gewicht ein Prozentwert, umgerechnet über das geschätzte 1RM
    (`oneRepMax`, Model.kt; Tabelle `OneRmTable` in Effort.kt) und `roundPlate`; Anzeige im Training als Zielgewicht. Ohne 1RM keine Vorgabe.
77. **Dieselbe Übung mehrmals im Workout** – **großer Umbau**, nur notiert: Übungsname ist überall Schlüssel (`Workout.exercises`/`targets`/`links`,
    Pager-Keys, `sessionWorkout` entfernt Doppelte absichtlich, Sätze hängen nur am Namen). Bräuchte eine Einträge-ID je Workout-Position.

#### UX-Ideen (Favoriten: 78, 80, 84, 88)
78. ✅ (03.12.2026: 3 s, Supersätze immer mit Countdown; Abbruch durch „Abbrechen“, selbst blättern, Tippen ins Eingabefeld; Pause läuft weiter) **Automatischer Wechsel mit Countdown + „Abbrechen“**: statt sofortigem Sprung (Supersatz `supersetNext`, künftig auch 33) erscheint unten im
    Training eine Leiste mit kleinem Kreis-Countdown (3 s) „Weiter zur nächsten Übung“ / „Supersatz: weiter zur ersten Übung“ + „Abbrechen“;
    nach Ablauf `pager.animateScrollToPage`. Abbrechen = auf der Übung bleiben. Bei Eingabe-Fokus/Tippen automatisch abbrechen.
79. ✅ (03.12.2026: ohne Zahl, 4 dp über volle Breite, grün bei 100 %, nicht im freien Training) **Fortschrittsbalken oben im Training**: dünner `LinearProgressIndicator` unter der Titelzeile („1/6 · Workout“) mit `goalCompletion`
    (erledigte Ziel-Sätze / Summe Ziel-Sätze); bei Ziel-Summe 0 ausblenden. Web gleich.
80. ✅ (03.12.2026: hängt am Schalter „Automatisch zur nächsten Übung“; „Beenden“ beendet direkt; kein Merker nötig – nur der Satz, der das letzte Ziel erreicht, löst aus, Extra-Sätze nie) **„Das war die letzte Übung. Training beenden?“**: sobald nach einem Satz alle Ziel-Sätze aller Übungen erreicht sind, einmal pro Training
    Dialog „Alle Ziele geschafft 🎉 – Training beenden?“ mit „Beenden“ (→ normaler Beenden-Ablauf `finishTraining`) / „Weitermachen“.
    Nicht bei Ziel-Summe 0 und nicht im freien Training (`FREE_WORKOUT_ID`). Merker in `TrainingPrefs` (TrainingState.kt), damit er nicht wiederkommt.
81. ✅ (03.12.2026, mit 28: „Aus“ im Pausen-Kreis bzw. 0 im Pausen-Schritt = „Keine“) **„Keine Pause“**: im Pausen-Editor (Pausen-Kreis antippen) bzw. bei der Übungs-Pause (28) Option „Keine Pause“ = 0 → kein Countdown.
82. ✅ (04.12.2026, RestAlert.kt; Beides / Vibration / Ton / Lautlos, **Standard nur Vibration** (Wunsch des Nutzers), gerätegebunden (Prefs `rest_alert`, nicht im Export/Backup), gilt auch für 3-2-1; im Hintergrund kommt der Ton aus einem passenden Benachrichtigungskanal, weil Android eigene Wiedergabe im Hintergrund stummschaltet; Web: Schalter „Ton am Ende der Pause“, Standard an, weil das iPhone nicht vibrieren kann) **Einstellung „Bei Ablauf des Timers“** (nur Android sinnvoll): Ton / Vibration / beides / lautlos (`settings.restAlert` oder gerätegebunden?
    → Offen); in `RestTimer.kt` und `RestTimerEffect` beachten. Ton → 57. Web: nur Ton an/aus (Vibration gibt es auf iOS nicht).
83. **Kurze Feature-Einführung pro Bildschirm**: beim ersten Öffnen (Workout-Liste, Training, Ernährung) ein `ModalBottomSheet` mit 4–8 Seiten
    (HorizontalPager, je Emoji + Titel + 1 Satz, „Weiter“/„Fertig“); gemerkt in `Hints` (Hints.kt, neue Schlüssel `tour_workouts` …, gerätegebunden;
    Web `gym_hints`). Über ❔ in der Kopfzeile wieder aufrufbar. Texte über `tr()`.
84. ✅ (04.12.2026, Explain.kt / explain.js; Summary, Wochenziel-Karte, Rückblick, Rekord/Zuwachs/1RM im Fortschritt; Dialog mit OK, kein extra Symbol, einmaliger Hinweis im Summary, Verbrauch persönlich (Puls/Profil/Gewicht), Bot-Antwort) **Jede Kennzahl erklärbar**: einheitliche Regel „Kennzahl antippen = kurzer Dialog/Tooltip mit einem Satz Erklärung“ – betrifft `StatBox`
    (SummaryScreen), `WeekStat` (DashboardTab), `ExerciseProgress` (Rekord, Zuwachs), Rückblick-Zeilen, `CircleStat` im Training (schon belegt →
    dort nicht). Hilfs-Composable z. B. `Explained(text) { … }` in Components.kt + Web-Gegenstück in ui.js. Bestehende ⓘ bleiben.
85. **Leere Zustände prüfen**: Durchgang durch alle Listen/Karten (Android + Web), überall Titel + „erscheint, sobald …“ + Knopf zur passenden Aktion
    (z. B. Verlauf leer → „Training starten“, Maße leer → „Erstes Maß eintragen“). Ergebnis als Liste festhalten, dann anpassen.
86. ⏸ (zurückgestellt 04.12.2026 auf Wunsch – Plan stand: 📌 im Übungsdetail + Kachel-Menü, max. 3, Karte mit Kurve der letzten 3 Monate unter dem Schnellstart, in „Startseite anpassen“ mit „Lösen“ statt Schalter, JSON `pinned`) **Übung auf der Startseite anheften**: im Übungsdetail Menü „📌 Auf Startseite“ (Toggle) → JSON `pinnedCharts` = [Übungsnamen], max. 3; Startseite
    zeigt je Übung eine kleine Karte mit Fortschrittskurve (Daten wie `ExerciseProgress`, `LineChart`), antippen = Übungsdetail. Mit 70/41 als Karte
    einsortierbar. Übung löschen → aus Liste entfernen; Umbenennen über `migrateName`.
87. **Muskelauswertung**: in `MuscleHeatCard` (BodyMap.kt; Web `bodymap.js`/home.js) Umschalter „Figur / Liste“ (Liste = Muskeln mit Prozentbalken,
    sortiert) + Schalter „Muskelnamen anzeigen“ (Beschriftung an der Figur). Offen: ob die vorhandene aufklappbare „Sätze pro Muskelgruppe“ reicht.
88. ✅ (03.12.2026, Pause.kt / pause.js; entschieden: endet automatisch mit dem nächsten Satz/Training oder „Weiter trainieren“, kein Enddatum, keine Höchstdauer, Wochenziel-Karte zeigt „⏸ Pause · Deine Serie von N Wochen ist sicher“, eine Woche zählt als Pausen-Woche, wenn an einem Tag die Pause lief; < 10 min an = wird verworfen) **Pause-Modus (Urlaub/krank)**: Schalter in Einstellungen → Training (und im Wochenziel-Dialog): „Ich pausiere gerade“. Daten: JSON
    `pauses` = [{ from, to? }] (to fehlt = läuft noch), damit es rückwirkend gilt. Wirkung: keine Trainings-Erinnerung (`Reminder`, Plan.kt),
    Wochen in Pausen zählen in `streakFrom` (DashboardTab.kt / stats.js) wie Joker-Wochen (Serie bricht nicht, wächst aber nicht),
    Wochenziel-Quote in `identityLines` und Meilensteine ignorieren diese Wochen, kein „verpasst“-Ring im Kalender. Abzeichen/Wrapped prüfen.
    Startseite zeigt „⏸ Pause seit …“ mit „Weiter trainieren“. Wird ein Training gespeichert, endet die Pause automatisch.
89. ✅ (04.12.2026: Prüfung ergab, dass alle vier Sprachen schon durchgehend die du-Form nutzen; `node web/tools/i18n.mjs` meldet künftig Sie-Formen je Sprache als „Sie-Form?“) **Einheitliche Ansprache in den Übersetzungen**: in `app/src/main/assets/i18n/{fr,it,es,tr}.json` prüfen, ob durchgehend du-Form
    (fr tu, it tu, es tú, tr sen) – Stichprobe per grep nach vous/Lei/usted/siz-Formen; Regel in `docs/uebersetzen.md` festhalten und korrigieren.
**Bewusst nicht übernehmen:** Sperren/Bevormundung (12-h-Sperre zwischen Trainings, Überspringen-Limit, Abo-Sperren), viele Rückfrage-Dialoge
(bei uns Undo statt Nachfrage), Bewertungs-Nachfragen, Vergleich mit anderen Nutzern.

#### Berechnungen
(Bei FitnessOnline rechnet der Server kcal und Berichte – Formel nicht in der App; App liefert nur Summen, Ø-Pause, Erfüllung in % und Werte der Uhr.
Unsere lokale MET/Keytel-Berechnung ist transparenter.)
90. **Schritte während des Trainings** (nur Android): Erlaubnis `android.permission.health.READ_STEPS` (Manifest + Liste in `HealthSettings`),
    im Abgleich (HealthConnect.kt, Schritt nach dem Puls) `StepsRecord` im Zeitraum start–end je Training summieren → neues Feld
    `TrainingSession.steps` (JSON `steps` nur wenn > 0; Web liest/behält es). Anzeige als `StatBox` im Summary, v. a. bei Cardio/Zirkel.
91. ✅ (04.12.2026; `goalCredit` in RepScheme.kt / repscheme.js: erste Ziel-Sätze anteilig Wdh. ÷ Satz-Ziel, max. 1, Bereich = Untergrenze; Kopie des Schemas beim Beenden in `TrainingSession.reps`, alte Trainings ohne Kopie zählen nach Sätzen; Ringe Kalender/Summary + Fortschrittsbalken im Training, Satz-Zähler, Wochenziel und „Alle Ziele geschafft“ bleiben bei Sätzen; 35 nutzt die Kopie; keine zusätzliche Anzeige) **Erfüllung über Wiederholungen statt nur Sätze**: `goalCompletion` (Model.kt) bekommt eine Variante, die bei Übungen mit Wdh.-Ziel (29) erreichte
    vs. geforderte Wdh. der Arbeitssätze zählt (max. 100 % je Satz), sonst wie bisher Sätze. Betrifft Ringe (Kalender, Summary), Wochenziel nicht.
    Setzt 29 voraus.

#### Zusatz-Infos für den Nutzer
92. ✅ (03.12.2026; Leertext gekürzt, Bot: `measureWords` damit „Wie messe ich die Taille?“ nicht bei den Bauchübungen landet) **Mess-Anleitung pro Körpermaß**: je `MeasureType` (Measures.kt) ein Hinweistext [de, en], graue Zeile unter der Eingabe in `MeasuresCard`
    (Web measures.js), z. B. Taille „auf Höhe des Bauchnabels, morgens, entspannt ausgeatmet“, Brust „über die Brustwarzen, entspannt“,
    Arm „dickste Stelle, angespannt“, Hüfte „breiteste Stelle des Gesäßes“, Oberschenkel „dickste Stelle, stehend“, Körperfett „immer gleiche Methode
    und Tageszeit“. Texte selbst schreiben.
93. ✅ (04.12.2026, BodyIndex.kt; Gewichtskarte + Körpermaße, ab 3 Werten, neutral grau; ExerciseProgress unverändert) **„Δ zur letzten Messung“** zusätzlich zu „Δ seit Beginn“ in `MeasuresCard` (und prüfen: Gewichtskarte im Tab Körper, `ExerciseProgress`).
    Format wie vorhanden (grün/rot je nach Richtung des Ziels? → bei Maßen neutral grau, da Richtung unklar).
94. ✅ (04.12.2026, BodyIndex.kt; Zeile in der Gewichtskarte, ohne Größe Hinweis aufs Profil, FFMI nur mit Körperfett ≤ 30 Tage) **BMI + FFMI** im Tab Körper (BodyTab.kt; Web body): BMI = kg / m² (braucht `Profile.heightCm`); FFMI = (kg × (1 − KF%/100)) / m²
    + 6,1 × (1,8 − m) (normiert), nur wenn ein Körperfett-Wert (`MeasureType.BODYFAT`, ≤ 30 Tage alt) existiert. Anzeige als kleine Zeile mit ⓘ
    (Erklärung + grobe Einordnung, z. B. FFMI ~18–20 durchschnittlich trainiert); keine Bewertung/Kritik, kein Rot.
95. ✅ (04.12.2026, Compound.kt; Grenzfälle mit dem Nutzer abgestimmt, Bauchübungen = Isolation, Halte-/Sprung-/Cardio ohne Etikett; Tipp im Überblick, Assistent sortiert, Bot-Antwort je Übung; kein Filter-Chip, eigene Übungen ohne Etikett) **Grund- vs. Isolationsübung**: neues Feld `compound: true|false` je Grundübung in `assets/wiki/*.json` (gen-data prüft, Warnung wenn fehlt),
    Etikett im Übungs-Info-Reiter + Wiki-Blatt, Anteil im Workout-Überblick (`WorkoutOverview` / `workoutOverview`: „4 Grund-, 3 Isolationsübungen“).
    Passt zu Wissensartikel (43). Offen: Werte für alle ~181 Grundübungen setzen (eigenes Fachwissen).
96. ✅ (03.12.2026; Datei FoodRating.kt; zwei Punkte grün/gelb/grau, kein Rot, in allen Lebensmittel-Listen, Vorlagen im Mahlzeit-Picker (Summe der Zutaten), Live-Zeile mit Text + ⓘ im `FoodDialog`; Getränke ohne Sättigungspunkt, unter 5 kcal/100 g keine Punkte) **Sättigungs-/Eiweiß-Ampel bei Lebensmitteln** (Nutrition.kt / nutrition.js, `Food` hat kcal + Eiweiß pro 100 g): Kaloriendichte = kcal/100 g ÷ 100
    (grün < 1,5, gelb < 4, sonst neutral) und Eiweiß pro 100 kcal (grün ≥ 10 g, gelb ≥ 5 g). Anzeige als zwei kleine Punkte/Chips in `IngredientPage`
    (Liste) und `FoodDialog`, Erklärung per ⓘ. Getränke (kcal sehr niedrig) nicht falsch als „sättigend“ markieren → Offen (Kategorie `FoodCategory`
    Getränke ausnehmen). Optional auch für Vorlagen über `mealTotals`.
97. ✅ (03.12.2026; Rückblick: „an N Tagen“ unter „Einheiten“, nur wenn abweichend, ohne Δ; Jahresrückblick: Zeile „🗓️ Trainingstage“) **„Trainingstage“ getrennt von „Trainings“** im Rückblick (`review` in Review.kt) und Jahresrückblick (`yearReview`, Wrapped.kt): zusätzliche Zeile
    „Trainingstage“ = Anzahl verschiedener `dayKey()` aller `allSessions()` (freies Training + Workout am selben Tag = 1 Tag). Web review.js/wrapped.js.

#### Bezahlmodell
98. **Bezahlmodell (nur falls Play Store kostenpflichtig)** – Analyse des FitnessOnline-Abo-Modells, Übertragung auf uns (`Premium.kt`,
    drei Zustände, Play Billing als neue Dependency, Server-Frage, Web) und offene Fragen: siehe `docs/play-store.md`, Abschnitt 5.
99. ✅ (04.12.2026, Wunsch des Nutzers statt 45) **Ausführungen zusammenfassen**: beim Hinzufügen eine Zeile pro Grundübung („Brustpresse · 4 Ausführungen“), antippen = Blatt „Ausführung wählen“ (Maschine, Kabelzug, Multipresse …); Workout bearbeiten, Katalog, freies Training, Ziele; Suche nach einem Gerät zeigt die Ausführungen einzeln. ExerciseVariants.kt / variants.js.
123. **Studio-Geräte von Herstellern** (Wunsch des Nutzers 27.12.2026):
     - ✅ Stufe 1: Suche nach Gerätenamen („Technogym Low Row“ → Rudern sitzend (Maschine)), Technogym + Hammer Strength. machines.json, Machines.kt / machines.js.
     - ✅ Stufe 2 (28.12.2026): „Mein Studio“ – Hersteller in den Einstellungen wählen, Gerätename unter der Übung, Chip-Filter in Katalog, Workout bearbeiten, freiem Training und Übungstausch. Einzelne Geräte abwählen: offen.
     - Stufe 3 (offen, optional): Gerät am Satz merken, Rekorde/„Wie letztes Mal“ je Gerät. Weitere Hersteller (z. B. Matrix, gym80, Life Fitness) nach Bedarf.
