package com.cinema.modules.ai.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum KnowledgeCategory {
    CINEMA_INFO("Thông tin rạp"),
    TICKET_POLICY("Chính sách vé"),
    FAQ("Câu hỏi thường gặp"),
    MOVIE_SYNOPSIS("Nội dung phim");

    private final String label;
}
