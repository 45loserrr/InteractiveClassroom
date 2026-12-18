package com.classroom.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI classroomOpenApi() {
        return new OpenAPI().info(new Info()
                .title("移动互动课堂 API")
                .description("课堂管理、签到、答题、作业、成绩与教学数据接口")
                .version("1.0.0"));
    }
}
