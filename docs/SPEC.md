# MyGarage: specifica funzionale v1

## 1. Visione

MyGarage è un'app personale e offline per registrare cosa si fa ai propri mezzi e non dimenticare cosa c'è da fare. Deve rispondere al volo a tre domande:

- Cosa devo fare a breve, e su quale mezzo?
- Cosa ho fatto, quando, a quanti km e quanto ho speso?
- Quanto durano le cose (gomme, catena, batteria…) e quanto mi costa ogni mezzo?

Principi:

- Inserimento veloce: pochi campi obbligatori e valori precompilati (oggi, ultimo km noto, ultimo ricambio usato).
- Dati sempre esportabili in un formato leggibile.
- Nessuna dipendenza da servizi esterni.

## 2. Navigazione e schermate

La barra di navigazione in basso ha quattro voci: Garage, Calendario, Statistiche, Impostazioni.

### Onboarding (primo avvio)

1. Benvenuto.
2. Spiegazione e richiesta del permesso per le notifiche.
3. Consiglio di escludere l'app dall'ottimizzazione batteria, con un pulsante che porta all'impostazione.
4. Scelta tra "Aggiungi il primo mezzo" e "Importa un backup".

### Garage

- In alto la sezione "In arrivo", con fino a 5 elementi, i più urgenti tra tutti i mezzi.
- Sotto, la griglia dei mezzi attivi (2 colonne su telefono).
- Dal menu si vedono anche i mezzi archiviati.
- FAB "Aggiungi mezzo".

### Dettaglio mezzo

- **Intestazione**: illustrazione, nome, marca e modello, contachilometri a rulli con l'ultimo km noto e la sua data.
- **Schede**:
  - Panoramica: prossime scadenze, "Prossimi lavori" a km, ultimi 3 interventi, spesa e km dell'anno in corso.
  - Storico.
  - Scadenze.
  - Componenti.
  - Consumi.
- **FAB** con quattro azioni: Intervento, Scadenza, Rifornimento, Lettura km.
- **Menu**: Modifica, Richiesta km sì/no, Archivia, Elimina.

### Form

Mezzo, evento, scadenza e rifornimento si aprono a schermo intero. La lettura km è un dialog.

## 3. Mezzi

Tipi (codici): `AUTO`, `MOTO`, `SCOOTER`, `FURGONE`.

Solo il nome è obbligatorio. Tutti gli altri campi sono sempre visibili ma facoltativi.

| Campo | Note |
|---|---|
| nome | obbligatorio, es. "Ténéré" |
| tipo | scelto in alto con 4 grandi pulsanti con icona |
| marca, modello, versione | testo libero |
| anno | numero |
| targa | maiuscolo automatico |
| numero di telaio | maiuscolo automatico |
| alimentazione | `BENZINA`, `DIESEL`, `GPL_BENZINA`, `METANO_BENZINA`, `IBRIDA_BENZINA`, `IBRIDA_DIESEL`, `IBRIDA_PLUGIN`, `ELETTRICA`, `ALTRO` |
| cilindrata | cc |
| data di prima immatricolazione | usata per la revisione (§7) |
| data di acquisto, km all'acquisto | |
| km attuali | solo in creazione; generano la prima lettura |
| illustrazione e colore carrozzeria | §14 |
| colore etichetta | identifica il mezzo in calendario e grafici; assegnato in automatico con il primo libero della palette, modificabile |
| note | |

Il form è ordinato così: in alto tipo e aspetto (parte visuale), poi il nome, poi le sezioni compatte "Dati del mezzo", "Immatricolazione e acquisto" e "Note".

**Archiviazione.** Il mezzo sparisce dal Garage e dal calendario (salvo il filtro "mostra archiviati") e le sue scadenze smettono di notificare. I dati restano consultabili e il mezzo si può ripristinare.

**Eliminazione.** Un dialog spiega che verrà cancellato tutto: eventi, allegati, scadenze, rifornimenti, componenti e letture. In alternativa propone di archiviare o di esportare prima. La cancellazione è definitiva e comprende i file allegati.

## 4. Chilometri

- La timeline km di un mezzo è la tabella `odometer_reading`. Ogni evento, rifornimento o lettura libera con i km crea o aggiorna una lettura; il campo `source` indica da dove arriva.
- **Ultimo km noto**: la lettura con la data più recente (a parità di data, quella con più km).
- **Stima oggi**: si calcola con almeno 2 letture distanti almeno 30 giorni.
  - Si prende la media km/giorno degli ultimi 365 giorni (o del periodo disponibile) e la si proietta dall'ultima lettura.
  - Si mostra sempre come "circa" e non si usa mai per le notifiche.
- **Validazione**: compare un avviso se i km inseriti sono inferiori a una lettura con data precedente, o superiori a una lettura con data successiva.
  - L'avviso mostra i valori in conflitto e offre "Salva comunque" o "Correggi".
  - Non blocca mai il salvataggio.
- **Richiesta periodica**: vale per ogni mezzo attivo con la richiesta abilitata.
  - Se l'ultima lettura è più vecchia di N giorni (default 14), all'orario delle notifiche arriva una notifica che chiede di aggiornare i km.
  - Azioni: "Aggiorna" apre il dialog lettura km del mezzo; "Non chiedere più" disabilita la richiesta per quel mezzo.
  - Si riattiva dal menu del mezzo o dalle Impostazioni, dove ci sono anche l'interruttore generale e la frequenza (7, 14 o 30 giorni).

## 5. Interventi (eventi)

Un **evento** è una visita in officina o un lavoro fai-da-te in una certa data, con una o più **voci**.

### Campi dell'evento

| Campo | Regole |
|---|---|
| data | default oggi |
| km | precompilati con l'ultimo km noto; obbligatori, salvo che tutte le voci appartengano alla categoria `PRATICHE` |
| titolo | facoltativo (es. "Tagliando 40.000"); se vuoto si mostra "nome prima voce + e altre N" |
| voci | almeno una |
| costo totale | facoltativo; se le voci hanno costi e il totale è vuoto, si propone la somma; modificabile |
| esecuzione | `OFFICINA` o `FAI_DA_TE`, facoltativa |
| nome officina | autocompletamento dai nomi già usati |
| note, allegati | |

### Campi della voce

| Campo | Regole |
|---|---|
| tipo di intervento | dal catalogo o personalizzato |
| costo | facoltativo |
| ricambio | marca, modello e specifica (es. "10W-40", "150/70 R18"), precompilati dall'ultima volta che si è usato lo stesso tipo su quel mezzo |
| quantità | facoltativa, con unità libera |
| note | |

Se il tipo di intervento è un componente con ciclo di vita, parte il flusso del §6.

### Ricerca dell'intervento (bottom sheet)

- Il campo di ricerca si apre con la tastiera già attiva.
- Mentre si scrive, i risultati compaiono ordinati per pertinenza:
  - la ricerca è su nome e sinonimi;
  - non distingue maiuscole e accenti;
  - mostra solo gli interventi adatti al tipo di mezzo.
- Senza testo si vedono gli interventi usati più di recente, poi le categorie espandibili.
- In fondo ai risultati c'è sempre la voce **"Aggiungi «testo» come nuovo intervento"**. Dopo la scelta della categoria, il nuovo tipo viene salvato come personalizzato e riproposto nelle ricerche successive.
- Si possono aggiungere più voci senza chiudere il sheet: selezione multipla, con un contatore.

### Allegati

- Fonti: galleria (Photo Picker), fotocamera, PDF e immagini da file (SAF).
- Vengono copiati nello storage interno, in `files/attachments/`.
- Le immagini vengono ridimensionate a massimo 2048 px sul lato lungo, in JPEG con qualità 85.
- Nel dettaglio dell'evento si vede l'anteprima. Le immagini si aprono a schermo intero; i PDF con un'app esterna, via FileProvider.

### Dopo il salvataggio

Se una voce corrisponde (stesso tipo di intervento) a una scadenza attiva del mezzo, l'app propone: "Chiudere la scadenza «X»?" (§7).

### Storico

- Timeline raggruppata per anno e mese.
- Ogni riga mostra data, titolo, km, costo, icona della categoria e un indicatore se ci sono allegati.
- Filtri: categoria, anno, officina o fai-da-te.
- La ricerca testuale copre voci, ricambi, officina e note.
- Un interruttore "Mostra rifornimenti" è spento di default.

### Eliminazione di un evento

Vengono rimossi le voci, gli allegati (file compresi) e la lettura km collegata, se non è usata da altro. Per gli effetti su componenti e scadenze valgono le regole dei §6 e §7.

## 6. Componenti con ciclo di vita

### Tipi e posizioni

| Tipo (`kind`) | Mezzi | Slot |
|---|---|---|
| `PNEUMATICO` | MOTO, SCOOTER | `ANTERIORE`, `POSTERIORE` |
| `PNEUMATICO` | AUTO, FURGONE | `TRENO`, con stagione `ESTIVO`, `INVERNALE` o `QUATTRO_STAGIONI` |
| `PASTIGLIE`, `DISCHI` | tutti | `ANTERIORE`, `POSTERIORE` |
| `AMMORTIZZATORI` | AUTO, FURGONE | `ANTERIORE`, `POSTERIORE` |
| `BATTERIA`, `FRIZIONE`, `CINGHIA_DISTRIBUZIONE`, `CINGHIA_SERVIZI` | come da catalogo | `UNICO` |
| `CATENA` (kit trasmissione) | MOTO | `UNICO` |
| `CINGHIA_TRASMISSIONE` | MOTO, SCOOTER | `UNICO` |

### Il componente

Un componente ha:

- tipo e slot; stagione (solo per i pneumatici di auto e furgoni);
- marca, modello, specifica (es. la misura);
- informazioni di produzione (es. DOT 2425) e note;
- stato: `MONTATO`, `IN_DEPOSITO` o `DISMESSO`;
- uno o più **periodi di montaggio**, ognuno con inizio e fine (data e km).

**Km percorsi** = somma dei km dei periodi. Per un periodo ancora aperto si usa l'ultimo km noto meno i km di inizio. Se i km di inizio non sono noti, la durata non si calcola e si mostra "km iniziali sconosciuti".

### Flussi

- **Sostituzione**: parte da una voce con un tipo di componente, es. "Sostituzione pneumatico posteriore" o "Kit trasmissione".
  - Si apre il sheet "Componente nuovo" con marca, modello, specifica e info di produzione, precompilati dall'ultimo componente dello stesso slot.
  - Al salvataggio, il componente montato in quello slot viene chiuso alla data e ai km dell'evento (`DISMESSO`), e il nuovo viene creato `MONTATO` con un periodo aperto.
  - Per auto e furgoni, il treno vecchio può andare `IN_DEPOSITO` invece che `DISMESSO`: la scelta è nel sheet, di default `DISMESSO`.
- **Cambio stagionale** (auto e furgoni, voce con slot `CAMBIO_STAGIONALE`):
  - un sheet chiede quale treno montare, tra quelli già `IN_DEPOSITO` o uno nuovo;
  - il treno montato chiude il suo periodo e va `IN_DEPOSITO`;
  - quello scelto apre un nuovo periodo.
- **Componenti attuali**: dalla scheda Componenti, o alla creazione del mezzo, si registra cosa è montato adesso, con i km di montaggio facoltativi.
- **Modifica dell'evento**: se cambiano data o km di un evento, si aggiornano i periodi collegati (`start_item_id` / `end_item_id`).
- **Eliminazione di un evento** che ha agito su un componente:
  - se è l'ultima operazione su quello slot, viene annullata: si riapre il componente precedente e si elimina quello creato;
  - altrimenti compare un avviso e i componenti restano come sono.

### Scheda Componenti

- Per ogni slot: il componente montato con marca, modello, km percorsi e tempo d'uso.
- I set in deposito, con i km già percorsi.
- Lo storico dei componenti dismessi, con la durata in km e in mesi.
- Una vista **Confronto** che ordina i componenti dismessi dello stesso tipo e slot per km di durata, per capire quale marca o modello dura di più.

## 7. Scadenze

### Campi

| Campo | Valori |
|---|---|
| mezzo, titolo | |
| modello | `ASSICURAZIONE`, `BOLLO`, `REVISIONE`, `TAGLIANDO`, `PERSONALIZZATA` |
| tipo di intervento collegato | facoltativo |
| tipo | `DATA`, `KM`, `DATA_O_KM` |
| data di scadenza, km di scadenza | secondo il tipo |
| ricorrenza | intervallo in mesi e/o km; base `NESSUNA`, `DA_SCADENZA` o `DA_COMPLETAMENTO` |
| preavvisi | giorni prima, default dalle Impostazioni |
| ripetizione dopo la scadenza | sì/no |
| note | |
| stato | `ATTIVA`, `COMPLETATA`, `ANNULLATA` |

Le occorrenze della stessa ricorrenza condividono un `series_id`.

### Modelli (precompilano il form)

- **Assicurazione**: a data, ogni 12 mesi, da scadenza, intervento "Assicurazione RCA: rinnovo".
- **Bollo**: a data, ogni 12 mesi, da scadenza, intervento "Bollo: pagamento".
- **Revisione**: a data, calcolata come spiegato sotto, intervento "Revisione".
- **Tagliando**: "data o km", intervalli scelti dall'utente, dal completamento.
- **Personalizzata**: tutto libero, es. "olio ogni 10.000 km" o "gioco valvole ogni 40.000 km".

### Regole di calcolo

- **Ricorrenza `DA_SCADENZA`**: la successiva è la scadenza precedente più l'intervallo. Pagando prima, l'anniversario non cambia.
- **Ricorrenza `DA_COMPLETAMENTO`**: la successiva è la data (e i km) del completamento più l'intervallo.
- **Somma dei mesi**: se il giorno non esiste nel mese di arrivo, si usa l'ultimo giorno del mese (31/01 + 1 mese = 28 o 29/02).
- **Revisione**: scade sempre l'ultimo giorno del mese.
  - La prima scade nel mese di prima immatricolazione, 4 anni dopo.
  - Le successive scadono nel mese dell'ultima revisione, 2 anni dopo.
  - Se il mezzo ha la data di immatricolazione e non ha revisioni attive, l'app crea la prossima. Se l'immatricolazione è più vecchia di 4 anni, prima chiede "Quando hai fatto l'ultima revisione?", con l'opzione "Non lo so", che lascia la scadenza da completare a mano.
  - Se la data di immatricolazione non c'è, quando si registra un intervento "Revisione" l'app propone di creare la scadenza successiva a 2 anni.
- **`DATA_O_KM`**: la scadenza scatta al primo dei due limiti raggiunto. Le notifiche riguardano solo la parte a data.
- **Parte a km**: non genera notifiche (scelta di Davide). Nell'app si confronta con l'ultimo km noto: "mancano 800 km" oppure "superata di 300 km". Lo stato è `VICINA` quando mancano un numero di km pari o inferiore alla soglia delle Impostazioni (default 1.000 km).

### Stati e ordinamento

Dal più urgente al meno urgente:

1. **Scaduta**: data passata o km superati.
2. **In scadenza**: entro 30 giorni.
3. **Vicina**: per km, entro la soglia.
4. **Ok**.

### Completamento

- **"Segna come fatto"** apre il form evento precompilato (mezzo, oggi, ultimo km, voce collegata). Al salvataggio la scadenza diventa `COMPLETATA`, con il riferimento all'evento; se è ricorrente, nasce l'occorrenza successiva.
- **"Segna come fatto senza intervento"** (es. bollo pagato) chiede solo la data.
- **Eliminazione dell'evento che aveva completato una scadenza**: se l'occorrenza successiva non è stata modificata, viene eliminata e la scadenza torna `ATTIVA`; altrimenti compare un avviso.

### Prossimi lavori

Nella Panoramica del mezzo si vedono tutte le scadenze con una parte a km, ordinate per km mancanti. Il riepilogo indica l'ultimo km noto e la sua data, es. "Ultimo dato: 38.200 km il 12 ott. Cambio olio tra 800 km, gioco valvole tra 1.800 km."

## 8. Notifiche

### Canali

- "Scadenze" (importanza alta).
- "Chilometri" (importanza normale).
- "Sistema", per la notifica di prova.

### Programmazione

- Un allarme giornaliero all'orario delle notifiche (default 09:00), con `AlarmManager.setExactAndAllowWhileIdle` e il permesso `USE_EXACT_ALARM` (app di promemoria per uso personale). Quando scatta, calcola cosa notificare e si riprogramma per il giorno dopo.
- Riprogrammazione:
  - su `BOOT_COMPLETED`, `MY_PACKAGE_REPLACED`, `TIME_SET` e `TIMEZONE_CHANGED`;
  - all'apertura dell'app;
  - dopo ogni modifica a scadenze o impostazioni.
- Un WorkManager periodico (24 h) fa da rete di sicurezza e recupera i giorni saltati.
- La tabella `notification_log` (scadenza o mezzo, chiave del preavviso, data) garantisce che la stessa notifica non parta mai due volte, anche quando partono sia l'allarme sia il worker.

### Contenuti e azioni

- Preavviso: "Assicurazione, Ténéré: scade tra 7 giorni (16 nov)".
- Il giorno stesso: "scade oggi".
- Dopo la scadenza, se la ripetizione è attiva, una notifica al giorno: "scaduta da 3 giorni".
- Azioni:
  - "Fatto" apre il completamento;
  - "Domani" rimanda di un giorno (`snoozed_until`).
- Più notifiche nello stesso giorno vengono raggruppate, con un riepilogo.
- Per la richiesta dei km vedi §4.

### Permessi e affidabilità

- `POST_NOTIFICATIONS` si chiede nell'onboarding, con una spiegazione. Se viene negato, le Impostazioni mostrano un banner per concederlo.
- La schermata "Affidabilità notifiche" contiene:
  - lo stato del permesso notifiche, degli allarmi esatti e dell'ottimizzazione batteria;
  - un pulsante che chiede l'esclusione dall'ottimizzazione (`REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`);
  - un testo che spiega che su OnePlus va impostato "Non ottimizzare", altrimenti il sistema può bloccare i promemoria;
  - il pulsante "Invia notifica di prova".
- I mezzi archiviati e le scadenze completate o annullate non notificano.

## 9. Calendario

- C'è un unico calendario per tutti i mezzi. La settimana inizia di lunedì.
- **Vista Mese**: una griglia con fino a 3 indicatori colorati per giorno (colore etichetta del mezzo) più "+N". Sotto, l'agenda del giorno selezionato.
- **Vista Elenco**: una cronologia continua, passata e futura, centrata su oggi.
- Il pulsante "Oggi" riporta alla data corrente.
- **Contenuti**:
  - le scadenze, sulla data di scadenza (solo la parte a data);
  - gli eventi, sulla loro data;
  - i rifornimenti, nascosti di default.

  Le letture km non compaiono.
- **Filtri** (chip): mezzi (selezione multipla), tipo (scadenze, interventi, rifornimenti), mostra archiviati.
- **Interazioni**:
  - un tocco su un elemento apre il dettaglio;
  - una pressione lunga su un giorno propone "Nuova scadenza" o "Nuovo intervento" con quella data.

## 10. Rifornimenti e consumi

### Campi

| Campo | Regole |
|---|---|
| mezzo, data, km | obbligatori |
| carburante | tra quelli compatibili con l'alimentazione: `GPL_BENZINA` → GPL o BENZINA; `METANO_BENZINA` → METANO o BENZINA; `IBRIDA_PLUGIN` → BENZINA o ELETTRICO; `ELETTRICA` → ELETTRICO |
| quantità, prezzo unitario, totale | bastano due su tre, il terzo si calcola |
| pieno | sì/no, default sì |
| rifornimento precedente non registrato | sì/no, default no |
| distributore | autocompletamento |
| note | |

Unità: litri per benzina, diesel e GPL; kg per il metano; kWh per l'elettrico. Il prezzo unitario ha 3 decimali.

### Calcolo dei consumi

Il calcolo si fa separatamente per ogni carburante.

- **Consumo di un segmento** (tra due pieni consecutivi dello stesso carburante): la quantità dei rifornimenti di quel carburante dopo il primo pieno, fino al secondo incluso, divisa per i km percorsi tra i due pieni.
- I segmenti con un "precedente non registrato" sono esclusi.
- **Media del periodo**: la somma delle quantità dei segmenti validi divisa per la somma dei loro km.
- Per i mezzi bifuel il valore è indicativo, e va mostrato come tale.

Unità di visualizzazione, dalle Impostazioni: km/l (default) o l/100 km. Per il metano km/kg, per l'elettrico kWh/100 km.

### Scheda Consumi

Consumo medio, ultimo consumo, spesa carburante dell'anno, elenco dei rifornimenti e grafico del consumo nel tempo.

## 11. Statistiche

Selettori: mezzo (Tutti oppure uno solo) e periodo (Ultimi 12 mesi, Anno X, Tutto).

### Contenuti

- **Indicatori**: km percorsi, spesa totale (manutenzione + carburante), costo al km, consumo medio (solo con un mezzo selezionato).
- **Spesa nel tempo**: per mese (12 mesi o anno) o per anno (Tutto), con barre impilate manutenzione/carburante.
- **Spesa per categoria di intervento**: barre orizzontali.
- **Km per anno**: barre.
- **Durata dei componenti**: tabella dei dismessi, con km e mesi.

### Regole di calcolo

- **Km nel periodo**: interpolazione lineare delle letture agli estremi del periodo. Se il periodo esce dall'intervallo coperto dalle letture, si usa il dato disponibile e si segnala "periodo parziale".
- **Spesa di un evento**: il costo totale; se manca, la somma delle voci.
- **Spesa per categoria**:
  - se le voci hanno un costo, si usa quello;
  - la parte di totale non attribuita alle voci va su "Non ripartito".
- **Dati insufficienti**: quando mancano dati, lo si dice spiegando cosa serve (es. "Servono almeno due letture km in date diverse").

## 12. Backup e trasloco (CSV)

### Export

Percorso: Impostazioni → "Esporta dati" → SAF (`ACTION_CREATE_DOCUMENT`).

Il file generato è `MyGarage_backup_AAAA-MM-GG_HHmm.zip` e contiene:

- `info.csv`: formato_versione=1, versione_app, data_export e i conteggi per file;
- `veicoli.csv`, `letture_km.csv`, `interventi.csv` (eventi), `voci_intervento.csv`, `tipi_intervento_personalizzati.csv`;
- `componenti.csv`, `periodi_montaggio.csv`, `scadenze.csv`, `rifornimenti.csv`, `allegati.csv`, `impostazioni.csv`;
- la cartella `allegati/` con i file.

### Formato, pensato per Excel italiano

- UTF-8 con BOM e separatore `;`.
- Virgolette secondo RFC 4180 quando servono; gli a capo nelle note sono gestiti.
- Date `AAAA-MM-GG`, ore `HH:mm`.
- Decimali con la virgola, senza separatore delle migliaia; importi in euro con 2 decimali (es. `45,50`).
- Booleani `sì`/`no`; enum con i codici di questa SPEC.
- Intestazioni in italiano, minuscole, con underscore.
- Oltre agli id ci sono colonne di comodo leggibili (es. `veicolo_nome` in interventi.csv, `tipo_intervento_nome` nelle voci), che l'import ignora.

### Import

Percorso: Impostazioni → "Importa dati" → scelta del file ZIP.

1. Validazione: versione del formato, presenza dei file, intestazioni, riferimenti tra file.
2. Riepilogo, es. "3 mezzi, 124 interventi, … I dati attuali verranno sostituiti", con conferma.
3. Backup di sicurezza automatico dei dati attuali nello storage interno. Si conservano gli ultimi 3, ripristinabili dalle Impostazioni.
4. Sostituzione dei dati in un'unica transazione, poi copia degli allegati.
5. Riprogrammazione delle notifiche.

In caso di errore, il messaggio indica file e riga, e i dati non vengono toccati.

### Promemoria di backup

Le Impostazioni mostrano la data dell'ultimo export. Nel Garage compare un banner discreto se sono passati più di 60 giorni; si può chiudere per 30 giorni.

## 13. Impostazioni

- **Aspetto**: tema (Sistema, Chiaro, Scuro) e stile (Sobrio, Sportivo), con anteprima.
- **Notifiche**: orario, preavvisi predefiniti (30, 7 e 0 giorni, modificabili), ripetizione dopo la scadenza, Affidabilità notifiche.
- **Chilometri**:
  - richiesta periodica (sì/no e frequenza);
  - elenco dei mezzi con la richiesta disattivata, riattivabili;
  - soglia "vicina" in km.
- **Consumi**: unità di visualizzazione.
- **Catalogo**: tipi di intervento personalizzati.
- **Dati**: esporta, importa, backup di sicurezza, data dell'ultimo export.
- **Info**: versione e licenze open source (font compresi).

## 14. Design

**Direzione.** Stile Google/Material 3 curato, ispirato all'ordine e alla chiarezza di Fuelio, con un'identità propria legata al mondo dell'officina e del cruscotto. C'è un solo elemento memorabile, il **contachilometri a rulli**; tutto il resto resta sobrio e disciplinato.

### Stili

Due stili scelti dall'utente, ciascuno in tema chiaro e scuro. Non si usa il colore dinamico di sistema.

**Sobrio, "officina in ordine"**: grafite e blu acciaio, con un accento ambra come una spia del cruscotto. Angoli medi (card 16 dp, controlli 12 dp).

| Ruolo | Chiaro | Scuro |
|---|---|---|
| primary | #35607A | #9CC3DD |
| secondary | #5F6B73 | #B9C3CA |
| tertiary (accento) | #B7791F | #F0B44C |
| background | #F6F7F8 | #131619 |
| surface | #FFFFFF | #1B2025 |
| onSurface | #1A1D20 | #E3E6E9 |

**Sportivo, "pit lane"**: rosso corsa, carbonio e giallo.

- Angoli più netti (card 8 dp, controlli 6 dp).
- Titoli in Barlow Semi Condensed SemiBold.
- Nell'intestazione del mezzo, una banda diagonale nel colore etichetta, come una livrea.

| Ruolo | Chiaro | Scuro |
|---|---|---|
| primary | #C1121F | #FF5A5F |
| secondary | #2F3337 | #C4C7CB |
| tertiary | #E8A200 | #FFC233 |
| background | #F2F2F2 | #17191C |
| surface | #FFFFFF | #202327 |
| onSurface | #1B1B1B | #ECECEC |

Gli altri ruoli Material 3 (container, outline, surfaceContainer*) si derivano da questi valori, verificando il contrasto AA.

### Colori

**Colori di stato.** Sono uguali nei due stili e vanno sempre accompagnati da icona e testo, mai il solo colore. In Sportivo è l'icona con l'etichetta a distinguere il rosso di stato dal primario.

| Stato | Chiaro | Scuro |
|---|---|---|
| Scaduta | #C62828 | #FF8A80 |
| In scadenza / Vicina | #B26A00 | #FFB74D |
| Ok | #2E7D32 | #81C784 |

**Colori etichetta dei mezzi**, assegnati in quest'ordine: #1E88E5, #E53935, #43A047, #FB8C00, #8E24AA, #00ACC1, #6D4C41, #FDD835, #3949AB, #D81B60.

### Tipografia

- Barlow (licenza OFL) per tutto il testo.
- Barlow Semi Condensed per i titoli dello stile Sportivo e per il contachilometri.
- I file TTF si scaricano dal repository ufficiale del font e vanno in `res/font`; la licenza compare in Info.
- La scala tipografica Material 3 è rimappata su Barlow.
- I numeri in tabelle e statistiche sono allineati (cifre tabulari, se il font le supporta).

### Contachilometri a rulli (componente `Odometer`)

- Cifre in celle separate (almeno 6).
- Sfondo scuro anche nel tema chiaro, come un contachilometri vero, con cifre chiare.
- Nello stile Sportivo l'ultima cella è rossa.
- Quando il valore cambia, le cifre rotolano (circa 300 ms). Solo se il valore cambia davvero, e mai con "riduci animazioni" attivo.
- Sotto compare la data della lettura ("12 ott 2026") e, se disponibile, "oggi circa 38.900 km".

### Illustrazioni dei mezzi

24 vettoriali originali in vista laterale.

- Stile flat coerente: stesse proporzioni, spessori e prospettiva.
- Nessun modello reale riconoscibile e nessun marchio.
- Due livelli:
  - carrozzeria, colorabile con il colore scelto;
  - dettagli fissi (vetri, ruote, ombre, fari), leggibili sia su carrozzeria chiara sia scura.

| Tipo | Varianti |
|---|---|
| AUTO | utilitaria, berlina, station wagon, SUV, coupé, monovolume |
| MOTO | naked, sportiva carenata, enduro/adventure, custom, turistica, motard/cross |
| SCOOTER | classico a ruote piccole, ruote alte, maxi-scooter, tre ruote, sportivo, compatto elettrico |
| FURGONE | compatto, medio, grande a tetto alto, pick-up, cassonato, minibus |

Colori della carrozzeria:

| Colore | Codice | Colore | Codice |
|---|---|---|---|
| Bianco | #F2F2F2 | Rosso | #B3202A |
| Nero | #1F1F1F | Verde | #2E6B3F |
| Grafite | #4A4F55 | Verde militare | #5B6340 |
| Argento | #B8BCC0 | Giallo | #E9B824 |
| Blu | #1F4E9A | Arancione | #E36414 |
| Azzurro | #4FA3D9 | Sabbia | #C9B48A |

### Layout

- Superfici tonali Material 3 invece delle ombre, e non tutto è una card.
  - Storico, scadenze e rifornimenti sono righe con divisori leggeri.
  - Le card si usano solo per i mezzi nel Garage e per i riepiloghi.
- **Card del mezzo**:
  - illustrazione grande in alto, su un fondo tenue del colore etichetta;
  - nome, marca e modello, km;
  - una riga di stato con la cosa più urgente.
- Icone di categoria da Material Symbols, importate come vettoriali (solo quelle usate), coerenti in tutta l'app.
- Edge-to-edge, insets gestiti, predictive back.
- Animazioni solo in risposta a un'azione (apertura, conferma, espansione), più il contachilometri.

### Scrittura dei testi

- Italiano semplice, maiuscola solo a inizio frase, niente etichette in MAIUSCOLO.
- I pulsanti usano verbi che dicono cosa succede: "Aggiungi mezzo", "Registra intervento", "Salva scadenza". Il messaggio di conferma usa lo stesso verbo: "Intervento registrato".
- Gli errori dicono cosa è successo e come rimediare, senza scuse. Es. "Inserisci i km: servono per calcolare la durata dei componenti."
- Gli stati vuoti invitano all'azione. Es. per lo storico vuoto: "Qui troverai gli interventi su questo mezzo. Registra il primo con il pulsante +."

### Icona e accessibilità

**Icona dell'app.** Icona adattiva originale: il quadrante di un contachilometri con la lancetta a forma di chiave inglese. Ha un livello monocromatico per le icone a tema. Il nome visualizzato è MyGarage.

**Accessibilità.**

- Target tattili da 48 dp e contrasto AA.
- contentDescription sugli elementi grafici.
- Testo fino al 200% senza tagli.
- I flussi principali sono usabili con TalkBack.

## 15. Modello dati (Room)

### Convenzioni

- Gli id sono `Long` autogenerati.
- Le date sono `LocalDate` (converter ISO); i timestamp sono `Instant`.
- Gli importi sono in centesimi (`Long`); i prezzi unitari in millesimi di euro (`Long`).
- Le quantità sono in millesimi (`Long`: ml, g, Wh).
- Le chiavi esterne hanno cascade dal veicolo. Ci sono indici sulle chiavi esterne e su (vehicle_id, date).

### Tabelle

- **`vehicle`**: id, name, type, brand, model, version, year, plate, vin, fuel_type, displacement_cc, first_registration_date, purchase_date, purchase_km, illustration_id, body_color, label_color, notes, archived, archived_at, ask_km_enabled, created_at, updated_at.
- **`odometer_reading`**: id, vehicle_id, date, km, source, note.
  - `source`: `MANUALE`, `INTERVENTO`, `RIFORNIMENTO`, `CREAZIONE`.
- **`intervention_type`**: id, catalog_key, custom_name, category_code, vehicle_types, component_kind, component_slot, hidden, last_used_at, use_count.
  - `catalog_key` è null per i tipi personalizzati.
  - `vehicle_types` è una stringa di lettere, es. "AMSF".
  - `component_slot`: `ANTERIORE`, `POSTERIORE`, `TRENO`, `UNICO`, `CAMBIO_STAGIONALE`.
- **`maintenance_event`**: id, vehicle_id, date, odometer_reading_id, title, total_cost_cents, execution, workshop_name, notes, created_at, updated_at.
- **`event_item`**: id, event_id, intervention_type_id, cost_cents, part_brand, part_model, part_spec, quantity, quantity_unit, notes, sort.
- **`attachment`**: id, event_id, file_name, original_name, mime_type, size_bytes, created_at.
- **`component`**: id, vehicle_id, kind, slot, season, brand, model, spec, production_info, status, notes, created_by_item_id, closed_by_item_id.
- **`component_period`**: id, component_id, start_date, start_km, start_item_id, end_date, end_km, end_item_id.
- **`reminder`**: id, vehicle_id, series_id, template, title, intervention_type_id, kind, due_date, due_km, interval_months, interval_km, recurrence_base, notify_offsets, repeat_after_due, status, completed_date, completed_km, completed_event_id, snoozed_until, notes, created_at, updated_at.
  - `notify_offsets` è una stringa, es. "30,7,0".
- **`notification_log`**: id, reminder_id, vehicle_id, key, sent_date.
  - `vehicle_id` serve per la richiesta dei km.
- **`refuel`**: id, vehicle_id, date, odometer_reading_id, fuel, quantity_milli, unit, unit_price_milli, total_cents, is_full, missed_previous, station, notes.
  - `fuel`: `BENZINA`, `DIESEL`, `GPL`, `METANO`, `ELETTRICO`.
  - `unit`: `L`, `KG`, `KWH`.

Le impostazioni stanno in DataStore: tema, stile, orario delle notifiche, preavvisi predefiniti, ripetizione, soglia km, unità dei consumi, richiesta km (sì/no e giorni), data dell'ultimo export, onboarding completato.

### Categorie

| Codice | Nome visualizzato |
|---|---|
| `MOTORE` | Motore e lubrificazione |
| `FILTRI` | Filtri |
| `ALIMENTAZIONE` | Alimentazione e accensione |
| `RAFFREDDAMENTO` | Raffreddamento |
| `DISTRIBUZIONE` | Distribuzione e cinghie |
| `TRASMISSIONE` | Trasmissione e frizione |
| `PNEUMATICI` | Pneumatici e ruote |
| `FRENI` | Freni |
| `SOSPENSIONI` | Sospensioni e sterzo |
| `ELETTRICO` | Impianto elettrico |
| `LUCI` | Luci |
| `CLIMA` | Clima e abitacolo |
| `CARROZZERIA` | Carrozzeria e vetri |
| `SCARICO` | Scarico ed emissioni |
| `CURA` | Pulizia e cura |
| `PRATICHE` | Pratiche e documenti |
| `ACCESSORI` | Accessori |
| `CONTROLLI` | Controlli e diagnosi |

## 16. Catalogo interventi

Formato di ogni riga: `Intervento | Mezzi | Componente (slot) | Sinonimi per la ricerca`.

- **Mezzi**: A auto, M moto, S scooter, F furgone.
- **Componente**: la voce avvia il flusso del §6. Senza slot tra parentesi si intende `UNICO`; `-` significa nessun componente.
- Le chiavi stabili (`catalog_key`) le generi tu, in inglese snake_case. Nomi e sinonimi vanno in `assets/catalog/it.json`.

```
# MOTORE
Tagliando | AMSF | - | service, manutenzione programmata
Cambio olio motore | AMSF | - | olio, lubrificante, sostituzione olio
Rabbocco olio motore | AMSF | - | aggiunta olio, rabbocco
Cambio olio cambio | AMF | - | olio trasmissione, olio cambio manuale
Cambio olio cambio automatico | AF | - | olio ATF, cambio automatico, DSG
Cambio olio differenziale | AF | - | olio ponte
Cambio olio trasmissione finale | M | - | olio cardano, coppia conica
Cambio olio trasmissione scooter | S | - | olio mozzo, olio riduttore, olio ingranaggi
Controllo gioco valvole | AMSF | - | registrazione valvole, punterie, valve check
Guarnizione coperchio punterie | AMSF | - | guarnizione testa, trasudo olio
Guarnizione testata | AMSF | - | testata
Supporti motore | AF | - | tasselli motore, silent block motore
Revisione motore | AMSF | - | rettifica, ricostruzione motore

# FILTRI
Filtro olio | AMSF | - | sostituzione filtro olio
Filtro aria | AMSF | - | filtro aspirazione
Filtro abitacolo | AF | - | antipolline, carboni attivi, filtro aria condizionata
Filtro carburante | AMSF | - | filtro gasolio, filtro benzina, filtro nafta
Filtri GPL | AF | - | filtro fase gassosa, filtro fase liquida
Filtro metano | AF | - | filtro gas
Filtro olio cambio automatico | AF | - | filtro ATF
Filtro aria trasmissione | S | - | filtro variatore, filtro cinghia

# ALIMENTAZIONE
Candele | AMSF | - | candela, accensione
Candelette | AF | - | candelette preriscaldamento, diesel
Bobine di accensione | AMSF | - | bobina, pipette
Pulizia iniettori | AMSF | - | iniettori, additivo
Sostituzione iniettori | AMSF | - | iniettore
Pulizia corpo farfallato | AMSF | - | farfalla
Sincronizzazione corpi farfallati | M | - | sincronizzazione, vacuometro, carburatori
Pulizia o revisione carburatore | MS | - | carburatore, getti, spillo
Pompa carburante | AMSF | - | pompa benzina, pompa gasolio
Taratura impianto GPL/metano | AF | - | regolazione gas, centralina gas
Revisione riduttore GPL/metano | AF | - | riduttore, vaporizzatore
Sostituzione serbatoio GPL | AF | - | bombola GPL scaduta, serbatoio 10 anni
Revisione bombole metano | AF | - | collaudo bombole

# RAFFREDDAMENTO
Sostituzione liquido refrigerante | AMSF | - | antigelo, liquido radiatore, coolant
Rabbocco liquido refrigerante | AMSF | - | antigelo, rabbocco
Radiatore | AMSF | - | sostituzione radiatore, perdita radiatore
Pompa acqua | AMSF | - | pompa liquido
Termostato | AMSF | - | valvola termostatica
Manicotti radiatore | AMSF | - | tubi acqua, manicotto
Ventola radiatore | AMSF | - | elettroventola
Vaso di espansione | AMSF | - | tappo radiatore

# DISTRIBUZIONE
Kit distribuzione | AMF | CINGHIA_DISTRIBUZIONE | cinghia distribuzione, cinghia dentata, tendicinghia, pompa acqua
Catena distribuzione | AMSF | - | catena camme
Tendicatena distribuzione | AMSF | - | tendicatena
Cinghia servizi | AF | CINGHIA_SERVIZI | cinghia alternatore, cinghia poly-v, cinghia accessori
Tendicinghia e rulli | AF | - | rullo tenditore, galoppino

# TRASMISSIONE
Kit trasmissione | M | CATENA | catena, corona, pignone, kit catena
Sostituzione catena | M | CATENA | catena
Corona o pignone | M | - | corona, pignone, rapporti
Lubrificazione catena | M | - | grasso catena, ingrassaggio catena, spray catena
Tensionamento catena | M | - | registrazione catena, gioco catena
Cinghia di trasmissione | MS | CINGHIA_TRASMISSIONE | cinghia finale, cinghia variatore, cinghia scooter
Rulli variatore | S | - | rulli, massette, variatore
Frizione centrifuga | S | - | ganasce frizione, campana frizione
Kit frizione | AMF | FRIZIONE | dischi frizione, frizione, spingidisco, reggispinta
Volano bimassa | AF | - | volano
Cavo frizione | AM | - | cavo
Liquido frizione | AMF | - | olio frizione, frizione idraulica, spurgo frizione
Cuffie semiasse | AF | - | cuffia, giunto omocinetico
Semiasse | AF | - | albero di trasmissione
Cardano | AMF | - | albero cardanico, crociera

# PNEUMATICI
Sostituzione pneumatico anteriore | MS | PNEUMATICO (ANTERIORE) | gomma anteriore, gomme, copertone
Sostituzione pneumatico posteriore | MS | PNEUMATICO (POSTERIORE) | gomma posteriore, gomme, copertone
Sostituzione treno pneumatici | AF | PNEUMATICO (TRENO) | gomme nuove, quattro gomme, pneumatici
Sostituzione di due pneumatici | AF | - | due gomme, gomme anteriori, gomme posteriori, asse
Cambio gomme stagionale | AF | PNEUMATICO (CAMBIO_STAGIONALE) | gomme invernali, gomme estive, cambio stagione, termiche
Equilibratura | AMSF | - | bilanciatura, piombini
Convergenza e assetto | AF | - | allineamento, geometria, campanatura
Inversione pneumatici | AF | - | rotazione gomme
Riparazione foratura | AMSF | - | foratura, gomma bucata, fungo, toppa
Controllo pressione | AMSF | - | gonfiaggio, pressione gomme
Valvole pneumatici | AMSF | - | valvola
Sensori pressione TPMS | AMF | - | TPMS, sensori pressione
Camera d'aria | MS | - | camera
Cerchi | AMSF | - | cerchione, raddrizzatura cerchio
Raggi | M | - | tensionamento raggi, ruota a raggi
Cuscinetti ruota | AMSF | - | cuscinetto, mozzo

# FRENI
Pastiglie freno anteriori | AMSF | PASTIGLIE (ANTERIORE) | pastiglie, pattini, freni
Pastiglie freno posteriori | AMSF | PASTIGLIE (POSTERIORE) | pastiglie, pattini, freni
Dischi freno anteriori | AMSF | DISCHI (ANTERIORE) | disco, dischi, freni
Dischi freno posteriori | AMSF | DISCHI (POSTERIORE) | disco, dischi, freni
Ganasce e tamburi | ASF | - | ceppi, tamburo
Sostituzione liquido freni | AMSF | - | olio freni, spurgo freni, DOT
Revisione pinze freno | AMSF | - | pinza, pistoncini
Pompa freno | AMSF | - | pompa, cilindro maestro
Tubi freno | AMSF | - | tubi in treccia, flessibili freno
Freno a mano | AF | - | regolazione freno a mano, cavi freno
Sensori ABS | AMSF | - | ABS, sensore ruota

# SOSPENSIONI
Ammortizzatori anteriori | AF | AMMORTIZZATORI (ANTERIORE) | ammortizzatore, sospensioni
Ammortizzatori posteriori | AF | AMMORTIZZATORI (POSTERIORE) | ammortizzatore, sospensioni
Monoammortizzatore | MS | - | mono, ammortizzatore posteriore
Cambio olio forcella | MS | - | olio forcella
Paraoli e parapolvere forcella | MS | - | paraoli, perdita forcella
Revisione forcella | MS | - | forcella, steli
Molle sospensioni | AMSF | - | molla
Regolazione sospensioni | M | - | setting, precarico, idraulica, sag
Cuscinetti di sterzo | MS | - | canotto, sterzo
Testine e tiranti sterzo | AF | - | testina, tirante, scatola sterzo
Bracci e silent block | AF | - | braccio oscillante, silentblock
Biellette barra stabilizzatrice | AF | - | bielletta, barra antirollio
Cuscinetti forcellone | M | - | forcellone, leveraggi

# ELETTRICO
Sostituzione batteria | AMSF | BATTERIA | batteria, accumulatore
Ricarica batteria | AMSF | - | mantenitore, carica batteria
Alternatore | AF | - | generatore
Regolatore di tensione | MS | - | raddrizzatore, regolatore
Statore | MS | - | generatore
Motorino di avviamento | AMSF | - | avviamento
Fusibili | AMSF | - | fusibile
Riparazione impianto elettrico | AMSF | - | cablaggio, cavi, cortocircuito
Aggiornamento centralina | AMSF | - | software, ECU, mappatura
Reset spia service | AMSF | - | spia tagliando, azzeramento service

# LUCI
Lampadina anabbagliante | AMSF | - | lampadina, faro
Lampadina abbagliante | AMSF | - | lampadina, faro
Lampadina frecce | AMSF | - | indicatori di direzione
Luci stop e posteriori | AMSF | - | stop, fanale posteriore
Luce targa | AMSF | - | lampadina targa
Regolazione fari | AMSF | - | assetto fari
Sostituzione faro | AMSF | - | gruppo ottico, fanale
Lucidatura fari | AF | - | fari opachi, ripristino fari
Luci supplementari | AMSF | - | fendinebbia, faretti, LED

# CLIMA
Ricarica climatizzatore | AF | - | gas clima, ricarica aria condizionata, A/C
Sanificazione climatizzatore | AF | - | igienizzazione, ozono
Compressore climatizzatore | AF | - | compressore A/C
Riscaldamento abitacolo | AF | - | radiatore riscaldamento, ventilazione
Riparazione interni | AF | - | tappezzeria, sedili

# CARROZZERIA
Sostituzione parabrezza | AF | - | vetro, parabrezza
Riparazione scheggiatura parabrezza | AF | - | scheggiatura, vetro
Spazzole tergicristallo | AF | - | tergicristalli, spazzole, wiper
Rabbocco liquido lavavetri | AF | - | lavavetri, acqua tergicristalli
Riparazione carrozzeria | AMSF | - | ammaccatura, bozza, sinistro
Verniciatura | AMSF | - | vernice, ritocco
Trattamento antiruggine | AF | - | sottoscocca, ruggine
Specchietti | AMSF | - | specchietto retrovisore
Carene e plastiche | MS | - | carenatura, plastiche, fianchetti
Sella | MS | - | rifacimento sella, imbottitura
Cupolino | MS | - | plexiglass, parabrezza moto
Serrature e cerniere | AF | - | serratura, chiave, maniglia

# SCARICO
Marmitta | AMSF | - | silenziatore, terminale, scarico
Catalizzatore | AMSF | - | catalitico
Sonda lambda | AMSF | - | sensore ossigeno
Valvola EGR | AF | - | pulizia EGR
Filtro antiparticolato | AF | - | FAP, DPF, rigenerazione
Rabbocco AdBlue | AF | - | AdBlue, urea
Collettori e guarnizioni di scarico | AMSF | - | collettore

# CURA
Lavaggio | AMSF | - | autolavaggio, lavaggio esterno
Pulizia interni | AF | - | aspirazione, igienizzazione interni
Lucidatura e trattamento protettivo | AMSF | - | cera, polish, ceramico
Pulizia e lubrificazione cavi | MS | - | cavo gas, cavi
Ingrassaggio perni e leveraggi | MS | - | grasso, perni
Rimessaggio | AMSF | - | invernale, rimessa, fermo
Ripartenza dopo rimessaggio | AMSF | - | ripartenza, primavera

# PRATICHE
Revisione | AMSF | - | revisione ministeriale, MCTC, motorizzazione, collaudo
Assicurazione RCA: rinnovo | AMSF | - | assicurazione, polizza, RC, RCA
Bollo: pagamento | AMSF | - | bollo, tassa automobilistica, tassa di possesso
Superbollo | AM | - | superbollo
Passaggio di proprietà | AMSF | - | voltura, acquisto, vendita
Aggiornamento libretto | AMSF | - | omologazione, collaudo modifiche, carta di circolazione
Estensione garanzia | AMSF | - | garanzia
Soccorso stradale | AMSF | - | carro attrezzi, traino, assistenza stradale

# ACCESSORI
Installazione accessorio | AMSF | - | montaggio accessorio
Supporto smartphone o navigatore | AMSF | - | navigatore, porta telefono
Borse, bauletto e valigie | MS | - | bauletto, valigie laterali, borse
Paramotore | M | - | crash bar, paracolpi, protezione motore
Paramani | M | - | paramani
Manopole riscaldate | MS | - | manopole
Gancio traino | AF | - | gancio
Barre portatutto | AF | - | portapacchi, portabici
Dashcam | AF | - | telecamera
Antifurto | AMSF | - | allarme, bloccadisco, localizzatore

# CONTROLLI
Check-up generale | AMSF | - | controllo generale, ispezione
Controllo livelli | AMSF | - | livelli, rabbocchi
Diagnosi guasto | AMSF | - | diagnosi, guasto, OBD, spia motore
Controllo pre-viaggio | AMSF | - | viaggio, partenza
Controllo compressione | AMSF | - | compressione cilindri
```
