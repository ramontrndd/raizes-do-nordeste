package br.com.raizesnordeste.infrastructure.persistence;

import br.com.raizesnordeste.domain.model.Usuario;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.util.Optional;

public interface UsuarioRepository extends JpaRepository<Usuario, Long> {

    Optional<Usuario> findByEmail(String email);

    boolean existsByEmail(String email);

    boolean existsByIdAndAtivoTrueAndAnonimizadoEmIsNull(Long id);

    // Serializa operações de pontos do mesmo cliente (dois resgates simultâneos não usam o mesmo saldo)
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from Usuario u where u.id = :id")
    Optional<Usuario> buscarParaAtualizacao(Long id);
}
