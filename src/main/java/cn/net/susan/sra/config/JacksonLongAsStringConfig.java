package cn.net.susan.sra.config;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.exc.InvalidFormatException;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;

import java.io.IOException;

import org.springframework.boot.autoconfigure.jackson.Jackson2ObjectMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.converter.json.Jackson2ObjectMapperBuilder;

/**
 * Jackson 配置
 * 统一将 Long / long 类型序列化为字符串，避免前端 JavaScript Number 精度丢失
 * 同时兼容反序列化时由字符串或数字输入转换为 Long
 */
@Configuration
public class JacksonLongAsStringConfig {

    /**
     * 全局 ObjectMapper 定制
     *
     * @return Jackson2ObjectMapperBuilderCustomizer
     */
    @Bean
    public Jackson2ObjectMapperBuilderCustomizer jacksonLongAsStringCustomizer() {
        return (Jackson2ObjectMapperBuilder builder) -> {
            builder.serializerByType(Long.class, ToStringSerializer.instance);
            builder.serializerByType(Long.TYPE, ToStringSerializer.instance);
            builder.deserializerByType(Long.class, new LenientLongDeserializer(false));
            builder.deserializerByType(Long.TYPE, new LenientLongDeserializer(true));
        };
    }

    private static final class LenientLongDeserializer extends JsonDeserializer<Long> {

        private final boolean primitive;

        private LenientLongDeserializer(boolean primitive) {
            this.primitive = primitive;
        }

        /**
         * 执行 deserialize
         *
         * @param p    参数
         * @param ctxt 参数
         * @return 返回值
         */
        @Override
        public Long deserialize(JsonParser p, DeserializationContext ctxt) throws IOException {
            JsonToken token = p.currentToken();
            if (token == JsonToken.VALUE_NUMBER_INT) {
                return p.getLongValue();
            }
            if (token == JsonToken.VALUE_STRING) {
                String raw = p.getText();
                if (raw == null) {
                    return primitive ? 0L : null;
                }
                String s = raw.trim();
                if (s.isEmpty()) {
                    return primitive ? 0L : null;
                }
                try {
                    return Long.parseLong(s);
                } catch (NumberFormatException e) {
                    throw InvalidFormatException.from(p, "Invalid long value: " + s, s, Long.class);
                }
            }
            if (token == JsonToken.VALUE_NULL) {
                return primitive ? 0L : null;
            }
            String value = p.getValueAsString();
            if (value == null) {
                return primitive ? 0L : null;
            }
            String s = value.trim();
            if (s.isEmpty()) {
                return primitive ? 0L : null;
            }
            try {
                return Long.parseLong(s);
            } catch (NumberFormatException e) {
                throw InvalidFormatException.from(p, "Invalid long value: " + s, s, Long.class);
            }
        }
    }
}
