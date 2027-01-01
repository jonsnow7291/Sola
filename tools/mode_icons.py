#!/usr/bin/env python3
"""Iconos de los modos: genera los SVG (design/icons) y los vectores de Android."""
from pathlib import Path

ICONS = {
    "sun": "M12 7a5 5 0 1 1 0 10a5 5 0 1 1 0-10z M11 1.5h2v3.8h-2z M11 18.7h2v3.8h-2z M1.5 11h3.8v2H1.5z M18.7 11h3.8v2h-3.8z M4 5.4 5.4 4l2.7 2.7-1.4 1.4z M20 5.4 18.6 4l-2.7 2.7 1.4 1.4z M4 18.6 5.4 20l2.7-2.7-1.4-1.4z M20 18.6 18.6 20l-2.7-2.7 1.4-1.4z",
    "book": "M2 5c3-1.5 6.5-1.5 9 .5v14c-2.5-1.5-6-1.5-9-.5z M22 5c-3-1.5-6.5-1.5-9 .5v14c2.5-1.5 6-1.5 9-.5z",
    "sunset": "M6 16a6 6 0 0 1 12 0z M2 17.5h20v2H2z M6 21h12v1.5H6z M11 4h2v4.5h-2z M3 9.9l1.4-1.4 2.8 2.8-1.4 1.4z M21 9.9l-1.4-1.4-2.8 2.8 1.4 1.4z",
    "moon": "M12 3a9.5 9.5 0 1 0 9 12.8A8 8 0 0 1 12 3z M18 2.5l.9 2.1 2.1.9-2.1.9-.9 2.1-.9-2.1-2.1-.9 2.1-.9z",
    "steps": "M7 2.5c2 0 3 2 3 4.5s-1 4.5-2.5 4.5S4 9.500 4 7s1-4.5 3-4.5z M5 13h4.5c0 2-.7 3.5-2.2 3.5S5 15 5 13z M17 7.500c2 0 3 2 3 4.5s-2 4.500-3.5 4.500S14 14.500 14 12s1-4.5 3-4.5z M14.500 18H19c0 2-.8 3.5-2.3 3.500S14.500 20 14.500 18z",
    "clapper": "M3 10h18v10a1 1 0 0 1-1 1H4a1 1 0 0 1-1-1z M2.5 5.3 19.900 2.200l.7 3.900L3.200 9.200z M6.500 4.600l2.500 3.4 2-.4-2.500-3.400z M12.500 3.500l2.500 3.400 2-.4-2.500-3.400z",
    "candle": "M12 1.5c2.200 2.600 3.300 4.500 3.300 6a3.300 3.300 0 0 1-6.600 0c0-1.5 1.100-3.400 3.300-6z M8 12.500h8V21H8z M5 21.500h14V23H5z",
    "coffee": "M4 9h12v6.500a5 5 0 0 1-5 5H9a5 5 0 0 1-5-5z M16 10.500h2a3.200 3.200 0 0 1 0 6.400h-2v-2h2a1.200 1.200 0 0 0 0-2.400h-2z M7 2.500h2V7H7z M11 2.500h2V7h-2z M3 21.500h14V23H3z",
    "lamp": "M8.5 2.5h7l4 9h-15z M11 11.5h2V20h-2z M6.5 20h11v2h-11z",
    "heart": "M12 21C6 16.5 2.500 13 2.500 8.800c0-3 2.3-5.3 5.100-5.3 1.8 0 3.4.9 4.400 2.400 1-1.5 2.6-2.4 4.4-2.400 2.8 0 5.1 2.3 5.1 5.3C21.5 13 18 16.500 12 21z",
    "music": "M9 5l12-3v14.5a3.500 3 0 1 1-2-2.700V7l-8 2v10.500a3.500 3 0 1 1-2-2.7z",
    "leaf": "M21 3C10.500 3 4 7.500 4 14.500c0 1.600.4 3 1.200 4.200L3 21l1.400 1.400 2.300-2.300c1.200.9 2.700 1.400 4.300 1.4C18 21.500 21 14 21 3z",
    "game": "M7 6.500h10a5.500 5.500 0 0 1 5.400 6.600l-.8 4a2.600 2.6 0 0 1-4.400 1.300L14.800 16H9.2l-2.4 2.4a2.600 2.600 0 0 1-4.4-1.300l-.8-4A5.500 5.500 0 0 1 7 6.500z M7 8.500v2H5v2h2v2h2v-2h2v-2H9v-2z M16 8.700a1.300 1.3 0 1 1 0 2.600a1.300 1.3 0 1 1 0-2.6z M18.500 11.700a1.3 1.3 0 1 1 0 2.600a1.300 1.3 0 1 1 0-2.6z",
    "dumbbell": "M2 10h2V6.5h3.500v11H4V14H2z M22 10h-2V6.500h-3.500v11H20V14h2z M7.500 11h9v2h-9z",
    "food": "M5 2h1.5v6H8V2h1.500v6H11V2h1.500v7.500c0 1.700-1 2.900-2.500 3.400V22H7.500v-9.100C6 12.400 5 11.200 5 9.500z M19 2v20h-2.500v-7H14V8c0-3.300 2-6 5-6z",
}

root = Path(__file__).resolve().parent.parent
svg_dir = root / "design/icons"
res = root / "app/src/main/res/drawable"
svg_dir.mkdir(parents=True, exist_ok=True)
for name, path in ICONS.items():
    (svg_dir / f"{name}.svg").write_text(
        '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24" width="24" height="24" '
        f'fill="currentColor">\n  <path fill-rule="evenodd" d="{path}"/>\n</svg>\n'
    )
    (res / f"mode_{name}.xml").write_text(
        '<vector xmlns:android="http://schemas.android.com/apk/res/android"\n'
        '    android:width="24dp"\n    android:height="24dp"\n'
        '    android:viewportWidth="24"\n    android:viewportHeight="24">\n'
        '    <path\n        android:fillColor="#FFFFFFFF"\n        android:fillType="evenOdd"\n'
        f'        android:pathData="{path}" />\n</vector>\n'
    )
