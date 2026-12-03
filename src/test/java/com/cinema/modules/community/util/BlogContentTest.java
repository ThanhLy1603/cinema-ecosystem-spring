package com.cinema.modules.community.util;

import com.cinema.common.exception.AppException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BlogContentTest {

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final BlogContent blogContent = new BlogContent(objectMapper);

    @Test
    void retainsSupportedFormattingAndDropsUnrecognizedAttributes() throws Exception {
        JsonNode content = objectMapper.readTree("""
                {"type":"doc","content":[{"type":"heading","attrs":{"level":2,"custom":"value"},"content":[
                  {"type":"text","text":"Điện ảnh","marks":[{"type":"bold"},
                  {"type":"link","attrs":{"href":"https://example.test/blog","class":"custom","target":"custom"}}]}]}]}
                """);

        JsonNode normalizedContent = blogContent.normalize(content);
        assertEquals(2, normalizedContent.at("/content/0/attrs/level").asInt());
        assertEquals("Điện ảnh", normalizedContent.at("/content/0/content/0/text").asText());
        assertEquals("bold", normalizedContent.at("/content/0/content/0/marks/0/type").asText());
        assertEquals("https://example.test/blog", normalizedContent.at("/content/0/content/0/marks/1/attrs/href").asText());
        assertFalse(normalizedContent.toString().contains("custom"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"data:text/plain,cinema", "file:///tmp/article", "//example.test/blog"})
    void rejectsLinksOutsideHttpAndHttps(String href) {
        ObjectNode document = objectMapper.createObjectNode().put("type", "doc");
        document.putArray("content").addObject()
                .put("type", "paragraph").putArray("content").addObject().put("type", "text").put("text", "Bài viết")
                .putArray("marks").addObject().put("type", "link").putObject("attrs").put("href", href);
        assertFalse(BlogContent.isWebUrl(href));
        assertEquals("BLOG_CONTENT_INVALID", assertThrows(AppException.class,
                () -> blogContent.normalize(document)).getErrorCode());
    }

    @Test
    void legacyHtmlBecomesTextAndEmptyDraftRemainsEmpty() {
        JsonNode content = blogContent.readStored("<p>Một bài viết <strong>cũ</strong></p><p>Dòng thứ hai</p>");
        assertTrue(BlogContent.hasText(content));
        assertEquals("Một bài viết cũ", content.at("/content/0/content/0/text").asText());
        assertEquals("Dòng thứ hai", content.at("/content/1/content/0/text").asText());
        assertFalse(BlogContent.hasText(blogContent.readStored("")));
    }

}
