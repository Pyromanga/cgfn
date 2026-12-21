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
    )

    fun create(t: Tpl): Script? = runCatching {
        val root = Store.json.parseToJsonElement(t.json).jsonObject
        val mods = (root["modules"]?.jsonArray ?: emptyList()).map { Store.json.decodeFromJsonElement<Script>(it).copy(id = newId(), module = true) }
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
