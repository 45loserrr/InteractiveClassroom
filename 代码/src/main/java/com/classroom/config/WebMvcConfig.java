package com.classroom.config;

import com.classroom.session.LoginSessionRegistry;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.ViewControllerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;


@Configuration
public class WebMvcConfig implements WebMvcConfigurer {

    private final LoginSessionRegistry sessionRegistry;

    public WebMvcConfig(LoginSessionRegistry sessionRegistry) {
        this.sessionRegistry = sessionRegistry;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new AuthInterceptor(sessionRegistry))
                .addPathPatterns("/api/**")
                .excludePathPatterns("/api/auth/**");
    }


    @Override
    public void addViewControllers(ViewControllerRegistry registry) {
        registry.addRedirectViewController("/teacher", "/index.html");
        registry.addRedirectViewController("/teacher/", "/index.html");
        registry.addRedirectViewController("/student", "/index.html");
        registry.addRedirectViewController("/student/", "/index.html");
        registry.addRedirectViewController("/screen", "/index.html");
        registry.addRedirectViewController("/screen/", "/index.html");
        registry.addRedirectViewController("/report", "/index.html");
        registry.addRedirectViewController("/report/", "/index.html");
    }
}
