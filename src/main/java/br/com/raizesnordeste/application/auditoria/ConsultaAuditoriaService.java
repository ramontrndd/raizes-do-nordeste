package br.com.raizesnordeste.application.auditoria;

import br.com.raizesnordeste.domain.exception.ValidacaoException;
import br.com.raizesnordeste.domain.model.AuditoriaLog;
import br.com.raizesnordeste.infrastructure.persistence.AuditoriaLogRepository;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
public class ConsultaAuditoriaService {

    public record Filtro(String acao, String entidade, String entidadeId, Long usuarioId, LocalDate de, LocalDate ate) {
    }

    private final AuditoriaLogRepository repository;
    private final Clock clock;

    @Transactional(readOnly = true)
    public Page<AuditoriaLog> consultar(Filtro filtro, Pageable pageable) {
        if (filtro.de() != null && filtro.ate() != null && filtro.de().isAfter(filtro.ate())) {
            throw new ValidacaoException("ate", "A data final deve ser igual ou posterior à inicial.");
        }
        return repository.findAll(especificacao(filtro), pageable);
    }

    private Specification<AuditoriaLog> especificacao(Filtro f) {
        return (root, query, cb) -> {
            List<Predicate> condicoes = new ArrayList<>();
            if (f.acao() != null) {
                condicoes.add(cb.equal(root.get("acao"), f.acao().toUpperCase()));
            }
            if (f.entidade() != null) {
                condicoes.add(cb.equal(root.get("entidade"), f.entidade().toUpperCase()));
            }
            if (f.entidadeId() != null) {
                condicoes.add(cb.equal(root.get("entidadeId"), f.entidadeId()));
            }
            if (f.usuarioId() != null) {
                condicoes.add(cb.equal(root.get("usuarioId"), f.usuarioId()));
            }
            // Período em datas locais (fuso de Brasília); "ate" inclui o dia inteiro
            if (f.de() != null) {
                condicoes.add(cb.greaterThanOrEqualTo(root.get("criadoEm"), inicioDoDia(f.de())));
            }
            if (f.ate() != null) {
                condicoes.add(cb.lessThan(root.get("criadoEm"), inicioDoDia(f.ate().plusDays(1))));
            }
            return cb.and(condicoes.toArray(Predicate[]::new));
        };
    }

    private OffsetDateTime inicioDoDia(LocalDate data) {
        return data.atStartOfDay(clock.getZone()).toOffsetDateTime();
    }
}
