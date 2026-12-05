package br.com.raizesnordeste.infrastructure.security;

import br.com.raizesnordeste.application.auth.GeradorToken;
import br.com.raizesnordeste.domain.model.Usuario;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Component;

import java.time.Instant;

@Component
public class JwtGeradorToken implements GeradorToken {

    private final JwtEncoder encoder;
    private final long expiracaoSegundos;
    private final String emissor;

    public JwtGeradorToken(JwtEncoder encoder,
                           @Value("${app.security.jwt.expiration-seconds}") long expiracaoSegundos,
                           @Value("${app.security.jwt.issuer}") String emissor) {
        this.encoder = encoder;
        this.expiracaoSegundos = expiracaoSegundos;
        this.emissor = emissor;
    }

    @Override
    public TokenGerado gerar(Usuario usuario) {
        Instant agora = Instant.now();
        // Minimização (LGPD): o token leva só id, perfil e unidade, sem nome ou e-mail
        JwtClaimsSet.Builder claims = JwtClaimsSet.builder()
                .issuer(emissor)
                .subject(usuario.getId().toString())
                .issuedAt(agora)
                .expiresAt(agora.plusSeconds(expiracaoSegundos))
                .claim(UsuarioAutenticado.CLAIM_PERFIL, usuario.getPerfil().name());
        if (usuario.getUnidade() != null) {
            claims.claim(UsuarioAutenticado.CLAIM_UNIDADE, usuario.getUnidade().getId());
        }
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        String token = encoder.encode(JwtEncoderParameters.from(header, claims.build())).getTokenValue();
        return new TokenGerado(token, expiracaoSegundos);
    }
}
