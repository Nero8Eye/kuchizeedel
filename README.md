# Kuchizeedel

Einkaufslisten und Rezeptbuch für Android, komplett offline. Der Name ist Baseldytsch für «Küchenzettel».

Die App hat **keine Netzwerkberechtigung**. Alle Daten bleiben auf dem Gerät und verlassen es nur, wenn du selbst eine Datei teilst oder eine Sicherung erstellst. Sie braucht keine Google-Dienste und läuft auch auf Google-freien Android-Systemen.

## Funktionen

- **Einkaufslisten**: beliebig viele Listen mit Farbe, Schnellerfassung wie «500 g Mehl» oder «3 Eier», Gruppierung nach Kategorie, Abhaken, Notizen
- **Artikel global oder lokal**: globale Artikel stehen in allen Listen und Rezepten zur Verfügung, lokale nur in einer Liste; «Global machen» stuft einen lokalen Artikel hoch
- **Rezeptbuch**: Zutaten, Zubereitung, Notizen, Tags und Foto (Galerie oder Kamera)
- **Personenrechner**: Mengen auf beliebig viele Personen umrechnen; pro Zutat «Brauche alles», «Habe alles» oder «Teilweise»
- **Wochenplan**: mehrere Rezepte auf einmal auf eine Liste setzen; gleiche Artikel werden zu einer Zeile zusammengefasst (3 dl + 5 dl Milch = 8 dl)
- **Vorrat** (optional): beim Abhaken einbuchen, «Gekocht» bucht aus, der Rechner füllt «Habe ich» automatisch vor
- **Einheiten**: mg, g, kg, ml, cl, dl, l werden umgerechnet; Stk, EL, TL und Prise bleiben eigene Einheiten
- **Runden** (abschaltbar): Gewicht und Volumen auf 5 bzw. 10, Löffel auf halbe; Stück wird immer aufgerundet
- **Teilen**: Listen als Text oder Datei (`.kuchizeedel`), Rezepte als Datei mit Foto (`.kuchirezept`); ein Import legt immer eine neue Liste bzw. ein neues Rezept an
- **Sicherung**: alle Daten inklusive Fotos als ZIP-Datei sichern und wiederherstellen

## Installation

1. Unter [Releases](../../releases) die neuste Datei `kuchizeedel-<version>.apk` herunterladen.
2. Auf dem Telefon öffnen und die Installation aus dieser Quelle erlauben.

Voraussetzung ist Android 10 oder neuer.

## Selbst bauen

Mit Android Studio öffnen oder auf der Kommandozeile:

```bash
./gradlew assembleRelease
```

Die APK liegt danach unter `app/build/outputs/apk/release/`. Ohne eigenen Schlüssel wird sie mit dem Debug-Schlüssel signiert.

## Releases und Signatur

Jeder Push auf `main` baut die APK mit GitHub Actions (Download unter *Actions → Build APK → Artifacts*). Die Release-Version steht in der Datei `VERSION`. Gibt es für diese Version noch kein Release, erstellt der Build eines und hängt die APK an. Für ein neues Release also `VERSION` erhöhen, z. B. auf `0.2.0`, und pushen. Ein Tag wie `v0.2.0` funktioniert ebenfalls.

Damit Updates sich über eine bestehende Installation installieren lassen, muss jede Version mit demselben Schlüssel signiert sein. Dafür im Repository unter *Settings → Secrets and variables → Actions* vier Secrets anlegen:

| Secret | Inhalt |
| --- | --- |
| `KEYSTORE_BASE64` | Keystore-Datei, Base64-kodiert (`base64 -w0 release.jks`) |
| `KEYSTORE_PASSWORD` | Passwort des Keystores |
| `KEY_ALIAS` | Alias des Schlüssels |
| `KEY_PASSWORD` | Passwort des Schlüssels |

Einen Keystore erzeugst du zum Beispiel so:

```bash
keytool -genkeypair -v -keystore release.jks -alias kuchizeedel -keyalg RSA -keysize 4096 -validity 10000
```

Ohne diese Secrets wird mit einem temporären Schlüssel signiert. Dann musst du die App vor einem Update deinstallieren, und dabei gehen die Daten verloren. Erstelle vorher eine Sicherung.

## Technik

Kotlin, Jetpack Compose mit Material 3, Room (SQLite), DataStore. Keine Google Play Services, kein Firebase, keine Analytics. Der Build-Workflow prüft bei jedem Lauf, dass die APK keine `INTERNET`-Berechtigung enthält.

## Lizenz

Copyright (C) 2026 Nero8Eye

Kuchizeedel ist freie Software unter der [GNU General Public License Version 3](LICENSE). Du darfst die App verwenden, verändern und weitergeben. Wer eine veränderte Version verteilt, muss deren Quellcode ebenfalls unter der GPL-3.0 offenlegen.
