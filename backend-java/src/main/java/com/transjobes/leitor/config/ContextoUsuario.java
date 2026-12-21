package com.transjobes.leitor.config;

import java.util.Locale;
import java.util.Set;

/**
 * Quem está fazendo a requisição: empresa (tenant), usuário e perfil.
 *
 * ATENÇÃO: enquanto o sistema não tiver autenticação (login/JWT), estes dados vêm de
 * cabeçalhos HTTP enviados pelo próprio cliente (X-Tenant-Id, X-Usuario-Id, X-Perfil) e
 * podem ser forjados. Eles organizam o isolamento por empresa e a regra de permissão, mas
 * só viram barreira de segurança quando forem preenchidos a partir de um token validado.
 */
public record ContextoUsuario(String tenantId, String usuarioId, String perfil) {
    public boolean temPerfil(Set<String> perfisPermitidos) {
        return perfil != null && perfisPermitidos.contains(perfil.toUpperCase(Locale.ROOT));
    }
}
