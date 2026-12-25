# AURA (Web Demo)

A local-first music companion demo inspired by the AURA master prompt.

## Run
1. Open `index.html` in a browser (double-click), or
2. Serve the folder locally for best audio/visualizer behavior:

   - Python: `python -m http.server 5173`
   - Then open: `http://localhost:5173`

## What works
- Import your own local audio files (MP3/WAV/OGG/M4A etc., browser-supported)
- Play/pause/next/prev/seek/volume/shuffle/repeat
- Real-time visualizer (Web Audio analyser)
- Mood Journey recommendations with reasons (based on track metadata)
- Fit-the-Time queue builder (builds a queue to match the minutes you have)
- Quick notes, tasks, and a focus timer (Pomodoro)
- Relax Space: ambient scenes + breathing guide + wind-down timer
- Vocabulary builder with simple spaced review flashcards
- Melody loop creator (step sequencer)
- Simple Mode (big controls)
- Local persistence via browser localStorage (notes/tasks/playlists/settings/vocab)
- Export notes (Markdown) and export data (JSON)

## Notes
- This is a web demo build so it runs immediately. The full AURA master prompt targets a Java/JavaFX desktop + native Android architecture.
- Imported file URLs live for the current browser session; metadata and your app data are saved locally.
- Everything stays on your device. No uploads.
