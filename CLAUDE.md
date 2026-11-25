# MyGarage: direttive per Claude Code

Questo file contiene le regole di lavoro. All'inizio di ogni sessione leggi, nell'ordine:

1. questo file;
2. `docs/PROGRESS.md` (se esiste), per sapere dove sei arrivato;
3. la milestone corrente in `docs/ROADMAP.md` e le sezioni di `docs/SPEC.md` che ti servono.

In caso di conflitto vince `docs/SPEC.md` per il *cosa* e questo file per il *come*.

## Contesto

MyGarage è un'app Android personale per tenere il "garage" di Davide:

- mezzi (auto, moto, scooter, furgoni);
- interventi con km e costi;
- componenti con durata (gomme, catena, batteria…);
- scadenze con notifica;
- rifornimenti e consumi;
- calendario, statistiche e backup CSV.

Altre informazioni utili:

- È per uso strettamente personale: l'APK si installa a mano, niente Play Store.
- Davide è uno sviluppatore (PHP, Windows) ma non conosce Android. Non proverà le milestone intermedie: vuole l'APK finito alla fine. **La verifica è compito tuo.**
- Dispositivi di destinazione:
  - OnePlus Nord 4 con Android 16 (OxygenOS, con risparmio energetico aggressivo);
  - un OnePlus con LineageOS Android 15/16, da considerare **senza Google Play Services**.
- Lingua dell'app: italiano. Valuta: euro. Distanze: km.

## Come lavori

- Procedi in autonomia, una milestone dopo l'altra, nell'ordine della roadmap, senza fermarti a chiedere conferme.
- Se incontri un blocco che non puoi risolvere da solo (ambiente rotto, SDK mancante, permessi di sistema):
  - scrivi il problema in cima a `docs/PROGRESS.md`, perché Davide potrebbe non essere davanti allo schermo;
  - prosegui con ciò che non ne dipende;
  - fermati solo se non resta nulla da fare.
- Se la SPEC non copre un caso, non chiedere. Scegli la soluzione più semplice e coerente con la SPEC, applicala e annotala in `docs/DECISIONI.md` (data, contesto, scelta, motivo).
- Non aggiungere funzioni fuori dalla SPEC. Idee e miglioramenti vanno nella sezione *Backlog* in fondo alla roadmap.
- `docs/PROGRESS.md` è la tua memoria tra una sessione e l'altra. Aggiornalo a fine milestone, e anche a metà se il lavoro è lungo, così una sessione nuova riparte senza ricostruire nulla.

### Quando una milestone è finita

1. `./gradlew assembleDebug testDebugUnitTest lintDebug` passa senza errori. I nuovi warning di lint vanno risolti o motivati in DECISIONI.
2. Se la milestone tocca la UI, hai fatto lo smoke test sull'emulatore e hai guardato gli screenshot (vedi *Verifica*).
3. In `docs/ROADMAP.md` i task sono spuntati e i criteri di accettazione verificati.
4. `docs/PROGRESS.md` è aggiornato con cosa hai fatto, cosa resta e i problemi noti. Aggiungi anche un paragrafo **"Per Davide"** di 3-5 righe che spiega in parole semplici un concetto Android usato nella milestone.
5. Fai un commit con il messaggio in italiano (es. `M3: interventi e catalogo`). Fai il push solo se è configurato un remote.

## Ambiente

Il lavoro può girare in due ambienti. Alla prima sessione riconosci quale dei due è il tuo:

- guarda `uname -s`, i percorsi e se c'è Android Studio;
- scrivilo in `docs/PROGRESS.md`;
- segui la sezione corrispondente.

In entrambi i casi il progetto nasce dal wizard di Android Studio (Empty Activity, Kotlin DSL) e si usa sempre il Gradle wrapper.

### A · Windows nativo (PC di Davide, con Android Studio)

- Lancia Gradle con `./gradlew` da Git Bash o con `.\gradlew.bat` da PowerShell.
- JDK: quello incluso in Android Studio, di solito `C:\Program Files\Android\Android Studio\jbr`. Se Gradle non trova Java, imposta `JAVA_HOME` su quella cartella per il comando.
- SDK: il percorso è in `local.properties` (`sdk.dir`), di solito `%LOCALAPPDATA%\Android\Sdk`. `adb` si trova in `platform-tools`, l'emulatore in `emulator`.
- Fine riga: crea `.gitattributes` con `* text=auto`, `gradlew eol=lf` e `*.bat eol=crlf`. Attenzione ai percorsi con spazi.
- Puoi scaricare le dipendenze Gradle e i file dei font. Non installare software di sistema senza chiedere.

### B · VM Linux su Proxmox (Debian o Ubuntu, senza interfaccia grafica)

**La VM**

- È una VM dedicata a questo progetto, con snapshot. Puoi installare ciò che serve nella home dell'utente senza chiedere; annota in DECISIONI cosa hai installato.
- Davide ha già installato git, tmux, unzip, curl e un JDK (17 o 21). Se manca un pacchetto di sistema e `sudo` senza password non è disponibile, scrivilo in PROGRESS e aggira il problema se puoi.

**L'SDK Android**

Android Studio non c'è e non serve. Se l'SDK non c'è:

1. scarica i command-line tools in `~/Android/Sdk/cmdline-tools/latest`;
2. imposta `ANDROID_HOME`;
3. accetta le licenze con `sdkmanager --licenses`;
4. installa `platform-tools`, `emulator`, la piattaforma e i build-tools stabili più recenti, e `system-images;android-<API>;google_apis;x86_64`.

Crea `local.properties` con `sdk.dir` che punta all'SDK (escluso da git).

**Il progetto**

Il progetto arriva da Windows: se `gradlew` non è eseguibile, lancia `git update-index --chmod=+x gradlew` e fai il commit. Crea anche il `.gitattributes` descritto nell'ambiente A.

**L'emulatore**

- Verifica che esista `/dev/kvm` e lancia `emulator -accel-check`.
- Se l'accelerazione manca, l'emulatore è inutilizzabile. In quel caso:
  - usa Roborazzi (vedi *Verifica*);
  - annota il limite in PROGRESS, perché le notifiche andranno provate da Davide sul telefono.
- Crea tu l'AVD con `avdmanager`, con un profilo Pixel recente e l'immagine google_apis x86_64.
- Avvialo in background con `emulator -avd <nome> -no-window -no-audio -gpu swiftshader_indirect`.

**Dove lavori**

- Resta nella cartella del progetto e nelle cartelle di lavoro di Android e Gradle (`~/Android`, `~/.android`, `~/.gradle`).
- Non leggere né usare credenziali diverse da quella git configurata per il push.

## Verifica (al posto di Davide)

**Avvio dell'emulatore**

1. Elenca gli AVD con `emulator -list-avds`. Se non ce n'è nessuno e hai `avdmanager`, crealo tu con un'immagine google_apis x86_64.
2. Avvialo (in ambiente B con le opzioni indicate sopra) e aspetta il boot: `adb wait-for-device`, poi `sys.boot_completed`.
3. Installa l'APK, avvia l'app e cerca nel logcat crash ed eccezioni del package.

Usa immagini "Google APIs": lì `adb root` funziona, quindi puoi cambiare data e ora per provare scadenze e notifiche. Inoltre l'emulatore non ha il Play Store, proprio come il telefono LineageOS.

**Controllo della UI**

Fai gli screenshot con `adb exec-out screencap -p > tmp/nome.png` e **guardali davvero**. Per ogni schermata toccata controlla:

- tema chiaro e scuro;
- stile Sobrio e Sportivo;
- testo ingrandito (scala font 1.3).

Correggi tutto ciò che non è all'altezza di un'app curata.

**Altro**

- Puoi caricare dati di prova con un menu sviluppatore nascosto, presente solo nella build `debug` e mai in release.
- Se non hai un emulatore funzionante, usa test di screenshot su JVM (Roborazzi + Robolectric) per le schermate principali, e annotalo in DECISIONI.
- Screenshot e file temporanei vanno in `tmp/`, che è esclusa da git.

## Stack (vincolante)

- **Base**: Kotlin, Jetpack Compose e Material 3, con una sola activity. Navigation Compose con route type-safe (kotlinx.serialization).
- **Architettura** a tre livelli:
  - `ui`: Compose + ViewModel, con stato immutabile esposto come `StateFlow` ed eventi unidirezionali;
  - `domain`: use case e logica pura;
  - `data`: Room, DataStore e file.
- **DI**: Hilt con KSP. Niente kapt.
- **Database**: Room con `exportSchema = true` e schemi in `app/schemas`, versionati in git. Dalla prima release in poi solo migrazioni esplicite e testate. **Mai** `fallbackToDestructiveMigration`: sono dati reali.
- **Impostazioni**: DataStore Preferences.
- **Date e ore**: `java.time`.
- **Notifiche**: AlarmManager, più WorkManager come rete di sicurezza (dettagli in SPEC §8).
- **Grafici**: Vico.
- **Calendario**: la libreria Calendar di kizitonwose per Compose, oppure un'implementazione propria se più semplice (annotalo).
- **Allegati**: immagini con Coil. Per scegliere file e foto usa il Photo Picker e lo Storage Access Framework, senza permessi di storage.
- **Versioni**: le ultime stabili compatibili con l'Android Gradle Plugin del progetto, tutte in `gradle/libs.versions.toml`. Niente alpha o beta senza un motivo scritto in DECISIONI.
- **SDK**: `minSdk 33`. Per `compileSdk` e `targetSdk` usa la più alta API stabile installata (almeno 36). Gestisci edge-to-edge e predictive back.

## Vincoli non negoziabili

- **L'app è 100% offline.**
  - Nessun permesso `INTERNET`.
  - Niente Firebase, analytics o crash reporting.
  - Nessuna dipendenza da Google Play Services: l'app deve funzionare identica su LineageOS senza GMS.
  - I font sono inclusi nell'APK (niente downloadable fonts).
- `android:allowBackup="false"`: i dati si salvano con l'export CSV dell'app.
- Nessuna stringa visibile hardcoded: tutto va in `res/values/strings.xml` (italiano), con `plurals` dove serve, pronto per una futura `values-en`.
- Formati italiani:
  - km con il punto delle migliaia (`38.200 km`);
  - valuta con `NumberFormat.getCurrencyInstance(Locale.ITALY)`;
  - date localizzate.
- Gli importi si salvano in centesimi (`Long`). Mai `Double` per i soldi.
- Non committare mai keystore, password, `local.properties`, `build/`, `dist/` o `tmp/`.
- Nella build release non ci sono dati di esempio.

## Convenzioni di codice

- Identificatori in inglese. Fanno eccezione le costanti enum che finiscono in database e CSV: usano i codici italiani della SPEC (es. `VehicleType.MOTO`), perché il CSV deve essere leggibile da Davide.
- Package per feature: `it.davide.mygarage.feature.<nome>`, più `core.database`, `core.domain`, `core.designsystem`, `core.notifications` e `core.backup`.
- Commenti in italiano, solo per spiegare il perché.
- La logica di dominio sta in classi pure con unit test. Comprende scadenze e ricorrenze, revisione, stato km, stima km, consumi, durata dei componenti e CSV. Senza test verdi su questa logica non si passa alla milestone successiva.
- Composable piccoli. I componenti del design system hanno `@Preview` per stile Sobrio e Sportivo e per tema chiaro e scuro.

## Release finale (milestone M12)

**Firma**

- Genera con `keytool` un keystore personale in `~/.mygarage/mygarage-release.jks` (su Windows `%USERPROFILE%\.mygarage\`), con password casuali robuste.
- Scrivi le password in `keystore.properties` nella root del progetto (escluso da git), che `build.gradle.kts` legge.
- In ambiente B il keystore vive dentro la VM. Nel riepilogo finale e in `LEGGIMI.txt` ricorda a Davide di copiarlo fuori dalla VM, insieme a `keystore.properties`, prima di eliminarla o ripristinarla.

**Build**

- Attiva R8 (`isMinifyEnabled` e `isShrinkResources`) con le regole necessarie.
- Fai uno smoke test completo della build **release** sull'emulatore.
- Versione `1.0.0`, `versionCode 1`.

**Consegna**

- Consegna `dist/MyGarage-v1.0.0.apk` e `dist/LEGGIMI.txt` (vedi roadmap M12).
- L'ultimo messaggio della sessione è un riepilogo per Davide: cosa contiene l'app, i limiti noti e i passi per installarla.
