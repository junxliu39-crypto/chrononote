package com.chrononote.module.category.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.chrononote.common.api.ErrorCode;
import com.chrononote.common.enums.MemberRole;
import com.chrononote.common.exception.BusinessException;
import com.chrononote.module.category.dto.CategoryCreateRequest;
import com.chrononote.module.category.dto.CategoryUpdateRequest;
import com.chrononote.module.category.entity.AppCategory;
import com.chrononote.module.category.mapper.AppCategoryMapper;
import com.chrononote.module.category.vo.CategoryVO;
import com.chrononote.security.BookAuthorizationService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class CategoryService {

    private final AppCategoryMapper categoryMapper;
    private final BookAuthorizationService authService;

    public CategoryService(AppCategoryMapper categoryMapper, BookAuthorizationService authService) {
        this.categoryMapper = categoryMapper;
        this.authService = authService;
    }

    public List<CategoryVO> listTree(Long userId, Long bookId, String type, boolean includeDisabled) {
        authService.requireBookAccess(userId, bookId, MemberRole.OWNER);
        LambdaQueryWrapper<AppCategory> wrapper = new LambdaQueryWrapper<AppCategory>()
                .eq(AppCategory::getBookId, bookId);
        if (type != null && !type.isBlank()) {
            wrapper.eq(AppCategory::getCategoryType, type.trim().toUpperCase());
        }
        if (!includeDisabled) {
            wrapper.eq(AppCategory::getStatus, 1);
        }
        wrapper.orderByAsc(AppCategory::getParentId)
                .orderByAsc(AppCategory::getSortNo)
                .orderByAsc(AppCategory::getId);

        List<AppCategory> all = categoryMapper.selectList(wrapper);
        Map<Long, List<CategoryVO>> childrenMap = new LinkedHashMap<>();
        List<AppCategory> parents = new ArrayList<>();
        for (AppCategory c : all) {
            if (c.getParentId() == null || c.getParentId() == 0L) {
                parents.add(c);
            } else {
                childrenMap.computeIfAbsent(c.getParentId(), k -> new ArrayList<>())
                        .add(toVO(c, List.of()));
            }
        }
        List<CategoryVO> tree = new ArrayList<>();
        for (AppCategory p : parents) {
            tree.add(toVO(p, childrenMap.getOrDefault(p.getId(), List.of())));
        }
        return tree;
    }

    @Transactional(rollbackFor = Exception.class)
    public CategoryVO create(Long userId, CategoryCreateRequest req) {
        authService.requireBookAccess(userId, req.bookId(), MemberRole.OWNER);
        long parentId = req.parentId() == null ? 0L : req.parentId();
        if (parentId > 0L) {
            AppCategory parent = categoryMapper.selectById(parentId);
            if (parent == null || !parent.getBookId().equals(req.bookId())) {
                throw new BusinessException(ErrorCode.BAD_REQUEST, "父分类不存在或不属于当前账本");
            }
            if (!parent.getCategoryType().equals(req.categoryType())) {
                throw new BusinessException(ErrorCode.BAD_REQUEST, "子分类类型必须与父分类一致");
            }
            if (parent.getParentId() != null && parent.getParentId() > 0L) {
                throw new BusinessException(ErrorCode.BAD_REQUEST, "分类最多支持二级结构");
            }
        }

        AppCategory entity = new AppCategory();
        entity.setBookId(req.bookId());
        entity.setParentId(parentId);
        entity.setCategoryName(req.categoryName().trim());
        entity.setCategoryType(req.categoryType());
        entity.setIcon(req.icon() != null ? req.icon().trim() : "ellipsis");
        entity.setColor(req.color() != null ? req.color().trim() : "#2563EB");
        entity.setSortNo(req.sortNo() != null ? req.sortNo() : 100);
        entity.setIsDefault(0);
        entity.setStatus(1);
        entity.setDeleted(0);
        categoryMapper.insert(entity);
        return toVO(entity, List.of());
    }

    @Transactional(rollbackFor = Exception.class)
    public CategoryVO update(Long userId, Long id, CategoryUpdateRequest req) {
        AppCategory entity = categoryMapper.selectById(id);
        if (entity == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "分类不存在");
        }
        authService.requireBookAccess(userId, entity.getBookId(), MemberRole.OWNER);
        if (req.categoryName() != null && !req.categoryName().isBlank()) {
            entity.setCategoryName(req.categoryName().trim());
        }
        if (req.icon() != null) {
            entity.setIcon(req.icon().trim());
        }
        if (req.color() != null) {
            entity.setColor(req.color().trim());
        }
        if (req.sortNo() != null) {
            entity.setSortNo(req.sortNo());
        }
        categoryMapper.updateById(entity);
        return toVO(entity, List.of());
    }

    @Transactional(rollbackFor = Exception.class)
    public CategoryVO updateStatus(Long userId, Long id, Integer status) {
        AppCategory entity = categoryMapper.selectById(id);
        if (entity == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "分类不存在");
        }
        authService.requireBookAccess(userId, entity.getBookId(), MemberRole.OWNER);
        entity.setStatus(status);
        categoryMapper.updateById(entity);
        return toVO(entity, List.of());
    }

    private CategoryVO toVO(AppCategory c, List<CategoryVO> children) {
        return new CategoryVO(
                c.getId(), c.getBookId(), c.getParentId(), c.getCategoryName(),
                c.getCategoryType(), c.getIcon(), c.getColor(), c.getSortNo(),
                c.getIsDefault(), c.getStatus(), children
        );
    }
}
