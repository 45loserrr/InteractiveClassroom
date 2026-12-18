package com.classroom.controller;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.classroom.common.AuthUtil;
import com.classroom.common.Result;
import com.classroom.entity.Menu;
import com.classroom.mapper.MenuMapper;
import com.classroom.session.LoginSessionRegistry;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;

/**
 * 左侧菜单：GET /api/menu/tree 按登录角色返回菜单，前端渲染左侧导航。
 */
@RestController
@RequestMapping("/api/menu")
@Tag(name = "菜单管理", description = "按登录角色返回可见菜单")
@PreAuthorize("isAuthenticated()")
public class MenuController {

    @Autowired
    private MenuMapper menuMapper;

    @Operation(summary = "获取当前用户菜单")
    @PreAuthorize("isAuthenticated()")
    @GetMapping("/tree")
    public Result tree(HttpServletRequest request) {
        LoginSessionRegistry.SessionUser user = AuthUtil.user(request);
        if (user == null) {
            return Result.error("请先登录");
        }

        QueryWrapper<Menu> wrapper = new QueryWrapper<>();
        wrapper.eq("visible", 1)
                .and(w -> w.eq("role", "all").or().eq("role", user.role()))
                .orderByAsc("sort", "id");
        List<Menu> menus = menuMapper.selectList(wrapper);

        List<Map<String, Object>> data = new ArrayList<>();
        for (Menu m : menus) {
            Map<String, Object> item = new HashMap<>();
            item.put("id", m.getId());
            item.put("name", m.getName());
            item.put("path", m.getPath());
            data.add(item);
        }
        return Result.ok(data);
    }
}
