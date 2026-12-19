package com.yapp.backend.config

import org.springframework.context.annotation.Configuration
import org.springframework.web.servlet.config.annotation.CorsRegistry
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer

@Configuration
class WebConfig : WebMvcConfigurer {
    override fun addCorsMappings(registry: CorsRegistry) {
        registry.addMapping("/**")
            // 배포는 Vercel 프록시(같은 출처)라 CORS가 필요 없고, 직접 호출은 우리 도메인과 로컬만 허용한다
            .allowedOriginPatterns("https://santa-solo.vercel.app", "https://santa-solo-*.vercel.app", "http://localhost:*")
            .allowedMethods("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS")
            .allowedHeaders("*")
    }
}
