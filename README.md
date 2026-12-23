# Orma

App Android per tenere traccia di soldi, cibo, movimento e tempo con una frase detta o scritta. Tutto sul telefono, italiano e inglese.

- `core/` motore puro in Kotlin: frasi, numeri a parole, categorie, budget, calorie, nutrienti, scontrini. Coperto da test (`app/src/test`), con le frasi di riferimento in `golden.tsv`.
- `data/` database SQLite, impostazioni, copia di sicurezza, esportazione PDF ed Excel.
- `sys/` voce, foto, passi, avvisi, widget.
- `ui/` schermate Compose.

Ogni push su `main` esegue i test, crea l'APK firmato e lo prova su un emulatore. Risultati nei rami `build` (APK) e `phone` (immagini).

`signing/orma.p12` è la chiave di firma, cifrata. La password non è nel repository: sta nel segreto Actions `ORMA_PASSWORD`. L'APK da scaricare è nel ramo `apk`: https://github.com/tachionx2/Orma/raw/apk/Orma.apk.

Alimenti: USDA National Nutrient Database SR28 (pubblico dominio). Valori di riferimento: EFSA; limiti OMS. Carattere: Schibsted Grotesk (SIL OFL 1.1, vedi `OFL.txt`).
