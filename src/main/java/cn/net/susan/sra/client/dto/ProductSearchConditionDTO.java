package cn.net.susan.sra.client.dto;

import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class ProductSearchConditionDTO extends RequestPageEntity {
    private Long categoryId;
    private Long brandId;
    private Long unitId;
    private String keyword;
    private Integer type;
}
