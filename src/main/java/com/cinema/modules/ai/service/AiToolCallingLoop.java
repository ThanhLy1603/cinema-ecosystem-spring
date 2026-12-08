package com.cinema.modules.ai.service;

import com.cinema.common.exception.AppException;
import com.cinema.config.properties.AiProperties;
import com.cinema.modules.ai.tool.AiBookingTools;
import com.cinema.modules.ai.tool.AiCinemaTools;
import com.cinema.modules.ai.tool.AiToolSession;
import com.cinema.modules.ai.tool.AiToolSupport;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.retry.NonTransientAiException;
import org.springframework.ai.retry.TransientAiException;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Slf4j
@Component
@RequiredArgsConstructor
public class AiToolCallingLoop {

    public static final String TOOL_RESULT_MARKER = "[KẾT QUẢ CÔNG CỤ]";
    static final int MAX_TOOL_ROUNDS = 3;
    static final int MAX_TOOL_CALLS_PER_ROUND = 4;
    static final String TOOL_RESULT_CLOSING =
            "Dựa vào kết quả trên để trả lời khách. Chỉ gọi thêm công cụ khi thật sự cần thông tin khác.";

    private final AiCinemaTools aiCinemaTools;
    private final AiBookingTools aiBookingTools;
    private final ObjectMapper objectMapper;
    private final AiProperties aiProperties;

    public String run(ChatModel chatModel, List<Message> messages, AiToolSession aiToolSession, Long userId) {
        ToolCallback[] toolCallbacks = ToolCallbacks.from(aiCinemaTools, aiBookingTools);
        Map<String, ToolCallback> toolCallbacksByName = Arrays.stream(toolCallbacks)
                .collect(Collectors.toMap(toolCallback -> toolCallback.getToolDefinition().name(), Function.identity()));
        List<String> candidateModels = candidateModels();
        ToolContext toolContext = AiToolSupport.toolContext(aiToolSession, userId);
        List<Message> conversationMessages = new ArrayList<>(messages);
        int modelIndex = 0;
        for (int round = 0; round <= MAX_TOOL_ROUNDS; round++) {
            boolean toolsAllowed = round < MAX_TOOL_ROUNDS;
            AiModelReply aiModelReply = callModel(chatModel, conversationMessages,
                    toolsAllowed ? toolCallbacks : null, candidateModels, modelIndex);
            modelIndex = aiModelReply.modelIndex();
            AssistantMessage assistantMessage = aiModelReply.assistantMessage();
            if (assistantMessage == null || !assistantMessage.hasToolCalls() || !toolsAllowed) {
                return assistantMessage == null ? null : assistantMessage.getText();
            }
            conversationMessages.add(new UserMessage(
                    executeToolCalls(assistantMessage.getToolCalls(), toolCallbacksByName, toolContext, aiToolSession)));
        }
        return null;
    }

    private List<String> candidateModels() {
        List<String> candidateModels = new ArrayList<>();
        candidateModels.add(null);
        candidateModels.addAll(aiProperties.fallbackChatModelNames());
        return candidateModels;
    }

    private String executeToolCalls(
            List<AssistantMessage.ToolCall> toolCalls,
            Map<String, ToolCallback> toolCallbacksByName,
            ToolContext toolContext,
            AiToolSession aiToolSession) {
        StringBuilder stringBuilder = new StringBuilder();
        for (AssistantMessage.ToolCall toolCall : toolCalls.stream().limit(MAX_TOOL_CALLS_PER_ROUND).toList()) {
            String arguments = toolCall.arguments() == null || toolCall.arguments().isBlank() ? "{}" : toolCall.arguments();
            stringBuilder.append(TOOL_RESULT_MARKER).append(' ').append(toolCall.name()).append(' ').append(arguments)
                    .append('\n')
                    .append(executeToolCall(toolCall.name(), arguments, toolCallbacksByName, toolContext, aiToolSession))
                    .append("\n\n");
        }
        return stringBuilder.append(TOOL_RESULT_CLOSING).toString();
    }

    private String executeToolCall(
            String toolName,
            String arguments,
            Map<String, ToolCallback> toolCallbacksByName,
            ToolContext toolContext,
            AiToolSession aiToolSession) {
        ToolCallback toolCallback = toolCallbacksByName.get(toolName);
        if (toolCallback == null) {
            return "Không có công cụ tên " + toolName + ".";
        }
        if (!aiToolSession.markExecuted(toolName + arguments)) {
            return "Công cụ này đã được gọi với cùng tham số, hãy dùng kết quả phía trên.";
        }
        try {
            return unwrapJsonText(toolCallback.call(arguments, toolContext));
        } catch (RuntimeException runtimeException) {
            log.warn("Công cụ {} của trợ lý AI gặp lỗi", toolName, runtimeException);
            return "Công cụ " + toolName + " đang gặp lỗi, chưa có dữ liệu. Hãy báo khách thử lại sau.";
        }
    }

    private String unwrapJsonText(String toolResult) {
        if (toolResult == null || !toolResult.startsWith("\"")) {
            return toolResult;
        }
        try {
            return objectMapper.readValue(toolResult, String.class);
        } catch (JsonProcessingException jsonProcessingException) {
            return toolResult;
        }
    }

    private static AiModelReply callModel(
            ChatModel chatModel,
            List<Message> conversationMessages,
            ToolCallback[] toolCallbacks,
            List<String> candidateModels,
            int firstModelIndex) {
        for (int modelIndex = firstModelIndex; modelIndex < candidateModels.size(); modelIndex++) {
            String model = candidateModels.get(modelIndex);
            ToolCallingChatOptions.Builder optionsBuilder = ToolCallingChatOptions.builder()
                    .internalToolExecutionEnabled(false)
                    .model(model);
            if (toolCallbacks != null) {
                optionsBuilder.toolCallbacks(toolCallbacks);
            }
            try {
                ChatResponse chatResponse = chatModel.call(new Prompt(conversationMessages, optionsBuilder.build()));
                Generation generation = chatResponse == null ? null : chatResponse.getResult();
                return new AiModelReply(generation == null ? null : generation.getOutput(), modelIndex);
            } catch (RuntimeException runtimeException) {
                boolean hasNextModel = modelIndex + 1 < candidateModels.size();
                if (hasNextModel && isOverloaded(runtimeException)) {
                    log.warn("Model chat {} của trợ lý AI đang quá tải, chuyển sang model dự phòng {}: {}",
                            model == null ? "mặc định" : model, candidateModels.get(modelIndex + 1),
                            runtimeException.getMessage());
                    continue;
                }
                log.warn("Gọi model chat của trợ lý AI thất bại", runtimeException);
                throw new AppException("Trợ lý đang bận, vui lòng thử lại sau ít phút",
                        HttpStatus.SERVICE_UNAVAILABLE, AiChatService.AI_UNAVAILABLE);
            }
        }
        throw new AppException("Trợ lý đang bận, vui lòng thử lại sau ít phút", HttpStatus.SERVICE_UNAVAILABLE,
                AiChatService.AI_UNAVAILABLE);
    }

    static boolean isOverloaded(RuntimeException runtimeException) {
        if (runtimeException instanceof TransientAiException) {
            return true;
        }
        String message = runtimeException.getMessage();
        return runtimeException instanceof NonTransientAiException && message != null && message.startsWith("HTTP 429");
    }

    private record AiModelReply(AssistantMessage assistantMessage, int modelIndex) {
    }
}
