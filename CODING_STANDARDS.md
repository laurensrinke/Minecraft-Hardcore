# Coding Standards

Gelesen im Review. Hier stehen nur Regeln, die eine Abwägung brauchen. Was sich mechanisch prüfen lässt, gehört in den Build oder die CI.

## Tests

- Tests starten das echte Plugin auf MockBukkit und prüfen nur sichtbares Verhalten: Login abgelehnt, erlaubt oder Spectator, welche Blöcke wo stehen, Inhalt von Kisten und Item Frames, gesendete Nachrichten. Den Zustand stellen sie über Spieleraktionen her (sterben, Rechtsklick mit Totem, joinen), nicht über interne Methoden.
- Positionen aus `plugin.graves()` oder `plugin.chapel()` dürfen Tests lesen, um zu wissen, wo sie hinschauen. Geprüft wird dann der Block oder das Entity an dieser Stelle, nicht der interne Zustand.
- Jedes Akzeptanzkriterium eines Tickets, das MockBukkit prüfen kann, hat einen Test. Was nur auf dem echten Server geht, steht in der Handprüfung im README.

## Sprache

- Fachbegriffe wie im [GLOSSARY.md](GLOSSARY.md). Die Begriffe unter „Avoid“ kommen in Spielertexten, Logs und Kommentaren nicht vor. In Bezeichnern sind englische Wörter in Ordnung, wenn sie dasselbe meinen wie der Glossar-Begriff.
- Minecraft-Begriffe (Items, Blöcke, Modi, Biome) auf Englisch, auch in deutschen Texten und Kommentaren.
- Spielertexte und Log-Meldungen auf Deutsch.

## Aufbau

- Ein Feature = eine Klasse mit eigenem data.yml-Key. Den Key schreibt nur die Klasse, der er gehört; andere gehen über deren Methoden (siehe [docs/entwicklung.md](docs/entwicklung.md)).
- Ein Anliegen, das mehrere Features brauchen (Schutz, Tageszählung, Head setzen), gibt es genau einmal.
- Bewusste Abkürzungen tragen einen Kommentar `shortcut: <Grenze>, <wann ausbauen>`.
