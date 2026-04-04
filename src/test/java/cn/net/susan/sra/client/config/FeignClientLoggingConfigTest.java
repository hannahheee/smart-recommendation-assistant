package cn.net.susan.sra.client.config;

import java.lang.reflect.Method;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
/**
 * 配置类：FeignClientLoggingConfigTest
 */

class FeignClientLoggingConfigTest {

    @Test
    void maskSensitiveJson_shouldMaskPasswordAndToken() throws Exception {
        FeignClientLoggingConfig.InfoFeignLogger logger = new FeignClientLoggingConfig.InfoFeignLogger();
        Method m = FeignClientLoggingConfig.InfoFeignLogger.class.getDeclaredMethod("maskSensitiveJson", String.class);
        m.setAccessible(true);

        String in = "{\"password\":\"123\",\"token\":\"abc\",\"name\":\"n\"}";
        String out = (String) m.invoke(logger, in);

        assertEquals("{\"password\":\"***\",\"token\":\"***\",\"name\":\"n\"}", out);
    }
}

