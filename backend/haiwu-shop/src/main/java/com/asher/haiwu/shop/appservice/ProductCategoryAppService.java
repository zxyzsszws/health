package com.asher.haiwu.shop.appservice;

import com.asher.haiwu.shop.entity.ProductCategory;
import com.asher.haiwu.shop.service.ProductCategoryService;
import com.asher.haiwu.shop.vo.CategoryNodeVO;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * 商品分类树（API接口文档.md §3.3），免鉴权。
 *
 * <p>只读、无事务。三条口径：
 * <ul>
 *   <li>层级**只认 {@code parent_id}**，不做 id 编号段校验——种子数据里父 2 的子级是 111–115，
 *       与 SQL 注释写的「父 id × 100 + 序号」不符。</li>
 *   <li>只下发 {@code status='active'}；{@code hidden} 分类连同其子级一起消失。</li>
 *   <li>二级的 {@code children} 恒 {@code null}（不是空数组），见 {@link CategoryNodeVO} 注释。</li>
 * </ul>
 *
 * <p>{@code productCount} 是冗余统计列，种子全 0，这里原样透出，不实时聚合。
 */
@Service
@RequiredArgsConstructor
public class ProductCategoryAppService {

    private static final String STATUS_ACTIVE = "active";
    private static final Comparator<ProductCategory> ORDER =
        Comparator.comparing(ProductCategory::getSortOrder, Comparator.nullsLast(Comparator.naturalOrder()))
            .thenComparing(ProductCategory::getId);

    private final ProductCategoryService productCategoryService;

    public List<CategoryNodeVO> tree() {
        List<ProductCategory> rows = productCategoryService.list(Wrappers.<ProductCategory>lambdaQuery()
            .eq(ProductCategory::getStatus, STATUS_ACTIVE));
        if (rows.isEmpty()) {
            return List.of();
        }
        rows.sort(ORDER);

        // parent_id 为 NULL 的才是顶级；不能按 level==1 判断，level 是冗余列。
        List<CategoryNodeVO> roots = new ArrayList<>();
        Map<Long, CategoryNodeVO> rootById = new LinkedHashMap<>();
        for (ProductCategory row : rows) {
            if (row.getParentId() == null) {
                CategoryNodeVO node = toNode(row);
                roots.add(node);
                rootById.put(row.getId(), node);
            }
        }
        for (ProductCategory row : rows) {
            if (row.getParentId() == null) {
                continue;
            }
            CategoryNodeVO parent = rootById.get(row.getParentId());
            // 父级 hidden 或不存在时，子级一并丢弃：树里不能出现挂空的孤儿节点。
            if (parent != null) {
                CategoryNodeVO child = toNode(row);
                child.setChildren(null);
                parent.getChildren().add(child);
            }
        }
        return roots;
    }

    private static CategoryNodeVO toNode(ProductCategory row) {
        CategoryNodeVO node = new CategoryNodeVO();
        node.setId(row.getId());
        node.setName(row.getName());
        node.setIcon(row.getIcon());
        node.setLevel(row.getLevel());
        node.setIsHot(row.getIsHot() != null && row.getIsHot() == 1);
        node.setSortOrder(row.getSortOrder());
        node.setProductCount(row.getProductCount());
        return node;
    }
}
