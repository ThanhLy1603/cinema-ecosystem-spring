package com.cinema.modules.ai.util;

public final class PgVectorText {

    private PgVectorText() {
    }

    public static String format(float[] embedding) {
        StringBuilder stringBuilder = new StringBuilder(embedding.length * 12 + 2).append('[');
        for (int i = 0; i < embedding.length; i++) {
            float value = embedding[i];
            if (!Float.isFinite(value)) {
                throw new IllegalArgumentException("Vector chứa giá trị không hợp lệ ở vị trí " + i);
            }
            if (i > 0) {
                stringBuilder.append(',');
            }
            stringBuilder.append(value);
        }
        return stringBuilder.append(']').toString();
    }
}
