# Nguồn Phiếu Trả Lời BGD

Các template PDF cần drop vào `feature_phieu_library/src/main/assets/templates/`.

## Cấu trúc folder cần tạo

```
feature_phieu_library/src/main/assets/templates/
├── 2025/
│   ├── bgd-a4-50.pdf
│   └── bgd-a4-trac-tu-luan.pdf
└── 2026/
    ├── bgd-a4-50.pdf
    ├── bgd-a4-120.pdf
    └── bgd-a5-50.pdf
```

Tên file phải trùng với `assetPath` trong `PhieuLibrary.kt`. Đổi tên file
cần đổi cả ở đó.

## Nguồn tải (public domain — của Bộ GD-ĐT)

### Văn bản pháp lý gốc
- **Công văn 1257/BGDĐT-QLCL** (19/3/2026) — mẫu phiếu THPT 2026, Phụ lục 6
- **Công văn 1239/BGDĐT-QLCL** (24/3/2025) — mẫu phiếu THPT 2025, Phụ lục 6

Tải từ: https://moet.gov.vn hoặc https://vqa.moet.gov.vn

### Mirror chính thức (Google Drive)

Chamthi.com đã host 5 mẫu chuẩn dưới dạng PDF, cập nhật theo BGD:

| File | Drive folder |
|---|---|
| A4 50 câu (BGD chuẩn) | https://drive.google.com/drive/folders/10BW0TdfW81RUis_xE5I-epsfdhTBblou |
| A4 120 câu | https://drive.google.com/drive/folders/1B0mzIUBIcSQc59yHoxvTsdBjdK5N3MoJ |
| A5 50 câu | https://drive.google.com/drive/folders/1t_LyZf22kaGjo7tKzGxOlTq1BbCYrmKp |
| A4 trắc nghiệm + tự luận | https://drive.google.com/drive/folders/1EizpIheekUwO47Z5XAJzq0sb148tkIKn |
| A4 40 câu (ngang) | https://drive.google.com/drive/folders/1k8-xOBxEpF3HNleQhYpmNSmiSsNuCAB6 |

### Khác

- **TNMaker.net**: https://tnmaker.net/phieu-trac-nghiem/ và https://tnmaker.net/phieu-tltn-2025-bgd/
- **Download.vn**: https://download.vn/mau-phieu-lam-bai-thi-trac-nghiem-39969
- **Sở GD tỉnh** (search `phieu trả lời trắc nghiệm 2026 site:gov.vn`)

## Lưu ý kỹ thuật cho OMR pipeline

Pipeline `OmrPipeline` được tune cho mẫu **A4 50 câu chuẩn BGD**:
- Canonical size: 800 × 1100 px
- 2 cột (Q1-25 trái, Q26-50 phải)
- Bubble radius ~12 px sau warp
- Row height 32 px

Nếu dùng mẫu khác → tạo `SheetTemplate` mới và đo lại từ PDF gốc:
1. In ra giấy thật (offset, không photocopy)
2. Đo bằng thước (mm) → convert sang canonical px
3. Override `bubbleCenter()` cho layout mới

## Yêu cầu in ấn (theo Bộ GD-ĐT)

- **PHẢI** in offset chuẩn — không photocopy, không in màu
- Giấy A4 đúng kích thước 210 × 297 mm
- 4 anchor markers ở góc — không được in lệch
- Mã đề 4 số (vd: 3527), SBD 8 số (vd: 84567843) — chuẩn từ 2025
