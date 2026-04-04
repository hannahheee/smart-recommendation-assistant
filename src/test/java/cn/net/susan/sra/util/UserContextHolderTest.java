package cn.net.susan.sra.util;

import cn.net.susan.sra.exception.BusinessException;
import cn.net.susan.sra.user.UserContext;
import cn.net.susan.sra.user.UserContextHolder;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class UserContextHolderTest {

    @AfterEach
    void tearDown() {
        UserContextHolder.clear();
    }

    @Test
    void should_throwForbidden_when_userContextMissing() {
        UserContextHolder.clear();
        BusinessException ex = assertThrows(BusinessException.class, UserContextHolder::getUserId);
        assertEquals(HttpStatus.FORBIDDEN, ex.getHttpStatus());
        assertEquals("FORBIDDEN", ex.getCode());
        assertEquals("请先登录", ex.getMessage());
    }

    @Test
    void should_returnUserId_when_userContextPresent() {
        UserContextHolder.set(UserContext.builder().userId(7L).build());
        assertEquals(7L, UserContextHolder.getUserId());
    }

    @Test
    void should_returnUserIdString_when_userContextPresent() {
        UserContextHolder.set(UserContext.builder().userId(7L).build());
        assertEquals("7", UserContextHolder.getUserIdString());
    }
}

