package com.arenaops.mapper;

import com.arenaops.entity.SysUser;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface SysUserMapper {

    SysUser findById(@Param("id") Long id);

    SysUser findByUsername(@Param("username") String username);

    SysUser findByPlayerId(@Param("playerId") Long playerId);

    int updatePlayerId(@Param("id") Long id, @Param("playerId") Long playerId);

    int countByUsername(@Param("username") String username);

    int insert(SysUser user);

    int updateProfile(@Param("id") Long id,
                      @Param("nickname") String nickname,
                      @Param("phone") String phone,
                      @Param("email") String email);

    int updatePassword(@Param("id") Long id, @Param("password") String password);

    int updateLastLogin(@Param("id") Long id);

    int updateStatus(@Param("id") Long id, @Param("status") Integer status);

    int updateRole(@Param("id") Long id, @Param("role") String role);

    List<SysUser> page(@Param("keyword") String keyword,
                       @Param("role") String role,
                       @Param("status") Integer status);

    int countAll();
}
