# Phiếu Trả Lời Trắc Nghiệm — Bundled Templates

Drop the official BGD answer-sheet PDFs here, organized by year.

## Layout

```
templates/
├── 2025/
│   ├── bgd-a4-50.pdf
│   └── bgd-a4-trac-tu-luan.pdf
└── 2026/
    ├── bgd-a4-50.pdf
    ├── bgd-a4-120.pdf
    └── bgd-a5-50.pdf
```

## Where to get the PDFs

Use the official sources documented in `docs/PHIEU_SOURCES.md` at the
project root. The chamthi.com Google Drive folders are the canonical
mirror — re-host the same PDFs here so the app works offline.

## File-naming convention

`{authority}-{format}-{question_count}.pdf`

- `authority`: `bgd` for Bộ GD-ĐT, `so-{tinh}` for Sở GD tỉnh
- `format`: `a4`, `a5`, `a3`
- `question_count`: number of multiple-choice questions on the sheet

## Updating

When BGD issues a new circular (e.g. `1300/BGDĐT-QLCL`):
1. Drop the new PDFs into the matching year folder
2. Add a `PhieuTemplate` entry to `PhieuLibrary.kt`
3. Bump app `versionCode` and ship an update

The code reads the catalogue from `PhieuLibrary.all` — no UI changes needed.
