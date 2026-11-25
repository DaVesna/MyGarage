# Stato del lavoro

## Ambiente

Ambiente **A, Windows nativo** (`uname -s` = MINGW64_NT).

- JDK: JBR 25 di Android Studio, in `C:\Users\dadev\AppData\Local\Programs\Android Studio\jbr`. Va impostato come `JAVA_HOME`: non è nel percorso standard.
- SDK: `%LOCALAPPDATA%\Android\Sdk`, piattaforma 37.0, build-tools 36.0.0. Mancano i command-line tools, quindi niente `sdkmanager`/`avdmanager`.
- Emulatore: AVD `Pixel_10_Pro` (API 36.1, Google APIs x86_64), accelerazione WHPX attiva.
- Memoria: 16 GB di RAM con poco margine. L'emulatore chiede 4 GB liberi: prima di avviarlo va fermato Gradle (`./gradlew --stop`). Emulatore e build non girano bene insieme.
- Python e Node non ci sono.

## Milestone

- **M0 fatta.** Build verde, app avviata sull'emulatore; tema e stile cambiano subito e restano dopo il riavvio.

### Per Davide: M0

Un'app Compose disegna l'interfaccia con funzioni Kotlin annotate `@Composable`: quando cambia un dato, Android richiama solo le funzioni che lo usano. È come avere un template PHP che si rigenera da solo, pezzo per pezzo, a ogni modifica. Tema e stile sono dati come gli altri, letti da DataStore (un piccolo file di impostazioni): per questo cambiano senza riavviare.

- **M1 fatta.** Entità, DAO, repository, catalogo (175 voci) e ricerca. È già scritta e testata anche la logica pura delle milestone successive: km, componenti, scadenze, pianificazione notifiche, consumi, statistiche. 80 test verdi. Schema v1 in `app/schemas`.

### Per Davide: M1

Room è il livello sopra SQLite, un po' come Doctrine o Eloquent: le tabelle sono classi (`@Entity`) e le query stanno nei DAO, controllate già in compilazione. Una query può restituire un `Flow`: quando la tabella cambia, il risultato si aggiorna da solo e la schermata si ridisegna, senza ricaricare nulla a mano.

- **M2 fatta.** Illustrazioni, form del mezzo, Garage, dettaglio con contachilometri, letture km con avviso, archivio ed eliminazione. Provato sull'emulatore in Sobrio chiaro e Sportivo scuro, anche con testo a 1.3.

### Per Davide: M2

Ogni schermata ha un ViewModel, che sopravvive alla rotazione dello schermo e tiene lo stato: un po' come un controller che resta in memoria. La schermata legge lo stato e gli manda eventi ("salva", "archivia"); non modifica mai i dati da sola. Il database avvisa il ViewModel quando qualcosa cambia, e il contachilometri gira da solo.

- **M3 e M4 fatte.** Form evento, ricerca con selezione multipla e tipi personalizzati, allegati (foto e PDF aperti sull'emulatore), storico con filtri, flusso dei componenti, scheda Componenti, confronto. Dati di prova: Impostazioni → "Carica dati di prova" (solo debug).

### Per Davide: M3 e M4

Per prendere foto e PDF l'app non chiede permessi: apre il selettore di sistema, e Android le consegna solo i file che scegli. Li copia subito nella sua cartella privata, che le altre app non vedono. Quando apri un PDF con un lettore esterno, gli passa un permesso temporaneo valido solo per quel file (FileProvider).

- **M5 fatta.** Form con modelli, dettaglio, completamento con e senza intervento, proposta di chiusura, revisione automatica, scheda Scadenze e Panoramica. Verificati sull'emulatore l'anniversario dell'assicurazione e la domanda sull'ultima revisione.

### Per Davide: M5

Una "scadenza" è una riga con stato ATTIVA; quando la completi non si modifica, si chiude e ne nasce un'altra. Le due condividono un `series_id`, così l'app sa che sono la stessa ricorrenza e può tornare indietro se cancelli l'intervento. Le regole di calcolo stanno in classi senza Android dentro, provate con test veloci come faresti con PHPUnit.

- **M6 fatta.** Canali, allarme esatto, worker, registro, azioni, raggruppamento, onboarding, "Affidabilità notifiche", impostazioni complete. Provato sull'emulatore con data e ora spostate: preavvisi nel giorno giusto e una volta sola, recupero di un giorno saltato, "Domani", "Non chiedere più", "Fatto", riprogrammazione dopo il riavvio, worker a processo ucciso.

### Per Davide: M6

Android non lascia girare un programma in sottofondo come un cron. L'app chiede al sistema una sveglia esatta (AlarmManager) alle 9:00: il sistema sveglia il processo per pochi secondi, l'app controlla e torna a dormire. Un secondo meccanismo (WorkManager) fa da riserva. Una tabella segna cosa è già partito, così due sveglie non danno due avvisi.

- **M7, M8 e M9 fatte.** Calendario mese ed elenco con filtri e pressione lunga; rifornimenti con terzo valore calcolato, consumi e grafico; statistiche con selettori, indicatori, grafici e tabelle. Provate sull'emulatore con i dati di prova.

### Per Davide: M7, M8 e M9

Queste schermate non salvano niente di proprio: sono "viste" calcolate ogni volta dagli stessi dati. Il codice che somma, interpola e raggruppa è fatto di funzioni pure (stessi dati, stesso risultato), quindi si può provare con i test senza aprire l'app. Quando aggiungi un intervento, i flussi del database fanno ricalcolare da soli calendario e statistiche.

- **M10 fatta.** Export e import ZIP/CSV, validazione con file e riga, copie di sicurezza (ultime 3, ripristinabili), banner nel Garage. Test di andata e ritorno con accenti, punti e virgola, a capo, decimali e allegati. Sull'emulatore: export, dati dell'app cancellati, import dall'onboarding, tutto ritrovato e allarme riprogrammato.

### Per Davide: M10

L'app non vede le cartelle del telefono: per salvare il backup apre il selettore di sistema (Storage Access Framework), tu scegli dove e lei riceve il permesso di scrivere solo quel file. L'import lavora in una transazione, come in MySQL: o entra tutto o non cambia niente. I CSV si aprono in Excel con un doppio clic.

- **M11 fatta.** Screenshot nelle 4 combinazioni di stile e tema, testo al 130% e al 200%, test su contrasto e daltonismo, anteprime, icone inutilizzate tolte, lista da 500 interventi alleggerita. Resta il solo warning lint `GradleDependency`, motivato in DECISIONI.

### Per Davide: M11

Su Android l'utente può ingrandire il testo di sistema fino al doppio: le misure dei caratteri sono in `sp`, che seguono quella scelta, mentre gli spazi sono in `dp`, che non cambiano. Per questo ogni schermata è stata provata anche al 200%. I colori sono controllati da un test: se un domani ne cambi uno e il contrasto scende sotto la soglia, la build se ne accorge.

- **M12 fatta.** Keystore in `%USERPROFILE%\.mygarage\`, password in `keystore.properties` (escluso da git), R8 attivo, APK da 4,8 MB in `dist/`. Smoke test sulla build **release**: mezzo, intervento con PDF, foto da galleria e da fotocamera, componente, scadenza con notifica alle 9:00, rifornimenti e consumo, statistiche, export, cancellazione dei dati dell'app e import con i 3 allegati. Con 500 interventi: 14% di frame lenti, contro il 71% delle Impostazioni di sistema sullo stesso emulatore con GPU software.

### Non provato

- Telefoni veri (OnePlus Nord 4 e LineageOS): tutto è stato provato sull'emulatore API 36.1 Google APIs.
- L'effetto del risparmio energetico di OxygenOS sui promemoria.
- TalkBack in uso reale: le descrizioni ci sono e sono state lette dall'albero di accessibilità, ma non ascoltate.

### Per Davide: M12

R8 è il "minificatore" di Android: toglie il codice e le risorse che nessuno usa e accorcia i nomi. La firma è come un certificato autofirmato: non dice chi sei a Google, ma dimostra al telefono che l'aggiornamento arriva da chi ha fatto la prima versione. Per questo il keystore va conservato.
