# FamilienNetz

Android-App für Eltern: Internetzugang der WLAN- und LAN-Geräte der Kinder über die
**FRITZ!Box** sperren und freigeben – sofort per Schalter oder automatisch per Zeitplan.

## Wie es funktioniert

Ein Handy kann andere Geräte im Netz nicht selbst sperren – das kann nur der Router.
Die App steuert dafür die FRITZ!Box über die offizielle **TR-064**-Schnittstelle an:

| Aktion            | TR-064-Aufruf                                            |
|-------------------|----------------------------------------------------------|
| Geräteliste       | `Hosts:1` → `X_AVM-DE_GetHostListPath`                   |
| Sperren/Freigeben | `X_AVM-DE_HostFilter:1` → `DisallowWANAccessByIP`        |
| Status abfragen   | `X_AVM-DE_HostFilter:1` → `GetWANAccessByIP`             |

Gesperrt wird der **Internetzugang** (WAN). Das Gerät bleibt im Heimnetz, z. B. für Drucker.
Das funktioniert für WLAN- und LAN-Geräte gleichermaßen.

## FRITZ!Box vorbereiten

1. **Heimnetz → Netzwerk → Netzwerkeinstellungen**: „Zugriff für Anwendungen zulassen“ aktivieren.
2. **System → FRITZ!Box-Benutzer**: Einen Benutzer mit dem Recht **„FRITZ!Box Einstellungen“**
   anlegen (am besten einen eigenen nur für diese App).
3. Den Kindern das FRITZ!Box-Kennwort nicht verraten – sonst können sie sich selbst freischalten.

## Funktionen (Version 0.1)

- **Geräte**: Liste aller Geräte der FRITZ!Box (WLAN/LAN, online/offline), Suche, Schalter pro Gerät.
- **Zeitpläne**: z. B. „Schlafenszeit, Mo–Fr 21:00–07:00“ für mehrere Geräte. Zeiträume über
  Mitternacht werden unterstützt. Ein Zeitplan greift nur zu Beginn und Ende – wer zwischendurch
  manuell freischaltet, wird erst beim nächsten Wechsel überstimmt.

### Grenzen

- Das Handy muss **im Heimnetz** sein. Zeitpläne laufen auf dem Handy: Ist es zur Startzeit nicht
  zu Hause, wird die Sperre nachgeholt, sobald es die FRITZ!Box wieder erreicht.
  Wer Zeitpläne unabhängig vom Handy braucht, nutzt zusätzlich die **Kindersicherung** der
  FRITZ!Box (Internet → Filter → Zugangsprofile).
- Gesperrt wird per IP-Adresse; Geräte ohne IP (lange offline) können nicht geschaltet werden.
- Ein Kind kann die Sperre umgehen, indem es mobile Daten nutzt oder die MAC-Adresse ändert
  („private WLAN-Adresse“). Für Kindergeräte in den WLAN-Einstellungen die *Geräte-MAC* verwenden.
- TR-064 läuft im Heimnetz über HTTP (Port 49000); das Kennwort wird dabei per Digest-Verfahren
  geschützt und nie im Klartext gesendet. Auf dem Handy liegt es AES-verschlüsselt im Android-Keystore.

## Projektaufbau

```
core/   reines Kotlin (ohne Android), mit Tests
        fritz/     FritzBoxClient (SOAP + HTTP-Digest), Host-Liste
        schedule/  Zeitplan-Logik (aktiv?, nächster Wechsel, nachholen)
app/    Android-App (Jetpack Compose, Material 3)
        data/      Einstellungen, verschlüsseltes Kennwort, Zeitpläne
        schedule/  AlarmManager → Receiver → Runner, WorkManager für Wiederholungen
        ui/        Geräte, Zeitpläne, Zeitplan-Editor, Einrichtung
```

## Bauen

Android Studio (Ladybug oder neuer) öffnen → Ordner `familiennetz` → Run.
Oder per Kommandozeile mit installiertem Android-SDK:

```
./gradlew :core:test          # Tests der Router- und Zeitplan-Logik
./gradlew :app:assembleDebug  # APK unter app/build/outputs/apk/debug/
```
