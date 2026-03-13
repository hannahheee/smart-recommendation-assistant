package cn.net.susan.sra.client.dto;

import lombok.Data;

/**
 * 分页请求基础实体
 * 提供通用的 pageNo/pageSize 字段给分页查询DTO继承
 */
@Data
public class RequestPageEntity {
    /**
     * 页码（从1开始）
     */
    private Integer pageNo = 1;

    /**
     * 每页大小
     */
    private Integer pageSize = 10;
}
