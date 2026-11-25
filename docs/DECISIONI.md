# Decisioni

Formato: data, contesto, scelta, motivo.

- **2026-11-25 · Package.** Il wizard aveva creato `it.purpleeyecrow.mygarage`. Uso `it.davide.mygarage`, come chiedono CLAUDE.md e la roadmap M0.
- **2026-11-25 · Compose BOM 2026.09.00.** La 2026.11.01 richiede `compileSdk` 37.1, ma è installata solo la piattaforma 37.0 e non posso installare software di sistema senza chiedere. È l'ultima compatibile; il warning lint `GradleDependency` resta per questo.
- **2026-11-25 · Room 2.8.5 invece di Room 3.** Room 3 è un artefatto nuovo con API e driver diversi. La 2.8.5 è l'ultima stabile di `androidx.room` e si prova bene con Robolectric.
- **2026-11-25 · Kotlin compilato dentro il daemon Gradle** (`kotlin.compiler.execution.strategy=in-process`). La memoria del PC è poca e così c'è un processo in meno.
- **2026-11-25 · `dataExtractionRules` che esclude tutto.** Con `allowBackup=false` il trasferimento tra dispositivi può restare attivo su Android 12+: i dati si spostano solo con l'export dell'app.
- **2026-11-25 · Entità Room usate anche come modelli di dominio.** Sono data class senza logica: duplicarle avrebbe aggiunto solo conversioni. La logica sta comunque in classi pure.
- **2026-11-25 · Lint `UnusedResources` durante lo sviluppo.** Le icone si importano in blocco; quelle inutilizzate si tolgono in M11.
- **2026-11-25 · Categorie come enum.** La SPEC §15 non prevede una tabella per le categorie: sono un enum, con i nomi in `strings.xml`. Il "seed" riguarda quindi i 175 tipi di intervento, allineati al JSON a ogni avvio.
- **2026-11-25 · Contatori d'uso ricavati.** `use_count` e `last_used_at` si ricalcolano dagli eventi dopo ogni salvataggio, eliminazione e import: non possono disallinearsi.
- **2026-11-25 · Ricerca "catena" su un'auto.** Restano "Catena distribuzione" e "Tendicatena distribuzione", che la SPEC §16 prevede per le auto. Le voci della catena di trasmissione non compaiono.
- **2026-11-25 · Tipi personalizzati per tutti i mezzi.** Alla creazione si sceglie solo la categoria, quindi valgono per "AMSF".
- **2026-11-25 · Una lettura km per ogni evento e rifornimento.** Non si condividono tra eventi diversi; il controllo "non usata da altro" resta per i dati importati a mano.
- **2026-11-25 · Sostituzioni registrate a posteriori.** La SPEC non le cita, ma chi ricopia vecchie fatture le inserisce in ordine sparso: il periodo si colloca al suo posto nella storia della posizione, senza toccare il componente montato oggi.
- **2026-11-25 · Preavvisi.** Se il telefono era spento si recupera solo il preavviso più recente. Non partono quelli il cui giorno precede la creazione della scadenza. Al massimo una notifica al giorno per scadenza.
- **2026-11-25 · Richiesta km.** Si ripete ogni N giorni, non ogni giorno: la SPEC la chiama "periodica" e la frequenza è un'impostazione.
- **2026-11-25 · Spesa per categoria con una sola voce senza costo.** Il totale va alla categoria di quella voce, perché non c'è nulla da ripartire. "Non ripartito" resta per gli eventi con più voci.
- **2026-11-25 · Periodo parziale.** La fine del periodo si limita a oggi: altrimenti l'anno in corso sarebbe sempre segnalato come parziale.
- **2026-11-25 · Scadenza da completare.** La risposta "Non lo so" sull'ultima revisione crea una scadenza attiva senza data, mostrata come "Data da inserire" e in fondo all'ordine di urgenza.
- **2026-11-25 · Illustrazioni in un asset di testo.** Le 24 illustrazioni sono descritte in `assets/art/vehicles.txt` (ruolo + path SVG) e disegnate da un solo renderer, invece di 48 file XML. Il colore della carrozzeria si applica al ruolo `body`; ombre e bordi si ricavano da lì, così restano leggibili su carrozzerie chiare e scure.
- **2026-11-25 · Lingua fissata in italiano.** L'app imposta la propria lingua con `LocaleManager`: i testi di Material (calendario compreso) sono in italiano anche su un telefono in un'altra lingua.
- **2026-11-25 · Componenti alla creazione del mezzo.** Un interruttore nel form apre la scheda Componenti dopo il salvataggio, invece di allungare il form.
- **2026-11-25 · M3 e M4 in un commit.** Il form dell'evento e il flusso dei componenti condividono le stesse schermate: le due milestone sono verificate e committate insieme.
- **2026-11-25 · Scheda della voce.** Per le voci con un componente si apre da sola. Chiuderla trascinando vale come conferma, così i dati scritti non si perdono. Sulle voci già salvate non si cambia il treno montato: per quello si elimina la voce e si rifà.
- **2026-11-25 · Costo totale.** Finché non lo si tocca segue la somma delle voci; dopo, la somma resta scritta sotto il campo.
- **2026-11-25 · Filtri dello storico.** I rifornimenti non hanno categoria, officina e voci: quei filtri e la ricerca testuale li nascondono.
- **2026-11-25 · Menu sviluppatore.** È in `src/debug`; in `src/release` c'è una versione vuota. I suoi testi non sono in `strings.xml` perché non arrivano mai a una build release.
- **2026-11-25 · Km delle pratiche.** Per un evento con sole voci `PRATICHE` i km partono vuoti invece che precompilati: pagando l'assicurazione si sarebbe salvato l'ultimo km noto come lettura di oggi, falsando la stima.
- **2026-11-25 · Limiti proposti.** In Tagliando e Personalizzata, scrivendo l'intervallo si propone il primo limite da oggi e dall'ultimo km noto, finché non lo si modifica.
- **2026-11-25 · "Data o km".** Basta uno dei due limiti per salvare; si può usare la scadenza anche conoscendone uno solo.
- **2026-11-25 · Scadenze annullate.** Lo stato `ANNULLATA` si imposta dal menu della scadenza, e da lì si riattiva.
- **2026-11-25 · Registro prima della notifica.** Le chiavi si scrivono prima di mostrare la notifica: in caso di errore è meglio un avviso in meno che lo stesso avviso due volte. Senza permesso non si scrive nulla, così gli avvisi ripartono quando lo si concede.
- **2026-11-25 · Worker un'ora dopo l'allarme.** Il WorkManager da 24 h parte sfasato di un'ora: se l'allarme ha funzionato, il registro lo rende innocuo.
- **2026-11-25 · Ora del controllo.** Ogni controllo prima dell'orario scelto non notifica nulla, nemmeno dopo un riavvio notturno.
