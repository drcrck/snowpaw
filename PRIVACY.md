# Privacy Policy – Snowpaw

_Last updated: 11 December 2026_

🇮🇹 [Versione italiana più sotto](#informativa-privacy--snowpaw)

Snowpaw ("the app") is an open source ski tracker developed by Diego Rigoni
(contact: open an issue at <https://github.com/drcrck/snowpaw/issues>).

There are two versions of the app, built from the same code:

- **Google Play version** ("play"): uses Google Play services for location and shows one ad banner (Google AdMob).
- **Ad-free version** ("foss", from GitHub): no ads and no Google libraries.

## What the app does with data

- While **you** are recording a day (from when you tap *Start* until you tap *Stop*), the app reads your
  **precise location** (latitude, longitude, altitude, speed) every few seconds, to detect runs and lifts
  and compute your statistics. It does not read your location at any other time.
- The recorded tracks and statistics are stored **only on your device**, in the app's private database.
  They are deleted when you delete a day, uninstall the app or clear its data.
- **The developer receives no data.** The app has no account, no analytics, no crash reporting and no
  server of its own.
- **Diagnostic log (beta).** While the app is in beta it keeps a technical log on your device: how
  many GPS fixes arrived and how accurate they were, runs and lifts detected, pauses, battery level and
  temperature, phone model and Android version, and any crash. It contains **no positions**. It never
  leaves the phone on its own: only if you tap "Send beta log", which opens your email app with the file
  attached, and you choose to send it. You can turn it off in About → Beta; it is capped at a few MB.

## Where data can leave your device

| What | When | Who receives it |
|---|---|---|
| Your recorded days (database) | Android's automatic backup, if backup is enabled on your phone | **Your own Google account** (backup of your device), so they can be restored on a new phone. You can turn this off in the system settings. |
| A backup file of all your days | Only when you tap *Export backup* and choose where to save it | The place you choose (your phone, a cloud drive…) |
| Map area you are looking at, your IP address | When a map is on screen (a day, or the live map while recording) | **OpenStreetMap** tile servers, to download the map images ([OSMF privacy policy](https://osmfoundation.org/wiki/Privacy_Policy)) |
| Map area you are looking at, your IP address | Same as above | **OpenSnowMap.org** tile server, for the transparent layer that draws the pistes on the map |
| The rectangle around a recorded day (no track, no times), your IP address | The first time you open a day, to look up piste and lift names | A public **Overpass API** server with OpenStreetMap data: `overpass-api.de` (FOSSGIS, Germany); if it's busy, `overpass.kumi.systems`, `overpass.private.coffee` and, as a last resort, `maps.mail.ru` (VK, Russia). The answer is stored on your phone and never requested again for that day. |
| Location requests | While recording | **Play version**: the Google Play services location provider on your phone ([Google privacy policy](https://policies.google.com/privacy)). **Ad-free version**: the Android system GPS. |
| Advertising ID, approximate location from your IP address, device and app information, ad interactions | **Play version only**, while the ad banner is shown (never while recording) | **Google AdMob**, to show ads, measure them and prevent fraud. In the EU/EEA, UK and Switzerland you are asked for consent first, and you can change your choice from *About → Ad privacy choices*. See [how Google uses data](https://policies.google.com/technologies/partner-sites). |
| A GPX file or an image of a day | Only when you tap *Share* or *Export GPX* and choose where to send it | The app or person you choose |

Your recorded tracks are never sent to the ad network or to the developer.

## Permissions

| Permission | Why |
|---|---|
| Precise and approximate location | to record your track while you are recording a day |
| Foreground service (location) | to keep recording with the screen off; a notification is always shown while recording |
| Notifications | to show the recording notification and its *Stop* button |
| Internet, network state | to download the map and the piste names (and, in the Play version, the ads) |
| Advertising ID (Play version) | added by the Google Mobile Ads library |

The app does **not** ask for background location access: it records only while the recording
notification is visible.

## Children

The app is not directed at children under 13.

## Changes

Changes to this policy are published in this file; the history is visible in the repository.

---

# Informativa privacy – Snowpaw

_Ultimo aggiornamento: 11 dicembre 2026_

Snowpaw ("l'app") è un'app open source per registrare le giornate sugli sci, sviluppata da Diego Rigoni
(contatto: apri una segnalazione su <https://github.com/drcrck/snowpaw/issues>).

Esistono due versioni dell'app, costruite dallo stesso codice:

- **Versione Google Play** ("play"): usa Google Play services per la posizione e mostra un banner pubblicitario (Google AdMob).
- **Versione senza pubblicità** ("foss", da GitHub): niente pubblicità e nessuna libreria Google.

## Cosa fa l'app con i dati

- Mentre **tu** registri una giornata (da quando premi *Inizia* a quando premi *Termina*), l'app legge la tua
  **posizione precisa** (latitudine, longitudine, quota, velocità) ogni pochi secondi, per riconoscere discese
  e risalite e calcolare le statistiche. In nessun altro momento legge la posizione.
- I tracciati e le statistiche sono salvati **solo sul tuo dispositivo**, nel database privato dell'app.
  Vengono cancellati quando elimini una giornata, disinstalli l'app o ne cancelli i dati.
- **Lo sviluppatore non riceve alcun dato.** L'app non ha account, statistiche d'uso, segnalazione degli
  arresti anomali né un server proprio.
- **Log di diagnosi (beta).** Finché l'app è in beta tiene sul telefono un registro tecnico: quante
  posizioni GPS sono arrivate e con che precisione, discese e risalite riconosciute, pause, livello e
  temperatura della batteria, modello del telefono e versione di Android, eventuali arresti anomali.
  **Non contiene posizioni.** Non esce mai dal telefono da solo: solo se tocchi "Invia log beta", che apre
  la tua app di posta con il file allegato, e decidi tu di inviarlo. Si spegne in Informazioni → Beta;
  occupa al massimo pochi MB.

## Quando i dati possono uscire dal dispositivo

| Cosa | Quando | Chi lo riceve |
|---|---|---|
| Le giornate registrate (database) | Backup automatico di Android, se il backup è attivo sul telefono | **Il tuo account Google** (backup del dispositivo), per ripristinarle su un nuovo telefono. Puoi disattivarlo dalle impostazioni di sistema. |
| Un file di backup di tutte le giornate | Solo quando premi *Esporta backup* e scegli dove salvarlo | Il posto che scegli tu (il telefono, un servizio cloud…) |
| L'area della mappa che stai guardando, il tuo indirizzo IP | Quando una mappa è sullo schermo (una giornata, o la mappa dal vivo durante la registrazione) | I server delle mappe di **OpenStreetMap**, per scaricare le immagini della mappa ([informativa OSMF](https://osmfoundation.org/wiki/Privacy_Policy)) |
| L'area della mappa che stai guardando, il tuo indirizzo IP | Come sopra | Il server di **OpenSnowMap.org**, per lo strato trasparente che disegna le piste sulla mappa |
| Il rettangolo attorno a una giornata (senza tracciato né orari), il tuo indirizzo IP | La prima volta che apri una giornata, per cercare i nomi di piste e impianti | Un server pubblico **Overpass API** con i dati di OpenStreetMap: `overpass-api.de` (FOSSGIS, Germania); se è occupato, `overpass.kumi.systems`, `overpass.private.coffee` e, come ultima possibilità, `maps.mail.ru` (VK, Russia). La risposta resta salvata sul telefono e per quella giornata non viene più richiesta. |
| Richieste di posizione | Durante la registrazione | **Versione Play**: il servizio di localizzazione di Google Play services sul telefono ([informativa Google](https://policies.google.com/privacy)). **Versione senza pubblicità**: il GPS di sistema di Android. |
| ID pubblicità, posizione approssimativa ricavata dall'indirizzo IP, informazioni su dispositivo e app, interazioni con gli annunci | **Solo versione Play**, mentre è visibile il banner (mai durante la registrazione) | **Google AdMob**, per mostrare e misurare gli annunci e prevenire le frodi. Nell'UE/SEE, nel Regno Unito e in Svizzera ti viene chiesto prima il consenso, e puoi cambiare la scelta da *Informazioni → Scelte privacy per la pubblicità*. Vedi [come Google usa i dati](https://policies.google.com/technologies/partner-sites). |
| Un file GPX o un'immagine di una giornata | Solo quando premi *Condividi* o *Esporta GPX* e scegli dove inviarlo | L'app o la persona che scegli tu |

I tracciati registrati non vengono mai inviati al circuito pubblicitario né allo sviluppatore.

## Permessi

| Permesso | Perché |
|---|---|
| Posizione precisa e approssimativa | per registrare il tracciato mentre registri una giornata |
| Servizio in primo piano (posizione) | per continuare a registrare a schermo spento; durante la registrazione è sempre visibile una notifica |
| Notifiche | per mostrare la notifica di registrazione e il suo pulsante *Termina* |
| Internet, stato della rete | per scaricare la mappa e i nomi delle piste (e, nella versione Play, gli annunci) |
| ID pubblicità (versione Play) | aggiunto dalla libreria Google Mobile Ads |

L'app **non** chiede l'accesso alla posizione in background: registra solo mentre è visibile la notifica
di registrazione.

## Minori

L'app non è rivolta a minori di 13 anni.

## Modifiche

Le modifiche a questa informativa sono pubblicate in questo file; la cronologia è visibile nel repository.
