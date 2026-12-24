# Release notes

## 1.0.2

- Renamed the extension and guides to Bitwig Move Studio. The controller ID, mappings and preference keys are unchanged.
- When upgrading, keep the controller entry in Bitwig and move the previous extension file outside Extensions before installing the new file.

## 1.0.1

- The Arrange View mute and solo overlays now show `TRACK BUTTONS`.
- When the Volume encoder has no target, the display reads `CLICK A PARAMETER` / `IN BITWIG`.
- All mappings and preferences are unchanged. All 192 automated checks passed. Hardware acceptance was performed on 1.0.0.

## 1.0.0

First stable version of Bitwig Move Studio for Ableton Move and Bitwig Studio on macOS.

- Play In-Key, Chromatic and Piano layouts, or use the left 4 × 4 pads with Drum Machine.
- Sequence drum hits and melodic chords. Adjust velocity, length and timing on individual steps.
- Launch clips and scenes, record new takes, capture recent MIDI and overdub an existing MIDI clip.
- Switch between Arrange View and Mix View, navigate track banks and control FX tracks and the master track.
- Browse devices and Remote Controls pages. Adjust the last clicked parameter with the Volume encoder.
- Read track colours, clip activity, parameter values and navigation hints on Move.

### Compatibility and limits

- Validated on macOS with Bitwig Studio 6.2 Beta 3 and API 26 (beta). Other systems and Bitwig versions are unverified.
- Some commands check up to 64 tracks or scenes. BANK LIMIT indicates the controller could not safely check the entire target range.
- For Clip Launcher overdub, arm only the target track. Automation Arm controls Automation Write for the Arranger.
- Some OLED characters are replaced with a question mark. A chord deletion can require several Undo actions.

See the [installation guide](docs/INSTALL.md) and [controller map](docs/Controller-map.pdf).
