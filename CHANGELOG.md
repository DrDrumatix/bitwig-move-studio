# Release notes

## 0.99.0 · Beta for macOS

This beta brings the development builds together under the Bitwig Move Studio name. The controller ID, mappings and preference keys are unchanged. Version 1.0 is planned after Bitwig Studio 6.3 is released and compatibility is verified.

### Features

- Play In-Key, Chromatic and Piano layouts, or use the left 4 × 4 pads with Drum Machine.
- Sequence drum hits and melodic chords. Adjust velocity, length and timing on individual steps.
- Launch clips and scenes, record new takes, capture recent MIDI and overdub an existing MIDI clip.
- Switch between Arrange View and Mix View, navigate track banks and control FX tracks and the master track.
- Browse devices and Remote Controls pages. Adjust the last clicked parameter with the Volume encoder.
- Read track colours, clip activity, parameter values and navigation hints on Move.

### Compatibility and limits

- Built on macOS with Bitwig Studio 6.2 Beta 3. All 193 automated checks passed. Controller API 26 is required and the beta API opt-in remains enabled. Other systems and Bitwig versions are unverified.
- Some commands check up to 64 tracks or scenes. BANK LIMIT indicates the controller could not safely check the entire target range.
- For Clip Launcher overdub, arm only the target track. Automation Arm controls Automation Write for the Arranger.
- Some OLED characters are replaced with a question mark. A chord deletion can require several Undo actions.

See the [installation guide](docs/INSTALL.md) and [controller map](docs/Controller-map.pdf).
