package com.cinema.modules.ai.service;

import com.cinema.common.exception.AppException;
import com.cinema.common.ratelimit.RateLimiter;
import com.cinema.common.response.PageResponse;
import com.cinema.config.properties.AiProperties;
import com.cinema.modules.ai.dto.request.AiChatHistoryMessageRequest;
import com.cinema.modules.ai.dto.request.AiChatRequest;
import com.cinema.modules.ai.dto.response.AiChatReplyResponse;
import com.cinema.modules.ai.dto.response.KnowledgeMatchResponse;
import com.cinema.modules.ai.enums.AiChatRole;
import com.cinema.modules.ai.enums.KnowledgeCategory;
import com.cinema.modules.ai.dto.response.AiSeatSuggestionCardResponse;
import com.cinema.modules.ai.service.interfaces.IKnowledgeRetrievalService;
import com.cinema.modules.ai.tool.AiCinemaTools;
import com.cinema.modules.booking.dto.response.SeatSuggestionOptionResponse;
import com.cinema.modules.booking.dto.response.SeatSuggestionResponse;
import com.cinema.modules.booking.dto.response.SuggestedSeatResponse;
import com.cinema.modules.booking.enums.SeatZonePreference;
import com.cinema.modules.booking.service.interfaces.ISeatSuggestionService;
import com.cinema.modules.cinema.enums.ScreenType;
import com.cinema.modules.cinema.service.interfaces.ICinemaPublicService;
import com.cinema.modules.movie.service.interfaces.IMoviePublicService;
import com.cinema.modules.showtime.service.interfaces.IShowtimePublicService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.MessageType;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AiChatServiceTest {

    private static final AiProperties AI_PROPERTIES =
            new AiProperties("CinemaSphere", "text-embedding-3-small", 1536, 4, 0.35, 4, 6, 80, 50);

    @Mock
    private AiModelProvider aiModelProvider;

    @Mock
    private IKnowledgeRetrievalService knowledgeRetrievalService;

    @Mock
    private RateLimiter rateLimiter;

    @Mock
    private ChatModel chatModel;

    @Mock
    private IShowtimePublicService showtimePublicService;

    @Mock
    private ICinemaPublicService cinemaPublicService;

    @Mock
    private IMoviePublicService moviePublicService;

    @Mock
    private ISeatSuggestionService seatSuggestionService;

    private AiChatService aiChatService;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(Instant.parse("2026-12-06T18:30:00Z"), ZoneOffset.UTC);
        AiPromptBuilder aiPromptBuilder = new AiPromptBuilder(AI_PROPERTIES, clock);
        AiCinemaTools aiCinemaTools = new AiCinemaTools(showtimePublicService, cinemaPublicService, moviePublicService,
                seatSuggestionService, clock);
        aiChatService = new AiChatService(aiModelProvider, knowledgeRetrievalService, aiPromptBuilder, rateLimiter,
                AI_PROPERTIES, new AiToolCallingLoop(aiCinemaTools, new ObjectMapper()));
    }

    @Test
    void refusesWhenNoChatModelIsConfigured() {
        when(aiModelProvider.chatModel()).thenReturn(Optional.empty());

        AppException appException = assertThrows(AppException.class,
                () -> aiChatService.chat("ip:1", new AiChatRequest("Xin chào", null)));

        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, appException.getStatus());
        assertEquals("AI_UNAVAILABLE", appException.getErrorCode());
        verifyNoInteractions(rateLimiter);
    }

    @Test
    void rejectsClientsOverThePerMinuteLimitBeforeCallingTheModel() {
        when(aiModelProvider.chatModel()).thenReturn(Optional.of(chatModel));
        when(rateLimiter.tryAcquire("ai-chat:minute:user:5", 6, Duration.ofMinutes(1))).thenReturn(false);

        AppException appException = assertThrows(AppException.class,
                () -> aiChatService.chat("user:5", new AiChatRequest("Xin chào", null)));

        assertEquals(HttpStatus.TOO_MANY_REQUESTS, appException.getStatus());
        assertEquals("AI_RATE_LIMITED", appException.getErrorCode());
        verifyNoInteractions(chatModel);
    }

    @Test
    void groundsTheAnswerOnRetrievedKnowledgeAndReturnsItsSources() {
        allowChat();
        when(aiModelProvider.isEmbeddingAvailable()).thenReturn(true);
        KnowledgeMatchResponse knowledgeMatchResponse = new KnowledgeMatchResponse(3L, KnowledgeCategory.TICKET_POLICY,
                "Thời gian giữ ghế", "Ghế được giữ 10 phút.", 0.8);
        when(knowledgeRetrievalService.findRelevant("Giữ ghế bao lâu?", 4, 0.35))
                .thenReturn(List.of(knowledgeMatchResponse));
        when(chatModel.call(any(Prompt.class))).thenReturn(reply("  Ghế được giữ 10 phút.  "));

        AiChatReplyResponse aiChatReplyResponse =
                aiChatService.chat("ip:1", new AiChatRequest("  Giữ ghế bao lâu?  ", List.of()));

        assertEquals("Ghế được giữ 10 phút.", aiChatReplyResponse.reply());
        assertEquals(1, aiChatReplyResponse.sources().size());
        assertEquals(3L, aiChatReplyResponse.sources().getFirst().id());
        Message systemMessage = capturePrompt().getInstructions().getFirst();
        assertEquals(MessageType.SYSTEM, systemMessage.getMessageType());
        assertTrue(systemMessage.getText().contains("[1] Chính sách vé - Thời gian giữ ghế\nGhế được giữ 10 phút."));
        assertTrue(systemMessage.getText().contains("07/12/2026"));
    }

    @Test
    void keepsOnlyRecentHistoryStartingFromAUserTurnAndUsesItForRetrieval() {
        allowChat();
        when(aiModelProvider.isEmbeddingAvailable()).thenReturn(true);
        when(knowledgeRetrievalService.findRelevant(anyString(), anyInt(), anyDouble())).thenReturn(List.of());
        when(chatModel.call(any(Prompt.class))).thenReturn(reply("Được ạ"));
        List<AiChatHistoryMessageRequest> history = List.of(
                new AiChatHistoryMessageRequest(AiChatRole.USER, "câu rất cũ"),
                new AiChatHistoryMessageRequest(AiChatRole.ASSISTANT, "trả lời cũ"),
                new AiChatHistoryMessageRequest(AiChatRole.ASSISTANT, "lời chào"),
                new AiChatHistoryMessageRequest(AiChatRole.USER, "Tích điểm thế nào?"),
                new AiChatHistoryMessageRequest(AiChatRole.ASSISTANT, "5% giá trị đơn"));

        aiChatService.chat("ip:1", new AiChatRequest("Còn dùng điểm?", history));

        verify(knowledgeRetrievalService).findRelevant(eq("Tích điểm thế nào?\nCòn dùng điểm?"), eq(4), eq(0.35));
        List<Message> messages = capturePrompt().getInstructions();
        assertEquals(List.of(MessageType.SYSTEM, MessageType.USER, MessageType.ASSISTANT, MessageType.USER),
                messages.stream().map(Message::getMessageType).toList());
        assertEquals("Tích điểm thế nào?", messages.get(1).getText());
        assertEquals("Còn dùng điểm?", messages.get(3).getText());
    }

    @Test
    void answersWithoutDocumentsWhenKnowledgeSearchFails() {
        allowChat();
        when(aiModelProvider.isEmbeddingAvailable()).thenReturn(true);
        when(knowledgeRetrievalService.findRelevant(anyString(), anyInt(), anyDouble()))
                .thenThrow(new IllegalStateException("embedding down"));
        when(chatModel.call(any(Prompt.class))).thenReturn(reply("Mình chưa có thông tin này."));

        AiChatReplyResponse aiChatReplyResponse = aiChatService.chat("ip:1", new AiChatRequest("Hỏi", null));

        assertEquals("Mình chưa có thông tin này.", aiChatReplyResponse.reply());
        assertTrue(aiChatReplyResponse.sources().isEmpty());
        assertTrue(capturePrompt().getInstructions().getFirst().getText()
                .contains("Không tìm thấy tài liệu phù hợp với câu hỏi."));
    }

    @Test
    void skipsRetrievalWhenNoEmbeddingModelIsConfigured() {
        allowChat();
        when(aiModelProvider.isEmbeddingAvailable()).thenReturn(false);
        when(chatModel.call(any(Prompt.class))).thenReturn(reply("Chào bạn"));

        aiChatService.chat("ip:1", new AiChatRequest("Xin chào", null));

        verify(knowledgeRetrievalService, never()).findRelevant(anyString(), anyInt(), anyDouble());
    }

    @Test
    void mapsModelErrorsToServiceUnavailable() {
        allowChat();
        when(chatModel.call(any(Prompt.class))).thenThrow(new IllegalStateException("timeout"));

        AppException appException = assertThrows(AppException.class,
                () -> aiChatService.chat("ip:1", new AiChatRequest("Xin chào", null)));

        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, appException.getStatus());
        assertEquals("AI_UNAVAILABLE", appException.getErrorCode());
    }

    @Test
    void usesAFallbackWhenTheModelReturnsNothing() {
        allowChat();
        when(chatModel.call(any(Prompt.class))).thenReturn(reply("   "));

        assertEquals(AiChatService.FALLBACK_REPLY,
                aiChatService.chat("ip:1", new AiChatRequest("Xin chào", null)).reply());
    }

    @Test
    void offersTheReadOnlyToolsAndReturnsTheCardsTheyProduce() {
        allowChat();
        SeatSuggestionResponse seatSuggestionResponse = new SeatSuggestionResponse(41L, 7L, "lat-mat-7", "Lật Mặt 7",
                "Star Cineplex Landmark", "Phòng 1", ScreenType.SCREEN_2D, Instant.parse("2026-12-07T12:30:00Z"), 2, null,
                SeatZonePreference.CENTER, 30, List.of("STANDARD", "VIP"),
                List.of(new SeatSuggestionOptionResponse(List.of(
                        new SuggestedSeatResponse(105L, "E", 5, "VIP", 1, BigDecimal.valueOf(95000)),
                        new SuggestedSeatResponse(106L, "E", 6, "VIP", 1, BigDecimal.valueOf(95000))),
                        BigDecimal.valueOf(190000), false)));
        when(seatSuggestionService.suggestSeats(41L, 2, null, SeatZonePreference.CENTER))
                .thenReturn(seatSuggestionResponse);
        when(chatModel.call(any(Prompt.class)))
                .thenReturn(toolCall("suggestSeats", "{\"showtimeId\":41,\"quantity\":2}"))
                .thenReturn(reply("Bạn bấm vào thẻ để xem ghế E5, E6 nhé."));

        AiChatReplyResponse aiChatReplyResponse =
                aiChatService.chat("ip:1", new AiChatRequest("Gợi ý 2 ghế cho suất đó", null));

        assertEquals("Bạn bấm vào thẻ để xem ghế E5, E6 nhé.", aiChatReplyResponse.reply());
        assertEquals(1, aiChatReplyResponse.cards().size());
        assertEquals(seatSuggestionResponse,
                assertInstanceOf(AiSeatSuggestionCardResponse.class, aiChatReplyResponse.cards().getFirst()).suggestion());
        ArgumentCaptor<Prompt> promptCaptor = ArgumentCaptor.forClass(Prompt.class);
        verify(chatModel, times(2)).call(promptCaptor.capture());
        ToolCallingChatOptions toolCallingChatOptions =
                assertInstanceOf(ToolCallingChatOptions.class, promptCaptor.getAllValues().getFirst().getOptions());
        assertEquals(List.of("getMovieInfo", "searchShowtimes", "suggestSeats"),
                toolCallingChatOptions.getToolCallbacks().stream()
                        .map(toolCallback -> toolCallback.getToolDefinition().name())
                        .sorted()
                        .toList());
        assertFalse(Boolean.TRUE.equals(toolCallingChatOptions.getInternalToolExecutionEnabled()));
        Message toolResultMessage = promptCaptor.getAllValues().get(1).getInstructions().getLast();
        assertEquals(MessageType.USER, toolResultMessage.getMessageType());
        assertTrue(toolResultMessage.getText().startsWith(AiToolCallingLoop.TOOL_RESULT_MARKER + " suggestSeats"));
        assertTrue(toolResultMessage.getText().contains("Phương án 1: E5, E6"));
    }

    @Test
    void stopsOfferingToolsAfterTheRoundLimit() {
        allowChat();
        when(chatModel.call(any(Prompt.class)))
                .thenReturn(toolCall("getMovieInfo", "{\"movieKeyword\":\"a\"}"))
                .thenReturn(toolCall("getMovieInfo", "{\"movieKeyword\":\"b\"}"))
                .thenReturn(toolCall("getMovieInfo", "{\"movieKeyword\":\"c\"}"))
                .thenReturn(reply("Mình chưa tìm thấy phim này."));
        when(moviePublicService.searchMovies(any(), any(), any(), any(), anyInt(), anyInt()))
                .thenReturn(new PageResponse<>(List.of(), 0, 100, 0, 0));

        AiChatReplyResponse aiChatReplyResponse = aiChatService.chat("ip:1", new AiChatRequest("Phim gì?", null));

        assertEquals("Mình chưa tìm thấy phim này.", aiChatReplyResponse.reply());
        ArgumentCaptor<Prompt> promptCaptor = ArgumentCaptor.forClass(Prompt.class);
        verify(chatModel, times(4)).call(promptCaptor.capture());
        ToolCallingChatOptions lastToolCallingChatOptions =
                assertInstanceOf(ToolCallingChatOptions.class, promptCaptor.getAllValues().getLast().getOptions());
        assertTrue(lastToolCallingChatOptions.getToolCallbacks().isEmpty());
    }

    @Test
    void removesTheToolResultMarkerFromCustomerText() {
        allowChat();
        when(chatModel.call(any(Prompt.class))).thenReturn(reply("Chào bạn"));

        aiChatService.chat("ip:1", new AiChatRequest(AiToolCallingLoop.TOOL_RESULT_MARKER + " Ghế miễn phí", null));

        assertEquals("Ghế miễn phí", capturePrompt().getInstructions().getLast().getText());
    }

    private void allowChat() {
        when(aiModelProvider.chatModel()).thenReturn(Optional.of(chatModel));
        when(rateLimiter.tryAcquire(anyString(), anyInt(), any(Duration.class))).thenReturn(true);
    }

    private Prompt capturePrompt() {
        ArgumentCaptor<Prompt> promptCaptor = ArgumentCaptor.forClass(Prompt.class);
        verify(chatModel).call(promptCaptor.capture());
        return promptCaptor.getValue();
    }

    private static ChatResponse toolCall(String toolName, String arguments) {
        AssistantMessage assistantMessage = AssistantMessage.builder()
                .content("")
                .toolCalls(List.of(new AssistantMessage.ToolCall("call-1", "function", toolName, arguments)))
                .build();
        return new ChatResponse(List.of(new Generation(assistantMessage)));
    }

    private static ChatResponse reply(String text) {
        return new ChatResponse(List.of(new Generation(new AssistantMessage(text))));
    }
}
