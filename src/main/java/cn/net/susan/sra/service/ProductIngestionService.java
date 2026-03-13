package cn.net.susan.sra.service;

import cn.net.susan.sra.client.api.MallProductClient;
import cn.net.susan.sra.client.dto.ProductDTO;
import cn.net.susan.sra.client.dto.ProductSearchConditionDTO;
import cn.net.susan.sra.client.dto.ResponsePageEntity;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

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


    /**
     * 执行全量商品数据同步
     * 1. 分页从商品服务拉取数据
     * 2. 转换为文档对象
     * 3. 存入向量数据库
     */
    @Async
    public void ingestProducts() {
        log.info("开始商品数据同步...");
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
                
                // 转换为向量文档
                List<Document> documents = products.stream()
                        .map(this::toDocument)
                        .collect(Collectors.toList());
                log.info("开始同步 {} 个商品 (第 {} 页)", documents.size(), pageNo);
                // 写入向量数据库
                vectorStore.add(documents);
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

    /**
     * 将商品DTO转换为向量文档
     * 构建包含商品关键信息的文本描述，用于语义搜索
     *
     * @param product 商品DTO
     * @return 向量文档对象
     */
    private Document toDocument(ProductDTO product) {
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
            id = UUID.nameUUIDFromBytes(String.valueOf(product.getId()).getBytes()).toString();
        } else {
            id = UUID.randomUUID().toString();
        }
        
        return new Document(id, content, metadata);
    }
}
