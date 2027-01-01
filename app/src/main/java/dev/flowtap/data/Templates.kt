package dev.flowtap.data

import dev.flowtap.model.Cond
import dev.flowtap.model.Script
import dev.flowtap.model.Step
import dev.flowtap.model.newId
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject

/** Fertige Flows fuer bestimmte Spiele. Quellen: Ordner examples/games. "modules" werden als Bausteine angelegt, "@Name" in CALL verweist auf sie. */
object Templates {
    class Tpl(val title: String, val info: String, val json: String)

    val all: List<Tpl> = listOf(
        Tpl("Metius2: Login",
            "Anmelden, Kanal verbinden, Charakter starten. Schliesst nebenbei den Benachrichtigungs-Dialog (Abbrechen) und bestaetigt das AFK-Fenster (Ja). Texterkennung, Bildschirm quer.",
            """{
 "name": "Metius2 Login",
 "targetPackage": "com.EyaGameStudio.Metius2Global",
 "description": "Anmelden, Kanal verbinden, Charakter starten. Nebenbei: Benachrichtigungs-Dialog abbrechen, AFK-Fenster mit Ja bestaetigen.",
 "steps": [
  {
   "type": "LOG",
   "text": "Warte auf Login-Bildschirm",
   "ms": 0
  },
  {
   "type": "WAIT_COND",
   "cond": {
    "type": "TEXT",
    "text": "Anmelden",
    "region": {
     "x": 0.75,
     "y": 0.7,
     "w": 0.2,
     "h": 0.08
    }
   },
   "timeoutMs": 60000,
   "ms": 500,
   "note": "roter Anmelden-Button sichtbar"
  },
  {
   "type": "TAP_IMAGE",
   "cond": {
    "type": "TEXT",
    "text": "Anmelden",
    "region": {
     "x": 0.75,
     "y": 0.7,
     "w": 0.2,
     "h": 0.08
    }
   },
   "timeoutMs": 5000,
   "ms": 1500,
   "note": "Anmelden"
  },
  {
   "type": "WAIT",
   "ms": 4000,
   "note": "Zeit fuer das AFK-Fenster (der Watcher tippt Ja)"
  },
  {
   "type": "WAIT_COND",
   "cond": {
    "type": "TEXT",
    "text": "Verbinden",
    "region": {
     "x": 0.4,
     "y": 0.88,
     "w": 0.2,
     "h": 0.09
    }
   },
   "timeoutMs": 40000,
   "ms": 500,
   "note": "Kanalliste sichtbar"
  },
  {
   "type": "TAP_IMAGE",
   "cond": {
    "type": "TEXT",
    "text": "Verbinden",
    "region": {
     "x": 0.4,
     "y": 0.88,
     "w": 0.2,
     "h": 0.09
    }
   },
   "timeoutMs": 5000,
   "ms": 1500,
   "note": "Verbinden (Kanal 1 ist vorgewaehlt)"
  },
  {
   "type": "WAIT_COND",
   "cond": {
    "type": "TEXT",
    "text": "Starten",
    "region": {
     "x": 0.78,
     "y": 0.84,
     "w": 0.2,
     "h": 0.1
    }
   },
   "timeoutMs": 40000,
   "ms": 500,
   "note": "Charakterauswahl sichtbar"
  },
  {
   "type": "TAP_IMAGE",
   "cond": {
    "type": "TEXT",
    "text": "Starten",
    "region": {
     "x": 0.78,
     "y": 0.84,
     "w": 0.2,
     "h": 0.1
    }
   },
   "timeoutMs": 5000,
   "ms": 1500,
   "note": "Starten (erster Charakter ist vorgewaehlt)"
  },
  {
   "type": "LOG",
   "text": "Charakter gestartet"
  }
 ],
 "watchers": [
  {
   "name": "Benachrichtigung abbrechen",
   "cooldownMs": 3000,
   "cond": {
    "type": "NODE",
    "text": "Notifications Not Available"
   },
   "steps": [
    {
     "type": "TAP_IMAGE",
     "cond": {
      "type": "NODE",
      "text": "Abbrechen"
     },
     "timeoutMs": 3000,
     "ms": 600
    }
   ]
  },
  {
   "name": "AFK-Fenster: Ja",
   "cooldownMs": 5000,
   "cond": {
    "type": "TEXT",
    "text": "AFK",
    "region": {
     "x": 0.33,
     "y": 0.28,
     "w": 0.34,
     "h": 0.32
    }
   },
   "steps": [
    {
     "type": "TAP",
     "x": 0.42,
     "y": 0.69,
     "ms": 800
    }
   ]
  }
 ]
}"""),
        Tpl("Metius2: Farm-Start",
            "Schliesst Inventar/Ausruestung/Autojagd, startet die Autojagd. Legt vier Bausteine an: Fenster schliessen, Aufsteigen (im Flow ausgeschaltet), Autojagd starten, Laufen (Beispiel). Feste Tippstellen, Bildschirm quer.",
            """{
 "modules": [
  {
   "name": "M2 Fenster schliessen",
   "module": true,
   "description": "Schliesst Inventar, Ausruestungsfenster und Autojagd-Fenster, falls offen (X oben rechts am Fenster).",
   "steps": [
    {
     "type": "IF",
     "cond": {
      "type": "TEXT",
      "text": "Inventar",
      "region": {
       "x": 0.78,
       "y": 0.1,
       "w": 0.18,
       "h": 0.09
      }
     },
     "body": [
      {
       "type": "TAP",
       "x": 0.968,
       "y": 0.147,
       "ms": 700,
       "note": "Inventar schliessen (X)"
      }
     ],
     "ms": 300,
     "note": "Falls Inventar offen"
    },
    {
     "type": "IF",
     "cond": {
      "type": "TEXT",
      "text": "Ausr",
      "region": {
       "x": 0.54,
       "y": 0.1,
       "w": 0.18,
       "h": 0.09
      }
     },
     "body": [
      {
       "type": "TAP",
       "x": 0.71,
       "y": 0.152,
       "ms": 700,
       "note": "Ausruestungsfenster schliessen (X)"
      }
     ],
     "ms": 300,
     "note": "Falls Ausruestung offen"
    },
    {
     "type": "IF",
     "cond": {
      "type": "TEXT",
      "text": "Autojagd",
      "region": {
       "x": 0.25,
       "y": 0.08,
       "w": 0.12,
       "h": 0.08
      }
     },
     "body": [
      {
       "type": "TAP",
       "x": 0.4235,
       "y": 0.118,
       "ms": 700,
       "note": "Autojagd-Fenster schliessen (X)"
      }
     ],
     "ms": 300,
     "note": "Falls Autojagd offen"
    },
    {
     "type": "WAIT",
     "ms": 500
    }
   ]
  },
  {
   "name": "M2 Aufsteigen",
   "module": true,
   "description": "Tippt den Sattel (Reittier). ACHTUNG: sitzt man schon auf, steigt man wieder ab.",
   "steps": [
    {
     "type": "TAP",
     "x": 0.617,
     "y": 0.631,
     "ms": 1500,
     "note": "Sattel"
    }
   ]
  },
  {
   "name": "M2 Autojagd starten",
   "module": true,
   "description": "Menue links oeffnen, Autojagd waehlen, unten auf Starten tippen.",
   "steps": [
    {
     "type": "TAP",
     "x": 0.075,
     "y": 0.332,
     "ms": 900,
     "note": "Menue links oeffnen (Knopf toggelt!)"
    },
    {
     "type": "TAP",
     "x": 0.075,
     "y": 0.427,
     "ms": 1200,
     "note": "Autojagd (Bogen-Symbol)"
    },
    {
     "type": "WAIT_COND",
     "cond": {
      "type": "TEXT",
      "text": "Autojagd",
      "region": {
       "x": 0.25,
       "y": 0.08,
       "w": 0.12,
       "h": 0.08
      }
     },
     "timeoutMs": 8000,
     "ms": 400,
     "note": "Autojagd-Fenster sichtbar"
    },
    {
     "type": "TAP_IMAGE",
     "cond": {
      "type": "TEXT",
      "text": "Starten",
      "region": {
       "x": 0.3,
       "y": 0.93,
       "w": 0.12,
       "h": 0.06
      }
     },
     "timeoutMs": 4000,
     "ms": 900,
     "note": "Starten (unten, nicht AFK-Farmmodus)"
    },
    {
     "type": "IF",
     "cond": {
      "type": "TEXT",
      "text": "Autojagd",
      "region": {
       "x": 0.25,
       "y": 0.08,
       "w": 0.12,
       "h": 0.08
      }
     },
     "body": [
      {
       "type": "TAP",
       "x": 0.4235,
       "y": 0.118,
       "ms": 600,
       "note": "Fenster schliessen"
      }
     ],
     "ms": 300,
     "note": "Falls Fenster noch offen"
    }
   ]
  },
  {
   "name": "M2 Laufen (Beispiel nach rechts)",
   "module": true,
   "description": "Joystick links unten: Wisch von der Mitte nach rechts, 2 s. Richtung im Editor aendern (Ziel-Punkt x2/y2).",
   "steps": [
    {
     "type": "SWIPE",
     "x": 0.131,
     "y": 0.729,
     "x2": 0.19,
     "y2": 0.729,
     "holdMs": 2000,
     "ms": 300,
     "note": "Joystick nach rechts"
    }
   ]
  }
 ],
 "flow": {
  "name": "Metius2: Farm-Start",
  "targetPackage": "com.EyaGameStudio.Metius2Global",
  "description": "Fenster schliessen, (Aufsteigen aus), Autojagd starten.",
  "steps": [
   {
    "type": "CALL",
    "text": "@M2 Fenster schliessen",
    "ms": 300
   },
   {
    "type": "CALL",
    "text": "@M2 Aufsteigen",
    "ms": 500,
    "note": "Sattel tippen (schaltet um: sitzt du schon auf, steigst du ab)"
   },
   {
    "type": "CALL",
    "text": "@M2 Autojagd starten",
    "ms": 500
   },
   {
    "type": "LOG",
    "text": "Autojagd gestartet"
   }
  ]
 }
}"""),
        Tpl("Metius2: Kampf-Runde",
            "Aufsteigen, dann endlos: Kamera drehen bis das Ziel (Text Infanterist, anpassbar) sichtbar ist, Feld-Texte merken, antippen, kaempfen bis die Ziel-Leiste oben verschwindet (Bilderkennung), danach alles neu Aufgetauchte (Beute) antippen und aufheben. Stoppt nach 15 Minuten.",
            """{
 "modules": [
  {
   "name": "M2 Fenster schliessen",
   "module": true,
   "description": "Schliesst Inventar, Ausruestungsfenster und Autojagd-Fenster, falls offen (X oben rechts am Fenster).",
   "steps": [
    {
     "type": "IF",
     "cond": {
      "type": "TEXT",
      "text": "Inventar",
      "region": {
       "x": 0.78,
       "y": 0.1,
       "w": 0.18,
       "h": 0.09
      }
     },
     "body": [
      {
       "type": "TAP",
       "x": 0.968,
       "y": 0.147,
       "ms": 700,
       "note": "Inventar schliessen (X)"
      }
     ],
     "ms": 300,
     "note": "Falls Inventar offen"
    },
    {
     "type": "IF",
     "cond": {
      "type": "TEXT",
      "text": "Ausr",
      "region": {
       "x": 0.54,
       "y": 0.1,
       "w": 0.18,
       "h": 0.09
      }
     },
     "body": [
      {
       "type": "TAP",
       "x": 0.71,
       "y": 0.152,
       "ms": 700,
       "note": "Ausruestungsfenster schliessen (X)"
      }
     ],
     "ms": 300,
     "note": "Falls Ausruestung offen"
    },
    {
     "type": "IF",
     "cond": {
      "type": "TEXT",
      "text": "Autojagd",
      "region": {
       "x": 0.25,
       "y": 0.08,
       "w": 0.12,
       "h": 0.08
      }
     },
     "body": [
      {
       "type": "TAP",
       "x": 0.4235,
       "y": 0.118,
       "ms": 700,
       "note": "Autojagd-Fenster schliessen (X)"
      }
     ],
     "ms": 300,
     "note": "Falls Autojagd offen"
    },
    {
     "type": "WAIT",
     "ms": 500
    }
   ]
  },
  {
   "name": "M2 Aufsteigen",
   "module": true,
   "description": "Tippt den Sattel (Reittier). ACHTUNG: sitzt man schon auf, steigt man wieder ab.",
   "steps": [
    {
     "type": "TAP",
     "x": 0.617,
     "y": 0.631,
     "ms": 1500,
     "note": "Sattel"
    }
   ]
  },
  {
   "name": "M2 Ziel suchen",
   "module": true,
   "description": "Dreht die Kamera, bis der Text 'Infanterist' im Feld sichtbar ist (Monstername anpassen). Max. 8 Drehungen.",
   "steps": [
    {
     "type": "LOOP",
     "count": 8,
     "note": "Umschauen",
     "body": [
      {
       "type": "IF",
       "cond": {
        "type": "TEXT",
        "text": "Infanterist",
        "region": {
         "x": 0.12,
         "y": 0.12,
         "w": 0.76,
         "h": 0.62
        }
       },
       "body": [
        {
         "type": "BREAK"
        }
       ],
       "ms": 200,
       "note": "'Wolf' sichtbar?"
      },
      {
       "type": "SWIPE",
       "x": 0.4,
       "y": 0.28,
       "x2": 0.62,
       "y2": 0.28,
       "holdMs": 450,
       "ms": 700,
       "note": "Kamera drehen"
      }
     ]
    }
   ]
  },
  {
   "name": "M2 Kampf",
   "module": true,
   "description": "Wenn ein Ziel gewaehlt ist (Ziel-Leiste oben): Angriff gedrueckt halten UND gleichzeitig schnell Aufheben tippen. Tippt das Ziel erneut an, falls es wegrennt. Max. 40 s.",
   "steps": [
    {
     "type": "WAIT_COND",
     "cond": {
      "type": "IMAGE",
      "template": "asset:target_bar",
      "threshold": 0.8,
      "region": {
       "x": 0.34,
       "y": 0.0,
       "w": 0.32,
       "h": 0.17
      }
     },
     "timeoutMs": 2500,
     "ms": 100,
     "note": "Ziel gewaehlt? (Leiste oben)"
    },
    {
     "type": "IF",
     "cond": {
      "type": "IMAGE",
      "template": "asset:target_bar",
      "threshold": 0.8,
      "region": {
       "x": 0.34,
       "y": 0.0,
       "w": 0.32,
       "h": 0.17
      }
     },
     "body": [
      {
       "type": "WHILE",
       "cond": {
        "type": "IMAGE",
        "template": "asset:target_bar",
        "threshold": 0.8,
        "region": {
         "x": 0.34,
         "y": 0.0,
         "w": 0.32,
         "h": 0.17
        }
       },
       "value": 40,
       "ms": 100,
       "note": "Solange Ziel-Leiste sichtbar",
       "body": [
        {
         "type": "IF",
         "cond": {
          "type": "TEXT",
          "text": "Infanterist",
          "region": {
           "x": 0.12,
           "y": 0.15,
           "w": 0.76,
           "h": 0.62
          }
         },
         "body": [
          {
           "type": "TAP_IMAGE",
           "cond": {
            "type": "TEXT",
            "text": "Infanterist",
            "region": {
             "x": 0.12,
             "y": 0.15,
             "w": 0.76,
             "h": 0.62
            }
           },
           "timeoutMs": 300,
           "value": 70,
           "ms": 150,
           "note": "Ziel nachziehen (Gegner rennt weg)"
          }
         ],
         "ms": 150,
         "note": "Name sichtbar? dann nachtippen"
        },
        {
         "type": "COMBO",
         "x": 0.916,
         "y": 0.791,
         "x2": 0.692,
         "y2": 0.631,
         "holdMs": 2500,
         "count": 6,
         "ms": 100,
         "note": "Schlagen + Aufheben gleichzeitig"
        }
       ]
      },
      {
       "type": "LOG",
       "text": "Kampf vorbei"
      }
     ],
     "ms": 150,
     "note": "Ziel-Leiste da?",
     "elseBody": [
      {
       "type": "LOG",
       "text": "Kein Ziel gewaehlt - neu suchen"
      }
     ]
    }
   ]
  },
  {
   "name": "M2 Beute",
   "module": true,
   "description": "Erst schnell am Fuss aufheben (10 Tipps in 2,5 s), dann alles Neue am Boden seit 'Texte merken' anlaufen und aufheben (je 6 schnelle Tipps). Max. 6.",
   "steps": [
    {
     "type": "COMBO",
     "x": -1.0,
     "y": 0.791,
     "x2": 0.692,
     "y2": 0.631,
     "holdMs": 2500,
     "count": 10,
     "ms": 100,
     "note": "Schnell aufheben (Umgebung)"
    },
    {
     "type": "TAP_NEW",
     "cond": {
      "type": "TEXT",
      "text": "lv",
      "region": {
       "x": 0.12,
       "y": 0.15,
       "w": 0.76,
       "h": 0.62
      }
     },
     "x": 0.692,
     "y": 0.631,
     "value": 6,
     "count": 6,
     "ms": 900,
     "note": "Neue Texte = Beute: hinlaufen + schnell aufheben"
    }
   ]
  }
 ],
 "flow": {
  "name": "Metius2: Kampf-Runde (Angriff + Aufheben)",
  "targetPackage": "com.EyaGameStudio.Metius2Global",
  "maxRuntimeSec": 0,
  "description": "Aufsteigen, dann endlos: Umschauen bis 'Infanterist' im Feld sichtbar, Feld-Texte merken, Ziel antippen, kaempfen bis die Ziel-Leiste oben verschwindet, neue Beute (Yang, Items) antippen und aufheben. Monstername im Editor anpassen.",
  "steps": [
   {
    "type": "CALL",
    "text": "@M2 Fenster schliessen",
    "ms": 300
   },
   {
    "type": "CALL",
    "text": "@M2 Aufsteigen",
    "ms": 500,
    "note": "Sattel (toggelt!)"
   },
   {
    "type": "LOOP",
    "count": 0,
    "pauseMs": 600,
    "note": "Endlos",
    "body": [
     {
      "type": "CALL",
      "text": "@M2 Ziel suchen",
      "ms": 200
     },
     {
      "type": "IF",
      "cond": {
       "type": "TEXT",
       "text": "Infanterist",
       "region": {
        "x": 0.12,
        "y": 0.15,
        "w": 0.76,
        "h": 0.62
       }
      },
      "body": [
       {
        "type": "SNAP_TEXT",
        "cond": {
         "type": "TEXT",
         "text": "Infanterist",
         "region": {
          "x": 0.12,
          "y": 0.15,
          "w": 0.76,
          "h": 0.62
         }
        },
        "note": "Vorher: alle Texte im Feld merken"
       },
       {
        "type": "TAP_IMAGE",
        "cond": {
         "type": "TEXT",
         "text": "Infanterist",
         "region": {
          "x": 0.12,
          "y": 0.15,
          "w": 0.76,
          "h": 0.62
         }
        },
        "timeoutMs": 2000,
        "value": 70,
        "ms": 700,
        "note": "Ziel antippen"
       },
       {
        "type": "CALL",
        "text": "@M2 Kampf",
        "ms": 300
       },
       {
        "type": "CALL",
        "text": "@M2 Beute",
        "ms": 300
       }
      ],
      "ms": 200,
      "note": "Ziel da?",
      "elseBody": [
       {
        "type": "LOG",
        "text": "Kein Ziel gefunden"
       },
       {
        "type": "WAIT",
        "ms": 2000
       }
      ]
     }
    ]
   }
  ]
 }
}""")
        ,
        Tpl("Metius2: Metin-Farm (alle Kanaele)",
            "Endlos durch Kanal 1 bis 6: Kamera drehen bis ein leuchtender Metin sichtbar ist (Farb-Erkennung), doppelt anklicken bis er stirbt, Beute aufheben, naechster Kanal. Ungetestet. Legt Bausteine an (Kanal wechseln, Metin suchen, toeten, Beute).",
            """{"modules": [{"name": "M2 Fenster schliessen", "module": true, "description": "Schliesst Inventar, Ausruestungsfenster und Autojagd-Fenster, falls offen (X oben rechts am Fenster).", "steps": [{"type": "IF", "cond": {"type": "TEXT", "text": "Inventar", "region": {"x": 0.78, "y": 0.1, "w": 0.18, "h": 0.09}}, "body": [{"type": "TAP", "x": 0.968, "y": 0.147, "ms": 500, "note": "Inventar schliessen (X)"}], "ms": 300, "note": "Falls Inventar offen"}, {"type": "IF", "cond": {"type": "TEXT", "text": "Ausr", "region": {"x": 0.54, "y": 0.1, "w": 0.18, "h": 0.09}}, "body": [{"type": "TAP", "x": 0.71, "y": 0.152, "ms": 500, "note": "Ausruestungsfenster schliessen (X)"}], "ms": 300, "note": "Falls Ausruestung offen"}, {"type": "IF", "cond": {"type": "TEXT", "text": "Autojagd", "region": {"x": 0.25, "y": 0.08, "w": 0.12, "h": 0.08}}, "body": [{"type": "TAP", "x": 0.4235, "y": 0.118, "ms": 500, "note": "Autojagd-Fenster schliessen (X)"}], "ms": 300, "note": "Falls Autojagd offen"}, {"type": "WAIT", "ms": 500}]}, {"name": "M2 Kamera ausrichten", "module": true, "description": "Bringt die Kamera in eine mittlere Neigung: erst zweimal ganz nach oben kippen (Anschlag), dann ein Stueck zurueck. Falls die Kamera danach zu flach oder zu steil steht: die Strecke im letzten Wischer aendern.", "steps": [{"type": "SWIPE", "x": 0.5, "y": 0.55, "x2": 0.5, "y2": 0.15, "holdMs": 350, "ms": 400, "note": "Anschlag 1"}, {"type": "SWIPE", "x": 0.5, "y": 0.55, "x2": 0.5, "y2": 0.15, "holdMs": 350, "ms": 400, "note": "Anschlag 2"}, {"type": "SWIPE", "x": 0.5, "y": 0.25, "x2": 0.5, "y2": 0.4, "holdMs": 350, "ms": 500, "note": "Ein Stueck zurueck (mittlere Neigung)"}]}, {"name": "M2 Aufsitzen", "module": true, "description": "Wartet bis der Ladebildschirm weg ist, wirkt Skill 1 (nur wenn Variable skills >= 2) und Skill 2 (Cast-Zeit abwarten) und steigt dann auf. Skill-Plaetze: untere Leiste, 2. Reihe, Platz 1 und 2 (Koordinaten fuer diesen Charakter). ACHTUNG: sitzt man schon auf, steigt man wieder ab. Wartezeiten nach den Skills und dem Sattel sind knapp gehalten (je 1,7 s / 1,2 s); wenn ein Skill nicht fertig wirkt, in diesem Modul die Zeiten erhoehen.", "steps": [{"type": "WAIT", "ms": 150, "note": "kurz warten"}, {"type": "IF", "cond": {"type": "VAR", "varName": "skills", "op": ">=", "value": 2}, "ms": 50, "note": "2 Skills: Skill 1 wirken", "body": [{"type": "TAP", "x": 0.596, "y": 0.773, "ms": 1700, "note": "Skill 1 wirken"}]}, {"type": "TAP", "x": 0.659, "y": 0.774, "ms": 1700, "note": "Skill 2 wirken"}, {"type": "TAP", "x": 0.617, "y": 0.631, "ms": 1200, "note": "Sattel (Reittier rufen)"}]}, {"name": "M2 Metin suchen", "module": true, "description": "Eine Drehung: 7 Schwenks a ca. 50 Grad (langsam, damit das Spiel die Bewegung voll uebernimmt), Kamera dabei erst leicht nach unten, dann wieder hoch. Nach jedem Schwenk wird nach dem roten Metin-Namensschild gesucht. Liegt ein Metin unter Chat oder Knoepfen (blk = 1), wird die Suche dort angehalten.", "steps": [{"type": "LOOP", "count": 1, "note": "Eine Runde, hoch und runter ein bisschen", "body": [{"type": "CALL", "text": "@M2 Wiederbeleben", "ms": 50}, {"type": "CALL", "text": "@M2 Heilen", "ms": 50}, {"type": "LOOP", "count": 4, "body": [{"type": "IF", "cond": {"type": "GLOW", "threshold": 0.0009, "region": {"x": 0.02, "y": 0.1, "w": 0.96, "h": 0.6}, "text": "Metin"}, "ms": 100, "note": "Metin sichtbar?", "body": [{"type": "BREAK"}]}, {"type": "IF", "cond": {"type": "VAR", "varName": "blk", "op": "==", "value": 1}, "ms": 50, "note": "Metin unter Chat/Knopf: Suche hier anhalten", "body": [{"type": "BREAK"}]}, {"type": "SWIPE", "x": 0.25, "y": 0.3, "x2": 0.75, "y2": 0.33, "holdMs": 520, "ms": 250, "note": "Schwenk rechts, etwas nach unten"}]}, {"type": "CALL", "text": "@M2 Wiederbeleben", "ms": 50}, {"type": "LOOP", "count": 3, "body": [{"type": "IF", "cond": {"type": "GLOW", "threshold": 0.0009, "region": {"x": 0.02, "y": 0.1, "w": 0.96, "h": 0.6}, "text": "Metin"}, "ms": 100, "note": "Metin sichtbar?", "body": [{"type": "BREAK"}]}, {"type": "IF", "cond": {"type": "VAR", "varName": "blk", "op": "==", "value": 1}, "ms": 50, "note": "Metin unter Chat/Knopf: Suche hier anhalten", "body": [{"type": "BREAK"}]}, {"type": "SWIPE", "x": 0.25, "y": 0.3, "x2": 0.75, "y2": 0.27, "holdMs": 520, "ms": 250, "note": "Schwenk rechts, etwas nach oben"}]}, {"type": "IF", "cond": {"type": "GLOW", "threshold": 0.0009, "region": {"x": 0.02, "y": 0.1, "w": 0.96, "h": 0.6}, "text": "Metin"}, "ms": 100, "note": "Metin nach dem letzten Schwenk?", "body": [{"type": "BREAK"}]}, {"type": "IF", "cond": {"type": "VAR", "varName": "blk", "op": "==", "value": 1}, "ms": 50, "note": "Metin unter Chat/Knopf: Suche hier anhalten", "body": [{"type": "BREAK"}]}]}]}, {"name": "M2 Ziel pruefen", "module": true, "description": "Setzt 'ziel' = 1, wenn oben die Ziel-Leiste steht (per Bild, oder ersatzweise per Text 'Metin' im Leistenbereich), sonst 0. Dritte Stufe: 'Lv' in der obersten Leistenzeile - so bleibt die Leiste erkannt, wenn eine Server-Meldung (Spieler xy ist beigetreten) die untere Haelfte verdeckt.", "steps": [{"type": "SET_VAR", "name": "ziel", "value": 0}, {"type": "IF", "cond": {"type": "IMAGE", "template": "asset:target_bar", "threshold": 0.8, "region": {"x": 0.34, "y": 0.0, "w": 0.32, "h": 0.17}}, "ms": 100, "note": "Leiste per Bild?", "body": [{"type": "SET_VAR", "name": "ziel", "value": 1}], "elseBody": [{"type": "IF", "cond": {"type": "TEXT", "text": "Metin", "region": {"x": 0.3, "y": 0.0, "w": 0.4, "h": 0.16}}, "ms": 100, "note": "Leiste per Text?", "body": [{"type": "SET_VAR", "name": "ziel", "value": 1}], "elseBody": [{"type": "IF", "ms": 50, "note": "Leiste per 'Lv' in der obersten Zeile? (Server-Meldungen verdecken sonst die untere Haelfte der Leiste)", "cond": {"type": "TEXT", "text": "Lv", "region": {"x": 0.38, "y": 0.0, "w": 0.24, "h": 0.075}}, "body": [{"type": "SET_VAR", "name": "ziel", "value": 1}]}]}]}]}, {"name": "M2 Metin toeten", "module": true, "description": "Bis zu 4 Versuche: Doppelklick auf den Metin, hinlaufen bis die Ziel-Leiste erscheint, dann Angriff halten bis sie weg ist (setzt 'gekillt' = 1). Klappt ein Versuch nicht, wird die Kamera etwas nach unten (2. Versuch) bzw. nach oben (3./4. Versuch) bewegt und es wird neu getippt. Liegt der Metin unter Joystick/Knoepfen, gilt er als nicht antippbar und die Kamera wird bewegt. Der Angriffsknopf wird nicht gedrueckt (die Figur greift am Metin von selbst an), waehrend des Kampfes wird aber schon der Aufheben-Knopf gespammt. Steht der Metin unter Chat/Knoepfen, wird die Kamera erst freigestellt. Bleibt der Doppeltipp ohne Wirkung, laeuft die Figur mit dem Joystick ein kleines Stueck weg und tippt neu. Das Ende des Kampfes gilt erst, wenn die Ziel-Leiste bei zwei Pruefungen im Abstand von 0,7 s fehlt (sonst ging es bei kurzem Ausfall der Leistenerkennung zu frueh weiter). Ein Kill zaehlt nur, wenn das Ziel in der Leiste als Metin gelesen wurde (oder der Kampf lange genug dauerte); sonst wird der Metin erneut angegriffen. Ist die Leiste weg, der Metin aber noch zu sehen (z. B. von einer Meldung verdeckt), wird er neu angeklickt statt als tot gewertet (max. 3x). Nach ca. 45 Kampfrunden (rund 2 Minuten) wird abgebrochen, damit der Lauf nicht an einem falschen Ziel haengt. Kamera-Wechsel bei Fehlversuchen: Normalstellung bzw. seitlich drehen (keine Extremneigung mehr, die das Bild in den Reittier-Rücken zoomt).", "steps": [{"type": "SET_VAR", "name": "tapfail", "value": 0}, {"type": "SET_VAR", "name": "versuch", "value": 0}, {"type": "LOOP", "count": 4, "note": "Versuche", "body": [{"type": "CALL", "text": "@M2 Chat schliessen", "ms": 50}, {"type": "SET_VAR", "name": "ghost", "value": 0}, {"type": "ADD_VAR", "name": "versuch", "value": 1}, {"type": "SET_VAR", "name": "metinok", "value": 0}, {"type": "SET_VAR", "name": "rounds", "value": 0}, {"type": "IF", "cond": {"type": "VAR", "varName": "versuch", "op": "==", "value": 2}, "ms": 100, "note": "2. Versuch: Kamera in Normalstellung", "body": [{"type": "CALL", "text": "@M2 Kamera ausrichten", "ms": 50}]}, {"type": "IF", "cond": {"type": "VAR", "varName": "versuch", "op": "==", "value": 3}, "ms": 100, "note": "3. Versuch: Kamera seitlich drehen", "body": [{"type": "SWIPE", "x": 0.4, "y": 0.3, "x2": 0.58, "y2": 0.3, "holdMs": 350, "ms": 400, "note": "Kamera seitlich drehen"}]}, {"type": "IF", "cond": {"type": "VAR", "varName": "versuch", "op": "==", "value": 4}, "ms": 100, "note": "4. Versuch: Normalstellung und andere Seite", "body": [{"type": "CALL", "text": "@M2 Kamera ausrichten", "ms": 50}, {"type": "SWIPE", "x": 0.58, "y": 0.3, "x2": 0.38, "y2": 0.3, "holdMs": 350, "ms": 400, "note": "Kamera andere Seite"}]}, {"type": "IF", "cond": {"type": "GLOW", "threshold": 0.0009, "region": {"x": 0.08, "y": 0.2, "w": 0.84, "h": 0.55}, "text": "Metin", "negate": true}, "ms": 100, "note": "Metin nicht antippbar?", "body": [{"type": "IF", "cond": {"type": "VAR", "varName": "blk", "op": "==", "value": 1}, "ms": 50, "body": [{"type": "CALL", "text": "@M2 Metin freistellen", "ms": 100}]}]}, {"type": "TAP_IMAGE", "cond": {"type": "GLOW", "region": {"x": 0.08, "y": 0.2, "w": 0.84, "h": 0.55}, "threshold": 0.0009, "text": "Metin"}, "timeoutMs": 2000, "value": 0, "count": 2, "ms": 500, "note": "Doppelklick auf den Metin"}, {"type": "CALL", "text": "@M2 Chat schliessen", "ms": 50}, {"type": "CALL", "text": "@M2 Ziel pruefen", "ms": 100}, {"type": "WHILE", "cond": {"type": "VAR", "varName": "ziel", "op": "==", "value": 0}, "value": 12, "ms": 100, "note": "Hinlaufen, bis die Ziel-Leiste erscheint", "body": [{"type": "CALL", "text": "@M2 Wiederbeleben", "ms": 50}, {"type": "CALL", "text": "@M2 Heilen", "ms": 50}, {"type": "IF", "cond": {"type": "MOTION", "threshold": 0.1, "region": {"x": 0.2, "y": 0.2, "w": 0.6, "h": 0.5}}, "ms": 150, "note": "Bewegung?", "body": [{"type": "LOG", "text": "Figur laeuft ..."}, {"type": "WAIT", "ms": 500}], "elseBody": [{"type": "IF", "cond": {"type": "GLOW", "region": {"x": 0.08, "y": 0.2, "w": 0.84, "h": 0.55}, "threshold": 0.0009, "text": "Metin"}, "ms": 150, "note": "Metin noch sichtbar?", "body": [{"type": "ADD_VAR", "name": "tapfail", "value": 1}, {"type": "IF", "cond": {"type": "VAR", "varName": "tapfail", "op": "==", "value": 2}, "ms": 50, "note": "2. Doppeltipp ohne Wirkung: zu dicht dran", "body": [{"type": "CALL", "text": "@M2 Wegtreten", "ms": 100}]}, {"type": "TAP_IMAGE", "cond": {"type": "GLOW", "region": {"x": 0.08, "y": 0.2, "w": 0.84, "h": 0.55}, "threshold": 0.0009, "text": "Metin"}, "timeoutMs": 1000, "value": 0, "count": 2, "ms": 500, "note": "Steht still: Metin erneut doppelt antippen"}], "elseBody": [{"type": "LOG", "text": "Metin nicht mehr sichtbar"}, {"type": "BREAK"}]}]}, {"type": "CALL", "text": "@M2 Ziel pruefen", "ms": 100}]}, {"type": "IF", "cond": {"type": "VAR", "varName": "ziel", "op": "==", "value": 1}, "ms": 150, "note": "Kampf zustande gekommen?", "body": [{"type": "SET_VAR", "name": "fr2", "value": 0}, {"type": "SET_VAR", "name": "stall", "value": 0}, {"type": "LOOP", "count": 8, "note": "Kampf, Ende erst nach doppelter Bestaetigung", "body": [{"type": "WHILE", "cond": {"type": "VAR", "varName": "ziel", "op": "==", "value": 1}, "value": 90, "ms": 100, "note": "Kampf: Beute schon einsammeln, solange die Ziel-Leiste sichtbar ist (die Figur greift selbst an)", "body": [{"type": "SET_VAR", "name": "hpa", "value": -1}, {"type": "OCR_TO_VAR", "name": "hpa", "cond": {"type": "TEXT", "region": {"x": 0.46, "y": 0.065, "w": 0.1, "h": 0.065}}, "note": "Lebens-% vorher", "text": "pct"}, {"type": "COMBO", "x": -1, "y": 0, "x2": 0.692, "y2": 0.631, "holdMs": 2400, "count": 16, "ms": 100, "note": "Aufheben-Knopf 16x in 2,4 s"}, {"type": "SET_VAR", "name": "hpb", "value": -1}, {"type": "OCR_TO_VAR", "name": "hpb", "cond": {"type": "TEXT", "region": {"x": 0.46, "y": 0.065, "w": 0.1, "h": 0.065}}, "note": "Lebens-% nachher", "text": "pct"}, {"type": "CALL", "text": "@M2 Heilen", "ms": 50}, {"type": "CALL", "text": "@M2 Stillstand pruefen", "ms": 50}, {"type": "CALL", "text": "@M2 Wiederbeleben", "ms": 50}, {"type": "CALL", "text": "@M2 Ziel pruefen", "ms": 100}, {"type": "CALL", "text": "@M2 Ziel ist Metin", "ms": 50}, {"type": "IF", "ms": 50, "note": "Ab Runde 2: steht da kein 'Metin' in der Leiste, ist das Ziel ein Monster/NPC am Weg", "cond": {"type": "VAR", "varName": "rounds", "op": ">=", "value": 2}, "body": [{"type": "IF", "ms": 50, "cond": {"type": "VAR", "varName": "metinok", "op": "==", "value": 0}, "body": [{"type": "IF", "ms": 50, "note": "Metin noch zu sehen?", "cond": {"type": "GLOW", "threshold": 0.0009, "region": {"x": 0.08, "y": 0.2, "w": 0.84, "h": 0.55}, "text": "Metin"}, "body": [{"type": "LOG", "text": "Ziel ist (noch) kein Metin - Metin erneut antippen"}, {"type": "TAP_IMAGE", "cond": {"type": "GLOW", "region": {"x": 0.08, "y": 0.2, "w": 0.84, "h": 0.55}, "threshold": 0.0009, "text": "Metin"}, "timeoutMs": 1000, "value": 0, "count": 2, "ms": 500, "note": "Steht still: Metin erneut doppelt antippen"}, {"type": "WAIT", "ms": 400}]}]}]}, {"type": "ADD_VAR", "name": "fr2", "value": 1}, {"type": "IF", "cond": {"type": "VAR", "varName": "fr2", "op": ">=", "value": 45}, "ms": 30, "note": "Kampf dauert viel zu lange (ca. 2 Min)", "body": [{"type": "LOG", "text": "Kampf dauert zu lange - weiter"}, {"type": "SET_VAR", "name": "ziel", "value": 0}, {"type": "SET_VAR", "name": "ghost", "value": 2}]}, {"type": "CALL", "text": "@M2 Inventar voll pruefen", "ms": 30}]}, {"type": "WAIT", "ms": 400, "note": "Leiste weg? Kurz warten und nochmal pruefen"}, {"type": "CALL", "text": "@M2 Ziel pruefen", "ms": 100}, {"type": "IF", "cond": {"type": "VAR", "varName": "ziel", "op": "==", "value": 0}, "ms": 50, "body": [{"type": "WAIT", "ms": 400}, {"type": "CALL", "text": "@M2 Ziel pruefen", "ms": 100}, {"type": "IF", "cond": {"type": "VAR", "varName": "ziel", "op": "==", "value": 0}, "ms": 50, "note": "zweimal weg = Metin wirklich tot", "body": [{"type": "IF", "cond": {"type": "GLOW", "threshold": 0.0009, "region": {"x": 0.08, "y": 0.2, "w": 0.84, "h": 0.55}, "text": "Metin"}, "ms": 80, "note": "Leiste weg, aber Metin noch im Bild?", "body": [{"type": "ADD_VAR", "name": "ghost", "value": 1}, {"type": "LOG", "text": "Leiste weg, Metin noch sichtbar - neu anklicken"}, {"type": "IF", "cond": {"type": "VAR", "varName": "ghost", "op": ">=", "value": 3}, "ms": 30, "note": "3x vergeblich: als tot werten", "body": [{"type": "BREAK"}]}, {"type": "TAP_IMAGE", "cond": {"type": "GLOW", "threshold": 0.0009, "region": {"x": 0.08, "y": 0.2, "w": 0.84, "h": 0.55}, "text": "Metin"}, "timeoutMs": 1200, "value": 0, "count": 2, "ms": 600, "note": "Metin erneut doppelt antippen"}, {"type": "WAIT", "ms": 600}, {"type": "CALL", "text": "@M2 Ziel pruefen", "ms": 100}], "elseBody": [{"type": "BREAK"}]}]}]}, {"type": "LOG", "text": "Leiste wieder da - Kampf geht weiter"}]}, {"type": "IF", "cond": {"type": "VAR", "varName": "metinok", "op": "==", "value": 1}, "ms": 50, "note": "War es wirklich der Metin?", "body": [{"type": "LOG", "text": "Metin tot"}, {"type": "WAIT", "ms": 700, "note": "Beute faellt erst kurz nach dem Tod"}, {"type": "SET_VAR", "name": "gekillt", "value": 1}, {"type": "BREAK"}], "elseBody": [{"type": "LOG", "text": "Nur ein Monster erledigt (Ziel war kein Metin) - Metin erneut angreifen"}]}], "elseBody": [{"type": "LOG", "text": "Kein Kampf - Kamera bewegen und neu versuchen"}]}]}]}, {"name": "M2 Metin Beute", "module": true, "description": "Alles, was seit 'Texte merken' neu am Boden aufgetaucht ist (Yang, Items), anlaufen und schnell aufheben (6 Tipps je Fund). Max. 6. Ohne neue Texte passiert nichts. Ignoriert den eigenen Namen (Held ...), Lv-Anzeigen und Meldungen wie 'Yang 123'. Nur der Bodenbereich (unter der Bildmitte) wird beachtet, damit schwebende Schadenszahlen und Chat nicht angetippt werden.", "steps": [{"type": "CALL", "text": "@M2 Wiederbeleben", "ms": 50, "note": "Tot? Erst wiederbeleben, sonst wird 'Im Dorf wiederbeleben' als Beute angetippt"}, {"type": "CALL", "text": "@M2 Heilen", "ms": 50}, {"type": "CALL", "text": "@M2 Inventar voll pruefen", "ms": 30}, {"type": "TAP_NEW", "cond": {"type": "TEXT", "text": "lv,ly,lu,held,heid,schlac,metin,hungrig,wolf,keiler,alpha,grauwolf", "region": {"x": 0.12, "y": 0.4, "w": 0.76, "h": 0.37}}, "x": 0.692, "y": 0.631, "value": 10, "count": 6, "ms": 900, "note": "Uebriges anlaufen und aufheben"}, {"type": "CALL", "text": "@M2 Inventar voll pruefen", "ms": 30}]}, {"name": "M2 Runde", "module": true, "description": "Eine Runde: Metin suchen, wenn einer da ist toeten, danach einsammeln. Wird vor dem ersten Kanalwechsel und nach jedem Wechsel ausgefuehrt.", "steps": [{"type": "CALL", "text": "@M2 Wiederbeleben", "ms": 50}, {"type": "CALL", "text": "@M2 Heilen", "ms": 50}, {"type": "CALL", "text": "@M2 Metin suchen", "ms": 200}, {"type": "CALL", "text": "@M2 Chat schliessen", "ms": 50}, {"type": "LOOP", "count": 3, "ms": 50, "note": "Metin unter Chat/Knopf: freistellen und Kamera zur Ruhe kommen lassen", "body": [{"type": "IF", "cond": {"type": "GLOW", "threshold": 0.0009, "region": {"x": 0.08, "y": 0.2, "w": 0.84, "h": 0.55}, "text": "Metin"}, "ms": 50, "body": [{"type": "BREAK"}], "elseBody": [{"type": "IF", "cond": {"type": "VAR", "varName": "blk", "op": "==", "value": 1}, "ms": 50, "body": [{"type": "CALL", "text": "@M2 Metin freistellen", "ms": 100}, {"type": "WAIT", "ms": 700}], "elseBody": [{"type": "BREAK"}]}]}]}, {"type": "IF", "cond": {"type": "GLOW", "region": {"x": 0.08, "y": 0.2, "w": 0.84, "h": 0.55}, "threshold": 0.0009, "text": "Metin"}, "body": [{"type": "SET_VAR", "name": "leer", "value": 0}, {"type": "IF", "cond": {"type": "VAR", "varName": "mount", "op": "==", "value": 0}, "ms": 100, "note": "Nur bei gefundenem Metin: Skills + aufsitzen", "body": [{"type": "CALL", "text": "@M2 Aufsitzen", "ms": 300}, {"type": "SET_VAR", "name": "mount", "value": 1}]}, {"type": "SET_VAR", "name": "gekillt", "value": 0}, {"type": "SNAP_TEXT", "cond": {"type": "GLOW", "region": {"x": 0.08, "y": 0.2, "w": 0.84, "h": 0.55}, "threshold": 0.0009, "text": "Metin"}, "note": "Vorher Texte merken"}, {"type": "CALL", "text": "@M2 Metin toeten", "ms": 300}, {"type": "IF", "note": "Nur nach erfolgreichem Kill", "ms": 100, "cond": {"type": "VAR", "varName": "gekillt", "op": "==", "value": 1}, "body": [{"type": "CALL", "text": "@M2 Metin Beute", "ms": 300}, {"type": "ADD_VAR", "name": "dirty", "value": 1}]}], "ms": 150, "note": "Metin da?", "elseBody": [{"type": "LOG", "text": "Kein Metin gefunden - weiter zum naechsten Kanal"}, {"type": "ADD_VAR", "name": "leer", "value": 1}, {"type": "IF", "cond": {"type": "VAR", "varName": "leer", "op": ">=", "value": 12}, "ms": 50, "note": "12 Kanaele in Folge ohne Metin = irgendwas stimmt nicht", "body": [{"type": "LOG", "text": "12 Kanaele ohne Metin - vermutlich im Dorf oder verirrt - Lauf beendet"}, {"type": "STOP"}]}]}]}, {"name": "M2 Kanal wechseln", "module": true, "description": "Findet Zahnrad und Fenster-X per Bild und die Kanalzeile per Text, unabhaengig von der Position der Liste. Keine festen Koordinaten. Bleibt die Kanalliste offen (z.B. beim Wechsel in den aktuellen Kanal), wird sie bis zu 3 Mal geschlossen. Wartet nach dem Wechsel, bis das Ladebild (Live-Support-Knopf) weg ist.", "steps": [{"type": "IF", "cond": {"type": "IMAGE", "template": "asset:win_close", "threshold": 0.7, "region": {"x": 0.6, "y": 0.0, "w": 0.4, "h": 0.7}}, "ms": 150, "note": "Offenes Fenster/Liste zuerst schliessen", "body": [{"type": "TAP_IMAGE", "cond": {"type": "IMAGE", "template": "asset:win_close", "threshold": 0.7, "region": {"x": 0.6, "y": 0.0, "w": 0.4, "h": 0.7}}, "timeoutMs": 1500, "ms": 600, "note": "X per Bild"}]}, {"type": "TAP_IMAGE", "cond": {"type": "IMAGE", "template": "asset:hud_gear", "threshold": 0.75, "region": {"x": 0.68, "y": 0.04, "w": 0.3, "h": 0.22}}, "timeoutMs": 3000, "ms": 900, "note": "Zahnrad per Bild"}, {"type": "TAP_IMAGE", "cond": {"type": "TEXT", "text": "Kanal", "region": {"x": 0.3, "y": 0.4, "w": 0.4, "h": 0.4}}, "timeoutMs": 3000, "ms": 900, "note": "'Kanal aendern' im Menue (Text)"}, {"type": "WAIT_COND", "cond": {"type": "TEXT", "text": "Kanäle", "region": {"x": 0.6, "y": 0.0, "w": 0.4, "h": 0.85}}, "timeoutMs": 3000, "ms": 300, "note": "Kanalliste offen?"}, {"type": "IF", "cond": {"type": "VAR", "varName": "kanal", "op": "==", "value": 1}, "ms": 100, "note": "kanal = 1?", "body": [{"type": "TAP_IMAGE", "cond": {"type": "TEXT", "text": "Kanal 1", "region": {"x": 0.6, "y": 0.0, "w": 0.4, "h": 0.85}}, "timeoutMs": 2000, "ms": 500, "note": "Zeile 'Kanal 1' per Text, egal wo die Liste steht"}]}, {"type": "IF", "cond": {"type": "VAR", "varName": "kanal", "op": "==", "value": 2}, "ms": 100, "note": "kanal = 2?", "body": [{"type": "TAP_IMAGE", "cond": {"type": "TEXT", "text": "Kanal 2", "region": {"x": 0.6, "y": 0.0, "w": 0.4, "h": 0.85}}, "timeoutMs": 2000, "ms": 500, "note": "Zeile 'Kanal 2' per Text, egal wo die Liste steht"}]}, {"type": "IF", "cond": {"type": "VAR", "varName": "kanal", "op": "==", "value": 3}, "ms": 100, "note": "kanal = 3?", "body": [{"type": "TAP_IMAGE", "cond": {"type": "TEXT", "text": "Kanal 3", "region": {"x": 0.6, "y": 0.0, "w": 0.4, "h": 0.85}}, "timeoutMs": 2000, "ms": 500, "note": "Zeile 'Kanal 3' per Text, egal wo die Liste steht"}]}, {"type": "IF", "cond": {"type": "VAR", "varName": "kanal", "op": "==", "value": 4}, "ms": 100, "note": "kanal = 4?", "body": [{"type": "TAP_IMAGE", "cond": {"type": "TEXT", "text": "Kanal 4", "region": {"x": 0.6, "y": 0.0, "w": 0.4, "h": 0.85}}, "timeoutMs": 2000, "ms": 500, "note": "Zeile 'Kanal 4' per Text, egal wo die Liste steht"}]}, {"type": "IF", "cond": {"type": "VAR", "varName": "kanal", "op": "==", "value": 5}, "ms": 100, "note": "kanal = 5?", "body": [{"type": "TAP_IMAGE", "cond": {"type": "TEXT", "text": "Kanal 5", "region": {"x": 0.6, "y": 0.0, "w": 0.4, "h": 0.85}}, "timeoutMs": 2000, "ms": 500, "note": "Zeile 'Kanal 5' per Text, egal wo die Liste steht"}]}, {"type": "IF", "cond": {"type": "VAR", "varName": "kanal", "op": "==", "value": 6}, "ms": 100, "note": "kanal = 6?", "body": [{"type": "TAP_IMAGE", "cond": {"type": "TEXT", "text": "Kanal 6", "region": {"x": 0.6, "y": 0.0, "w": 0.4, "h": 0.85}}, "timeoutMs": 2000, "ms": 500, "note": "Zeile 'Kanal 6' per Text, egal wo die Liste steht"}]}, {"type": "WAIT", "ms": 800, "note": "Kurz warten"}, {"type": "SET_VAR", "name": "ladewait", "value": 0, "note": "Zaehler fuer die Wartezeit aufs Ladebild"}, {"type": "WHILE", "cond": {"type": "TEXT", "text": "Live-Support", "region": {"x": 0, "y": 0, "w": 1, "h": 1}, "negate": true}, "value": 14, "ms": 100, "note": "Ladebild abwarten: erst muss es erscheinen (Server braucht einen Moment)", "body": [{"type": "ADD_VAR", "name": "ladewait", "value": 1}, {"type": "IF", "note": "Liste zu und ca. 3 s kein Ladebild: Wechsel war schon fertig", "ms": 50, "cond": {"type": "VAR", "varName": "ladewait", "op": ">=", "value": 6}, "body": [{"type": "IF", "ms": 50, "cond": {"type": "TEXT", "text": "Kanäle", "region": {"x": 0, "y": 0, "w": 1, "h": 1}, "negate": true}, "body": [{"type": "BREAK"}]}]}, {"type": "WAIT", "ms": 500}]}, {"type": "WHILE", "cond": {"type": "TEXT", "text": "Live-Support", "region": {"x": 0, "y": 0, "w": 1, "h": 1}}, "value": 30, "ms": 100, "note": "Ladebild abwarten", "body": [{"type": "WAIT", "ms": 500}]}, {"type": "WAIT", "ms": 900, "note": "Spiel ist wieder da"}, {"type": "WHILE", "cond": {"type": "TEXT", "text": "Live-Support", "region": {"x": 0, "y": 0, "w": 1, "h": 1}}, "value": 30, "ms": 100, "note": "Nochmal pruefen (Ladebild kann kurz flackern)", "body": [{"type": "WAIT", "ms": 500}]}, {"type": "WAIT", "ms": 700, "note": "Namensschilder brauchen einen Moment nach dem Laden"}, {"type": "LOOP", "count": 3, "note": "Liste schliessen (auch wenn man schon im Kanal ist)", "body": [{"type": "IF", "cond": {"type": "TEXT", "text": "Kanäle", "region": {"x": 0.6, "y": 0.0, "w": 0.4, "h": 0.85}}, "ms": 100, "note": "Liste noch offen?", "body": [{"type": "IF", "cond": {"type": "IMAGE", "template": "asset:win_close", "threshold": 0.7, "region": {"x": 0.6, "y": 0.0, "w": 0.4, "h": 0.7}}, "ms": 100, "note": "X per Bild", "body": [{"type": "TAP_IMAGE", "cond": {"type": "IMAGE", "template": "asset:win_close", "threshold": 0.7, "region": {"x": 0.6, "y": 0.0, "w": 0.4, "h": 0.7}}, "timeoutMs": 1500, "ms": 700, "note": "X per Bild"}], "elseBody": [{"type": "TAP_IMAGE", "cond": {"type": "TEXT", "text": "Kanäle", "region": {"x": 0.6, "y": 0.0, "w": 0.4, "h": 0.85}}, "text": "x0.965", "timeoutMs": 1500, "ms": 700, "note": "X in der Zeile der Ueberschrift (Ersatz)"}]}], "elseBody": [{"type": "BREAK"}]}]}, {"type": "LOG", "text": "Kanalwechsel versucht"}, {"type": "CALL", "text": "@M2 Wiederbeleben", "ms": 50}, {"type": "CALL", "text": "@M2 Heilen", "ms": 50}]}, {"name": "M2 Inventar aufraeumen", "module": true, "description": "Oeffnet das Inventar, raeumt Tab II auf (Schritt 'Inventar aufraeumen': belegte Plaetze per Helligkeit erkannt, Name im Popup per Text; nur Items der Behalten-Liste bleiben) und schliesst es. Behalten-Liste im Flyover bearbeitbar. Vor dem Kanalwechsel aufrufen.", "steps": [{"type": "CALL", "text": "@M2 Fenster schliessen", "ms": 300}, {"type": "IF", "cond": {"type": "TEXT", "text": "Inventar", "region": {"x": 0.55, "y": 0.04, "w": 0.45, "h": 0.34}, "negate": true}, "ms": 100, "note": "Inventar zu?", "body": [{"type": "TAP", "x": 0.818, "y": 0.061, "ms": 1300, "note": "Truhe (Inventar) oben rechts - fester HUD-Platz"}]}, {"type": "INV_CLEAN", "ms": 300, "note": "Tab II aufraeumen"}]}, {"name": "M2 Stillstand pruefen", "module": true, "description": "Im Kampf: sinkt die Lebens-% des Metins nicht (hpa == hpb) und bewegt sich nichts, steht die Figur still -> erst Angriff druecken, danach den Metin neu doppelt anklicken.", "steps": [{"type": "IF", "cond": {"type": "VAR", "varName": "hpb", "op": "==", "value": 0, "text": "hpa"}, "ms": 50, "note": "Leben unveraendert?", "body": [{"type": "IF", "cond": {"type": "MOTION", "threshold": 0.1, "region": {"x": 0.2, "y": 0.2, "w": 0.6, "h": 0.5}}, "ms": 100, "note": "Figur bewegt sich?", "body": [{"type": "SET_VAR", "name": "stall", "value": 0}], "elseBody": [{"type": "ADD_VAR", "name": "stall", "value": 1}]}], "elseBody": [{"type": "SET_VAR", "name": "stall", "value": 0}]}, {"type": "IF", "cond": {"type": "VAR", "varName": "stall", "op": "==", "value": 3}, "ms": 50, "note": "3x unveraendert", "body": [{"type": "LOG", "text": "Figur steht still - Angriff druecken"}, {"type": "TAP", "x": 0.916, "y": 0.79, "ms": 600, "note": "Angriff"}]}, {"type": "IF", "cond": {"type": "VAR", "varName": "stall", "op": "==", "value": 5}, "ms": 50, "note": "5x unveraendert", "body": [{"type": "LOG", "text": "Immer noch Stillstand - Metin neu anklicken"}, {"type": "TAP_IMAGE", "cond": {"type": "GLOW", "region": {"x": 0.08, "y": 0.2, "w": 0.84, "h": 0.55}, "threshold": 0.0009, "text": "Metin"}, "timeoutMs": 1500, "value": 0, "count": 2, "ms": 700, "note": "Metin erneut doppelt antippen"}, {"type": "SET_VAR", "name": "stall", "value": 0}]}]}, {"name": "M2 Metin freistellen", "module": true, "description": "Der Metin liegt unter Chat, Knoepfen oder am Bildrand (blk = 1). Statt die Kamera zu raten, laeuft die Figur mit dem Joystick in Richtung des Metins (Richtung aus seiner Lage im Bild, blkx/blky), bis er frei antippbar ist. Bis zu 5 Schritte a ca. 1 s, nach jedem Schritt wird neu geschaut.", "steps": [{"type": "LOOP", "count": 5, "note": "In kleinen Schritten auf den Metin zulaufen", "body": [{"type": "LOG", "text": "Metin liegt unter Bedienelement/Rand - Richtung Metin laufen"}, {"type": "SWIPE", "text": "joy", "holdMs": 1000, "ms": 300, "note": "Joystick Richtung Metin (Ziel aus blkx/blky)"}, {"type": "IF", "cond": {"type": "GLOW", "threshold": 0.0009, "region": {"x": 0.02, "y": 0.1, "w": 0.96, "h": 0.6}, "text": "Metin"}, "ms": 100, "note": "Metin jetzt frei antippbar?", "body": [{"type": "LOG", "text": "Metin frei"}, {"type": "BREAK"}]}, {"type": "IF", "cond": {"type": "VAR", "varName": "blk", "op": "==", "value": 0}, "ms": 30, "note": "Metin nicht mehr im Bild: abbrechen", "body": [{"type": "BREAK"}]}]}]}, {"name": "M2 Wegtreten", "module": true, "description": "Die Figur steht zu dicht am Metin (Doppeltipp zeigt keine Wirkung): kurz mit dem Joystick ein kleines Stueck zurueck laufen.", "steps": [{"type": "LOG", "text": "Zu dicht am Metin - kleines Stueck weglaufen"}, {"type": "SWIPE", "x": 0.13, "y": 0.727, "x2": 0.13, "y2": 0.85, "holdMs": 600, "ms": 500, "note": "Joystick nach unten (weg vom Metin)"}, {"type": "WAIT", "ms": 400}]}, {"name": "M2 Ziel ist Metin", "module": true, "description": "Im Kampf: steht in der Ziel-Leiste 'Metin' (auch bei kleinen Lesefehlern), wird metinok = 1. Nach 6 Kampfrunden (ca. 18 s) gilt das Ziel ebenfalls als Metin (Monster sterben viel schneller). So wird ein Monster neben dem Stein nicht fuer den Metin gehalten.", "steps": [{"type": "ADD_VAR", "name": "rounds", "value": 1}, {"type": "IF", "cond": {"type": "VAR", "varName": "rounds", "op": ">=", "value": 6}, "ms": 30, "body": [{"type": "SET_VAR", "name": "metinok", "value": 1}]}, {"type": "IF", "cond": {"type": "TEXT", "text": "etin", "region": {"x": 0.3, "y": 0.0, "w": 0.4, "h": 0.16}}, "ms": 50, "body": [{"type": "SET_VAR", "name": "metinok", "value": 1}], "elseBody": [{"type": "IF", "cond": {"type": "TEXT", "text": "Meti", "region": {"x": 0.3, "y": 0.0, "w": 0.4, "h": 0.16}}, "ms": 50, "body": [{"type": "SET_VAR", "name": "metinok", "value": 1}], "elseBody": [{"type": "IF", "cond": {"type": "TEXT", "text": "tin d", "region": {"x": 0.3, "y": 0.0, "w": 0.4, "h": 0.16}}, "ms": 50, "body": [{"type": "SET_VAR", "name": "metinok", "value": 1}]}]}]}]}, {"name": "M2 Chat schliessen", "module": true, "description": "Ist der Chat aufgegangen (Eingabefeld 'Text eingeben' unten sichtbar), wird er mit dem X oben rechts am Chat-Fenster geschlossen. Das X liegt ueber dem Sattel-Knopf.", "steps": [{"type": "LOOP", "count": 2, "body": [{"type": "IF", "cond": {"type": "TEXT", "text": "eingeben", "region": {"x": 0.18, "y": 0.92, "w": 0.52, "h": 0.08}}, "ms": 50, "note": "Chat offen?", "body": [{"type": "LOG", "text": "Chat ist offen - schliessen"}, {"type": "TAP", "x": 0.617, "y": 0.622, "ms": 600, "note": "X oben rechts am Chat (liegt ueber dem Sattel-Knopf)"}], "elseBody": [{"type": "BREAK"}]}]}]}, {"name": "M2 Inventar voll pruefen", "module": true, "description": "Steht oben die rote Meldung 'Inventar ist voll', wird dirty auf 9 gesetzt: dann wird vor dem naechsten Hoppen auf jeden Fall aufgeraeumt (unabhaengig von cleanEvery).", "steps": [{"type": "IF", "cond": {"type": "TEXT", "text": "ist voll", "region": {"x": 0.25, "y": 0.04, "w": 0.5, "h": 0.14}}, "ms": 30, "body": [{"type": "SET_VAR", "name": "dirty", "value": 9}, {"type": "LOG", "text": "Meldung 'Inventar ist voll' - wird vor dem Hoppen aufgeraeumt"}], "elseBody": [{"type": "IF", "cond": {"type": "TEXT", "text": "Inventar ist", "region": {"x": 0.25, "y": 0.04, "w": 0.5, "h": 0.14}}, "ms": 30, "body": [{"type": "SET_VAR", "name": "dirty", "value": 9}, {"type": "LOG", "text": "Meldung 'Inventar ist voll' - wird vor dem Hoppen aufgeraeumt"}]}]}]}, {"name": "M2 Wiederbeleben", "module": true, "description": "Gestorben? Dann immer 'Hier wiederbeleben' (nie im Dorf). Der Knopf wird erst nach einer Wartezeit (ca. 25-30 s) aktiv, deshalb wird bis zu 14x im Abstand von ca. 3,5 s getippt, bis das Fenster weg ist.", "steps": [{"type": "LOOP", "count": 14, "note": "Bis das Tot-Fenster weg ist (der Knopf 'Hier wiederbeleben' geht erst nach ca. 25-30 s, bis dahin bewirkt der Tipp nichts)", "body": [{"type": "IF", "ms": 50, "note": "Tot-Fenster da?", "cond": {"type": "TEXT", "text": "beleb", "region": {"x": 0.28, "y": 0.55, "w": 0.46, "h": 0.14}}, "body": [{"type": "LOG", "text": "Gestorben - hier wiederbeleben"}, {"type": "TAP", "x": 0.581, "y": 0.623, "ms": 900, "note": "Hier wiederbeleben"}, {"type": "WAIT", "ms": 2500}, {"type": "SET_VAR", "name": "metinok", "value": 0}, {"type": "SET_VAR", "name": "ziel", "value": 0}], "elseBody": [{"type": "BREAK"}]}]}]}, {"name": "M2 Heilen", "module": true, "description": "Trinkt einen Heiltrank (Schnellleiste, 2. Reihe, Platz 4). Wird in jeder Kampfrunde (ca. alle 3-4 s) gedrueckt; bei vollen Lebenspunkten verbraucht das Spiel keinen Trank.", "steps": [{"type": "TAP", "x": 0.786, "y": 0.773, "ms": 150, "note": "Heiltrank"}]}], "flow": {"name": "Metius2: Metin-Farm (alle Kanaele)", "targetPackage": "com.EyaGameStudio.Metius2Global", "maxRuntimeSec": 0, "description": "Endlos: Kanal 1 bis 6. Pro Kanal einmal rundherum schauen, bis das rote Namensschild 'Metin der ...' sichtbar ist (Bild-Erkennung, unabhaengig von Aura-Farbe und Entfernung), erst dann aufsitzen/Skills, Stein doppelt anklicken bis er stirbt, Beute aufheben, nach einem Kill vor dem Wechsel das Inventar aufraeumen.", "steps": [{"type": "CALL", "text": "@M2 Fenster schliessen", "ms": 300}, {"type": "CALL", "text": "@M2 Kamera ausrichten", "ms": 300}, {"type": "LOG", "text": "Erst hier schauen, bevor gehoppt wird"}, {"type": "SET_VAR", "name": "skills", "value": 2, "note": "Anzahl Skills des Charakters (1 = nur Skill 2, 2 = beide)"}, {"type": "SET_VAR", "name": "cleanEvery", "value": 2, "note": "Inventar nur jeden 2. Kill aufraeumen (1 = jedes Mal)"}, {"type": "SET_VAR", "name": "leer", "value": 0}, {"type": "SET_VAR", "name": "dirty", "value": 0}, {"type": "SET_VAR", "name": "mount", "value": 1, "note": "Start: Figur sitzt schon auf"}, {"type": "CALL", "text": "@M2 Runde", "ms": 300}, {"type": "SET_VAR", "name": "kanal", "value": 0, "note": "Aktuellen Kanal aus der Anzeige lesen"}, {"type": "IF", "cond": {"type": "TEXT", "text": "Kanal 1", "region": {"x": 0.8, "y": 0.28, "w": 0.2, "h": 0.14}}, "ms": 100, "note": "Anzeige 'Kanal 1'?", "body": [{"type": "SET_VAR", "name": "kanal", "value": 1}, {"type": "LOG", "text": "Start in Kanal 1"}]}, {"type": "IF", "cond": {"type": "TEXT", "text": "Kanal 2", "region": {"x": 0.8, "y": 0.28, "w": 0.2, "h": 0.14}}, "ms": 100, "note": "Anzeige 'Kanal 2'?", "body": [{"type": "SET_VAR", "name": "kanal", "value": 2}, {"type": "LOG", "text": "Start in Kanal 2"}]}, {"type": "IF", "cond": {"type": "TEXT", "text": "Kanal 3", "region": {"x": 0.8, "y": 0.28, "w": 0.2, "h": 0.14}}, "ms": 100, "note": "Anzeige 'Kanal 3'?", "body": [{"type": "SET_VAR", "name": "kanal", "value": 3}, {"type": "LOG", "text": "Start in Kanal 3"}]}, {"type": "IF", "cond": {"type": "TEXT", "text": "Kanal 4", "region": {"x": 0.8, "y": 0.28, "w": 0.2, "h": 0.14}}, "ms": 100, "note": "Anzeige 'Kanal 4'?", "body": [{"type": "SET_VAR", "name": "kanal", "value": 4}, {"type": "LOG", "text": "Start in Kanal 4"}]}, {"type": "IF", "cond": {"type": "TEXT", "text": "Kanal 5", "region": {"x": 0.8, "y": 0.28, "w": 0.2, "h": 0.14}}, "ms": 100, "note": "Anzeige 'Kanal 5'?", "body": [{"type": "SET_VAR", "name": "kanal", "value": 5}, {"type": "LOG", "text": "Start in Kanal 5"}]}, {"type": "IF", "cond": {"type": "TEXT", "text": "Kanal 6", "region": {"x": 0.8, "y": 0.28, "w": 0.2, "h": 0.14}}, "ms": 100, "note": "Anzeige 'Kanal 6'?", "body": [{"type": "SET_VAR", "name": "kanal", "value": 6}, {"type": "LOG", "text": "Start in Kanal 6"}]}, {"type": "LOOP", "count": 0, "note": "Endlos", "body": [{"type": "LOOP", "count": 6, "note": "Kanal 1 bis 6", "body": [{"type": "ADD_VAR", "name": "kanal", "value": 1}, {"type": "IF", "cond": {"type": "VAR", "varName": "kanal", "op": "==", "value": 7}, "ms": 100, "note": "Nach Kanal 6 wieder Kanal 1", "body": [{"type": "SET_VAR", "name": "kanal", "value": 1}]}, {"type": "LOG", "text": "Kanal {kanal}"}, {"type": "IF", "cond": {"type": "VAR", "varName": "dirty", "op": ">=", "value": 0, "text": "cleanEvery"}, "ms": 100, "note": "Aufraeumen alle N Kills (cleanEvery)", "body": [{"type": "CALL", "text": "@M2 Inventar aufraeumen", "ms": 300}, {"type": "SET_VAR", "name": "dirty", "value": 0}]}, {"type": "CALL", "text": "@M2 Kanal wechseln", "ms": 300}, {"type": "SET_VAR", "name": "mount", "value": 0, "note": "Nach dem Wechsel abgesessen - erst aufsitzen, wenn ein Metin gefunden ist"}, {"type": "CALL", "text": "@M2 Kamera ausrichten", "ms": 300}, {"type": "CALL", "text": "@M2 Runde", "ms": 300}]}]}]}}""")
    )

    fun create(t: Tpl): Script? = runCatching {
        val root = Store.json.parseToJsonElement(t.json).jsonObject
        val existing = Store.scripts.value.filter { it.module }.associateBy { it.name }
        // gleicher Name = vorhandenen Baustein aktualisieren (bestehende Flows nutzen so automatisch die neue Version)
        val mods = (root["modules"]?.jsonArray ?: emptyList()).map { e ->
            val sc = Store.json.decodeFromJsonElement<Script>(e)
            sc.copy(id = existing[sc.name]?.id ?: newId(), module = true)
        }
        val ids = mods.associate { it.name to it.id }
        val assets = HashMap<String, String>()
        fun cnd(c: Cond): Cond = if (c.template.startsWith("asset:")) {
            val n = c.template.removePrefix("asset:")
            c.copy(template = assets.getOrPut(n) { Store.templateFromAsset(n) ?: "" })
        } else c
        fun fix(l: List<Step>): List<Step> = l.map {
            it.copy(text = if (it.text.startsWith("@")) ids[it.text.drop(1)] ?: it.text else it.text, cond = cnd(it.cond), body = fix(it.body), elseBody = fix(it.elseBody))
        }
        mods.forEach { Store.save(it.copy(steps = fix(it.steps))) }
        val main = Store.json.decodeFromJsonElement<Script>(root["flow"] ?: root).let { it.copy(id = newId(), steps = fix(it.steps)) }
        Store.save(main); Store.setCurrent(main.id)
        main
    }.getOrNull()
}
