package cn.net.susan.sra.domain;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class UserContext {
    private Long userId;
    private String nickname;
    private String token;
}
