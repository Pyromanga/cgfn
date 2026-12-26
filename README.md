# FlowTap

Tasker-artige Automatisierung für Android **ohne Root** – gebaut für Spiele.
Schwebendes Flyover (wie bei Game Guardian), Scripts per Klick zusammenbauen, Bilderkennung, Pixelfarben, OCR, Variablen, Schleifen, Watcher.

Kotlin + Jetpack Compose · AccessibilityService (Taps/Swipes/Overlay/Screenshot) · OpenCV (Template Matching) · ML Kit (OCR)

> Status: Erste lauffähige Version (v0.1). Der Code wurde ohne Android-Toolchain geschrieben und noch nicht auf einem Gerät getestet –
> wenn der Build meckert oder etwas komisch läuft: Fehlermeldung/Log kopieren und fixen lassen. Das ist normal bei einem ersten Wurf.

---

## 1. APK bauen

### Variante A – GitHub Actions (keine lokale Installation nötig)
1. Neues (privates) GitHub-Repo anlegen, diesen Ordner hochpushen (Branch `main`).
2. Tab **Actions** → Workflow „Build APK“ läuft automatisch (oder „Run workflow“).
3. Nach ~5 Min. unter dem Run bei **Artifacts** `FlowTap-debug-apk` herunterladen, entpacken, `app-debug.apk` aufs Handy.

### Variante B – Android Studio
Ordner öffnen → warten bis Gradle synchronisiert hat → **Build → Build APK(s)** → `app/build/outputs/apk/debug/app-debug.apk`.

### Variante C – Kommandozeile
JDK 17 + Android SDK (`ANDROID_HOME`) vorhanden? Dann: `./gradlew assembleDebug`

Die APK ist nur für **arm64** (praktisch jedes Handy seit ~2017) gebaut, damit sie klein bleibt. Für Emulator in `app/build.gradle.kts` bei `abiFilters` `"x86_64"` ergänzen.

---

## 2. Einrichtung auf dem Handy (einmalig)

1. APK installieren (Installation aus unbekannten Quellen erlauben).
2. FlowTap öffnen → Karte **1. Bedienungshilfe** → *Einstellungen* → *Installierte Apps/Heruntergeladene Apps* → **FlowTap** → einschalten.
   - Wenn der Schalter **ausgegraut** ist (Android 13+ bei sideloaded Apps): *App-Info* öffnen → oben rechts ⋮ → **Eingeschränkte Einstellungen zulassen** → nochmal zur Bedienungshilfe.
3. Sobald aktiv, erscheint der runde **FT**-Punkt über allem. (Keine „Über anderen Apps einblenden“-Berechtigung nötig, das Overlay hängt an der Bedienungshilfe.)
4. Karte **2. Bildschirm erfassen** – zwei Modi:
   | Modus | Vorteil | Nachteil |
   |---|---|---|
   | **Ohne Dialog** (Standard ab Android 11) | nichts einzurichten | max. ca. 3 Screenshots/s (Android-Limit) |
   | **Schnell (MediaProjection)** | viele FPS | Dialog „Bildschirm aufnehmen“ nach jedem Neustart des Dienstes, Benachrichtigung |

   Für Klick-Spiele reicht „Ohne Dialog“ meist völlig.

---

## 3. Erstes Script in 2 Minuten (Beispiel: „Werbung wegklicken & Start drücken“)

1. Spiel öffnen. FT-Punkt antippen → Panel klappt auf.
2. **🖼 Bild** → Rahmen um den Button ziehen (z. B. „Start“). Fertig: Das Bild ist gespeichert, es wurde automatisch ein Suchbereich um die Fundstelle gesetzt (schnell!) und ein Selbsttest zeigt den Score (sollte ≈ 1.00 sein).
3. Wieder **🖼 Bild** für weitere Buttons, **＋ Tap** für feste Punkte, **⇢ Swipe** für Wischen.
4. **▶ Start** → das Script läuft. Den roten **■**-Punkt antippen = sofort Stopp.
5. In FlowTap (App) → Script → **Bearbeiten**: Reihenfolge ändern, Wartezeiten, Schleifen, Wenn/Sonst usw.

Alternativ **● Rec**: Du spielst einfach, FlowTap zeichnet Taps/Swipes/Long-Press **mit den Pausen dazwischen** auf (die Gesten werden an das Spiel durchgereicht, es läuft normal weiter). Beenden mit „■ Aufnahme beenden“.

---

## 4. Die Goodies (was „smart“ ist)

| Feature | Was es macht |
|---|---|
| **Auto-Suchbereich (ROI)** | Beim Aufnehmen eines Bilds wird der Suchbereich automatisch auf die Umgebung der Fundstelle begrenzt → viel schneller, weniger Fehltreffer. Manuell änderbar, oder „Ganzer Bildschirm“. |
| **Eingefrorener Picker** | Beim Aufnehmen wird ein Screenshot eingefroren, dann wählst du darauf – kein Treffen von bewegten Zielen. |
| **Selbsttest + 🔍 Scan** | Zeigt für alle Bilder deines Scripts den aktuellen Score auf dem aktuellen Bildschirm → Schwellwert gezielt einstellen. |
| **🔤 Text-Aufnahme (OCR)** | Rahmen um Text ziehen → FlowTap liest ihn und baut „Warte bis Text … erscheint“ selbst. Auch **Zahl lesen → Variable** (z. B. Ausdauer) + Variablen-Bedingungen. |
| **🎨 Pixel-Check** | Punkt wählen → Farbe wird übernommen (mit Toleranz). Super für „Ladebalken voll“, „Button ist grün“. |
| **Watcher** | Hintergrundregeln, die während des Laufs geprüft werden: „Wenn Popup-X sichtbar → tippen“. Fangen unerwartete Dialoge ab, ohne dass du sie in jeden Flow einbauen musst. |
| **Flows kombinieren** | Schritt **„Anderes Script ausführen“**: baue kleine Bausteine („Täglich einsammeln“, „Zurück zum Hauptmenü“) und rufe sie aus größeren Scripts auf. |
| **Export / Import** | Script → *Export* erzeugt eine ZIP (Script + alle aufgerufenen Scripts + alle Bilder). Auf anderem Gerät *Import*. |
| **Auto-Auswahl pro App** | **📎 App binden**: Script wird automatisch ausgewählt, sobald das Spiel im Vordergrund ist. |
| **Humanizer** | Zufälliger Tap-Versatz (px) und Zeit-Jitter (%), pro Script einstellbar. Plus „+ zufällig bis“ je Schritt. |
| **Sicherheitsnetze** | Max-Laufzeit pro Script, „Script beenden wenn nichts gefunden“, Stopp per Tipp auf den roten Punkt. |
| **Relative Koordinaten** | Alles ist in % gespeichert → gleiche Ausrichtung, andere Auflösung geht. |

---

## 4b. Neu in 0.2: Bausteine, Sicherstellen, Live-Status

**Bausteine (wiederverwendbare Flows):** `+ 🧩` in der App (oder „🧩 Baustein" im Flyover) legt einen Baustein an, z. B. „Inventar öffnen" oder „Alle Floating-Menüs schließen". Danach in jedem Script/Baustein `+ Schritt` → ganz oben unter **Deine Bausteine** auswählen. Bausteine können andere Bausteine aufrufen. Der Schritt **Baustein beenden** springt vorzeitig zurück.

**Sicherstellen** (das Muster „ist das Menü offen? wenn nicht, öffne es"):
```
🧩 Inventar öffnen
 └ Sicherstellen: Bild [Inventar-Titel] sichtbar   (3 Versuche, 3 s warten)
     └ falls nicht erfüllt: Bild suchen & tippen [Inventar-Button]

🧩 Menüs schließen
 └ Sicherstellen: NICHT Bild [Menü-Schließen-X]    (Umkehren aktiviert)
     └ falls nicht erfüllt: Bild suchen & tippen [Menü-Schließen-X]
```
Ist die Bedingung schon erfüllt, passiert nichts. Sonst werden die Aktionen ausgeführt und erneut geprüft, bis es klappt oder die Versuche aufgebraucht sind.

**Live-Status:** Beim Lauf zeigt das Flyover unter dem roten Punkt, welcher Schritt gerade läuft (bei Bausteinen mit Pfad `Script > Baustein`), worauf gewartet wird und den aktuellen Treffer-Score. In der App ist der laufende Schritt farbig hinterlegt.

**Direkt im Spiel neu wählen:** Schritt öffnen → unten „Direkt im Spiel neu wählen" (Punkt, Wisch-Linie, Suchbereich, Pixel, neues Bild). Danach erscheint im Flyover ein Knopf 🎯, im Spiel antippen und auswählen, fertig.

**Stabile Signatur:** Die APK wird jetzt mit einem festen Debug-Schlüssel signiert (`debug.keystore` im Repo). Updates lassen sich ab dann **über die alte Version drüberinstallieren**.

---

## 4c. Neu in 0.3

- **Flow-Editor im Flyover (✏ Editor):** Liste aller Schritte mit ◉/○ (an/aus), ↑ ↓, ⧉ (duplizieren), ✕, −⏱/+⏱ (Wartezeit), ▶ (Schritt testen) und 🎯/🖼/▭ (Ort, Bild oder Bereich im Spiel neu wählen). Dazu **↶ Zurück** und **🗑 Alles löschen** (mit Sicherheitsabfrage). Im Panel gibt es außerdem **↩ Letzten weg**.
- **Größeres Flyover:** Standard „Groß". Mit **A− / A+** im Panel oder in der App unter „3. Bedienung" einstellbar.
- **👁 Zeige:** blendet 10 s lang alle Suchbereiche, Tap-Punkte und Wisch-Linien deines Scripts ein (Nummer = Schrittnummer).
- **Testen:** Im Schritt-Editor „Nur dieser Schritt" und „Ab hier bis Ende" (3 s Vorlauf zum Wechseln ins Spiel).
- **Hängt-Erkennung** (Optionen): ändert sich der Bildschirm N Sekunden nicht, läuft ein Baustein (Recovery) oder das Script stoppt.
- **UI-Elemente (🧱 Element):** bei normalen Apps Buttons/Texte über die Bedienungshilfe finden. Bei Spielen meist leer, dort Bild/Text nutzen.
- **Mehrere Bilder pro Bedingung** („A oder B"), Bilder-Verwaltung auf der Startseite, Schritte kopieren/einfügen (⎘), Rückgängig im Editor, Backup aller Scripts.
- **Globale Variablen:** Namen mit `$` am Anfang (z. B. `$runden`) bleiben über Läufe hinweg gespeichert.
- **Neue Schritte:** Text eingeben, Zoomen (Pinch).
- **Auslöser:** Schnelleinstellungen-Kachel „FlowTap", beide Lautstärke-Tasten (Stopp geht immer, Start nur wenn aktiviert), Auto-Start beim Öffnen einer App.
- **Benachrichtigung** mit Stop-Knopf während des Laufs und Ergebnis am Ende, Vibration und optional Sprachausgabe. Der Bildschirm bleibt während des Laufs an.
- **Statistik** pro Script (Läufe, Gesamtzeit).

Hinweis: Weil die App jetzt Bildschirminhalte lesen kann (nur auf Abruf, für UI-Elemente), zeigt Android bei der Bedienungshilfe eine entsprechende Warnung.

---

## 5. Schritt-Typen

Tippen · Bild suchen & tippen · Wischen · Lang drücken · Warten · Warten bis (Bild/Farbe/Text/Variable/App) · Wenn/Sonst · Wiederholen (N oder endlos) · Solange · Schleife verlassen · Anderes Script · Variable setzen/erhöhen · Zahl lesen (OCR) · Zurück · Home · App starten · Log (`{variable}` wird ersetzt) · Script beenden

Jede Bedingung kann mit **„Umkehren (NICHT)“** negiert werden. So baust du z. B. „solange *nicht* Bild ‚Fertig‘ sichtbar → tippen“.

**Typisches Grind-Muster**
```
Wiederholen (0 = endlos)
 ├ Bild suchen & tippen  [Kampf starten]      (max 3 s, weiter wenn nichts)
 ├ Warten bis Bild [Sieg]                     (max 120 s)
 ├ Bild suchen & tippen  [Weiter]
 └ Variable erhöhen: runden += 1
Watcher: Wenn Bild [Werbung-X] → tippen
```

---

## 6. Tipps zum Tuning

- **Nichts gefunden?** Flyover → **🔍 Scan** im Spiel an der Stelle, wo das Bild sichtbar ist. Score < Schwelle? → Schwelle senken (0.75–0.85) oder Bild enger/größer aufnehmen.
- Nimm Bilder von **kontrastreichen, statischen** Teilen (Icon, Beschriftung), nicht von animierten Effekten oder wechselnden Hintergründen.
- Nimm lieber **kleine, eindeutige** Ausschnitte statt riesiger Flächen.
- **Suchbereich eng halten** = schneller und zuverlässiger.
- Das Flyover selbst ist im Screenshot sichtbar. Läuft ein Script, schrumpft es zum kleinen roten Punkt – schiebe ihn aus dem Weg (an den Rand) oder nutze Suchbereiche, die ihn nicht enthalten.
- Scripts sind **ausrichtungsabhängig** (Hoch-/Querformat getrennt aufnehmen).
- Manche Spiele/Fenster sind `FLAG_SECURE` → Screenshot ist schwarz. Dann gehen nur feste Punkte + Wartezeiten.
- Nach dem **Neustart des Handys** ist die Bedienungshilfe i. d. R. von selbst wieder an; bei MediaProjection muss die Erfassung neu gestartet werden.
- Manche Hersteller (Xiaomi, Samsung, Huawei …) killen Hintergrund-Apps aggressiv: FlowTap in den Akku-Einstellungen auf „Nicht optimieren“ setzen.

---

## 7. Projektstruktur (zum Lernen / Erweitern)

```
app/src/main/java/dev/flowtap/
├─ model/Model.kt      Datenmodell: Script, Step, Cond, Watcher (alles JSON-serialisierbar)
├─ data/Store.kt       Speichern/Laden, Templates (PNG), Export/Import als ZIP
├─ engine/
│   ├─ Engine.kt       Interpreter (Schritte, Bedingungen, Watcher, Humanizer, Variablen)
│   ├─ Vision.kt       OpenCV-Template-Matching + ML-Kit-OCR
│   ├─ Device.kt       Interface: tap/swipe/screenshot (-> leicht austauschbar/testbar)
│   └─ RunLog.kt       Log, den Overlay und App anzeigen
├─ service/
│   ├─ FlowAccessibilityService.kt   Gesten (dispatchGesture), Screenshot, Vordergrund-App, Runner
│   ├─ CaptureService.kt             optionaler MediaProjection-Capture
│   └─ Overlay.kt                    Flyover-Panel, Picker (eingefrorener Screenshot), Recorder
└─ ui/                 Compose-Editor (Home, Script-Editor, Schritt-/Bedingungs-Dialoge)
```

**Neuen Schritt-Typ hinzufügen:** `StepType` (Model.kt) erweitern → `describe()` ergänzen → in `Engine.step()` ausführen → in `StepEditDialog` (ui/StepEditor.kt) Felder anzeigen. Die Compiler-Fehler führen dich durch alle Stellen (`when` ist überall exhaustiv).

**Ideen für später:** Multi-Scale-Matching, Farb-Template statt Graustufen, „Bildschirm hat sich geändert“-Bedingung, Zeitpläne/Auto-Start, Zähler-Statistik, Script-Teilen als Link, Zufalls-Verzweigung, Tap an gefundenem Bild + Offset.

---

## 8. Grenzen (ehrlich)

- Kein Speicher-Lesen/-Schreiben wie Game Guardian (geht nur mit Root) – FlowTap sieht nur, was auf dem Bildschirm ist.
- Anti-Cheat/AGB: Manche Spiele erkennen aktive Bedienungshilfen oder Auto-Clicker. Nutzung auf eigene Verantwortung, am besten erst an einem Nebenaccount testen.
- Play-Store-Richtlinien für Bedienungshilfen sind streng – für privaten Gebrauch/Sideloading egal.

## 4d. Neu in 0.3.1 bis 0.4

- **Flows loeschen** (Menue ⋯ auf der Karte, im Editor 🗑, im Flyover-Editor), Flyover-Groesse begrenzt (0.8 bis 1.6) und scrollbar.
- **📲 App-Start**, **−⌛ / +⌛** fuer Zeitlimits, **✂ Bilder zuschneiden** (Bibliothek > Bilder), Vorlage "App starten + Login".
- **Neues Design** mit unterer Navigation: Start, Flows, Bibliothek, Hilfe. Schritte haben Farben und Symbole nach Kategorie.
- **Hilfe-Tab**: jeder Flyover-Knopf, jeder Schritt und jede Bedingung mit Beispiel, durchsuchbar. Einfuehrung beim ersten Start.
- **📸 Analyse** (Flyover): Screenshot + Bedienelemente + Texte. In Bibliothek > Analysen ordnest du Rahmen ein (klickbar, Anzeige, Bild, Eingabefeld), zeichnest fehlende nach und baust daraus per Knopf einen Flow.
- **KI-Export**: Teilen von markiertem Screenshot, Original und fertigem Auftrag; oder ZIP. Antwort der KI mit Flow-JSON wieder einfuegen (Flows > "KI-Antwort einfuegen").

## 4e. Selbstheilung (0.5)

Findet ein Flow ein Bild nicht, probiert FlowTap: ganzer Bildschirm, andere Groesse, Kanten (Farbwechsel). Treffer werden auf Eindeutigkeit und Inhalt geprueft; bei Erfolg wird das neue Aussehen als Variante gespeichert. Test: `tools/heal_lab` (CI-Job `heal-lab`) und in der App Start > "Selbsttest Bilderkennung". Details: `examples/heal/README.md`.

## 4f. Spiele-Vorlagen (0.5.5)

Flows > "Spiele-Vorlagen anzeigen". Aktuell: **Metius2: Login** (Anmelden, Benachrichtigungs-Dialog abbrechen, AFK-Fenster mit Ja bestaetigen). Quellen in `examples/games/`. Eigene Vorlagen kommen aus Analysen: Analyse > KI > JSON > "KI-Antwort einfuegen".

---

## Architektur (Kurzfassung)

| Baustein | Datei | Aufgabe |
|---|---|---|
| Script-Interpreter | `engine/Engine.kt` | fuehrt Flows (JSON: Schritte, Bedingungen, Variablen, Module) aus |
| Metin-Erkennung | `engine/MetinDetector.kt` | rotes Namensschild „Metin der …“ als Bild finden, Stein darunter als Tippziel |
| Inventar aufraeumen | `engine/InventoryCleaner.kt` | Tab II: Behalten-Liste (Bilder + Namen), alles andere droppen |
| Bild-/Pixel-Werkzeuge | `engine/Vision.kt` | Template-Matching mit Selbstheilung, Bewegung, OCR-Zugriff |
| Texthelfer | `engine/Txt.kt` | OCR-Text normalisieren, Namen unscharf vergleichen |
| Vorlagen | `examples/games/*.json` → `data/Templates.kt` | Quelle sind die JSON-Dateien; `python3 tools/embed_templates.py` spiegelt sie in die App |

**Metin-Erkennung.** Jeder Metin traegt ein rotes Schild „Metin der …“ in immer gleicher Schrift und Groesse. Die App rechnet das Bild in „Rotheit“ (R − max(G,B)) um und sucht die Vorlage
`assets/templates/metin_label.png` per Template-Matching (10 ms). Dadurch funktioniert es fuer jede Aura-Farbe und auch weit entfernt; Figur, Pet und Schwert-Leuchten haben kein solches Schild.
Am PC pruefen: `python3 tools/check_metin_label.py ORDNER_MIT_SCREENSHOTS` (Werte ab 0,82 gelten als Metin; an 20 Screenshots + 5 Szenen lagen Metins bei 0,89–0,97, alles andere ≤ 0,76).

**Inventar.** Plaetze (6 × 8) werden relativ zum Fenstertitel „Inventar“ berechnet. Leer/belegt per Helligkeit, behalten per gelerntem Item-Bild (Flyover → 🎒 Behalten-Liste), Namen im Popup als Zweitsicherung.
Der Lauf bricht ab, wenn das Fenster verschwindet oder dreimal kein Popup erscheint.

**Lauf-Protokoll.** „📤 Letzten Lauf teilen“ erzeugt ein ZIP mit `run.txt`, Treffer-Bildern (Klickpunkt markiert) und Fehlerbildern.
