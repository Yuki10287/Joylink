"""从归档官方原图生成后端媒体缩略图；需要 Pillow，不改写原图。"""
from pathlib import Path
from PIL import Image

ROOT = Path(__file__).resolve().parents[2]
OUTPUT = ROOT / "deploy/covers/thumbnails"
OUTPUT.mkdir(parents=True, exist_ok=True)
for source in sorted((ROOT / "assets/official-square-covers").glob("*.jpg")):
    with Image.open(source) as image:
        image = image.convert("RGB")
        image.thumbnail((384, 384), Image.Resampling.LANCZOS)
        image.save(OUTPUT / (source.name + ".jpg"), "JPEG", quality=82, optimize=True)
