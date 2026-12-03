package com.cinema.modules.community.util;

import com.cinema.common.exception.AppException;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import javax.swing.text.MutableAttributeSet;
import javax.swing.text.html.HTML;
import javax.swing.text.html.HTMLEditorKit;
import javax.swing.text.html.parser.ParserDelegator;
import java.io.IOException;
import java.io.StringReader;
import java.net.URI;
import java.util.HashSet;
import java.util.Set;

@Component
@RequiredArgsConstructor
public class BlogContent {

    private static final JsonNodeFactory NODES = JsonNodeFactory.instance;
    private static final Set<String> BLOCKS = Set.of("paragraph", "heading", "blockquote", "bulletList", "orderedList", "horizontalRule");
    private static final Set<String> INLINE = Set.of("text", "hardBreak");
    private static final Set<String> MARKS = Set.of("bold", "italic", "underline", "strike", "link");
    private static final int MAX_DEPTH = 12;
    private static final int MAX_NODES = 2000;
    private static final int MAX_CONTENT_LENGTH = 150_000;

    private final ObjectMapper objectMapper;

    public ObjectNode normalize(JsonNode content) {
        ObjectNode document = normalizeNode(content, Set.of("doc"), 0, new ContentBudget());
        if (document.toString().length() > MAX_CONTENT_LENGTH) {
            throw invalidContent();
        }
        return document;
    }

    public ObjectNode readStored(String content) {
        if (content.stripLeading().startsWith("{")) {
            try {
                return normalize(objectMapper.readTree(content));
            } catch (JsonProcessingException | AppException ignored) {
                // Posts that predate the editor are shown as plain text.
            }
        }
        ObjectNode document = NODES.objectNode().put("type", "doc");
        ArrayNode paragraphs = document.putArray("content");
        String text = content.stripLeading().startsWith("<") ? htmlToText(content) : content;
        text.lines().filter(line -> !line.isBlank()).forEach(line -> paragraphs.addObject().put("type", "paragraph")
                .putArray("content").addObject().put("type", "text").put("text", line));
        if (paragraphs.isEmpty()) {
            paragraphs.addObject().put("type", "paragraph");
        }
        return document;
    }

    public static boolean hasText(JsonNode content) {
        return content.findValuesAsText("text").stream().anyMatch(text -> !text.isBlank());
    }

    public static boolean isWebUrl(String value) {
        if (value.length() > 2048) {
            return false;
        }
        try {
            URI uri = URI.create(value);
            return ("http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme()))
                    && uri.getHost() != null && uri.getUserInfo() == null;
        } catch (IllegalArgumentException illegalArgumentException) {
            return false;
        }
    }

    private ObjectNode normalizeNode(JsonNode input, Set<String> permittedTypes, int depth, ContentBudget contentBudget) {
        if (input == null || !input.isObject() || depth > MAX_DEPTH || ++contentBudget.nodes > MAX_NODES) {
            throw invalidContent();
        }
        String type = input.path("type").asText();
        if (!permittedTypes.contains(type)) {
            throw invalidContent();
        }
        ObjectNode node = NODES.objectNode().put("type", type);
        switch (type) {
            case "doc", "blockquote" -> addChildren(node, input, BLOCKS, true, depth, contentBudget);
            case "paragraph" -> addChildren(node, input, INLINE, false, depth, contentBudget);
            case "heading" -> {
                JsonNode level = input.path("attrs").path("level");
                if (!level.isIntegralNumber() || !level.canConvertToInt() || (level.intValue() != 2 && level.intValue() != 3)) {
                    throw invalidContent();
                }
                node.putObject("attrs").put("level", level.intValue());
                addChildren(node, input, INLINE, false, depth, contentBudget);
            }
            case "bulletList", "orderedList" -> {
                if ("orderedList".equals(type)) {
                    JsonNode start = input.path("attrs").path("start");
                    if (!start.isMissingNode() && (!start.isIntegralNumber() || !start.canConvertToInt() || start.intValue() < 1)) {
                        throw invalidContent();
                    }
                    node.putObject("attrs").put("start", start.asInt(1));
                }
                addChildren(node, input, Set.of("listItem"), true, depth, contentBudget);
            }
            case "listItem" -> {
                if (!"paragraph".equals(input.path("content").path(0).path("type").asText())) {
                    throw invalidContent();
                }
                addChildren(node, input, BLOCKS, true, depth, contentBudget);
            }
            case "text" -> addText(node, input, contentBudget);
            case "hardBreak", "horizontalRule" -> { }
            default -> throw invalidContent();
        }
        return node;
    }

    private void addChildren(ObjectNode node, JsonNode input, Set<String> permittedTypes, boolean required,
                             int depth, ContentBudget contentBudget) {
        JsonNode children = input.get("content");
        if (children == null || children.isEmpty()) {
            if (required || (children != null && !children.isArray())) {
                throw invalidContent();
            }
            return;
        }
        if (!children.isArray()) {
            throw invalidContent();
        }
        ArrayNode content = node.putArray("content");
        for (JsonNode child : children) {
            content.add(normalizeNode(child, permittedTypes, depth + 1, contentBudget));
        }
    }

    private void addText(ObjectNode node, JsonNode input, ContentBudget contentBudget) {
        String text = input.path("text").textValue();
        if (text == null || text.isEmpty() || text.length() > MAX_CONTENT_LENGTH - contentBudget.textLength) {
            throw invalidContent();
        }
        contentBudget.textLength += text.length();
        node.put("text", text);
        JsonNode marks = input.get("marks");
        if (marks == null) {
            return;
        }
        if (!marks.isArray() || marks.size() > MARKS.size()) {
            throw invalidContent();
        }
        Set<String> seen = new HashSet<>();
        ArrayNode normalizedMarks = node.putArray("marks");
        for (JsonNode mark : marks) {
            String type = mark.path("type").asText();
            if (!MARKS.contains(type) || !seen.add(type)) {
                throw invalidContent();
            }
            ObjectNode normalizedMark = normalizedMarks.addObject().put("type", type);
            if ("link".equals(type)) {
                String href = mark.path("attrs").path("href").asText().strip();
                if (!isWebUrl(href)) {
                    throw invalidContent();
                }
                normalizedMark.putObject("attrs").put("href", href);
            }
        }
    }

    private static String htmlToText(String html) {
        StringBuilder text = new StringBuilder();
        try {
            new ParserDelegator().parse(new StringReader(html), new HTMLEditorKit.ParserCallback() {
                @Override
                public void handleText(char[] data, int position) {
                    text.append(data);
                }

                @Override
                public void handleSimpleTag(HTML.Tag tag, MutableAttributeSet attributes, int position) {
                    if (tag == HTML.Tag.BR) {
                        text.append('\n');
                    }
                }

                @Override
                public void handleEndTag(HTML.Tag tag, int position) {
                    if (tag.isBlock()) {
                        text.append('\n');
                    }
                }
            }, true);
            return text.toString();
        } catch (IOException ioException) {
            return html;
        }
    }

    private static AppException invalidContent() {
        return new AppException("Nội dung bài viết quá dài hoặc có định dạng không được hỗ trợ. Liên kết phải dùng HTTP hoặc HTTPS.",
                HttpStatus.BAD_REQUEST, "BLOG_CONTENT_INVALID");
    }

    private static class ContentBudget {
        private int nodes;
        private int textLength;
    }
}
