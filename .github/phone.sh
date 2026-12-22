# Drives the debug app on an emulator and takes pictures.
mkdir -p shots; P=com.tachionx.orma; A=$P/.MainActivity
shot(){ sleep ${2:-2}; adb exec-out screencap -p > shots/$1.png; }
tapt(){ # tap the first node whose text or description matches
  adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull -q /sdcard/u.xml u.xml >/dev/null 2>&1
  xy=$(python3 .github/find.py u.xml "$1"); echo "tap $1 -> $xy"; [ -n "$xy" ] && adb shell input tap $xy; sleep 1; }
adb install -r dbg/debug.apk; adb logcat -c
adb shell pm grant $P android.permission.RECORD_AUDIO; adb shell pm grant $P android.permission.ACTIVITY_RECOGNITION; adb shell pm grant $P android.permission.POST_NOTIFICATIONS
adb shell am start -W -n $A; shot 00_benvenuto 5
adb shell am force-stop $P; adb shell am start -W -n $A --es demo it; shot 01_oggi 6
tapt "Soldi"; shot 02_soldi; tapt "Anno"; shot 03_soldi_anno; tapt "Risultato"; shot 04_risultato; adb shell input swipe 500 1700 500 500 300; shot 05_soldi_sotto
tapt "Cibo"; tapt "Mese"; shot 06_cibo; adb shell input swipe 500 1700 500 400 300; shot 07_equilibrio; adb shell input swipe 500 1700 500 300 300; shot 08_vitamine
tapt "Movimento"; tapt "Settim."; shot 09_movimento; tapt "Inizia"; shot 10_sessione 4; tapt "Ferma e salva"; shot 11_sessione_salvata; tapt "Annulla"
adb shell "am start -n $A --es say 'speso 12 euro e 50 di benzina, mangiato panino con prosciutto crudo e mozzarella e corso 30 minuti'"; shot 12_frase 3; tapt "Fatto"
adb shell "am start -n $A --es say 'mangiato una zuppetta strana'"; shot 13_sconosciuto 3; tapt "È un cibo"; shot 14_cerca 4; adb shell input keyevent 4; sleep 1; adb shell input keyevent 4; sleep 1
tapt "Impostazioni"; shot 15_impostazioni; tapt "Categorie e spese fisse"; shot 16_categorie; adb shell input keyevent 4; sleep 1; adb shell input keyevent 4
adb shell cmd uimode night yes; shot 17_scuro 4; tapt "Soldi"; shot 18_scuro_soldi; adb shell cmd uimode night no
adb shell am force-stop $P; adb shell am start -W -n $A --es demo en; shot 19_english 6; tapt "Speak"; shot 20_mic 3
adb logcat -d -b crash > shots/crash_debug.txt
adb uninstall $P; adb logcat -c; adb install dbg/release.apk; adb shell am start -W -n $A; shot 21_release 5; adb shell input swipe 500 1800 500 300 200; tapt "Start"; tapt "Inizia"; shot 22_release_oggi 3
adb logcat -d -b crash > shots/crash_release.txt; adb logcat -d | grep -iE "$P|AndroidRuntime" | tail -60 > shots/log.txt; true
