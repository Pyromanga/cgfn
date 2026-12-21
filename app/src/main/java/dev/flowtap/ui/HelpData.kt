package dev.flowtap.ui

class HelpEntry(val title: String, val body: String, val example: String = "")
class HelpSection(val title: String, val intro: String, val entries: List<HelpEntry>)

object HelpData {
    val sections: List<HelpSection> = listOf(
        HelpSection("Erste Schritte", "In fuenf Minuten zum ersten laufenden Flow.", listOf(
            HelpEntry("1. Bedienungshilfe einschalten",
                "FlowTap tippt und liest den Bildschirm ueber die Android-Bedienungshilfe. Tab Start > \"Einstellungen oeffnen\" > FlowTap > einschalten. Ist der Schalter ausgegraut: App-Info > drei Punkte oben rechts > \"Eingeschraenkte Einstellungen zulassen\", dann nochmal.",
                "Danach schwebt der runde FT-Punkt ueber dem Bildschirm."),
            HelpEntry("2. Flyover oeffnen",
                "Tippe den FT-Punkt. Das Menue klappt auf und bleibt ueber jeder App. Schliessen mit \"▾ Zu\" oder erneutem Tippen auf den Punkt.",
                "Oeffne dein Spiel, tippe FT: Das Menue liegt ueber dem Spiel."),
            HelpEntry("3. Ersten Flow aufnehmen",
                "Im Flyover \"Rec\" druecken. Jetzt jeden Tipp im Spiel machen, den der Flow spaeter ausfuehren soll. \"Rec\" nochmal druecken beendet. Alle Tipps stehen als Schritte im Flow.",
                "Rec > Menue im Spiel antippen > Quest annehmen antippen > Rec stoppen."),
            HelpEntry("4. Abspielen",
                "\"Start\" druecken. Nach einem kurzen Countdown laeuft der Flow. \"Stop\" bricht ab. Im Zweifel beide Lautstaerke-Tasten gleichzeitig (wenn in Start aktiviert) oder die Benachrichtigung \"Stop\".",
                "Start > 3-2-1 > der Flow tippt dieselben Punkte.")
        )),
        HelpSection("Flyover: jeder Knopf", "Das schwebende Menue im Spiel. Von oben nach unten.", listOf(
            HelpEntry("FT-Punkt", "Oeffnet und schliesst das Menue. Verschieben: gedrueckt halten und ziehen. Zum Beenden den Punkt lange halten und auf das ✕ ziehen, das unten erscheint.", "Punkt in die Ecke schieben, wenn er stoert."),
            HelpEntry("A− / A+", "Macht das Menue kleiner oder groesser. Die Groesse wird gespeichert. Bei sehr kleinen Bildschirmen scrollt das Menue."),
            HelpEntry("▾ Zu", "Klappt das Menue ein. Der Flow laeuft weiter."),
            HelpEntry("◀ ▶ (Flow wechseln)", "Wechselt zwischen deinen Flows. Der gewaehlte Flow ist der, den Start ausfuehrt. Ist ein Flow an eine App gebunden, wird er automatisch gewaehlt, sobald die App im Vordergrund ist."),
            HelpEntry("＋Script / 🧩Baustein", "Legt einen neuen leeren Flow oder einen Baustein an. Ein Baustein ist ein Teil-Flow, den du in anderen Flows aufrufen kannst."),
            HelpEntry("Start / Stop", "Fuehrt den gewaehlten Flow aus oder bricht ihn ab. Waehrend des Laufs zeigt eine Zeile den aktuellen Schritt."),
            HelpEntry("Rec", "Nimmt deine Tipps und Wischer als Schritte auf. Die Pausen dazwischen werden als Wartezeit uebernommen."),
            HelpEntry("Scan", "Zeigt farbig, was FlowTap im Bild sieht: UI-Elemente, Text und gefundene Bilder. Hilft bei der Frage \"warum findet er das nicht?\"."),
            HelpEntry("＋Tap", "Du waehlst einen Punkt auf dem Bildschirm, FlowTap fuegt einen festen Tipp hinzu. Der Punkt ist relativ gespeichert und passt auch auf anderen Bildschirmgroessen.", "Immer dieselbe Schaltflaeche, z.B. \"Sammeln\"."),
            HelpEntry("🖼Bild", "Du ziehst einen Rahmen um eine Schaltflaeche. Der Rahmen bleibt stehen: innen ziehen verschiebt ihn, die gruenen Ecken ziehen aendert die Groesse. Mit \"Uebernehmen\" bestaetigst du. FlowTap speichert das Bild und fuegt \"Finden & tippen\" hinzu: Es sucht das Bild und tippt darauf, auch wenn es woanders sitzt.", "Rahmen um den Login-Button > er wird gefunden und getippt."),
            HelpEntry("⏳Warte", "Fuegt \"Warten bis ...\" hinzu: Der Flow pausiert, bis ein Bild erscheint (oder Text, Pixel, Variable). Mit Zeitlimit.", "Warte, bis der Ladebildschirm weg ist und \"Spielen\" erscheint."),
            HelpEntry("🔤Text", "Sucht Text auf dem Bildschirm per Texterkennung (OCR) und tippt darauf oder wartet darauf.", "Tippe auf das Wort \"Weiter\", egal wo es steht."),
            HelpEntry("🎨Pixel", "Du tippst einen Punkt, FlowTap merkt sich dessen Farbe. Sehr schnell. Gut fuer Zustaende wie \"Leiste ist rot\" oder \"Knopf ist aktiv\".", "Wenn die Lebensleiste rot wird, heilen."),
            HelpEntry("⇢Swipe", "Du ziehst eine Linie, FlowTap fuegt einen Wisch von A nach B hinzu.", "Liste nach unten scrollen."),
            HelpEntry("🧱Element", "Waehlt ein Bedienelement aus der Android-Struktur statt eines Bildes. Stabiler als Bilder, funktioniert aber nur bei normalen Apps, nicht in den meisten Spielen."),
            HelpEntry("👁Zeige", "Zeigt kurz alle Punkte und Bereiche des aktuellen Flows auf dem Bildschirm. So siehst du, wo er tippt."),
            HelpEntry("✏Editor", "Oeffnet den ganzen Flow als Liste im Flyover: Schritte ein- und ausschalten, verschieben, kopieren, loeschen, Zeitlimits aendern, einzelne Schritte neu waehlen (🎯), alles zuruecksetzen."),
            HelpEntry("📎App binden", "Verbindet den Flow mit der App, die gerade vorne ist. Danach waehlt das Flyover ihn automatisch, wenn du die App oeffnest."),
            HelpEntry("↩Letzten weg", "Nimmt den zuletzt hinzugefuegten Schritt zurueck."),
            HelpEntry("🧹Log", "Leert das Protokoll."),
            HelpEntry("📲App-Start", "Fuegt \"App starten\" hinzu. Du waehlst die App aus der Liste, kein Paketname noetig."),
            HelpEntry("📸Analyse", "Macht einen Screenshot, erkennt Schaltflaechen und Texte und speichert alles in Bibliothek > Analysen. Dort markierst du, was klickbar ist und was nur eine Anzeige ist, und baust daraus einen Flow oder exportierst es fuer eine KI.", "Siehe Abschnitt \"Screenshots analysieren\"."),
            HelpEntry("🎯 Neu waehlen", "Wenn du im Editor bei einem Schritt \"Direkt im Spiel neu waehlen\" antippst, erscheint im Flyover ein 🎯-Knopf. Wechsle ins Spiel, tippe 🎯 und waehle neu. Der Schritt wird ersetzt.")
        )),
        HelpSection("Schritte", "Alle Bausteine, aus denen ein Flow besteht.", listOf(
            HelpEntry("Tippen / Lang druecken", "Fester Punkt. Lang druecken haelt den Finger die eingestellte Zeit.", "Tippen auf (50 %, 80 %) = Mitte unten."),
            HelpEntry("Finden & tippen", "Sucht eine Bedingung (Bild, Text, Element, Farbe) im Suchbereich und tippt darauf. Findet er nichts innerhalb des Zeitlimits, geht es weiter oder der Flow stoppt, je nach Haken \"Bei Zeitlimit stoppen\".", "Suche das Bild \"Annehmen\" bis zu 5 s lang und tippe."),
            HelpEntry("Wischen", "Von A nach B mit einstellbarer Dauer.", "Von unten nach oben scrollen."),
            HelpEntry("Warten", "Feste Zeit. Mit \"zufaellig\" kommt eine kleine Schwankung dazu, damit es menschlicher wirkt."),
            HelpEntry("Warten bis ...", "Pausiert, bis die Bedingung stimmt. Danach geht es sofort weiter."),
            HelpEntry("Wenn ... dann ... sonst", "Verzweigung. Der Dann-Teil laeuft, wenn die Bedingung stimmt, sonst der Sonst-Teil.", "Wenn \"Belohnung\" sichtbar: antippen, sonst weiter."),
            HelpEntry("Wiederholen", "N-mal, 0 bedeutet endlos (bis Stop oder Zeitlimit des Flows). Im Schritt stellst du die Anzahl und die Pause zwischen den Durchlaeufen ein, optional mit Zufall dazu. Die Pause kommt nur zwischen den Runden, nicht nach der letzten. Zeiten innerhalb einer Runde stellst du an den Schritten im Block ein (Wartezeit nach dem Schritt).", "50-mal: Kampf starten, warten, Beute einsammeln."),
            HelpEntry("Texte merken / Neues antippen", "Texte merken speichert alle Texte im Bereich. Neues antippen vergleicht danach: Was neu aufgetaucht ist (z.B. Beute-Namen nach einem Kampf), wird angetippt (die Figur laeuft hin) und mit dem Aufheben-Knopf aufgehoben. Woerter in 'Ignorieren' werden uebersprungen.", "Vor dem Kampf merken, nach dem Kampf neues antippen: Beute wird gefunden, ohne dass du Item-Namen kennst."),
            HelpEntry("Solange ...", "Wiederholt, solange eine Bedingung stimmt. Hoechstdauer in Sekunden: nur ueber Import (Feld value), 0 = unbegrenzt."),
            HelpEntry("Schleife verlassen", "Bricht die innerste Schleife ab. Meist in einem Wenn-Block."),
            HelpEntry("Baustein aufrufen", "Fuehrt einen anderen Flow oder Baustein aus und kehrt danach zurueck. Ein Baustein, viele Flows.", "Baustein \"Login\" in drei Spielen wiederverwenden."),
            HelpEntry("Sicherstellen", "Prueft eine Bedingung. Stimmt sie nicht, laufen die Aktionen im Block, dann wird nochmal geprueft.", "Ist das Inventar offen? Wenn nicht: Inventar-Knopf tippen."),
            HelpEntry("Baustein beenden", "Springt aus dem aktuellen Baustein zurueck zum Aufrufer."),
            HelpEntry("Variable setzen / erhoehen", "Zahlen merken. Namen mit $ am Anfang bleiben ueber Laeufe erhalten.", "zaehler = 0, spaeter zaehler + 1."),
            HelpEntry("Zahl lesen (OCR)", "Liest eine Zahl aus einem Bildbereich in eine Variable.", "Lese die Ausdauer, wenn kleiner als 10: warten."),
            HelpEntry("Zurueck / Home", "Die Systemtasten."),
            HelpEntry("App starten", "Startet eine App. Danach eine Wartezeit einplanen, bis sie geladen ist."),
            HelpEntry("Text eingeben", "Schreibt in das gerade fokussierte Feld. Vorher das Feld antippen."),
            HelpEntry("Zoomen (Pinch)", "Zwei Finger auseinander oder zusammen, etwa fuer Karten."),
            HelpEntry("Log-Nachricht", "Schreibt eine Zeile ins Protokoll. {name} wird durch den Wert der Variablen ersetzt.", "Kampf {zaehler} fertig."),
            HelpEntry("Script beenden", "Stoppt den ganzen Lauf.")
        )),
        HelpSection("Bedingungen", "Woran FlowTap erkennt, dass etwas auf dem Bildschirm ist.", listOf(
            HelpEntry("Bild", "Vergleicht ein gespeichertes Bild mit dem Bildschirm. Schwelle 0,85 ist ein guter Start. Zu niedrig findet falsche Stellen, zu hoch findet nichts. Mehrere Bilder gehen auch, das beste zaehlt. Der Suchbereich macht es schneller und sicherer."),
            HelpEntry("Pixel", "Farbe an einem Punkt mit Toleranz. Sehr schnell."),
            HelpEntry("Text", "Texterkennung im Suchbereich. Gross-/Kleinschreibung einstellbar. \"Finden & tippen\" tippt auf die Zeile mit dem Text, nicht auf die Bereichsmitte."),
            HelpEntry("Element", "UI-Element aus der Android-Struktur, per Text, Beschreibung oder View-Id. Funktioniert in normalen Apps, nicht in Spielen."),
            HelpEntry("Variable", "Vergleicht eine Variable mit einer Zahl (=, <, >)."),
            HelpEntry("App", "Prueft, welche App gerade vorne ist."),
            HelpEntry("Suchbereich sehen und verstellen", "Im Schritt-Editor zeigt der Bereich einen Bildschirm-Ausschnitt (der zuletzt gesehene Bildschirm aus Flyover oder Lauf) mit dem Bereich darauf. Rahmen innen ziehen = verschieben, Ecken ziehen = Groesse, ausserhalb ziehen = neuer Rahmen. Die Prozentfelder darunter folgen mit. Beim \"Neu waehlen\" im Spiel steht der bisherige Bereich schon als Rahmen da.", "Ein Bereich ist zu gross und findet den falschen Button: Rahmen enger ziehen."),
            HelpEntry("Negieren", "Dreht jede Bedingung um: \"Bild ist NICHT da\".")
        )),
        HelpSection("Fortgeschritten", "Wenn Flows laenger laufen sollen.", listOf(
            HelpEntry("Watcher", "Regeln, die nebenbei ueberwacht werden, z.B. Werbung wegtippen. Taucht das Bild auf, laufen die Schritte, danach geht der Flow weiter. Mit Abkuehlzeit gegen Dauerfeuer.", "Watcher: Bild \"Schliessen X\" > tippen."),
            HelpEntry("Selbstheilung", "Findet FlowTap ein Bild nicht, probiert es der Reihe nach: ganzer Bildschirm (Element ist woanders), andere Groesse (andere Aufloesung oder UI-Skalierung), Kanten (Farbe oder Theme geaendert). Jeder Treffer wird auf Eindeutigkeit und Inhalt geprueft, damit nicht der falsche, aehnlich aussehende Button getippt wird. Bei Erfolg speichert FlowTap das neue Aussehen als zusaetzliche Variante, beim naechsten Mal passt es normal. Im Protokoll steht \"Selbstheilung\". Abschalten: Optionen. Aenderst du im Spiel nur den Text, hilft das nicht, dann das Bild neu aufnehmen.", "Login-Button wandert nach unten und wird groesser: der Flow tippt ihn trotzdem."),
            HelpEntry("Live-Vorschau (osu-Stil)", "Waehrend eines Laufs zeigt FlowTap, was als Naechstes passiert. Nummerierte Kreise liegen auf den Tipp-Punkten (1 = als Naechstes). Ein weisser Ring zieht sich zusammen, bis der Schritt ausgefuehrt wird. Gestrichelte Rahmen sind Suchbereiche, eine Linie wandert darueber und ein Balken zeigt die Restzeit. Nach dem Tippen breitet sich eine Welle aus. Oben stehen die naechsten Schritte als Chips, auch die ohne Ort. Einstellen unter Start > Live-Vorschau: Aus, In den Pausen oder Immer. Die Vorschau blendet sich fuer Screenshots kurz aus, damit sie die Erkennung nicht stoert."),
            HelpEntry("Laeufe teilen", "Start > Letzte Laeufe. Jeder Lauf hat ein Protokoll mit Zeitachse, dem Flow und den Fehlerstellen samt Screenshot. Teilen (Text) oder Mit Bildern, dann in den Chat einfuegen, und es laesst sich genau sehen, wo und warum etwas fehlschlug. Es werden die letzten 10 Laeufe behalten."),
            HelpEntry("Vorab-Pruefung", "Vor dem Start prueft FlowTap, ob alle Bilder, Bausteine und Apps da sind. Fehlt etwas, startet der Flow nicht, und das Protokoll nennt den Schritt und was zu tun ist."),
            HelpEntry("Erkunden", "Flyover > 🧭 Erkunden. Das Flyover verschwindet, unten oder oben erscheint eine Leiste. FlowTap probiert nacheinander Texte und Symbole auf dem Bildschirm aus. Vor jedem Tipp zeigt ein Kreis mit schrumpfendem Ring, wohin getippt wird. In dieser Zeit kannst du: ⏭ Skip (diesen auslassen), 🚫 Nie (nie tippen), 👆 Zeig (du tippst selbst auf etwas, das er probieren soll), ⏸ Pause (du spielst selbst, danach Weiter), ⏱ (Zeit vor dem Tipp: 1, 2 oder 4 s), ⏹ Ende. Woerter wie Kaufen, Loeschen, Beenden, Verkaufen tippt er nie. Findet er nicht zurueck, fragt er dich. Am Ende: Start > Erkunden > ZIP teilen.", "Erkunden starten, ein paar Minuten zuschauen, ZIP an die KI geben: Sie kennt dann alle Menues mit Koordinaten."),
            HelpEntry("Selbsttest", "Start > Selbsttest Bilderkennung. Erfindet Bildschirme (verschoben, groesser, kleiner, andere Farbe, falscher Button) und zeigt, was gefunden wird. Gut nach jedem Update und auf einem neuen Handy."),
            HelpEntry("Humanizer", "Zufaellige Abweichung bei Position und Timing. Optionen > Jitter."),
            HelpEntry("Festhaengen erkennen", "Aendert sich der Bildschirm lange nicht, startet ein Rettungs-Baustein (z.B. App neu starten). Nach fuenf Versuchen stoppt der Flow."),
            HelpEntry("Auto-Start", "Startet den Flow selbst, sobald die gebundene App oeffnet."),
            HelpEntry("Maximale Laufzeit", "Stoppt den Flow nach X Sekunden. Schutz gegen vergessene Laeufe."),
            HelpEntry("Backup & Export", "Start > Backup speichert alles in einer ZIP. In Flows > Menue > Exportieren einen einzelnen Flow mit Bildern teilen.")
        )),
        HelpSection("Screenshots analysieren", "Vom Screenshot zum Flow, und zur KI-Hilfe.", listOf(
            HelpEntry("Analyse machen", "Im Flyover \"📸 Analyse\". Das Menue blendet sich kurz aus, FlowTap macht einen Screenshot, liest die Bedienelemente und den Text und legt die Analyse in Bibliothek > Analysen ab."),
            HelpEntry("Elemente einordnen", "Tippe auf ein Kaestchen im Screenshot und waehle: Klickbar (Schaltflaeche), Anzeige (Zahl oder Text, den du lesen willst), Bild (Symbol, das erscheinen soll), Eingabe (Textfeld) oder Ignorieren. Mit \"Rahmen zeichnen\" markierst du Dinge, die FlowTap nicht gefunden hat.", "Gruener Haken = Klickbar, Gelb = Anzeige."),
            HelpEntry("Falls sichtbar / Immer abfangen", "Bei einem klickbaren Element: \"Nur tippen, falls sichtbar\" baut einen Wenn-Schritt (kein blindes Tippen). \"Immer abfangen\" macht einen Watcher daraus, der im Hintergrund auf das Pop-up wartet, egal wo im Flow du bist. \"Erkennung\" waehlt, ob per Text oder per Bild gesucht wird. Auto nimmt Text, wenn das Element mindestens 4 Zeichen Text hat.", "Pop-up \"Abbrechen\": Immer abfangen. Optionales Fenster \"Ja\": Nur falls sichtbar."),
            HelpEntry("Flow bauen", "\"Flow bauen\" macht aus den eingeordneten Elementen Schritte: Klickbar wird \"Finden & tippen\", Anzeige wird \"Zahl lesen\", Bild wird \"Warten bis\". Die Bilder werden direkt aus dem Screenshot ausgeschnitten."),
            HelpEntry("An KI senden", "Teilt den Screenshot mit nummerierten Rahmen, den Original-Screenshot und einen fertigen Text mit allen Elementen und deinen Notizen. Du haengst es an einen Chat mit einer KI deiner Wahl. Die KI kann dir den Bildschirm beschreiben, Schritte vorschlagen oder direkt einen Flow als JSON liefern."),
            HelpEntry("KI-Antwort einfuegen", "Flows > \"KI-Antwort einfuegen\": Antwort der KI einfuegen, FlowTap findet das JSON darin und legt den Flow an. Fehlende Bilder werden gemeldet.", "Fuer blinde und sehbehinderte Nutzer: Die KI beschreibt den Bildschirm und liefert die Schritte. FlowTap fuehrt sie aus."),
            HelpEntry("Datenschutz", "Screenshots koennen persoenliche Inhalte zeigen. Pruefe vor dem Teilen, was auf dem Bild zu sehen ist. FlowTap sendet selbst nichts. Es teilt nur, wenn du auf Senden tippst.")
        )),
        HelpSection("Rezepte", "Zum Nachbauen.", listOf(
            HelpEntry("App starten und einloggen", "1) Flows > Vorlage \"App starten + Login\". 2) Schritt \"App starten\" antippen, App waehlen. 3) Im Baustein \"Login\" das Bild mit \"Direkt im Spiel neu waehlen\" aufnehmen. Der Baustein ist danach in jedem Flow nutzbar."),
            HelpEntry("Pop-ups automatisch wegtippen", "Optionen > Watcher > neu. Bedingung: Bild vom Schliessen-Knopf. Schritt: Finden & tippen. Abkuehlzeit 3 s."),
            HelpEntry("Zahl lesen und reagieren", "Zahl lesen (OCR) in Variable \"ausdauer\". Dann Wenn ausdauer < 10: Warten 60 s. Sonst: Kampf starten."),
            HelpEntry("Endlosschleife mit Sicherheitsnetz", "Wiederholen 0 (endlos), Optionen > maximale Laufzeit 1800 s, Festhaengen-Baustein \"App neu starten\".")
        )),
        HelpSection("Wenn etwas nicht klappt", "Die haeufigsten Ursachen.", listOf(
            HelpEntry("Er findet das Bild nicht", "Mit Scan pruefen. Dann: Schwelle senken (0,8), Suchbereich kleiner machen, Bild enger zuschneiden (Bibliothek > Bilder > Zuschneiden). Aendert sich die Schaltflaeche (Animation), nimm zwei Bilder."),
            HelpEntry("Screenshot ist schwarz", "Manche Apps (Banking, Streaming) sperren Screenshots. Dort geht nur Tippen auf feste Punkte oder Elemente, keine Bild- oder Texterkennung."),
            HelpEntry("Play Protect blockiert die Installation", "Play Store > Profil > Play Protect > Zahnrad > Apps scannen ausschalten. Nach der Installation wieder einschalten."),
            HelpEntry("Der Flow stoppt von selbst", "Akku-Optimierung fuer FlowTap ausschalten, Bildschirm waehrend des Laufs an lassen (FlowTap haelt ihn an) und die Benachrichtigung zulassen."),
            HelpEntry("Nach Bildschirm-Drehung stimmt nichts mehr", "Bilder und Punkte gelten fuer die Ausrichtung, in der sie aufgenommen wurden. Nimm sie in der Ausrichtung auf, in der gespielt wird."),
            HelpEntry("Die Bedienungshilfe schaltet sich aus", "Nach einem App-Update oder bei Speicherknappheit kann Android sie beenden. In Einstellungen > Bedienungshilfe wieder einschalten.")
        ))
    )
}
