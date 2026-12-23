package com.chrononote.module.account.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.chrononote.module.account.entity.AppAccount;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

public interface AppAccountMapper extends BaseMapper<AppAccount> {

    @Select("SELECT * FROM app_account WHERE id = #{id} AND deleted = 0 FOR UPDATE")
    AppAccount selectByIdForUpdate(@Param("id") Long id);
}
