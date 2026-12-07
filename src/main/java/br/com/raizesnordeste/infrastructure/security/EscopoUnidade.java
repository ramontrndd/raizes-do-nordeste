package br.com.raizesnordeste.infrastructure.security;

import br.com.raizesnordeste.domain.model.Perfil;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

/** Regras usadas em @PreAuthorize para limitar funcionários à própria unidade. ADMIN acessa todas. */
@Component("escopoUnidade")
public class EscopoUnidade {

    /** ADMIN ou GERENTE da unidade. */
    public boolean podeGerenciar(Authentication authentication, Long unidadeId) {
        UsuarioAutenticado usuario = usuario(authentication);
        return usuario != null && (usuario.perfil() == Perfil.ADMIN
                || (usuario.perfil() == Perfil.GERENTE && unidadeId.equals(usuario.unidadeId())));
    }

    /** ADMIN ou qualquer funcionário lotado na unidade. */
    public boolean pertence(Authentication authentication, Long unidadeId) {
        UsuarioAutenticado usuario = usuario(authentication);
        return usuario != null && (usuario.perfil() == Perfil.ADMIN
                || (usuario.perfil() != Perfil.CLIENTE && unidadeId.equals(usuario.unidadeId())));
    }

    private UsuarioAutenticado usuario(Authentication authentication) {
        if (authentication == null || !(authentication.getPrincipal() instanceof Jwt jwt)) {
            return null;
        }
        return UsuarioAutenticado.de(jwt);
    }
}
