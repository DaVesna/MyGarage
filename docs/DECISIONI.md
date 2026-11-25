# Decisioni

Formato: data, contesto, scelta, motivo.

- **2026-11-25 · Package.** Il wizard aveva creato `it.purpleeyecrow.mygarage`. Uso `it.davide.mygarage`, come chiedono CLAUDE.md e la roadmap M0.
- **2026-11-25 · Compose BOM 2026.09.00.** La 2026.11.01 richiede `compileSdk` 37.1, ma è installata solo la piattaforma 37.0 e non posso installare software di sistema senza chiedere. È l'ultima compatibile; il warning lint `GradleDependency` resta per questo.
- **2026-11-25 · Room 2.8.5 invece di Room 3.** Room 3 è un artefatto nuovo con API e driver diversi. La 2.8.5 è l'ultima stabile di `androidx.room` e si prova bene con Robolectric.
- **2026-11-25 · Kotlin compilato dentro il daemon Gradle** (`kotlin.compiler.execution.strategy=in-process`). La memoria del PC è poca e così c'è un processo in meno.
- **2026-11-25 · `dataExtractionRules` che esclude tutto.** Con `allowBackup=false` il trasferimento tra dispositivi può restare attivo su Android 12+: i dati si spostano solo con l'export dell'app.
- **2026-11-25 · Entità Room usate anche come modelli di dominio.** Sono data class senza logica: duplicarle avrebbe aggiunto solo conversioni. La logica sta comunque in classi pure.
- **2026-11-25 · Lint `UnusedResources` durante lo sviluppo.** Le icone si importano in blocco; quelle inutilizzate si tolgono in M11.
