# ChấmBài Community Question Bank

Open-source registry of multiple-choice question packs for Vietnamese
teachers, consumed by the [ChấmBài Android app](https://github.com/chambai-vn/cham-bai-app).

License: **CC-BY-SA-4.0** for all content unless a specific pack overrides it.

## Layout

```
community-bank/
├── index.json                 # Master registry — list of every pack
├── packs/
│   ├── toan/
│   │   ├── thpt-2026-de1.json
│   │   └── …
│   ├── tieng-anh/
│   │   └── …
│   └── van/
│       └── …
├── docs/
└── README.md
```

The app fetches `index.json` first, then downloads individual pack JSONs
on demand when the teacher previews or imports them.

## index.json schema

```json
{
  "schemaVersion": 1,
  "updatedAt": "2026-05-10",
  "packs": [
    {
      "id": "unique-slug",
      "title": "Human-friendly title",
      "subject": "Toán",
      "grade": 12,
      "questionCount": 10,
      "author": "github-handle",
      "license": "CC-BY-SA-4.0",
      "description": "One-line summary",
      "tags": ["thpt", "luyen-thi"],
      "pathRelativeToRoot": "packs/toan/thpt-2026-de1.json"
    }
  ]
}
```

## Pack JSON schema

```json
{
  "id": "must-match-index-entry",
  "title": "...",
  "subject": "Toán",
  "author": "github-handle",
  "license": "CC-BY-SA-4.0",
  "updatedAt": "2026-05-10",
  "questions": [
    {
      "content": "Đạo hàm của f(x) = x^3 là?",
      "options": ["3x^2", "x^2", "3x", "x^3"],
      "correctIndex": 0,
      "difficulty": 1,
      "tags": "lop12,dao-ham"
    }
  ]
}
```

Field rules:
- `options`: exactly 4 entries
- `correctIndex`: 0..3, indexes the `options` array
- `difficulty`: 1..5 (1 = easy, 5 = hard); defaults to 3 if omitted
- `tags`: comma-separated, free-form

## How to contribute

1. Fork this repo.
2. Add your pack JSON under `packs/<subject>/<id>.json`.
3. Append a matching entry to `index.json`.
4. Open a pull request. We review within a week.

## Content rules

- Vietnamese UTF-8.
- No copyright violations — use BGD-published items, items you authored,
  or items the original author has clearly licensed for redistribution.
- No promotional content, no PII, no offensive material.
- 4 distinct options per question — avoid "All of the above" / "None of
  the above" since they confuse the OMR analytics.

## How the app uses this

- Default registry root: `https://raw.githubusercontent.com/chambai-vn/community-bank/main/`
- Teachers can override the URL in the app to point at a fork or a
  private school registry.
- Imported packs flow into the same Room database as manually-imported
  JSON, so the Question Bank, PDF shuffler, and SRS practice all see them.
