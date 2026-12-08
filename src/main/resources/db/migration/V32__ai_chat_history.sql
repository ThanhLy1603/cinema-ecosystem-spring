-- Phase 8.3: lưu lịch sử trò chuyện với trợ lý AI cho tài khoản đã đăng nhập.
-- Khách vãng lai không được lưu, lịch sử chỉ nằm trong trình duyệt.
-- sources và cards là bản chụp JSON đúng như lúc trả lời (KnowledgeSourceResponse, AiChatCardResponse);
-- thẻ đề xuất giữ ghế không giữ ghế thật, mọi thao tác giữ ghế đi qua API đặt vé như thường.

CREATE TABLE ai_chat_sessions (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    title VARCHAR(120) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_ai_chat_session_title_not_blank CHECK (btrim(title) <> '')
);

CREATE INDEX idx_ai_chat_sessions_user_updated ON ai_chat_sessions (user_id, updated_at DESC, id DESC);

CREATE TABLE ai_chat_messages (
    id BIGSERIAL PRIMARY KEY,
    session_id BIGINT NOT NULL REFERENCES ai_chat_sessions(id) ON DELETE CASCADE,
    role VARCHAR(20) NOT NULL,
    content TEXT NOT NULL,
    sources JSONB NOT NULL DEFAULT '[]'::jsonb,
    cards JSONB NOT NULL DEFAULT '[]'::jsonb,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_ai_chat_message_role CHECK (role IN ('USER', 'ASSISTANT')),
    CONSTRAINT chk_ai_chat_message_sources_array CHECK (jsonb_typeof(sources) = 'array'),
    CONSTRAINT chk_ai_chat_message_cards_array CHECK (jsonb_typeof(cards) = 'array')
);

CREATE INDEX idx_ai_chat_messages_session ON ai_chat_messages (session_id, id);
