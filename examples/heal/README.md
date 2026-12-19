# Selbstheilung testen und Beispiele

Die Bilderkennung mit Selbstheilung wird zweifach geprueft:

1. **Am PC / in CI**: `python3 tools/heal_lab/heal_lab.py --stress 80` erfindet Bildschirme (Button verschoben, groesser, kleiner, andere Farbe,
   dunkles Theme, neuer Hintergrund) und Fehlerfaelle (Button fehlt, anderer Button mit gleicher Form). Er misst Treffer und falsche Treffer.
   Die Schwellen in `Vision.findRobust` (Kotlin) kommen aus diesem Labor. Falsche Treffer machen den Lauf rot.
   Die Bildschirme erzeugt `--save-examples ORDNER` (ca. 4 MB je Bild, darum nicht im Repo).
2. **Auf dem Handy**: Start > "Selbsttest Bilderkennung" fuehrt dieselben Szenarien mit dem echten OpenCV der App aus.

Der Test ist synthetisch: er beweist die Logik, nicht jedes Spiel. Echte Spiele mit Animationen und Partikeln koennen anders reagieren.
Darum meldet FlowTap jede Heilung im Protokoll, und die Selbstheilung laesst sich pro Flow ausschalten.

## Beispiel-Flow
`login_flow.json`: Flows > "KI-Antwort einfuegen" > Inhalt der Datei einfuegen. Der Flow tippt einen Login-Button per Text und faellt,
wenn der Text nicht lesbar ist, nicht auf Raten zurueck.
