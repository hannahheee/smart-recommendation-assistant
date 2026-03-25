package cn.net.susan.sra.config;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import cn.net.susan.sra.web.PageController;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.beans.factory.annotation.Autowired;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = PageController.class)
@Import(AuthWebMvcConfig.class)
/**
 * 配置类：AuthWebMvcConfigTest
 */
class AuthWebMvcConfigTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void should_redirect_to_login_when_not_logged_in() throws Exception {
        mockMvc.perform(get("/cart"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));
    }

    @Test
    void should_allow_access_when_cookie_present() throws Exception {
        mockMvc.perform(get("/cart").cookie(new Cookie("SRA_TOKEN", "token-123")))
                .andExpect(status().isOk());
    }

    @Test
    void should_redirect_to_login_when_not_logged_in_for_order_detail() throws Exception {
        mockMvc.perform(get("/orders/detail"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));
    }

    @Test
    void should_allow_access_when_cookie_present_for_order_detail() throws Exception {
        mockMvc.perform(get("/orders/detail?orderNo=ORDER123").cookie(new Cookie("SRA_TOKEN", "token-123")))
                .andExpect(status().isOk());
    }
}
