package br.com.raizesnordeste.infrastructure.persistence;

import br.com.raizesnordeste.domain.model.Unidade;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UnidadeRepository extends JpaRepository<Unidade, Long> {

    Page<Unidade> findByAtivaTrue(Pageable pageable);
}
