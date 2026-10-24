package com.asher.haiwu.client;

import com.asher.haiwu.client.dto.AddressSnapshotVO;
import com.asher.haiwu.client.dto.GrowthGrantRequest;
import com.asher.haiwu.client.dto.PointBalanceVO;
import com.asher.haiwu.client.dto.PointsChangeRequest;
import com.asher.haiwu.client.dto.UserAvailabilityVO;
import com.asher.haiwu.client.dto.UserBasicsVO;
import com.asher.haiwu.client.dto.UserBriefVO;
import com.asher.haiwu.common.api.ApiResponse;
import java.util.List;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * 校验用户可用性与收货地址，读写积分与成长值（后端完整路线 §3，API接口文档.md §5.3）。
 *
 * <p>路径前缀 {@code /internal/v1/<resource>}，**不带服务段**（Feign 已按服务名寻址）；网关路由表
 * 只匹配 {@code /api/v1/**}，因此内部接口不被对外路由，无需额外黑名单。
 *
 * <p>调用方须带 {@code X-Internal-Token}（值取 Nacos 共享配置 {@code internal.token}），
 * 缺失或不匹配即 HTTP 403 + {@code code 403}（§5.1）。
 *
 * <p>写接口任何情况下不得重试（保持 {@code Retryer.NEVER_RETRY}），重试交给状态机与补偿任务。
 */
@FeignClient(name = "haiwu-user", contextId = "userClient")
public interface UserClient {

    /** #3 批量取作者信息，≤50 个 id；不存在的 id 不出现在返回列表里 */
    @GetMapping("/internal/v1/users/brief")
    ApiResponse<List<UserBriefVO>> briefUsers(@RequestParam("userIds") List<Long> userIds);

    /** #1 下单前置校验 */
    @GetMapping("/internal/v1/users/{userId}/availability")
    ApiResponse<UserAvailabilityVO> checkAvailability(@PathVariable("userId") Long userId);

    /** #1 取地址快照；addressId 不存在或不属于 userId 时返回 code=1307 */
    @GetMapping("/internal/v1/addresses/{addressId}/snapshot")
    ApiResponse<AddressSnapshotVO> addressSnapshot(@PathVariable("addressId") Long addressId,
                                                   @RequestParam("userId") Long userId);

    /** #1 积分变动，points 为正数发放、负数扣减 */
    @PostMapping("/internal/v1/points/change")
    ApiResponse<PointBalanceVO> changePoints(@RequestBody PointsChangeRequest request);

    /**
     * #1 积分余额只读（结算预览的 {@code availablePoints}）。
     *
     * <p>§5.2 的矩阵是封闭清单，但这一条**不新增调用边**：它仍属于 #1「shop → user」这条已有的
     * 读写链路，只是把「读余额」从「写余额」里拆出来——预览是纯计算、不写库，不能借用
     * {@code changePoints} 的写接口取数（那会真的动积分）。返回的 {@code changed} 恒 {@code false}。
     */
    @GetMapping("/internal/v1/points/{userId}/balance")
    ApiResponse<PointBalanceVO> pointBalance(@PathVariable("userId") Long userId);

    /** #1 成长值只增不减；重复调用靠 bizKey 幂等 */
    @PostMapping("/internal/v1/growth/grant")
    ApiResponse<PointBalanceVO> grantGrowth(@RequestBody GrowthGrantRequest request);

    /**
     * #7 健康域取档案默认值（{@code gender}）与年龄派生所需的 {@code birthDate}。
     *
     * <p>P3 新增边，只读、单用户。§5.2 的矩阵是封闭清单，其扩边流程是「先改路线文档再改代码」，
     * 本方法按该流程登记为 #7——不是因为需要一份用户资料，而是因为 §4.3.1 的两个派生字段
     * （{@code age}、建档默认 {@code gender}）在 {@code haiwu_health} 库里无源可查，而跨库直读
     * 是铁律禁止的。用户不存在时 {@code data} 为 {@code null}，调用方按「无默认值」降级。
     */
    @GetMapping("/internal/v1/users/{userId}/basics")
    ApiResponse<UserBasicsVO> userBasics(@PathVariable("userId") Long userId);
}