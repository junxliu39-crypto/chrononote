package com.chrononote.module.book.dto;

import com.chrononote.common.enums.BookType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record BookCreateRequest(
        @NotBlank(message = "账本名称不能为空")
        @Size(max = 100, message = "账本名称最长100字符")
        String bookName,
        BookType bookType,
        @Size(max = 500, message = "账本描述最长500字符")
        String description
) {}
