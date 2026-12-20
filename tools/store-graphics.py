"""Copies the drawn store graphics into store/graphics in the formats Google Play accepts."""
from pathlib import Path
from PIL import Image

root = Path(__file__).resolve().parent.parent
sizes = {"icon": (512, 512), "feature-graphic": (1024, 500), "screenshot-5-landscape": (1920, 1080)}
for source in sorted((root / "app/build/store").glob("*.png")):
    image = Image.open(source)
    expected = sizes.get(source.stem, (1080, 1920))
    if image.size != expected:
        raise SystemExit(f"{source.name} is {image.size}, expected {expected}")
    # Play wants alpha in the icon and none in the rest.
    out = root / "store/graphics" / source.name
    image.convert("RGBA" if source.stem == "icon" else "RGB").save(out, optimize=True)
    print(out.name, image.size, f"{out.stat().st_size // 1024} KB")
