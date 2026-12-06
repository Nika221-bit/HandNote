# HandNote

Write a word with your finger in the bottom pad. When you pause, the app shrinks it and places it on the current line of the paper above, the way it would look if you wrote it in a notebook.

## Open and run
1. Unzip, then in Android Studio choose **File > Open** and pick the `HandNote` folder.
2. Wait for Gradle sync to finish. Android Studio downloads everything it needs.
3. Plug in your phone (USB debugging on) and press **Run ▶**.

## How to use
- Write **one word** between the dashed top guide and the solid baseline. Small letters go above the middle dotted line; tails (g, y, p) go below the baseline.
- Stop writing for about 1 second and the word jumps onto the paper. Words wrap to the next line on their own.
- **␣ Space** adds an extra gap. **↵ Line** starts a new line. **⌫ Undo** removes the last word.
- **⏱ Auto / ✋ Manual** switches between auto-placing and placing only when you press **✓ Done**.
- 🎨 theme · ✏️ pen thickness · 🔍 line size · 💾 save page as PNG (Pictures/HandNote) · 🗑 clear.

Your page is saved automatically and comes back when you reopen the app.

## Files
- `WritingPadView.kt`: the finger pad, and the conversion from pad pixels to "line units"
- `PaperView.kt`: the paper ruling and the word layout/wrapping
- `Themes.kt`: the 8 paper themes. Add your own by copying one entry.
- `Model.kt`: word data and saving to JSON
- `MainActivity.kt`: screen layout and buttons
