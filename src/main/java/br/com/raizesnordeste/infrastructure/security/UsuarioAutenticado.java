package br.com.raizesnordeste.infrastructure.security;

import br.com.raizesnordeste.domain.model.Perfil;
import br.com.raizesnordeste.domain.model.Solicitante;
import org.springframework.security.oauth2.jwt.Jwt;

/** Dados do usuário logado extraídos do token JWT. */
public record UsuarioAutenticado(Long id, Perfil perfil, Long unidadeId) {

    public static final String CLAIM_PERFIL = "perfil";
    public static final String CLAIM_UNIDADE = "unidadeId";

    public static UsuarioAutenticado de(Jwt jwt) {
        Number unidade = jwt.getClaim(CLAIM_UNIDADE);
        return new UsuarioAutenticado(
                Long.valueOf(jwt.getSubject()),
                Perfil.valueOf(jwt.getClaimAsString(CLAIM_PERFIL)),
                unidade == null ? null : unidade.longValue());
    }

    public Solicitante solicitante() {
        return new Solicitante(id, perfil, unidadeId);
    }
}
