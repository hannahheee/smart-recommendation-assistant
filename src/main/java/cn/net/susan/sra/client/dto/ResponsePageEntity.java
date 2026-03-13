package cn.net.susan.sra.client.dto;

import lombok.Data;
import java.util.List;

/**
 * 分页响应通用实体
 * 承载分页查询的列表数据与分页信息
 *
 * @param <T> 列表元素类型
 */
@Data
public class ResponsePageEntity<T> {
    /**
     * 当前页数据列表
     */
    private List<T> list;

    /**
     * 总记录数
     */
    private Long total;

    /**
     * 页码（从1开始）
     */
    private Integer pageNo;

    /**
     * 每页大小
     */
    private Integer pageSize;

    /**
     * 总页数
     */
    private Integer totalPage;
}
