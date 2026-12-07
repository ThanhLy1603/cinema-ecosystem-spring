package com.cinema.modules.ai.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class PgVectorTextTest {

    @Test
    void formatsAsPgvectorLiteral() {
        assertEquals("[0.5,-1.25,0.0]", PgVectorText.format(new float[]{0.5f, -1.25f, 0f}));
    }

    @Test
    void rejectsNonFiniteValues() {
        assertThrows(IllegalArgumentException.class, () -> PgVectorText.format(new float[]{1f, Float.NaN}));
    }
}
