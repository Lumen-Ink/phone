# Lumen Telefon – Schnittstelle für die Oberfläche

Die Oberfläche liegt in `ui/`. Bei Änderungen behalten: `ACTION_DIAL` füllt nur das Feld (wählt nie selbst); `InCallActivity.intent(context, answer)`,
`exported="false"`, `showWhenLocked`/`turnScreenOn`. Der Näherungssensor liegt im Dienst, nicht in der UI.

## Anrufe (`calls/`)
- `Calls.state: StateFlow<CallsState>` – `primary`, `others`, `hasLiveCall`, `audio`.
- `CallInfo`: `id`, `phase` (RINGING, DIALING, ACTIVE, HOLDING, NEEDS_ACCOUNT, ENDING, ENDED), `number?`, `name?`,
  `incoming`, `connectedAt` (ms, 0 = noch nicht), `canHold`, `accounts`.
- `CallAudio`: `muted`, `route`, `available` (EARPIECE, SPEAKER, BLUETOOTH, WIRED).
- Aktionen: `answer(id)`, `reject(id)`, `hangUp(id)`, `setHold(id, on)`, `startTone(id, key)` / `stopTone(id)`,
  `setMuted(on)`, `setRoute(route)`, `selectAccount(id, accountId)`.
- `NEEDS_ACCOUNT`: Fragt Android die Standard-App nach dem Konto, muss die Oberfläche `accounts` anbieten,
  sonst bleibt der Anruf stehen. Bei einer SIM normalerweise nie; Lumen wählt nichts selbst aus.
- `Dialer.call(context, number): DialResult` (OK, EMPTY, NEEDS_PERMISSION, FAILED), `Dialer.openSystemDialer(context, number)`,
  `Dialer.isDefaultDialer(context)`, `Dialer.defaultDialerRequest(context): Intent?` (nur nach Tipp starten).
- `formatCallDuration(seconds)`.

## Daten (`data/`, nur lesend)
- `Contacts.flow(context): Flow<List<Contact>>` – `starred` = Favorit. `searchContacts(list, query)` (Favoriten zuerst).
- `Contacts.viewIntent(c)`, `editIntent(c)`, `addIntent(number?)` – Androids Kontakt-App.
- `CallHistory.flow(context): Flow<List<LogEntry>>` – neueste 300.
- Ohne Recht liefern die Flows eine leere Liste; nach dem Erlauben neu sammeln. Rechte prüft und erfragt die Oberfläche.

## Regeln
Nummern nie filtern oder umschreiben. Nichts Privates loggen. Keine Internet-Berechtigung.

## Absturz mitten im Gespräch (Quellcode-Befund, nicht am Gerät geprüft)
AOSP `packages/services/Telecomm`, `InCallController.java` (Stand `main`):
- Verliert Telecom die Verbindung zum Dienst (`onServiceDisconnected` Z. 257, `onBindingDied` Z. 286), läuft
  `InCallServiceBindingConnection.onDisconnected()` (Z. 480): lösen, Zuhörer benachrichtigen.
- Für die Oberfläche der Standard-App verbindet Telecom sie in diesem Gespräch nicht neu (`shouldHandleReconnect`, Z. 493:
  nur Auto- und Nicht-UI-Dienste).
- Stattdessen übernimmt die vorinstallierte Telefon-App (`mSubListener.onDisconnect`, Z. 515: nicht mehr weiterreichen,
  selbst verbinden). Das Gespräch liegt beim Telefondienst, nicht in unserem Prozess.
- Die Mitteilung „Telefon-App abgestürzt“ schickt Telecom an dieser Stelle nur bei einer null-Bindung (Z. 428).
- Nicht geprüft: Abweichungen in Android 17 / Nothing OS, ein hängender (nicht beendeter) Prozess, der nächste Anruf.

## Anruf vor der ersten Entsperrung nach Neustart (Doku/Quelle, nicht am Gerät geprüft)
Die App ist nicht `directBootAware`. Telecom sucht den Dienst der Standard-App per `queryIntentServicesAsUser`
ohne `MATCH_DIRECT_BOOT_*` (AOSP `InCallController.java`, ab Z. 2411). Ohne diese Angabe gilt automatisches
Abgleichen: Bei gesperrtem Benutzer werden nur `directBootAware`-Komponenten gefunden (`PackageManager`,
`MATCH_DIRECT_BOOT_AUTO`). Folgerung: Lumen wird dann nicht gefunden, und die vorinstallierte Telefon-App führt
den Anruf (`bindToServices`: ohne Standard-App-Dienst verbindet sich die System-Oberfläche selbst).
