# Bitwig Move Studio

Play instruments, sequence drums and chords, and launch clips in **Bitwig Studio** from **Ableton Move**. Bitwig Move Studio runs inside Bitwig as a Java controller extension. It uses Move’s Control Live Mode over USB-C and needs no companion app.

**[Installation](docs/INSTALL.md)** · [Controller map](docs/Controller-map.pdf) · [User manual](docs/User-manual.pdf)

![Bitwig Move Studio on Ableton Move](media/Bitwig-Move-Studio-Thumbnail.png)

## Get started on macOS

In **Releases**, open **v1.0.2** and download **Bitwig-Move-Studio-1.0.2-macOS.zip** under **Assets**. The source archives are for developers.

1. Save your work, quit Bitwig and close Ableton Live. Unzip the download.
2. If upgrading, move the old extension file outside Extensions and keep the existing controller entry. Copy only `Bitwig Move Studio.bwextension` into `~/Documents/Bitwig Studio/Extensions/`.
3. Connect Move with a USB-C data cable. From Standalone Mode, hold **Shift** and tap **Step 2** on the **Step sequencer**. Release Shift, choose **Control Live** and press the wheel.
4. Open Bitwig and check **Settings → Controllers → Bitwig Move Studio**. Use **Ableton Move Live Port** for both MIDI directions and **Move Display** for the screen.

**Tested with Bitwig Studio 6.2 Beta 3 on macOS, controller API 26 (beta).** Other Bitwig versions and operating systems are unverified. See [setup and troubleshooting](docs/INSTALL.md) for port conflicts, updating and rollback.

## Find the controls

- **Wheel** means the large control below the display. Turn it to browse and press it to confirm.
- **Encoders** are the eight controls above the pads. The **Volume encoder** is the separate one at the top right.
- **Track buttons** are the four buttons to the left of the pads. In Mix they launch scenes. In Arrange they select tracks.
- **Step sequencer** means the row of 16 step buttons below the pads. Count from the left. In Split, use the upper pad rows for chord steps.
- **Note/Session toggle** switches pad modes. Hold Shift while pressing it to change Bitwig’s view.

The [Ableton Move manual](https://www.ableton.com/en/move/manual/) names the physical controls in its glossary. The actions below describe Bitwig Move Studio’s Bitwig mapping. If the Volume encoder displays `CLICK A PARAMETER` / `IN BITWIG`, click a supported parameter in Bitwig to assign it.

## What you can do

| Workflow | On Move |
| --- | --- |
| Play melodies | Choose In-Key, Chromatic or Piano. Project key and scale stay in sync with Bitwig. |
| Sequence drums | Select a Drum Machine sound on the left 4 × 4 pads. Build its rhythm with the 16 buttons on the Step sequencer. |
| Write chords | Press Shift + Step 4 on a melodic track. Play notes below and place chords on the upper two rows. |
| Edit a step | Hold it and turn the Volume encoder for velocity or the wheel for length. Tap the left or right arrow button to nudge. |
| Control devices | Turn the wheel in Note Mode to browse devices. Shift + left or right arrow changes Remote Controls pages. |
| Adjust a parameter | Click a supported Bitwig parameter, move the pointer away and turn Move’s Volume encoder. |
| Launch clips | Press the Note/Session toggle. Arrange shows four tracks and eight scenes. Mix shows eight tracks and four scenes. |
| Mix tracks | In Mix Session, the eight encoders control track volumes. Use odd-numbered step buttons to select tracks and even-numbered buttons to stop clips. The four track buttons launch entire scenes. |
| Record ideas | Capture a recent phrase or overdub a playing MIDI clip with Shift + Record. Arm only the target track for overdub. |

## Try it without recording

Open a test project with an instrument track. Press the **Note/Session toggle** to enter Session Mode. Hold **Shift** and tap a pad to select a slot silently. Switch Bitwig’s view with **Shift + Note/Session** and watch the grid rotate. Press the toggle again to return to Note Mode.

The [illustrated controller map](docs/Controller-map.pdf) shows both grid orientations, all four playing layouts and the Shift shortcuts. The [manual](docs/User-manual.pdf) walks through a first loop and explains the recording and editing gestures.

## Project information

- [Release notes and limitations](CHANGELOG.md)
- [Build and test from source](docs/BUILD.md)
- To report a problem, include your Bitwig version, macOS version, Move firmware, mode and the shortest sequence that reproduces it. Remove private project names and paths from screenshots and logs.

Bitwig Move Studio is an independent project. It is not affiliated with or endorsed by Ableton or Bitwig. The [Schwung palette reference](https://github.com/charlesvestal/schwung/blob/main/src/shared/constants.mjs) is credited in [TrackButtons.java](src/TrackButtons.java).
