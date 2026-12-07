-- Phase 8.1: quản trị cơ sở tri thức cho trợ lý AI (RAG trên pgvector)
-- embedded_at NULL nghĩa là bài chưa có vector hợp lệ (mới tạo, vừa sửa nội dung hoặc tạo vector lỗi);
-- tìm kiếm chỉ dùng bài có embedded_at và embedding_model khớp model hiện tại.

UPDATE ai_knowledge_base SET updated_at = CURRENT_TIMESTAMP WHERE updated_at IS NULL;

ALTER TABLE ai_knowledge_base
    ADD COLUMN is_active BOOLEAN NOT NULL DEFAULT TRUE,
    ADD COLUMN created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    ADD COLUMN embedded_at TIMESTAMPTZ,
    ADD COLUMN embedding_model VARCHAR(100),
    ADD COLUMN version BIGINT NOT NULL DEFAULT 0,
    ALTER COLUMN updated_at SET NOT NULL,
    ADD CONSTRAINT chk_ai_knowledge_category
        CHECK (category IN ('CINEMA_INFO', 'TICKET_POLICY', 'FAQ', 'MOVIE_SYNOPSIS')),
    ADD CONSTRAINT chk_ai_knowledge_title_not_blank CHECK (btrim(title) <> ''),
    ADD CONSTRAINT chk_ai_knowledge_content_not_blank CHECK (btrim(content) <> '');

CREATE UNIQUE INDEX uq_ai_knowledge_category_title ON ai_knowledge_base (category, lower(btrim(title)));
CREATE INDEX idx_ai_knowledge_pending_embedding ON ai_knowledge_base (id) WHERE embedded_at IS NULL;

-- Tri thức mẫu lấy đúng theo quy tắc nghiệp vụ đang chạy trong hệ thống (BookingRules, LoyaltyService,
-- MembershipTierService, TicketCheckInService, PromotionService). Quản trị viên sửa được tại /admin/ai-knowledge.
INSERT INTO ai_knowledge_base (category, title, content) VALUES
('TICKET_POLICY', 'Thời gian giữ ghế khi đặt vé online',
 'Khi chọn ghế trên website, ghế được giữ riêng cho bạn trong 10 phút để hoàn tất đặt vé. Hết thời gian giữ mà chưa thanh toán xong thì ghế tự động được nhả cho khách khác. Mỗi lần đặt chọn tối đa 8 ghế. Ghế đang được người khác giữ hoặc đã bán sẽ không chọn được.'),
('TICKET_POLICY', 'Các bước đặt vé online',
 'Đặt vé gồm các bước: chọn phim, chọn rạp và suất chiếu, chọn ghế trên sơ đồ, chọn thêm bắp nước nếu muốn, áp mã khuyến mãi hoặc dùng điểm thưởng, rồi thanh toán qua VNPay. Cần đăng nhập tài khoản để giữ ghế và thanh toán. Sau khi thanh toán thành công, vé có mã QR xuất hiện trong mục Vé của tôi và được gửi qua email.'),
('TICKET_POLICY', 'Vào rạp bằng mã QR',
 'Mỗi đơn vé có một mã QR. Khi đến rạp, đưa mã QR trong mục Vé của tôi hoặc trong email xác nhận cho nhân viên soát vé. Nhân viên cho vào rạp từ 60 phút trước giờ chiếu đến khi suất chiếu kết thúc. Bắp nước đặt kèm đơn vé được nhận tại quầy bằng cùng mã QR, trong cùng khung giờ đó.'),
('TICKET_POLICY', 'Mã khuyến mãi khi đặt vé',
 'Mỗi đơn vé áp dụng được một mã khuyến mãi. Mã có thể có điều kiện như số vé tối thiểu, ngày chiếu áp dụng, rạp áp dụng, hạng thành viên và số lần dùng tối đa mỗi tài khoản. Nếu đổi ghế hoặc bắp nước, số tiền giảm được tính lại. Nếu đơn bị hủy hoặc hết hạn thanh toán, lượt dùng mã được trả lại. Danh sách ưu đãi đang có xem tại trang Ưu đãi và khuyến mãi.'),
('FAQ', 'Tích điểm thưởng',
 'Thành viên được tích điểm bằng 5% số tiền đã thanh toán cho đơn vé, quy đổi 1 điểm tương ứng 10 đồng. Ví dụ thanh toán 200.000 đồng nhận 1.000 điểm. Điểm được cộng khi đơn thanh toán thành công và bị thu hồi nếu đơn được hoàn tiền.'),
('FAQ', 'Dùng điểm thưởng khi thanh toán',
 'Khi thanh toán online có thể dùng điểm để giảm giá: 100 điểm bằng 1.000 đồng, số điểm dùng là bội số của 100 và tối đa bằng 50% số tiền sau khuyến mãi. Có thể dùng điểm cùng với mã khuyến mãi. Nếu thanh toán lỗi, đơn bị hủy hoặc hết hạn thì điểm đã dùng được trả lại tài khoản.'),
('FAQ', 'Hạng thành viên',
 'Có ba hạng thành viên: Star, Gold và Diamond. Hạng được nâng tự động theo tổng tiền các đơn vé đã thanh toán trong một năm dương lịch: từ 2.000.000 đồng lên Gold, từ 5.000.000 đồng lên Diamond. Tiền bắp nước mua kèm đơn vé được tính, bắp nước mua lẻ tại quầy không được tính. Hạng lấy mức cao hơn giữa năm nay và năm trước.'),
('FAQ', 'Xem lại vé đã mua',
 'Sau khi đăng nhập, mở mục Vé của tôi để xem các vé đã mua, mã QR, thông tin suất chiếu, ghế và bắp nước đi kèm.');
