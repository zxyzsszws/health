package com.asher.haiwu.user.controller;

import com.asher.haiwu.common.api.ApiResponse;
import com.asher.haiwu.user.appservice.AddressAppService;
import com.asher.haiwu.user.dto.AddressSaveRequest;
import com.asher.haiwu.user.vo.AddressVO;
import com.asher.haiwu.web.auth.RequiresPermission;
import com.asher.haiwu.web.context.UserContextInterceptor;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 收货地址（API接口文档.md §4.1.4），全部限本人。
 *
 * <p>列表**不分页**：上限 20 条（{@code address_max_count}），默认地址首位。
 */
@RestController
@RequestMapping("/api/v1/user/address")
@RequiredArgsConstructor
public class AddressController {

    private final AddressAppService addressAppService;

    @GetMapping
    @RequiresPermission("user:address:view")
    public ApiResponse<List<AddressVO>> list() {
        return ApiResponse.ok(addressAppService.list(UserContextInterceptor.current().requireUserId()));
    }

    /**
     * §4.1.4 的方法表只列了写侧的 {@code /{id}}，但 §9 落地清单里 {@code OrderDetail} 要
     * {@code /user/address/{id}} 只读快照，所以这条 GET 补上：只认本人（1307），phone 同样明文。
     */
    @GetMapping("/{id}")
    @RequiresPermission("user:address:view")
    public ApiResponse<AddressVO> one(@PathVariable Long id) {
        return ApiResponse.ok(addressAppService.one(id, UserContextInterceptor.current().requireUserId()));
    }

    @PostMapping
    @RequiresPermission("user:address:create")
    public ApiResponse<AddressVO> create(@Valid @RequestBody AddressSaveRequest request) {
        return ApiResponse.ok(addressAppService.create(UserContextInterceptor.current().requireUserId(), request));
    }

    @PutMapping("/{id}")
    @RequiresPermission("user:address:edit")
    public ApiResponse<AddressVO> update(@PathVariable Long id, @Valid @RequestBody AddressSaveRequest request) {
        return ApiResponse.ok(addressAppService.update(id, UserContextInterceptor.current().requireUserId(), request));
    }

    @DeleteMapping("/{id}")
    @RequiresPermission("user:address:delete")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        addressAppService.delete(id, UserContextInterceptor.current().requireUserId());
        return ApiResponse.ok(null);
    }

    @PutMapping("/{id}/default")
    @RequiresPermission("user:address:edit")
    public ApiResponse<AddressVO> setDefault(@PathVariable Long id) {
        return ApiResponse.ok(addressAppService.setDefault(id, UserContextInterceptor.current().requireUserId()));
    }
}
