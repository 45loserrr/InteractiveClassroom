package com.classroom.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;


@Data
@TableName("`user`")
public class User {

    /** 主键，数据库自增 */
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 登录账号 */
    private String username;

    /** 密码（大作业明文，够用就行） */
    private String password;

    /** 角色：teacher / student */
    private String role;

    /** 状态：1 正常，0 禁用 */
    private Integer status;

    /** 手机号 */
    private String phone;

    /** 邮箱 */
    private String email;

    /** 真实姓名 */
    private String realName;
}
