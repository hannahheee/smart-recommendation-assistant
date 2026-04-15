package cn.net.susan.sra.service;

import cn.net.susan.sra.client.api.MallProductClient;
import cn.net.susan.sra.client.dto.ProductDTO;
import cn.net.susan.sra.client.dto.ProductDetailDTO;
import cn.net.susan.sra.client.dto.ProductSearchResultDTO;
import cn.net.susan.sra.client.dto.ResponsePageEntity;
import cn.net.susan.sra.config.RagProperties;
import java.nio.charset.StandardCharsets;
import java.util.List;

import cn.net.susan.sra.reader.CmsDocumentReader;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.document.Document;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.ResourcePatternResolver;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CmsDocumentReaderTest {

    @Mock
    private MallProductClient mallProductClient;
    @Mock
    private ResourcePatternResolver resourcePatternResolver;

    @Test
    void should_build_product_documents_when_cms_data_available() {
        RagProperties ragProperties = new RagProperties();
        CmsDocumentReader reader = new CmsDocumentReader(mallProductClient, resourcePatternResolver, ragProperties);

        ProductDTO product = new ProductDTO();
        product.setId(1001L);
        product.setName("机械键盘 K8 Pro");
        product.setBrandName("Keychron");
        product.setCategoryName("键盘");

        ProductDetailDTO detail = new ProductDetailDTO();
        detail.setProductId(1001L);
        detail.setDetail("<p>热插拔轴体，支持蓝牙三模</p>");
        when(mallProductClient.findDetailById(1001L)).thenReturn(detail);

        ProductSearchResultDTO searchResult = new ProductSearchResultDTO();
        searchResult.setCommentCount("1234");
        searchResult.setPositiveRating("98%");
        ResponsePageEntity<ProductSearchResultDTO> response = new ResponsePageEntity<>();
        response.setList(List.of(searchResult));
        when(mallProductClient.searchFromES(org.mockito.ArgumentMatchers.any())).thenReturn(response);

        List<Document> documents = reader.readProductDocuments(product);

        assertEquals(2, documents.size());
        assertTrue(documents.stream().anyMatch(d -> "PRODUCT_DETAIL".equals(d.getMetadata().get("sourceType"))));
        assertTrue(documents.stream().anyMatch(d -> "PRODUCT_REVIEW_SUMMARY".equals(d.getMetadata().get("sourceType"))));
    }

    @Test
    void should_load_help_documents_when_pattern_configured() throws Exception {
        RagProperties ragProperties = new RagProperties();
        ragProperties.getCms().getHelpDocs().setPatterns(List.of("classpath:/rag/help/**/*.md"));
        CmsDocumentReader reader = new CmsDocumentReader(mallProductClient, resourcePatternResolver, ragProperties);

        Resource helpDoc = new ByteArrayResource("## 退货政策\n支持7天无理由".getBytes(StandardCharsets.UTF_8)) {
            @Override
            public String getFilename() {
                return "return-policy.md";
            }

            @Override
            public String getDescription() {
                return "classpath:/rag/help/return-policy.md";
            }
        };
        when(resourcePatternResolver.getResources("classpath:/rag/help/**/*.md")).thenReturn(new Resource[]{helpDoc});

        List<Document> documents = reader.readHelpDocuments();

        assertEquals(1, documents.size());
        assertEquals("HELP_DOC", documents.get(0).getMetadata().get("sourceType"));
        assertTrue(documents.get(0).getText().contains("退货政策"));
    }

    @Test
    void should_return_empty_when_help_pattern_points_to_missing_directory() throws Exception {
        RagProperties ragProperties = new RagProperties();
        ragProperties.getCms().getHelpDocs().setPatterns(List.of("classpath:/rag/help/"));
        CmsDocumentReader reader = new CmsDocumentReader(mallProductClient, resourcePatternResolver, ragProperties);

        when(resourcePatternResolver.getResources("classpath:/rag/help/**/*.md"))
                .thenThrow(new java.io.FileNotFoundException("class path resource [rag/help/] cannot be resolved to URL because it does not exist"));

        List<Document> documents = assertDoesNotThrow(reader::readHelpDocuments);
        assertEquals(0, documents.size());
    }
}
