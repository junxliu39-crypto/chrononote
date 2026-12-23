package com.chrononote.module.category.vo;

import java.util.List;

public record CategoryVO(
        Long id,
        Long bookId,
        Long parentId,
        String categoryName,
        String categoryType,
        String icon,
        String color,
        Integer sortNo,
        Integer isDefault,
        Integer status,
        List<CategoryVO> children
) {}
