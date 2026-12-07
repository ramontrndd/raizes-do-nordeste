package br.com.raizesnordeste.infrastructure.persistence;

import br.com.raizesnordeste.domain.model.AuditoriaLog;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AuditoriaLogRepository extends JpaRepository<AuditoriaLog, Long> {
}
