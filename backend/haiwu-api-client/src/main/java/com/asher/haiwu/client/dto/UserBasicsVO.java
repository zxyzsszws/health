package com.asher.haiwu.client.dto;

import java.time.LocalDate;
import lombok.Data;

/**
 * 用户基础事实（{@code haiwu-user} → 健康域），供档案的派生字段使用（API接口文档.md §5.2 #7）。
 *
 * <p><b>为什么需要这条边</b>：§4.3.1 规定 {@code GET /health-profile/me} 的 {@code age}
 * 「服务端算整岁，{@code birthDate} 为空则 {@code null}」，而 {@code USER.birth_date} 在
 * {@code haiwu_user} 库——跨库直读违反路线 §2 铁律；网关注入的四个头（{@code X-User-Id} /
 * {@code X-User-Nickname} / {@code X-User-Level-Code} / {@code X-User-Roles}）里没有出生日期，
 * 也不该有（PII 放进 30 分钟有效的 bearer token，比一次内部调用更差）。建档时「{@code gender}
 * 缺省取 {@code USER} 现值」（§4.3.1）同样需要这份数据。
 *
 * <p>§5.2 的矩阵是封闭清单，其自身规定的扩边流程是「先改路线文档再改代码」——本方法即按该流程
 * 登记为 #7（health → user，只读、单用户、带 {@code X-Internal-Token}），路线与 API 文档已同步。
 *
 * <p>**字段刻意最小化**：只有 {@code gender} 与 {@code birthDate}。{@code UserBriefVO}（#3）虽然
 * 也带 {@code gender}，但它同时含昵称/头像/等级，是给社区展示作者用的；让健康域复用它会顺带把
 * 出生日期之外的个人资料暴露给一个不需要它们的调用方。用户不存在（含已软删）时 {@code data} 为
 * {@code null}，调用方按「无默认值」处理而不是报错。
 */
@Data
public class UserBasicsVO {

    private Long userId;

    /** 0 未知 1 男 2 女 */
    private Integer gender;

    /** 建档默认值与年龄派生的唯一来源；为空时档案的 {@code age} 也是 {@code null} */
    private LocalDate birthDate;
}
