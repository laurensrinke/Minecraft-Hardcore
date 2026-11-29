# Minecraft-Hardcore

Paper-Plugin für eine Hardcore-Welt im Multiplayer: Tote bekommen ein Grab und können von Lebenden zurückgeholt werden. Begriffe: [GLOSSARY.md](GLOSSARY.md), Spec: Issue #9.

Rein serverseitig, Spieler brauchen nichts zu installieren.

## Bauen und testen

Nur Java (17+) muss installiert sein. Gradle und das passende JDK 25 lädt der Wrapper beim ersten Lauf selbst.

```
gradlew test     # Tests (MockBukkit)
gradlew build    # Plugin-Jar: build/libs/minecraft-hardcore-<version>.jar
```

Bei jedem Push und Pull Request führt GitHub Actions `gradlew test` aus ([.github/workflows/test.yml](.github/workflows/test.yml)).

## Lokaler Testserver

```
gradlew runServer
```

Lädt Paper 26.3 nach `run/`, legt beim ersten Start `run/server.properties` mit `hardcore=true` an und startet den Server mit dem Plugin.

Beim allerersten Start bricht Paper ab und legt `run/eula.txt` an: dort `eula=true` setzen (Zustimmung zur [Minecraft-EULA](https://aka.ms/MinecraftEULA)) und `gradlew runServer` erneut starten. Danach mit dem Minecraft-Client (Version 26.3) auf `localhost` verbinden.

Welt zurücksetzen: Server stoppen (`stop`), `run/world*` und `run/plugins/Hardcore/` löschen.

Für einen echten Server: das Jar aus `build/libs/` nach `plugins/` kopieren, in `server.properties` `hardcore=true` setzen.

## Handprüfung auf dem Testserver

Diese Punkte kann MockBukkit nicht prüfen (Spec #9, Testing Decisions). Am besten mit zwei Accounts spielen, damit einer wiederbeleben kann.

### Grundgerüst und Weltende
- [ ] Plugin lädt beim Start von `gradlew runServer` ohne Fehler im Log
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
- [ ] Iron Bars, Chains, hängende Lanterns und Stairs zeigen ihre richtige Form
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
