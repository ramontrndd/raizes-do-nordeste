package br.com.raizesnordeste.application.usuario;

import br.com.raizesnordeste.application.auditoria.AuditoriaService;
import br.com.raizesnordeste.domain.exception.RecursoNaoEncontradoException;
import br.com.raizesnordeste.domain.exception.RegraNegocioException;
import br.com.raizesnordeste.domain.exception.ValidacaoException;
import br.com.raizesnordeste.domain.model.Consentimento;
import br.com.raizesnordeste.domain.model.FinalidadeConsentimento;
import br.com.raizesnordeste.domain.model.Perfil;
import br.com.raizesnordeste.domain.model.Usuario;
import br.com.raizesnordeste.infrastructure.persistence.ConsentimentoRepository;
import br.com.raizesnordeste.infrastructure.persistence.UsuarioRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class UsuarioService {

    private final UsuarioRepository usuarioRepository;
    private final ConsentimentoRepository consentimentoRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuditoriaService auditoriaService;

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

    @Transactional(readOnly = true)
    public List<Consentimento> consentimentos(Long usuarioId) {
        return consentimentoRepository.findByUsuarioIdOrderByRegistradoEmDescIdDesc(usuarioId);
    }

    /** Cada concessão ou revogação vira um novo registro, preservando o histórico exigido pela LGPD. */
    @Transactional
    public Consentimento registrarConsentimento(Long usuarioId, FinalidadeConsentimento finalidade, boolean concedido,
                                               String ipOrigem) {
        Usuario usuario = buscar(usuarioId);
        if (!concedido && finalidade == FinalidadeConsentimento.FIDELIDADE) {
            usuario.removerDataNascimento();
        }
        Consentimento consentimento = consentimentoRepository.save(
                Consentimento.registrar(usuario, finalidade, concedido, ipOrigem));
        auditoriaService.registrar(usuarioId, concedido ? "CONSENTIMENTO_CONCEDIDO" : "CONSENTIMENTO_REVOGADO",
                "USUARIO", usuarioId, Map.of("finalidade", finalidade, "versaoTermo", consentimento.getVersaoTermo()));
        return consentimento;
    }

    /** Consulta de dados pessoais por um administrador: sempre auditada. */
    @Transactional
    public Usuario consultarDadosPessoais(Long usuarioId, Long administradorId) {
        Usuario usuario = usuarioRepository.findById(usuarioId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Usuário", usuarioId));
        auditoriaService.registrar(administradorId, "DADOS_PESSOAIS_CONSULTADOS", "USUARIO", usuarioId, null);
        return usuario;
    }

    /** Direito de eliminação (LGPD): anonimiza o cliente e revoga os consentimentos vigentes. */
    @Transactional
    public void anonimizar(Long usuarioId, Long solicitanteId) {
        Usuario usuario = usuarioRepository.findById(usuarioId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Usuário", usuarioId));
        if (usuario.getPerfil() != Perfil.CLIENTE) {
            throw new RegraNegocioException("ANONIMIZACAO_NAO_PERMITIDA", "Somente contas de cliente podem ser anonimizadas.");
        }
        if (usuario.anonimizado()) {
            throw new RegraNegocioException("USUARIO_JA_ANONIMIZADO", "Este usuário já foi anonimizado.");
        }
        for (FinalidadeConsentimento finalidade : FinalidadeConsentimento.values()) {
            if (possuiConsentimento(usuarioId, finalidade)) {
                consentimentoRepository.save(Consentimento.registrar(usuario, finalidade, false, null));
            }
        }
        // Senha substituída por um hash aleatório: ninguém conhece a senha original
        usuario.anonimizar(passwordEncoder.encode(UUID.randomUUID().toString()));
        auditoriaService.registrar(solicitanteId, "USUARIO_ANONIMIZADO", "USUARIO", usuarioId, null);
    }
}
