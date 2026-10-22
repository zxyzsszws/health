package com.asher.haiwu.user.appservice;

import com.asher.haiwu.client.dto.AddressSnapshotVO;
import com.asher.haiwu.common.api.ErrorCode;
import com.asher.haiwu.common.exception.BizException;
import com.asher.haiwu.user.dto.AddressSaveRequest;
import com.asher.haiwu.user.entity.Address;
import com.asher.haiwu.user.entity.Region;
import com.asher.haiwu.user.service.AddressService;
import com.asher.haiwu.user.service.RegionService;
import com.asher.haiwu.user.vo.AddressVO;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 收货地址（API接口文档.md §4.1.4）。
 *
 * <p>三条硬口径：
 * <ul>
 *   <li>越权（id 不属于当前用户）与不存在**统一 1307**，不区分两者，避免探测他人地址是否存在。</li>
 *   <li>列表返回**明文 phone**（本人编辑回填需要，§1.10），其余接口的 phone 都是脱敏展示位。</li>
 *   <li>默认地址唯一性由生成列 {@code default_uk}（{@code IF(is_default=1, user_id, NULL)}）+
 *       {@code uk_default_per_user} 兜底，服务层的「先清后置」是常规路径，唯一索引冲突转 {@code 1302}。</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
public class AddressAppService {

    private static final Pattern PHONE = Pattern.compile("^1[3-9]\\d{9}$");
    /** §3.2：地址落库要求区县级（3）起步，省级/市级提交报 1306 */
    private static final int MIN_REGION_LEVEL = 3;
    private static final int RECEIVER_MAX = 20;
    private static final int DETAIL_MIN = 5;
    private static final int DETAIL_MAX = 255;
    private static final int POSTCODE_MAX = 12;
    private static final int TAG_MAX = 16;

    private final AddressService addressService;
    private final RegionService regionService;
    private final SysConfigAppService sysConfigAppService;

    /** 不分页（上限 20 条），默认地址首位，其余 updatedAt desc（§4.1.4）。 */
    public List<AddressVO> list(Long userId) {
        List<Address> rows = addressService.list(Wrappers.<Address>lambdaQuery()
            .eq(Address::getUserId, userId)
            .orderByDesc(Address::getIsDefault)
            .orderByDesc(Address::getUpdatedAt)
            .orderByDesc(Address::getId));
        if (rows.isEmpty()) {
            return List.of();
        }
        Map<Long, String> regionNames = regionNames(rows.stream().map(Address::getRegionId).distinct().toList());
        return rows.stream().map(row -> toVO(row, regionNames.get(row.getRegionId()))).toList();
    }

    public AddressVO one(Long addressId, Long userId) {
        Address address = requireOwned(addressId, userId);
        return toVO(address, regionName(address.getRegionId()));
    }

    @Transactional(rollbackFor = Exception.class)
    public AddressVO create(Long userId, AddressSaveRequest request) {
        validate(request);
        int max = sysConfigAppService.getInt("address_max_count", SysConfigAppService.FALLBACK_ADDRESS_MAX);
        Long count = addressService.count(Wrappers.<Address>lambdaQuery().eq(Address::getUserId, userId));
        if (count != null && count >= max) {
            throw new BizException(ErrorCode.ADDRESS_LIMIT_EXCEEDED);
        }
        boolean hasAny = count != null && count > 0;
        // 首条强制默认（§4.1.4「默认地址排首位」的前提是必有默认）；其后按请求
        boolean asDefault = !hasAny || Boolean.TRUE.equals(request.getIsDefault());

        Address entity = new Address();
        entity.setUserId(userId);
        apply(request, entity);
        entity.setIsDefault(asDefault ? 1 : 0);
        if (asDefault && hasAny) {
            clearDefault(userId);
        }
        try {
            addressService.save(entity);
        } catch (DuplicateKeyException defaultRace) {
            throw new BizException(ErrorCode.ADDRESS_DEFAULT_CONFLICT);
        }
        return toVO(entity, regionName(entity.getRegionId()));
    }

    @Transactional(rollbackFor = Exception.class)
    public AddressVO update(Long addressId, Long userId, AddressSaveRequest request) {
        validate(request);
        Address address = requireOwned(addressId, userId);
        boolean asDefault = Boolean.TRUE.equals(request.getIsDefault());
        // 用户只有一条地址时必须是默认，不允许改成非默认
        if (!asDefault && isOnlyOne(userId)) {
            asDefault = true;
        }
        apply(request, address);
        address.setIsDefault(asDefault ? 1 : 0);
        if (asDefault) {
            clearDefaultExcept(userId, addressId);
        }
        try {
            addressService.updateById(address);
        } catch (DuplicateKeyException defaultRace) {
            throw new BizException(ErrorCode.ADDRESS_DEFAULT_CONFLICT);
        }
        return toVO(address, regionName(address.getRegionId()));
    }

    /**
     * 软删（{@code deleted_at}）。
     *
     * <p>删的是默认地址时，把剩余最近更新的地址提为默认：一是 UX（个人中心总得有个默认地址），
     * 二是 {@code default_uk} 是 STORED 生成列，软删行仍参与唯一索引，留着 {@code is_default=1}
     * 会让该用户再也设不上默认地址。
     */
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long addressId, Long userId) {
        Address address = requireOwned(addressId, userId);
        boolean wasDefault = Integer.valueOf(1).equals(address.getIsDefault());
        if (wasDefault) {
            address.setIsDefault(0);
            addressService.updateById(address);
        }
        addressService.removeById(addressId);
        if (wasDefault) {
            promoteLatestAsDefault(userId);
        }
    }

    /** 设默认 = 同一事务内其它地址 {@code is_default=0}，再置目标为 1（§4.1.4）。 */
    @Transactional(rollbackFor = Exception.class)
    public AddressVO setDefault(Long addressId, Long userId) {
        Address address = requireOwned(addressId, userId);
        if (Integer.valueOf(1).equals(address.getIsDefault())) {
            return toVO(address, regionName(address.getRegionId()));
        }
        clearDefault(userId);
        address.setIsDefault(1);
        try {
            addressService.updateById(address);
        } catch (DuplicateKeyException defaultRace) {
            throw new BizException(ErrorCode.ADDRESS_DEFAULT_CONFLICT);
        }
        return toVO(address, regionName(address.getRegionId()));
    }

    // ------------------------------------------------------------ 内部接口用

    /**
     * 下单快照（§5.3 #1）：addressId 不存在或不属于 userId 一律 {@code 1307}，
     * {@code regionText} 取 {@code REGION.full_name}。
     */
    public AddressSnapshotVO snapshot(Long addressId, Long userId) {
        Address address = requireOwned(addressId, userId);
        AddressSnapshotVO vo = new AddressSnapshotVO();
        vo.setAddressId(address.getId());
        vo.setReceiver(address.getReceiver());
        vo.setPhone(address.getPhone());
        vo.setRegionId(address.getRegionId());
        vo.setRegionText(regionFullName(address.getRegionId()));
        vo.setDetail(address.getDetail());
        vo.setIsDefault(Integer.valueOf(1).equals(address.getIsDefault()));
        return vo;
    }

    // ------------------------------------------------------------ 校验与查询

    private void validate(AddressSaveRequest request) {
        if (length(request.getReceiver()) < 1 || length(request.getReceiver()) > RECEIVER_MAX) {
            throw new BizException(ErrorCode.ADDRESS_RECEIVER_INVALID);
        }
        if (request.getPhone() == null || !PHONE.matcher(request.getPhone()).matches()) {
            throw new BizException(ErrorCode.ADDRESS_PHONE_INVALID);
        }
        int detailLength = length(request.getDetail());
        if (detailLength < DETAIL_MIN || detailLength > DETAIL_MAX) {
            throw new BizException(ErrorCode.ADDRESS_DETAIL_INVALID);
        }
        if (length(request.getPostcode()) > POSTCODE_MAX) {
            throw new BizException(ErrorCode.BAD_REQUEST, "邮编最多 12 字符");
        }
        if (length(request.getAddressTag()) > TAG_MAX) {
            throw new BizException(ErrorCode.BAD_REQUEST, "地址标签最多 16 字");
        }
        Region region = request.getRegionId() == null ? null : regionService.getById(request.getRegionId());
        if (region == null || region.getRegionLevel() == null || region.getRegionLevel() < MIN_REGION_LEVEL) {
            throw new BizException(ErrorCode.ADDRESS_REGION_INVALID);
        }
    }

    private void apply(AddressSaveRequest request, Address entity) {
        entity.setReceiver(request.getReceiver().trim());
        entity.setPhone(request.getPhone().trim());
        entity.setRegionId(request.getRegionId());
        entity.setDetail(request.getDetail().trim());
        entity.setPostcode(blankToNull(request.getPostcode()));
        entity.setAddressTag(blankToNull(request.getAddressTag()));
    }

    /** 越权与不存在统一 1307（§4.1.4）；软删行按 getById 直接判不存在，同一路径。 */
    private Address requireOwned(Long addressId, Long userId) {
        Address address = addressService.getById(addressId);
        if (address == null || !address.getUserId().equals(userId)) {
            throw new BizException(ErrorCode.ADDRESS_NOT_OWNER);
        }
        return address;
    }

    private void clearDefault(Long userId) {
        Address set = new Address();
        set.setIsDefault(0);
        addressService.getBaseMapper().update(set, Wrappers.<Address>lambdaUpdate()
            .eq(Address::getUserId, userId)
            .eq(Address::getIsDefault, 1));
    }

    private void clearDefaultExcept(Long userId, Long keepId) {
        Address set = new Address();
        set.setIsDefault(0);
        addressService.getBaseMapper().update(set, Wrappers.<Address>lambdaUpdate()
            .eq(Address::getUserId, userId)
            .eq(Address::getIsDefault, 1)
            .ne(Address::getId, keepId));
    }

    private void promoteLatestAsDefault(Long userId) {
        Address latest = addressService.getOne(Wrappers.<Address>lambdaQuery()
            .eq(Address::getUserId, userId)
            .orderByDesc(Address::getUpdatedAt)
            .orderByDesc(Address::getId)
            .last("limit 1"), false);
        if (latest == null) {
            return;
        }
        // 已经存在默认（并发新增带 isDefault）就不重复置位，避免撞 uk_default_per_user
        Long defaults = addressService.count(Wrappers.<Address>lambdaQuery()
            .eq(Address::getUserId, userId).eq(Address::getIsDefault, 1));
        if (defaults != null && defaults > 0) {
            return;
        }
        latest.setIsDefault(1);
        try {
            addressService.updateById(latest);
        } catch (DuplicateKeyException race) {
            // 并发已有默认，放弃提升即可
        }
    }

    private boolean isOnlyOne(Long userId) {
        Long count = addressService.count(Wrappers.<Address>lambdaQuery().eq(Address::getUserId, userId));
        return count != null && count <= 1;
    }

    private String regionName(Long regionId) {
        return regionFullName(regionId);
    }

    private String regionFullName(Long regionId) {
        Region region = regionId == null ? null : regionService.getById(regionId);
        return region == null ? null : region.getFullName();
    }

    private Map<Long, String> regionNames(List<Long> regionIds) {
        if (regionIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, String> names = new HashMap<>();
        regionService.listByIds(regionIds).forEach(region -> names.put(region.getId(), region.getFullName()));
        return names;
    }

    private AddressVO toVO(Address entity, String regionFullName) {
        AddressVO vo = new AddressVO();
        vo.setId(entity.getId());
        vo.setReceiver(entity.getReceiver());
        vo.setPhone(entity.getPhone());
        vo.setRegionId(entity.getRegionId());
        vo.setRegionFullName(regionFullName);
        vo.setDetail(entity.getDetail());
        vo.setPostcode(entity.getPostcode());
        vo.setAddressTag(entity.getAddressTag());
        vo.setIsDefault(Integer.valueOf(1).equals(entity.getIsDefault()));
        vo.setCreatedAt(entity.getCreatedAt());
        vo.setUpdatedAt(entity.getUpdatedAt());
        return vo;
    }

    /** 字数按 codePoint 计，中文不受 surrogate 对干扰。 */
    private static int length(String value) {
        return value == null ? 0 : value.trim().codePointCount(0, value.trim().length());
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
