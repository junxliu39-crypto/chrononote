package com.chrononote.module.category.service;

import com.chrononote.module.category.entity.AppCategory;
import com.chrononote.module.category.mapper.AppCategoryMapper;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class DefaultCategorySeeder {

    private record SeedGroup(String name, String icon, String color, List<String> children) {}

    private static final List<SeedGroup> EXPENSE_GROUPS = List.of(
            new SeedGroup("餐饮", "utensils", "#EF4444", List.of("早餐", "午餐", "晚餐", "饮料", "零食")),
            new SeedGroup("住房", "home-o", "#F59E0B", List.of("房租", "水电", "物业", "维修")),
            new SeedGroup("交通", "logistics", "#3B82F6", List.of("公交", "地铁", "打车", "燃油", "停车")),
            new SeedGroup("购物", "shopping-cart-o", "#EC4899", List.of("日用品", "衣服", "电子产品")),
            new SeedGroup("娱乐", "smile-o", "#8B5CF6", List.of("游戏", "电影", "旅游", "运动")),
            new SeedGroup("医疗", "like-o", "#10B981", List.of("医疗", "药品", "体检")),
            new SeedGroup("教育", "notes-o", "#0EA5E9", List.of("学费", "培训", "书籍")),
            new SeedGroup("人情", "gift-o", "#F97316", List.of("礼金", "红包", "聚会")),
            new SeedGroup("通讯", "phone-o", "#6366F1", List.of("手机", "网络", "通信")),
            new SeedGroup("其他", "ellipsis", "#6B7280", List.of("其他消费"))
    );

    private static final List<SeedGroup> INCOME_GROUPS = List.of(
            new SeedGroup("工资", "gold-coin-o", "#16A34A", List.of("基本工资", "奖金")),
            new SeedGroup("投资", "chart-trending-o", "#059669", List.of("股票", "基金", "利息")),
            new SeedGroup("兼职", "bag-o", "#0D9488", List.of("兼职", "项目收入")),
            new SeedGroup("经营", "shop-o", "#2563EB", List.of("营业收入")),
            new SeedGroup("人情", "gift-o", "#D97706", List.of("礼金", "红包")),
            new SeedGroup("其他", "ellipsis", "#6B7280", List.of("其他收入"))
    );

    private final AppCategoryMapper categoryMapper;

    public DefaultCategorySeeder(AppCategoryMapper categoryMapper) {
        this.categoryMapper = categoryMapper;
    }

    public void seedDefaultCategories(Long bookId) {
        seedGroups(bookId, "EXPENSE", EXPENSE_GROUPS);
        seedGroups(bookId, "INCOME", INCOME_GROUPS);
    }

    private void seedGroups(Long bookId, String type, List<SeedGroup> groups) {
        int sort = 10;
        for (SeedGroup group : groups) {
            AppCategory parent = buildCategory(bookId, 0L, group.name(), type, group.icon(), group.color(), sort);
            categoryMapper.insert(parent);
            int childSort = 10;
            for (String childName : group.children()) {
                AppCategory child = buildCategory(bookId, parent.getId(), childName, type, group.icon(), group.color(), childSort);
                categoryMapper.insert(child);
                childSort += 10;
            }
            sort += 10;
        }
    }

    private AppCategory buildCategory(Long bookId, Long parentId, String name, String type,
                                      String icon, String color, int sortNo) {
        AppCategory c = new AppCategory();
        c.setBookId(bookId);
        c.setParentId(parentId);
        c.setCategoryName(name);
        c.setCategoryType(type);
        c.setIcon(icon);
        c.setColor(color);
        c.setSortNo(sortNo);
        c.setIsDefault(1);
        c.setStatus(1);
        c.setDeleted(0);
        return c;
    }
}
