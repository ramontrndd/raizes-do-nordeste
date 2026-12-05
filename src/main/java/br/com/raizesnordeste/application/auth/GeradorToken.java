package br.com.raizesnordeste.application.auth;

import br.com.raizesnordeste.domain.model.Usuario;

public interface GeradorToken {

    TokenGerado gerar(Usuario usuario);

    record TokenGerado(String token, long expiraEmSegundos) {
    }
}
