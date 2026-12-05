package br.com.raizesnordeste.application.auth;

import br.com.raizesnordeste.application.auth.GeradorToken.TokenGerado;
import br.com.raizesnordeste.domain.model.Usuario;
import br.com.raizesnordeste.infrastructure.persistence.UsuarioRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AutenticacaoService {

    // Hash de referência para comparar quando o e-mail não existe (evita descobrir e-mails pelo tempo de resposta)
    private static final String HASH_FICTICIO = "$2a$10$91x9SbSF4811LVew3/Jmu.LUAr8IMMmhFsEEuy30HaIEv6AiPTRxO";

    private final UsuarioRepository usuarioRepository;
    private final PasswordEncoder passwordEncoder;
    private final GeradorToken geradorToken;

    @Transactional(readOnly = true)
    public Autenticacao autenticar(String email, String senha) {
        Usuario usuario = usuarioRepository.findByEmail(Usuario.normalizarEmail(email)).orElse(null);
        String hash = usuario != null ? usuario.getSenhaHash() : HASH_FICTICIO;
        boolean senhaConfere = passwordEncoder.matches(senha, hash);

        if (usuario == null || !senhaConfere || !usuario.podeAutenticar()) {
            throw new CredenciaisInvalidasException();
        }
        return new Autenticacao(usuario, geradorToken.gerar(usuario));
    }

    public record Autenticacao(Usuario usuario, TokenGerado token) {
    }
}
