package br.com.raizesnordeste.infrastructure.persistence;

import br.com.raizesnordeste.domain.model.Consentimento;
import br.com.raizesnordeste.domain.model.FinalidadeConsentimento;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ConsentimentoRepository extends JpaRepository<Consentimento, Long> {

    /** O consentimento vigente é o registro mais recente da finalidade. */
    Optional<Consentimento> findFirstByUsuarioIdAndFinalidadeOrderByRegistradoEmDescIdDesc(
            Long usuarioId, FinalidadeConsentimento finalidade);

    List<Consentimento> findByUsuarioIdOrderByRegistradoEmDescIdDesc(Long usuarioId);
}
