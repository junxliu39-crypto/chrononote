package com.chrononote.security;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.chrononote.common.api.ErrorCode;
import com.chrononote.common.enums.MemberRole;
import com.chrononote.common.exception.BusinessException;
import com.chrononote.module.book.entity.AppBook;
import com.chrononote.module.book.entity.AppBookMember;
import com.chrononote.module.book.mapper.AppBookMapper;
import com.chrononote.module.book.mapper.AppBookMemberMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class BookAuthorizationService {

    private static final Logger log = LoggerFactory.getLogger(BookAuthorizationService.class);

    private final AppBookMapper bookMapper;
    private final AppBookMemberMapper bookMemberMapper;

    public BookAuthorizationService(AppBookMapper bookMapper, AppBookMemberMapper bookMemberMapper) {
        this.bookMapper = bookMapper;
        this.bookMemberMapper = bookMemberMapper;
    }

    public AppBookMember requireBookAccess(Long userId, Long bookId, MemberRole minRole) {
        if (userId == null || bookId == null) {
            log.warn("Forbidden access attempt with missing identity/book: userId={}, bookId={}", userId, bookId);
            throw new BusinessException(ErrorCode.FORBIDDEN, ErrorCode.FORBIDDEN.getMessage());
        }
        AppBook book = bookMapper.selectById(bookId);
        if (book == null) {
            log.warn("Forbidden access to missing/deleted book: userId={}, bookId={}", userId, bookId);
            throw new BusinessException(ErrorCode.FORBIDDEN, ErrorCode.FORBIDDEN.getMessage());
        }
        AppBookMember member = bookMemberMapper.selectOne(new LambdaQueryWrapper<AppBookMember>()
                .eq(AppBookMember::getBookId, bookId)
                .eq(AppBookMember::getUserId, userId)
                .eq(AppBookMember::getStatus, 1));
        if (member == null || roleRank(member.getRole()) < roleRank(minRole.name())) {
            log.warn("IDOR/permission violation blocked: userId={}, bookId={}, requiredRole={}",
                    userId, bookId, minRole);
            throw new BusinessException(ErrorCode.FORBIDDEN, ErrorCode.FORBIDDEN.getMessage());
        }
        return member;
    }

    private int roleRank(String role) {
        if (role == null) {
            return 0;
        }
        return switch (role) {
            case "OWNER" -> 4;
            case "ADMIN" -> 3;
            case "MEMBER" -> 2;
            case "VIEWER" -> 1;
            default -> 0;
        };
    }
}
