package cn.net.susan.sra.service;

import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CartSelectionServiceTest {

    @Mock
    private RedisTemplate<String, Object> redisTemplate;
    @Mock
    private ValueOperations<String, Object> valueOperations;

    private CartSelectionService cartSelectionService;

    @BeforeEach
    void setUp() {
        cartSelectionService = new CartSelectionService(redisTemplate);
        ReflectionTestUtils.setField(cartSelectionService, "selectionTtlMinutes", 30L);
        ReflectionTestUtils.setField(cartSelectionService, "maxSelectionItems", 3);
    }

    @Test
    void should_save_selection_to_redis_with_ttl_when_input_valid() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        cartSelectionService.saveSelection(1001L, List.of("1", "2", "3"));

        ArgumentCaptor<String> keyCaptor = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<Object> valueCaptor = ArgumentCaptor.forClass(Object.class);
        ArgumentCaptor<Duration> ttlCaptor = ArgumentCaptor.forClass(Duration.class);
        verify(valueOperations).set(keyCaptor.capture(), valueCaptor.capture(), ttlCaptor.capture());
        assertEquals("sra:cart:selection:1001", keyCaptor.getValue());
        assertEquals(List.of("1", "2", "3"), valueCaptor.getValue());
        assertEquals(Duration.ofMinutes(30), ttlCaptor.getValue());
    }

    @Test
    void should_delete_key_when_save_empty_selection() {
        cartSelectionService.saveSelection(1002L, Arrays.asList(" ", null));

        verify(redisTemplate).delete("sra:cart:selection:1002");
        verify(valueOperations, never()).set(anyString(), any(), any(Duration.class));
    }

    @Test
    void should_return_normalized_selection_when_data_exists() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get("sra:cart:selection:1003")).thenReturn(List.of("A", " A ", "B", "", "C", "D"));

        List<String> ids = cartSelectionService.getSelection(1003L);

        assertEquals(List.of("A", "B", "C"), ids);
    }

    @Test
    void should_return_empty_when_user_id_null_or_redis_data_invalid() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get("sra:cart:selection:1004")).thenReturn("invalid-data");

        assertTrue(cartSelectionService.getSelection(null).isEmpty());
        assertTrue(cartSelectionService.getSelection(1004L).isEmpty());
    }
}
