# Minecraft-Hardcore

Paper-Plugin für eine Hardcore-Welt im Multiplayer: Tote bekommen ein Grab und können von Lebenden zurückgeholt werden. Begriffe: [GLOSSARY.md](GLOSSARY.md), Spec: Issue #9.

Rein serverseitig, Spieler brauchen nichts zu installieren.

## Bauen und testen

Nur Java (17+) muss installiert sein. Gradle und das passende JDK 25 lädt der Wrapper beim ersten Lauf selbst.

```
gradlew test     # Tests (MockBukkit)
gradlew build    # Plugin-Jar: build/libs/minecraft-hardcore-<version>.jar
```

## Lokaler Testserver

```
gradlew runServer
```

Lädt Paper 26.3 nach `run/`, legt beim ersten Start `run/server.properties` mit `hardcore=true` an und startet den Server mit dem Plugin.

Beim allerersten Start bricht Paper ab und legt `run/eula.txt` an: dort `eula=true` setzen (Zustimmung zur [Minecraft-EULA](https://aka.ms/MinecraftEULA)) und `gradlew runServer` erneut starten. Danach mit dem Minecraft-Client (Version 26.3) auf `localhost` verbinden.

Welt zurücksetzen: Server stoppen (`stop`), `run/world*` und `run/plugins/Hardcore/` löschen.

Für einen echten Server: das Jar aus `build/libs/` nach `plugins/` kopieren, in `server.properties` `hardcore=true` setzen.
