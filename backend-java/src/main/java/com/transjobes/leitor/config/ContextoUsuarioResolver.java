package com.transjobes.leitor.config;

import java.util.Locale;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.MethodParameter;
import org.springframework.stereotype.Component;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

/**
 * Preenche o parâmetro {@link ContextoUsuario} dos controllers a partir dos cabeçalhos
 * X-Tenant-Id, X-Usuario-Id e X-Perfil (com valores padrão configuráveis).
 * Quando houver autenticação, basta trocar esta classe para ler os dados do token.
 */
@Component
public class ContextoUsuarioResolver implements HandlerMethodArgumentResolver {
    /** Tenant e perfil: só letras, números, "_" e "-" (o tenant vira nome de pasta na guarda). */
    private static final Pattern IDENTIFICADOR = Pattern.compile("[A-Za-z0-9_-]{1,64}");
    /** Usuário: aceita também "." e "@" (ex.: robert.silva ou e-mail corporativo). */
    private static final Pattern USUARIO = Pattern.compile("[A-Za-z0-9._@-]{1,128}");

    private final String tenantPadrao;
    private final String perfilPadrao;

    public ContextoUsuarioResolver(@Value("${app.contexto.tenant-padrao}") String tenantPadrao,
                                   @Value("${app.contexto.perfil-padrao}") String perfilPadrao) {
        this.tenantPadrao = tenantPadrao;
        this.perfilPadrao = perfilPadrao;
    }

    @Override
    public boolean supportsParameter(MethodParameter parameter) {
        return ContextoUsuario.class.equals(parameter.getParameterType());
    }

    @Override
    public ContextoUsuario resolveArgument(MethodParameter parameter, ModelAndViewContainer mavContainer,
                                           NativeWebRequest request, WebDataBinderFactory binderFactory) {
        String tenant = valor(request.getHeader("X-Tenant-Id"), tenantPadrao, IDENTIFICADOR, "tenant");
        String usuario = valor(request.getHeader("X-Usuario-Id"), "anonimo", USUARIO, "usuário");
        String perfil = valor(request.getHeader("X-Perfil"), perfilPadrao, IDENTIFICADOR, "perfil")
                .toUpperCase(Locale.ROOT);
        return new ContextoUsuario(tenant, usuario, perfil);
    }

    private String valor(String cabecalho, String padrao, Pattern formato, String nome) {
        String valor = cabecalho == null || cabecalho.isBlank() ? padrao : cabecalho.trim();
        if (!formato.matcher(valor).matches()) {
            throw new IllegalArgumentException("Identificador de " + nome + " inválido.");
        }
        return valor;
    }
}
