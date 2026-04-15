package cn.net.susan.sra.service;

import cn.net.susan.sra.client.api.MallProductClient;
import cn.net.susan.sra.client.dto.ProductDTO;
import cn.net.susan.sra.client.dto.ResponsePageEntity;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import cn.net.susan.sra.reader.CmsDocumentReader;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.document.Document;
import org.springframework.ai.transformer.splitter.TextSplitter;
import org.springframework.ai.vectorstore.VectorStore;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProductIngestionServiceTest {

    @Mock
    private MallProductClient mallProductClient;
    @Mock
    private VectorStore vectorStore;
    @Mock
    private CmsDocumentReader cmsDocumentReader;
    @Mock
    private TextSplitter ragTextSplitter;

    @Test
    void should_split_and_store_documents_when_ingest_products() {
        ProductIngestionService service = new ProductIngestionService(
                mallProductClient,
                vectorStore,
                cmsDocumentReader,
                ragTextSplitter
        );

        ProductDTO product = new ProductDTO();
        product.setId(1001L);
        product.setName("机械键盘");
        product.setPrice(new BigDecimal("599.00"));

        ResponsePageEntity<ProductDTO> page1 = new ResponsePageEntity<>();
        page1.setList(List.of(product));
        ResponsePageEntity<ProductDTO> emptyPage = new ResponsePageEntity<>();
        emptyPage.setList(List.of());
        when(mallProductClient.searchByPage(any())).thenReturn(page1, emptyPage);

        Document helpDoc = new Document("退货政策", Map.of("sourceType", "HELP_DOC"));
        when(cmsDocumentReader.readHelpDocuments()).thenReturn(List.of(helpDoc));

        Document productCmsDoc = new Document("详情", Map.of("sourceType", "PRODUCT_DETAIL"));
        when(cmsDocumentReader.readProductDocuments(product)).thenReturn(List.of(productCmsDoc));
        when(ragTextSplitter.apply(any())).thenReturn(
                List.of(new Document("help-chunk-id", "退货政策 chunk", Map.of("sourceType", "HELP_DOC"))),
                List.of(new Document("product-chunk-id", "机械键盘 chunk", Map.of("sourceType", "PRODUCT_DETAIL")))
        );

        service.ingestProducts();

        ArgumentCaptor<List<Document>> captor = ArgumentCaptor.forClass(List.class);
        verify(vectorStore, atLeastOnce()).add(captor.capture());
        List<List<Document>> all = captor.getAllValues();
        assertEquals(2, all.size());
        assertEquals("help-chunk-id", all.get(0).get(0).getId());
        assertEquals("product-chunk-id", all.get(1).get(0).getId());
    }
}
