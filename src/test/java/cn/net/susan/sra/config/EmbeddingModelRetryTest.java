package cn.net.susan.sra.config;

import java.net.SocketException;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.Embedding;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;
import org.springframework.web.client.ResourceAccessException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;

class EmbeddingModelRetryTest {

    @Test
    void should_retryAndSucceed_whenResourceAccessException() {
        EmbeddingModel delegate = Mockito.mock(EmbeddingModel.class);
        EmbeddingResponse ok = new EmbeddingResponse(List.of(new Embedding(new float[] {1.0f}, 0)));

        Mockito.when(delegate.call(any(EmbeddingRequest.class)))
                .thenThrow(new ResourceAccessException("io", new SocketException("Connection reset")))
                .thenThrow(new ResourceAccessException("io", new SocketException("Connection reset")))
                .thenReturn(ok);

        EmbeddingModel model = new EmbeddingModelConfig.RetryingEmbeddingModel(delegate, 3, 0L, 0L, 0L);
        EmbeddingResponse resp = model.call(new EmbeddingRequest(List.of("x"), null));

        assertNotNull(resp);
        assertEquals(1.0f, resp.getResult().getOutput()[0]);
        Mockito.verify(delegate, Mockito.times(3)).call(any(EmbeddingRequest.class));
    }

    @Test
    void should_notRetry_whenNonRetryableException() {
        EmbeddingModel delegate = Mockito.mock(EmbeddingModel.class);
        Mockito.when(delegate.call(any(EmbeddingRequest.class))).thenThrow(new IllegalArgumentException("bad"));

        EmbeddingModel model = new EmbeddingModelConfig.RetryingEmbeddingModel(delegate, 3, 0L, 0L, 0L);

        assertThrows(IllegalArgumentException.class, () -> model.call(new EmbeddingRequest(List.of("x"), null)));
        Mockito.verify(delegate, Mockito.times(1)).call(any(EmbeddingRequest.class));
    }

    @Test
    void should_retryEmbedDocument_whenCauseIsSocketException() {
        EmbeddingModel delegate = Mockito.mock(EmbeddingModel.class);
        Document doc = new Document("t");

        Mockito.when(delegate.embed(any(Document.class)))
                .thenThrow(new RuntimeException(new SocketException("Connection reset")))
                .thenReturn(new float[] {0.5f, 0.25f});

        EmbeddingModel model = new EmbeddingModelConfig.RetryingEmbeddingModel(delegate, 2, 0L, 0L, 0L);
        float[] v = model.embed(doc);

        assertNotNull(v);
        assertEquals(0.5f, v[0]);
        Mockito.verify(delegate, Mockito.times(2)).embed(any(Document.class));
    }
}

