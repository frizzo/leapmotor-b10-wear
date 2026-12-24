# Leapmotor B10 sull'orologio: guida per rifarsi l'app in casa

I comandi della B10 che uso di più (chiudi, apri, bagagliaio, trova auto, clima caldo/freddo, sblocca cavo) a un tocco dal polso, con un riquadro rapido sull'orologio e l'autonomia sul quadrante.

**È una guida per chi se la sente di mettere insieme qualche pezzo tecnico.** Non esiste un'app da installare con un tap: ognuno si compila la propria e fa girare il proprio "ponte" in casa. Nessun altro vede la tua auto.

> **Prima di cominciare, tre avvertenze**
> 1. **Non è un progetto ufficiale.** I comandi passano da LeapMotor Mate, che usa il cloud di Leapmotor in modo non documentato. Leapmotor potrebbe cambiare qualcosa e rompere tutto. Fai tutto a tuo rischio.
> 2. **Stai costruendo qualcosa che può aprire la tua auto da lontano.** Segui la parte sulla sicurezza (password su Mate, chiave sul ponte, solo Tailscale). Non saltarla.
> 3. **L'ho provata solo sul mio setup:** B10, OnePlus Watch 3 (Wear OS) e telefono Android (Nothing Phone 3). Su iPhone non funziona (serve Android). Altri modelli o orologi potrebbero richiedere aggiustamenti. Io faccio girare Mate direttamente su un Mac mini, non con Docker: la parte Docker è presa dal README di Mate e non l'ho provata di persona.

## 1. Come funziona

```
orologio  →  telefono  →  ponte di casa  →  LeapMotor Mate  →  cloud Leapmotor  →  auto
 (app)      (app, relè)   (bridge.py)         (self-hosted)
   Bluetooth       Tailscale (VPN)      stesso computer
```

- **Orologio → telefono:** l'app dell'orologio parla con l'app del telefono via Bluetooth (le API Wear OS "Data Layer"). L'orologio non ha bisogno di internet suo.
- **Telefono → ponte:** l'app del telefono chiama un piccolo server (il ponte) che gira su un computer di casa sempre acceso. Ci arriva ovunque tu sia grazie a **Tailscale**, una VPN gratuita. Il ponte non è esposto su internet.
- **Ponte → Mate:** il ponte inoltra il comando a **LeapMotor Mate** e legge lo stato dell'auto dal suo database. Mate gestisce già i dettagli difficili con il cloud Leapmotor.
- **Mate → auto:** Mate parla con il cloud Leapmotor, come fa l'app ufficiale.

Il codice (app per telefono e orologio, ponte, questa guida) è qui: https://github.com/frizzo/leapmotor-b10-wear (licenza MIT).

Il progetto di base è **LeapMotor Mate** di ProtossBlaster (https://github.com/ProtossBlaster/leapmotor-mate), un "TeslaMate per Leapmotor" open source (AGPL-3.0). Senza il suo lavoro questa guida non esisterebbe. Io l'ho scoperto grazie a un gruppo Facebook dedicato alla B10.

## 2. Cosa ti serve

- Una B10 (o un'altra Leapmotor supportata da Mate: non l'ho provata).
- Un **account Leapmotor dedicato solo a Mate** (vedi passo 1).
- Un **computer sempre acceso a casa**: un Mac mini, un mini PC, una Raspberry Pi, un NAS con Docker. Il mio è un Mac mini.
- Un account **Tailscale** gratuito (https://tailscale.com).
- Un telefono **Android 10 o superiore** e un orologio **Wear OS 3 o superiore**.
- Un computer per compilare le app: Mac, Windows o Linux, con **Android Studio** (il modo più semplice) oppure JDK 17 e l'Android SDK.
- Un paio d'ore. Il passo più lungo è la prima installazione sull'orologio.

## 3. Passo 1: LeapMotor Mate

Segui il README di Mate (https://github.com/ProtossBlaster/leapmotor-mate): è scritto bene. Questi sono i punti su cui insisto.

**1. Account dedicato.** Leapmotor ammette circa una sessione attiva per account. Se usi lo stesso account di Mate anche nell'app ufficiale, i due si buttano fuori a vicenda e l'auto sparisce da Mate. Crea un secondo account Leapmotor, **condividi l'auto** dall'account principale con **tutti i permessi** e durata **permanente**, poi verifica nell'app ufficiale che l'auto compaia e **esci**. Da quel momento quell'account è solo di Mate.

**2. Metti una password a Mate.** Chi arriva a Mate può aprire la tua auto. Con Docker, ad esempio (controlla sempre il comando aggiornato nel README di Mate):

```bash
docker run -d --name leapmotor-mate --restart unless-stopped \
  -p 4000:4000 \
  -v "$(pwd)/data:/data" \
  -e TZ=Europe/Rome \
  -e MATE_AUTH_PASSWORD='scegli-una-password-lunga' \
  ghcr.io/protossblaster/leapmotor-mate:latest
```

Poi apri `http://IP-DEL-COMPUTER:4000` e segui la procedura guidata (account Leapmotor, PIN delle operazioni, modello e batteria).

**3. Verifica prima di andare avanti.** Dal sito di Mate controlla che lo stato dell'auto si aggiorni e prova un comando innocuo, ad esempio *Trova auto*. Se non funziona qui, non funzionerà nemmeno dall'orologio. Mate non è in tempo reale: legge l'auto circa ogni 30 secondi da ferma e ogni 10 in marcia.

Il file `leapmotor_mate.db` (nella cartella `data` che hai montato) servirà al ponte per leggere lo stato.

## 4. Passo 2: Tailscale

1. Installa Tailscale **sul computer di casa** e **sul telefono**, accedendo con lo stesso account.
2. Sul computer annota l'indirizzo Tailscale: `tailscale ip -4`. Sarà del tipo `100.x.y.z`.
3. Sul telefono lascia Tailscale **sempre attivo** (nelle impostazioni Android puoi impostare la VPN "sempre attiva"). Se è spento, l'app dirà che il ponte non è raggiungibile.

L'indirizzo `100.x.y.z` funziona solo dentro la tua rete Tailscale. Va bene così: è proprio quello che vogliamo.

## 5. Passo 3: il ponte

Il ponte è un singolo file Python (`bridge/bridge.py`), senza dipendenze: serve solo Python 3.9 o successivo sul computer di casa.

```bash
mkdir -p ~/b10-bridge && cd ~/b10-bridge
# copia qui bridge/bridge.py dal repository
openssl rand -hex 24 > token && chmod 600 token      # la "chiave" che chiederà l'app
```

Prova a mano:

```bash
MATE_URL=http://127.0.0.1:4000 \
MATE_PASSWORD='la-password-di-mate' \
MATE_DB="$HOME/mate/data/leapmotor_mate.db" \
python3 bridge.py
```

Le impostazioni sono variabili d'ambiente:

- `MATE_URL`: dove gira Mate (default `http://127.0.0.1:4000`).
- `MATE_PASSWORD`: la password di Mate impostata sopra.
- `MATE_DB`: il percorso del file `leapmotor_mate.db`. Senza, i comandi funzionano ma lo stato no.
- `BRIDGE_BIND`: l'indirizzo su cui ascoltare. Di default prende da solo quello Tailscale.
- `BRIDGE_PORT`: default 8788.
- `BRIDGE_TOKEN_FILE`: dove si trova la chiave (default: file `token` accanto a `bridge.py`, almeno 24 caratteri).

Da un altro dispositivo nella tua rete Tailscale (o dallo stesso computer) verifica:

```bash
curl -H "Authorization: Bearer $(cat token)" http://100.x.y.z:8788/v1/ping      # risposta ok
curl -H "Authorization: Bearer $(cat token)" http://100.x.y.z:8788/v1/status    # stato dell'auto
```

### Cosa fa il ponte per la sicurezza

- Ascolta **solo sull'indirizzo Tailscale**, mai sulla LAN o su internet.
- Ogni richiesta deve avere la chiave (`Authorization: Bearer ...`). Dopo 5 chiavi sbagliate da un indirizzo lo blocca per 15 minuti.
- Accetta **solo i comandi in lista bianca** (`ALLOWED` in `bridge.py`): chiudi, apri, bagagliaio, trova auto, clima caldo/freddo, spegni clima, sbrina, sblocca cavo. Se un comando non ti serve, toglilo dalla lista.
- Scrive ogni richiesta nel log, con indirizzo, esito e durata.
- Il traffico passa in HTTP semplice, ma dentro Tailscale è già cifrato (WireGuard). Per questo l'app Android consente l'HTTP in chiaro.

### Farlo partire da solo

**macOS (launchd).** Salva come `~/Library/LaunchAgents/casa.b10-bridge.plist`, adattando i percorsi, poi `launchctl load ~/Library/LaunchAgents/casa.b10-bridge.plist`:

```xml
<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
<plist version="1.0"><dict>
  <key>Label</key><string>casa.b10-bridge</string>
  <key>ProgramArguments</key><array><string>/usr/bin/python3</string><string>/Users/TUO-UTENTE/b10-bridge/bridge.py</string></array>
  <key>EnvironmentVariables</key><dict>
    <key>MATE_PASSWORD</key><string>la-password-di-mate</string>
    <key>MATE_DB</key><string>/Users/TUO-UTENTE/mate/data/leapmotor_mate.db</string>
  </dict>
  <key>RunAtLoad</key><true/>
  <key>KeepAlive</key><true/>
  <key>ThrottleInterval</key><integer>15</integer>
  <key>StandardOutPath</key><string>/Users/TUO-UTENTE/b10-bridge/bridge.log</string>
  <key>StandardErrorPath</key><string>/Users/TUO-UTENTE/b10-bridge/bridge.log</string>
</dict></plist>
```

**Linux (systemd).** Salva come `/etc/systemd/system/b10-bridge.service`, poi `sudo systemctl enable --now b10-bridge`:

```ini
[Unit]
Description=Ponte B10
After=network-online.target tailscaled.service

[Service]
User=TUO-UTENTE
WorkingDirectory=/home/TUO-UTENTE/b10-bridge
Environment=MATE_PASSWORD=la-password-di-mate
Environment=MATE_DB=/home/TUO-UTENTE/mate/data/leapmotor_mate.db
ExecStart=/usr/bin/python3 /home/TUO-UTENTE/b10-bridge/bridge.py
Restart=always
RestartSec=15

[Install]
WantedBy=multi-user.target
```

Questi due file di servizio sono esempi: sul mio Mac uso launchd con uno script equivalente, la versione systemd non l'ho provata. Il ponte aspetta fino a 5 minuti che Tailscale sia pronto, così non si ferma se parte prima.

## 6. Passo 4: compilare le due app

Nel repository GitHub trovi la cartella `android/` con un progetto Android che contiene **due app**: `mobile` (telefono) e `wear` (orologio). Hanno lo stesso nome di pacchetto (`it.numa.b10`): serve perché i due possano parlarsi.

### Con Android Studio (consigliato)

1. Apri la cartella `android/` con Android Studio e lascia che scarichi quello che serve (SDK 35, Gradle).
2. Compila un APK per il modulo `mobile` e uno per `wear` (menu **Build → Generate App Bundles or APKs → Generate APKs**, il nome può variare con la versione di Android Studio).
3. I file sono in `android/mobile/build/outputs/apk/debug/mobile-debug.apk` e `android/wear/build/outputs/apk/debug/wear-debug.apk`.

### Da riga di comando

Serve il JDK 17 e l'Android SDK (Android Studio li installa).

```bash
cd android
echo "sdk.dir=/percorso/del/tuo/Android/sdk" > local.properties
export JAVA_HOME=/percorso/del/jdk17
./gradlew assembleDebug
```

Gli stessi due file compaiono in `mobile/build/outputs/apk/debug/` e `wear/build/outputs/apk/debug/`.

### Una regola importante: stessa firma

Telefono e orologio devono essere **firmati con la stessa chiave**. Se li compili tutti e due sulla stessa macchina con le impostazioni di default, usano la stessa chiave di debug di quel computer e va tutto bene. Se compili su macchine diverse, crea una chiave tua e usala per entrambi:

```bash
mkdir -p android/keys
keytool -genkeypair -v -keystore android/keys/b10.jks -alias b10 -keyalg RSA -keysize 2048 -validity 10000
cp android/keystore.properties.example android/keys/keystore.properties   # poi metti le tue password
```

**Non pubblicare mai la cartella `keys/`.** È già esclusa da `.gitignore`.

### Quello che ho verificato io

Ho ricompilato da zero questa versione pubblica con Gradle 8.11.1, JDK 17 e SDK 35, e controllato che i due APK risultino firmati con lo stesso certificato. Non ho rifatto l'installazione sull'orologio con questi file esatti: sono gli stessi sorgenti che uso io, con l'indirizzo del mio server tolto e la firma resa opzionale.

## 7. Passo 5: installare

**Telefono.** Copia `mobile-debug.apk` sul telefono (cavo, Google Drive, quello che preferisci), aprilo e consenti l'installazione da quell'app. Si chiamerà **B10 Watch**.

**Orologio.** Non c'è un'installazione con un tap: si passa dal debug wireless (ADB). I nomi dei menu cambiano da un orologio all'altro, ma il percorso è questo:

1. Sull'orologio: **Impostazioni → Informazioni (o Sistema → Informazioni)**. Tocca più volte il **numero di build** finché compare il messaggio che sei uno sviluppatore.
2. Nelle **Opzioni sviluppatore** attiva **Debug ADB** e **Debug wireless** (Wi-Fi). Orologio e computer devono stare sulla stessa rete Wi-Fi.
3. Sul computer servono gli `adb` dell'Android SDK (cartella `platform-tools`). Nel menu del debug wireless scegli "Associa nuovo dispositivo": l'orologio mostra un indirizzo, una porta e un codice. Poi:

```bash
adb pair INDIRIZZO:PORTA-DI-ASSOCIAZIONE        # ti chiede il codice mostrato
adb connect INDIRIZZO:PORTA-DEL-DEBUG-WIFI      # è un'altra porta, quella mostrata nella schermata principale
adb install -r android/wear/build/outputs/apk/debug/wear-debug.apk
```

L'app dell'orologio si chiama **B10**. Finita l'installazione puoi disattivare il debug wireless.

## 8. Passo 6: configurare il telefono

Apri **B10 Watch** sul telefono. L'app ha le schede **Auto**, **Riquadro** e **Impostazioni**. In **Impostazioni**, nella sezione "Ponte di casa":

- **Indirizzo**: `http://100.x.y.z:8788` (l'indirizzo Tailscale del computer di casa).
- **Chiave**: il contenuto del file `token` del ponte.
- Tocca **Prova la connessione**. Se non va, vedi la sezione sui problemi.

Nella stessa schermata, la sezione **Orologio** dice se l'orologio è collegato.

La scheda **Auto** mostra lo stato e i comandi. La scheda **Riquadro** serve a scegliere i pulsanti da mettere nel riquadro rapido dell'orologio e poi a inviarli con **Invia all'orologio**.

## 9. Passo 7: riquadro e quadrante

Sull'orologio:

- **Riquadro (tile):** aggiungi **B10** all'elenco dei riquadri (di solito si scorre fino in fondo e si tocca "+"). Mostra lo stato dell'auto e i pulsanti che hai scelto nel telefono.
- **Indicazione sul quadrante (complicazione):** nel selettore delle complicazioni di un quadrante che supporta il testo breve scegli **B10**. Mostra ad esempio `🔒67km` (stato di chiusura e autonomia), aggiornato circa ogni 15 minuti.

I pulsanti **verdi** eseguono subito il comando. Quelli **azzurri** (Apri, Apri bagagliaio, Sblocca cavo) chiedono prima una conferma, per evitare errori da polso. Il riquadro aggiorna lo stato da solo quando lo apri, se i dati hanno più di 5 minuti.

## 10. Se qualcosa non va

- **"Telefono non collegato" sull'orologio:** l'orologio deve essere accoppiato al telefono dall'app Wear OS del produttore. Controlla il Bluetooth e che l'app del telefono sia installata con lo stesso pacchetto e la stessa firma.
- **"Ponte non raggiungibile" sul telefono:** Tailscale spento sul telefono, indirizzo sbagliato nelle Impostazioni, ponte non avviato, oppure il computer di casa è spento.
- **Errore 401 / "Manca la chiave del ponte":** la chiave nell'app non coincide con il file `token`, oppure non l'hai inserita.
- **"Mate HTTP 401" nelle risposte:** il ponte non riesce ad entrare in Mate: `MATE_PASSWORD` mancante o diversa da quella impostata. Il log del ponte lo dice.
- **Lo stato è vuoto o vecchio:** `MATE_DB` non punta al file giusto, oppure Mate non riesce a leggere l'auto (auto condivisa male, o account di Mate usato anche altrove).
- **Un comando non parte quando guidi:** è Mate che blocca di proposito alcuni comandi in marcia.
- **L'auto "sparisce" da Mate:** vedi l'avvertenza sull'account dedicato.
- **Il telefono non risponde quando è a riposo:** il risparmio energetico di Android può fermare l'app. Escludila dall'ottimizzazione della batteria.

Un comando può impiegare fino a circa un minuto: passa dal cloud Leapmotor.

## 11. Personalizzare

- **Cambiare i comandi accettati dal ponte:** modifica `ALLOWED` in `bridge.py`.
- **Aggiungere o togliere pulsanti nelle app:** elenco e icone in `Common.kt` (presente sia in `mobile` sia in `wear`: `COMMANDS`, `CMD_NAMES`, `CMD_ICONS`, `TILE_ICONS`). I comandi che vuoi far confermare stanno in `NEEDS_CONFIRM`.
- **Cambiare l'aspetto del riquadro:** `B10TileService.kt` nel modulo `wear`.

## 12. Limiti

- Niente garanzie e niente assistenza: è un progetto personale, condiviso così com'è.
- Dipende da Mate e dal cloud Leapmotor: se cambiano, può smettere di funzionare.
- Non è su Play Store e non c'è un APK da scaricare di proposito: ognuno compila il suo, con il suo indirizzo e la sua chiave, perché non è il caso di installare file di altri su qualcosa che apre l'auto.
- Se il telefono è spento o fuori portata Bluetooth, l'orologio non può comandare l'auto.

## Crediti

- **LeapMotor Mate** di ProtossBlaster: https://github.com/ProtossBlaster/leapmotor-mate (AGPL-3.0).
- Il gruppo Facebook della B10, dove l'ho conosciuto.
