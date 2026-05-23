# Sample Question Banks

Drop-in JSON files teachers can import via the "Ngân hàng câu hỏi" screen
(top-right upload icon).

## Format

```json
[
  {
    "content": "Question text — Vietnamese or any UTF-8 string",
    "options": ["A", "B", "C", "D"],     // exactly 4 entries
    "correctIndex": 0,                    // 0..3, which option above is correct
    "subject": "Toán",                    // optional, defaults to "Khác"
    "tags": "lop12,dao-ham"               // optional, comma-separated
  }
]
```

The importer:
- Skips rows with missing content / wrong option count / out-of-range correctIndex
- Reports `imported` and `skipped` counts in the snackbar

## Files in this folder

| File | Subject | Count | Notes |
|---|---|---|---|
| `toan-thpt-2026.json` | Toán | 25 | Mix of Lớp 10/11/12, đại học |
