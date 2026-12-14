# Pubblicazione su Google Play (beta)

Tutto il materiale è pronto nel repository. Questa è la lista di cosa caricare e cosa rispondere nella
Play Console.

## File

| Cosa | Dove |
|---|---|
| Bundle firmato con la chiave di caricamento (versione `play`) | `release/snowpaw-<versione>-beta.aab` (non su git; ultimo: `snowpaw-0.4.3-beta.aab`, versionCode 8) |
| ID AdMob reali (app e banner) | `ads.properties` (non su git; modello in `ads.properties.example`) |
| Chiave di caricamento | `keystore/snowpaw-upload.jks` + password in `keystore.properties` (non su git: **fanne una copia di sicurezza**, senza non potrai pubblicare aggiornamenti finché Google non la reimposta) |
| Icona 512×512 | `fastlane/metadata/android/<lingua>/images/icon.png` |
| Grafica in evidenza 1024×500 | `fastlane/metadata/android/<lingua>/images/featureGraphic.png` |
| Screenshot telefono | `fastlane/metadata/android/<lingua>/images/phoneScreenshots/` |
| Titolo, descrizione breve e completa | `fastlane/metadata/android/<lingua>/*.txt` (it-IT e en-US) |
| Informativa privacy (URL) | <https://github.com/drcrck/snowpaw/blob/main/PRIVACY.md> |

Gli screenshot usano giornate dimostrative generate (non registrate dal vivo).

## Creare la build

```
./gradlew --stop; rm -rf app/build
./gradlew :app:bundlePlayRelease :app:assemblePlayRelease --rerun-tasks --no-build-cache
```

Build da zero: una volta KSP ha saltato il database di Room e la release non partiva. Prima di caricare,
controlla che `unzip -p <aab> 'base/dex/classes*.dex' | grep -ac AppDatabase_Impl` dia almeno 1 e prova
l'APK `play` della stessa build sull'emulatore.

Il bundle esce in `app/build/outputs/bundle/playRelease/app-play-release.aab`. Su Google Play va solo la
versione `play`; la `foss` (senza pubblicità né librerie Google) si distribuisce come APK su GitHub.
Prima di ogni nuova versione aumenta `versionCode` (e `versionName`) in `app/build.gradle.kts`.

Senza `ads.properties` la build usa gli ID di test di Google (banner "Test Ad"). AdMob può collegare l'app
solo quando la scheda Play è pubblica, quindi la prima beta aperta (0.4.3) esce con gli ID di test: appena
è online crea l'app e il blocco annunci banner in AdMob, metti gli ID reali in `ads.properties` e carica
una nuova versione. Nella console AdMob collega l'app alla scheda Play e attiva il **messaggio GDPR**
(Privacy e messaggi): l'app lo mostra tramite UMP.

## Stato

- App creata nell'account sviluppatore personale (Diego Rigoni), ID app Play `4972545869263822327`.
- **Test interno**: 0.4.3 (versionCode 8) pubblicata il 14/12/2026; link di adesione
  <https://play.google.com/apps/internaltest/4701096499809141982>.
- **Test aperto**: 0.4.3 inviata per la revisione il 14/12/2026, tutti i paesi, schede it-IT ed en-US,
  pubblicazione gestita disattivata (esce da sola dopo l'approvazione).
- Video per il servizio in primo piano: <https://youtube.com/shorts/xrHE9vRWomE> (registrato
  sull'emulatore, inglese, tema scuro, GPS simulato).

## Passi nella Play Console

1. **Crea app**: nome "Snowpaw – Tracker per lo sci", lingua predefinita Italiano, App, Gratuita.
2. **Firma dell'app**: lascia che Google gestisca la chiave di firma (Play App Signing) e carica il bundle
   firmato con la chiave di caricamento.
3. **Test interno** (il più rapido per provarla tu): Test → Test interno → crea una release, carica l'AAB,
   aggiungi la tua email tra i tester, apri il link di adesione dal telefono e installa da Play.
   Il test interno è disponibile in pochi minuti, senza revisione completa.
4. **Test chiuso**: se l'account sviluppatore è personale e creato dopo novembre 2023, per andare in
   produzione servono 12 tester attivi per 14 giorni in un test chiuso (come per OpenLAN Scanner).

## Contenuti dell'app (risposte)

**Norme sulla privacy**: l'URL sopra.

**Accesso all'app**: tutte le funzionalità sono disponibili senza credenziali.

**Annunci**: **Sì**, l'app contiene annunci (un banner AdMob nella versione Play).

**ID pubblicità**: **Sì**, l'app usa l'ID pubblicità (libreria Google Mobile Ads), finalità *Pubblicità o
marketing*.

**Autorizzazioni per i servizi in primo piano** (obbligatorio per `FOREGROUND_SERVICE_LOCATION`):
- Tipo: *Posizione*
- Caso d'uso: registrazione di un'attività sportiva (sci) avviata dall'utente; la notifica resta visibile
  e permette di terminare la registrazione.
- Attività scelta nella Console: *Aggiornamenti della posizione in background → Altro*.
- Serve un **video** (anche non in elenco su YouTube) che mostri: tocco su *Inizia*, la notifica fissa
  (con *Pausa*/*Riprendi*), la registrazione che prosegue a schermo spento, *Termina* dall'app.
  Obbligatorio per il test aperto, non per quello interno.
- Caso d'uso alternativo da citare: la pausa in baita riduce il GPS a una posizione al minuto e la
  registrazione riprende da sola quando l'utente si sposta.

**Sicurezza dei dati** (proposta: verificala tu prima di inviare; la parte AdMob segue la
[guida di Google](https://developers.google.com/admob/android/privacy/play-data-disclosure)):
- Raccolta dati: **Sì**.
  - *Posizione → Posizione approssimativa*: raccolta e **condivisa** (AdMob ricava la posizione approssimativa
    dall'IP; anche i server di mappe e Overpass ricevono l'area della giornata), raccolta **non facoltativa**;
    finalità: *Funzionalità dell'app*, *Pubblicità o marketing*.
  - *Posizione → Posizione precisa*: resta sul dispositivo (non va dichiarata come raccolta); se Google
    obietta per via del backup, dichiarala raccolta, non condivisa, finalità *Funzionalità dell'app*.
  - *Identificatori dispositivo o di altro tipo* (ID pubblicità): raccolti e **condivisi**, finalità
    *Pubblicità o marketing*, *Analisi*, *Prevenzione delle frodi, sicurezza e conformità*.
  - *Attività nell'app → Interazioni con l'app* (impressioni e clic degli annunci): raccolte e condivise,
    stesse finalità.
  - *Informazioni e prestazioni dell'app → Diagnostica*: raccolte da AdMob, finalità *Analisi*.
  - *Informazioni e prestazioni dell'app → Log degli arresti anomali* e *Diagnostica* (log beta): raccolti,
    **facoltativi**, non condivisi, finalità *Analisi*. Il log resta sul telefono ed esce solo se l'utente
    tocca "Invia log beta" e manda la mail; dichiararlo è la scelta prudente.
- Dati criptati in transito: **Sì** (mappe, Overpass e annunci via HTTPS, backup Google criptato).
- Possibilità di chiedere l'eliminazione: **Sì**: eliminando una giornata o disinstallando l'app; nessun
  dato sta su server dello sviluppatore. I dati pubblicitari sono gestiti da Google.

**Classificazione dei contenuti**: categoria *Utilità, produttività, comunicazione o altro*; risposte tutte
"No" (nessuna violenza, contenuti per adulti, interazione tra utenti, condivisione della posizione con
altri utenti).

**Pubblico di destinazione**: 13 anni e oltre.

**App di notizie**: No. **App governativa**: No. **Funzionalità finanziarie**: No. **App per la salute**:
dichiarata *Attività fisica e fitness* (traccia un'attività sportiva; nessun dato sanitario, nessun
requisito regionale richiesto).

**ID pubblicità**, finalità dichiarate: *Analisi*, *Pubblicità o marketing*, *Prevenzione delle frodi*.

**Dichiarazione asset AI** (scheda dello Store): *Non etichettare gli asset*.

**Categoria**: *Sport*. Tag: sci, snowboard, GPS.

## Prima di andare in produzione

- Provare in pista più giornate e tarare le soglie di `SkiAnalyzer` se servono.
- Inserire gli ID AdMob reali e verificare il modulo di consenso su un telefono in Italia.
- Dialogo di Stop allineato al salvataggio (stessa analisi sui punti del database): arriva con la
  prossima versione caricata su Play; la 0.4.3 può ancora dire "Stop and discard" e poi salvare.
- `PRIVACY.md`: aggiungere una sezione sull'eliminazione dei dati con nome dell'app e passaggi.
