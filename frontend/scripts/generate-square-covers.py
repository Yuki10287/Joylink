"""Generate web derivatives without changing the official square-cover JPGs.

Requires Pillow: python -m pip install Pillow
Run from any directory: python frontend/scripts/generate-square-covers.py
"""
from pathlib import Path

from PIL import Image

source_directory = Path(__file__).resolve().parents[1] / 'src/assets/square-covers'
output_directory = source_directory / 'web'
output_directory.mkdir(exist_ok=True)

for source in sorted(source_directory.glob('*.jpg')):
    with Image.open(source) as original:
        image = original.convert('RGB')
        image.thumbnail((384, 384), Image.Resampling.LANCZOS)
        image.save(output_directory / (source.stem + '.webp'), 'WEBP', quality=82, method=6)
