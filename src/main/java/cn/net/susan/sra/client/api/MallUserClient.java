package cn.net.susan.sra.client.api;

import cn.net.susan.sra.client.dto.UserBrowsingHistoryDTO;
import cn.net.susan.sra.client.dto.UserCollectionDTO;
import cn.net.susan.sra.client.dto.ResponsePageEntity;
import java.util.Map;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * 用户服务 Feign 客户端
 */
@FeignClient(name = "mall-user-api", contextId = "userFeignClient")
public interface MallUserClient {

    @GetMapping("/v1/user/profile")
    Map<String, Object> getProfile(@RequestParam("userId") Long userId);

    /**
     * 分页查询用户浏览记录
     *
     * @param userId   用户ID
     * @param pageNo   页码
     * @param pageSize 每页大小
     * @return 分页的浏览记录
     */
    @GetMapping("/v1/user/history/list")
    ResponsePageEntity<UserBrowsingHistoryDTO> getBrowsingHistory(
            @RequestParam("userId") Long userId,
            @RequestParam("pageNo") Integer pageNo,
            @RequestParam("pageSize") Integer pageSize);

    /**
     * 分页查询用户收藏记录
     *
     * @param userId   用户ID
     * @param pageNo   页码
     * @param pageSize 每页大小
     * @return 分页的收藏记录
     */
    @GetMapping("/v1/user/collection/list")
    ResponsePageEntity<UserCollectionDTO> getCollections(
            @RequestParam("userId") Long userId,
            @RequestParam("pageNo") Integer pageNo,
            @RequestParam("pageSize") Integer pageSize);
}
