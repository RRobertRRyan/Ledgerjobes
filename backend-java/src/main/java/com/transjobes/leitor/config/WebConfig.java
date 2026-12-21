package com.transjobes.leitor.config;

import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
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

    private final ContextoUsuarioResolver contextoUsuarioResolver;

    public WebConfig(ContextoUsuarioResolver contextoUsuarioResolver) {
        this.contextoUsuarioResolver = contextoUsuarioResolver;
    }

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/api/**")
                .allowedOriginPatterns(origensPermitidas)
                .allowedMethods("GET", "POST", "PUT", "DELETE", "OPTIONS")
                .allowedHeaders("*")
                // Permite ao frontend ler o nome do arquivo e o total exportado.
                .exposedHeaders("Content-Disposition", "X-Total-Registros");
    }

    @Override
    public void addArgumentResolvers(List<HandlerMethodArgumentResolver> resolvers) {
        resolvers.add(contextoUsuarioResolver);
    }
}
