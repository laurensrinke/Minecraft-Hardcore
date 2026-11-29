# Minecraft-Hardcore

Paper-Plugin für eine Hardcore-Welt im Multiplayer: Tote bekommen ein Grab und können von Lebenden zurückgeholt werden. Begriffe: [GLOSSARY.md](GLOSSARY.md), Specs: Issue #9, Kapelle: Issue #13.

Rein serverseitig, Spieler brauchen nichts zu installieren.

## Bauen und testen

Nur Java (17+) muss installiert sein. Gradle und das passende JDK 25 lädt der Wrapper beim ersten Lauf selbst.

```
gradlew test     # Tests (MockBukkit)
gradlew build    # Plugin-Jar: build/libs/minecraft-hardcore-<version>.jar
```

Bei jedem Push und Pull Request führt GitHub Actions `gradlew test` aus ([.github/workflows/test.yml](.github/workflows/test.yml)).

## Lokaler Testserver

Beide Tasks laufen im festen Run-Verzeichnis `~/.minecraft-hardcore-run` im Benutzerordner, außerhalb des Repos. Alle Worktrees teilen sich so die EULA-Zustimmung und den Server.

**Einmalig einrichten:** Lies die [Minecraft-EULA](https://aka.ms/MinecraftEULA) und lege `~/.minecraft-hardcore-run/eula.txt` mit der Zeile `eula=true` an. Das bestätigt nur der Nutzer selbst, nie ein Agent. Ohne die Zustimmung bricht `smokeTest` mit einem Hinweis ab. `runServer` bricht beim ersten Start ab und legt die Datei mit `eula=false` an.

```
gradlew runServer   # Paper 26.3 mit dem Plugin starten, zum Spielen
gradlew smokeTest   # Paper starten, auf „Done“ warten, stoppen, Log prüfen
```

`runServer` legt beim ersten Start `server.properties` mit `hardcore=true` an. Danach mit dem Minecraft-Client (Version 26.3) auf `localhost` verbinden. Welt zurücksetzen: Server stoppen (`stop`), im Run-Verzeichnis `world*` und `plugins/Hardcore/` löschen.

`smokeTest` startet Paper mit `hardcore=true` und dem frisch gebauten Plugin in einer neuen Welt unter `smoke/`, die `runServer`-Welt bleibt unberührt. Er stoppt den Server nach „Done“ per RCON; kommt „Done“ nicht binnen 10 Minuten, beendet der Task-Timeout ihn hart. Er scheitert und nennt die Zeilen, wenn `logs/latest.log` ein ERROR, eine Exception aus `de.laurensrinke.hardcore` oder die Block-State-Warnung der Kapelle zeigt. Nicht in der CI, weil dort niemand die EULA bestätigt. Im Run-Verzeichnis läuft immer nur ein Server: kein `smokeTest` neben `runServer` oder einem zweiten `smokeTest` (z. B. aus einem anderen Worktree), weil sich beide `logs/` teilen.

Für einen echten Server: das Jar aus `build/libs/` nach `plugins/` kopieren, in `server.properties` `hardcore=true` setzen.

## Echten Server aktualisieren

Gilt für jedes Update, besonders wenn sich `ChapelDesign.VERSION` erhöht hat. Dann baut das Plugin beim ersten Start die Kapelle einmal neu und zieht Wegweiser und Kreuze um (ADR 0001). Die Spielwelt ist nicht wiederherstellbar: ohne Sicherung nicht starten.

1. Auf `main` bauen: `gradlew test smokeTest build`. Alles muss grün sein.
2. Den Server mit `stop` anhalten und warten, bis der Prozess beendet ist.
3. Sichern: den Weltordner (`world`, `world_nether`, `world_the_end`) und `plugins/Hardcore/data.yml`, z. B. als datiertes Zip neben dem Serverordner.
4. Zum Vergleich notieren: die Zahl der Einträge unter `cemetery` in `data.yml` (das sind die Kreuze) und, wenn bekannt, wie viele Item Frames an der Altarwand einen Wegweiser tragen.
5. Das alte Jar in `plugins/` löschen und das neue aus `build/libs/` hineinlegen. Es darf nur ein `minecraft-hardcore-*.jar` dort liegen.
6. Den Server starten und `logs/latest.log` prüfen:
   - Kein ERROR und keine Exception aus `de.laurensrinke.hardcore`.
   - Bei neuer Bauversion steht dort genau eine Zeile `Kapelle neu gebaut: Version <alt> -> Version <neu> bei x, y, z (alter Ort|neuer Ort), <n> Wegweiser und <m> Kreuze umgezogen.` Die Zahlen müssen zu Schritt 4 passen. „neuer Ort“ heißt, dass am alten Ort ein Grab im Bauraum lag; dann ist der alte Ort freigeräumt.
7. Im Spiel nachsehen (oder den Nutzer bitten): Wegweiser an der Altarwand, rotes X auf den Schatzkarten, Kreuze mit Skin und Schild auf dem Friedhof. Siehe auch die Kapellen-Punkte der Handprüfung unten.
8. Ein zweiter Neustart darf keine Zeile „Kapelle neu gebaut“ mehr erzeugen.

Fehlt etwas oder stimmen die Zahlen nicht: Server stoppen, Weltordner und `data.yml` aus der Sicherung zurückspielen, das alte Jar wieder einsetzen und den Fehler als Issue aufnehmen.

## Handprüfung auf dem Testserver

Diese Punkte kann MockBukkit nicht prüfen (Spec #9, Testing Decisions). Am besten mit zwei Accounts spielen, damit einer wiederbeleben kann.

### Grundgerüst und Weltende
- [ ] Wer stirbt, wird sofort mit „Du bist tot. Warte auf Wiederbelebung.“ getrennt, und ein neuer Login wird abgelehnt, auch nach einem Server-Neustart
- [ ] Wer schon einmal gejoint ist und lebt, zählt nach einem Neustart weiter als Lebender (kein Weltende, solange einer offline lebt)
- [ ] Stirbt der letzte Lebende: alle sehen „Die Welt ist gefallen“, und was er auf dem Hardcore-Todesscreen sieht, ist in Ordnung
- [ ] Nach dem Weltende joint jeder als Spectator; `/gamemode` und F3+N wechseln nicht in Survival

### Grab
- [ ] Kreuz aus 5 Obsidian, oben der Player Head mit dem Skin des Toten, der in seine Blickrichtung schaut
- [ ] Das Namensschild „<Name> – tot seit Tag n“ ist gut lesbar
- [ ] Die Grabkiste ist eine Double Chest mit allen Items, inklusive Rüstung und Offhand
- [ ] Ein Rechtsklick auf den Head kommt beim Grab an (kein Namensschild im Weg)
- [ ] Ortsfindung:
  - Sturz ins Void in Overworld, Nether und The End: das Grab steht an der Kante
  - Tod im Lavasee und im Lavameer des Nethers: Grab auf festem Boden ohne Lava
  - Tod am Grund eines tiefen Ozeans: Kreuz am Grund
  - Tod beim Fliegen mit der Elytra: Grab auf dem Boden darunter

### Wiederbelebung
- [ ] Die Totem-Animation und der Sound sind beim Wiederbeleber sichtbar und hörbar
- [ ] Der Wiederbelebte landet beim nächsten Login am Standort des Wiederbelebers, mit voller Gesundheit, in Survival und mit leerem Inventar

### Kapelle
- [ ] Die Kapelle steht auf echtem Gelände in einem Forest oder Jungle. Hang, Fundament und gefällte Bäume oder Blätter sehen in Ordnung aus
- [ ] Chains, hängende Soul Lanterns, Bell, Walls und Stairs zeigen ihre richtige Form; die Kapelle wirkt von Weitem und nachts wie im Vorschaubild
- [ ] Bestehende Welt mit der ersten oder der gotischen Kapelle ohne Friedhofsmauer (vorher `data.yml` und Weltordner sichern): Nach dem Start steht die gotische Kapelle am alten Ort, im Log steht „Kapelle neu gebaut …“, alle Wegweiser hängen in gleicher Reihenfolge, Schatzkarten zeigen das rote X, alle Kreuze stehen mit Skin und Schild auf dem Friedhof
- [ ] Die Platzsuche beim ersten Start dauert nicht unangenehm lange

### Wegweiser am Altar
- [ ] Die Item Frames hängen richtig an der Altarwand
- [ ] Die Schatzkarte zeigt das rote X am Grab. Bekannt: das Gelände füllt sich erst beim Herumlaufen
- [ ] Der Grab-Kompass zeigt im Nether und in The End aufs Grab; der Lodestone darunter ist unzerstörbar
- [ ] Wer auf einen Frame schlägt, bekommt den Wegweiser, ohne dass der Frame kaputtgeht

### Friedhof
- [ ] Das Kreuz auf dem Friedhof zeigt den Skin des Toten
- [ ] Das Sign mit Name, Todestag und Tag der Wiederbelebung ist lesbar und nicht editierbar
- [ ] Neue Reihen sehen auf unebenem oder bewaldetem Gelände in Ordnung aus
- [ ] Friedhofsmauer, zerbrochener Torbogen, Weg und Bewuchs (Vines, Azalea Leaves, Firefly Bushes) sehen aus wie im Vorschaubild; der Weg endet draußen sauber am Gelände
