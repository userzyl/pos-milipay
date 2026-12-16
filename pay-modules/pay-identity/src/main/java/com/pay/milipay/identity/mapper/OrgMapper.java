package com.pay.milipay.identity.mapper;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 组织架构（部门/岗位/账号归属）持久化（§3.9、§3.11、§5.6.3、§18.1）。
 *
 * <p>SQL 全部在 {@code mapper/identity/OrgMapper.xml}。所有查询显式带 tenant_id；
 * 部门删除只置 {@code deleted=1}，不物理删除。</p>
 */
@Mapper
public interface OrgMapper {

    // ---------------- 部门 ----------------

    List<Map<String, Object>> findDepts(@Param("tenantId") String tenantId);

    Map<String, Object> findDept(@Param("tenantId") String tenantId,
                                 @Param("id") Long id);

    Long findDeptIdByName(@Param("tenantId") String tenantId,
                          @Param("name") String name);

    long countDeptName(@Param("tenantId") String tenantId,
                       @Param("name") String name,
                       @Param("excludeId") Long excludeId);

    long countChildDepts(@Param("tenantId") String tenantId,
                         @Param("parentId") Long parentId);

    long countUsersByDept(@Param("tenantId") String tenantId,
                          @Param("deptId") Long deptId);

    int insertDept(@Param("dept") Map<String, Object> dept);

    int updateDept(@Param("dept") Map<String, Object> dept);

    int updateDeptStatus(@Param("tenantId") String tenantId,
                         @Param("id") Long id,
                         @Param("status") String status,
                         @Param("operator") String operator);

    int softDeleteDept(@Param("tenantId") String tenantId,
                       @Param("id") Long id,
                       @Param("operator") String operator);

    // ---------------- 岗位 ----------------

    List<Map<String, Object>> findPosts(@Param("tenantId") String tenantId,
                                        @Param("keyword") String keyword,
                                        @Param("status") String status);

    Map<String, Object> findPost(@Param("tenantId") String tenantId,
                                 @Param("id") Long id);

    Long findPostIdByCode(@Param("tenantId") String tenantId,
                          @Param("postCode") String postCode);

    long countPostCode(@Param("tenantId") String tenantId,
                       @Param("postCode") String postCode,
                       @Param("excludeId") Long excludeId);

    long countUsersByPost(@Param("tenantId") String tenantId,
                          @Param("postId") Long postId);

    int insertPost(@Param("post") Map<String, Object> post);

    int updatePost(@Param("post") Map<String, Object> post);

    int updatePostStatus(@Param("tenantId") String tenantId,
                         @Param("id") Long id,
                         @Param("status") String status,
                         @Param("operator") String operator);

    // ---------------- 人员 ----------------

    List<Map<String, Object>> findUsers(@Param("q") Map<String, Object> q);

    long countUsers(@Param("q") Map<String, Object> q);

    Map<String, Object> findUser(@Param("tenantId") String tenantId,
                                 @Param("userNo") String userNo);

    List<Long> findUserPostIds(@Param("tenantId") String tenantId,
                               @Param("userNo") String userNo);

    int deleteUserPosts(@Param("tenantId") String tenantId,
                        @Param("userNo") String userNo);

    int insertUserPost(@Param("tenantId") String tenantId,
                       @Param("userNo") String userNo,
                       @Param("postId") Long postId,
                       @Param("operator") String operator);

    List<String> findUserRoleCodes(@Param("tenantId") String tenantId,
                                   @Param("userNo") String userNo);

    int deleteUserRoles(@Param("tenantId") String tenantId,
                        @Param("userNo") String userNo);

    int insertUserRole(@Param("tenantId") String tenantId,
                       @Param("userNo") String userNo,
                       @Param("roleId") Long roleId,
                       @Param("operator") String operator,
                       @Param("primary") boolean primary);

    /** 角色存在性 + 状态 + ownerType。 */
    List<Map<String, Object>> findRolesByCodes(@Param("tenantId") String tenantId,
                                               @Param("roleCodes") List<String> roleCodes);

    /** 角色权限并集，用于"授予权限必须是操作者子集"和互斥校验。 */
    List<String> findRolePermissionsByCodes(@Param("tenantId") String tenantId,
                                            @Param("roleCodes") List<String> roleCodes);

    int updateUserOrg(@Param("tenantId") String tenantId,
                      @Param("userNo") String userNo,
                      @Param("deptId") Long deptId,
                      @Param("dataScope") String dataScope,
                      @Param("realName") String realName,
                      @Param("operator") String operator);

    int updateUserDataScope(@Param("tenantId") String tenantId,
                            @Param("userNo") String userNo,
                            @Param("dataScope") String dataScope,
                            @Param("operator") String operator);

    // ---------------- 角色数据范围 ----------------

    Map<String, Object> findRoleByCode(@Param("tenantId") String tenantId,
                                       @Param("roleCode") String roleCode);

    Map<String, Object> findRoleScope(@Param("tenantId") String tenantId,
                                      @Param("roleId") Long roleId);

    int upsertRoleScope(@Param("tenantId") String tenantId,
                        @Param("roleId") Long roleId,
                        @Param("scopeType") String scopeType,
                        @Param("operator") String operator,
                        @Param("now") LocalDateTime now);
}
