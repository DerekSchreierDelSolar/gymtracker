# Play-Store-Veröffentlichung (Notizen, Stand 22.11.2026)

Noch nicht umgesetzt. Fazit: **Die App dürfte veröffentlicht werden.** Sie erfasst keine Daten, zeigt keine Werbung und hat keine In-App-Käufe, ist richtlinienseitig also unkompliziert.
**Seit 02.12.2026 mit `INTERNET`-Berechtigung** (nur Open Food Facts: Suchbegriff/EAN an world/search.openfoodfacts.org,
keine Nutzer- oder Gesundheitsdaten) – in Datenschutzerklärung und Datensicherheits-Formular erwähnen
(Suchanfragen gehen an einen Dritten, werden aber nicht mit dem Nutzer verknüpft; vermutlich trotzdem „Keine Daten erfasst“).

## 1. Technische Änderungen

| Punkt | Stand | To-do |
|---|---|---|
| Package-Name | `com.example.gymtracker` | Play lehnt `com.example.*` ab. Eigenen Namen wählen (z. B. `de.<name>.gymtracker`), `applicationId` + `namespace` in `app/build.gradle.kts` ändern. **Danach nie mehr änderbar.** |
| Format | APK | App Bundle: `./gradlew bundleRelease` → `app/build/outputs/bundle/release/app-release.aab` |
| Signierung | `signing/gymtracker-release.jks` | Weiter als „Upload-Schlüssel“ nutzen. Google signiert die App selbst (Play App Signing). |
| targetSdk | 37 | ✅ Play verlangt ein aktuelles targetSdk (höchstens etwa 1 Jahr alt), das ist erfüllt. |
| Berechtigungen | VIBRATE, POST_NOTIFICATIONS, RECEIVE_BOOT_COMPLETED, USE_EXACT_ALARM (+ SCHEDULE_EXACT_ALARM bis Android 12L) | ⚠️ VIBRATE/POST_NOTIFICATIONS/BOOT unkritisch (die Trainings-Erinnerung plant inexakt). **USE_EXACT_ALARM** (seit 04.12.2026, Pausen-Ende in RestTimer.kt) erlaubt Google Play nur für Wecker-/Timer-/Kalender-Apps → vor einer Veröffentlichung prüfen, ob „Pausen-Timer“ als Kernfunktion durchgeht, sonst auf SCHEDULE_EXACT_ALARM (Nutzer muss erlauben, `canScheduleExactAlarms()` – inexakter Ersatz ist schon eingebaut) umstellen. |

Ein neuer Package-Name bedeutet eine **andere App**. Die per USB installierte Version wird nicht aktualisiert.
Die Daten kommen per Export/Import in die neue App.

## 2. Ablauf in der Play Console

1. Entwicklerkonto anlegen: einmalig 25 US-$, mit Ausweis- und Adressprüfung.
2. **Neue private Konten:** geschlossener Test mit **mindestens 12 Testern über 14 Tage**, erst dann wird die Produktion freigeschaltet.
3. Store-Eintrag: Name, Kurz- und Langbeschreibung, Icon 512×512, Feature-Grafik 1024×500, mindestens 2 Screenshots.
4. Abschnitt „App-Inhalte“:
   - **Datenschutzerklärung (URL) ist Pflicht**, auch ohne Datenerfassung. Eine einfache Seite auf GitHub Pages reicht
     („Alle Daten bleiben lokal auf dem Gerät; nur Lebensmittel-Suchbegriffe/Barcodes gehen an Open Food Facts“).
   - Datensicherheit: „Keine Daten erfasst oder geteilt“.
   - Gesundheits-Apps-Erklärung: Fitness/Training, keine medizinische App.
   - Inhaltsbewertung (Fragebogen), Zielgruppe (keine Kinder), Werbung: nein.
5. Prüfung durch Google: einige Tage, beim ersten Mal oft länger.

## 3. Rechtliches (selbst prüfen)

- **Bildrechte:** Für die Übungsfotos (`assets/exercises/`) und das Original-PNG des Meerschweinchen-Icons braucht man
  die Rechte. Eigene oder KI-generierte Bilder sind in Ordnung, Bilder aus dem Netz meist nicht. Das ist ein häufiger Ablehnungsgrund.
- **App-Name:** Es gibt schon mehrere Apps namens „GymTracker“. Ein eindeutiger Name vermeidet Ärger mit Markenrechten
  und dem Verbot, andere Apps nachzuahmen.
- **Hinweis „Keine medizinische Beratung“** für Bot und Wiki: empfohlen, keine Pflicht.
- **Kontaktdaten:** Google zeigt die Entwickler-E-Mail öffentlich an (die Adresse nur bei Monetarisierung), daher eine eigene Adresse nehmen.
  Die Impressumspflicht für kostenlose private Apps ist in Deutschland umstritten.

## 4. Ohne Play Store

Die APK aus `release/` oder die Web-Version reichen weiterhin. Google führt schrittweise eine
Entwickler-Verifizierung auch für Apps außerhalb des Play Stores ein (ab 2026 in einzelnen Ländern, ab 2027 weltweit).
Installationen per USB/ADB sollen laut Google ausgenommen bleiben.

## 5. Bezahlmodell (optional, Idee vom 02.12.2026 – nicht entschieden)

Nur relevant, falls die App im Play Store **kostenpflichtig** (Abo) angeboten werden soll. Vorbild: Abo-Modell von FitnessOnline
(dekompiliert unter `C:\Users\derek\Documents\apps\fitnessonline\fitnessonline-src`; zentrale Entscheidung in `app/src/main/java/p000/z7e.java`,
Prüffunktionen `p000/ujg.java`, Abo-Daten `fitness/online/app/database/data/user/client/entites/UserSubscriptionEntity.java`).

**So machen die es:**
- Datenquellen: Server (Abo bis Datum, Resttage, Quelle appstore/playmarket/server, Produkt, Promo) + lokaler Cache der Play-Billing-Käufe
  (Produkte `subscription_month`/`_year`/`_v2`) + Rolle (Trainer immer frei).
- **Ein** zentraler Zugangszustand mit drei Fällen: `Active(isStore)` (Store-Abo **oder** lokal gefundener Play-Kauf → sofort frei, ohne auf den
  Server zu warten) / `Trial(daysLeft)` (Resttage > 0, z. B. geschenkt/Promo) / `None`.
- Zwei Prüffunktionen: `hasSubscription()` (nur echtes Abo) und `hasSubscriptionOrTrial()`; Zustand als `StateFlow` → alle Bildschirme aktualisieren
  sich bei Kauf/Ablauf automatisch.
- Gesperrte Funktionen bleiben **sichtbar** (ausgegraut/Schloss/Teaser-Text), Antippen → Abo-Seite (Vorteile, Monats-/Jahresabo, Promo-Code).
  Gesperrt sind dort u. a. Muskel-Analyse, Statistiken, Diagramme, Ernährungsplan, Timer-Ton, Teilen, einzelne Trainingstage.

**Übertragen auf uns (falls gewollt):**
- Neue Datei `Premium.kt` (+ Web `premium.js`): `sealed class Access { Active, Trial(daysLeft), None }`, `hasPremium()`, beobachtbar
  (Compose-`State` bzw. Neuzeichnen im Web); Kaufstatus gerätegebunden, **nicht im JSON-Export**.
- Play-Billing-Bibliothek (`com.android.billingclient:billing-ktx`) = neue Dependency → mit dem Nutzer klären (Ausnahme wie beim Barcode-Scanner).
- Sichere Kaufprüfung bräuchte einen Server (Google Play Developer API); rein lokal ist ein Abo leicht zu umgehen → für eine kleine App evtl.
  akzeptabel, bewusst entscheiden.
- Web/iPhone: kein Play Billing → externer Zahlungsanbieter (z. B. Stripe) + Server, oder Web bleibt frei.
- **Offen:** Was wäre Premium? Grundsatz der Roadmap beachten (Motivation ohne Druck) – Training, Verlauf und Export sollten immer frei bleiben;
  denkbar: Auswertungen (Rückblick, Jahresrückblick), Ernährung/Open Food Facts, Themes. Alternative ohne Abo: einmaliger Kauf oder Spenden-Knopf.
