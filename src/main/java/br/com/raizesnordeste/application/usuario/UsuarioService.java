package br.com.raizesnordeste.application.usuario;

import br.com.raizesnordeste.domain.exception.RecursoNaoEncontradoException;
import br.com.raizesnordeste.domain.exception.RegraNegocioException;
import br.com.raizesnordeste.domain.exception.ValidacaoException;
import br.com.raizesnordeste.domain.model.Consentimento;
import br.com.raizesnordeste.domain.model.FinalidadeConsentimento;
import br.com.raizesnordeste.domain.model.Usuario;
import br.com.raizesnordeste.infrastructure.persistence.ConsentimentoRepository;
import br.com.raizesnordeste.infrastructure.persistence.UsuarioRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;

@Service
@RequiredArgsConstructor
public class UsuarioService {

    private final UsuarioRepository usuarioRepository;
    private final ConsentimentoRepository consentimentoRepository;
    private final PasswordEncoder passwordEncoder;

    public record NovoCliente(String nome, String email, String senha, String telefone,
                              LocalDate dataNascimento, boolean consentimentoFidelidade, String ipOrigem) {
    }

    @Transactional
    public Usuario cadastrarCliente(NovoCliente dados) {
        String email = Usuario.normalizarEmail(dados.email());
        if (usuarioRepository.existsByEmail(email)) {
            throw new RegraNegocioException("EMAIL_JA_CADASTRADO", "Já existe um usuário com este e-mail.");
        }
        // Minimização (LGPD): data de nascimento só é usada na segmentação da fidelidade
        if (dados.dataNascimento() != null && !dados.consentimentoFidelidade()) {
            throw new ValidacaoException("dataNascimento",
                    "Data de nascimento só pode ser informada com consentimento para o programa de fidelidade.");
        }

        Usuario usuario = usuarioRepository.save(Usuario.novoCliente(
                dados.nome(), email, passwordEncoder.encode(dados.senha()), dados.telefone(), dados.dataNascimento()));

        if (dados.consentimentoFidelidade()) {
            consentimentoRepository.save(Consentimento.registrar(
                    usuario, FinalidadeConsentimento.FIDELIDADE, true, dados.ipOrigem()));
        }
        return usuario;
    }

    @Transactional(readOnly = true)
    public Usuario buscar(Long id) {
        return usuarioRepository.findById(id)
                .filter(Usuario::podeAutenticar)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Usuário", id));
    }

    @Transactional(readOnly = true)
    public boolean possuiConsentimento(Long usuarioId, FinalidadeConsentimento finalidade) {
        return consentimentoRepository
                .findFirstByUsuarioIdAndFinalidadeOrderByRegistradoEmDescIdDesc(usuarioId, finalidade)
                .map(Consentimento::isConcedido)
                .orElse(false);
    }
}
