package com.chrononote.module.category.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CategoryCreateRequest(
        @NotNull(message = "账本ID不能为空") Long bookId,
        Long parentId,
        @NotBlank(message = "分类名称不能为空")
        @Size(max = 100, message = "分类名称最长100字符")
        String categoryName,
        @NotBlank(message = "分类类型不能为空")
        @Pattern(regexp = "EXPENSE|INCOME", message = "分类类型必须为EXPENSE或INCOME")
        String categoryType,
        @Size(max = 100) String icon,
        @Size(max = 20) String color,
        Integer sortNo
) {}
