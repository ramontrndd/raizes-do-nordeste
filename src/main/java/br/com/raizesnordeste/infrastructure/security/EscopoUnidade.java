package br.com.raizesnordeste.infrastructure.security;

import br.com.raizesnordeste.domain.model.Perfil;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

/** Regra usada em @PreAuthorize: ADMIN gerencia qualquer unidade, GERENTE só a própria. */
@Component("escopoUnidade")
public class EscopoUnidade {

    public boolean podeGerenciar(Authentication authentication, Long unidadeId) {
        if (authentication == null || !(authentication.getPrincipal() instanceof Jwt jwt)) {
            return false;
        }
        UsuarioAutenticado usuario = UsuarioAutenticado.de(jwt);
        return usuario.perfil() == Perfil.ADMIN
                || (usuario.perfil() == Perfil.GERENTE && unidadeId.equals(usuario.unidadeId()));
    }
}
