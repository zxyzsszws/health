package com.asher.haiwu.client.dto;

/** P4 #4 店铺收藏校验与列表展示。 */
public record ShopBriefVO(Long shopId, String name, Long mainImageFileId, boolean offShelf) { }
