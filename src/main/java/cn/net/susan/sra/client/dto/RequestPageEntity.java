package cn.net.susan.sra.client.dto;

import lombok.Data;

@Data
public class RequestPageEntity {
    private Integer pageNo = 1;
    private Integer pageSize = 10;
}
