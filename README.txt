BUILD THE APK (no Android Studio needed)
1. Copy your Plotter_Writer.html into app/src/main/assets/ (keep that exact name; it is used instead of index.html).
2. Create a free GitHub repo, upload ALL these files (keep the .github folder), commit.
3. Open the repo > Actions > "Build APK" > wait ~3 min > download artifact "PlotterWriter-apk" (zip) > unzip > app-debug.apk.
4. Copy the APK to your phone, install it (allow "install unknown apps").
Or: open this folder in Android Studio and press Run.

BEFORE FIRST USE
- Pair the HC-05/HC-06 in Android Bluetooth settings (PIN 1234 or 0000).
- The HC-05's baud must match GRBL (115200 normally). Factory default is 9600, so set it once with AT commands:
  HC-05: AT+UART=115200,0,0     HC-06: AT+BAUD8
- Wiring: HC-05 TX -> Arduino RX(0), HC-05 RX -> Arduino TX(1) through a voltage divider (1k + 2k), 5V and GND.
  Disconnect the HC-05 TX/RX wires while uploading GRBL by USB.
- Open the app, press Connect in the page, choose the HC-05 from the list.
Test page (index.html as shipped): Connect, send "$$" and you should see GRBL settings.

Saved files (project file, G-code) go to the phone's Download folder.
If Bluetooth drops, close and reopen the app, then press Connect.
