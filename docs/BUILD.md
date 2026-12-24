# Building and testing Bitwig Move Studio

[Project overview](../README.md) · [Install the packaged extension](INSTALL.md)

Use the packaged release for normal use. The build script targets macOS with Bitwig Studio installed at `/Applications/Bitwig Studio.app`. The 0.99.0 beta targets Bitwig Studio 6.2 Beta 3 on macOS. It requires controller API 26 and retains the beta API opt-in. The script uses Bitwig’s bundled Java runtime and libraries, the Eclipse compiler (ECJ 3.41.0) and the macOS command-line utilities curl, shasum and zip.

## Build

From the repository root, run

```sh
bash src/build.sh
```

By default, the script downloads ECJ from Maven Central into a temporary directory and verifies its SHA-256 checksum. To build offline with a local copy of the same compiler, run

```sh
ECJ="/absolute/path/to/ecj-3.41.0.jar" bash src/build.sh
```

The script verifies the compiler, compiles the Java files with Java 22 language support, runs the checks with assertions enabled and creates `Bitwig Move Studio.bwextension` in the repository root. It overwrites a previous build there. It does not install anything in Bitwig. The 0.99.0 suite reports 193 passes. Always check the exit status before using the output. The test classes are excluded from the extension.

ZIP timestamps can vary, so a rebuilt archive may have a different hash. To check the distributed ZIP itself, use the published checksum described in [Installation](INSTALL.md).

## Source layout

| Area | Entry points in src |
| --- | --- |
| Discovery, version and USB matching | MoveStudio.java |
| Routing and lifecycle | Controller.java, Mapping.java, Recovery.java |
| MIDI, LEDs and screen | LivePort.java, PadLights.java, Display.java, Screen.java |
| Playing and sequencing | PadGrid.java, DrumSteps.java, MelodicSteps.java, ClipLoop.java |
| Clip Launcher and mixer | Launcher.java, ClipWindow.java, TrackButtons.java, MixSteps.java |
| Device and parameter control | DeviceNavigation.java, TrackRemotes.java, VolumeFollow.java, MacClick.java |
| Offline checks | Check.java and the other Check files |

The last-clicked parameter feature uses macOS APIs to check the foreground application and left mouse button state. See [MacClick.java](../src/MacClick.java). The automated checks do not validate physical LED colours, touch response or USB reconnection.

## Hardware smoke test

Back up the installed version, quit Bitwig and follow [the installation steps](INSTALL.md). Use a muted test project with an armed Drum Machine track and a two-bar clip in the Clip Launcher containing a kick on Step 1.

1. Shift + tap the kick. Hold Step 1 without turning a control. Check the velocity display and release without removing the hit.
2. In Session Mode with Mix View open, Shift + tap the clip. Touch the corresponding encoder and compare the displayed volume with the mixer.
3. With recording off, launch the clip. Return to Note Mode and open Loop Mode. Check both bar indicators, stop playback and press Back to restore the sequencer.
