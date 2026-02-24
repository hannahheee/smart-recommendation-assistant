package cn.net.susan.sra.client.dto;

import lombok.Data;
import java.util.List;

@Data
public class ResponsePageEntity<T> {
    private List<T> list;
    private Long total;
    private Integer pageNo;
    private Integer pageSize;
    private Integer totalPage;
}
