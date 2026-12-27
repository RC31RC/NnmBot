package com.nnm.bot.warframe.controller.persistent.curated;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.nnm.bot.common.response.ApiResponse;
import com.nnm.bot.warframe.persistent.curated.pojo.vo.watch.WarframeMemberSubscriptionVO;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.watch.WarframeSubscriptionUpdateDTO;
import com.nnm.bot.warframe.persistent.curated.service.watch.WarframeSubscriptionManagementService;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import com.nnm.bot.warframe.persistent.curated.pojo.dto.watch.WarframeSubscriptionCreateDTO;
import com.nnm.bot.warframe.persistent.curated.pojo.vo.watch.WarframeSubscriptionTopicVO;
import java.util.List;

/** 提供后台成员订阅的查询和维护操作。 */
@RestController
@RequestMapping("/api/admin/warframe/groups/{groupId}/members/{memberId}/subscriptions")
public class WarframeSubscriptionController {
    /** 校验群成员归属并维护其订阅。 */
    @Resource
    private WarframeSubscriptionManagementService warframeSubscriptionManagementService;

    /** @return 后台可配置的订阅主题。 */
    @PostMapping("/topics")
    @SaCheckPermission("bot:group:view")
    public ApiResponse<List<WarframeSubscriptionTopicVO>> topics() {
        return ApiResponse.ok(warframeSubscriptionManagementService.topics());
    }

    /**
     * 为指定成员新建一个订阅条件。
     *
     * @param groupId 逻辑群组主键。
     * @param memberId 当前群成员主键。
     * @param request 主题与筛选条件。
     * @return 创建结果。
     */
    @PostMapping("/create")
    @SaCheckPermission("bot:group:update")
    public ApiResponse<Void> create(@PathVariable long groupId, @PathVariable long memberId,
        @Valid @RequestBody WarframeSubscriptionCreateDTO request) {
        warframeSubscriptionManagementService.create(groupId, memberId, request);
        return ApiResponse.ok();
    }

    /**
     * 查询并返回当前条件下的业务列表。
     *
     * @param groupId 订阅所属群组的本地主键。
     * @param memberId 订阅所属群成员的本地主键。
     * @return 以统一接口响应包装的本次操作结果。
     */
    @PostMapping("/query")
    @SaCheckPermission("bot:group:view")
    public ApiResponse<List<WarframeMemberSubscriptionVO>> list(@PathVariable long groupId,
        @PathVariable long memberId) {
        return ApiResponse.ok(warframeSubscriptionManagementService.list(groupId, memberId));
    }

    /**
     * 更新已有业务记录。
     *
     * @param groupId 订阅所属群组的本地主键。
     * @param memberId 订阅所属群成员的本地主键。
     * @param ruleId 规则标识。
     * @param request 本次新增、修改或执行操作使用的已接收参数。
     * @return 以统一接口响应包装的本次操作结果。
     */
    @PostMapping("/{ruleId}/update")
    @SaCheckPermission("bot:group:update")
    public ApiResponse<Void> update(@PathVariable long groupId, @PathVariable long memberId, @PathVariable long ruleId,
        @Valid @RequestBody WarframeSubscriptionUpdateDTO request) {
        warframeSubscriptionManagementService.update(groupId, memberId, ruleId, request);
        return ApiResponse.ok();
    }

    /**
     * 校验群组更新权限后删除指定成员的单条订阅。
     *
     * @param groupId 订阅所属群组的本地主键。
     * @param memberId 订阅所属群成员的本地主键。
     * @param ruleId 规则标识。
     * @return 以统一接口响应包装的本次操作结果。
     */
    @PostMapping("/{ruleId}/delete")
    @SaCheckPermission("bot:group:update")
    public ApiResponse<Void> delete(@PathVariable long groupId, @PathVariable long memberId,
        @PathVariable long ruleId) {
        warframeSubscriptionManagementService.delete(groupId, memberId, ruleId);
        return ApiResponse.ok();
    }
}
