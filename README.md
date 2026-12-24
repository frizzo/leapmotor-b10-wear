# Leapmotor B10 sull'orologio

Comandi della Leapmotor B10 (chiudi, apri, bagagliaio, trova auto, clima, sblocca cavo) da un orologio Wear OS, con riquadro rapido e indicazione sul quadrante.

Catena: orologio → telefono Android → ponte di casa (`bridge/bridge.py`, via Tailscale) → [LeapMotor Mate](https://github.com/ProtossBlaster/leapmotor-mate) → cloud Leapmotor → auto.

- `android/`: progetto Android con due app, `mobile` (telefono) e `wear` (orologio)
- `bridge/`: il ponte (Python, nessuna dipendenza)
- [`docs/GUIDA.md`](docs/GUIDA.md): guida passo passo (italiano)

**Non c'è un APK da scaricare, di proposito:** ognuno compila la propria app e fa girare il proprio ponte, con il proprio indirizzo e la propria chiave.

Progetto non ufficiale, senza garanzie, provato solo con B10, OnePlus Watch 3 e telefono Android. Usalo a tuo rischio. Non va mai pubblicata la cartella `android/keys/`.

## Licenza

MIT, vedi [LICENSE](LICENSE). LeapMotor Mate è un progetto separato di ProtossBlaster con licenza AGPL-3.0: questo repository non ne contiene il codice.
