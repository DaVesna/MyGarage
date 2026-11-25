# MyGarage: roadmap v1

Spunta i task man mano. Ogni milestone ha criteri di accettazione da verificare prima del commit (vedi CLAUDE.md, "Quando una milestone è finita"). L'ordine conta: le milestone successive usano quelle precedenti.

## M0 · Fondamenta

- [x] Riconosci l'ambiente (A Windows o B VM Linux, vedi CLAUDE.md). Verifica la build del progetto generato dal wizard, il JDK, l'SDK e l'emulatore; in ambiente B installa tu l'SDK e crea l'AVD. Annota in PROGRESS cosa hai trovato.
- [x] `.gitignore` (build, `local.properties`, `keystore.properties`, `*.jks`, `dist/`, `tmp/`, file IDE personali) e `.gitattributes`.
- [x] Version catalog con tutte le dipendenze dello stack; KSP, Hilt, Room e serialization configurati.
- [x] Configurazione base: `applicationId it.davide.mygarage`, nome visualizzato "MyGarage", `minSdk 33`, target e compile alla più alta API stabile.
- [x] Struttura dei package per feature, come da CLAUDE.md.
- [x] Design system base in `core.designsystem` (SPEC §14):
  - font Barlow e Barlow Semi Condensed in `res/font`, con la licenza OFL;
  - due stili, ciascuno in tema chiaro e scuro;
  - forme, tipografia e colori di stato.
- [x] Tema e stile salvati in DataStore e applicati in tempo reale.
- [x] Navigazione con barra in basso (Garage, Calendario, Statistiche, Impostazioni) e schermate vuote con il loro stato vuoto.
- [x] Creazione di `docs/PROGRESS.md` e `docs/DECISIONI.md`.

**Criteri:** la build è verde e l'app si avvia sull'emulatore. Cambiando tema e stile dalle Impostazioni, l'aspetto cambia subito e resta uguale dopo il riavvio.

## M1 · Database e dominio

- [x] Entità Room, DAO e relazioni come da SPEC §15. Schema v1 esportato.
- [x] Un repository per ogni area.
- [x] Catalogo:
  - conversione della lista SPEC §16 in `assets/catalog/it.json`, con chiave stabile, nome, categoria, mezzi, tipo di componente, slot e sinonimi;
  - seed delle categorie;
  - tipi personalizzati in tabella.
- [x] Ricerca nel catalogo, a livello di dominio:
  - non distingue maiuscole e accenti;
  - cerca su nome e sinonimi;
  - filtra per tipo di mezzo;
  - ordina per pertinenza (inizio del nome > parola nel nome > sinonimo), poi per uso recente.
- [x] Test dei DAO (Robolectric) e della ricerca. Esempi da verificare:
  - "pastiglie" trova le pastiglie anteriori e posteriori;
  - "gomme" trova i pneumatici adatti al tipo di mezzo;
  - "catena" non compare per un'auto.

**Criteri:** test verdi; schema v1 in git.

## M2 · Garage, mezzi e chilometri

- [x] 24 illustrazioni vettoriali originali (6 per tipo di mezzo), con un livello carrozzeria colorabile (SPEC §14).
- [x] Creazione e modifica del mezzo (SPEC §3): tipo, illustrazione, colore della carrozzeria, nome obbligatorio, campi facoltativi raggruppati, km attuali.
- [x] Garage:
  - sezione "In arrivo", per ora vuota ma con uno stato vuoto coerente;
  - griglia dei mezzi;
  - mezzi archiviati visibili tramite filtro.
- [x] Archivia, ripristina ed elimina, con le conferme previste (SPEC §3).
- [x] Dettaglio mezzo:
  - intestazione con il contachilometri a rulli;
  - schede Panoramica, Storico, Scadenze, Componenti e Consumi, vuote finché non vengono implementate;
  - menu.
- [x] Letture km libere: inserimento rapido, elenco, modifica e validazione con avviso (SPEC §4).
- [x] Logica per "ultimo km noto" e "stima oggi", con test.

**Criteri:**
- Creo una moto e un'auto con illustrazioni e colori diversi, e aggiungo delle letture.
- Inserendo km inferiori a una lettura precedente compare l'avviso, ma il salvataggio resta possibile.
- Archivio, ripristino ed elimino un mezzo.

## M3 · Interventi, catalogo e storico

- [x] Form evento (SPEC §5): data, km, voci multiple, costo totale e per voce, officina o fai-da-te con autocompletamento, note, allegati.
- [x] Ricerca degli interventi in un bottom sheet, con selezione multipla e la voce "Aggiungi «testo» come nuovo intervento" seguita dalla scelta della categoria.
- [x] Gestione dei tipi personalizzati in Impostazioni: rinomina, nascondi, elimina se mai usato.
- [x] Allegati:
  - foto da Photo Picker e da fotocamera, PDF via SAF;
  - copia nello storage interno e compressione delle immagini;
  - anteprima e apertura.
- [x] Storico:
  - timeline per anno e mese;
  - filtri e ricerca testuale;
  - dettaglio, modifica ed eliminazione dell'evento.
- [x] Ogni evento con km aggiorna la timeline dei km.

**Criteri:**
- Registro un tagliando con 4 voci, il costo totale e il costo di una sola voce.
- Trovo "cinghia" e "pastiglie" con la ricerca.
- Aggiungo un intervento inventato e lo ritrovo nella ricerca successiva.
- Allego una foto e un PDF, poi li riapro.

## M4 · Componenti con ciclo di vita

- [x] Flusso di montaggio e sostituzione a partire da una voce di evento (SPEC §6).
- [x] Cambio gomme stagionale per auto e furgoni, con set in deposito.
- [x] Componenti attuali opzionali, inseribili alla creazione del mezzo o dalla scheda Componenti.
- [x] Scheda Componenti:
  - componenti montati per slot, con km e tempo d'uso;
  - storico dei dismessi con la durata;
  - confronto per marca e modello.
- [x] Una modifica di data o km dell'evento si propaga ai periodi di montaggio; annullamento a catena secondo la regola della SPEC §6.
- [x] Test sulla durata, inclusi i periodi multipli dei set stagionali.

**Criteri:**
- Sulla moto sostituisco la gomma posteriore due volte e vedo la durata in km di quella precedente.
- Sull'auto faccio due cambi stagionali e il set estivo somma i km dei suoi due periodi.

## M5 · Scadenze e piani

- [ ] Creazione, modifica ed eliminazione delle scadenze, con i modelli della SPEC §7: Assicurazione, Bollo, Revisione, Tagliando, Personalizzata.
- [ ] Tipi a data, a km e "data o km". Ricorrenza dalla scadenza o dal completamento.
- [ ] Revisione calcolata dalla data di prima immatricolazione, e proposta della successiva quando si registra una revisione.
- [ ] Stati (scaduta, in scadenza, vicina per km, ok) e "Prossimi lavori" basati sull'ultimo km noto.
- [ ] "Segna come fatto": apre un evento precompilato, chiude la scadenza e genera l'occorrenza successiva. Variante senza intervento (es. bollo pagato).
- [ ] Quando registro un evento che corrisponde a una scadenza attiva, l'app propone di chiuderla.
- [ ] Sezione "In arrivo" del Garage e scheda Scadenze del mezzo.
- [ ] Test esaustivi:
  - fine mese, anni bisestili, 31 del mese seguito da un mese più corto;
  - "data o km";
  - completamento in anticipo e in ritardo;
  - revisione 4+2 anni.

**Criteri:**
- Con immatricolazione il 15/03/2021, la prima revisione scade il 31/03/2025.
- Se pago l'assicurazione in anticipo, la successiva resta sull'anniversario.
- Un piano "olio ogni 10.000 km" mostra quanti km mancano rispetto all'ultimo dato noto.

## M6 · Notifiche

- [ ] Canali di notifica e richiesta del permesso nell'onboarding, con spiegazione.
- [ ] Scheduler giornaliero (SPEC §8):
  - AlarmManager, più WorkManager come rete di sicurezza;
  - riprogrammazione dopo riavvio, aggiornamento e cambio dell'ora;
  - registro anti-duplicati.
- [ ] Preavvisi configurabili, ripetizione dopo la scadenza, azioni "Fatto" e "Domani", raggruppamento.
- [ ] Richiesta periodica dei km con le azioni "Aggiorna" e "Non chiedere più"; riattivazione dal mezzo e dalle Impostazioni.
- [ ] Nessuna notifica per i mezzi archiviati.
- [ ] Impostazioni → "Affidabilità notifiche": stato dei permessi, collegamento all'ottimizzazione batteria, notifica di prova.
- [ ] Onboarding al primo avvio (SPEC §2).

**Criteri:**
- Sull'emulatore (con `adb root`, cambiando data e ora) i preavvisi arrivano nel giorno giusto e una sola volta.
- Dopo un riavvio dell'emulatore le notifiche sono ancora programmate.
- "Non chiedere più" funziona e si può annullare.

## M7 · Calendario

- [ ] Vista mese con gli indicatori colorati per mezzo e l'agenda del giorno selezionato.
- [ ] Vista elenco cronologica (passato e futuro) e pulsante "Oggi".
- [ ] Filtri per mezzo e per tipo (scadenze, interventi, rifornimenti; rifornimenti spenti di default).
- [ ] Tocco su un elemento: apre il dettaglio. Pressione lunga su un giorno: crea una scadenza o un intervento in quella data.

**Criteri:** con più mezzi, i colori e i filtri sono coerenti con il Garage; la settimana inizia di lunedì.

## M8 · Rifornimenti e consumi

- [ ] Form rifornimento (SPEC §10), con calcolo automatico del terzo valore tra prezzo unitario, quantità e totale.
- [ ] Carburanti proposti in base all'alimentazione del mezzo; unità L, kg e kWh.
- [ ] Calcolo dei consumi pieno-pieno, con gestione del "rifornimento precedente non registrato". Unità km/l o l/100 km scelta nelle Impostazioni.
- [ ] Scheda Consumi: media, ultimo valore, elenco, grafico nel tempo.
- [ ] Test del calcolo dei consumi, inclusi i rifornimenti parziali e i bifuel.

**Criteri:** con 3 pieni e un parziale in mezzo, il consumo coincide con il calcolo fatto a mano.

## M9 · Statistiche

- [ ] Selettore del mezzo (tutti o uno solo) e del periodo (ultimi 12 mesi, anno, tutto).
- [ ] Indicatori e grafici della SPEC §11; km per anno calcolati con interpolazione.
- [ ] Stati vuoti e "dati insufficienti" chiari.
- [ ] Test sull'interpolazione dei km e sul costo al km.

**Criteri:** i totali di spesa coincidono con la somma degli eventi e dei rifornimenti del periodo.

## M10 · Backup CSV

- [ ] Export in ZIP come da SPEC §12, tramite SAF. Data dell'ultimo export nelle Impostazioni; banner nel Garage se sono passati più di 60 giorni.
- [ ] Import da ZIP:
  - validazione e riepilogo;
  - backup di sicurezza automatico;
  - sostituzione dei dati in un'unica transazione;
  - ripristino degli allegati e riprogrammazione delle notifiche.
- [ ] Test di round trip: dopo export e import i dati sono identici. Includere accenti, punti e virgola e a capo nelle note, decimali, allegati.
- [ ] Controllo del formato per Excel italiano: BOM, separatore `;`, decimali con la virgola.

**Criteri:** esporto, cancello i dati dell'app, reimporto e ritrovo tutto, allegati compresi, con le notifiche di nuovo programmate.

## M11 · Rifinitura e qualità

- [ ] Passata di design su tutte le schermate (SPEC §14), con screenshot nelle 4 combinazioni di stile e tema.
- [ ] Icona adattiva originale, con livello monocromatico per le icone a tema.
- [ ] Animazione del contachilometri, disattivata quando è attivo "riduci animazioni".
- [ ] Accessibilità: contentDescription, target da 48 dp, contrasto AA, font al 130% e al 200% senza testo tagliato.
- [ ] Rilettura di tutte le stringhe secondo le regole di scrittura (SPEC §14).
- [ ] Prestazioni: liste fluide con 500 eventi di prova (solo debug).
- [ ] Lint pulito e nessun TODO aperto non tracciato.

## M12 · Release 1.0.0

- [ ] Keystore e firma come da CLAUDE.md.
- [ ] Build release con R8 e smoke test completo sull'emulatore: creazione di un mezzo, evento con allegato, componente, scadenza con notifica, rifornimento, statistiche, export e import.
- [ ] `dist/MyGarage-v1.0.0.apk`.
- [ ] `dist/LEGGIMI.txt` per Davide, semplice e pratico, che spiega:
  - come installare l'APK dal telefono (consentire l'installazione da origini sconosciute);
  - come installarlo via cavo con `adb install` se l'installazione diretta venisse bloccata;
  - come escludere MyGarage dall'ottimizzazione batteria su OnePlus/OxygenOS, e perché;
  - dove sono il keystore e le password, e perché farne una copia: senza, i futuri aggiornamenti non si installano sopra l'app esistente (in ambiente B, anche come copiarli fuori dalla VM);
  - come fare il backup e il trasloco su un telefono nuovo.
- [ ] Tag git `v1.0.0`.
- [ ] Riepilogo finale a Davide.

## Backlog (dopo la v1: non implementare ora)

- Export PDF del libretto di manutenzione di un mezzo.
- Widget per la home con le prossime scadenze.
- Gomme dell'auto gestite per asse invece che per treno.
- Import in modalità "unisci".
- Traduzione in inglese.
