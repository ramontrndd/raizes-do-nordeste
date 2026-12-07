package br.com.raizesnordeste.application.auditoria;

import br.com.raizesnordeste.domain.model.AuditoriaLog;
import br.com.raizesnordeste.infrastructure.persistence.AuditoriaLogRepository;
import br.com.raizesnordeste.infrastructure.web.RequestIdFilter;
import lombok.RequiredArgsConstructor;
import org.slf4j.MDC;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.util.Map;

/** Grava ações sensíveis na mesma transação da operação: se a operação falhar, o registro também é desfeito. */
@Service
@RequiredArgsConstructor
public class AuditoriaService {

    private final AuditoriaLogRepository repository;
    private final ObjectMapper objectMapper;

    @Transactional(propagation = Propagation.MANDATORY)
    public void registrar(Long usuarioId, String acao, String entidade, Object entidadeId, Map<String, ?> detalhes) {
        repository.save(AuditoriaLog.registrar(usuarioId, acao, entidade,
                entidadeId == null ? null : entidadeId.toString(),
                detalhes == null ? null : objectMapper.writeValueAsString(detalhes),
                MDC.get(RequestIdFilter.MDC_IP), MDC.get(RequestIdFilter.MDC_KEY)));
    }
}
