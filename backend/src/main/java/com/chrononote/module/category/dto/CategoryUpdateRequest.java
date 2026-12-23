package com.chrononote.module.category.dto;

import jakarta.validation.constraints.Size;

public record CategoryUpdateRequest(
        @Size(max = 100, message = "分类名称最长100字符") String categoryName,
        @Size(max = 100) String icon,
        @Size(max = 20) String color,
        Integer sortNo
) {}
