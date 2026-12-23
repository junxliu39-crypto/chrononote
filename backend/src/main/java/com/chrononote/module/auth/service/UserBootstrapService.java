package com.chrononote.module.auth.service;

import com.chrononote.common.enums.AccountType;
import com.chrononote.common.enums.BookType;
import com.chrononote.common.enums.MemberRole;
import com.chrononote.common.util.MoneyUtils;
import com.chrononote.module.account.entity.AppAccount;
import com.chrononote.module.account.mapper.AppAccountMapper;
import com.chrononote.module.book.entity.AppBook;
import com.chrononote.module.book.entity.AppBookMember;
import com.chrononote.module.book.mapper.AppBookMapper;
import com.chrononote.module.book.mapper.AppBookMemberMapper;
import com.chrononote.module.category.service.DefaultCategorySeeder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserBootstrapService {

    private final AppBookMapper bookMapper;
    private final AppBookMemberMapper bookMemberMapper;
    private final AppAccountMapper accountMapper;
    private final DefaultCategorySeeder categorySeeder;

    public UserBootstrapService(
            AppBookMapper bookMapper,
            AppBookMemberMapper bookMemberMapper,
            AppAccountMapper accountMapper,
            DefaultCategorySeeder categorySeeder) {
        this.bookMapper = bookMapper;
        this.bookMemberMapper = bookMemberMapper;
        this.accountMapper = accountMapper;
        this.categorySeeder = categorySeeder;
    }

    @Transactional(rollbackFor = Exception.class)
    public Long initializeNewUser(Long userId) {
        AppBook book = new AppBook();
        book.setBookName("我的账本");
        book.setBookType(BookType.PERSONAL.name());
        book.setOwnerUserId(userId);
        book.setBaseCurrency("CNY");
        book.setDescription("默认个人账本");
        book.setIsDefault(1);
        book.setStatus(1);
        book.setDeleted(0);
        bookMapper.insert(book);

        AppBookMember member = new AppBookMember();
        member.setBookId(book.getId());
        member.setUserId(userId);
        member.setRole(MemberRole.OWNER.name());
        member.setStatus(1);
        bookMemberMapper.insert(member);

        insertDefaultAccount(book.getId(), "现金", AccountType.CASH, "cash-back-record", "#16A34A", 1);
        insertDefaultAccount(book.getId(), "微信", AccountType.E_WALLET, "wechat-pay", "#07C160", 0);
        insertDefaultAccount(book.getId(), "支付宝", AccountType.E_WALLET, "alipay", "#2563EB", 0);
        insertDefaultAccount(book.getId(), "银行卡", AccountType.BANK, "card", "#1E4E79", 0);

        categorySeeder.seedDefaultCategories(book.getId());
        return book.getId();
    }

    private void insertDefaultAccount(Long bookId, String name, AccountType type,
                                      String icon, String color, int isDefault) {
        AppAccount account = new AppAccount();
        account.setBookId(bookId);
        account.setAccountName(name);
        account.setAccountType(type.name());
        account.setCurrencyCode("CNY");
        account.setInitialBalance(MoneyUtils.zero());
        account.setCurrentBalance(MoneyUtils.zero());
        account.setVersion(0);
        account.setIcon(icon);
        account.setColor(color);
        account.setIsDefault(isDefault);
        account.setIsHidden(0);
        account.setStatus(1);
        account.setDeleted(0);
        accountMapper.insert(account);
    }
}
