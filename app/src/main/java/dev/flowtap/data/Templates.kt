package dev.flowtap.data

import dev.flowtap.model.Script
import dev.flowtap.model.newId

/** Fertige Flows fuer bestimmte Spiele. Quelle: Ordner examples/games */
object Templates {
    class Tpl(val title: String, val info: String, val json: String)

    val all: List<Tpl> = listOf(
        Tpl(
            "Metius2: Login",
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
}"""
        )
    )

    fun create(t: Tpl): Script? = runCatching {
        Store.json.decodeFromString<Script>(t.json).copy(id = newId())
    }.getOrNull()?.also { Store.save(it); Store.setCurrent(it.id) }
}
