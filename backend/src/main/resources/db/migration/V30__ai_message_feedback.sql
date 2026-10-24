-- =====================================================================
-- V30: Feedback (thumbs up/down) cho từng câu trả lời AI
--   - Ghi nhận LIKE/DISLIKE của người dùng trên message ASSISTANT để
--     phục vụ đo lường chất lượng; không tính thêm chi phí LLM.
--   - Không ràng buộc FK theo user (ai_messages không lưu user) —
--     quyền sở hữu được kiểm tra qua hội thoại đã xác thực.
--   - Truy cập qua POST /api/ai/messages/{id}/feedback (docs/08 §7).
-- =====================================================================

ALTER TABLE ai_messages ADD COLUMN feedback varchar(10);

COMMENT ON COLUMN ai_messages.feedback IS
    'Feedback của người dùng cho câu trả lời AI: LIKE / DISLIKE (NULL = chưa đánh giá)';