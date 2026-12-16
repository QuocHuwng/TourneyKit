# TourneyKit — Thiết kế Cơ sở dữ liệu (ERD 14 bảng · MySQL 8.0)

> Lưu ý kỹ thuật MySQL 8.0: Tên bảng `groups` là từ khóa dự trữ (`RESERVED KEYWORD`) từ MySQL 8.0.2, nên trong schema vật lý đặt tên là **`tournament_groups`** để tránh lỗi cú pháp SQL/Hibernate.

## Sơ đồ quan hệ thực thể (ERD)

```mermaid
erDiagram
    users ||--o{ tournaments : "created_by"
    users ||--o{ tournament_roles : "has_role"
    tournaments ||--o{ tournament_roles : "scopes_rbac"
    tournaments ||--o{ venues : "has_courts"
    tournaments ||--o{ stages : "has_stages"
    tournaments ||--|| ranking_rules : "has_rules"
    tournaments ||--o{ draw_history : "logs_draws"
    tournaments ||--o{ audit_logs : "tracks_actions"
    tournaments ||--o{ ai_usage : "tracks_quota"

    stages ||--o{ tournament_groups : "contains"
    tournaments ||--o{ teams : "registers"
    tournament_groups ||--o{ teams : "assigned_to"
    teams ||--o{ team_members : "roster"

    stages ||--o{ matches : "generates"
    tournament_groups ||--o{ matches : "group_matches"
    venues ||--o{ matches : "hosts"
    matches ||--o| results : "records"
```

## Từ điển 14 bảng

| # | Tên bảng | Module phụ trách | Vai trò chính |
|---|----------|------------------|---------------|
| 1 | `users` | `auth` | Tài khoản người dùng, mật khẩu BCrypt |
| 2 | `tournaments` | `tournament` | Thông tin giải, môn, địa điểm, `visibility` (`PUBLIC`/`INTERNAL`), ràng buộc lịch, `is_locked` |
| 3 | `tournament_roles` | `auth` / `security` | Phân quyền RBAC theo từng giải (`ORGANIZER`, `CAPTAIN`, `SPECTATOR`) |
| 4 | `venues` | `schedule` / `tournament` | Danh sách sân thi đấu thuộc giải |
| 5 | `stages` | `match` | Giai đoạn thi đấu (`GROUP`, `KNOCKOUT`, `LEAGUE`) |
| 6 | `tournament_groups` | `draw` | Bảng đấu (Bảng A, Bảng B...) |
| 7 | `teams` | `team` / `registration` | Đội đăng ký, trạng thái duyệt (`PENDING`/`APPROVED`/`REJECTED`), hạt giống (`seed_number`) |
| 8 | `team_members` | `player` | Danh sách vận động viên / cầu thủ từng đội |
| 9 | `matches` | `match` / `schedule` | Trận đấu, sân, giờ, nhánh kế tiếp (`next_match_id`), xử lý `is_bye` |
| 10 | `results` | `match` | Tỉ số chung cuộc, penalty, đội thắng, ghi chú bỏ cuộc |
| 11 | `ranking_rules` | `standing` | Điểm Thắng/Hòa/Thua và thứ tự tiêu chí phụ (`tie_breaker_order_json`) |
| 12 | `draw_history` | `draw` | Lưu `random_seed` + snapshot đầu vào/ra để tái lập kết quả bốc thăm |
| 13 | `audit_logs` | `infrastructure/audit` | Nhật ký thao tác quan trọng (khóa giải, sửa tỉ số, duyệt đội, phá hòa) |
| 14 | `ai_usage` | `ai` | Theo dõi lượt gọi, token và chống spam theo người dùng & giải |
