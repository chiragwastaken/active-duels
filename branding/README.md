# ActiveDuels branding

`logo-800.png` is the code-drawn 800x800 ActiveDuels project icon. It replaces the earlier AI-generated icon.

- Drawn entirely by `generate_logo.py` as vector shapes and rendered to PNG with headless Chrome or Edge.
- No image model, stock art, raster tracing or external image assets were used. The PNG has no watermark.
- The wooden pickaxe wallpaper uses the official Minecraft wooden pickaxe sprite at low opacity, so it reads as texture rather than arrows.
- The ender pearl and diamond sword use the official Minecraft item sprites, pixel for pixel, with a soft rim glow and drop shadow.
- The item sprites are read directly from a local Minecraft Java client JAR when the logo is generated. They are not stored in this repository.

## Files

| File | Purpose |
| :--- | :--- |
| `logo-800.png` | Final 800x800 icon for Modrinth |
| `logo.svg` | Editable vector source with the sprites embedded as square pixels |
| `generate_logo.py` | Generator for both files |

## Regenerate

Requires Python 3.9+, Pillow, and Chrome or Edge.

```powershell
python branding/generate_logo.py --mc-jar "C:\path\to\1.21.11.jar"
```

On Windows the script also looks for a Minecraft client JAR in `%APPDATA%\.minecraft\versions` and in the local test client folder. Set `MINECRAFT_JAR` or pass `--mc-jar` to point at a specific JAR. Use `--browser` or `CHROME_PATH` if Chrome or Edge is not found automatically.
