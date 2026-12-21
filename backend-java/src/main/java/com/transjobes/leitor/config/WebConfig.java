package com.transjobes.leitor.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class WebConfig implements WebMvcConfigurer {
    /**
     * Origens liberadas, separadas por vírgula (aceita curingas, ex.: http://localhost:*).
     * Em produção, defina a variável de ambiente CORS_ALLOWED_ORIGINS com o endereço do frontend,
     * ex.: https://ledgerjobes.vercel.app
     */
    @Value("${app.cors.allowed-origins}")
    private String[] origensPermitidas;

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/api/**")
                .allowedOriginPatterns(origensPermitidas)
                .allowedMethods("GET", "POST", "PUT", "DELETE", "OPTIONS")
                .allowedHeaders("*");
    }
}
