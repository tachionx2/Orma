# Drives the debug app on an emulator and takes pictures.
mkdir -p shots; P=com.tachionx.orma; A=$P/.MainActivity
shot(){ sleep ${2:-2}; adb exec-out screencap -p > shots/$1.png; }
tapt(){ # tap the first node whose text or description matches
  adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull -q /sdcard/u.xml u.xml >/dev/null 2>&1
  xy=$(python3 .github/find.py u.xml "$1"); echo "tap $1 -> $xy"; [ -n "$xy" ] && adb shell input tap $xy; sleep 1; }
adb shell settings put global hide_error_dialogs 1; adb shell settings put secure anr_show_background 0; sleep 25
adb install -r dbg/debug.apk; adb logcat -c
adb shell pm grant $P android.permission.RECORD_AUDIO; adb shell pm grant $P android.permission.ACTIVITY_RECOGNITION; adb shell pm grant $P android.permission.POST_NOTIFICATIONS
adb shell am start -W -n $A; shot 00_benvenuto 5
adb shell am force-stop $P; adb shell am start -W -n $A --es demo it; shot 01_oggi 6
tapt "Soldi"; shot 02_soldi; tapt "Anno"; shot 03_soldi_anno; tapt "^Risultato"; shot 04_risultato; adb shell input swipe 500 1700 500 500 300; shot 05_soldi_sotto
tapt "Cibo"; tapt "Mese"; shot 06_cibo; adb shell input swipe 500 1700 500 400 300; shot 07_equilibrio; adb shell input swipe 500 1700 500 300 300; shot 08_vitamine
tapt "Movimento"; tapt "Settim."; shot 09_movimento; tapt "Inizia"; shot 10_sessione 4; tapt "Ferma e salva"; shot 11_sessione_salvata; tapt "Annulla"
tapt "Tempo"; shot 30_tempo; tapt "Avvia Lavoro"; tapt "Avvia Musica"; shot 31_due_insieme 3; tapt "Ferma Musica"; shot 31b_fermato 1; tapt "Annulla"; shot 31c_ripreso 2
adb emu sensor set proximity 0; sleep 3; tapt "Ferma Lavoro"; shot 31d_in_tasca 1; adb emu sensor set proximity 1; sleep 2; tapt "^Lavoro"; shot 31e_nome 2; adb shell input keyevent 4; sleep 1; adb shell dumpsys notification --noredact | grep -A3 "id=8" | head -8 > shots/notifica.txt; adb shell input swipe 540 1700 540 500 300; shot 32_tempo_sotto
adb shell input swipe 540 500 540 1700 300; sleep 1; tapt "Mese"; shot 33_mese; tapt "Soldi"; adb shell input tap 123 1066; shot 34_barra; tapt "Apri"; shot 35_giorno; adb shell input tap 540 515; shot 36_calendario 3; adb shell input keyevent 4; sleep 1
adb shell am force-stop $P; adb shell am start -W -n $A; sleep 3; tapt "Tempo"; shot 37_riaperta; adb shell "am start -n $A --es say 'ferma tutto'"; shot 38_ferma 2
adb shell "am start -n $A --es say 'ieri lavoro dalle 9 e mezza alle 12 e studio 45 minuti'"; shot 39_a_voce 3; tapt "Fatto"; adb shell "am start -n $A --es say 'giardinaggio 2 ore'"; shot 40_nuova 3; tapt "Crea"; shot 41_creata 2; tapt "Fatto"; tapt "Tempo"; adb shell input swipe 540 1700 540 700 300; sleep 1; tapt "Aggiungi a mano"; shot 42_a_mano 2; tapt "^Fine"; shot 43_ora 2; adb shell am force-stop $P; adb shell am start -W -n $A; sleep 3
tapt "Soldi"; tapt "Trim."; shot 44_trimestre; tapt "Giorno"; shot 45_soldi_giorno; tapt "Mese"; adb shell input swipe 500 1700 500 300 200; adb shell input swipe 500 1700 500 300 200; sleep 1; tapt "Esporta"; shot 48_esporta 1; adb shell input keyevent 4; sleep 1; tapt "Tempo"; adb shell input swipe 300 370 300 370 900; shot 47_modifica 2; adb shell am force-stop $P; adb shell am start -W -n $A; sleep 3; tapt "Cibo"; shot 46_cibo_settimana
adb shell "am start -n $A --es say 'inizio lavoro in clean room'"; shot 49_nuova_lunga 3; tapt "Crea e avvia"; shot 50_avviata 2; adb shell "am start -n $A --es say 'fine lavoro clean room'"; shot 51_fine 2
adb shell "am start -n $A --es say 'inizio palestra'"; shot 52_palestra 3; adb shell "am start -n $A --es say 'finisco palestra'"; shot 53_fine_palestra 3; tapt "Annulla"
tapt "Cibo"; tapt "Anno"; for i in 1 2 3 4 5 6; do adb shell input swipe 500 1700 500 300 150; done; shot 54_peso 2; adb shell input swipe 500 600 500 1700 150; shot 54b_peso 1; tapt "Oggi"
adb shell "am start -n $A --es say 'speso 12 euro e 50 di benzina, mangiato panino con prosciutto crudo e mozzarella e corso 30 minuti'"; shot 12_frase 3; tapt "Fatto"
adb shell "am start -n $A --es say 'mangiato una zuppetta strana'"; shot 13_sconosciuto 3; tapt "È un cibo"; shot 14_cerca 4; adb shell am force-stop $P; adb shell am start -W -n $A; sleep 3
tapt "12 € benzina, una mela…"; adb shell input text "benzina%s40%sfarmacia%s12.30"; shot 14b_scrivo 2; adb shell input keyevent 66; shot 14c_scritto 2; tapt "Fatto"
adb root; sleep 4; adb push .github/scontrino.jpg /data/data/$P/files/r.jpg; adb push .github/bianco.jpg /data/data/$P/files/b.jpg; adb shell chmod 666 /data/data/$P/files/r.jpg /data/data/$P/files/b.jpg
adb shell am start -n $A --es photo receipt:r.jpg; shot 14d_scontrino 6; tapt "Fatto"
adb shell am start -n $A --es photo receipt:b.jpg; shot 14e_senza_totale 5; tapt "Annulla"
adb shell am start -n $A --es photo plate:b.jpg; shot 14f_piatto 5; adb shell am force-stop $P; adb shell am start -W -n $A; sleep 3
adb shell am start -n $A --ez probe true; sleep 12; adb pull /data/data/$P/files/probe shots/probe
tapt "Impostazioni"; shot 15_impostazioni; adb shell input swipe 500 1800 500 200 150; adb shell input swipe 500 1800 500 200 150; adb shell input swipe 500 1800 500 200 150; adb shell input swipe 500 1800 500 200 150; shot 15b_dati 2; adb shell input swipe 500 300 500 1900 100; adb shell input swipe 500 300 500 1900 100; adb shell input swipe 500 300 500 1900 100; adb shell input swipe 500 300 500 1900 100; sleep 1; tapt "Categorie e spese fisse"; shot 16_categorie; adb shell input keyevent 4; sleep 1; adb shell input keyevent 4
adb shell cmd uimode night yes; shot 17_scuro 4; tapt "Soldi"; shot 18_scuro_soldi; adb shell cmd uimode night no
adb shell am force-stop $P; adb shell am start -W -n $A --es demo en; shot 19_english 6; tapt "Speak"; shot 20_mic 3
adb shell wm density 540; adb shell settings put system font_scale 1.3; adb shell am force-stop $P; adb shell am start -W -n $A --es demo it; shot 23_piccolo 6; tapt "Soldi"; shot 24_piccolo_soldi; tapt "Movimento"; shot 25_piccolo_mov; tapt "Tempo"; shot 28_piccolo_tempo
adb shell "am start -n $A --es say 'speso 12 euro di benzina, mangiato prosciutto crudo e mozzarella e corso 30 minuti'"; shot 26_piccolo_frase 3; adb shell input swipe 500 1700 500 300 300; shot 27_piccolo_frase 1
adb shell wm density reset; adb shell settings put system font_scale 1.0
adb shell am force-stop $P; adb shell am start -W -n $A --es demo it --ez bycat true; sleep 5; tapt "Soldi"; tapt "Mese"; adb shell input swipe 500 1700 500 700 300; shot 60_tetti 2
tapt "^Bar e ristoranti"; shot 61_categoria 2; tapt "Tetto al mese"; adb shell input text "150"; shot 62_tetto 2; adb shell input keyevent 4; sleep 1; adb shell input swipe 500 1500 500 500 300; shot 63_storico 2; adb shell input keyevent 4; shot 64_dopo 2
tapt "Impostazioni"; shot 65_opzione 2; adb shell input keyevent 4; sleep 1
adb shell am force-stop $P; adb shell am start -W -n $A --es demo it --ez plans true; sleep 5; shot 70_oggi_piani 2
adb shell "am start -n $A --es say 'ricordami di chiamare il medico oggi alle 23'"; shot 71_promemoria 3; tapt "Salva"; shot 72_oggi_dopo 2; adb shell input swipe 500 1500 500 900 300; tapt "Vitamina D 8:00, da prendere"; tapt "Segna fatto"; shot 72b_presa 2
adb shell "am start -n $A --es say 'ricordami ogni giorno alle 22 di leggere'"; shot 72c_ripetuto 3; tapt "Salva"; adb shell input swipe 500 1500 500 900 300; shot 72d_elenco 2; tapt "^Leggere"; shot 72e_serie 2; tapt "Più"; tapt "Ogni mese"; shot 72j_mese 2; adb shell input swipe 500 1500 500 900 250; shot 72m_salta 2; tapt "Ogni settimana"; shot 72g_giorni 2; adb shell input swipe 500 1600 500 900 250; shot 72h_fine 2; tapt "Salta solo questa volta"; shot 72f_saltato 2
adb shell "am start -n $A --es say 'ricordami ogni due settimane il martedi alle 10 la fisioterapia fino al 30 giugno'"; shot 72i_due_settimane 3; tapt "Salva"
adb shell "am start -n $A --es say 'ricordami il primo lunedi del mese alle 9 la riunione di condominio'"; shot 72k_primo_lunedi 3; tapt "Salva"
adb shell "am start -n $A --es say 'ricordami ogni giorno alle 23 il diario tranne il 26 dicembre e il 1 gennaio'"; shot 72n_tranne 3; adb shell input swipe 500 1500 500 700 250; shot 72o_tranne_date 2; tapt "Salva"; adb shell input swipe 500 1500 500 600 300; shot 72l_elenco 2; adb shell input swipe 500 600 500 1500 300
tapt "Soldi"; tapt "Mese"; adb shell input swipe 500 1700 500 500 250; adb shell input swipe 500 1700 500 900 250; shot 73_obiettivi 2; tapt "^Vacanza"; shot 74_obiettivo 2; adb shell input keyevent 4; sleep 1
tapt "Cibo"; tapt "Aggiungi un bicchiere"; tapt "Aggiungi un bicchiere"; tapt "Aggiungi un bicchiere"; adb shell input swipe 500 1500 500 1000 250; shot 75_acqua 2
adb shell "am start -n $A --es say 'bevuto un bicchiere d acqua'"; shot 75b_acqua_voce 3; tapt "Fatto"
tapt "Movimento"; adb shell input swipe 500 1700 500 700 250; shot 76_medicine 2; tapt "^Vitamina D"; shot 77_medicina 2; adb shell input keyevent 4; sleep 1
tapt "Tempo"; adb shell input swipe 500 1700 500 500 400; shot 78_promemoria 2; tapt "Nuovo"; shot 78b_nuovo 2; tapt "Annulla"; sleep 1
tapt "Impostazioni"; shot 79_impostazioni 2; tapt "Spese ricorrenti"; shot 80_ricorrenti 2; tapt "^Netflix"; shot 81_ricorrente 2; adb shell input keyevent 4; sleep 1; adb shell input keyevent 4; sleep 1; adb shell input keyevent 4; sleep 1
tapt "Soldi"; tapt "Mese"; shot L0_prima 2; adb shell settings put system accelerometer_rotation 0; adb shell settings put system user_rotation 1; sleep 4; shot L1_soldi_girato 2
tapt "Oggi"; shot L2_oggi 2; tapt "Cibo"; shot L3_cibo 2; tapt "Movimento"; shot L4_movimento 2; tapt "Tempo"; shot L5_tempo 2; adb shell "am start -n $A --es say 'ricordami di chiamare Anna domani alle 9'"; shot L6_scheda 3; tapt "Salva"; tapt "Impostazioni"; shot L7_impostazioni 2; adb shell input keyevent 4; sleep 1
tapt "Soldi"; adb shell cmd uimode night yes; sleep 3; shot L8_tema_cambiato 2; adb shell cmd uimode night no; sleep 2; adb shell settings put system user_rotation 0; sleep 4; shot L9_di_nuovo_dritto 2
adb shell dumpsys alarm | grep -A3 "$P" | head -30 > shots/alarm.txt; adb shell dumpsys notification --noredact | grep -iE "pkg=$P|android.title|android.text" | head -30 > shots/notif.txt
adb logcat -d -b crash > shots/crash_debug.txt
adb uninstall $P; adb logcat -c; adb install dbg/release.apk; for i in 1 2 3; do adb shell am force-stop $P; adb shell am start -W -n $A | grep TotalTime; done > shots/avvio.txt; shot 21_release 3; adb shell input swipe 500 1800 500 300 200; tapt "Start"; tapt "Inizia"; shot 22_release_oggi 3; tapt "Time"; shot 29_release_tempo 2; tapt "Work"; shot 29b_release_creata 2; tapt "Start Work"; shot 29c_release_avviata 3
adb shell input keyevent 4; sleep 1; tapt "Today"; shot 90_oggi_alto 2; tapt "Food"; shot 91_cibo_alto 2; tapt "Move"; shot 92_movimento_alto 2; tapt "Time"; shot 93_tempo_alto 2; tapt "Money"; shot 94_soldi_alto 2
adb shell wm size 1080x2040; sleep 3; tapt "Today"; shot 95_oggi_medio 3; tapt "Food"; shot 96_cibo_medio 2
adb shell wm size 1080x1800; sleep 3; tapt "Today"; shot 97_oggi_basso 3; tapt "Food"; shot 98_cibo_basso 2; tapt "Money"; shot 99_soldi_basso 2; adb shell wm size reset; sleep 2
adb logcat -d -b crash > shots/crash_release.txt; adb logcat -d | grep -iE "$P|AndroidRuntime" | tail -60 > shots/log.txt; true
