package cn.net.susan.sra.web.filter;

import java.lang.reflect.Method;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
/**
 * Web 过滤器：ApiRequestResponseLogFilterTest
 */

class ApiRequestResponseLogFilterTest {

    @Test
    void resolveCharset_shouldPreferUtf8ForJson_whenEncodingIsIso88591() throws Exception {
        ApiRequestResponseLogFilter filter = new ApiRequestResponseLogFilter();
        Method m = ApiRequestResponseLogFilter.class.getDeclaredMethod("resolveCharset", String.class, String.class);
        m.setAccessible(true);

        Charset cs = (Charset) m.invoke(filter, "application/json", "ISO-8859-1");
        assertEquals(StandardCharsets.UTF_8, cs);

        String expected = "加入购物车失败：403，当前登录状态过期";
        byte[] bytes = expected.getBytes(StandardCharsets.UTF_8);
        assertEquals(expected, new String(bytes, cs));
    }
}

