# Install Bitwig Move Studio on macOS

[Back to Bitwig Move Studio](../README.md) · [Printable installation guide](Installation.pdf)

## Before you start

You need Ableton Move, a USB-C cable that carries data and Bitwig Studio. The 0.99.0 beta was built and tested offline with **Bitwig Studio 6.2 Beta 3 on macOS** and requires **controller API 26** with the beta opt-in enabled. Other combinations have not been validated. Bitwig runs the extension directly. You can leave Ableton Live closed.

## Download and check the release

1. In the repository’s **Releases**, open **v0.99.0**. Under **Assets**, download `Bitwig-Move-Studio-0.99.0-macOS.zip`. The automatically generated source archives contain developer files.
2. Optionally download the matching `.zip.sha256` file to the same folder. In Terminal, from that folder, run the following command.

```sh
shasum -a 256 -c Bitwig-Move-Studio-0.99.0-macOS.zip.sha256
```

Expect `Bitwig-Move-Studio-0.99.0-macOS.zip: OK`. If the check fails, download the files again before proceeding.

## Install or update

1. Save open projects. Quit Bitwig Studio and close Ableton Live.
2. Unzip the package. In Finder press **Command + Shift + G**, paste the path below and press Return.

   ```text
   ~/Documents/Bitwig Studio/Extensions/
   ```

3. If necessary, create the `Extensions` folder inside `Bitwig Studio`. Move the old extension file (previously named `Move Studio.bwextension`) **outside** Extensions. Keep the existing controller entry in Bitwig so it can reuse your preferences. Leave unrelated controllers alone.
4. Copy only `Bitwig Move Studio.bwextension` into Extensions. Keep one installed copy. Store the PDFs wherever you prefer.
5. Connect and power on Move. In Standalone Mode, hold **Shift**, tap **Step 2** (second button from the left on the **Step sequencer**), then release Shift. Turn the wheel to **Control Live** and press it. If Move is already waiting for Live, continue to Bitwig.

## Connect in Bitwig

Open **Settings → Controllers**. If the controller is missing, use **Add Controller → Ableton → Bitwig Move Studio** once. Disable any test controller or other mapping that claims the same Move ports.

| Setting | Expected value |
| --- | --- |
| MIDI input | Ableton Move Live Port |
| MIDI output | Ableton Move Live Port |
| USB display | Move Display |
| Version | 0.99.0 |
| Live ports | Control Live |
| Display | Connected, 128 × 64 |

With transport stopped, hold Shift to check the shortcut lights. Release Shift. Press the Note/Session toggle to enter Session Mode, then press it again for Note Mode. Shift + Note/Session switches Bitwig between Arrange View and Mix View. For a first recording, follow [page 1 of the manual](User-manual.pdf).

## Troubleshooting

| Symptom | What to try |
| --- | --- |
| No entry under Controllers | Check the file extension, folder and Bitwig version. Restart Bitwig after copying the file. |
| No response from pads | Check both Live Port assignments and the data cable. Close Live. Show Diagnostics and try **MIDI → Connect Move**. |
| Pads work but the screen is blank | Check Move Display separately. Resume USB updates if paused in Diagnostics. With playback stopped, reconnect USB after five seconds and allow about 15 seconds for recovery. |
| Pads light but there is no sound | Check Note Mode, instrument, track arm, monitoring, mute, solo and output. In Drums, play a populated pad in the left half. |
| A note remains held | In the controller settings use **Held notes → Release pads**. |
| Volume encoder adjusts an unexpected parameter | Click the desired parameter in Bitwig while it is in front. Release any held step, drum pad or track selector. Use **Assignment → Clear target** to clear the pinned control. |

## Roll back or remove

To roll back, save projects, quit Bitwig and replace the extension with your saved copy. Restart and check the version and ports. To uninstall, remove the controller entry in Bitwig, quit the app and move the extension out of Extensions.

See also [Move manual, section 18](https://www.ableton.com/en/move/manual/) · [Bitwig controller installation](https://www.bitwig.com/support/technical_support/how-do-i-add-a-controller-extension-or-script-17/)
