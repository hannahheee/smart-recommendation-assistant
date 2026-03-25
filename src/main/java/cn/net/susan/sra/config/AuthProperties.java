package cn.net.susan.sra.config;

import java.util.ArrayList;
import java.util.List;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Data
@Configuration
@ConfigurationProperties(prefix = "sra.auth")
public class AuthProperties {

    private List<String> anonymousGetPaths = new ArrayList<>();
}
