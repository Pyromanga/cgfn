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
  "maxRuntimeSec": 900,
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
            """{"modules": [{"name": "M2 Fenster schliessen", "module": true, "description": "Schliesst Inventar, Ausruestungsfenster und Autojagd-Fenster, falls offen (X oben rechts am Fenster).", "steps": [{"type": "IF", "cond": {"type": "TEXT", "text": "Inventar", "region": {"x": 0.78, "y": 0.1, "w": 0.18, "h": 0.09}}, "body": [{"type": "TAP", "x": 0.968, "y": 0.147, "ms": 700, "note": "Inventar schliessen (X)"}], "ms": 300, "note": "Falls Inventar offen"}, {"type": "IF", "cond": {"type": "TEXT", "text": "Ausr", "region": {"x": 0.54, "y": 0.1, "w": 0.18, "h": 0.09}}, "body": [{"type": "TAP", "x": 0.71, "y": 0.152, "ms": 700, "note": "Ausruestungsfenster schliessen (X)"}], "ms": 300, "note": "Falls Ausruestung offen"}, {"type": "IF", "cond": {"type": "TEXT", "text": "Autojagd", "region": {"x": 0.25, "y": 0.08, "w": 0.12, "h": 0.08}}, "body": [{"type": "TAP", "x": 0.4235, "y": 0.118, "ms": 700, "note": "Autojagd-Fenster schliessen (X)"}], "ms": 300, "note": "Falls Autojagd offen"}, {"type": "WAIT", "ms": 500}]}, {"name": "M2 Kamera ausrichten", "module": true, "description": "Bringt die Kamera in eine mittlere Neigung: erst zweimal ganz nach oben kippen (Anschlag), dann ein Stueck zurueck. Falls die Kamera danach zu flach oder zu steil steht: die Strecke im letzten Wischer aendern.", "steps": [{"type": "SWIPE", "x": 0.5, "y": 0.55, "x2": 0.5, "y2": 0.15, "holdMs": 350, "ms": 400, "note": "Anschlag 1"}, {"type": "SWIPE", "x": 0.5, "y": 0.55, "x2": 0.5, "y2": 0.15, "holdMs": 350, "ms": 400, "note": "Anschlag 2"}, {"type": "SWIPE", "x": 0.5, "y": 0.25, "x2": 0.5, "y2": 0.4, "holdMs": 350, "ms": 500, "note": "Ein Stueck zurueck (mittlere Neigung)"}]}, {"name": "M2 Aufsitzen", "module": true, "description": "Wartet bis der Ladebildschirm weg ist, wirkt beide Skills (Cast-Zeit abwarten) und steigt dann auf. Skill-Plaetze: untere Leiste, 2. Reihe, Platz 1 und 2 (Koordinaten fuer diesen Charakter). ACHTUNG: sitzt man schon auf, steigt man wieder ab.", "steps": [{"type": "WAIT", "ms": 1200, "note": "Ladebild weg"}, {"type": "TAP", "x": 0.596, "y": 0.774, "ms": 2800, "note": "Skill 1 wirken"}, {"type": "TAP", "x": 0.659, "y": 0.774, "ms": 2800, "note": "Skill 2 wirken"}, {"type": "TAP", "x": 0.617, "y": 0.631, "ms": 1800, "note": "Sattel (Reittier rufen)"}]}, {"name": "M2 Metin suchen", "module": true, "description": "Dreht die Kamera in 9 kleinen Schwenks (je ca. 22 % Bildbreite = ca. 45 Grad, 8 Schwenks sind eine volle Umdrehung) einmal rundherum und prueft nach jedem Schwenk das ganze Bild. Danach neigt es die Kamera etwas und dreht nochmal (3 Ebenen). Bricht sofort ab, wenn ein Metin gefunden ist.", "steps": [{"type": "LOOP", "count": 3, "note": "3 Neigungen: Horizont, flacher, Boden", "body": [{"type": "LOOP", "count": 9, "note": "Einmal rundherum (8 Schwenks = 360 Grad, +1 Ueberlappung)", "body": [{"type": "IF", "cond": {"type": "GLOW", "threshold": 0.0009, "region": {"x": 0.02, "y": 0.1, "w": 0.96, "h": 0.6}, "text": "Metin"}, "ms": 100, "note": "Metin sichtbar?", "body": [{"type": "BREAK"}]}, {"type": "SWIPE", "x": 0.39, "y": 0.3, "x2": 0.61, "y2": 0.3, "holdMs": 250, "ms": 450, "note": "Kamera ein kleines Stueck nach rechts"}]}, {"type": "IF", "cond": {"type": "GLOW", "threshold": 0.0009, "region": {"x": 0.02, "y": 0.1, "w": 0.96, "h": 0.6}, "text": "Metin"}, "ms": 100, "note": "Metin nach dem letzten Schwenk?", "body": [{"type": "BREAK"}]}, {"type": "SWIPE", "x": 0.5, "y": 0.25, "x2": 0.5, "y2": 0.38, "holdMs": 300, "ms": 600, "note": "Kamera ein Stueck neigen (naechste Ebene)"}]}]}, {"name": "M2 Ziel pruefen", "module": true, "description": "Setzt 'ziel' = 1, wenn oben die Ziel-Leiste steht (per Bild, oder ersatzweise per Text 'Metin' im Leistenbereich), sonst 0.", "steps": [{"type": "SET_VAR", "name": "ziel", "value": 0}, {"type": "IF", "cond": {"type": "IMAGE", "template": "asset:target_bar", "threshold": 0.8, "region": {"x": 0.34, "y": 0.0, "w": 0.32, "h": 0.17}}, "ms": 100, "note": "Leiste per Bild?", "body": [{"type": "SET_VAR", "name": "ziel", "value": 1}], "elseBody": [{"type": "IF", "cond": {"type": "TEXT", "text": "Metin", "region": {"x": 0.3, "y": 0.0, "w": 0.4, "h": 0.16}}, "ms": 100, "note": "Leiste per Text?", "body": [{"type": "SET_VAR", "name": "ziel", "value": 1}]}]}]}, {"name": "M2 Metin toeten", "module": true, "description": "Bis zu 4 Versuche: Doppelklick auf den Metin, hinlaufen bis die Ziel-Leiste erscheint, dann Angriff halten bis sie weg ist (setzt 'gekillt' = 1). Klappt ein Versuch nicht, wird die Kamera etwas nach unten (2. Versuch) bzw. nach oben (3./4. Versuch) bewegt und es wird neu getippt. Liegt der Metin unter Joystick/Knoepfen, gilt er als nicht antippbar und die Kamera wird bewegt. Der Angriffsknopf wird nicht gedrueckt (die Figur greift am Metin von selbst an), waehrend des Kampfes wird aber schon der Aufheben-Knopf gespammt.", "steps": [{"type": "SET_VAR", "name": "versuch", "value": 0}, {"type": "LOOP", "count": 4, "note": "Versuche", "body": [{"type": "ADD_VAR", "name": "versuch", "value": 1}, {"type": "IF", "cond": {"type": "VAR", "varName": "versuch", "op": "==", "value": 2}, "ms": 100, "note": "2. Versuch: Kamera etwas nach unten", "body": [{"type": "SWIPE", "x": 0.5, "y": 0.3, "x2": 0.5, "y2": 0.42, "holdMs": 300, "ms": 700, "note": "Kamera nach unten"}]}, {"type": "IF", "cond": {"type": "VAR", "varName": "versuch", "op": "==", "value": 3}, "ms": 100, "note": "3. Versuch: Kamera nach oben", "body": [{"type": "SWIPE", "x": 0.5, "y": 0.45, "x2": 0.5, "y2": 0.22, "holdMs": 300, "ms": 700, "note": "Kamera nach oben"}]}, {"type": "IF", "cond": {"type": "VAR", "varName": "versuch", "op": "==", "value": 4}, "ms": 100, "note": "4. Versuch: Kamera weiter nach oben", "body": [{"type": "SWIPE", "x": 0.5, "y": 0.45, "x2": 0.5, "y2": 0.22, "holdMs": 300, "ms": 700, "note": "Kamera noch weiter nach oben"}]}, {"type": "TAP_IMAGE", "cond": {"type": "GLOW", "region": {"x": 0.08, "y": 0.2, "w": 0.84, "h": 0.55}, "threshold": 0.0009, "text": "Metin"}, "timeoutMs": 2000, "value": 0, "count": 2, "ms": 700, "note": "Doppelklick auf den Metin"}, {"type": "CALL", "text": "@M2 Ziel pruefen", "ms": 100}, {"type": "WHILE", "cond": {"type": "VAR", "varName": "ziel", "op": "==", "value": 0}, "value": 12, "ms": 100, "note": "Hinlaufen, bis die Ziel-Leiste erscheint", "body": [{"type": "IF", "cond": {"type": "MOTION", "threshold": 0.1, "region": {"x": 0.2, "y": 0.2, "w": 0.6, "h": 0.5}}, "ms": 150, "note": "Bewegung?", "body": [{"type": "LOG", "text": "Figur laeuft ..."}, {"type": "WAIT", "ms": 500}], "elseBody": [{"type": "IF", "cond": {"type": "GLOW", "region": {"x": 0.08, "y": 0.2, "w": 0.84, "h": 0.55}, "threshold": 0.0009, "text": "Metin"}, "ms": 150, "note": "Metin noch sichtbar?", "body": [{"type": "TAP_IMAGE", "cond": {"type": "GLOW", "region": {"x": 0.08, "y": 0.2, "w": 0.84, "h": 0.55}, "threshold": 0.0009, "text": "Metin"}, "timeoutMs": 1000, "value": 0, "count": 2, "ms": 700, "note": "Steht still: Metin erneut doppelt antippen"}], "elseBody": [{"type": "LOG", "text": "Metin nicht mehr sichtbar"}, {"type": "BREAK"}]}]}, {"type": "CALL", "text": "@M2 Ziel pruefen", "ms": 100}]}, {"type": "IF", "cond": {"type": "VAR", "varName": "ziel", "op": "==", "value": 1}, "ms": 150, "note": "Kampf zustande gekommen?", "body": [{"type": "WHILE", "cond": {"type": "VAR", "varName": "ziel", "op": "==", "value": 1}, "value": 90, "ms": 100, "note": "Kampf: Beute schon einsammeln, solange die Ziel-Leiste sichtbar ist (die Figur greift selbst an)", "body": [{"type": "COMBO", "x": -1, "y": 0, "x2": 0.692, "y2": 0.631, "holdMs": 2400, "count": 16, "ms": 100, "note": "Aufheben-Knopf 16x in 2,4 s"}, {"type": "CALL", "text": "@M2 Ziel pruefen", "ms": 100}]}, {"type": "LOG", "text": "Metin tot"}, {"type": "SET_VAR", "name": "gekillt", "value": 1}, {"type": "BREAK"}], "elseBody": [{"type": "LOG", "text": "Kein Kampf - Kamera bewegen und neu versuchen"}]}]}]}, {"name": "M2 Metin Beute", "module": true, "description": "Alles, was seit 'Texte merken' neu am Boden aufgetaucht ist (Yang, Items), anlaufen und schnell aufheben (6 Tipps je Fund). Max. 6. Ohne neue Texte passiert nichts. Ignoriert den eigenen Namen (Held ...), Lv-Anzeigen und Meldungen wie 'Yang 123'.", "steps": [{"type": "TAP_NEW", "cond": {"type": "TEXT", "text": "lv,ly,lu,held,heid", "region": {"x": 0.12, "y": 0.15, "w": 0.76, "h": 0.62}}, "x": 0.692, "y": 0.631, "value": 10, "count": 6, "ms": 900, "note": "Uebriges anlaufen und aufheben"}]}, {"name": "M2 Runde", "module": true, "description": "Eine Runde: Metin suchen, wenn einer da ist toeten, danach einsammeln. Wird vor dem ersten Kanalwechsel und nach jedem Wechsel ausgefuehrt.", "steps": [{"type": "CALL", "text": "@M2 Metin suchen", "ms": 200}, {"type": "IF", "cond": {"type": "GLOW", "region": {"x": 0.08, "y": 0.2, "w": 0.84, "h": 0.55}, "threshold": 0.0009, "text": "Metin"}, "body": [{"type": "SET_VAR", "name": "gekillt", "value": 0}, {"type": "SNAP_TEXT", "cond": {"type": "GLOW", "region": {"x": 0.08, "y": 0.2, "w": 0.84, "h": 0.55}, "threshold": 0.0009, "text": "Metin"}, "note": "Vorher Texte merken"}, {"type": "CALL", "text": "@M2 Metin toeten", "ms": 300}, {"type": "IF", "note": "Nur nach erfolgreichem Kill", "ms": 100, "cond": {"type": "VAR", "varName": "gekillt", "op": "==", "value": 1}, "body": [{"type": "CALL", "text": "@M2 Metin Beute", "ms": 300}]}], "ms": 150, "note": "Metin da?", "elseBody": [{"type": "LOG", "text": "Kein Metin gefunden - weiter zum naechsten Kanal"}]}]}, {"name": "M2 Kanal wechseln", "module": true, "description": "Findet Zahnrad und Fenster-X per Bild und die Kanalzeile per Text, unabhaengig von der Position der Liste. Keine festen Koordinaten. Bleibt die Kanalliste offen (z.B. beim Wechsel in den aktuellen Kanal), wird sie bis zu 3 Mal geschlossen. Wartet nach dem Wechsel, bis das Ladebild (Live-Support-Knopf) weg ist.", "steps": [{"type": "IF", "cond": {"type": "IMAGE", "template": "asset:win_close", "threshold": 0.7, "region": {"x": 0.6, "y": 0.0, "w": 0.4, "h": 0.7}}, "ms": 150, "note": "Offenes Fenster/Liste zuerst schliessen", "body": [{"type": "TAP_IMAGE", "cond": {"type": "IMAGE", "template": "asset:win_close", "threshold": 0.7, "region": {"x": 0.6, "y": 0.0, "w": 0.4, "h": 0.7}}, "timeoutMs": 1500, "ms": 600, "note": "X per Bild"}]}, {"type": "TAP_IMAGE", "cond": {"type": "IMAGE", "template": "asset:hud_gear", "threshold": 0.75, "region": {"x": 0.68, "y": 0.04, "w": 0.3, "h": 0.22}}, "timeoutMs": 3000, "ms": 900, "note": "Zahnrad per Bild"}, {"type": "TAP_IMAGE", "cond": {"type": "TEXT", "text": "Kanal", "region": {"x": 0.3, "y": 0.4, "w": 0.4, "h": 0.4}}, "timeoutMs": 3000, "ms": 900, "note": "'Kanal aendern' im Menue (Text)"}, {"type": "WAIT_COND", "cond": {"type": "TEXT", "text": "Kanäle", "region": {"x": 0.6, "y": 0.0, "w": 0.4, "h": 0.85}}, "timeoutMs": 3000, "ms": 300, "note": "Kanalliste offen?"}, {"type": "IF", "cond": {"type": "VAR", "varName": "kanal", "op": "==", "value": 1}, "ms": 100, "note": "kanal = 1?", "body": [{"type": "TAP_IMAGE", "cond": {"type": "TEXT", "text": "Kanal 1", "region": {"x": 0.6, "y": 0.0, "w": 0.4, "h": 0.85}}, "timeoutMs": 2000, "ms": 500, "note": "Zeile 'Kanal 1' per Text, egal wo die Liste steht"}]}, {"type": "IF", "cond": {"type": "VAR", "varName": "kanal", "op": "==", "value": 2}, "ms": 100, "note": "kanal = 2?", "body": [{"type": "TAP_IMAGE", "cond": {"type": "TEXT", "text": "Kanal 2", "region": {"x": 0.6, "y": 0.0, "w": 0.4, "h": 0.85}}, "timeoutMs": 2000, "ms": 500, "note": "Zeile 'Kanal 2' per Text, egal wo die Liste steht"}]}, {"type": "IF", "cond": {"type": "VAR", "varName": "kanal", "op": "==", "value": 3}, "ms": 100, "note": "kanal = 3?", "body": [{"type": "TAP_IMAGE", "cond": {"type": "TEXT", "text": "Kanal 3", "region": {"x": 0.6, "y": 0.0, "w": 0.4, "h": 0.85}}, "timeoutMs": 2000, "ms": 500, "note": "Zeile 'Kanal 3' per Text, egal wo die Liste steht"}]}, {"type": "IF", "cond": {"type": "VAR", "varName": "kanal", "op": "==", "value": 4}, "ms": 100, "note": "kanal = 4?", "body": [{"type": "TAP_IMAGE", "cond": {"type": "TEXT", "text": "Kanal 4", "region": {"x": 0.6, "y": 0.0, "w": 0.4, "h": 0.85}}, "timeoutMs": 2000, "ms": 500, "note": "Zeile 'Kanal 4' per Text, egal wo die Liste steht"}]}, {"type": "IF", "cond": {"type": "VAR", "varName": "kanal", "op": "==", "value": 5}, "ms": 100, "note": "kanal = 5?", "body": [{"type": "TAP_IMAGE", "cond": {"type": "TEXT", "text": "Kanal 5", "region": {"x": 0.6, "y": 0.0, "w": 0.4, "h": 0.85}}, "timeoutMs": 2000, "ms": 500, "note": "Zeile 'Kanal 5' per Text, egal wo die Liste steht"}]}, {"type": "IF", "cond": {"type": "VAR", "varName": "kanal", "op": "==", "value": 6}, "ms": 100, "note": "kanal = 6?", "body": [{"type": "TAP_IMAGE", "cond": {"type": "TEXT", "text": "Kanal 6", "region": {"x": 0.6, "y": 0.0, "w": 0.4, "h": 0.85}}, "timeoutMs": 2000, "ms": 500, "note": "Zeile 'Kanal 6' per Text, egal wo die Liste steht"}]}, {"type": "WAIT", "ms": 1500, "note": "Kurz warten"}, {"type": "WHILE", "cond": {"type": "TEXT", "text": "Live-Support", "region": {"x": 0, "y": 0, "w": 1, "h": 1}}, "value": 30, "ms": 100, "note": "Ladebild abwarten", "body": [{"type": "WAIT", "ms": 500}]}, {"type": "WAIT", "ms": 900, "note": "Spiel ist wieder da"}, {"type": "LOOP", "count": 3, "note": "Liste schliessen (auch wenn man schon im Kanal ist)", "body": [{"type": "IF", "cond": {"type": "TEXT", "text": "Kanäle", "region": {"x": 0.6, "y": 0.0, "w": 0.4, "h": 0.85}}, "ms": 100, "note": "Liste noch offen?", "body": [{"type": "IF", "cond": {"type": "IMAGE", "template": "asset:win_close", "threshold": 0.7, "region": {"x": 0.6, "y": 0.0, "w": 0.4, "h": 0.7}}, "ms": 100, "note": "X per Bild", "body": [{"type": "TAP_IMAGE", "cond": {"type": "IMAGE", "template": "asset:win_close", "threshold": 0.7, "region": {"x": 0.6, "y": 0.0, "w": 0.4, "h": 0.7}}, "timeoutMs": 1500, "ms": 700, "note": "X per Bild"}], "elseBody": [{"type": "TAP_IMAGE", "cond": {"type": "TEXT", "text": "Kanäle", "region": {"x": 0.6, "y": 0.0, "w": 0.4, "h": 0.85}}, "text": "x0.965", "timeoutMs": 1500, "ms": 700, "note": "X in der Zeile der Ueberschrift (Ersatz)"}]}], "elseBody": [{"type": "BREAK"}]}]}, {"type": "LOG", "text": "Kanalwechsel versucht"}]}, {"name": "M2 Inventar Item", "module": true, "description": "Prueft das geoeffnete Item-Popup: heisst es Kupferohrringe (oder Silberarmband), wird es behalten und das Popup geschlossen; sonst Fallen lassen + Ja.", "steps": [{"type": "WAIT", "ms": 550, "note": "Popup erscheint"}, {"type": "IF", "cond": {"type": "TEXT", "text": "Fallen lassen", "region": {"x": 0.25, "y": 0.55, "w": 0.45, "h": 0.3}}, "ms": 100, "note": "Popup offen (Platz belegt)?", "body": [{"type": "SET_VAR", "name": "behalten", "value": 0}, {"type": "IF", "cond": {"type": "TEXT", "text": "Kupferohrringe", "region": {"x": 0.25, "y": 0.16, "w": 0.4, "h": 0.2}}, "ms": 100, "body": [{"type": "SET_VAR", "name": "behalten", "value": 1}]}, {"type": "IF", "cond": {"type": "TEXT", "text": "Silberarmband", "region": {"x": 0.25, "y": 0.16, "w": 0.4, "h": 0.2}}, "ms": 100, "note": "spaeter evtl. zusaetzlich Bild", "body": [{"type": "SET_VAR", "name": "behalten", "value": 1}]}, {"type": "IF", "cond": {"type": "VAR", "varName": "behalten", "op": "==", "value": 1}, "ms": 100, "note": "behalten?", "body": [{"type": "LOG", "text": "Inventar: Item behalten"}, {"type": "TAP", "x": 0.603, "y": 0.277, "ms": 500, "note": "Popup schliessen (X)"}], "elseBody": [{"type": "TAP_IMAGE", "cond": {"type": "TEXT", "text": "Fallen lassen", "region": {"x": 0.25, "y": 0.55, "w": 0.45, "h": 0.3}}, "timeoutMs": 1500, "ms": 700, "note": "Fallen lassen"}, {"type": "TAP", "x": 0.422, "y": 0.688, "ms": 800, "note": "Ja (Bestaetigung, Dialog ist zentriert)"}, {"type": "LOG", "text": "Inventar: Item gedroppt"}]}]}]}, {"name": "M2 Inventar aufraeumen", "module": true, "description": "Tab II: behaelt nur Kupferohrringe (Silberarmband), alles andere wird fallen gelassen. Plaetze relativ zum Titel 'Inventar' (6x8). Vor dem Kanalwechsel aufrufen, damit gedroppte Items nicht wieder aufgehoben werden.", "steps": [{"type": "CALL", "text": "@M2 Fenster schliessen", "ms": 300}, {"type": "IF", "cond": {"type": "TEXT", "text": "Inventar", "region": {"x": 0.55, "y": 0.04, "w": 0.45, "h": 0.34}, "negate": true}, "ms": 100, "note": "Inventar zu?", "body": [{"type": "TAP_IMAGE", "cond": {"type": "IMAGE", "template": "asset:hud_inventar", "threshold": 0.7, "region": {"x": 0.72, "y": 0.0, "w": 0.25, "h": 0.22}}, "timeoutMs": 3000, "ms": 1000, "note": "Truhe oben rechts"}]}, {"type": "TAP_IMAGE", "cond": {"type": "TEXT", "text": "Inventar", "region": {"x": 0.55, "y": 0.04, "w": 0.45, "h": 0.34}}, "timeoutMs": 2500, "ms": 500, "text": "o-0.0020,0.0560", "note": "Tab II"}, {"type": "LOG", "text": "Inventar aufraeumen (Tab II)"}, {"type": "TAP_IMAGE", "cond": {"type": "TEXT", "text": "Inventar", "region": {"x": 0.55, "y": 0.04, "w": 0.45, "h": 0.34}}, "timeoutMs": 2500, "ms": 350, "text": "o-0.1013,0.1220", "note": "Platz 1/1"}, {"type": "CALL", "text": "@M2 Inventar Item", "ms": 100}, {"type": "TAP_IMAGE", "cond": {"type": "TEXT", "text": "Inventar", "region": {"x": 0.55, "y": 0.04, "w": 0.45, "h": 0.34}}, "timeoutMs": 2500, "ms": 350, "text": "o-0.0627,0.1220", "note": "Platz 2/1"}, {"type": "CALL", "text": "@M2 Inventar Item", "ms": 100}, {"type": "TAP_IMAGE", "cond": {"type": "TEXT", "text": "Inventar", "region": {"x": 0.55, "y": 0.04, "w": 0.45, "h": 0.34}}, "timeoutMs": 2500, "ms": 350, "text": "o-0.0241,0.1220", "note": "Platz 3/1"}, {"type": "CALL", "text": "@M2 Inventar Item", "ms": 100}, {"type": "TAP_IMAGE", "cond": {"type": "TEXT", "text": "Inventar", "region": {"x": 0.55, "y": 0.04, "w": 0.45, "h": 0.34}}, "timeoutMs": 2500, "ms": 350, "text": "o0.0145,0.1220", "note": "Platz 4/1"}, {"type": "CALL", "text": "@M2 Inventar Item", "ms": 100}, {"type": "TAP_IMAGE", "cond": {"type": "TEXT", "text": "Inventar", "region": {"x": 0.55, "y": 0.04, "w": 0.45, "h": 0.34}}, "timeoutMs": 2500, "ms": 350, "text": "o0.0531,0.1220", "note": "Platz 5/1"}, {"type": "CALL", "text": "@M2 Inventar Item", "ms": 100}, {"type": "TAP_IMAGE", "cond": {"type": "TEXT", "text": "Inventar", "region": {"x": 0.55, "y": 0.04, "w": 0.45, "h": 0.34}}, "timeoutMs": 2500, "ms": 350, "text": "o0.0917,0.1220", "note": "Platz 6/1"}, {"type": "CALL", "text": "@M2 Inventar Item", "ms": 100}, {"type": "TAP_IMAGE", "cond": {"type": "TEXT", "text": "Inventar", "region": {"x": 0.55, "y": 0.04, "w": 0.45, "h": 0.34}}, "timeoutMs": 2500, "ms": 350, "text": "o-0.1013,0.2058", "note": "Platz 1/2"}, {"type": "CALL", "text": "@M2 Inventar Item", "ms": 100}, {"type": "TAP_IMAGE", "cond": {"type": "TEXT", "text": "Inventar", "region": {"x": 0.55, "y": 0.04, "w": 0.45, "h": 0.34}}, "timeoutMs": 2500, "ms": 350, "text": "o-0.0627,0.2058", "note": "Platz 2/2"}, {"type": "CALL", "text": "@M2 Inventar Item", "ms": 100}, {"type": "TAP_IMAGE", "cond": {"type": "TEXT", "text": "Inventar", "region": {"x": 0.55, "y": 0.04, "w": 0.45, "h": 0.34}}, "timeoutMs": 2500, "ms": 350, "text": "o-0.0241,0.2058", "note": "Platz 3/2"}, {"type": "CALL", "text": "@M2 Inventar Item", "ms": 100}, {"type": "TAP_IMAGE", "cond": {"type": "TEXT", "text": "Inventar", "region": {"x": 0.55, "y": 0.04, "w": 0.45, "h": 0.34}}, "timeoutMs": 2500, "ms": 350, "text": "o0.0145,0.2058", "note": "Platz 4/2"}, {"type": "CALL", "text": "@M2 Inventar Item", "ms": 100}, {"type": "TAP_IMAGE", "cond": {"type": "TEXT", "text": "Inventar", "region": {"x": 0.55, "y": 0.04, "w": 0.45, "h": 0.34}}, "timeoutMs": 2500, "ms": 350, "text": "o0.0531,0.2058", "note": "Platz 5/2"}, {"type": "CALL", "text": "@M2 Inventar Item", "ms": 100}, {"type": "TAP_IMAGE", "cond": {"type": "TEXT", "text": "Inventar", "region": {"x": 0.55, "y": 0.04, "w": 0.45, "h": 0.34}}, "timeoutMs": 2500, "ms": 350, "text": "o0.0917,0.2058", "note": "Platz 6/2"}, {"type": "CALL", "text": "@M2 Inventar Item", "ms": 100}, {"type": "TAP_IMAGE", "cond": {"type": "TEXT", "text": "Inventar", "region": {"x": 0.55, "y": 0.04, "w": 0.45, "h": 0.34}}, "timeoutMs": 2500, "ms": 350, "text": "o-0.1013,0.2896", "note": "Platz 1/3"}, {"type": "CALL", "text": "@M2 Inventar Item", "ms": 100}, {"type": "TAP_IMAGE", "cond": {"type": "TEXT", "text": "Inventar", "region": {"x": 0.55, "y": 0.04, "w": 0.45, "h": 0.34}}, "timeoutMs": 2500, "ms": 350, "text": "o-0.0627,0.2896", "note": "Platz 2/3"}, {"type": "CALL", "text": "@M2 Inventar Item", "ms": 100}, {"type": "TAP_IMAGE", "cond": {"type": "TEXT", "text": "Inventar", "region": {"x": 0.55, "y": 0.04, "w": 0.45, "h": 0.34}}, "timeoutMs": 2500, "ms": 350, "text": "o-0.0241,0.2896", "note": "Platz 3/3"}, {"type": "CALL", "text": "@M2 Inventar Item", "ms": 100}, {"type": "TAP_IMAGE", "cond": {"type": "TEXT", "text": "Inventar", "region": {"x": 0.55, "y": 0.04, "w": 0.45, "h": 0.34}}, "timeoutMs": 2500, "ms": 350, "text": "o0.0145,0.2896", "note": "Platz 4/3"}, {"type": "CALL", "text": "@M2 Inventar Item", "ms": 100}, {"type": "TAP_IMAGE", "cond": {"type": "TEXT", "text": "Inventar", "region": {"x": 0.55, "y": 0.04, "w": 0.45, "h": 0.34}}, "timeoutMs": 2500, "ms": 350, "text": "o0.0531,0.2896", "note": "Platz 5/3"}, {"type": "CALL", "text": "@M2 Inventar Item", "ms": 100}, {"type": "TAP_IMAGE", "cond": {"type": "TEXT", "text": "Inventar", "region": {"x": 0.55, "y": 0.04, "w": 0.45, "h": 0.34}}, "timeoutMs": 2500, "ms": 350, "text": "o0.0917,0.2896", "note": "Platz 6/3"}, {"type": "CALL", "text": "@M2 Inventar Item", "ms": 100}, {"type": "TAP_IMAGE", "cond": {"type": "TEXT", "text": "Inventar", "region": {"x": 0.55, "y": 0.04, "w": 0.45, "h": 0.34}}, "timeoutMs": 2500, "ms": 350, "text": "o-0.1013,0.3734", "note": "Platz 1/4"}, {"type": "CALL", "text": "@M2 Inventar Item", "ms": 100}, {"type": "TAP_IMAGE", "cond": {"type": "TEXT", "text": "Inventar", "region": {"x": 0.55, "y": 0.04, "w": 0.45, "h": 0.34}}, "timeoutMs": 2500, "ms": 350, "text": "o-0.0627,0.3734", "note": "Platz 2/4"}, {"type": "CALL", "text": "@M2 Inventar Item", "ms": 100}, {"type": "TAP_IMAGE", "cond": {"type": "TEXT", "text": "Inventar", "region": {"x": 0.55, "y": 0.04, "w": 0.45, "h": 0.34}}, "timeoutMs": 2500, "ms": 350, "text": "o-0.0241,0.3734", "note": "Platz 3/4"}, {"type": "CALL", "text": "@M2 Inventar Item", "ms": 100}, {"type": "TAP_IMAGE", "cond": {"type": "TEXT", "text": "Inventar", "region": {"x": 0.55, "y": 0.04, "w": 0.45, "h": 0.34}}, "timeoutMs": 2500, "ms": 350, "text": "o0.0145,0.3734", "note": "Platz 4/4"}, {"type": "CALL", "text": "@M2 Inventar Item", "ms": 100}, {"type": "TAP_IMAGE", "cond": {"type": "TEXT", "text": "Inventar", "region": {"x": 0.55, "y": 0.04, "w": 0.45, "h": 0.34}}, "timeoutMs": 2500, "ms": 350, "text": "o0.0531,0.3734", "note": "Platz 5/4"}, {"type": "CALL", "text": "@M2 Inventar Item", "ms": 100}, {"type": "TAP_IMAGE", "cond": {"type": "TEXT", "text": "Inventar", "region": {"x": 0.55, "y": 0.04, "w": 0.45, "h": 0.34}}, "timeoutMs": 2500, "ms": 350, "text": "o0.0917,0.3734", "note": "Platz 6/4"}, {"type": "CALL", "text": "@M2 Inventar Item", "ms": 100}, {"type": "TAP_IMAGE", "cond": {"type": "TEXT", "text": "Inventar", "region": {"x": 0.55, "y": 0.04, "w": 0.45, "h": 0.34}}, "timeoutMs": 2500, "ms": 350, "text": "o-0.1013,0.4572", "note": "Platz 1/5"}, {"type": "CALL", "text": "@M2 Inventar Item", "ms": 100}, {"type": "TAP_IMAGE", "cond": {"type": "TEXT", "text": "Inventar", "region": {"x": 0.55, "y": 0.04, "w": 0.45, "h": 0.34}}, "timeoutMs": 2500, "ms": 350, "text": "o-0.0627,0.4572", "note": "Platz 2/5"}, {"type": "CALL", "text": "@M2 Inventar Item", "ms": 100}, {"type": "TAP_IMAGE", "cond": {"type": "TEXT", "text": "Inventar", "region": {"x": 0.55, "y": 0.04, "w": 0.45, "h": 0.34}}, "timeoutMs": 2500, "ms": 350, "text": "o-0.0241,0.4572", "note": "Platz 3/5"}, {"type": "CALL", "text": "@M2 Inventar Item", "ms": 100}, {"type": "TAP_IMAGE", "cond": {"type": "TEXT", "text": "Inventar", "region": {"x": 0.55, "y": 0.04, "w": 0.45, "h": 0.34}}, "timeoutMs": 2500, "ms": 350, "text": "o0.0145,0.4572", "note": "Platz 4/5"}, {"type": "CALL", "text": "@M2 Inventar Item", "ms": 100}, {"type": "TAP_IMAGE", "cond": {"type": "TEXT", "text": "Inventar", "region": {"x": 0.55, "y": 0.04, "w": 0.45, "h": 0.34}}, "timeoutMs": 2500, "ms": 350, "text": "o0.0531,0.4572", "note": "Platz 5/5"}, {"type": "CALL", "text": "@M2 Inventar Item", "ms": 100}, {"type": "TAP_IMAGE", "cond": {"type": "TEXT", "text": "Inventar", "region": {"x": 0.55, "y": 0.04, "w": 0.45, "h": 0.34}}, "timeoutMs": 2500, "ms": 350, "text": "o0.0917,0.4572", "note": "Platz 6/5"}, {"type": "CALL", "text": "@M2 Inventar Item", "ms": 100}, {"type": "TAP_IMAGE", "cond": {"type": "TEXT", "text": "Inventar", "region": {"x": 0.55, "y": 0.04, "w": 0.45, "h": 0.34}}, "timeoutMs": 2500, "ms": 350, "text": "o-0.1013,0.5410", "note": "Platz 1/6"}, {"type": "CALL", "text": "@M2 Inventar Item", "ms": 100}, {"type": "TAP_IMAGE", "cond": {"type": "TEXT", "text": "Inventar", "region": {"x": 0.55, "y": 0.04, "w": 0.45, "h": 0.34}}, "timeoutMs": 2500, "ms": 350, "text": "o-0.0627,0.5410", "note": "Platz 2/6"}, {"type": "CALL", "text": "@M2 Inventar Item", "ms": 100}, {"type": "TAP_IMAGE", "cond": {"type": "TEXT", "text": "Inventar", "region": {"x": 0.55, "y": 0.04, "w": 0.45, "h": 0.34}}, "timeoutMs": 2500, "ms": 350, "text": "o-0.0241,0.5410", "note": "Platz 3/6"}, {"type": "CALL", "text": "@M2 Inventar Item", "ms": 100}, {"type": "TAP_IMAGE", "cond": {"type": "TEXT", "text": "Inventar", "region": {"x": 0.55, "y": 0.04, "w": 0.45, "h": 0.34}}, "timeoutMs": 2500, "ms": 350, "text": "o0.0145,0.5410", "note": "Platz 4/6"}, {"type": "CALL", "text": "@M2 Inventar Item", "ms": 100}, {"type": "TAP_IMAGE", "cond": {"type": "TEXT", "text": "Inventar", "region": {"x": 0.55, "y": 0.04, "w": 0.45, "h": 0.34}}, "timeoutMs": 2500, "ms": 350, "text": "o0.0531,0.5410", "note": "Platz 5/6"}, {"type": "CALL", "text": "@M2 Inventar Item", "ms": 100}, {"type": "TAP_IMAGE", "cond": {"type": "TEXT", "text": "Inventar", "region": {"x": 0.55, "y": 0.04, "w": 0.45, "h": 0.34}}, "timeoutMs": 2500, "ms": 350, "text": "o0.0917,0.5410", "note": "Platz 6/6"}, {"type": "CALL", "text": "@M2 Inventar Item", "ms": 100}, {"type": "TAP_IMAGE", "cond": {"type": "TEXT", "text": "Inventar", "region": {"x": 0.55, "y": 0.04, "w": 0.45, "h": 0.34}}, "timeoutMs": 2500, "ms": 350, "text": "o-0.1013,0.6248", "note": "Platz 1/7"}, {"type": "CALL", "text": "@M2 Inventar Item", "ms": 100}, {"type": "TAP_IMAGE", "cond": {"type": "TEXT", "text": "Inventar", "region": {"x": 0.55, "y": 0.04, "w": 0.45, "h": 0.34}}, "timeoutMs": 2500, "ms": 350, "text": "o-0.0627,0.6248", "note": "Platz 2/7"}, {"type": "CALL", "text": "@M2 Inventar Item", "ms": 100}, {"type": "TAP_IMAGE", "cond": {"type": "TEXT", "text": "Inventar", "region": {"x": 0.55, "y": 0.04, "w": 0.45, "h": 0.34}}, "timeoutMs": 2500, "ms": 350, "text": "o-0.0241,0.6248", "note": "Platz 3/7"}, {"type": "CALL", "text": "@M2 Inventar Item", "ms": 100}, {"type": "TAP_IMAGE", "cond": {"type": "TEXT", "text": "Inventar", "region": {"x": 0.55, "y": 0.04, "w": 0.45, "h": 0.34}}, "timeoutMs": 2500, "ms": 350, "text": "o0.0145,0.6248", "note": "Platz 4/7"}, {"type": "CALL", "text": "@M2 Inventar Item", "ms": 100}, {"type": "TAP_IMAGE", "cond": {"type": "TEXT", "text": "Inventar", "region": {"x": 0.55, "y": 0.04, "w": 0.45, "h": 0.34}}, "timeoutMs": 2500, "ms": 350, "text": "o0.0531,0.6248", "note": "Platz 5/7"}, {"type": "CALL", "text": "@M2 Inventar Item", "ms": 100}, {"type": "TAP_IMAGE", "cond": {"type": "TEXT", "text": "Inventar", "region": {"x": 0.55, "y": 0.04, "w": 0.45, "h": 0.34}}, "timeoutMs": 2500, "ms": 350, "text": "o0.0917,0.6248", "note": "Platz 6/7"}, {"type": "CALL", "text": "@M2 Inventar Item", "ms": 100}, {"type": "TAP_IMAGE", "cond": {"type": "TEXT", "text": "Inventar", "region": {"x": 0.55, "y": 0.04, "w": 0.45, "h": 0.34}}, "timeoutMs": 2500, "ms": 350, "text": "o-0.1013,0.7086", "note": "Platz 1/8"}, {"type": "CALL", "text": "@M2 Inventar Item", "ms": 100}, {"type": "TAP_IMAGE", "cond": {"type": "TEXT", "text": "Inventar", "region": {"x": 0.55, "y": 0.04, "w": 0.45, "h": 0.34}}, "timeoutMs": 2500, "ms": 350, "text": "o-0.0627,0.7086", "note": "Platz 2/8"}, {"type": "CALL", "text": "@M2 Inventar Item", "ms": 100}, {"type": "TAP_IMAGE", "cond": {"type": "TEXT", "text": "Inventar", "region": {"x": 0.55, "y": 0.04, "w": 0.45, "h": 0.34}}, "timeoutMs": 2500, "ms": 350, "text": "o-0.0241,0.7086", "note": "Platz 3/8"}, {"type": "CALL", "text": "@M2 Inventar Item", "ms": 100}, {"type": "TAP_IMAGE", "cond": {"type": "TEXT", "text": "Inventar", "region": {"x": 0.55, "y": 0.04, "w": 0.45, "h": 0.34}}, "timeoutMs": 2500, "ms": 350, "text": "o0.0145,0.7086", "note": "Platz 4/8"}, {"type": "CALL", "text": "@M2 Inventar Item", "ms": 100}, {"type": "TAP_IMAGE", "cond": {"type": "TEXT", "text": "Inventar", "region": {"x": 0.55, "y": 0.04, "w": 0.45, "h": 0.34}}, "timeoutMs": 2500, "ms": 350, "text": "o0.0531,0.7086", "note": "Platz 5/8"}, {"type": "CALL", "text": "@M2 Inventar Item", "ms": 100}, {"type": "TAP_IMAGE", "cond": {"type": "TEXT", "text": "Inventar", "region": {"x": 0.55, "y": 0.04, "w": 0.45, "h": 0.34}}, "timeoutMs": 2500, "ms": 350, "text": "o0.0917,0.7086", "note": "Platz 6/8"}, {"type": "CALL", "text": "@M2 Inventar Item", "ms": 100}, {"type": "TAP_IMAGE", "cond": {"type": "TEXT", "text": "Inventar", "region": {"x": 0.55, "y": 0.04, "w": 0.45, "h": 0.34}}, "timeoutMs": 2500, "ms": 700, "text": "o0.0986,0.0000", "note": "Inventar schliessen (X)"}]}], "flow": {"name": "Metius2: Metin-Farm (alle Kanaele)", "targetPackage": "com.EyaGameStudio.Metius2Global", "maxRuntimeSec": 0, "description": "Endlos: Kanal 1 bis 6. Pro Kanal Kamera drehen bis ein leuchtender Metin sichtbar ist (Farb-Erkennung, funktioniert auch wenn er weit weg ist), doppelt anklicken bis er stirbt, Beute aufheben, naechster Kanal.", "steps": [{"type": "CALL", "text": "@M2 Fenster schliessen", "ms": 300}, {"type": "CALL", "text": "@M2 Kamera ausrichten", "ms": 300}, {"type": "LOG", "text": "Erst hier schauen, bevor gehoppt wird"}, {"type": "CALL", "text": "@M2 Runde", "ms": 300}, {"type": "SET_VAR", "name": "kanal", "value": 0, "note": "Aktuellen Kanal aus der Anzeige lesen"}, {"type": "IF", "cond": {"type": "TEXT", "text": "Kanal 1", "region": {"x": 0.8, "y": 0.28, "w": 0.2, "h": 0.14}}, "ms": 100, "note": "Anzeige 'Kanal 1'?", "body": [{"type": "SET_VAR", "name": "kanal", "value": 1}, {"type": "LOG", "text": "Start in Kanal 1"}]}, {"type": "IF", "cond": {"type": "TEXT", "text": "Kanal 2", "region": {"x": 0.8, "y": 0.28, "w": 0.2, "h": 0.14}}, "ms": 100, "note": "Anzeige 'Kanal 2'?", "body": [{"type": "SET_VAR", "name": "kanal", "value": 2}, {"type": "LOG", "text": "Start in Kanal 2"}]}, {"type": "IF", "cond": {"type": "TEXT", "text": "Kanal 3", "region": {"x": 0.8, "y": 0.28, "w": 0.2, "h": 0.14}}, "ms": 100, "note": "Anzeige 'Kanal 3'?", "body": [{"type": "SET_VAR", "name": "kanal", "value": 3}, {"type": "LOG", "text": "Start in Kanal 3"}]}, {"type": "IF", "cond": {"type": "TEXT", "text": "Kanal 4", "region": {"x": 0.8, "y": 0.28, "w": 0.2, "h": 0.14}}, "ms": 100, "note": "Anzeige 'Kanal 4'?", "body": [{"type": "SET_VAR", "name": "kanal", "value": 4}, {"type": "LOG", "text": "Start in Kanal 4"}]}, {"type": "IF", "cond": {"type": "TEXT", "text": "Kanal 5", "region": {"x": 0.8, "y": 0.28, "w": 0.2, "h": 0.14}}, "ms": 100, "note": "Anzeige 'Kanal 5'?", "body": [{"type": "SET_VAR", "name": "kanal", "value": 5}, {"type": "LOG", "text": "Start in Kanal 5"}]}, {"type": "IF", "cond": {"type": "TEXT", "text": "Kanal 6", "region": {"x": 0.8, "y": 0.28, "w": 0.2, "h": 0.14}}, "ms": 100, "note": "Anzeige 'Kanal 6'?", "body": [{"type": "SET_VAR", "name": "kanal", "value": 6}, {"type": "LOG", "text": "Start in Kanal 6"}]}, {"type": "LOOP", "count": 0, "note": "Endlos", "body": [{"type": "LOOP", "count": 6, "note": "Kanal 1 bis 6", "body": [{"type": "ADD_VAR", "name": "kanal", "value": 1}, {"type": "IF", "cond": {"type": "VAR", "varName": "kanal", "op": "==", "value": 7}, "ms": 100, "note": "Nach Kanal 6 wieder Kanal 1", "body": [{"type": "SET_VAR", "name": "kanal", "value": 1}]}, {"type": "LOG", "text": "Kanal {kanal}"}, {"type": "CALL", "text": "@M2 Inventar aufraeumen", "ms": 300}, {"type": "CALL", "text": "@M2 Kanal wechseln", "ms": 300}, {"type": "CALL", "text": "@M2 Aufsitzen", "ms": 300}, {"type": "CALL", "text": "@M2 Kamera ausrichten", "ms": 300}, {"type": "CALL", "text": "@M2 Runde", "ms": 300}]}]}]}}""")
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
