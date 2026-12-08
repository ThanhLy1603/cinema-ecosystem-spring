package com.cinema.modules.ai.service;

import com.cinema.common.exception.AppException;
import com.cinema.config.properties.AiProperties;
import com.cinema.modules.ai.tool.AiBookingTools;
import com.cinema.modules.ai.tool.AiCinemaTools;
import com.cinema.modules.ai.tool.AiToolSession;
import com.cinema.modules.booking.service.interfaces.IBookingDetailService;
import com.cinema.modules.booking.service.interfaces.ISeatSuggestionService;
import com.cinema.modules.cinema.service.interfaces.ICinemaPublicService;
import com.cinema.modules.movie.service.interfaces.IMoviePublicService;
import com.cinema.modules.showtime.service.interfaces.IShowtimePublicService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.retry.NonTransientAiException;
import org.springframework.ai.retry.TransientAiException;
import org.springframework.http.HttpStatus;

import java.time.Clock;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AiToolCallingLoopTest {

    private static final List<Message> MESSAGES = List.of(new UserMessage("Tối nay có phim gì?"));

    private final ChatModel chatModel = mock(ChatModel.class);

    @Test
    void anOverloadedModelFallsBackToTheNextConfiguredModel() {
        when(chatModel.call(any(Prompt.class)))
                .thenThrow(new TransientAiException("HTTP 503 - high demand"))
                .thenReturn(reply("Có Lật Mặt 7"));

        String reply = loop(" gemini-flash-lite-latest ", "", "gemini-3.1-flash-lite")
                .run(chatModel, MESSAGES, new AiToolSession(), null);

        assertEquals("Có Lật Mặt 7", reply);
        assertEquals(Arrays.asList(null, "gemini-flash-lite-latest"), calledModels(2));
    }

    @Test
    void rateLimitedModelsAlsoFallBackButOtherClientErrorsDoNot() {
        assertTrue(AiToolCallingLoop.isOverloaded(new NonTransientAiException("HTTP 429 - quota")));
        assertFalse(AiToolCallingLoop.isOverloaded(new NonTransientAiException("HTTP 400 - bad request")));
        when(chatModel.call(any(Prompt.class))).thenThrow(new NonTransientAiException("HTTP 400 - bad request"));

        AppException appException = assertThrows(AppException.class,
                () -> loop("gemini-flash-lite-latest").run(chatModel, MESSAGES, new AiToolSession(), null));

        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, appException.getStatus());
        verify(chatModel, times(1)).call(any(Prompt.class));
    }

    @Test
    void reportsBusyWhenEveryModelIsOverloaded() {
        when(chatModel.call(any(Prompt.class))).thenThrow(new TransientAiException("HTTP 503 - high demand"));

        assertThrows(AppException.class,
                () -> loop("gemini-flash-lite-latest").run(chatModel, MESSAGES, new AiToolSession(), null));

        assertEquals(Arrays.asList(null, "gemini-flash-lite-latest"), calledModels(2));
    }

    @Test
    void laterRoundsOfTheSameQuestionStayOnTheFallbackModel() {
        AssistantMessage toolCallAssistantMessage = AssistantMessage.builder().content("")
                .toolCalls(List.of(new AssistantMessage.ToolCall("call-1", "function", "getMyTickets", "{}")))
                .build();
        when(chatModel.call(any(Prompt.class)))
                .thenThrow(new TransientAiException("HTTP 503 - high demand"))
                .thenReturn(new ChatResponse(List.of(new Generation(toolCallAssistantMessage))))
                .thenReturn(reply("Bạn chưa đăng nhập"));

        String reply = loop("gemini-flash-lite-latest").run(chatModel, MESSAGES, new AiToolSession(), null);

        assertEquals("Bạn chưa đăng nhập", reply);
        assertEquals(Arrays.asList(null, "gemini-flash-lite-latest", "gemini-flash-lite-latest"), calledModels(3));
    }

    private AiToolCallingLoop loop(String... fallbackChatModels) {
        AiProperties aiProperties = new AiProperties("CinemaSphere", "", 1536, 4, 0.35, 10, 6, 80, 50,
                List.of(fallbackChatModels));
        Clock clock = Clock.systemUTC();
        ISeatSuggestionService seatSuggestionService = mock(ISeatSuggestionService.class);
        return new AiToolCallingLoop(
                new AiCinemaTools(mock(IShowtimePublicService.class), mock(ICinemaPublicService.class),
                        mock(IMoviePublicService.class), seatSuggestionService, clock),
                new AiBookingTools(seatSuggestionService, mock(IBookingDetailService.class), clock),
                new ObjectMapper(), aiProperties);
    }

    private List<String> calledModels(int callCount) {
        ArgumentCaptor<Prompt> promptCaptor = ArgumentCaptor.forClass(Prompt.class);
        verify(chatModel, times(callCount)).call(promptCaptor.capture());
        return promptCaptor.getAllValues().stream().map(prompt -> prompt.getOptions().getModel()).toList();
    }

    private static ChatResponse reply(String text) {
        return new ChatResponse(List.of(new Generation(new AssistantMessage(text))));
    }
}
