package com.cinema.modules.ai.service;

import com.cinema.common.exception.AppException;
import com.cinema.modules.ai.dto.request.AiChatHistoryMessageRequest;
import com.cinema.modules.ai.dto.response.AiChatMessageResponse;
import com.cinema.modules.ai.dto.response.AiChatReplyResponse;
import com.cinema.modules.ai.dto.response.AiSeatHoldProposalCardResponse;
import com.cinema.modules.ai.dto.response.KnowledgeSourceResponse;
import com.cinema.modules.ai.entity.AiChatMessage;
import com.cinema.modules.ai.entity.AiChatSession;
import com.cinema.modules.ai.enums.AiChatRole;
import com.cinema.modules.ai.enums.KnowledgeCategory;
import com.cinema.modules.ai.repository.AiChatMessageRepository;
import com.cinema.modules.ai.repository.AiChatSessionRepository;
import com.cinema.modules.booking.dto.response.SeatHoldProposalResponse;
import com.cinema.modules.booking.dto.response.SuggestedSeatResponse;
import com.cinema.modules.cinema.enums.ScreenType;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AiChatHistoryServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-07T10:00:00Z");

    @Mock
    private AiChatSessionRepository aiChatSessionRepository;

    @Mock
    private AiChatMessageRepository aiChatMessageRepository;

    private final ObjectMapper objectMapper = JsonMapper.builder().findAndAddModules().build();

    private AiChatHistoryService aiChatHistoryService;

    @BeforeEach
    void setUp() {
        aiChatHistoryService = new AiChatHistoryService(aiChatSessionRepository, aiChatMessageRepository, objectMapper,
                Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void theFirstExchangeCreatesASessionNamedAfterTheQuestionAndPrunesOldOnes() {
        when(aiChatSessionRepository.save(any(AiChatSession.class))).thenAnswer(invocationOnMock -> {
            AiChatSession aiChatSession = invocationOnMock.getArgument(0);
            aiChatSession.setId(31L);
            return aiChatSession;
        });
        AiChatSession staleAiChatSession = session(2L, 5L);
        when(aiChatSessionRepository.findRecentByUserId(eq(5L),
                argThat((Pageable pageable) -> pageable.getPageNumber() == 1)))
                .thenReturn(List.of(staleAiChatSession));

        Long sessionId = aiChatHistoryService.saveExchange(5L, null, "  Tối nay\n có phim   gì? ",
                new AiChatReplyResponse("Có Lật Mặt 7", List.of(), List.of(), null));

        assertEquals(31L, sessionId);
        ArgumentCaptor<AiChatSession> aiChatSessionCaptor = ArgumentCaptor.forClass(AiChatSession.class);
        verify(aiChatSessionRepository, times(2)).save(aiChatSessionCaptor.capture());
        assertEquals("Tối nay có phim gì?", aiChatSessionCaptor.getValue().getTitle());
        assertEquals(5L, aiChatSessionCaptor.getValue().getUserId());
        ArgumentCaptor<AiChatMessage> aiChatMessageCaptor = ArgumentCaptor.forClass(AiChatMessage.class);
        verify(aiChatMessageRepository, times(2)).save(aiChatMessageCaptor.capture());
        assertEquals(List.of(AiChatRole.USER, AiChatRole.ASSISTANT),
                aiChatMessageCaptor.getAllValues().stream().map(AiChatMessage::getRole).toList());
        assertTrue(aiChatMessageCaptor.getAllValues().stream()
                .allMatch(aiChatMessage -> aiChatMessage.getSessionId().equals(31L)));
        verify(aiChatSessionRepository).deleteAll(List.of(staleAiChatSession));
    }

    @Test
    void continuingASessionOfAnotherAccountIsNotFound() {
        when(aiChatSessionRepository.findByIdAndUserId(31L, 6L)).thenReturn(Optional.empty());

        AppException appException = assertThrows(AppException.class, () -> aiChatHistoryService.saveExchange(6L, 31L,
                "Xin chào", new AiChatReplyResponse("Chào bạn", List.of(), List.of(), null)));

        assertEquals(HttpStatus.NOT_FOUND, appException.getStatus());
        assertEquals("AI_CHAT_SESSION_NOT_FOUND", appException.getErrorCode());
        verifyNoInteractions(aiChatMessageRepository);
        assertThrows(AppException.class, () -> aiChatHistoryService.getMessages(6L, 31L));
        assertThrows(AppException.class, () -> aiChatHistoryService.deleteSession(6L, 31L));
        verify(aiChatSessionRepository, never()).delete(any(AiChatSession.class));
    }

    @Test
    void storedCardsAndSourcesComeBackWithTheirTypesInChronologicalOrder() {
        AiChatSession aiChatSession = session(31L, 5L);
        when(aiChatSessionRepository.findByIdAndUserId(31L, 5L)).thenReturn(Optional.of(aiChatSession));
        when(aiChatSessionRepository.save(aiChatSession)).thenReturn(aiChatSession);
        SeatHoldProposalResponse seatHoldProposalResponse = new SeatHoldProposalResponse(41L, 7L, "lat-mat-7",
                "Lật Mặt 7", null, "Star Cineplex Landmark", "Phòng 1", ScreenType.SCREEN_2D,
                Instant.parse("2026-12-07T12:30:00Z"),
                List.of(new SuggestedSeatResponse(148L, "E", 5, "VIP", 1, BigDecimal.valueOf(105000))),
                BigDecimal.valueOf(105000));
        aiChatHistoryService.saveExchange(5L, 31L, "Giữ E5", new AiChatReplyResponse("Bạn bấm xác nhận nhé",
                List.of(new KnowledgeSourceResponse(3L, KnowledgeCategory.TICKET_POLICY, "Chính sách giữ ghế")),
                List.of(new AiSeatHoldProposalCardResponse(seatHoldProposalResponse)), null));
        ArgumentCaptor<AiChatMessage> aiChatMessageCaptor = ArgumentCaptor.forClass(AiChatMessage.class);
        verify(aiChatMessageRepository, times(2)).save(aiChatMessageCaptor.capture());
        AiChatMessage userAiChatMessage = aiChatMessageCaptor.getAllValues().get(0);
        userAiChatMessage.setId(100L);
        AiChatMessage assistantAiChatMessage = aiChatMessageCaptor.getAllValues().get(1);
        assistantAiChatMessage.setId(101L);
        assertTrue(assistantAiChatMessage.getCardsJson().contains("\"type\":\"SEAT_HOLD_PROPOSAL\""));
        when(aiChatMessageRepository.findLatestBySessionId(eq(31L), any(Pageable.class)))
                .thenReturn(List.of(assistantAiChatMessage, userAiChatMessage));

        List<AiChatMessageResponse> aiChatMessageResponses = aiChatHistoryService.getMessages(5L, 31L);
        List<AiChatHistoryMessageRequest> aiChatHistoryMessageRequests =
                aiChatHistoryService.loadRecentHistory(5L, 31L, 8);

        assertEquals(List.of(100L, 101L), aiChatMessageResponses.stream().map(AiChatMessageResponse::id).toList());
        assertEquals(seatHoldProposalResponse, assertInstanceOf(AiSeatHoldProposalCardResponse.class,
                aiChatMessageResponses.get(1).cards().getFirst()).proposal());
        assertEquals("Chính sách giữ ghế", aiChatMessageResponses.get(1).sources().getFirst().title());
        assertEquals(List.of(), aiChatMessageResponses.get(0).cards());
        assertEquals(List.of(AiChatRole.USER, AiChatRole.ASSISTANT), aiChatHistoryMessageRequests.stream()
                .map(AiChatHistoryMessageRequest::role).toList());
        assertEquals(NOW, aiChatSession.getUpdatedAt());
    }

    @Test
    void longQuestionsAreShortenedIntoATitle() {
        String title = AiChatHistoryService.toTitle("a".repeat(300));

        assertEquals(AiChatHistoryService.MAX_TITLE_LENGTH, title.length());
        assertTrue(title.endsWith("..."));
        assertEquals("Cuộc trò chuyện", AiChatHistoryService.toTitle("   "));
    }

    private static AiChatSession session(Long sessionId, Long userId) {
        AiChatSession aiChatSession = new AiChatSession();
        aiChatSession.setId(sessionId);
        aiChatSession.setUserId(userId);
        aiChatSession.setTitle("Tối nay có phim gì?");
        aiChatSession.setCreatedAt(NOW.minusSeconds(600));
        aiChatSession.setUpdatedAt(NOW.minusSeconds(600));
        return aiChatSession;
    }
}
