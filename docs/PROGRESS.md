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
