<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="https://raw.githubusercontent.com/Mosky87/strata-remote/main/assets/brand/strata-remote-lockup-dark.svg">
    <img src="https://raw.githubusercontent.com/Mosky87/strata-remote/main/assets/brand/strata-remote-lockup-light.svg" alt="Strata Remote" width="360">
  </picture>
</p>

<h1 align="center">Privacy Policy</h1>
<p align="center"><b>English</b> · <a href="#italiano">Italiano</a></p>

_Last updated: 2026-12-24_

## The short version

Strata Remote collects **nothing**. No account, no analytics, no ads, no third-party SDKs. Everything the app
knows stays on your phone.

## Data we collect

None. The app has no servers of its own, no telemetry and no crash-reporting service.

## Data that stays on your device

- **Server address and API key** you type in, stored encrypted (AES256-GCM, key in the Android Keystore).
- **Conversations** (messages and model names), stored in a local Room database so history survives restarts.
- **Recent-server list**, for the one-tap connect screen.

You can delete all of it any time by clearing the app's storage or uninstalling it.

## Biometrics

The app uses Android's `BiometricPrompt` to gate API-key sessions. Biometric data never reaches the app: the OS
and the device's secure hardware compare the fingerprint or face, and only a yes/no comes back. Nothing
biometric is stored by the app.

## Network traffic

The app talks **only** to the Strata server address you provide (your own machine on the LAN, or a tunnel you
configured). Chat content goes to that server and nowhere else. We never see it.

## Children

The app is not directed at children and collects no data from anyone.

## Changes

Updates to this page appear here with a new date. The in-app links always point at this file.

## Contact

Open an issue: [github.com/Mosky87/strata-remote/issues](https://github.com/Mosky87/strata-remote/issues)

## Note on the name

Strata Remote is an independent, third-party client for the [Strata](https://github.com/Niko1221/Strata)
project. It is not affiliated with, endorsed by, or certified by the Strata maintainers.

---

<a id="italiano"></a>

# Italiano

_Versione aggiornata: 24/12/2026 — in caso di conflitto fa fede la versione inglese qui sopra._

## In breve

Strata Remote **non raccoglie nulla**. Niente account, niente analytics, niente pubblicità, SDK di terze parti
nessuno. Tutto ciò che l'app sa resta sul tuo telefono.

## Dati che raccogliamo

Nessuno. L'app non ha server propri, nessuna telemetria, nessun servizio di crash reporting.

## Dati che restano sul dispositivo

- **Indirizzo del server e API key** che inserisci, salvati cifrati (AES256-GCM, chiave nell'Android Keystore).
- **Conversazioni** (messaggi e nomi dei modelli), in un database Room locale perché la storia sopravvenga ai riavvii.
- **Elenco dei server recenti**, per la schermata di connessione one-tap.

Puoi cancellarli tutti in qualsiasi momento svuotando lo storage dell'app o disinstallandola.

## Dati biometrici

L'app usa il `BiometricPrompt` di Android per proteggere le sessioni con API key. I dati biometrici non
arrivano mai all'app: il sistema operativo e l'hardware sicuro del dispositivo confrontano impronta o volto, e
tornano solo un sì/no. L'app non salva nulla di biometrico.

## Traffico di rete

L'app parla **solo** con l'indirizzo del server Strata che indichi tu (la tua macchina sulla LAN, o un tunnel che
hai configurato). Il contenuto delle chat va a quel server e da nessuna altra parte. Noi non lo vediamo mai.

## Bambini

L'app non è rivolta ai minori e non raccoglie dati da nessuno.

## Contatti

Apri una issue: [github.com/Mosky87/strata-remote/issues](https://github.com/Mosky87/strata-remote/issues)

## Nota sul nome

Strata Remote è un client di terze parti, indipendente, per il progetto [Strata](https://github.com/Niko1221/Strata).
Non è affiliato, approvato o certificato dai maintainer di Strata.