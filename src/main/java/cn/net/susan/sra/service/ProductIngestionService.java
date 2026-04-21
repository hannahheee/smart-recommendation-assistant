package cn.net.susan.sra.service;

import cn.net.susan.sra.client.api.MallProductClient;
import cn.net.susan.sra.client.dto.ProductDTO;
import cn.net.susan.sra.client.dto.ProductSearchConditionDTO;
import cn.net.susan.sra.client.dto.ResponsePageEntity;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;

import cn.net.susan.sra.reader.CmsDocumentReader;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.document.Document;
import org.springframework.ai.transformer.splitter.TextSplitter;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 商品数据同步服务
 * 负责从商品服务拉取数据并建立向量索引，支持RAG功能
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class ProductIngestionService {

    private final MallProductClient mallProductClient;
    private final VectorStore vectorStore;
    private final CmsDocumentReader cmsDocumentReader;
    private final TextSplitter ragTextSplitter;

    /**
     * 执行全量商品数据同步
     * 1. 分页从商品服务拉取数据
     * 2. 从CMS读取商品详情/评价摘要/帮助文档
     * 3. 使用TokenTextSplitter切片
     * 4. 存入向量数据库（PGVector）
     */
    @Async
    public void ingestProducts() {
        log.info("开始商品数据同步...");
        try {
            ingestHelpDocuments();
        } catch (Exception e) {
            log.warn("同步帮助文档时发生错误", e);
        }
        int pageNo = 1;
        int pageSize = 50;

        while (true) {
            ProductSearchConditionDTO condition = new ProductSearchConditionDTO();
            condition.setPageNo(pageNo);
            condition.setPageSize(pageSize);

            try {
                // 调用远程服务分页查询商品
                ResponsePageEntity<ProductDTO> response = mallProductClient.searchByPage(condition);
                if (response == null || response.getList() == null || response.getList().isEmpty()) {
                    log.info("无数据可同步...");
                    break;
                }

                List<ProductDTO> products = response.getList();

                // 读取CMS文档并按 token 切片
                List<Document> documents = toChunkedDocuments(products);
                log.info("开始同步 {} 个商品 (第 {} 页)", documents.size(), pageNo);
                // 写入向量数据库
                if (!documents.isEmpty()) {
                    try {
                        vectorStore.add(documents);
                    } catch (Exception ex) {
                        log.error("vector.store.add_failed, pageNo={}, docs={}", pageNo, documents.size(), ex);
                    }
                }
                log.info("已同步 {} 个商品 (第 {} 页)", documents.size(), pageNo);

                // 判断是否最后一页
                if (response.getList().size() < pageSize) {
                    break;
                }
                pageNo++;

            } catch (Exception e) {
                log.error("同步商品数据时发生错误", e);
                break;
            }
        }
        log.info("商品数据同步完成。");
    }

    private void ingestHelpDocuments() {
        List<Document> helpDocuments = cmsDocumentReader.readHelpDocuments();
        if (helpDocuments.isEmpty()) {
            return;
        }
        List<Document> chunks = ragTextSplitter.apply(helpDocuments);
        if (chunks.isEmpty()) {
            return;
        }
        try {
            vectorStore.add(chunks);
            log.info("已同步 {} 个帮助文档切片", chunks.size());
        } catch (Exception ex) {
            log.error("vector.store.add_failed, kind=help_docs, docs={}", chunks.size(), ex);
        }
    }

    private List<Document> toChunkedDocuments(List<ProductDTO> products) {
        if (products == null || products.isEmpty()) {
            return List.of();
        }
        List<Document> rawDocuments = new ArrayList<>();
        for (ProductDTO product : products) {
            rawDocuments.add(buildProductOverviewDocument(product));
            rawDocuments.addAll(cmsDocumentReader.readProductDocuments(product));
        }
        if (rawDocuments.isEmpty()) {
            return List.of();
        }
        return ragTextSplitter.apply(rawDocuments);
    }

    /**
     * 将商品DTO转换为概览文档
     * 构建包含商品关键信息的文本描述，用于语义搜索
     *
     * @param product 商品DTO
     * @return 向量文档对象
     */
    private Document buildProductOverviewDocument(ProductDTO product) {
        Integer remainQuantity = product.getRemainQuantity();
        if (remainQuantity == null) {
            remainQuantity = 0;
        }

        // 构建用于Embedding的文本内容
        String content = String.format(
                "商品名称: %s\n价格: %s\n分类: %s\n品牌: %s\n型号: %s\n可售库存: %s\n描述: %s",
                product.getName() != null ? product.getName() : "",
                product.getPrice() != null ? product.getPrice() : "",
                product.getCategoryName() != null ? product.getCategoryName() : "",
                product.getBrandName() != null ? product.getBrandName() : "",
                product.getModel() != null ? product.getModel() : "",
                remainQuantity,
                product.getDetail() != null ? product.getDetail() : ""
        );
        
        // 设置元数据，用于后续的过滤和业务处理
        Map<String, Object> metadata = new HashMap<>();
        metadata.put("id", product.getId() != null ? product.getId() : 0L);
        metadata.put("price", product.getPrice() != null ? product.getPrice() : 0);
        metadata.put("name", product.getName() != null ? product.getName() : "");
        metadata.put("stock", product.getStock() != null ? product.getStock() : 0);
        metadata.put("remainQuantity", remainQuantity);
        metadata.put("coverUrl", product.getCoverUrl() != null ? product.getCoverUrl() : "");
        metadata.put("saleCount", product.getSaleCount() != null ? product.getSaleCount() : 0);
        metadata.put("spec", product.getModel() != null ? product.getModel() : "");
        metadata.put("brand", product.getBrandName() != null ? product.getBrandName() : "");
        
        // 使用商品ID生成UUID作为Document ID，确保多次同步时的幂等性
        String id;
        if (product.getId() != null) {
            id = UUID.nameUUIDFromBytes(("product-overview:" + product.getId()).getBytes(StandardCharsets.UTF_8)).toString();
        } else {
            id = UUID.randomUUID().toString();
        }
        
        return new Document(id, content, metadata);
    }
}
