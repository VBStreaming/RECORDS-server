package com.vbstreaming.records.global.config;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;

class RecordsPropertiesTest {
    @Test
    void zeroOpenAiRequestLimitMeansUnlimited() {
        RecordsProperties properties = new RecordsProperties(
                List.of(), null, null, true, "key", null, null, null, null,
                0, 0, 0, 0, 0, 0, null, null, null, null, 0, null,
                new RecordsProperties.NotificationsProperties(null, null, false, null, null, null));

        assertEquals(0, properties.openaiMaxRequests());
    }
}
