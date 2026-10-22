package com.asher.haiwu.user.appservice;

import com.asher.haiwu.common.api.ErrorCode;
import com.asher.haiwu.common.exception.BizException;
import com.asher.haiwu.user.entity.Region;
import com.asher.haiwu.user.service.RegionService;
import com.asher.haiwu.user.vo.RegionVO;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * 地区字典只读（API接口文档.md §3.2）。
 *
 * <p>{@code path}（{@code "/1/2/3/"} 祖先链）是实现细节，**不外泄**——祖先链用 {@code /chain}
 * 返回节点数组。种子只 4 行（浙江省/杭州市/西湖区/文三路街道，显式 id），级联选择器的数据量很小，
 * 一次 {@code list} 全表读也够用；这里按 {@code parent_id} 精确查，未做进程内缓存。
 */
@Service
@RequiredArgsConstructor
public class RegionAppService {

    private final RegionService regionService;

    /** {@code parentId} 省略返回 {@code region_level = 1} 顶级（§3.2）。 */
    public List<RegionVO> children(Long parentId) {
        List<Region> rows = parentId == null
            ? regionService.list(Wrappers.<Region>lambdaQuery().eq(Region::getRegionLevel, 1))
            : regionService.list(Wrappers.<Region>lambdaQuery().eq(Region::getParentId, parentId));
        return rows.stream().sorted(byOrder()).map(RegionAppService::toVO).toList();
    }

    public RegionVO one(Long id) {
        return toVO(require(id));
    }

    /**
     * 自顶向下的祖先链，编辑地址回填级联选择器用（§3.2）。
     *
     * <p>读的是 {@code path} 列（形如 {@code "/1/2/3/"}）而不是递归查 parent：一次
     * {@code listByIds} 拿全链路，比逐级回查少 N-1 次往返。链上缺失的节点（半截脏数据）跳过，
     * 不因此让整条请求失败。
     */
    public List<RegionVO> chain(Long id) {
        Region region = require(id);
        List<Long> ancestorIds = parsePath(region.getPath());
        if (ancestorIds.isEmpty()) {
            // path 缺失的兜底：至少返回自己
            return List.of(toVO(region));
        }
        Map<Long, Region> byId = regionService.listByIds(ancestorIds).stream()
            .collect(Collectors.toMap(Region::getId, Function.identity()));
        List<RegionVO> chain = new ArrayList<>(ancestorIds.size());
        for (Long ancestorId : ancestorIds) {
            Region node = byId.get(ancestorId);
            if (node != null) {
                chain.add(toVO(node));
            }
        }
        chain.sort(Comparator.comparing(RegionVO::getRegionLevel));
        return chain;
    }

    private Region require(Long id) {
        Region region = id == null ? null : regionService.getById(id);
        if (region == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "行政区不存在");
        }
        return region;
    }

    /** {@code "/1/2/3/"} → [1, 2, 3]，保持 DB 里的祖先顺序。 */
    private static List<Long> parsePath(String path) {
        if (path == null || path.isBlank()) {
            return List.of();
        }
        List<Long> ids = new ArrayList<>();
        for (String segment : path.split("/")) {
            if (segment.isBlank()) {
                continue;
            }
            try {
                ids.add(Long.valueOf(segment.trim()));
            } catch (NumberFormatException dirtyData) {
                // 脏 path 忽略该段，不让字典数据炸接口
            }
        }
        return ids;
    }

    private static Comparator<Region> byOrder() {
        return Comparator.comparing((Region region) -> region.getSortOrder() == null ? 0 : region.getSortOrder())
            .thenComparing(Region::getId);
    }

    private static RegionVO toVO(Region region) {
        RegionVO vo = new RegionVO();
        vo.setId(region.getId());
        vo.setParentId(region.getParentId());
        vo.setName(region.getName());
        vo.setShortName(region.getShortName());
        vo.setFullName(region.getFullName());
        vo.setCode(region.getCode());
        vo.setRegionLevel(region.getRegionLevel());
        vo.setSortOrder(region.getSortOrder());
        return vo;
    }
}
