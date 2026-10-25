package com.asher.haiwu.shop.controller;

import com.alibaba.csp.sentinel.annotation.SentinelResource;
import com.asher.haiwu.common.api.ApiResponse;
import com.asher.haiwu.common.api.PageQuery;
import com.asher.haiwu.common.api.PageResult;
import com.asher.haiwu.shop.appservice.ProductAppService;
import com.asher.haiwu.shop.config.ProductFlowControlConfig;
import com.asher.haiwu.shop.vo.HomeConfigVO;
import com.asher.haiwu.shop.vo.ProductCardVO;
import com.asher.haiwu.shop.vo.ProductDetailVO;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 商品（API接口文档.md §4.2.1–§4.2.3），全部免鉴权。
 *
 * <p>{@code home-config}/{@code recommend}/{@code constitution-kit} 是固定字面量路径，
 * Spring 优先匹配字面量，不会落到 {@code /{id}} 上。
 */
@RestController
@RequestMapping("/api/v1/shop/product")
@RequiredArgsConstructor
public class ProductController {

    private final ProductAppService productAppService;

    @GetMapping
    public ApiResponse<PageResult<ProductCardVO>> list(
        @RequestParam(required = false) Long categoryId,
        @RequestParam(required = false) Long shopId,
        @RequestParam(required = false) String keyword,
        @RequestParam(required = false) String sortBy,
        @Valid PageQuery pageQuery) {
        return ApiResponse.ok(productAppService.list(categoryId, shopId, keyword, sortBy,
            pageQuery.getPage(), pageQuery.getPageSize()));
    }

    @GetMapping("/home-config")
    public ApiResponse<HomeConfigVO> homeConfig() {
        return ApiResponse.ok(productAppService.homeConfig());
    }

    @GetMapping("/recommend")
    public ApiResponse<List<ProductCardVO>> recommend(@RequestParam(required = false) Integer limit) {
        return ApiResponse.ok(productAppService.recommend(limit));
    }

    /** v1.5 恒返回空数组（无套组表，§7 第 12 条）。 */
    @GetMapping("/constitution-kit")
    public ApiResponse<List<ProductCardVO>> constitutionKit(
        @RequestParam(required = false) String constitution) {
        return ApiResponse.ok(productAppService.constitutionKit(constitution));
    }

    /**
     * 详情（§4.2.3）。P5 起挂**热点参数限流**：按第 0 个参数 {@code id}（productId）分桶限 QPS，
     * 规则见 {@link ProductFlowControlConfig}。
     *
     * <p>刻意**不配** {@code blockHandler}：限流异常直接往外抛，由 {@code ShopFlowBlockAdvice}
     * 收敛成「{@code code=429} + 真实 HTTP 429」。两条路的取舍是——
     * {@code blockHandler} 的返回值是 Sentinel 反射调出来的，Spring MVC 的
     * {@code @ResponseStatus} 只认被调用的 handler 方法（这里是 {@code detail}，它没有标 429），
     * 想拿到真实 429 就得在 blockHandler 里再抛异常，而抛异常的语义由谁处理就不可控了。
     * 让它自然抛，交给 {@code @ExceptionHandler}，HTTP 状态与响应包都由同一处定义。
     */
    @GetMapping("/{id}")
    @SentinelResource(ProductFlowControlConfig.PRODUCT_DETAIL_RESOURCE)
    public ApiResponse<ProductDetailVO> detail(@PathVariable Long id) {
        return ApiResponse.ok(productAppService.detail(id));
    }
}
