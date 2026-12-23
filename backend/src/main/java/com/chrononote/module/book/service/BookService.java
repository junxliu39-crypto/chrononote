package com.chrononote.module.book.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.chrononote.common.api.ErrorCode;
import com.chrononote.common.enums.AccountType;
import com.chrononote.common.enums.BookType;
import com.chrononote.common.enums.MemberRole;
import com.chrononote.common.exception.BusinessException;
import com.chrononote.common.util.MoneyUtils;
import com.chrononote.module.account.entity.AppAccount;
import com.chrononote.module.account.mapper.AppAccountMapper;
import com.chrononote.module.book.dto.BookCreateRequest;
import com.chrononote.module.book.dto.BookUpdateRequest;
import com.chrononote.module.book.entity.AppBook;
import com.chrononote.module.book.entity.AppBookMember;
import com.chrononote.module.book.mapper.AppBookMapper;
import com.chrononote.module.book.mapper.AppBookMemberMapper;
import com.chrononote.module.book.vo.BookVO;
import com.chrononote.module.category.service.DefaultCategorySeeder;
import com.chrononote.security.BookAuthorizationService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class BookService {

    private final AppBookMapper bookMapper;
    private final AppBookMemberMapper bookMemberMapper;
    private final AppAccountMapper accountMapper;
    private final DefaultCategorySeeder categorySeeder;
    private final BookAuthorizationService authService;

    public BookService(
            AppBookMapper bookMapper,
            AppBookMemberMapper bookMemberMapper,
            AppAccountMapper accountMapper,
            DefaultCategorySeeder categorySeeder,
            BookAuthorizationService authService) {
        this.bookMapper = bookMapper;
        this.bookMemberMapper = bookMemberMapper;
        this.accountMapper = accountMapper;
        this.categorySeeder = categorySeeder;
        this.authService = authService;
    }

    public List<BookVO> listUserBooks(Long userId) {
        List<Long> bookIds = bookMemberMapper.selectList(new LambdaQueryWrapper<AppBookMember>()
                        .eq(AppBookMember::getUserId, userId)
                        .eq(AppBookMember::getStatus, 1))
                .stream()
                .map(AppBookMember::getBookId)
                .toList();
        if (bookIds.isEmpty()) {
            return List.of();
        }
        return bookMapper.selectList(new LambdaQueryWrapper<AppBook>()
                        .in(AppBook::getId, bookIds)
                        .orderByDesc(AppBook::getIsDefault)
                        .orderByAsc(AppBook::getId))
                .stream()
                .map(this::toVO)
                .toList();
    }

    @Transactional(rollbackFor = Exception.class)
    public BookVO createBook(Long userId, BookCreateRequest req) {
        AppBook book = new AppBook();
        book.setBookName(req.bookName().trim());
        book.setBookType(req.bookType() != null ? req.bookType().name() : BookType.PERSONAL.name());
        book.setOwnerUserId(userId);
        book.setBaseCurrency("CNY");
        book.setDescription(req.description() != null ? req.description().trim() : null);
        book.setIsDefault(0);
        book.setStatus(1);
        book.setDeleted(0);
        bookMapper.insert(book);

        AppBookMember member = new AppBookMember();
        member.setBookId(book.getId());
        member.setUserId(userId);
        member.setRole(MemberRole.OWNER.name());
        member.setStatus(1);
        bookMemberMapper.insert(member);

        AppAccount cash = new AppAccount();
        cash.setBookId(book.getId());
        cash.setAccountName("现金");
        cash.setAccountType(AccountType.CASH.name());
        cash.setCurrencyCode("CNY");
        cash.setInitialBalance(MoneyUtils.zero());
        cash.setCurrentBalance(MoneyUtils.zero());
        cash.setVersion(0);
        cash.setIcon("cash-back-record");
        cash.setColor("#16A34A");
        cash.setIsDefault(1);
        cash.setIsHidden(0);
        cash.setStatus(1);
        cash.setDeleted(0);
        accountMapper.insert(cash);

        categorySeeder.seedDefaultCategories(book.getId());
        return toVO(book);
    }

    @Transactional(rollbackFor = Exception.class)
    public BookVO updateBook(Long userId, Long bookId, BookUpdateRequest req) {
        authService.requireBookAccess(userId, bookId, MemberRole.OWNER);
        AppBook book = bookMapper.selectById(bookId);
        if (book == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "账本不存在");
        }
        book.setBookName(req.bookName().trim());
        if (req.bookType() != null) {
            book.setBookType(req.bookType().name());
        }
        book.setDescription(req.description() != null ? req.description().trim() : null);
        bookMapper.updateById(book);
        return toVO(book);
    }

    @Transactional(rollbackFor = Exception.class)
    public void deleteBook(Long userId, Long bookId) {
        authService.requireBookAccess(userId, bookId, MemberRole.OWNER);
        AppBook book = bookMapper.selectById(bookId);
        if (book == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "账本不存在");
        }
        List<BookVO> userBooks = listUserBooks(userId);
        if (userBooks.size() <= 1) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "至少需要保留一个账本");
        }
        if (Integer.valueOf(1).equals(book.getIsDefault())) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "默认账本不可删除，请先切换默认账本");
        }
        bookMemberMapper.update(new AppBookMember(), new LambdaUpdateWrapper<AppBookMember>()
                .eq(AppBookMember::getBookId, bookId)
                .set(AppBookMember::getStatus, 0));
        bookMapper.deleteById(bookId);
    }

    @Transactional(rollbackFor = Exception.class)
    public void setDefaultBook(Long userId, Long bookId) {
        authService.requireBookAccess(userId, bookId, MemberRole.OWNER);
        bookMapper.update(new AppBook(), new LambdaUpdateWrapper<AppBook>()
                .eq(AppBook::getOwnerUserId, userId)
                .set(AppBook::getIsDefault, 0));
        bookMapper.update(new AppBook(), new LambdaUpdateWrapper<AppBook>()
                .eq(AppBook::getId, bookId)
                .set(AppBook::getIsDefault, 1));
    }

    private BookVO toVO(AppBook b) {
        return new BookVO(
                b.getId(), b.getBookName(), b.getBookType(), b.getOwnerUserId(),
                b.getBaseCurrency(), b.getDescription(), b.getIsDefault(), b.getStatus(), b.getCreatedAt()
        );
    }
}
