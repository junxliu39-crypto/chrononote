package com.chrononote.module.transaction.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.chrononote.module.transaction.entity.AppTransaction;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

public interface AppTransactionMapper extends BaseMapper<AppTransaction> {

    @Select("SELECT * FROM app_transaction WHERE id = #{id}")
    AppTransaction selectByIdIncludeDeleted(@Param("id") Long id);

    @Select("SELECT * FROM app_transaction WHERE id = #{id} FOR UPDATE")
    AppTransaction selectByIdForUpdateIncludeDeleted(@Param("id") Long id);
}
