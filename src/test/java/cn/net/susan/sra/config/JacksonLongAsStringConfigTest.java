package cn.net.susan.sra.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.http.converter.json.Jackson2ObjectMapperBuilder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 配置类：JacksonLongAsStringConfigTest
 */
class JacksonLongAsStringConfigTest {

    private final ObjectMapper objectMapper;

    JacksonLongAsStringConfigTest() {
        Jackson2ObjectMapperBuilder builder = new Jackson2ObjectMapperBuilder();
        new JacksonLongAsStringConfig().jacksonLongAsStringCustomizer().customize(builder);
        this.objectMapper = builder.build();
    }

    @Test
    void should_serialize_long_as_string_when_writeValue() throws Exception {
        Ids dto = new Ids(1857355981847568400L, 2032303150043840500L, 2);

        String json = objectMapper.writeValueAsString(dto);

        assertTrue(json.contains("\"userId\":\"1857355981847568400\""));
        assertTrue(json.contains("\"cartItemId\":\"2032303150043840500\""));
        assertTrue(json.contains("\"quantity\":2"));
    }

    @Test
    void should_deserialize_long_from_string_when_readValue() throws Exception {
        String json = "{\"userId\":\"1857355981847568400\",\"cartItemId\":\"2032303150043840500\",\"quantity\":2}";

        Ids dto = objectMapper.readValue(json, Ids.class);

        assertEquals(1857355981847568400L, dto.userId());
        assertEquals(2032303150043840500L, dto.cartItemId());
        assertEquals(2, dto.quantity());
    }

    @Test
    void should_deserialize_long_from_number_when_readValue() throws Exception {
        String json = "{\"userId\":1001,\"cartItemId\":2002,\"quantity\":2}";

        Ids dto = objectMapper.readValue(json, Ids.class);

        assertEquals(1001L, dto.userId());
        assertEquals(2002L, dto.cartItemId());
        assertEquals(2, dto.quantity());
    }

    record Ids(Long userId, Long cartItemId, int quantity) {
    }
}
